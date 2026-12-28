# Proxmox deployment notes

Recommended: a dedicated LXC container (unprivileged) on your Proxmox node.

- Resources: 1 vCPU, 512 MB RAM, 4 GB disk. IdeaVault + SQLite is tiny.
- Install Docker inside the LXC (enable nesting=1 on the container), or simply build the
  Go binary with CGO_ENABLED=0 and run it directly — either works.
- Keep the data volume mounted from persistent storage so container rebuilds don't lose
  ideas.

If you'd rather not run Docker at all inside LXC:

```bash
# on the host or inside the LXC, after `go build`
IDEAVAULT_TOKEN=<token> ./ideavault
# listens on :8090, DB at ./data/ideavault.db
```

Then point Caddy at it (see Caddyfile.snippet). A systemd unit is optional but nice:
runs as a non-root user, `Restart=always`.