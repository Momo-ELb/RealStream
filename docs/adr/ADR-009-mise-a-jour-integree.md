# ADR-009 — RealStream se met à jour elle-même, depuis ses releases GitHub

**Statut** : Accepté | **Auteur** : Marcus Weber | **Date** : 2026-12-26

## Contexte

L'app n'est pas sur Google Play (`store/play-risk.md`). Chaque version s'installait donc à la main, ce qui est pénible sur un
téléphone et décourageant sur un téléviseur, où il n'y a ni clavier ni navigateur. Obtainium le fait très bien, mais c'est une
app de plus à installer et à régler, et elle n'est pas faite pour une télécommande.

## Décision

1. **La source est la dernière release GitHub.** `release.yml` y joint l'APK puis `update.json` : version, taille, empreinte SHA-256
   et nouveautés dans les 8 langues (`.github/scripts/update_info.py`). L'app lit toujours la même adresse,
   `releases/latest/download/update.json`, sans compte ni serveur à entretenir.
2. **Une annonce, pas une interruption.** L'app cherche à chaque ouverture, au plus une fois par heure, et jamais avant l'accord sur
   les conditions, qui disent que GitHub voit l'adresse IP. S'il n'y a rien de neuf, ou si GitHub ne répond pas, elle se tait. Sinon,
   une pastille « Mise à jour » attend dans le menu, sur l'accueil du téléphone et sur l'écran de connexion.
3. **L'APK va du réseau au programme d'installation d'Android** (`PackageInstaller`), sans fichier intermédiaire : ni permission de
   stockage, ni `FileProvider`. Son empreinte est calculée au passage.
4. **Android a le dernier mot.** Il n'installe qu'un APK signé avec la même clé et plus récent. L'empreinte n'écarte qu'un
   téléchargement abîmé ; c'est la signature qui protège l'utilisateur.
5. **Deux permissions.** `REQUEST_INSTALL_PACKAGES` se donne une fois, dans les réglages d'Android ; l'app y mène et reprend au
   retour, même si Android l'a fermée entre-temps. `UPDATE_PACKAGES_WITHOUT_USER_ACTION` évite ensuite toute question à partir
   d'Android 12 ; avant, Android en pose une à chaque fois.
6. **Un client HTTP à part** : celui de Real-Debrid joint le jeton de l'utilisateur à chaque demande.
7. **Rien en debug.** Un APK de debug n'a pas la signature des releases : Android refuserait de l'y remplacer.

## Autres possibilités

- *L'API de GitHub* (`api.github.com/…/releases/latest`) : 60 demandes par heure et par adresse IP, partagées par tout un immeuble
  ou un opérateur mobile, et des notes de version en une seule langue.
- *`DownloadManager`* : un fichier à garder, à partager avec Android, puis à effacer.
- *Les mises à jour intégrées de Google Play* : réservées aux apps qui y sont.

## Conséquences

- Perdre la clé de signature, ce serait perdre tous les appareils : aucun n'accepterait plus de mise à jour.
- Une release n'est proposée que quand son `update.json` arrive, en tout dernier. Retirer ce fichier suffit à ne plus proposer une
  mauvaise version ; ceux qui l'ont déjà attendent la suivante, car Android ne revient pas en arrière.
- Le tag doit être « v » suivi de la version, et `changelog_content` commencer par elle. `update_info.py` arrête la publication
  sinon ; sur une PR, il vérifie déjà les nouveautés.
- `e2e.yml` fait une vraie mise à jour de l'APK de release, avec les vrais écrans d'Android, sur un téléviseur Android 9 et un
  téléphone Android 14 (`.github/scripts/self_update.py`).
- Google Play interdit à une app de se mettre à jour autrement que par lui : une version pour Google Play devrait perdre cette
  fonction et ses deux permissions.
