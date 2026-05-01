# RealStream — Wireframes des 6 écrans principaux

> Auteur : Léa Fontaine (UX) — Sprint 2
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

**Règles transversales** :
- Aucun touch target n'est requis (TV uniquement). Focus clavier/D-pad obligatoire.
- Chaque élément focusable expose un `contentDescription` pour TalkBack.
- Aucune action critique sans confirmation (cf. exit dialog Auth).
- Padding écran standard : 48dp (xxl) latéral, 32dp (xl) vertical.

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

## 2. Home Screen

**Route** : `home` — entry point post-login.
**Persona** : Marc (consultation rapide).

### 2.1 Layout

```
┌────────────────────────────────────────────────────────────────────────┐
│                                                                        │
│  RealStream                                                            │
│  (displayMedium 36sp Bold)                                             │
│                                                                        │
│  Connecté : marc_streamer                                              │
│  (titleMedium 18sp, OnSurfaceVariant)                                  │
│                                                                        │
│  ┌──────┐  ┌──────┐  ┌──────┐  ┌──────┐  ┌──────┐  →  →                │
│  │  ★   │  │      │  │      │  │      │  │      │                     │
│  │ Card │  │ Card │  │ Card │  │ Card │  │ Card │                     │
│  │ 240  │  │      │  │      │  │      │  │      │                     │
│  │ ×160 │  │      │  │      │  │      │  │      │                     │
│  └──────┘  └──────┘  └──────┘  └──────┘  └──────┘                     │
│                                                                        │
│            [ TvLazyRow — scroll horizontal D-pad → ]                   │
│                                                                        │
└────────────────────────────────────────────────────────────────────────┘
```

### 2.2 Détail d'une `TorrentCard` (240×160dp)

```
┌──────────────────────────────┐
│  [Prêt]  100%                │  ← StatusBadge + progress (si DOWNLOADING)
│                              │
│  Movie.2026.1080p.BluRay.    │  ← filename, titleMedium, max 3 lignes
│  x265.HEVC-GROUP             │     ellipsis si trop long
│                              │
│  4.7 Go                      │  ← formatBytes, labelSmall, OnSurfaceVariant
└──────────────────────────────┘
```

Au focus : scale 1.05 + border cyan 3dp + elevation 12dp + background `surfaceVariant`.

### 2.3 États

| État | Affichage |
|---|---|
| `Loading` (refresh paging) | Centre : "Chargement…" |
| `Empty` (0 item) | Centre : "Aucun torrent trouvé" |
| `Error` | Centre : "Erreur : <message>" en `Error` |
| `Success` | Liste TvLazyRow avec cards |

### 2.4 Focus order

```
   ★ Card 1  →  Card 2  →  Card 3  →  …  →  Card N
```

Focus initial sur la première card (`★`). D-pad → / ← navigue dans la row. Pas de Up/Down (single row pour V1).

### 2.5 Action

D-pad center sur card → navigue vers `detail/{torrentId}`.

### 2.6 Accessibilité

- Chaque card : `contentDescription = "<filename>, <statut>, <taille>"`
- Contraste filename blanc sur surface : 21:1 — OK WCAG AAA
- StatusBadge : couleur sémantique + texte (jamais couleur seule pour info critique)

---

## 3. Torrent Detail Screen

**Route** : `detail/{torrentId}`
**Persona** : Marc (sélection fichier vidéo).

### 3.1 Layout (état `Success`)

```
┌────────────────────────────────────────────────────────────────────────┐
│                                                                        │
│  ┌── Colonne gauche (320dp) ──┐ ┌── Colonne droite (weight 1) ──────┐  │
│  │                            │ │                                   │  │
│  │  Movie.2026.1080p.BluRay   │ │  Fichiers disponibles             │  │
│  │  (titleLarge 22sp Bold)    │ │  (titleMedium)                    │  │
│  │                            │ │                                   │  │
│  │  Taille : 4.7 Go           │ │  ┌─────────────────────────────┐  │  │
│  │  Statut : Downloaded       │ │  │ ★ Movie.S01E01.mkv          │  │  │
│  │  Progression : 100%        │ │  │   1.2 Go         [▶ Lire]   │  │  │
│  │  Fichiers : 12             │ │  ├─────────────────────────────┤  │  │
│  │                            │ │  │   Movie.S01E02.mkv          │  │  │
│  │                            │ │  │   1.1 Go         [▶ Lire]   │  │  │
│  │                            │ │  ├─────────────────────────────┤  │  │
│  │                            │ │  │   Movie.S01E03.mkv          │  │  │
│  │                            │ │  │   1.3 Go         [▶ Lire]   │  │  │
│  │                            │ │  └─────────────────────────────┘  │  │
│  │                            │ │  [TvLazyColumn — scroll vertical] │  │
│  │  [ Retour ]                │ │                                   │  │
│  └────────────────────────────┘ └───────────────────────────────────┘  │
│                                                                        │
└────────────────────────────────────────────────────────────────────────┘
```

### 3.2 États

| État | Affichage |
|---|---|
| `Loading` | Centre : "Chargement…" |
| `Error` | Centre : message + `[ Retour ]` ★ |
| `Success` (videoFiles vides) | Layout standard, colonne droite : "Aucun fichier vidéo disponible" + focus auto sur `[ Retour ]` ★ |
| `Success` (videoFiles non vides) | Layout standard + focus auto sur 1er fichier ★ |

### 3.3 Focus order (ADR-005)

```
                ┌─────────────────┐
                │  Colonne droite │
                ▼                 ▼
   [ Retour ] ←→ ★ File 1  →  File 2  →  File 3 …
                  ↓     ↑   (TvLazyColumn vertical)
                  File 2
                  ↓     ↑
                  File 3
```

- D-pad → depuis `[ Retour ]` → focus sur 1er fichier (`firstFileFocus`)
- D-pad ← depuis n'importe quel fichier → focus sur `[ Retour ]` (`backButtonFocus`)
- D-pad ↓/↑ dans la colonne fichiers : navigation TvLazyColumn standard

### 3.4 Action

D-pad center sur fichier ou `[▶ Lire]` → navigue vers `player/{link}/{title}`.

### 3.5 Accessibilité

- Chaque InfoRow : `contentDescription = "<label> : <value>"`
- Chaque fichier : `contentDescription = "<filename>, <taille>, bouton lire"`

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
| Home | `FocusableCard`, `StatusBadge` | `Background`, `Surface`, `OnSurfaceVariant` | `displayMedium`, `titleMedium`, `labelSmall` |
| Detail | `FocusableCard`, `PrimaryButton` | `Background`, `Surface` | `titleLarge`, `bodyLarge` |
| Player | (Media3 natif) | `Background` | `titleLarge` |
| Settings *(futur)* | `FocusableCard`, `PrimaryButton` | `Background`, `Surface` | `displayMedium`, `bodyLarge` |
| Search *(futur)* | `FocusableCard` (grid items) | `Background`, `Surface` | `displayMedium`, `titleMedium` |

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
