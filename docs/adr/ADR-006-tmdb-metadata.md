# ADR-006 — Architecture du module `:core:metadata` (TMDB)

**Statut** : Accepté | **Auteur** : Marcus Weber | **Date** : 2026-05-02

---

## Contexte

Real-Debrid n'expose **aucune métadonnée** (poster, synopsis, rating, durée). Pour enrichir l'UX (cf. wireframes Léa § 0–3), on intègre **TMDB API v3** (gratuit, posters HD, multilingue, support film + série).

Inputs disponibles côté RD : `filename` (ex. `Pekin.express.S22E09.VOF.1080p.WEB.AAC2.0.H264-TFA.mkv`) + `bytes` + `id`. À transformer en fiche TMDB.

---

## Décision

### 1. Module dédié `:core:metadata`

Isolement des responsabilités TMDB (parsing filename, API client, cache). Aucune dépendance circulaire avec `:core:data` ou `:feature:*`. Exposé via `MetadataRepository` (interface dans `:core:domain`).

```
:core:metadata
├── parser/FilenameParser.kt        — regex titre/année/saison/épisode
├── api/TmdbApiService.kt           — Retrofit
├── dto/Tmdb*Dto.kt                 — DTOs Gson
├── repository/TmdbMetadataRepositoryImpl.kt
└── di/MetadataModule.kt            — Hilt
```

### 2. Stack technique

| Concern | Choix | Justification |
|---|---|---|
| HTTP client | Réutilise OkHttp/Retrofit existants | DRY, mutualise interceptors |
| Authentification TMDB | Query param `api_key` (v3) | Plus simple que v4 Bearer pour notre usage read-only |
| Clé API | `BuildConfig.TMDB_API_KEY` lu depuis `local.properties`, ou la variable d'environnement `TMDB_API_KEY` en CI | Jamais committée (gitignored, secret GitHub) |
| Cache mémoire HTTP | OkHttp `Cache(File, 10 MB)` | Réduit appels réseau, partagé dans le module |
| Cache DB métadonnées | **Pas en V1** — Coil cache les images, OkHttp cache les JSON | Évite over-engineering |
| Images | Coil 2.7 (déjà dans le projet) | Loading + placeholder + memory/disk cache natif |
| Parsing filename | Regex Kotlin pure JVM | Testable sans Android, JVM unit tests rapides |

### 3. Stratégie de matching filename → TMDB

Pipeline déterministe :

1. **Cleanup** : retirer extensions, tags release (1080p, BluRay, x264, H264, HEVC, REPACK, ...), groupes (`-XXXX`, `[XXXX]`)
2. **Détection type** :
   - Pattern série : `S\d{1,2}E\d{1,3}` (insensible à la casse) → série
   - Sinon : film
3. **Extraction** :
   - Titre = ce qui reste avant le marqueur saison ou année
   - Saison/Épisode = parsing direct du pattern série
   - Année (si présente) = `\b(19|20)\d{2}\b` après le titre
4. **Recherche TMDB** :
   - Film : `GET /search/movie?query=<titre>&year=<année>&language=<langue de l'app>`
   - Série : `GET /search/tv?query=<titre>&first_air_date_year=<année>&language=<langue de l'app>`
5. **Sélection** : premier résultat (TMDB trie par popularité). En V1 on ne fait pas de fuzzy matching fancy.
6. **Si série + besoin épisode précis** : `GET /tv/{tv_id}/season/{season_number}` puis filtrer par `episode_number`

### 4. Cas d'erreur et fallback

| Cas | Stratégie |
|---|---|
| Pas de match TMDB | Card = placeholder cyan avec icône film/tv + filename brut |
| Réseau down | Coil sert depuis cache, sinon placeholder |
| TMDB rate limit (50 req/sec) | OkHttp `RateLimitInterceptor` (V2 si besoin), V1 = pas de problème vu le volume |
| Parser ne reconnaît rien | Type = film, titre = filename complet sans extension |
| Anime fansubs (`[GRP] Title - 01`) | Regex spécifique : `\[(.+?)\]\s*(.+?)\s*-\s*(\d+)` traité comme série S01E{X} |

### 5. Performance et UX

- **Lazy fetching** : la lookup TMDB se fait au moment où la card devient visible (mécanisme à définir côté ViewModel — `LaunchedEffect(itemKey)` par exemple)
- **Skeleton shimmer** : pendant le fetch (cf. wireframes), pour ne pas voir un placeholder vide
- **Coil ImageRequest** : `crossfade(300ms)` pour éviter le pop visuel

### 6. Sécurité

- Clé API jamais en clair dans le repo (BuildConfig depuis `local.properties` non commit)
- TMDB n'expose pas de PII utilisateur, pas de RGPD à craindre
- HTTPS uniquement (tmdb v3 force HTTPS)

---

## Alternatives évaluées

| Option | Pourquoi rejetée |
|---|---|
| **OMDb API** | Limite 1000 req/jour gratuit, posters basse résolution |
| **Trakt API** | Auth OAuth supplémentaire, complexe pour le user, focus surtout sur tracking pas métadonnées |
| **TVDB** | Requiert clé payante, qualité variable |
| **JustWatch** | Pas d'API publique stable |
| **Auto-fetch IMDB scraping** | Fragile, ToS-violation, latence |

---

## Conséquences

**Positif** :
- UX considérablement améliorée (posters + summary)
- Code isolé dans son module, testable
- Cache OkHttp + Coil donne une bonne expérience offline

**Négatif** :
- Dépendance externe (TMDB peut tomber, mais Coil + OkHttp cache mitigent)
- L'utilisateur doit fournir une clé TMDB personnelle (acceptable pour app non-distribuée)
- Filename parsing imparfait pour les cas exotiques — tolérable car fallback gracieux

---

## Tâches concrètes (Jordan)

Voir issue GitHub #8 — découpage en 3 phases (backend foundation / Home posters / Detail enriched).
