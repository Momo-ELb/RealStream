# RealStream — Cérémonies Agile et Tableau Kanban

> Auteur : Alex Morin (Team Lead) — Sprint 2
> Contexte : projet **solo** (un seul contributeur). Les cérémonies sont adaptées en conséquence : on garde l'essentiel (cadence, rétrospective, board visuel) et on supprime ce qui exige un groupe (stand-up collectif, démo client).
> Si l'équipe s'agrandit, voir la section "Évolution multi-contributeurs" en bas de ce document.

---

## 1. Cadence

### 1.1 Sprint = 2 semaines

| Phase | Quand | Durée | Action |
|---|---|---|---|
| **Sprint planning** | Lundi semaine 1, 09:00 | 30 min | Sélectionner 4-7 tasks du backlog, les déplacer en colonne `Ready` |
| **Travail** | Lundi → vendredi semaine 2 | — | Implémentation, tests, push |
| **Mid-sprint review** | Lundi semaine 2, 09:00 | 15 min | Vérifier % avancement, réajuster scope si dérive |
| **Sprint retro + closing** | Vendredi semaine 2, 17:00 | 30 min | Rétrospective + tag release `sprint-Nx.0` si applicable |

Les dates sont indicatives. Le rythme important : **un sprint clos chaque 2 semaines, un commit `develop → main` à chaque clôture**.

### 1.2 Daily journaling (remplace le stand-up)

Chaque fin de journée de travail effective, écrire **3 lignes** dans un fichier `docs/process/journal.md` :

```
## 2026-05-01
- Fait : Design System TV (#12) + wireframes (#13)
- Bloqueur : aucun
- Demain : task #6 + démarrage Sprint 3
```

Pas de pression : un journal par session de travail, pas par jour calendaire. C'est un fil chronologique pour retracer les décisions et identifier les patterns lors de la rétro.

---

## 2. Rétrospective solo

À la fin de chaque sprint, 30 min sur un template structuré :

```
# Sprint N — Rétrospective (YYYY-MM-DD)

## Objectifs initiaux
- [ ] Task A
- [x] Task B
…

## Vélocité
- Tasks planifiées : X
- Tasks complétées : Y
- Tasks reportées : Z
- Bugs introduits : N (résolus avant fin de sprint : M)

## Ce qui a bien marché
- …

## Ce qui a moins bien marché
- …

## Décisions / Actions pour le sprint suivant
- [ ] Action 1 (deadline)
- [ ] Action 2 (deadline)
```

Les rétros sont commitées dans `docs/process/retros/sprint-N.md`. Sert à mesurer l'amélioration continue.

---

## 3. Tableau Kanban (GitHub Projects)

### 3.1 Setup à faire (côté GitHub UI — non automatisable)

1. Aller sur **https://github.com/Momo-ELb/RealStream → Projects → New project**
2. Choisir le template **Board**
3. Nommer : `RealStream — Roadmap`
4. Configurer les colonnes (cf. section 3.2)
5. Linker le repo `RealStream` au project (Settings → Manage access)
6. Activer l'auto-link issues : **Workflows → Item added → Set status: Backlog**

### 3.2 Colonnes & WIP limits

| Colonne | Description | WIP limit |
|---|---|---|
| `📥 Backlog` | Tasks à faire un jour, non priorisées | ∞ |
| `🎯 Ready` | Tasks prêtes pour le sprint courant (DoD claire, pas de bloqueur) | 7 |
| `🚧 In Progress` | Tasks en cours d'implémentation | **1** ⚠️ |
| `🔍 Review` | Tasks à valider (build + tests verts, à merger sur develop) | 3 |
| `✅ Done` | Tasks terminées (mergées sur develop, déployées si applicable) | ∞ |

⚠️ **WIP limit `In Progress = 1`** : règle critique pour rester focus solo. Si tu es bloqué, mets la task en `Review` (avec note "blocked: <raison>") et picke une autre task — pas plusieurs en parallèle.

### 3.3 Labels recommandés

| Label | Couleur | Usage |
|---|---|---|
| `feature` | bleu | Nouvelle fonctionnalité |
| `bug` | rouge | Correctif |
| `refactor` | violet | Refactoring sans changement fonctionnel |
| `test` | vert | Ajout/amélioration tests |
| `docs` | gris | Documentation |
| `chore` | jaune | Maintenance (deps, CI, etc.) |
| `priority:high` | rouge foncé | Sprint en cours, bloque release |
| `priority:medium` | orange | Sprint courant ou suivant |
| `priority:low` | gris clair | Nice to have |
| `agent:alex` / `:sarah` / `:marcus` / `:lea` / `:jordan` / `:jean-paul` | varié | Owner agent (cohérent avec CLAUDE.md) |

### 3.4 Templates d'issue

#### Feature

```markdown
**En tant que** <persona>
**Je veux** <besoin>
**Afin de** <bénéfice>

## Critères d'acceptation
- [ ] …
- [ ] …

## Definition of Done
- [ ] Code reviewed (self-review minimum)
- [ ] Unit tests written and passing
- [ ] No lint warnings
- [ ] Build APK debug OK
- [ ] Pushed to develop

## Estimation
S / M / L (≤ 1j / ≤ 3j / ≤ 1 sprint)
```

#### Bug

```markdown
## Description
<comportement constaté>

## Reproduction
1. …
2. …

## Comportement attendu
…

## Comportement actuel
…

## Environnement
- Device : <model>
- Android : <version>
- Build : <commit SHA>

## Priorité
P1 (bloquant) / P2 (gênant) / P3 (mineur)
```

---

## 4. Definition of Done (rappel)

Référence : `CONTRIBUTING.md` section "Definition of Done".

Une task est considérée **Done** quand :
- ✅ Code écrit et auto-reviewé (relire son propre diff)
- ✅ `./gradlew assembleDebug` passe en local
- ✅ `./gradlew testDebugUnitTest` passe (couverture ≥ 70% sur les nouvelles classes)
- ✅ Aucune nouvelle warning lint introduite
- ✅ Commit message suit Conventional Commits
- ✅ Pushé sur `develop` (ou `main` si release)
- ✅ Card Kanban déplacée en `✅ Done`

---

## 5. Métriques à suivre

À reporter dans chaque rétro de sprint :

| Métrique | Cible Sprint 2+ | Comment mesurer |
|---|---|---|
| Vélocité (tasks/sprint) | 5-7 | Compter cards `Done` |
| % bugs en production | < 5% | Compter labels `bug` + `priority:high` post-release |
| Temps moyen In Progress | < 3 jours | Date In Progress → date Done sur card Kanban |
| Couverture tests (lignes) | ≥ 70% | Rapport JaCoCo si activé, sinon visuel |
| Build vert sur CI | 100% | GitHub Actions workflow status |

Les métriques live et tendance servent à détecter les dérives tôt (sprint qui patine, bug rate qui monte).

---

## 6. Évolution multi-contributeurs

Si un 2ème contributeur rejoint le projet, réviser :

| Cérémonie | Adaptation |
|---|---|
| **Daily stand-up** | Réinstaurer (15 min, async sur Slack/Discord) |
| **Sprint planning** | Faire à 2, 1h |
| **Code review** | Réinstaurer le PR mandatory (cf. `feedback_skip_pr_review.md` à supprimer) |
| **Sprint demo** | Démo croisée à la fin de chaque sprint |
| **Pair programming** | Activer pour les tasks `priority:high` ou complexes |

Mettre à jour `CONTRIBUTING.md` (section Review Process) et le présent document.

---

## 7. Exemples de cycle complet

### Sprint 3 (à venir)

**Lundi semaine 1 — Planning** :
- Picker dans le backlog : 5 tasks (#15-20 par exemple)
- Les déplacer en `Ready`, leur assigner sprint label `sprint-3`

**Mardi → vendredi semaine 1** :
- Picker une task `Ready` → la déplacer en `In Progress`
- Coder, tester, commiter, pusher
- Une fois mergée sur develop : déplacer en `Done`
- Picker la suivante (1 in-progress max)

**Lundi semaine 2 — Mid-sprint** :
- Vérifier qu'au moins 50% des tasks sont en `Done` ou `Review`
- Si retard : retirer 1-2 tasks `Ready` du sprint

**Vendredi semaine 2 — Closing** :
- Merger develop → main
- Tag `git tag -a sprint-3.0 -m "Sprint 3 release"`
- Push tag → déclenche `release.yml`
- Rédiger rétro dans `docs/process/retros/sprint-3.md`

---

## 8. Outils

- **Kanban** : GitHub Projects v2 (gratuit, intégré, link auto avec issues/PRs)
- **Roadmap macro** : `docs/PRD.md` + ce document pour la cadence
- **ADRs** : `docs/adr/ADR-XXX-*.md` (cf. ADR existants)
- **Wireframes** : `docs/design/wireframes.md`
- **Journal** : `docs/process/journal.md`
- **Rétros** : `docs/process/retros/sprint-N.md`
- **Métriques** : visuels via GitHub Insights + manuel dans rétros
