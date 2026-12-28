# IdeaVault

A personal idea tracker: capture thoughts about projects, attach them to your GitHub
repos, or to project names you haven't created yet (and link them to a repo later).
Close ideas like GitHub issues — history is kept.

- **App name:** IdeaVault
- **Repo layout:** `backend/` (Go API + SQLite), `android/` (Android app), `deploy/` (Proxmox/Caddy setup)
- **Contract:** `SPEC.md` is the single source of truth for the API.

## Why this shape

- **One Go binary + embedded SQLite** — no database server, one container, trivial backup
  (copy one `.db` file). Pure-Go driver, so it builds as a static binary.
- **Proxmox** runs a small LXC container (or VM) with Docker for the API. Idle memory is
  tiny (~20–50 MB).
- **Caddy** on your domain gives free HTTPS (Let's Encrypt) in front of it — required,
  because the Android app refuses cleartext HTTP.
- **GitHub auth is a fine-grained PAT** (read-only, "Contents: Read" on your repos is
  enough). The app holds the PAT; the server never stores it — it just proxies repo
  listing to GitHub per request.

## Deploy on Proxmox

1. On Proxmox, create a small LXC container (or use an existing one): 1 vCPU, 512 MB RAM,
   4 GB disk.
2. Inside it (or on a Docker host), build and run:
   ```bash
   cd backend
   # pick a strong token, e.g.: openssl rand -hex 32
   IDEAVAULT_TOKEN=<your-token> docker compose up -d --build
   ```
   The DB persists in the `ideavault-data` volume.
3. On the machine running Caddy (or the same container), add to your Caddyfile:
   ```caddyfile
   ideavault.yourdomain.com {
       reverse_proxy localhost:8090   # or the container's IP if on the docker bridge
   }
   ```
   `docker compose reload` / `caddy reload` after editing. Caddy provisions TLS automatically.
4. Smoke test: `curl -H "Authorization: Bearer <token>" https://ideavault.yourdomain.com/api/ideas`
   should return `{"ideas":[]}`.

## Use the app

1. Open `android/` in Android Studio (it will set up the Gradle wrapper for you), run it
   on your phone/emulator.
2. Settings screen: enter
   - **Backend URL:** `https://ideavault.yourdomain.com`
   - **Backend token:** the `IDEAVAULT_TOKEN` you chose
   - **GitHub PAT:** a fine-grained token with read-only repo access (Settings → Developer
     settings → Fine-grained tokens on github.com)
3. Capture ideas via the **+** button, browse Open/Closed tabs, add follow-up notes,
   close/reopen, and link project ideas to repos once they exist.

## Backups

Cron a nightly copy of the DB file out of the container:
```bash
# e.g. daily, on the Proxmox host or inside the container
docker exec ideavault cp /data/ideavault.db /data/backup-$(date +%F).db
```
Or mount the volume somewhere you already snapshot.