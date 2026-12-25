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

## États du Player

```kotlin
sealed class PlayerUiState {
    object Idle : PlayerUiState()
    data class Loading(val title: String) : PlayerUiState()
    data class Ready(
        val title: String,
        val durationMs: Long,
        val isPlaying: Boolean,
        val audioTracks: List<TrackInfo>,
        val subtitleTracks: List<TrackInfo>
    ) : PlayerUiState()
    data class Error(val message: String, val canRetry: Boolean) : PlayerUiState()
    object Ended : PlayerUiState()
}
```

## Reprise de lecture

- La position est sauvegardée en Room (`WatchHistoryEntity`) à chaque pause ou toutes les 10 secondes
- Au lancement, si `WatchHistoryEntity.positionMs > 0` et `< durationMs - 60000`, proposer "Reprendre depuis HH:MM"
- Auto-save via `PlayerListener.onEvents()` dans le ViewModel

## Contrôles TV (D-pad)

Pendant la lecture, commandes masquées (`TvPlayerView`) :

| Touche | Action |
|---|---|
| OK / DPAD_CENTER | Play / Pause |
| DPAD_RIGHT | Avance rapide +10s |
| DPAD_LEFT | Retour rapide -10s |
| DPAD_UP | Afficher overlay info |
| DPAD_DOWN | Afficher sélecteur pistes |
| BACK | Stop + retour détail |

Une fois les commandes affichées, les flèches vont d'un bouton à l'autre. La barre de progression garde ←, → et OK :
le film se déplace 1 s après le dernier appui, ou tout de suite avec OK. Touche gardée enfoncée : 30 s par répétition.

## Quitter l'app pendant la lecture

Touche Accueil, autre app ou veille : le lecteur se met en pause, enregistre la position et rend le décodeur. Au retour,
il attend en pause au même endroit. L'écran reste allumé tant que la vidéo est lue, pas pendant une pause.

## Gestion du token en cours de lecture

Si ExoPlayer reçoit une erreur HTTP 401 :
1. `AuthInterceptor` tente le refresh silencieux
2. Si succès → retry automatique de la requête
3. Si échec → `PlayerUiState.Error` avec message "Session expirée, reconnectez-vous"
