# IdeaVault — Android app

Personal idea-tracking app backed by the self-hosted IdeaVault Go server
(see `../SPEC.md` for the API contract). Kotlin + Jetpack Compose (Material3),
single `:app` module, minSdk 26, targetSdk 35.

## Build

No Gradle wrapper binaries are committed to this repo. To build:

- **Android Studio (easiest):** open the `android/` folder. Studio will
  regenerate the Gradle wrapper and sync the project automatically.
- **Command line:** run once:

  ```
  gradle wrapper --gradle-version 8.7
  ```

  then build with `.\gradlew.bat assembleDebug`.

Requirements: JDK 17, Android SDK with API 35.

## Configuration

1. Open the app → **Settings** (gear icon).
2. Enter:
   - **Backend URL** — e.g. `https://ideas.example.com` (trailing slash is stripped).
   - **Backend token** — the `IDEAVAULT_TOKEN` set on the server.
   - **GitHub token (PAT)** — needed for the repo picker. It requires read
     access to repositories: a fine-grained token with Contents: Read, or a
     classic token with the `repo` scope. The PAT is sent per-request in an
     `X-GitHub-Token` header and is never stored server-side.
3. Tap **Save**.

## Networking note

Cleartext HTTP is **not** enabled (`usesCleartextTraffic` is left off, and
no network-security-config overrides it), so the backend must be reachable
over **HTTPS**. The reference deployment uses Caddy as a reverse proxy with
automatic TLS, so this is the normal path.

## Icon note

The app intentionally ships **no launcher icon image assets** (the manifest
omits `android:icon`), so Android shows the system default icon. Add your own
mipmap later if desired.

## Structure

```
app/src/main/java/com/example/ideavault/
├── MainActivity.kt          # Navigation host (Compose)
├── data/
│   ├── Models.kt            # @Serializable JSON models matching SPEC.md
│   ├── ApiClient.kt         # Typed OkHttp client (no Retrofit)
│   ├── SettingsStore.kt     # SharedPreferences persistence
│   └── IdeaRepository.kt    # Client factory (no DI framework)
└── ui/
    ├── Theme.kt
    ├── Common.kt            # Date formatting, loading/error widgets
    ├── RepoPicker.kt        # Shared repo list + dialog wrapper
    ├── IdeasScreen.kt       # Open/Closed tabs, idea cards, FAB
    ├── NewIdeaScreen.kt     # "Attach to repo" / "New project" tabs
    ├── IdeaDetailScreen.kt  # Edit, notes, close/reopen, delete, link repo
    └── SettingsScreen.kt    # URL + tokens
```

## Flows

- **Ideas list:** Open/Closed tabs; cards show title, kind chip (repo full
  name, or project name + "not a repo yet" hint), body snippet, updated date,
  notes count. Tap → detail. FAB → new idea.
- **New idea:** tab "Attach to repo" loads `GET /api/repos` (spinner while
  loading, search box over repo names) and creates the idea with
  `repo_full_name`. Tab "New project" collects `project_name`. If the GitHub
  token is missing or the repo list fails, a friendly message appears but the
  project tab still works.
- **Detail:** edit title/body → Save (PATCH); add notes (POST); Close/Reopen
  (PATCH status); Delete (confirm dialog); project ideas get "Link to a repo"
  which opens the repo picker dialog and PATCHes `repo_full_name` — the
  project name is kept as history.