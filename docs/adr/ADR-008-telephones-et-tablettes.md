# ADR-008 — Un seul APK pour les téléviseurs, les téléphones et les tablettes

**Statut** : Accepté | **Auteur** : Marcus Weber | **Date** : 2026-12-26

## Contexte

L'app ne s'installait que sur un téléviseur. Un téléphone se tient dans la main, debout, et se touche : ni les tailles, ni le
focus, ni le menu du haut d'un téléviseur n'y conviennent. Le reste (connexion, bibliothèque, lecture, historique) est identique.

## Décision

1. **Un APK, deux familles d'écrans.** `Context.isTelevision()` choisit au lancement, et `LocalIsTelevision` le dit partout. Les
   écrans du téléviseur ne changent pas ; ceux qu'on touche sont dans `feature/torrents/touch`, `TouchPlayer.kt` et `CodePage`.
   Les ViewModels, les textes et les cartes sont les mêmes : une correction profite à tous.
2. **La largeur de la fenêtre, pas le modèle** : `touchWindow()` donne `PHONE` (moins de 600 dp), `TABLET` ou `WIDE_TABLET`
   (840 dp : deux colonnes). Tourner la tablette ou partager l'écran change la mise en page sans rien recharger.
3. **La barre du téléphone vit dans `AppNavigation`**, sous le `NavHost` : elle reste affichée sous les fiches. La recherche en est
   une page ; une tablette a ces pages dans son menu, en haut.
4. **Un téléphone reste debout, sauf dans le lecteur** ; une tablette tourne librement (`HoldOrientation`).
5. **Le lecteur au doigt** a ses propres commandes et partage `Playback` avec celui du téléviseur. S'y ajoutent la petite fenêtre du
   système (picture-in-picture), ouverte aussi en quittant l'app pendant la lecture, et une `MediaSession` : boutons d'un casque,
   commandes de la petite fenêtre. Aucun service, aucune permission de plus. Le mode tunnel d'ExoPlayer est réservé aux
   téléviseurs : certains téléphones affichent alors une image noire.
6. **La ligne « Continuer à regarder »** du système n'existe que sur un téléviseur : ailleurs, `WatchNextManager` ne fait rien.

## Autres possibilités

- *Une app à part* : deux fiches, deux signatures, deux versions à suivre pour le même code.
- *Un seul jeu d'écrans qui s'adapte* : chaque composant aurait dû gérer le focus et le toucher à la fois, et le moindre changement
  pour l'un aurait risqué de casser l'autre.

## Conséquences

- Un nouvel écran s'écrit deux fois, et se teste sur les deux : `ScreensUxTest` et `TouchScreensTest`.
- Les tests E2E tournent sur deux émulateurs ; chaque parcours s'ignore sur l'appareil qui n'est pas le sien.
- L'APK n'exige plus rien de l'appareil dans son manifeste : `AppSecurityTest` y veille.
