# ADR-004 — Pipeline de streaming et architecture Player

**Statut** : Accepté | **Auteur** : Marcus Weber | **Date** : 2026-04-25

---

## Pipeline de streaming

```
Sélection fichier
       │
       ▼
GET /torrents/{id}/info
→ TorrentInfo.links[] (liens originaux)
       │
       ▼
POST /unrestrict/link  { link: originalLink }
→ UnrestrictedLink { download, filename, filesize, mimeType }
       │
       ▼
Media3 MediaItem.fromUri(download)
       │
       ▼
ExoPlayer.prepare() → play()
```

## Formats supportés

| Format | Méthode | Notes |
|---|---|---|
| MP4, WebM | Direct | Natif ExoPlayer |
| MKV | Via RD transcoding | RD convertit en MP4 streamable |
| HLS (.m3u8) | `media3-exoplayer-hls` | Pour les streams adaptatifs |
| DASH (.mpd) | `media3-exoplayer-dash` | Pour la qualité adaptative |

## États du lecteur

`PlayerUiState` : `Loading`, `Ready(streamUrl, resumeAtMs)`, `Error(message)`, `UpNext` (la vidéo est finie, la suivante est
annoncée) et `Ended`. Ce qui s'affiche à côté (titre, épisodes voisins) est dans `nowPlaying` et arrive quand il peut : la
lecture n'attend pas TMDB.

## Reprise de lecture

La position est enregistrée dans Room toutes les 10 s pendant la lecture, en quittant le lecteur et en quittant l'app. Une
vidéo est « commencée » après 2 minutes ou 3 %, et vue à 95 %. Elle repart alors du début.

## Télécommande

`PlayerView` n'affiche que l'image et les sous-titres ; les commandes sont en Compose (`PlayerControls`), et chaque touche
passe par `remoteAction()`. Le rôle des touches est dans `docs/design/wireframes.md`.

Un déplacement ne charge la vidéo que 0,7 s après le dernier appui, ou tout de suite avec OK : dix appuis font un seul saut.

## Épisode suivant

À la fin d'une vidéo, la suivante est annoncée et démarre après 10 s. « Arrêter ici » ramène à la fiche. Rien ne démarre si
l'app est passée en arrière-plan.

## Quitter l'app pendant la lecture

Touche Accueil, autre app ou veille : le lecteur se met en pause, enregistre la position et rend le décodeur. Au retour,
il attend en pause au même endroit. L'écran reste allumé tant que la vidéo est lue, pas pendant une pause.

## Gestion du token en cours de lecture

Si ExoPlayer reçoit une erreur HTTP 401 :
1. `AuthInterceptor` tente le refresh silencieux
2. Si succès → retry automatique de la requête
3. Si échec → `PlayerUiState.Error` avec message "Session expirée, reconnectez-vous"
