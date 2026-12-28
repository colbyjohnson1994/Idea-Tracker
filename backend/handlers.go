package main

import (
	"context"
	"crypto/sha256"
	"crypto/subtle"
	"encoding/json"
	"errors"
	"net/http"
	"regexp"
	"strconv"
	"strings"
	"time"
)

// repoPattern enforces SPEC.md: repo_full_name has exactly one "/" and no
// whitespace in either part: ^[^/\s]+/[^/\s]+$
var repoPattern = regexp.MustCompile(`^[^/\s]+/[^/\s]+$`)

// server carries shared state for the HTTP handlers.
type server struct {
	store *Store
}

// writeJSON sends a 200 JSON response.
func writeJSON(w http.ResponseWriter, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	_ = json.NewEncoder(w).Encode(v)
}

// writeError sends {"error": "..."} with the given status code.
func writeError(w http.ResponseWriter, status int, msg string) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(map[string]string{"error": msg})
}

// authMiddleware enforces Bearer-token auth (constant-time compare) on all
// /api/* requests. Other routes (e.g. /healthz) pass through.
func authMiddleware(token string, next http.Handler) http.Handler {
	want := sha256.Sum256([]byte(token))
	const prefix = "Bearer "
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if !strings.HasPrefix(r.URL.Path, "/api/") {
			next.ServeHTTP(w, r)
			return
		}
		auth := r.Header.Get("Authorization")
		if len(auth) <= len(prefix) || auth[:len(prefix)] != prefix {
			writeError(w, http.StatusUnauthorized, "missing or malformed Authorization header")
			return
		}
		got := sha256.Sum256([]byte(auth[len(prefix):]))
		if subtle.ConstantTimeCompare(got[:], want[:]) != 1 {
			writeError(w, http.StatusUnauthorized, "invalid token")
			return
		}
		next.ServeHTTP(w, r)
	})
}

// ideaIDFromPath parses and validates the {id} path value, writing a 400
// response and returning false when it is invalid.
func (s *server) ideaIDFromPath(w http.ResponseWriter, r *http.Request) (int, bool) {
	id, err := strconv.Atoi(r.PathValue("id"))
	if err != nil || id < 1 {
		writeError(w, http.StatusBadRequest, "invalid idea id")
		return 0, false
	}
	return id, true
}

func (s *server) handleHealthz(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, map[string]any{"ok": true})
}

// handleRepos proxies the authenticated GitHub user repo list (paginated).
func (s *server) handleRepos(w http.ResponseWriter, r *http.Request) {
	pat := r.Header.Get("X-GitHub-Token")
	if pat == "" {
		writeError(w, http.StatusUnauthorized, "X-GitHub-Token header is required")
		return
	}
	ctx, cancel := context.WithTimeout(r.Context(), 20*time.Second)
	defer cancel()

	repos, err := FetchRepos(ctx, pat)
	if err != nil {
		writeError(w, http.StatusBadGateway, "failed to fetch repositories from GitHub: "+err.Error())
		return
	}
	writeJSON(w, map[string]any{"repos": repos})
}

// handleListIdeas serves GET /api/ideas?status=open|closed|all.
func (s *server) handleListIdeas(w http.ResponseWriter, r *http.Request) {
	status := r.URL.Query().Get("status")
	switch status {
	case "", "all", "open", "closed":
	default:
		writeError(w, http.StatusBadRequest, "status must be one of open, closed, or all")
		return
	}
	ideas, err := s.store.ListIdeas(r.Context(), status)
	if err != nil {
		writeError(w, http.StatusInternalServerError, "database error: "+err.Error())
		return
	}
	writeJSON(w, map[string]any{"ideas": ideas})
}

// handleCreateIdea serves POST /api/ideas.
func (s *server) handleCreateIdea(w http.ResponseWriter, r *http.Request) {
	var in struct {
		Title        string  `json:"title"`
		Body         string  `json:"body"`
		RepoFullName *string `json:"repo_full_name"`
		ProjectName  *string `json:"project_name"`
	}
	if err := json.NewDecoder(r.Body).Decode(&in); err != nil {
		writeError(w, http.StatusBadRequest, "invalid JSON body")
		return
	}

	var repo, project *string
	if in.RepoFullName != nil && *in.RepoFullName != "" {
		repo = in.RepoFullName
	}
	if in.ProjectName != nil && *in.ProjectName != "" {
		project = in.ProjectName
	}
	if repo == nil && project == nil {
		writeError(w, http.StatusBadRequest, "exactly one of repo_full_name or project_name must be non-empty")
		return
	}
	if repo != nil && project != nil {
		writeError(w, http.StatusBadRequest, "exactly one of repo_full_name or project_name must be set")
		return
	}
	if repo != nil && !repoPattern.MatchString(*repo) {
		writeError(w, http.StatusBadRequest, "repo_full_name must be in owner/name form (exactly one '/')")
		return
	}

	idea, err := s.store.CreateIdea(r.Context(), in.Title, in.Body, repo, project)
	if err != nil {
		writeError(w, http.StatusInternalServerError, "database error: "+err.Error())
		return
	}
	writeJSON(w, idea)
}

// handleGetIdea serves GET /api/ideas/{id}.
func (s *server) handleGetIdea(w http.ResponseWriter, r *http.Request) {
	id, ok := s.ideaIDFromPath(w, r)
	if !ok {
		return
	}
	idea, err := s.store.GetIdea(r.Context(), id)
	switch {
	case errors.Is(err, ErrNotFound):
		writeError(w, http.StatusNotFound, "idea not found")
	case err != nil:
		writeError(w, http.StatusInternalServerError, "database error: "+err.Error())
	default:
		writeJSON(w, idea)
	}
}

// handlePatchIdea serves PATCH /api/ideas/{id}.
func (s *server) handlePatchIdea(w http.ResponseWriter, r *http.Request) {
	id, ok := s.ideaIDFromPath(w, r)
	if !ok {
		return
	}
	var in PatchInput
	if err := json.NewDecoder(r.Body).Decode(&in); err != nil {
		writeError(w, http.StatusBadRequest, "invalid JSON body")
		return
	}
	if !in.AnySet() {
		writeError(w, http.StatusBadRequest, "at least one of title, body, status, or repo_full_name must be provided")
		return
	}
	if in.Status != nil && *in.Status != "open" && *in.Status != "closed" {
		writeError(w, http.StatusBadRequest, "status must be open or closed")
		return
	}
	if in.RepoFullName != nil && !repoPattern.MatchString(*in.RepoFullName) {
		writeError(w, http.StatusBadRequest, "repo_full_name must be in owner/name form (exactly one '/')")
		return
	}

	idea, err := s.store.PatchIdea(r.Context(), id, in)
	switch {
	case errors.Is(err, ErrNotFound):
		writeError(w, http.StatusNotFound, "idea not found")
	case errors.Is(err, ErrNotProject):
		writeError(w, http.StatusBadRequest, "a repository can only be linked to a project idea")
	case err != nil:
		writeError(w, http.StatusInternalServerError, "database error: "+err.Error())
	default:
		writeJSON(w, idea)
	}
}

// handleAddNote serves POST /api/ideas/{id}/notes.
func (s *server) handleAddNote(w http.ResponseWriter, r *http.Request) {
	id, ok := s.ideaIDFromPath(w, r)
	if !ok {
		return
	}
	var in struct {
		Text string `json:"text"`
	}
	if err := json.NewDecoder(r.Body).Decode(&in); err != nil {
		writeError(w, http.StatusBadRequest, "invalid JSON body")
		return
	}
	note, err := s.store.AddNote(r.Context(), id, in.Text)
	switch {
	case errors.Is(err, ErrNotFound):
		writeError(w, http.StatusNotFound, "idea not found")
	case err != nil:
		writeError(w, http.StatusInternalServerError, "database error: "+err.Error())
	default:
		writeJSON(w, note)
	}
}

// handleDeleteIdea serves DELETE /api/ideas/{id} (hard delete).
func (s *server) handleDeleteIdea(w http.ResponseWriter, r *http.Request) {
	id, ok := s.ideaIDFromPath(w, r)
	if !ok {
		return
	}
	if err := s.store.DeleteIdea(r.Context(), id); err != nil {
		if errors.Is(err, ErrNotFound) {
			writeError(w, http.StatusNotFound, "idea not found")
			return
		}
		writeError(w, http.StatusInternalServerError, "database error: "+err.Error())
		return
	}
	writeJSON(w, map[string]any{"ok": true})
}
