# Contributing to RealStream

## Branch Strategy (GitFlow)

| Branch | Purpose |
|---|---|
| `main` | Production — protected, merge via PR only |
| `develop` | Integration — all features merge here first |
| `feature/*` | New features (e.g. `feature/auth-oauth2`) |
| `fix/*` | Bug fixes (e.g. `fix/player-buffering`) |
| `release/*` | Release preparation |

## Commit Conventions (Conventional Commits)

```
feat: add torrent list screen
fix: handle 401 token refresh during playback
refactor: extract UnrestrictLinkUseCase
test: add AuthViewModel unit tests
chore: update Retrofit to 2.11.0
```

## Definition of Done

A task is done when:
- [ ] Code reviewed and approved by all required agents
- [ ] Unit tests written and passing
- [ ] No lint warnings
- [ ] KDoc on all public interfaces
- [ ] PR size < 400 lines (split otherwise)

## Code Standards

- **Language**: Kotlin first, no Java in new code
- **Formatting**: ktlint (enforced in CI)
- **Architecture**: respect Clean Architecture layers — no Android imports in `:core:domain`
- **Naming**: `XxxViewModel`, `XxxRepository`, `XxxUseCase`, `XxxScreen`

## Review Process

Every PR must be reviewed by:
- **Alex** (Team Lead): code standards, DoD, commit quality
- **Marcus** (Architect): architecture compliance, performance
- **Léa** (UX): UI/UX conformance with wireframes, D-pad navigation
- **Sarah** (Project Lead): feature completeness vs PRD

All reviewers must approve before merge.

## Daily Workflow

**Start a new task** :
```bash
git checkout develop
git pull origin develop
git checkout -b feature/<task-name>     # or fix/<bug-name>
```

**Finish a task** :
```bash
./gradlew lint testDebugUnitTest        # CI checks locally
git push -u origin feature/<task-name>
gh pr create --base develop             # PR to develop, NOT main
```

**Release sprint** (merge `develop` → `main`) :
```bash
git checkout main
git pull origin main
git merge --no-ff develop
git tag -a v<sprint>.0 -m "Sprint <N> release"
git push origin main --tags
```

⚠️ **Never push directly to `main` or `develop`.** All changes go through PR.

## CI/CD Triggers

| Workflow | Trigger | Purpose |
|---|---|---|
| `pr-check.yml` | PR to `main`/`develop` | Lint + build APK debug |
| `sonarqube.yml` | PR to `main`/`develop` | JVM unit tests with coverage + SonarQube quality gate |
| `e2e.yml` | PR to `main`/`develop` that touches the app | End-to-end tests on Android TV and phone emulators, then a real self-update of the release APK |
| `security.yml` | PR, push to `main`, every Monday | Secrets, dependencies, release APK |
| `libraries.yml` | Push to `main`/`develop` that changes a Gradle file, every Monday and Thursday | Fills the library cache read by all the others |
| `codeql.yml` | PR, push to `main`/`develop` (reference for Code scanning), every Monday | CodeQL |
| `release.yml` | Push tag `v*` | Build signed release APK + GitHub Release, then offer it to installed apps (`update.json`) |

## Branch Protection Rules (to apply on GitHub UI)

Go to **Settings → Branches → Add rule** for both `main` and `develop` :

**For `main`** (production) :
- ✅ Require a pull request before merging
- ✅ Require approvals : 1 minimum
- ✅ Require status checks to pass : `lint-and-test`
- ✅ Require branches to be up to date before merging
- ✅ Do not allow bypassing the above settings
- ✅ Restrict deletions

**For `develop`** (integration) :
- ✅ Require a pull request before merging
- ✅ Require status checks to pass : `lint-and-test`
- ✅ Restrict deletions

**Default branch on GitHub** : set to `develop` (PRs target it by default).
