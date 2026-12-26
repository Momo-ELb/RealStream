# RealStream et Google Play : évaluation du risque (19/12/2026)

> Analyse à titre informatif, pas un avis juridique. Pour une décision engageante, consulter un avocat.

## Verdict : risque **élevé** de refus ou de retrait, indépendant de la qualité technique de l'app

RealStream est un client Real-Debrid : il lit des fichiers que l'utilisateur a ajoutés à son compte
Real-Debrid, service dont l'usage principal connu est le téléchargement de torrents et de liens
d'hébergeurs. Google Play évalue une app sur ce qu'elle **permet en pratique**, pas sur ses
mentions légales. Quatre politiques s'appliquent directement :

1. **Propriété intellectuelle** (Play Developer Program Policies › Intellectual Property) : interdit
   les apps qui « facilitent ou encouragent » l'accès non autorisé à des œuvres protégées, y compris
   les apps de streaming dont le contenu provient de sources non licenciées.
2. **Contenu généré par l'utilisateur / source externe** : Google considère que l'app est responsable
   des flux qu'elle rend accessibles, même si elle ne les héberge pas.
3. **Lecteurs vidéo / Android TV** : la fiche TV est revue manuellement (« Android TV app quality ») ;
   les clients de debrid (Real-Debrid, AllDebrid, Premiumize) sont régulièrement refusés à cette étape
   ou retirés après signalement d'un ayant droit. Des clients similaires n'ont jamais obtenu de fiche
   stable sur Play ; ils se distribuent en APK direct, F-Droid ou dépôts GitHub.

4. **Mise à jour hors de Google Play** (Device and Network Abuse) : une app distribuée sur Google Play n'a pas le droit de se mettre à
   jour autrement que par lui. La version des releases GitHub le fait (ADR-009) : une version pour Google Play devrait perdre cette
   fonction et les permissions `REQUEST_INSTALL_PACKAGES` et `UPDATE_PACKAGES_WITHOUT_USER_ACTION`.

Les CGU strictes de l'app (consentement obligatoire, usage légal uniquement) réduisent la
responsabilité du développeur mais **ne changent pas la décision de Google**, qui porte sur la
fonction de l'app.

## Conséquences possibles pour le compte développeur

- Refus de la version : sans conséquence durable.
- Retrait de l'app après publication : **strike** sur le compte « Mohamed Lb ».
- Récidive ou violation jugée grave : **suspension du compte développeur**, ce qui emporterait aussi
  Albumo et Filezz (même compte, même identité). C'est le vrai risque à peser.

## Recommandation

- Ne pas publier RealStream sur Google Play depuis le compte qui porte Albumo et Filezz.
- Distribution conseillée : releases GitHub (déjà en place via `release.yml`), éventuellement F-Droid
  ou un second compte développeur dédié si une publication Play est quand même voulue
  (25 $ et une identité vérifiée séparée ; le lien entre comptes peut toutefois être établi par Google).
- Si la publication Play est tentée malgré tout : fiche « Video Players & Editors », captures sans
  aucun titre de film reconnaissable, description centrée sur « lecteur pour votre compte
  Real-Debrid », politique de confidentialité publique, et s'attendre à un refus.

## Ce que cette PR apporte quand même (utile quelle que soit la distribution)

- Fiche en 8 langues dans `store/metadata/<locale>/` (format fastlane : `title.txt`,
  `short_description.txt`, `full_description.txt`).
- Interface en 8 langues, RTL pour l'arabe.
- CodeQL, dependency review, Dependabot, tests JVM et E2E sur émulateur Android TV.
