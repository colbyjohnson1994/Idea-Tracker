// Command ideavault is the IdeaVault backend: a single-binary personal
// idea tracker backed by an embedded SQLite database (modernc.org/sqlite).
package main

import (
	"database/sql"
	"log"
	"net/http"
	"os"
	"path/filepath"
	"time"

	_ "modernc.org/sqlite" // registers the "sqlite" database/sql driver
)

func main() {
	token := os.Getenv("IDEAVAULT_TOKEN")
	if token == "" {
		log.Fatal("IDEAVAULT_TOKEN environment variable is required")
	}
	dbPath := os.Getenv("IDEAVAULT_DB")
	if dbPath == "" {
		dbPath = filepath.Join("data", "ideavault.db")
	}

	// Auto-create the directory holding the SQLite file.
	if dir := filepath.Dir(dbPath); dir != "" {
		if err := os.MkdirAll(dir, 0o755); err != nil {
			log.Fatalf("cannot create data directory %q: %v", dir, err)
		}
	}

	db, err := sql.Open("sqlite", dbPath)
	if err != nil {
		log.Fatalf("cannot open database %q: %v", dbPath, err)
	}
	defer db.Close()

	// A single connection keeps SQLite write locking simple and correct.
	db.SetMaxOpenConns(1)
	for _, pragma := range []string{
		"PRAGMA journal_mode=WAL;",
		"PRAGMA busy_timeout=5000;",
		"PRAGMA foreign_keys=ON;",
	} {
		if _, err := db.Exec(pragma); err != nil {
			log.Fatalf("cannot apply %q: %v", pragma, err)
		}
	}
	if err := migrate(db); err != nil {
		log.Fatalf("cannot run migrations: %v", err)
	}

	store := NewStore(db)

	mux := http.NewServeMux()
	registerRoutes(mux, store)

	port := os.Getenv("PORT")
	if port == "" {
		port = "8090"
	}

	srv := &http.Server{
		Addr:              ":" + port,
		Handler:           authMiddleware(token, mux),
		ReadHeaderTimeout: 10 * time.Second,
		ReadTimeout:       30 * time.Second,
		WriteTimeout:      60 * time.Second,
		IdleTimeout:       120 * time.Second,
	}

	log.Printf("IdeaVault listening on %s (db: %s)", srv.Addr, dbPath)
	log.Fatal(srv.ListenAndServe())
}

// migrate applies the schema from SPEC.md.
func migrate(db *sql.DB) error {
	_, err := db.Exec(`
CREATE TABLE IF NOT EXISTS ideas (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  title TEXT NOT NULL,
  body TEXT NOT NULL DEFAULT '',
  kind TEXT NOT NULL CHECK (kind IN ('repo','project')),
  repo_full_name TEXT,
  project_name TEXT,
  status TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open','closed')),
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL,
  closed_at TEXT
);
CREATE TABLE IF NOT EXISTS notes (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  idea_id INTEGER NOT NULL REFERENCES ideas(id) ON DELETE CASCADE,
  text TEXT NOT NULL,
  created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_notes_idea_id ON notes(idea_id);
CREATE INDEX IF NOT EXISTS idx_ideas_updated_at ON ideas(updated_at);
`)
	return err
}

// registerRoutes wires the HTTP routes defined in SPEC.md.
func registerRoutes(mux *http.ServeMux, store *Store) {
	srv := &server{store: store}
	mux.HandleFunc("GET /healthz", srv.handleHealthz)
	mux.HandleFunc("GET /api/repos", srv.handleRepos)
	mux.HandleFunc("GET /api/ideas", srv.handleListIdeas)
	mux.HandleFunc("POST /api/ideas", srv.handleCreateIdea)
	mux.HandleFunc("GET /api/ideas/{id}", srv.handleGetIdea)
	mux.HandleFunc("PATCH /api/ideas/{id}", srv.handlePatchIdea)
	mux.HandleFunc("DELETE /api/ideas/{id}", srv.handleDeleteIdea)
	mux.HandleFunc("POST /api/ideas/{id}/notes", srv.handleAddNote)
}
