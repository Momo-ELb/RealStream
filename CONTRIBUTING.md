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
