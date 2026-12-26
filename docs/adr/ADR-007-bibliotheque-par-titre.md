# ADR-007 — La bibliothèque par titre, gardée sur l'appareil

**Statut** : Accepté | **Auteur** : Marcus Weber | **Date** : 2026-12-26

## Contexte

L'app affichait la liste des torrents de Real-Debrid, page par page. Chercher, trier ou réunir les saisons d'une série
demandait donc de faire défiler toute la liste, et l'accueil était vide sans réseau.

## Décision

1. **Toute la liste est reçue puis gardée dans Room** (`TorrentRepository.refresh`), par pages de 250. L'écran n'observe que
   la base : il s'ouvre tout de suite, et hors ligne il montre la dernière bibliothèque connue. Les torrents absents de la
   réponse sont retirés à la fin, jamais au milieu : une coupure ne vide rien. Paging n'est plus utilisé.
2. **Les torrents sont rangés par titre** (`List<Torrent>.toLibrary()`, dans `:core:domain`) : un film par torrent, une série
   pour tous les torrents qui portent son nom, sans tenir compte de la casse, des accents ni de la ponctuation. L'année sépare
   une série de son remake.
3. **Ce qui a été regardé reste lié au lien du fichier**, pas au titre : l'historique et les favoris survivent à une nouvelle
   analyse des noms. Un favori retrouve sa série même si le torrent d'origine a quitté le compte.
4. **La bibliothèque se met à jour seule** tant qu'elle est affichée : en arrivant, toutes les 10 minutes, et toutes les 30 s
   si un fichier est encore en chemin.
5. **Compose Foundation, sans `tv-material`** : la bibliothèque n'évolue plus, et ses composants imposaient leur propre focus.
   Les listes, le défilement et le focus de l'app sont dans `:core:designsystem`.

## Conséquences

- Recherche et tri immédiats, sur tout le compte ; accueil utilisable hors ligne.
- Un compte de 5 000 torrents demande 20 requêtes à l'ouverture, puis rien tant que l'écran n'est pas revisité.
- Un nom de fichier mal lu range un épisode parmi les films : le corriger dans `FilenameParser`, avec un cas dans son test.
- À la déconnexion, la liste quitte l'appareil ; positions et favoris restent.
