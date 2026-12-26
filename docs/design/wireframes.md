# Interface et télécommande

L'app se regarde à trois mètres et se pilote avec cinq touches. Ce document dit ce que montre chaque écran et ce que fait
chaque touche ; les composants sont dans `:core:designsystem`, les parcours vérifiés dans `RemoteControlTest` et `ScreensUxTest`.

## Principes

1. **La bibliothèque montre des titres, pas des fichiers.** Une série répartie sur dix torrents est une seule affiche.
2. **On arrive sur ce qu'on veut faire** : le film commencé sur l'accueil, l'épisode à regarder dans une série, « Reprendre »
   dans une fiche. Un appui sur OK suffit.
3. **Le focus ne se perd jamais.** Au retour d'un écran, il est là où on l'a laissé ; quand une carte disparaît, il passe à sa
   voisine ; quand un panneau s'ouvre, il y reste.
4. **L'app dit ce qui se passe** : ce qui manque, pourquoi, et quoi faire.

## Identité

Le triangle et les trois traits du logo servent partout : ce sont eux qui entourent l'image qui a le focus, qui avancent
pendant une attente, qui se brisent quand la connexion est coupée, et qui forment la tête de lecture.

| | Couleur | Usage |
|---|---|---|
| Night | `#0D1118` | fond |
| Panel, Slate, SlateLight | `#151C29`, `#222B3A`, `#2B3547` | panneaux, boutons, touches citées |
| White, Chalk, Mist | `#FFFFFF`, `#E3E8EF`, `#C3CCD9` | titres et focus, infos, texte secondaire |
| Blue | `#1578FF` | progression et onglet actif, jamais du texte (`#3D93FF` pour « Stream » dans le nom) |
| Apricot | `#FFD2AC` | avertissements |

Une seule police, Rubik, pour les 8 langues. Rien sous 16 sp ; contrastes WCAG AA vérifiés par `AccessibilityContrastTest`.
Marges : 58 dp à gauche et à droite.

## Écrans

| Écran | Ce qu'il montre | Où l'on arrive |
|---|---|---|
| Première ouverture | Ce que fait l'app, puis les textes légaux ; « Accepter » n'apparaît qu'une fois tout lu | le texte |
| Connexion | L'adresse, le code par groupes de quatre, un QR code, le temps qui reste | — |
| Accueil | Le titre sur lequel on est, en grand ; en dessous « Reprendre », « Derniers ajouts », « Séries » | la première carte |
| Films, Séries, Favoris | Toutes les affiches, six par rangée, et le tri | l'onglet, puis ↓ |
| Recherche | Toute la bibliothèque, filtrée à chaque lettre par titre ou nom de fichier | le champ, clavier ouvert |
| Fiche d'un film | Résumé, note, avancement, qualité et poids du fichier | « Lire » ou « Reprendre à 1:14:20 » |
| Fiche d'une série | L'épisode sur lequel on est, les saisons, la rangée d'épisodes | l'épisode à regarder |
| Menu d'un titre | Lire, recommencer, fiche, favoris, retirer de « Reprendre » | la première action |
| Paramètres | Compte, lecteur, langue, à propos | la rubrique, puis → vers le choix en cours |
| Lecteur | Titre, heure de fin, avancement ; boutons épisodes, audio, sous-titres | la lecture |

Un fichier que Real-Debrid télécharge encore est dans la bibliothèque, avec son avancement. Sans fiche TMDB, l'affiche est
remplacée par le nom tiré du fichier et son poids.

## Télécommande

| Touche | Listes | Lecteur, sans bouton sélectionné |
|---|---|---|
| OK | ouvre la fiche ; reprend la lecture dans « Reprendre » | pause ou lecture ; confirme un déplacement |
| OK maintenu | menu du titre | — |
| ← → | la carte voisine ; ne sort jamais de la rangée | recule ou avance de 10 s, de 30 s si la touche reste enfoncée |
| ↑ | la rangée du dessus, le tri, puis l'onglet où l'on est | montre le titre et l'avancement |
| ↓ | du menu, va droit aux cartes | va aux boutons |
| Retour | le menu, puis l'accueil, puis quitte après un avertissement | masque les commandes, puis quitte |

Les commandes du lecteur s'effacent après 5 s de lecture sans appui. En arabe, tout est en miroir, sauf la barre de
progression : le temps d'un film s'écoule de gauche à droite.

## Ajouter un écran

Ses textes dans les 8 langues, un cas dans `ScreensUxTest` (rien de coupé, tout a un nom pour TalkBack) et, s'il se parcourt,
un dans `RemoteControlTest`.
