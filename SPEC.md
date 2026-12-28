# IdeaVault — API & Data Contract

App name: **IdeaVault**. Captures project thoughts ("ideas") tied either to a GitHub repo
you already have, or to a free-text project name you don't have yet (which can be linked
to a repo later). Ideas can be closed (kept for history) and can accumulate follow-up notes.

## Backend

Single Go binary, embedded SQLite (pure-Go driver `modernc.org/sqlite`, no CGO).
Deployed in a Docker container on Proxmox; Caddy reverse-proxies TLS.

### Auth
- Every `/api/*` request must carry `Authorization: Bearer <BACKEND_TOKEN>` where
  `BACKEND_TOKEN` is set via the server's environment (`IDEAVAULT_TOKEN`). 401 otherwise.
- Requests that need GitHub also carry `X-GitHub-Token: <PAT>`. This token is never stored
  server-side; it is used per-request against the GitHub API only.

### Endpoints

`GET /api/repos`
- Requires `X-GitHub-Token`. Calls GitHub `GET /user/repos?per_page=100&sort=updated&type=all`
- (paginate up to 5 pages). Returns:
  ```json
  {"repos":[{"full_name":"alice/app","name":"app","private":false,"description":"...","updated_at":"2026-01-02T03:04:05Z"}]}
  ```

`GET /api/ideas?status=open|closed|all` (default `all`)
- Returns `{"ideas":[...Idea]}` sorted by `updated_at` desc.

`POST /api/ideas`
- Body: `{"title": "...", "body": "...", "repo_full_name": "alice/app"}` — attach to an existing repo (`kind="repo"`; `repo_full_name` must be non-empty and contain exactly one `/`),
- OR body: `{"title": "...", "body": "...", "project_name": "Cool Thing"}` — not a repo yet (`kind="project"`; `project_name` non-empty, `repo_full_name` null).
- Exactly one of `repo_full_name` / `project_name` must be non-empty. 400 otherwise.
- Returns the created Idea.

`GET /api/ideas/{id}` — one Idea including its notes.

`PATCH /api/ideas/{id}`
- Body fields all optional; at least one must be present:
  - `title`, `body` — edit content.
  - `status` — `"open"` or `"closed"`. Closing sets `closed_at=now`; reopening clears `closed_at` and sets status open (like GitHub issues).
  - `repo_full_name` — only valid while `kind="project"`; converts the idea to `kind="repo"`, sets `repo_full_name`, keeps `project_name` for history, refreshes `updated_at`.

`POST /api/ideas/{id}/notes`
- Body: `{"text": "..."}` — append a follow-up thought. Returns the created note.

`DELETE /api/ideas/{id}` — hard delete (with its notes).

### Types

Idea:
```json
{
  "id": 1,
  "title": "string",
  "body": "string",
  "kind": "repo" | "project",
  "repo_full_name": "string|null",
  "project_name": "string|null",
  "status": "open" | "closed",
  "created_at": "RFC3339",
  "updated_at": "RFC3339",
  "closed_at": "RFC3339|null",
  "notes": [{"id": 2, "idea_id": 1, "text": "string", "created_at": "RFC3339"}]
}
```

Note: `{"id": int, "idea_id": int, "text": string, "created_at": "RFC3339"}`

### Schema (SQLite)
```sql
CREATE TABLE ideas (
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
CREATE TABLE notes (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  idea_id INTEGER NOT NULL REFERENCES ideas(id) ON DELETE CASCADE,
  text TEXT NOT NULL,
  created_at TEXT NOT NULL
);
```

### Misc
- `GET /healthz` → `{"ok":true}` (no auth).
- SQLite file at `$IDEAVAULT_DB` (default `data/ideavault.db`), directory auto-created.
- All timestamps stored RFC3339 UTC.
- JSON only, UTF-8. Errors: `{"error": "message"}` with proper 4xx/5xx status codes.

## Android app

Kotlin + Jetpack Compose, single module, minSdk 26, targetSdk 35. OkHttp + kotlinx.serialization.
Settings screen: Backend URL, Backend Token, GitHub PAT (persisted in SharedPreferences).
Lists: Open ideas / Closed ideas, grouped by repo vs project (project ideas show their
project name; closed history preserved). Detail screen: view/edit, add notes, close/reopen,
"Link to repo" action for project ideas (fetches repo list, lets user pick). New-idea
screen: two tabs — "To a repo" (pick from GitHub repo list) and "New project" (type a name).