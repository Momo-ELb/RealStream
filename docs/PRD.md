# PRD — RealStream Android TV

**Version** : 1.0 | **Auteur** : Sarah Nguyen | **Date** : 2026-04-25

---

## 1. Objectif produit

Permettre aux abonnés Real-Debrid de streamer leurs torrents directement depuis leur téléviseur Android, sans ordinateur intermédiaire, avec une expérience 10-foot UI optimisée pour la télécommande.

## 2. Personas cibles

| Persona | Profil | Besoin principal |
|---|---|---|
| Cinéphile Tech | 30-45 ans, abonné RD actif, TV 4K | Retrouver un film en < 3 clics |
| Binge-Watcher | 20-35 ans, séries TV, soirs de semaine | Reprendre une série où il s'est arrêté |

## 3. Fonctionnalités — MVP (v1.0)

### 3.1 Authentification
- [ ] Connexion via OAuth2 Device Flow (affichage code + URL sur TV)
- [ ] Affichage QR code pour accès rapide depuis smartphone
- [ ] Mémorisation de la session (pas de re-login à chaque démarrage)
- [ ] Déconnexion depuis les paramètres

### 3.2 Navigation & Browse
- [ ] Écran d'accueil avec les derniers torrents ajoutés (hero banner)
- [ ] Liste complète des torrents avec statut (Downloaded / Downloading / Error)
- [ ] Filtrage par statut et recherche par titre
- [ ] Écran de détail : liste des fichiers d'un torrent avec taille
- [ ] Affichage du profil utilisateur (quota RD restant)

### 3.3 Streaming
- [ ] Lecture directe des fichiers via lien non-restreint Real-Debrid
- [ ] Support formats : MP4, MKV, AVI (via transcoding RD), HLS, DASH
- [ ] Reprise automatique de la lecture (position sauvegardée)
- [ ] Sélection de la piste audio (multi-langue)
- [ ] Sélection des sous-titres (si disponibles)
- [ ] Contrôles fullscreen optimisés D-pad (play/pause, seek ±10s, stop)

### 3.4 Paramètres
- [ ] Préférence langue audio par défaut
- [ ] Activation/désactivation auto-play prochain épisode (v1.1)
- [ ] Déconnexion du compte Real-Debrid
- [ ] Version de l'app + informations

### 3.5 Ajouts depuis la v1.0

| Version | Ce qu'elle apporte |
|---|---|
| 1.2.0 | Bibliothèque rangée par titre, fiches TMDB, nouvelle interface |
| 1.3.0 | Téléphones et tablettes (ADR-008) |
| 1.4.0 | Mises à jour dans l'app (ADR-009) |
| 1.5.0 | Cadence du film, sous-titres réglables, « Marquer comme vu », vitesse de lecture (ADR-010) |
| 1.6.0 | Filtres, suppression d'un titre, « Passer le générique » (ADR-011) |

## 4. Fonctionnalités hors-scope v1.0 (v1.1+)

- Ajout de nouveaux torrents via magnet/fichier .torrent
- Gestion des téléchargements (pause/reprise)
- Recherche Torrent intégrée (Jackett/Prowlarr)
- Profils utilisateurs multiples

## 5. Contraintes techniques

| Contrainte | Valeur |
|---|---|
| minSdk | API 24 (Android TV 7.0+) |
| targetSdk | API 36 |
| Orientation | Paysage sur un téléviseur, debout sur un téléphone, libre sur une tablette (ADR-008) |
| Interface | D-pad sur un téléviseur, tactile sur un téléphone et une tablette |
| Réseau | Wi-Fi requis (streaming HD) |
| Stockage local | Cache métadonnées < 50 Mo |
| Mises à jour | dans l'app, depuis les releases GitHub (ADR-009) |

## 6. KPIs de succès

| Indicateur | Cible |
|---|---|
| Time-to-first-play | < 5 secondes après sélection |
| Crash rate | < 0.5% des sessions |
| Couverture tests | > 70% |
| Taille APK release | < 20 Mo |
| Auth success rate | > 95% (dans les 2 min) |

## 7. Intégration API Real-Debrid

Base URL : `https://api.real-debrid.com/rest/1.0`

| Endpoint | Usage |
|---|---|
| `POST /oauth/v2/device/code` | Initier le device flow |
| `POST /oauth/v2/token` | Récupérer le token (polling) |
| `GET /user` | Profil utilisateur + quota |
| `GET /torrents` | Liste des torrents (paginée) |
| `GET /torrents/{id}/info` | Détail + liste fichiers |
| `DELETE /torrents/delete/{id}` | Supprimer un torrent |
| `POST /unrestrict/link` | Obtenir le lien de streaming |
| `GET /downloads` | Historique des téléchargements |
