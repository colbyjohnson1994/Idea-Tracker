# IdeaVault — backend

Single Go binary with an embedded SQLite database (`modernc.org/sqlite`, pure Go, no CGO).

## Run locally

```sh
# first time only: resolve dependencies (creates go.sum)
go mod tidy

IDEAVAULT_TOKEN=som…cret go run .
```

The server listens on `:8090` (override with `PORT`).

## Run via Docker

```sh
IDEAVAULT_TOKEN=*** docker compose up -d --build
```

Data persists in the `ideavault-data` volume, mounted at `/data`.

## Environment variables

| Variable         | Required | Default              | Purpose                                  |
|------------------|----------|----------------------|------------------------------------------|
| `IDEAVAULT_TOKEN`| yes      | —                    | Bearer token for all `/api/*` requests   |
| `IDEAVAULT_DB`   | no       | `data/ideavault.db`  | SQLite file path (directory auto-created)|
| `PORT`           | no       | `8090`               | Listen port                              |

Requests that hit GitHub (`GET /api/repos`) also need a per-request
`X-GitHub-Token: <PAT>` header; it is never stored server-side.

## Caddyfile (one line)

```
your-domain.example.com {
    reverse_proxy localhost:8090
}
```
