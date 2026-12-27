# ADR-010 — Vitesse, sous-titres et cadence se règlent à l'intérieur d'ExoPlayer

**Statut** : Accepté | **Auteur** : Marcus Weber | **Date** : 2026-12-27

## Contexte

La 1.5.0 règle quatre choses pendant qu'on regarde : la vitesse, la taille et le fond des sous-titres, leur décalage, et la cadence
de l'écran. ExoPlayer ne propose que la première, et elle est sans effet quand le son part tel quel vers un ampli.

## Décision

`buildEngine` (`ExoPlayerFactory.kt`) construit ExoPlayer avec trois pièces à nous, une par fichier. Le reste de l'app n'en voit que
`Playback`.

1. **Décalage des sous-titres** (`SubtitleDelay.kt`). Media3 n'a pas de réglage pour cela. On donne donc à son lecteur de sous-titres
   une heure en avance ou en retard sur celle de l'image. Ni le fichier ni les sous-titres ne sont relus. Le décalage est gardé avec
   l'historique de la vidéo : il dépend du fichier, pas de l'utilisateur.
2. **Vitesse** (`AdaptableSound.kt`). Un téléviseur ou un ampli reçoit d'habitude le Dolby ou le DTS sans que l'app le décode, et
   personne ne sait alors l'accélérer. À une autre vitesse que la normale, l'app dit que ces chemins sont fermés et rouvre la vidéo
   au même endroit : une coupure d'un instant, puis un son décodé par l'app, sans Dolby Atmos. Si l'appareil ne sait pas décoder ce son, seule la
   vitesse normale est proposée, et le panneau dit pourquoi. La vitesse vaut
   pour les épisodes qui s'enchaînent, et revient à la normale quand on quitte le lecteur.
3. **Cadence de l'écran** (`FrameRateMeter.kt`, `ScreenRate.kt`), sur un téléviseur seulement. La plupart des fichiers ne donnent pas
   leur cadence : on la mesure sur les 64 premières images, pendant qu'elles chargent. L'app demande ensuite à Android
   (`preferredDisplayModeId`) un mode de même définition dont la cadence en est un multiple, et la vidéo ne part qu'une fois l'écran prêt.
   Il retrouve son mode habituel quand on quitte le lecteur. Le réglage est actif par défaut, et se coupe dans Paramètres › Lecteur.
4. **Taille et fond des sous-titres** (`SubtitleLook.kt`) : réglages de l'app, gardés pour toutes les vidéos. Tant qu'on n'a rien
   choisi, ceux d'Android s'appliquent. Les sous-titres en images (Blu-ray, DVD) n'ont ni taille ni fond à régler : le panneau ne
   montre que le décalage.

## Autres possibilités

- *`Surface.setFrameRate`* : Media3 s'en sert déjà, mais seulement pour les changements sans écran noir, que peu de téléviseurs
  savent faire, et seulement si le fichier donne sa cadence.
- *Lire toujours le son décodé* : la vitesse marcherait partout, mais on perdrait le Dolby Atmos et le DTS de l'ampli.
- *Un lecteur basé sur VLC ou mpv* : ces réglages y existent, mais il faudrait refaire tout le reste : 4K HDR, son direct
  vers l'ampli, petite fenêtre, commandes du système.

## Conséquences

- Ces pièces suivent des classes instables de Media3 (`ForwardingRenderer`, `ForwardingAudioSink`, `ForwardingExtractor`) : une
  nouvelle version de Media3 se vérifie avec `PlayerE2ETest`, qui change la vitesse et décale les sous-titres d'une vraie vidéo.
- Un émulateur n'a qu'un mode d'affichage. Le choix du mode est couvert par `FrameRateTest` ; le changement lui-même se vérifie
  sur un vrai téléviseur.
- L'écran devient noir une ou deux secondes au début d'un film quand il change de mode.
- Media3 1.11 déclare une activité ouverte aux autres apps, pour les apps de musique en voiture. Le manifeste la retire.
