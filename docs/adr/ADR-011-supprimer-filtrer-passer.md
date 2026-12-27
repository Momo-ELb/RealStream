# ADR-011 — Supprimer, filtrer et passer le générique avec ce que l'app sait déjà

**Statut** : Accepté | **Auteur** : Marcus Weber | **Date** : 2026-12-27

## Contexte

La 1.6.0 range la bibliothèque : retrouver un film qu'on n'a pas vu, supprimer celui dont on ne veut plus, passer un générique.
Real-Debrid ne connaît ni les genres, ni ce qui a été vu, ni les génériques, et refuse plus de 250 demandes par minute.

## Décision

1. **Supprimer efface du compte**, pas seulement de l'appareil : sans cela, le titre reviendrait à la mise à jour suivante.
   `DeleteTitleUseCase` supprime tous les torrents du titre, quatre à la fois, puis ce que l'appareil en savait. C'est définitif : une
   question vient toujours avant, et le focus y est sur « Garder ». Un torrent que Real-Debrid ne connaît plus (404) compte comme
   supprimé. S'il en refuse un, le titre reste avec ce qu'il en reste, et on peut réessayer.
2. **Les genres viennent de TMDB**, qui n'est interrogé d'habitude que pour les affiches à l'écran. Ouvrir les filtres demande les
   autres, quatre à la fois, et la liste se complète au fil des réponses ; elles restent ensuite une semaine en base.
3. **« Pas encore vus » pour les films, « Pas encore commencées » pour les séries.** Un film est vu ou non. Pour une série, savoir s'il
   reste un épisode à voir demanderait à Real-Debrid le contenu de chacun de ses torrents.
4. **Le générique se trouve par les chapitres du fichier** (`SkipIntro.kt`), quand un chapitre porte un des noms qu'on lui donne et
   dure entre 10 s et 3 min. « Intro » ne compte que si aucun autre chapitre ne convient : dans un animé, c'est souvent la scène qui
   précède.

## Autres possibilités

- *Reconnaître le générique au son*, en comparant deux épisodes, comme le font Plex et Jellyfin : il faudrait en télécharger des
  centaines de mégaoctets à chaque lecture.
- *Une base de données de génériques en ligne* : elle saurait ce que chacun regarde, et connaît surtout les animés.
- *Une corbeille* : Real-Debrid n'en a pas. Remettre le torrent demanderait de garder son lien magnet, sans certitude qu'il soit
  encore disponible.

## Conséquences

- Le bouton n'apparaît pas si le fichier n'a pas de chapitres, ou s'ils s'appellent « Chapitre 1 », « Chapitre 2 ». Media3 ne lit que
  ceux des fichiers MKV.
- Une mise à jour de la liste partie avant une suppression contient encore le torrent : `TorrentRepositoryImpl` l'écarte.
- Le premier filtre par genre d'une grande bibliothèque prend le temps de TMDB, une fois par semaine.
