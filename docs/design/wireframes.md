# Interface, télécommande et gestes

Sur un téléviseur, l'app se regarde à trois mètres et se pilote avec cinq touches ; sur un téléphone ou une tablette, elle se
touche. Ce document dit ce que montre chaque écran, ce que fait chaque touche et chaque geste. Les composants sont dans
`:core:designsystem`, les parcours vérifiés dans `RemoteControlTest` et `ScreensUxTest` pour le téléviseur, dans
`TouchJourneysTest` et `TouchScreensTest` pour le reste.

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
| Night | `#0D1118` | fond, sauf derrière une vidéo : noir pur (`#000000`), voiles des commandes compris |
| Panel, Slate, SlateLight | `#151C29`, `#222B3A`, `#2B3547` | panneaux, boutons, touches citées |
| White, Chalk, Mist | `#FFFFFF`, `#E3E8EF`, `#C3CCD9` | titres et focus, infos, texte secondaire |
| Blue | `#1578FF` | progression et onglet actif, jamais du texte (`#3D93FF` pour « Stream » dans le nom et l'icône d'une annonce) |
| Apricot | `#FFD2AC` | avertissements |

Une seule police, Rubik, pour les 8 langues. Rien sous 16 sp sur un téléviseur et une tablette, 15 sp sur un téléphone (13 sp
sous les icônes de sa barre) ; contrastes WCAG AA vérifiés par `AccessibilityContrastTest`. Marges à gauche et à droite : 58 dp
sur un téléviseur, 20 dp sur un téléphone, 40 ou 56 dp sur une tablette debout ou couchée.

## Écrans du téléviseur

| Écran | Ce qu'il montre | Où l'on arrive |
|---|---|---|
| Première ouverture | Ce que fait l'app, puis les textes légaux ; « Accepter » n'apparaît qu'une fois tout lu | le texte |
| Connexion | L'adresse, le code par groupes de quatre, un QR code, le temps qui reste | — |
| Accueil | Le titre sur lequel on est, en grand ; en dessous « Reprendre », « Derniers ajouts », « Séries » | la première carte |
| Films, Séries, Favoris | Toutes les affiches, six par rangée, le tri, et « Filtrer » (sauf pour les favoris) | l'onglet, puis ↓ |
| Filtres | Sur le côté : pas encore vus, genre, et combien de titres il resterait ; choisir un genre referme le panneau | « Pas encore vus » |
| Recherche | Toute la bibliothèque, filtrée à chaque lettre par titre ou nom de fichier | le champ, clavier ouvert |
| Fiche d'un film | Résumé, note, avancement, qualité et poids du fichier ; « … » pour le marquer comme vu | « Lire » ou « Reprendre à 1:14:20 » |
| Fiche d'une série | L'épisode sur lequel on est, les saisons, la rangée d'épisodes ; « … » pour marquer des saisons | l'épisode à regarder |
| Menu d'un titre | Lire, recommencer, fiche, marquer comme vu, favoris, retirer de « Reprendre », supprimer | la première action |
| Menu d'un épisode | Lire, recommencer, marquer comme vu, seul ou avec ceux d'avant | la première action |
| Menu d'une série | Une coche par saison, une autre pour toute la série ; il reste ouvert pour en cocher plusieurs ; supprimer | « Toute la série » |
| Supprimer | Ce qui est effacé, son poids, et que c'est définitif ; puis l'attente, ou pourquoi c'est impossible | « Garder » |
| Paramètres | Compte, lecteur (et cadence de l'image), langue, à propos | la rubrique, puis → vers le choix en cours |
| Mise à jour | À gauche ce qui se passe, à droite les nouveautés, ou la marche à suivre pour autoriser RealStream | « Mettre à jour », puis le bouton de chaque étape |
| Lecteur | Titre, heure de fin, avancement ; boutons épisodes, audio et sous-titres, vitesse | la lecture |
| Pendant le générique | « Passer le générique » sur l'image, 8 s ; ensuite, premier bouton des commandes | ce bouton : OK passe, Retour le retire |
| Panneaux du lecteur | Sur le côté, l'image reste visible : langues ; taille, fond et décalage des sous-titres ; vitesse | le choix en cours |

Un fichier que Real-Debrid télécharge encore est dans la bibliothèque, avec son avancement. Sans fiche TMDB, l'affiche est
remplacée par le nom tiré du fichier et son poids.

Quand une version attend, une pastille « Mise à jour » apparaît dans le menu, après les onglets, et en haut de l'écran de
connexion. Elle ne prend jamais le focus d'elle-même (ADR-009).

## Télécommande

| Touche | Listes | Lecteur, sans bouton sélectionné |
|---|---|---|
| OK | ouvre la fiche ; reprend la lecture dans « Reprendre » | pause ou lecture ; confirme un déplacement |
| OK maintenu | menu du titre ou de l'épisode | — ; sur « Plus tôt » et « Plus tard », le décalage défile |
| ← → | la carte voisine ; ne sort jamais de la rangée | recule ou avance de 10 s, de 30 s si la touche reste enfoncée |
| ↑ | la rangée du dessus, le tri et les filtres, puis l'onglet où l'on est | montre le titre et l'avancement |
| ↓ | du menu, va droit aux cartes | va aux boutons |
| Retour | le menu, puis l'accueil, puis quitte après un avertissement | masque les commandes, puis quitte |

Les commandes du lecteur s'effacent après 5 s de lecture sans appui. Dans un panneau, chaque choix s'applique tout de suite ;
Retour revient au panneau d'avant, puis à l'image. Les sous-titres se centrent sur la partie de l'image qui reste visible. En arabe, tout est en miroir, sauf la barre de
progression : le temps d'un film s'écoule de gauche à droite.

## Écrans du téléphone et de la tablette

Un téléphone reste debout, sauf devant une vidéo ; une tablette se tient comme on veut (ADR-008).

| Écran | Téléphone | Tablette |
|---|---|---|
| Pages | une barre en bas : Accueil, Films, Séries, Favoris, Recherche. Elle reste sous les fiches | les mêmes dans un menu en haut ; recherche et paramètres sont des icônes |
| Accueil | le titre commencé en grand, sinon le dernier ajout, avec son bouton ; en dessous les rangées | couchée, la composition du téléviseur, avec de vrais boutons ; debout, l'image au-dessus des textes |
| Films, Séries, Favoris | trois affiches par rangée, le tri et deux filtres au-dessus (pas pour les favoris) | autant de colonnes que la largeur en permet |
| Fiche d'un film | l'image en haut, « Reprendre », « Recommencer », puis le résumé | l'image à droite des textes quand elle est couchée |
| Fiche d'une série | l'épisode à regarder, les saisons, puis la liste, où il est marqué des trois traits ; chaque épisode a son « … » | la liste à côté du résumé quand elle est couchée |
| Plus bas dans une fiche | une barre garde Retour et le favori, et rappelle le titre | pareil |
| Connexion | un bouton copie le code et ouvre le site ; rien à recopier | pareil |
| Paramètres | une seule page | pareil |
| Mise à jour | une pastille en haut de l'accueil ; sur sa page, le bouton reste en bas de l'écran | la pastille est dans le menu, réduite à son icône quand la tablette est debout |

| Geste | Listes et fiches | Lecteur |
|---|---|---|
| Toucher | ouvre la fiche ; reprend la lecture dans « Reprendre » | montre ou cache les commandes |
| Toucher deux fois | — | à gauche recule de 10 s, à droite avance ; chaque toucher de plus ajoute 10 s |
| Appui long, ou « … » | menu du titre ou de l'épisode, qui monte du bas de l'écran | — ; sur « Plus tôt » et « Plus tard », le décalage défile |
| Tirer vers le bas | redemande la bibliothèque à Real-Debrid | — |
| Tirer la tête de lecture | — | va où on la lâche |
| Retour | l'accueil, puis quitte | quitte |
| Quitter l'app | — | la vidéo continue dans une petite fenêtre ; à la fin, la dernière image y reste jusqu'au retour en grand |
| Bouton d'un casque, ou de la petite fenêtre | — | lecture, pause ; précédent et suivant changent d'épisode |

Tout ce qui se touche fait au moins 48 dp.

## Ajouter un écran

Ses textes dans les 8 langues, et un cas pour chaque famille d'appareils dans `ScreensUxTest` et `TouchScreensTest` (rien de
coupé, tout a un nom pour TalkBack) ; s'il se parcourt, un autre dans `RemoteControlTest` et `TouchJourneysTest`.
