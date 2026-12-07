# DistantEra — modifications par rapport à Distant Horizons

DistantEra est un fork de [Distant Horizons](https://gitlab.com/distant-horizons-team/distant-horizons)
(James Seibel et contributeurs), distribué sous la même licence **GNU LGPL v3**
(voir `LICENSE.txt` et `LICENSE.LESSER.txt`). Les en-têtes de licence et les crédits
d'origine sont conservés ; ce fichier documente nos modifications, comme le demande la LGPL.

Aucun code de Voxy (All Rights Reserved) n'est utilisé dans ce projet.

## Base

| Élément | Valeur |
|---|---|
| Version DH de départ | tag `3.4.0` (2026-12-03) |
| Core (sous-module `coreSubProjects`) | `121e6ca29` (tag `3.4.0` du core) |
| Cible | Minecraft 1.21.1, NeoForge (`-PmcVer=1.21.1`) |

## Dépôts

| Dépôt | `origin` (nous) | `upstream` (DH) |
|---|---|---|
| Principal | https://github.com/Unstellary/DistantEra | https://gitlab.com/distant-horizons-team/distant-horizons |
| Core (sous-module) | https://github.com/Unstellary/DistantEra-core | https://gitlab.com/jeseibel/distant-horizons-core |

Récupérer une mise à jour de l'upstream :
1. dans `coreSubProjects` : `git fetch upstream && git merge upstream/main` (ou le tag voulu), puis `git push origin` ;
2. dans le dépôt principal : `git fetch upstream && git merge upstream/main` (ou le tag) ; en cas de conflit sur
   `coreSubProjects`, garder le commit du core fusionné à l'étape 1 (`git add coreSubProjects`).

## Branches

- `distantera/1.21.1` : branche de base du fork (dans les deux dépôts).
- Une branche par objectif, créée depuis la base (même nom dans les deux dépôts quand le core est modifié).

## Modifications

### Mise en place
- `.gitmodules` : le sous-module `coreSubProjects` pointe vers `DistantEra-core` (GitHub).
- `gradle.properties` : version Minecraft par défaut `mcVer=1.21.1`.

## Benchmarks

_(À venir : protocole de mesure de référence, puis mesures avant/après pour chaque optimisation.)_
