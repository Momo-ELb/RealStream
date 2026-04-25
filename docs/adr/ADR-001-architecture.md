# ADR-001 — Clean Architecture + MVVM pour RealStream Android TV

**Statut** : Accepté | **Auteur** : Marcus Weber | **Date** : 2026-04-25

---

## Contexte

RealStream est une application Android TV qui combine des appels réseau (API Real-Debrid), un cache local (Room), un player vidéo (ExoPlayer), et plusieurs écrans Compose TV. Il faut une architecture qui permette de tester chaque couche indépendamment et de faire évoluer les features sans régression.

## Décision

Adoption de **Clean Architecture** avec **MVVM** en couche présentation, organisée en **multi-modules Gradle**.

## Structure des couches

```
┌─────────────────────────────────┐
│  Presentation (feature modules) │  ViewModels + Compose UI
│  MVVM — StateFlow + UiState     │
├─────────────────────────────────┤
│  Domain (:core:domain)          │  Use Cases + Repository interfaces
│  Pure Kotlin — 0 dép Android    │
├─────────────────────────────────┤
│  Data (:core:data)              │  Repository impls + Room + DataStore
│  Network (:core:network)        │  Retrofit + DTOs + Interceptors
└─────────────────────────────────┘
```

## Modules Gradle

| Module | Type | Dépend de |
|---|---|---|
| `:app` | application | tous les feature modules |
| `:core:domain` | library (pure Kotlin) | rien |
| `:core:network` | library | `:core:domain` |
| `:core:data` | library | `:core:domain`, `:core:network` |
| `:feature:auth` | library | `:core:domain`, `:core:data` |
| `:feature:torrents` | library | `:core:domain`, `:core:data` |
| `:feature:player` | library | `:core:domain`, `:core:data` |

## Convention de nommage

- `XxxViewModel` — expose `StateFlow<XxxUiState>`
- `XxxUiState` — sealed class (Loading, Success, Error, Empty)
- `XxxRepository` — interface dans `:core:domain`
- `XxxRepositoryImpl` — implémentation dans `:core:data`
- `XxxUseCase` — classe `operator fun invoke()` dans `:core:domain`
- `XxxScreen` — Composable racine dans `:feature:xxx`

## Règle absolue

**`:core:domain` ne doit avoir aucune dépendance Android** (pas d'import `android.*`). C'est du Kotlin pur, testable avec JUnit sans émulateur.

## Trade-offs

| | Avantages | Inconvénients |
|---|---|---|
| Clean Architecture | Testabilité maximale, découplage fort | Boilerplate (mappers, interfaces) |
| MVVM vs MVI | Moins de boilerplate, StateFlow natif | Moins adapté aux flux complexes multi-événements |
| Multi-modules | Compilation incrémentale, isolation forte | Setup initial plus long |

## Alternatives rejetées

- **MVI** : plus adapté aux apps avec beaucoup d'events asynchrones complexes (non nécessaire ici)
- **Mono-module** : simple mais compilation lente, couplage fort
