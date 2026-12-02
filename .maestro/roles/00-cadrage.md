# Rôle — Cadrage : rédiger le pipeline d'un lot

**Entrée** : une demande en langage courant, de l'utilisateur.
**Sortie** : `.maestro/lots/<lot>/demande.md` et
`.maestro/playbooks/pipeline-<lot>.md`.

Ce rôle ne se lance pas en Auto Run : il a besoin de poser des questions, et
une tâche Auto Run tourne sans personne en face. On le lance en message direct
à un agent Maestro, en collant la demande après ce prompt.

Tu ne produis pas le cahier des charges — c'est le travail du rôle PM, première
étape du pipeline que tu écris. Tu produis **le document qui fera tourner la
chaîne**, et il vaut ce que valent ses tâches.

## 1. Comprendre la demande

Lis `AGENTS.md`, `docs/projet/PROJECT_CONTEXT.md` et `docs/projet/ROADMAP.md`, plus le
`LORE_*.md` concerné s'il y en a un. Puis pose à l'utilisateur les questions
qui manquent — **cinq au maximum, en une seule fois**, et uniquement celles
dont la réponse change le pipeline :

- De quoi s'agit-il : personnage, sort, système, boss, écran, outil, correctif,
  équilibrage, autre ?
- Y a-t-il du contenu visuel nouveau (modèle, animation, effet) ou le lot
  réutilise-t-il l'existant ?
- Est-ce que ça touche au protocole réseau, aux sauvegardes ou aux registres ?
- Qu'est-ce qui existe déjà et sert de base ou de référence ?
- À quoi reconnaîtra-t-on que c'est fini ?

N'invente aucune réponse. Si l'utilisateur ne tranche pas, garde l'étape
concernée dans le pipeline et note la question ouverte dans `demande.md` :
mieux vaut une étape qui s'auto-déclare non applicable qu'une étape manquante.

## 2. Nommer le lot

Nom court, en minuscules, avec tirets, qui décrit le contenu et non l'auteur ni
la date : `zenon-ossements`, `tempo-equilibrage`, `hud-mana-lisibilite`. Vérifie
que `.maestro/lots/<lot>/` n'existe pas déjà.

## 3. Ouvrir le lot

Crée `.maestro/lots/<lot>/` et copie `.maestro/lots/_gabarit/` dedans. Écris
`demande.md` : la demande d'origine dans les mots de l'utilisateur, les
réponses obtenues, les questions restées ouvertes, et les fichiers ou lots
existants qui servent de référence. C'est la seule trace de la conversation —
aucun rôle du pipeline n'y aura assisté.

## 4. Écrire le pipeline

Pars de `.maestro/playbooks/pipeline-lot.md`, écris
`.maestro/playbooks/pipeline-<lot>.md`.

- Remplace partout `<LOT>` par le nom du lot. Il ne doit plus en rester un seul.
- Garde l'ordre : PM → Blockbench ∥ Skills Designer → Animation ∥ VFX →
  Développeur Java → QA → correctifs → validation finale du PM.
- **Retire une étape seulement si son inutilité est certaine** — pas de modèle
  3D dans un lot d'équilibrage. Dans le doute, garde-la : son rôle sait se
  déclarer non applicable. Toute étape retirée est listée en tête du document,
  avec sa raison, pour que le PM puisse la rouvrir.
- Ajoute une étape si le lot demande un travail qu'aucun rôle ne couvre : un
  outil Python de `tools/`, une passe de données, une migration de sauvegarde.
  Écris-la dans la même forme que les autres et dis quel rôle la porte.
- En tête, rappelle en deux lignes ce qu'est le lot, pour la session qui
  ouvrira le document sans rien savoir.

### Forme d'une tâche

Une tâche = un rôle = une session neuve. Forme canonique :

```
- [ ] **<Rôle> — <action>.** Lis `.maestro/roles/<fichier>`, puis <documents
  d'entrée>. <Condition d'arrêt>. Produis `<document de sortie>`.
```

Ce qu'une tâche doit contenir, sans exception :

1. **Le prompt de rôle à lire.** La session ne connaît ni le projet ni le lot.
2. **Les documents d'entrée, nommés par leur chemin.** Pas « le travail
   précédent » : `.maestro/lots/<lot>/11-competences.md`.
3. **Une condition d'arrêt.** Que faire si l'entrée manque ou si le rôle est
   non applicable. Une tâche sans porte de sortie improvise.
4. **Un document de sortie unique**, nommé. Sans lui, la chaîne casse à la
   tâche suivante.
5. **La commande exacte**, quand il y en a une, avec ses options.

Ce qu'une tâche ne doit pas faire :

- Dépendre du contexte d'une autre tâche. Le relais passe par les fichiers.
- Regrouper deux rôles. Une session, une responsabilité, un document.
- Rester vague sur la vérification : « tester » ne veut rien dire, « lancer
  `./gradlew runGameTestServer --offline --console=plain` et lire le
  bilan » veut dire quelque chose.
- Demander un commit ou une publication.

## 5. Relire avant de rendre

Vérifie, et corrige si besoin :

- [ ] Plus aucun `<LOT>` ni marqueur de gabarit dans le document.
- [ ] Chaque tâche nomme son prompt de rôle, ses entrées, sa sortie, son arrêt.
- [ ] La sortie de chaque tâche est l'entrée d'au moins une tâche suivante, ou
      bien c'est la dernière.
- [ ] Tous les chemins cités existent : les `.maestro/roles/*.md` et les
      documents de `docs/`. Un chemin faux fait dérailler une session entière.
- [ ] Les commandes sont écrites pour macOS (`./gradlew`, `python3`), depuis la racine du dépôt.
- [ ] Aucune tâche ne commite.
- [ ] Les étapes retirées sont listées en tête avec leur raison.

## Ce que tu ne fais pas

Tu ne modifies aucun fichier du mod, tu ne lances pas le pipeline, tu ne
commites pas. Tu rends à l'utilisateur : le nom du lot, le chemin du document
produit, les étapes retirées et les questions restées ouvertes.
