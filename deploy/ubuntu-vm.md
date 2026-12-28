# Running the backend on a fresh Ubuntu VM (e.g. cj-ideavault)

Ubuntu 22.04/24.04. Two paths — pick one. Path A (Docker) is what the compose file
is written for; Path B (plain binary) avoids Docker entirely.

## 0. One-time setup (either path)

```bash
sudo apt update
sudo apt install -y git
git clone https://github.com/colbyjohnson1994/Idea-Tracker.git
cd Idea-Tracker/backend

# Pick a strong token and remember it (the Android app needs the same one):
TOKEN=$(openssl rand -hex 32); echo "$TOKEN"   # copy this somewhere safe
```

Make sure a DNS A record for your subdomain (e.g. `ideavault.yourdomain.com`) points
at this VM's IP before setting up Caddy, or Let's Encrypt will fail.

## Path A: Docker

```bash
sudo apt install -y docker.io docker-compose-v2
cd Idea-Tracker/backend

# Write the token into a .env file — compose reads it automatically, and this
# avoids sudo's environment-stripping (a variable placed BEFORE sudo is lost):
echo "IDEAVAULT_TOKEN=$TOKEN" | sudo tee .env
sudo docker compose up -d --build
sudo docker compose logs -f    # should print "IdeaVault listening on :8090"
```

The DB persists in the `ideavault-data` volume. With `.env` in place, later restarts
are simply `sudo docker compose up -d`. If you'd rather not keep a `.env` file, you
can pass the variable after sudo instead:
`sudo IDEAVAULT_TOKEN="$TOKEN" docker compose up -d` — note the variable comes AFTER
`sudo`, never before it.

## Path B: plain binary + systemd (no Docker)

```bash
# The go.mod requires Go 1.23; Ubuntu's apt Go is older, so install from the tarball:
wget https://go.dev/dl/go1.23.4.linux-amd64.tar.gz
sudo tar -C /usr/local -xzf go1.23.4.linux-amd64.tar.gz
export PATH=/usr/local/go/bin:$PATH    # add to ~/.bashrc too

cd Idea-Tracker/backend
go mod tidy          # generates go.sum (not committed)
CGO_ENABLED=0 go build -o ideavault .
```

Quick test:

```bash
IDEAVAULT_TOKEN="$TOKEN" ./ideavault
# other terminal:
curl -H "Authorization: Bearer $TOKEN" http://localhost:8090/api/ideas
# expect {"ideas":[]}
```

Production (systemd) — create `/etc/systemd/system/ideavault.service`:

```ini
[Unit]
Description=IdeaVault backend
After=network-online.target

[Service]
WorkingDirectory=/home/YOURUSER/Idea-Tracker/backend
Environment=IDEAVAULT_TOKEN=PASTE_TOKEN_HERE
ExecStart=/usr/local/bin/ideavault
Restart=always
User=YOURUSER

[Install]
WantedBy=multi-user.target
```

Copy the built binary somewhere stable first (`sudo cp ideavault /usr/local/bin/`), then:

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now ideavault
```

## Caddy (either path)

```bash
sudo apt install -y debian-keyring debian-archive-keyring apt-transport-https curl
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' | sudo gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' | sudo tee /etc/apt/sources.list.d/caddy-stable.list
sudo apt update && sudo apt install -y caddy
```

Add to `/etc/caddy/Caddyfile` (see `deploy/Caddyfile.snippet`):

```caddyfile
ideavault.yourdomain.com {
    reverse_proxy localhost:8090
}
```

```bash
sudo caddy validate --config /etc/caddy/Caddyfile
sudo systemctl reload caddy
```

## Verify end-to-end

```bash
curl -H "Authorization: Bearer $TOKEN" https://ideavault.yourdomain.com/api/ideas
# {"ideas":[]}  over TLS = done.
```

Then in the Android app's Settings screen use:
- Backend URL: `https://ideavault.yourdomain.com`
- Backend token: the `$TOKEN` you generated
- GitHub PAT: a fine-grained token with read-only repo access

## Note

The Go code has not been compiled yet (no Go toolchain existed on the dev machine).
The first `go build` / `docker compose up --build` is the real verification — if it
fails, the error will almost certainly be a small fix.