# ADR-002 — Stack technique et librairies

**Statut** : Accepté | **Auteur** : Marcus Weber | **Date** : 2026-04-25

---

## Décisions et justifications

### UI — Jetpack Compose for TV

**Choix** : `androidx.tv:tv-material:1.0.0` + `androidx.tv:tv-foundation:1.0.0`

Compose TV fournit des composants optimisés D-pad (focus management, halo de sélection, `TvLazyRow`, `TvLazyVerticalGrid`) avec le même paradigme Compose que le reste de l'app. Leanback (l'alternative XML) est en maintenance et décourage de nouveaux développements.

### Réseau — Retrofit 2 + OkHttp 4

**Choix** : `retrofit:2.11.0` + `okhttp-bom:4.12.0`

Interface déclarative via annotations, gestion d'erreurs propre avec `Response<T>`, intercepteur d'authentification Bearer. Gson comme convertisseur (léger, suffisant pour l'API RD).

### Player — Media3 / ExoPlayer

**Choix** : `media3-exoplayer:1.4.1` + `media3-exoplayer-hls` + `media3-exoplayer-dash`

ExoPlayer supporte nativement HLS, DASH, MP4, MKV. Media3 unifie l'API (session, UI). Intégration Compose via `AndroidView`.

### Injection de dépendances — Hilt

**Choix** : `hilt-android:2.51.1`

Hilt est la solution officielle Android DI. Annotations simples (`@HiltViewModel`, `@Singleton`, `@Module`). Alternative Koin rejetée (moins idiomatique avec ViewModels Android).

### Base de données locale — Room

**Choix** : `room-runtime:2.6.1` avec KSP

Cache des métadonnées torrents et historique de lecture. Paging 3 intégré via `room-paging`. KSP (au lieu de KAPT) pour une compilation 2x plus rapide.

### Stockage sécurisé — EncryptedSharedPreferences

**Choix** : `security-crypto:1.1.0-alpha06`

Stockage des tokens OAuth2 chiffré via AndroidKeyStore. Alternative DataStore Encrypted non encore stable.

### Pagination — Paging 3

**Choix** : `paging-runtime:3.3.2` + `paging-compose:3.3.2`

L'API Real-Debrid pagine les résultats `/torrents`. Paging 3 gère le chargement progressif, les états (loading/error/empty) et s'intègre nativement avec Room et Compose.

### Images — Coil

**Choix** : `coil-compose:2.7.0`

Chargement asynchrone d'images avec cache mémoire/disque, intégration native Compose, support des placeholders.

### Async — Coroutines + Flow

**Choix** : `kotlinx-coroutines-android:1.8.1`

Standard Kotlin pour l'asynchrone. `StateFlow` pour les états UI, `Flow` pour les streams de données (torrents, player state).

## Versions complètes

```toml
kotlin          = "2.0.21"
ksp             = "2.0.21-1.0.28"
composeBom      = "2024.12.01"
composeTV       = "1.0.0"
hilt            = "2.51.1"
room            = "2.6.1"
retrofit        = "2.11.0"
okhttp          = "4.12.0"
media3          = "1.4.1"
coroutines      = "1.8.1"
paging          = "3.3.2"
coil            = "2.7.0"
datastore       = "1.1.2"
securityCrypto  = "1.1.0-alpha06"
```
