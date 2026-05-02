# RealStream — Wireframes des 6 écrans principaux

> Auteur : Léa Fontaine (UX) — Sprint 2 (V1) / Sprint 3 (révision posters TMDB)
> Format : ASCII low-fidelity. Aucune ressource graphique externe.
> Référence : Design System dans `:core:designsystem` (cf. `docs/design/wireframes.md` + `core/designsystem/src/main/kotlin/.../theme/`)
> Public cible : 10-foot UI Android TV, navigation D-pad exclusive (pas de touch).

---

## Conventions communes

| Symbole | Sens |
|---|---|
| `[ Bouton ]` | Élément focusable (focus ring cyan 3dp + scale 1.05) |
| `▶` | Action play / submit |
| `→` `←` `↑` `↓` | Direction D-pad |
| `(LOADING)` `(EMPTY)` `(ERROR)` | États alternatifs |
| `…` | Truncation (TextOverflow.Ellipsis) |
| `★` | Focus initial à l'entrée de l'écran |
| `▓` | Placeholder image (poster non chargé / fallback) |
| `█` | Backdrop image / poster chargé (zone visuelle pleine) |

**Règles transversales** :
- Aucun touch target n'est requis (TV uniquement). Focus clavier/D-pad obligatoire.
- Chaque élément focusable expose un `contentDescription` pour TalkBack.
- Aucune action critique sans confirmation (cf. exit dialog Auth).
- Padding écran standard : 48dp (xxl) latéral, 32dp (xl) vertical.

---

## 0. Stratégie Métadonnées TMDB *(Sprint 3 — nouveau)*

### 0.1 Problème

Real-Debrid ne fournit que `filename` + `bytes` + `links`. Aucun poster, aucun synopsis, aucune info éditoriale (année, genre, rating, casting). Pour offrir une UX type Netflix/Plex, il faut enrichir chaque torrent avec une fiche externe.

### 0.2 Choix de l'API : **TMDB** (recommandé)

| Critère | TMDB | OMDb | Trakt |
|---|---|---|---|
| Coût | Gratuit (clé API requise) | Gratuit ≤ 1000 req/jour | Gratuit avec OAuth |
| Posters HD | ✅ multiples résolutions (w185, w342, w500, original) | ✅ basique (URL Amazon) | ❌ |
| Backdrops 16:9 | ✅ idéal pour Detail TV | ❌ | ❌ |
| Synopsis FR | ✅ (`language=fr-FR`) | ⚠️ EN principalement | ⚠️ |
| Films + séries | ✅ endpoints `/movie` + `/tv` | ✅ unifié | ✅ |
| Recherche par titre | ✅ `/search/multi` | ✅ | ✅ |
| Stabilité / SLA | ⭐⭐⭐ (référence industrie) | ⭐⭐ | ⭐⭐ |
| Rate limit | 50 req / sec / IP | 1000 req / jour | 1000 req / 5 min |

**Recommandation : TMDB.** Justification : meilleur ratio qualité/coût, posters HD multi-résolutions parfaits pour 10-foot UI, backdrops 16:9 disponibles (ce que OMDb ne fournit pas), synopsis FR de qualité, rate limit confortable pour usage perso.

> ⚠️ **À décider avant impl** : possession d'une clé API TMDB (gratuite via inscription `themoviedb.org`). À stocker via `BuildConfig` ou `local.properties` (jamais commit).

### 0.3 Stratégie de matching filename → fiche TMDB

Real-Debrid retourne par exemple :
- Film : `Dune.Part.Two.2024.MULTI.2160p.UHD.BluRay.x265-FRATERNiTY.mkv`
- Série : `Pekin.express.S22E09.VOF.1080p.WEB.AAC2.0.H264-TFA.mkv`
- Anime : `[SubsPlease] Frieren - 28 (1080p) [4F4D2A8B].mkv`

#### Pipeline de parsing

```
filename brut
   ↓
[1] Normalisation : remove tags release group, codecs, qualité
    Tokens à retirer : 1080p, 2160p, 720p, BluRay, WEB, WEBRip,
                       HDTV, x264, x265, HEVC, AAC, DD5.1, MULTI,
                       VOSTFR, VOF, MULTi, REPACK, PROPER, …
                       + tout ce qui suit le dernier `-` (release group)
                       + crochets `[…]` et parenthèses `(…)`
   ↓
[2] Détection pattern série : regex `S(\d{1,2})E(\d{1,2})` (case insensitive)
    → si match : type = SERIE, season = X, episode = Y
                 title = tokens AVANT le pattern
    → sinon : type = FILM, title = tokens, year = regex `(19|20)\d{2}`
   ↓
[3] Cleanup title : remplacer `.` `_` par espace, trim, lowercase
   ↓
[4] Appel TMDB :
    - FILM → /search/movie?query=<title>&year=<year>&language=fr-FR
    - SERIE → /search/tv?query=<title>&language=fr-FR
              puis /tv/{id}/season/{S}/episode/{E} pour le détail épisode
   ↓
[5] Résultat :
    - 1 match exact → cache + retour
    - N matches → prendre le premier (popularité décroissante TMDB)
    - 0 match → fallback : retry sans year, puis sans dernier mot
    - Échec final → MetadataResult.NotFound (poster placeholder)
```

#### Cas particuliers

| Cas | Stratégie |
|---|---|
| Anime fansub `[SubsPlease] Frieren - 28` | Strip `[…]` puis parser `Title - EpNum` (regex `(.+)\s*-\s*(\d{2,3})`). Saison 1 par défaut. |
| Film sans année | Recherche TMDB sans `year`, prendre 1er résultat |
| Pack saison `Breaking.Bad.S01.Complete` | Détecter `S(\d{1,2})(\.Complete)?` sans E → afficher poster série + liste des fichiers comme épisodes |
| Multi-langue VOSTFR / VF / MULTI | Ignoré pour matching (pas un filtre TMDB) |
| 0 match TMDB | Fallback : afficher filename brut + placeholder ▓ générique |

> ⚠️ **Trade-off** : le parsing regex est imparfait (~85-90% de hit rate attendu sur torrents propres, ~60% sur anime fansubs). Acceptable pour V1 — Marcus pourra évaluer une lib externe (`PTN` JavaScript port, `guessit` Python) en V2 si besoin.

### 0.4 Cache et offline

Délégué à Marcus (architecture). Spec UX minimale :
- Une fiche TMDB matchée doit être **persistée** (Room) → pas de re-fetch à chaque scroll Home
- TTL recommandé : 30 jours pour fiches, jamais expirer pour posters téléchargés (immutables)
- Mode offline / TMDB down : afficher `lastKnownPoster` si dispo, sinon placeholder ▓
- Skeleton loading pendant le 1er fetch (cf. états Home / Detail)

### 0.5 Tailles d'images recommandées (10-foot UI)

| Usage | Taille TMDB | Dimension affichage |
|---|---|---|
| Poster card Home (vertical) | `w342` (342×513) | 160×240dp |
| Poster mini liste épisodes | `w185` (185×278) | 80×120dp |
| Backdrop Detail (fullscreen blur) | `w1280` (1280×720) | full screen + overlay sombre 70% |
| Logo titre (optionnel V2) | `w500` PNG transparent | 320×auto dp |

---

## 1. Auth Screen

**Route** : `auth` — entry point si non authentifié.
**Persona** : Lucas (premier usage), Marc (re-login).

### 1.1 État `Polling` (par défaut après chargement initial)

```
┌────────────────────────────────────────────────────────────────────────┐
│                                                                        │
│  ┌─── Card 1 ───────────────────┐  ┌─── Card 2 ───────────────────┐    │
│  │                              │  │                              │    │
│  │  Connectez votre compte      │  │  Connexion rapide            │    │
│  │  Real-Debrid          (cyan) │  │  Scannez avec votre téléphone│    │
│  │                              │  │                              │    │
│  │  Rendez-vous sur :           │  │  ┌──────────────────────┐    │    │
│  │  https://real-debrid.com/dev │  │  │                      │    │    │
│  │                              │  │  │     QR CODE          │    │    │
│  │  Code d'activation           │  │  │   (300×300, cyan)    │    │    │
│  │                              │  │  │                      │    │    │
│  │      A B C 1 2 3             │  │  └──────────────────────┘    │    │
│  │  (mono, 48sp, letterSpace 4) │  │                              │    │
│  │                              │  │  Le scan ouvre la page       │    │
│  │  ⟳ En attente de confirmation│  │  et affiche votre code       │    │
│  │                              │  │                              │    │
│  └──────────────────────────────┘  └──────────────────────────────┘    │
│                                                                        │
└────────────────────────────────────────────────────────────────────────┘
              [Background = MaterialTheme.colorScheme.background]
```

### 1.2 États

| État | Affichage |
|---|---|
| `Loading` (initial) | Spinner cyan centré + "Connexion en cours…" |
| `ShowCode` / `Polling` | Layout split-screen ci-dessus |
| `Error` | Card centrée : message en `Error`, bouton `[ Réessayer ]` ★ |
| `Authenticated` | Navigation auto vers `home`, écran disparaît |

### 1.3 Focus order

L'écran `Auth` n'a **aucun focusable** pendant `Polling` (lecture passive — l'utilisateur scanne le QR avec son téléphone). En `Error`, focus initial sur `[ Réessayer ]` ★.

### 1.4 BackHandler

Pendant `ShowCode` / `Polling` : Back ouvre dialog "Annuler la connexion ?"
- `[ Continuer ]` ★ (focus initial) → ferme le dialog
- `[ Quitter ]` → `activity.finish()`

### 1.5 Accessibilité

- QR Code : `contentDescription = "QR Code Real-Debrid"`
- Code activation : `contentDescription = "Code d'activation : A B C 1 2 3"` (lettre par lettre pour TalkBack)
- Spinner : `contentDescription = "Connexion en cours"` annoncé toutes les 5s
- Contraste : code blanc 21:1 sur surface — OK WCAG AAA

---

## 2. Home Screen *(révisé Sprint 3 — posters TMDB)*

**Route** : `home` — entry point post-login.
**Persona** : Marc (consultation rapide), Lucas (premier usage : doit reconnaître ses films sans lire le filename).

### 2.1 Layout

```
┌──────────────────────────────────────────────────────────────────────────┐
│                                                                          │
│  RealStream                                                              │
│  (displayMedium 36sp Bold)                                               │
│                                                                          │
│  Connecté : marc_streamer                                                │
│  (titleMedium 18sp, OnSurfaceVariant)                                    │
│                                                                          │
│  Ma bibliothèque                                                         │
│  (titleLarge 22sp, OnSurface)                                            │
│                                                                          │
│  ┌────┐  ┌────┐  ┌────┐  ┌────┐  ┌────┐  ┌────┐  →  →                    │
│  │ ★  │  │    │  │    │  │    │  │    │  │    │                        │
│  │████│  │████│  │▓▓▓▓│  │████│  │████│  │████│   ← Posters 160×240dp   │
│  │████│  │████│  │▓▓▓▓│  │████│  │████│  │████│                        │
│  │████│  │████│  │▓▓▓▓│  │████│  │████│  │████│                        │
│  │████│  │████│  │ ?  │  │████│  │████│  │████│                        │
│  │████│  │████│  │▓▓▓▓│  │████│  │████│  │████│                        │
│  │▬▬▬▬│  │    │  │    │  │▬30%│  │    │  │    │   ← Progress bar       │
│  └────┘  └────┘  └────┘  └────┘  └────┘  └────┘                         │
│  Dune    Frieren ?       Pekin   Inception Mr.                           │
│  Part 2  S1E28           Express          Robot                          │
│                                                                          │
│            [ TvLazyRow — scroll horizontal D-pad → ]                     │
│                                                                          │
└──────────────────────────────────────────────────────────────────────────┘
```

### 2.2 Détail d'une `TorrentCard` (160×240dp poster + label dessous)

**Format vertical (ratio 2:3 cinéma) — recommandé.**

```
┌────────────────┐
│ [Prêt]         │  ← StatusBadge top-left, fond semi-transparent (Scrim 50%)
│         100%   │  ← Progress download top-right si DOWNLOADING
│                │
│   ████████     │
│   ████████     │  ← Poster TMDB (w342) cropé center
│   ████████     │     OU placeholder ▓ + icône film/série centré
│   ████████     │     OU initiale du titre si fallback
│   ████████     │
│   ████████     │
│                │
│ ▬▬▬▬▬░░░ 45%   │  ← Watch progress bar 4dp (Primary cyan) — visible si
│                │     watchHistory.progressPercent ∈ ]0, 95[
└────────────────┘
   Dune Part 2      ← Titre TMDB sous la card (titleSmall 14sp, max 2 lignes)
   2024             ← Année (labelSmall 12sp, OnSurfaceVariant)
```

**Variantes d'état visuel** :

| Cas | Rendu visuel |
|---|---|
| Métadonnées chargées + poster OK | Poster réel + titre TMDB + année |
| Métadonnées chargées, no match TMDB | Placeholder ▓ (Surface) + icône `Movie`/`Tv` centré 48dp + filename tronqué (2 lignes max) |
| Loading metadata | Skeleton shimmer (Surface → SurfaceVariant pulse 1.5s) |
| Episode déjà fini (≥ 95%) | Badge "Vu" en bas-droite (overlay Scrim) |
| Reprise en cours (5-94%) | Progress bar cyan visible en bas du poster |
| Jamais lancé | Aucun badge ni progress |

Au focus : scale 1.05 + border cyan 3dp + elevation 12dp. Le **titre dessous passe en Primary cyan** lorsque la card est focus (déjà en place via `tvFocus`).

### 2.3 Pourquoi poster vertical 2:3 plutôt que landscape 16:9 ?

| Critère | Vertical 2:3 (160×240) | Landscape 16:9 (240×135) |
|---|---|---|
| Convention industrie streaming | ✅ Netflix, Disney+, Plex, Jellyfin | ⚠️ surtout pour épisodes / tiles "Continue Watching" |
| Reconnaissance par poster officiel | ✅ TMDB poster = format affiche cinéma | ⚠️ backdrop souvent générique |
| Densité Home (cards visibles à l'écran) | ~7-8 cards en row 1920px | ~6-7 cards |
| Lisibilité titre dessous à 3m | ✅ titre court sous poster | ⚠️ titre dans overlay = contraste à gérer |
| Cohérence avec liste épisodes (mini posters) | ✅ même ratio = composant réutilisable | ❌ |

> **Recommandation Léa : poster vertical 2:3.** Trade-off accepté : on perd la place pour afficher le filename brut sur la card, mais on gagne en reconnaissance immédiate (Lucas voit "Dune" sans lire). Le filename reste visible sur Detail.

### 2.4 États

| État | Affichage |
|---|---|
| `Loading` (refresh paging initial) | Row de 6 skeleton cards shimmer |
| `Empty` (0 torrent Real-Debrid) | Centre : "Aucun torrent trouvé" + illustration |
| `Error` (RD API down) | Centre : "Erreur : <message>" en `Error` + `[ Réessayer ]` ★ |
| `Success` (torrents OK, métadonnées en cours) | Cards visibles avec skeleton individuels par card encore en fetch TMDB |
| `Success` (tout chargé) | Cards complètes avec poster + titre + progress |
| `Partial offline` (TMDB down, Room cache OK) | Cards depuis cache local, badge discret "hors-ligne" en haut de l'écran |

### 2.5 Focus order

```
   ★ Card 1  →  Card 2  →  Card 3  →  …  →  Card N
```

Focus initial sur la première card (`★`). D-pad → / ← navigue dans la row. Pas de Up/Down (single row pour V1 — multi-rows par catégorie en V2 : "Reprendre", "Films", "Séries").

### 2.6 Action

D-pad center sur card → navigue vers `detail/{torrentId}`.

### 2.7 Accessibilité

- Chaque card focusable : `contentDescription = "<titre TMDB ou filename>, <année>, <statut RD>, <progression visionnage si applicable>"`
  - Exemple : "Dune Part Two, 2024, Prêt, vu à 45 pourcent"
  - Si fallback no-match : "Movie.2026.1080p.BluRay.x265, Prêt" (filename verbatim)
- Poster `contentDescription` : `null` (décoratif, déjà annoncé via la card parent)
- Contraste titre blanc sur Background : 21:1 — OK WCAG AAA
- StatusBadge : couleur sémantique + texte (jamais couleur seule)
- Progress bar : doublée par valeur en `contentDescription` (ne pas véhiculer info par couleur seule)
- Skeleton loading : `contentDescription = "Chargement de la fiche"` (annoncé une seule fois par TalkBack)

---

## 3. Torrent Detail Screen *(refonte Sprint 3 — fiche enrichie TMDB)*

**Route** : `detail/{torrentId}`
**Persona** : Marc (lance/reprend rapidement), Lucas (lit le résumé pour décider).

### 3.1 Layout — cas FILM (état `Success`, métadonnées chargées)

```
┌──────────────────────────────────────────────────────────────────────────┐
│██████████████████████████████████████████████████████████████████████████│
│██████████████████████████████████████████████████████████████████████████│
│███████████ Backdrop TMDB w1280 (1280×720) en arrière-plan ███████████████│
│███████████ + overlay Scrim noir 70% sur tout l'écran ████████████████████│
│██████████████████████████████████████████████████████████████████████████│
│  ┌─── Poster (160×240) ───┐                                              │
│  │ ████████               │   DUNE PART TWO                              │
│  │ ████████               │   (displayMedium 36sp Bold OnSurface)        │
│  │ ████████               │                                              │
│  │ ████████               │   2024 · 2 h 46 · ★ 8.3 / 10                 │
│  │ ████████               │   Science-Fiction · Aventure · Drame         │
│  │ ████████               │   (titleMedium 18sp OnSurfaceVariant)        │
│  └────────────────────────┘                                              │
│                                                                          │
│  Paul Atréides s'unit à Chani et aux Fremen pour mener la révolte        │
│  contre ceux qui ont anéanti sa famille. Confronté à un choix entre     │
│  l'amour de sa vie et le destin de l'univers connu, il se bat pour      │
│  empêcher un futur terrible que lui seul peut prévoir…                  │
│  (bodyLarge 16sp OnSurface, max 5 lignes ellipsis)                      │
│                                                                          │
│  ┌──────────────────────────┐  ┌──────────────────┐  ┌────────────────┐ │
│  │ ★ ▶ Reprendre 1:23:45    │  │  Recommencer     │  │   Retour       │ │
│  │   (PrimaryButton cyan)   │  │  (Secondary)     │  │   (Tertiary)   │ │
│  └──────────────────────────┘  └──────────────────┘  └────────────────┘ │
│                                                                          │
│  ▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬░░░░░░░░░░░░ 50%  (progress bar 4dp Primary cyan)      │
│                                                                          │
│  Fichier source : Dune.Part.Two.2024.MULTI.2160p.UHD.BluRay.x265.mkv    │
│  Taille : 28.4 Go · Real-Debrid : Downloaded                            │
│  (labelSmall 12sp OnSurfaceVariant — repliable, debug uniquement)        │
│                                                                          │
└──────────────────────────────────────────────────────────────────────────┘
```

### 3.2 Layout — cas SÉRIE (état `Success`, métadonnées chargées)

```
┌──────────────────────────────────────────────────────────────────────────┐
│██████████████████████████████████████████████████████████████████████████│
│███████████ Backdrop série + overlay Scrim 70% ███████████████████████████│
│██████████████████████████████████████████████████████████████████████████│
│  ┌─── Poster ─────┐                                                      │
│  │ ████████       │  PEKIN EXPRESS                                       │
│  │ ████████       │  Saison 22 · 2024 · ★ 7.8                            │
│  │ ████████       │  Aventure · Téléréalité                              │
│  └────────────────┘                                                      │
│                                                                          │
│  Synopsis série (3 lignes max) — bodyLarge OnSurface                    │
│                                                                          │
│  ┌──────────────────────────┐  ┌──────────────────┐  ┌────────────────┐ │
│  │ ★ ▶ Reprendre S22E09     │  │ Voir épisodes ↓  │  │   Retour       │ │
│  │   à 0:34:12              │  │  (Secondary)     │  │   (Tertiary)   │ │
│  └──────────────────────────┘  └──────────────────┘  └────────────────┘ │
│                                                                          │
│  ─── Épisodes (Saison 22) ──────────────────────────────────────────     │
│                                                                          │
│  ┌─────┐  Épisode 1 — La traversée du désert                       ✓ Vu │
│  │ ▓▓  │  44 min · diffusé le 12/01/2024                                │
│  │ ▓▓  │                                                                │
│  └─────┘                                                                │
│  ┌─────┐  Épisode 2 — Un duo en péril                                ✓ Vu│
│  │ ▓▓  │  43 min                                                        │
│  └─────┘                                                                │
│  ┌─────┐  Épisode 9 — La grande finale                                  │
│  │ ████│  46 min                                                        │
│  │ ████│  ▬▬▬▬▬▬▬▬░░░░░░░░░░░ 38% (en cours)                           │
│  └─────┘                                                                │
│  ┌─────┐  Épisode 10 — Bonus aventures                                  │
│  │ ▓▓  │  52 min                                                        │
│  └─────┘                                                                │
│  ↓ TvLazyColumn scroll vertical                                          │
│                                                                          │
└──────────────────────────────────────────────────────────────────────────┘
```

**Détail d'un item épisode** (poster mini 80×120dp + métadonnées) :

```
┌────────┐  Épisode N — Titre épisode TMDB                  ✓ Vu / ⟳ En cours
│ ▓▓▓▓▓▓ │  durée min · date diffusion (labelSmall OnSurfaceVariant)
│ ▓▓▓▓▓▓ │  ▬▬▬▬▬▬░░░░░░░ XX% (progress bar 3dp si en cours seulement)
│ ▓▓▓▓▓▓ │
└────────┘
```

### 3.3 Logique du bouton principal (Play / Reprendre)

| État WatchHistory | Type | Bouton primary | Bouton secondary |
|---|---|---|---|
| Aucune entrée pour ce film/série | FILM | `[ ▶ Lire ]` | — |
| Entrée existe, position < 95% | FILM | `[ ▶ Reprendre H:MM:SS ]` | `[ Recommencer ]` |
| Entrée existe, position ≥ 95% (`isFinished`) | FILM | `[ ▶ Revoir ]` | — |
| Aucune entrée série | SÉRIE | `[ ▶ Lire S01E01 ]` | `[ Voir épisodes ↓ ]` |
| Entrée existe sur épisode N, position < 95% | SÉRIE | `[ ▶ Reprendre S{S}E{N} à H:MM:SS ]` | `[ Recommencer ]` |
| Dernier épisode vu fini, épisode N+1 dispo | SÉRIE | `[ ▶ Lire S{S}E{N+1} ]` (next-up) | `[ Voir épisodes ↓ ]` |
| Tous épisodes vus | SÉRIE | `[ ▶ Revoir S01E01 ]` | `[ Voir épisodes ↓ ]` |

> Le calcul "next-up" se base sur `WatchHistoryRepository` + tri lexicographique des fichiers vidéo détectés comme épisodes (`SXXEYY`).

### 3.4 États

| État | Affichage |
|---|---|
| `Loading torrent` | Centre : skeleton card + "Chargement du torrent…" |
| `Loading metadata` (torrent OK, TMDB en cours) | Layout complet **sans** backdrop ni poster (placeholder ▓), titre = filename, bouton `[ ▶ Lire ]` actif (on peut lancer même sans métadonnées) |
| `Success metadata` | Layout 3.1 ou 3.2 selon film/série |
| `Metadata not found` (no match TMDB) | Layout dégradé : pas de backdrop, poster ▓ + icône, titre = filename nettoyé, pas de synopsis ("Aucune fiche disponible"), bouton `[ ▶ Lire ]` quand même actif |
| `Error torrent` (RD API down) | Centre : message + `[ Retour ]` ★ |
| `Success` (videoFiles vides) | Layout standard, message "Aucun fichier vidéo disponible", focus auto sur `[ Retour ]` ★ |
| `Offline` (cache TMDB hit) | Layout normal + bandeau discret "Hors-ligne — fiche en cache" |

### 3.5 Focus order

#### Cas FILM
```
                ★ [ ▶ Lire / Reprendre ]  →  [ Recommencer ]  →  [ Retour ]
                       ↑↓ (boutons sur même row, navigation horizontale)
```

Focus initial sur le bouton principal (Play/Reprendre). D-pad → pour Recommencer, encore → pour Retour. D-pad ← inverse.

#### Cas SÉRIE
```
                ★ [ ▶ Reprendre S22E09 ]  →  [ Voir épisodes ↓ ]  →  [ Retour ]
                       ↓
                       Épisode 1
                       ↓ ↑
                       Épisode 2
                       ↓ ↑
                       Épisode 9 ← (focus auto sur "en cours" si présent, sinon premier non-vu)
                       …
```

- Focus initial sur bouton primaire `[ ▶ Reprendre ]` ★
- D-pad ↓ depuis ce bouton → focus sur l'épisode "smart-default" (en cours > prochain non-vu > premier épisode)
- D-pad ↑ depuis liste épisodes → revient au bouton primary
- `[ Voir épisodes ↓ ]` (secondary) = raccourci scroll instantané vers la liste (autoFocus sur smart-default)

### 3.6 Action

- D-pad center sur `[ ▶ Reprendre ]` → navigue vers `player/{link}/{title}` avec `resumePosition` du WatchHistory
- D-pad center sur `[ Recommencer ]` → dialog confirmation `[ Annuler ★ ] [ Recommencer ]` → si confirmé, navigue vers Player avec `resumePosition=0`
- D-pad center sur épisode → navigue vers Player pour cet épisode (avec resume si historique existe)
- D-pad center sur `[ Retour ]` → `popBackStack()` vers Home

### 3.7 Accessibilité

- Backdrop : `contentDescription = null` (décoratif). Le titre/synopsis dans l'overlay porte l'info.
- Poster : `contentDescription = null` (déjà annoncé via le titre).
- Titre + métadonnées : groupés avec `Modifier.semantics(mergeDescendants = true)` → TalkBack annonce une seule fois "Dune Part Two, 2024, 2 heures 46 minutes, note 8.3 sur 10, Science-Fiction Aventure Drame".
- Synopsis : annoncé tel quel par TalkBack en lecture, `LiveRegion = Polite`.
- Bouton `[ ▶ Reprendre 1:23:45 ]` : `contentDescription = "Reprendre la lecture à 1 heure 23 minutes 45 secondes"`.
- Bouton `[ Recommencer ]` : `contentDescription = "Recommencer depuis le début"`.
- Item épisode : `contentDescription = "Épisode {N}, {titre}, durée {min} minutes, {état: vu / en cours à X pourcent / non vu}"`.
- État "Vu" / "En cours" : doublé par icône (`Check` / `PlayArrow`) + texte (jamais couleur seule).
- Contraste sur backdrop : overlay Scrim noir 70% obligatoire → garantit ≥ 7:1 pour le texte blanc même sur backdrop clair (vérifié via `AccessibilityContrastTest`).

### 3.8 Indicateurs visuels d'état épisode

| État | Indicateur | Tokens DS |
|---|---|---|
| Non vu | Aucun badge, opacité poster 100% | — |
| En cours (5-94%) | Progress bar 3dp sous le poster mini + label "⟳ En cours" + pourcentage | `Primary` cyan (bar), `OnSurfaceVariant` (label) |
| Vu (≥ 95%) | Badge `✓ Vu` à droite + opacité poster réduite à 60% | `Success` (badge texte), `OnSurfaceVariant` |
| Diffusion future (épisode TMDB pas encore sorti, fichier RD absent) | Item grisé + label "À venir le DD/MM" | `OnSurfaceVariant` 50% |

> Choix design : on **n'utilise PAS la couleur seule** pour signaler l'état (cf. WCAG 1.4.1). Toujours icône + texte + couleur en triple redondance.

---

## 4. Player Screen

**Route** : `player/{link}/{title}`
**Persona** : Marc (consommation vidéo).

### 4.1 Layout (état `Ready`)

```
┌────────────────────────────────────────────────────────────────────────┐
│                                                                        │
│                                                                        │
│                        ┌──────────────────┐                            │
│                        │                  │                            │
│                        │   ExoPlayer      │                            │
│                        │   PlayerView     │                            │
│                        │   (full screen)  │                            │
│                        │                  │                            │
│                        └──────────────────┘                            │
│                                                                        │
│  ─────────────────────────────────────────────────────────────         │
│   00:23:45              ━━━━●─────────              01:42:30           │
│                                                                        │
│   [ ⏪ ]  [ ⏯ ]  [ ⏩ ]  [ 🔊 ]  [ 🎬 ]                              │
│   (controls Media3 par défaut, focus auto sur ⏯)                       │
└────────────────────────────────────────────────────────────────────────┘
```

Les controls Media3 PlayerView sont natifs, pas de re-design en V1.

### 4.2 États

| État | Affichage |
|---|---|
| `Loading` | Centre : "Chargement de « <title> »…", titleLarge |
| `Ready` / `Idle` | PlayerView fullscreen + controls auto-hide |
| `Error` (canRetry=true) | Centre : message en `Error` + `[ Réessayer ]` ★ |
| `Error` (canRetry=false) | Centre : message + auto-back après 3s |
| `Ended` | Auto-navigate back vers `detail` |

### 4.3 Focus order

Au démarrage : focus sur `[ ⏯ ]` (Play/Pause). D-pad → / ← entre les controls. D-pad ↑ : show controls. D-pad ↓ : hide controls. Back : exit player.

### 4.4 Accessibilité

- PlayerView : `contentDescription = "Lecteur vidéo : <title>"`
- Auto-hide controls après 5s d'inactivité
- Annonces TalkBack sur changements d'état (play/pause/seek)

---

## 5. Settings Screen *(à implémenter — Sprint 3)*

**Route** : `settings`
**Persona** : Marc (gestion compte).

### 5.1 Layout

```
┌────────────────────────────────────────────────────────────────────────┐
│                                                                        │
│  Paramètres                                                            │
│  (displayMedium 36sp Bold)                                             │
│                                                                        │
│  ┌─── Section Compte ─────────────────────────────────────────────┐    │
│  │                                                                │    │
│  │  Compte connecté                                               │    │
│  │  marc_streamer (Premium jusqu'au 2026-12-31)                   │    │
│  │                                                                │    │
│  │  ★ [ Se déconnecter ]                                          │    │
│  │                                                                │    │
│  └────────────────────────────────────────────────────────────────┘    │
│                                                                        │
│  ┌─── Section Lecteur ────────────────────────────────────────────┐    │
│  │                                                                │    │
│  │    [ Qualité par défaut : Auto ▼ ]                             │    │
│  │    [ Sous-titres par défaut : Désactivés ▼ ]                   │    │
│  │                                                                │    │
│  └────────────────────────────────────────────────────────────────┘    │
│                                                                        │
│  ┌─── Section À propos ───────────────────────────────────────────┐    │
│  │                                                                │    │
│  │  RealStream v1.0                                               │    │
│  │    [ Mentions légales ]                                        │    │
│  │    [ Conditions d'utilisation ]                                │    │
│  │                                                                │    │
│  └────────────────────────────────────────────────────────────────┘    │
└────────────────────────────────────────────────────────────────────────┘
```

### 5.2 Focus order

```
  ★ [ Se déconnecter ]
        ↓
  [ Qualité par défaut ]
        ↓
  [ Sous-titres par défaut ]
        ↓
  [ Mentions légales ]
        ↓
  [ Conditions d'utilisation ]
```

### 5.3 Action critique : Déconnexion

Click sur `[ Se déconnecter ]` → dialog de confirmation :

```
┌─────────────────────────────────────┐
│  Se déconnecter ?                   │
│  Votre compte sera oublié.          │
│                                     │
│   [ Annuler ★ ]   [ Confirmer ]    │
└─────────────────────────────────────┘
```

Focus initial sur `[ Annuler ]` (sécurité contre clicks accidentels).

### 5.4 États

| État | Affichage |
|---|---|
| `Loading` | "Chargement…" |
| `Loaded` | Layout complet |
| `LoggingOut` | Spinner sur `[ Se déconnecter ]` |
| `LoggedOut` | Navigate to `auth` |

---

## 6. Search Screen *(à implémenter — Sprint 4)*

**Route** : `search`
**Persona** : Marc (découverte de torrents).

⚠️ V1 : recherche dans la liste des torrents Real-Debrid existants (pas de scraping de tracker externe pour des raisons légales).

### 6.1 Layout

```
┌────────────────────────────────────────────────────────────────────────┐
│                                                                        │
│  Rechercher                                                            │
│  (displayMedium)                                                       │
│                                                                        │
│  ┌─── Champ de recherche ────────────────────────────────────────┐     │
│  │                                                               │     │
│  │  ★ [Q : tap pour saisir...                                  ] │     │
│  │      (TV InputField, ouvre clavier on-screen TV)              │     │
│  │                                                               │     │
│  └───────────────────────────────────────────────────────────────┘     │
│                                                                        │
│  ─── Résultats (X torrents) ──────────────────────────────────────     │
│                                                                        │
│  ┌──────┐  ┌──────┐  ┌──────┐  ┌──────┐                                │
│  │ Card │  │ Card │  │ Card │  │ Card │                                │
│  └──────┘  └──────┘  └──────┘  └──────┘                                │
│                                                                        │
│  [ TvLazyVerticalGrid 4 colonnes, scroll vertical ]                    │
│                                                                        │
└────────────────────────────────────────────────────────────────────────┘
```

### 6.2 Focus order

```
  ★ [ Champ recherche ]
        ↓
  Card 1  →  Card 2  →  Card 3  →  Card 4
    ↓
  Card 5  →  Card 6  →  Card 7  →  Card 8
    …
```

### 6.3 États

| État | Affichage |
|---|---|
| `Empty` (pas de query) | Champ vide + "Tapez pour rechercher dans vos torrents" centré |
| `Searching` | Spinner sous le champ |
| `Results` | Grid des résultats |
| `NoResults` | "Aucun résultat pour <query>" centré |

### 6.4 Accessibilité

- Champ : `contentDescription = "Rechercher dans mes torrents"`
- Annonce live region : "<X> résultats trouvés" après chaque query
- Debounce 300ms entre saisie et requête (évite flood TalkBack)

---

## Synthèse — Composants DS utilisés par écran

| Écran | DS Components | Tokens couleurs | Tokens typo |
|---|---|---|---|
| Auth | `tvFocus`, `PrimaryButton` | `Surface`, `Primary`, `Error` | `headlineLarge`, `displayLarge` (mono) |
| Home *(rev. Sprint 3)* | `FocusableCard`, `StatusBadge`, **`PosterImage`** *(à créer)*, **`WatchProgressBar`** *(à créer)*, **`SkeletonShimmer`** *(à créer)* | `Background`, `Surface`, `SurfaceVariant`, `OnSurfaceVariant`, `Primary`, `Scrim` | `titleSmall`, `labelSmall`, `displayMedium` |
| Detail *(rev. Sprint 3)* | `FocusableCard`, `PrimaryButton`, `SecondaryButton`, **`BackdropImage`** *(à créer)*, **`PosterImage`**, **`EpisodeRow`** *(à créer)*, **`WatchProgressBar`** | `Background`, `Surface`, `Scrim` (overlay 70%), `Primary`, `Success`, `OnSurface`, `OnSurfaceVariant` | `displayMedium`, `titleLarge`, `titleMedium`, `bodyLarge`, `labelSmall` |
| Player | (Media3 natif) | `Background` | `titleLarge` |
| Settings *(futur)* | `FocusableCard`, `PrimaryButton` | `Background`, `Surface` | `displayMedium`, `bodyLarge` |
| Search *(futur)* | `FocusableCard` (grid items), `PosterImage` | `Background`, `Surface` | `displayMedium`, `titleMedium` |

### Nouveaux composants DS à créer (Sprint 3)

| Composant | Localisation | Spec |
|---|---|---|
| `PosterImage` | `:core:designsystem` | `@Composable PosterImage(url: String?, fallbackTitle: String, modifier, contentScale = Crop)`. Charge via Coil, gère placeholder ▓ + icône + initiale en fallback, supporte 3 tailles (`Small 80×120`, `Medium 160×240`, `Large 240×360`). |
| `BackdropImage` | `:core:designsystem` | `@Composable BackdropImage(url: String?, modifier)`. Image plein écran ratio 16:9, overlay Scrim noir 70% intégré, fallback = couleur Surface unie. |
| `WatchProgressBar` | `:core:designsystem` | `@Composable WatchProgressBar(progressPercent: Int, modifier, height: Dp = 3.dp)`. Linear progress Primary cyan sur fond Surface 30%. Hidden si 0% ou ≥ 95%. |
| `SkeletonShimmer` | `:core:designsystem` | Shimmer animé 1.5s loop, gradient Surface→SurfaceVariant→Surface. Variants : `PosterSkeleton`, `TextLineSkeleton`. |
| `EpisodeRow` | `:feature:torrents` (composant local) | Row poster mini + titre + durée + état (vu/en cours/non vu). Focusable. |

---

## Validation accessibilité (WCAG 2.1 AA)

Tous les écrans respectent :

- ✅ Contraste texte : ≥ 4.5:1 (texte normal), ≥ 3:1 (texte large ≥ 18sp Bold)
- ✅ Focus indicator : border 3dp + scale 1.05 + elevation (visibles à 3m)
- ✅ Navigation D-pad complète (aucun élément interactif inaccessible)
- ✅ ContentDescription sur tous focusables
- ✅ Pas d'info véhiculée par couleur seule (toujours doublée par texte/icône)
- ✅ Animations < 5s (pas de mouvement infini hors loaders dédiés)

Les couleurs du Design System sont validées par `AccessibilityContrastTest.kt` (5 tests JUnit dans `:core:designsystem`).

---

## Hors scope V1

- Recommandations / mise en avant éditoriale
- Multi-comptes / switcher de profil
- Téléchargement local (offline)
- Casting Chromecast / DLNA
- Listes de lecture personnalisées
- Mode enfants / contrôle parental

À planifier dans la roadmap post-V1.
