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

### Touche de zoom native (branche `feat/native-zoom`)

**But** : pouvoir zoomer sans mod de zoom ni longue-vue, et profiter ainsi des LOD de haute qualité au zoom
(objectif 2), qui se déclenchent dès que le FOV effectif devient nettement plus petit que le FOV réglé.

- **Maintenir C** (modifiable dans *Options > Commandes*, catégorie « Distant Horizons ») : zoom ×4 par défaut.
- **Molette** pendant le zoom : grossissement de ×1,1 à ×50 (×1,25 par cran), sans changer l'emplacement
  sélectionné de la barre ; chaque nouvel appui repart du grossissement réglé.
- **Zoom progressif** : interpolation dans l'espace logarithmique (entrée et sortie symétriques).
- **Sensibilité de la souris** adaptée : Minecraft tourne de 8·(s·0,6+0,2)³, on divise ce terme par le
  grossissement pour que la vue bouge à la même vitesse apparente.
- Zoom angulaire exact : tan(FOV'/2) = tan(FOV/2) / grossissement ; la main reste à son FOV propre.
- **Aucun mixin** : uniquement des événements NeoForge (`RegisterKeyMappingsEvent`, `ClientTickEvent.Post`,
  `ViewportEvent.ComputeFov`, `InputEvent.MouseScrollingEvent`, `CalculatePlayerTurnEvent`).
- **Pas de conflit** : si la touche de zoom d'un autre mod (OK Zoomer, Zoomify…) est sur la même touche,
  ce zoom se met en pause (message dans le log) ; DH continue alors d'augmenter la qualité quand ce mod zoome.
  Avoir le mod installé ne suffit pas à couper la touche : la première version la coupait dès qu'OK Zoomer
  était présent, même avec sa touche désassignée (signalé en jeu : « zoom non fonctionnel »).
- Code : `neoforge/.../NeoforgeNativeZoom.java` ; options `Config.Client.Advanced.NativeZoom`.

Options (*Avancé > Zoom*, FR + EN) : `enableNativeZoom` (oui), `zoomMagnification` (4,0 ; 1,5-50),
`scrollToAdjustZoom` (oui), `smoothZoom` (oui), `scaleMouseSensitivity` (oui).

Note : C est aussi, par défaut, la touche vanilla « Sauvegarder la barre d'outils » (mode créatif, C + chiffre) ;
Minecraft signale le doublon dans les Commandes, à réassigner si besoin.

**Tests réalisés** (2026-12-07) : build NeoForge 1.21.1 OK ; démarrage en solo du build d'intégration
(brouillard + LOD HD au zoom + touche de zoom) : aucune erreur, aucun mod de zoom détecté.
**Restant à tester en jeu** (demande d'appuyer sur la touche) : zoom C, molette, sensibilité, transition,
déclenchement des LOD HD, détection d'un mod de zoom installé.

## Benchmarks

_(À venir : protocole de mesure de référence, puis mesures avant/après pour chaque optimisation.)_
