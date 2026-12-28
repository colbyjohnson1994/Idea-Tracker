package main

import (
	"context"
	"database/sql"
	"errors"
	"strings"
	"time"
)

var (
	// ErrNotFound is returned when an idea id does not exist.
	ErrNotFound = errors.New("idea not found")
	// ErrNotProject is returned when linking a repository to a non-project idea.
	ErrNotProject = errors.New("idea is not a project; repository can only be linked to projects")
)

// nowRFC3339 returns the current time as an RFC3339 UTC string, the storage
// format for all timestamps per SPEC.md.
func nowRFC3339() string {
	return time.Now().UTC().Format(time.RFC3339)
}

// Idea is one tracked idea, matching the JSON shape in SPEC.md.
type Idea struct {
	ID           int     `json:"id"`
	Title        string  `json:"title"`
	Body         string  `json:"body"`
	Kind         string  `json:"kind"`
	RepoFullName *string `json:"repo_full_name"`
	ProjectName  *string `json:"project_name"`
	Status       string  `json:"status"`
	CreatedAt    string  `json:"created_at"`
	UpdatedAt    string  `json:"updated_at"`
	ClosedAt     *string `json:"closed_at"`
	Notes        []Note  `json:"notes"`
}

// Note is a follow-up thought attached to an idea.
type Note struct {
	ID        int    `json:"id"`
	IdeaID    int    `json:"idea_id"`
	Text      string `json:"text"`
	CreatedAt string `json:"created_at"`
}

// PatchInput decodes the body of PATCH /api/ideas/{id}. Every field is
// optional; at least one must be present (enforced by the handler).
type PatchInput struct {
	Title        *string `json:"title"`
	Body         *string `json:"body"`
	Status       *string `json:"status"`
	RepoFullName *string `json:"repo_full_name"`
}

// AnySet reports whether at least one field was present in the request.
func (p PatchInput) AnySet() bool {
	return p.Title != nil || p.Body != nil || p.Status != nil || p.RepoFullName != nil
}

// Store wraps the database handle.
type Store struct {
	db *sql.DB
}

// NewStore creates a Store around an opened *sql.DB.
func NewStore(db *sql.DB) *Store {
	return &Store{db: db}
}

const ideaColumns = `id, title, body, kind, repo_full_name, project_name, status, created_at, updated_at, closed_at`

// scanIdea scans one ideas row into an Idea (notes left empty).
func scanIdea(rows *sql.Rows, i *Idea) error {
	return rows.Scan(&i.ID, &i.Title, &i.Body, &i.Kind, &i.RepoFullName,
		&i.ProjectName, &i.Status, &i.CreatedAt, &i.UpdatedAt, &i.ClosedAt)
}

// ListIdeas returns ideas filtered by status ("", "all", "open" or "closed"),
// sorted by updated_at descending, each with its notes embedded.
func (s *Store) ListIdeas(ctx context.Context, status string) ([]Idea, error) {
	q := `SELECT ` + ideaColumns + ` FROM ideas`
	var args []any
	if status != "" && status != "all" {
		q += ` WHERE status = ?`
		args = append(args, status)
	}
	q += ` ORDER BY updated_at DESC, id DESC`
	rows, err := s.db.QueryContext(ctx, q, args...)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	ideas := []Idea{}
	for rows.Next() {
		var i Idea
		if err := scanIdea(rows, &i); err != nil {
			return nil, err
		}
		ideas = append(ideas, i)
	}
	if err := rows.Err(); err != nil {
		return nil, err
	}
	if err := attachNotes(ctx, s.db, ideas); err != nil {
		return nil, err
	}
	return ideas, nil
}

// GetIdea returns a single idea with its notes embedded.
func (s *Store) GetIdea(ctx context.Context, id int) (*Idea, error) {
	var i Idea
	err := s.db.QueryRowContext(ctx,
		`SELECT `+ideaColumns+` FROM ideas WHERE id = ?`, id).Scan(
		&i.ID, &i.Title, &i.Body, &i.Kind, &i.RepoFullName,
		&i.ProjectName, &i.Status, &i.CreatedAt, &i.UpdatedAt, &i.ClosedAt)
	if errors.Is(err, sql.ErrNoRows) {
		return nil, ErrNotFound
	}
	if err != nil {
		return nil, err
	}
	notes, err := notesFor(ctx, s.db, id)
	if err != nil {
		return nil, err
	}
	i.Notes = notes
	return &i, nil
}

// CreateIdea inserts a new idea. Exactly one of repo/project must be non-nil;
// the kind is derived from which one is set.
func (s *Store) CreateIdea(ctx context.Context, title, body string, repo, project *string) (*Idea, error) {
	kind := "project"
	if repo != nil {
		kind = "repo"
	}
	now := nowRFC3339()
	res, err := s.db.ExecContext(ctx,
		`INSERT INTO ideas (title, body, kind, repo_full_name, project_name, status, created_at, updated_at, closed_at)
		 VALUES (?, ?, ?, ?, ?, 'open', ?, ?, NULL)`,
		title, body, kind, repo, project, now, now)
	if err != nil {
		return nil, err
	}
	id64, err := res.LastInsertId()
	if err != nil {
		return nil, err
	}
	return s.GetIdea(ctx, int(id64))
}

// PatchIdea applies a partial update to an idea. Any successful patch
// refreshes updated_at. Closing sets closed_at; reopening clears it.
func (s *Store) PatchIdea(ctx context.Context, id int, p PatchInput) (*Idea, error) {
	var kind string
	err := s.db.QueryRowContext(ctx, `SELECT kind FROM ideas WHERE id = ?`, id).Scan(&kind)
	if errors.Is(err, sql.ErrNoRows) {
		return nil, ErrNotFound
	}
	if err != nil {
		return nil, err
	}
	if p.RepoFullName != nil && kind != "project" {
		return nil, ErrNotProject
	}

	sets := []string{"updated_at = ?"}
	args := []any{nowRFC3339()}
	if p.Title != nil {
		sets = append(sets, "title = ?")
		args = append(args, *p.Title)
	}
	if p.Body != nil {
		sets = append(sets, "body = ?")
		args = append(args, *p.Body)
	}
	if p.Status != nil {
		if *p.Status == "open" {
			sets = append(sets, "status = 'open'", "closed_at = NULL")
		} else {
			sets = append(sets, "status = 'closed'", "closed_at = ?")
			args = append(args, nowRFC3339())
		}
	}
	if p.RepoFullName != nil {
		// Convert project -> repo; project_name is kept for history.
		sets = append(sets, "kind = 'repo'", "repo_full_name = ?")
		args = append(args, *p.RepoFullName)
	}

	q := `UPDATE ideas SET ` + strings.Join(sets, ", ") + ` WHERE id = ?`
	args = append(args, id)
	res, err := s.db.ExecContext(ctx, q, args...)
	if err != nil {
		return nil, err
	}
	n, err := res.RowsAffected()
	if err != nil {
		return nil, err
	}
	if n == 0 {
		return nil, ErrNotFound
	}
	return s.GetIdea(ctx, id)
}

// AddNote appends a note to an idea.
func (s *Store) AddNote(ctx context.Context, ideaID int, text string) (*Note, error) {
	var exists int
	err := s.db.QueryRowContext(ctx, `SELECT id FROM ideas WHERE id = ?`, ideaID).Scan(&exists)
	if errors.Is(err, sql.ErrNoRows) {
		return nil, ErrNotFound
	}
	if err != nil {
		return nil, err
	}
	now := nowRFC3339()
	res, err := s.db.ExecContext(ctx,
		`INSERT INTO notes (idea_id, text, created_at) VALUES (?, ?, ?)`, ideaID, text, now)
	if err != nil {
		return nil, err
	}
	id64, err := res.LastInsertId()
	if err != nil {
		return nil, err
	}
	return &Note{ID: int(id64), IdeaID: ideaID, Text: text, CreatedAt: now}, nil
}

// DeleteIdea hard-deletes an idea and its notes.
func (s *Store) DeleteIdea(ctx context.Context, id int) error {
	tx, err := s.db.BeginTx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()

	if _, err := tx.ExecContext(ctx, `DELETE FROM notes WHERE idea_id = ?`, id); err != nil {
		return err
	}
	res, err := tx.ExecContext(ctx, `DELETE FROM ideas WHERE id = ?`, id)
	if err != nil {
		return err
	}
	n, err := res.RowsAffected()
	if err != nil {
		return err
	}
	if n == 0 {
		return ErrNotFound
	}
	return tx.Commit()
}

// notesFor returns the notes of one idea in insertion order.
func notesFor(ctx context.Context, db *sql.DB, ideaID int) ([]Note, error) {
	rows, err := db.QueryContext(ctx,
		`SELECT id, idea_id, text, created_at FROM notes WHERE idea_id = ? ORDER BY id`, ideaID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	notes := []Note{}
	for rows.Next() {
		var n Note
		if err := rows.Scan(&n.ID, &n.IdeaID, &n.Text, &n.CreatedAt); err != nil {
			return nil, err
		}
		notes = append(notes, n)
	}
	return notes, rows.Err()
}

// attachNotes embeds notes into the given ideas slice (one query).
func attachNotes(ctx context.Context, db *sql.DB, ideas []Idea) error {
	if len(ideas) == 0 {
		return nil
	}
	placeholders := strings.Repeat("?,", len(ideas)-1) + "?"
	args := make([]any, len(ideas))
	for i := range ideas {
		args[i] = ideas[i].ID
	}
	q := `SELECT id, idea_id, text, created_at FROM notes WHERE idea_id IN (` + placeholders + `) ORDER BY id`
	rows, err := db.QueryContext(ctx, q, args...)
	if err != nil {
		return err
	}
	defer rows.Close()

	byIdea := map[int][]Note{}
	for rows.Next() {
		var n Note
		if err := rows.Scan(&n.ID, &n.IdeaID, &n.Text, &n.CreatedAt); err != nil {
			return err
		}
		byIdea[n.IdeaID] = append(byIdea[n.IdeaID], n)
	}
	if err := rows.Err(); err != nil {
		return err
	}
	for i := range ideas {
		if notes, ok := byIdea[ideas[i].ID]; ok {
			ideas[i].Notes = notes
		} else {
			ideas[i].Notes = []Note{}
		}
	}
	return nil
}
