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

### Objectif 1 : brouillard sur les zones sans LOD (branche `feat/missing-lod-fog`)

**But** : masquer les trous (ciel ou vide visible sous l'horizon, bords dentelés) là où les LOD ne sont pas
encore générés ou chargés, et faire disparaître le brouillard en fondu quand ils arrivent.

**Choix : carte de couverture basse résolution** plutôt que des « jupes » de géométrie :
coût constant (une passe plein écran + une texture de 256×256), indépendant du nombre de trous,
pas de géométrie à reconstruire à chaque changement de l'arbre, bords doux gratuits (filtrage bilinéaire).

Fonctionnement :
1. `SectionCoverageInfo` (core) : à la construction des données de rendu d'une section, on résume ses
   64×64 colonnes en 8×8 cellules : fraction de colonnes générées + hauteur max de la surface.
2. `MissingLodCoverageMap` (core, sans OpenGL) : à chaque frame, rasterise les sections actives dans une
   carte 256×256 autour de la caméra (adressage torique, `GL_REPEAT`), avec flou réglable, extrapolation
   des hauteurs dans les trous et fondu temporel (apparition du brouillard 4× plus rapide que sa disparition).
   Taille d'un texel : puissance de 2 ≥ 16 blocs, choisie pour couvrir la distance de rendu LOD.
3. `GlDhMissingLodFogRenderer` (common, OpenGL) : passe plein écran après le « far fade » et avant l'AA.
   - pixel LOD : brouillard = 1 − couverture à sa position ;
   - pixel vide : marche de rayon (32 pas + 5 raffinements) sur la carte de hauteurs ; si le rayon passe sous
     le terrain estimé dans une zone non couverte → brouillard.
   - Comme l'image DH est copiée dans Minecraft avant les chunks vanilla, ceux-ci recouvrent le brouillard quand
     ils sont chargés, et le fondu vanilla existant mélange naturellement la jonction vers la couleur du brouillard.
4. Couleur : celle du brouillard DH (fog vanilla : biome, dimension, météo), mélangée à la couleur du ciel
   pour les rayons qui montent.
5. Désactivé pendant la passe d'ombre, sous l'eau / cécité, et si aucune zone n'est manquante (aucun coût GPU).
6. **Avec un shaderpack Iris** (option `applyWithShaderPacks`, activée par défaut) : Iris remplace les passes
   post-traitement de DH et dessine son propre ciel, la passe ne peut donc pas aller dans l'image de DH.
   - Pendant le rendu des LOD, le handler garde un instantané de la frame (`MissingLodFogFrame` : matrices,
     caméra, couleurs) au lieu de dessiner.
   - Le mixin `MixinGameRendererMissingLodFog` s'exécute juste après `LevelRenderer.renderLevel`, donc après la passe
     finale d'Iris (injectée au retour de cette méthode) et avant que Minecraft efface la profondeur pour la main.
     Le framebuffer principal contient alors l'image finale du shaderpack, la profondeur de Minecraft celle de la
     scène, et la texture de profondeur de DH (que DH garde même sous Iris) celle des LOD.
   - La passe ignore les pixels où Minecraft a dessiné quelque chose (terrain vanilla, entités, main), embrume les
     LOD et les trous comme sans shaderpack, et prend la **couleur du ciel du shaderpack** légèrement au-dessus de
     l'horizon dans la même direction (lue dans une copie de l'image finale) ; repli sur la couleur du brouillard
     vanilla si aucun ciel n'est visible dans cette direction.
   - La première version se désactivait simplement avec un shaderpack ; signalé en jeu (« fog de chunk qui
     fonctionne pas avec shaders »).
7. Le moteur de rendu doit implémenter `IDhMissingLodFogRendererProvider` : seul OpenGL le fait pour l'instant
   (Blaze3D/Vulkan plus tard, la logique core est réutilisable telle quelle).

Options (`Graphiques > Brouillard > Brouillard des zones sans LOD`, FR + EN) :
`enableMissingLodFog` (oui), `applyWithShaderPacks` (oui), `intensity` (1.0), `fadeInSeconds` (1.5 s),
`transitionWidth` (128 blocs).

Aucun changement du format de la base de données.

Outils de dev : propriété Gradle `-PdevClientArgs="..."` pour passer des arguments au client de dev
(ex. `--quickPlaySingleplayer <monde>`), sans effet sur le jar publié.

**Tests réalisés** (2026-12-07, client de dev NeoForge 1.21.1, seed 8675309, caméra en (16.5, 200, 80.5)
regard sud, LOD effacés avant chaque essai, captures à 0 / 15-20 / 30 / 60 s) :
- *Option désactivée* : bords des zones LOD coupés net, falaises verticales en bordure, ciel visible sous l'horizon.
- *Option activée* : les zones non chargées sont masquées par un brouillard uni de la couleur de l'horizon,
  qui se dissipe en fondu à l'arrivée des LOD ; plus aucun brouillard à 60 s ; aucune erreur dans les logs.
- Défauts trouvés pendant ces essais et corrigés : voile sur le ciel (rayons montants qui « touchaient » des hauteurs
  extrapolées), nuages de DH embrumés (objets génériques au-dessus du sol), « mur » à moitié embrumé au bord d'une
  zone en cours d'arrivée (courbe couverture → brouillard en smoothstep(0.35, 1)).
- *Serveur dédié* (client connecté au serveur de dev, LOD envoyés par le serveur) : même comportement, aucune erreur
  côté client ni serveur.

- *Shaderpack Iris* (Iris 1.8.14-beta.1 + Sodium 0.8.13, Complementary Reimagined r5.10.1), première version qui se
  désactivait avec un shaderpack : aucun crash ni erreur, aucun artefact.
- *Passe par-dessus le shaderpack* (2026-12-07) : shader compilé et lié par le pilote (AMD RX 7900 XT, contexte
  OpenGL 3.3 caché) ; test fonctionnel sur une scène synthétique (`fog_shader_test.py`, hors dépôt) : pixels vanilla
  jamais embrumés, trous sous l'horizon et LOD non couverts embrumés à la couleur du ciel du shaderpack, ciel
  dégagé, mode sans shaderpack inchangé ; 7/7 vérifications OK. Point d'injection vérifié dans le bytecode de
  `GameRenderer.renderLevel` (1.21.1) et dans celui d'Iris (`iris$endLevelRender` au retour de `renderLevel`).
  **Pas encore vu en jeu avec un shaderpack.**
- *Create 6.0.10 + Create Aeronautics 1.3.3 + Sable 2.0.6* (serveur + client) : chargement sans erreur ; contraption
  Create (piston mécanique + croix de voiles, construite par commandes) assemblée et déplacée plusieurs fois devant
  la caméra : rendu correct par-dessus les LOD, aucun artefact, aucune erreur.

**Restant à tester** : véhicule Aeronautics en mouvement (son assemblage demande une interaction en jeu),
coût GPU de la passe (sera mesuré avec le protocole de l'objectif 3).

### Objectif 2 — LOD de haute qualité lors d'un zoom

Branche `feat/zoom-lod` (dépôt principal et core). DH 3.4.0 avait déjà un mécanisme de zoom
(`CameraZoom` : grossissement lu dans la matrice de projection de chaque image, donc compatible avec la
longue-vue et n'importe quel mod de zoom ; dans le cône de vue, la distance est divisée par le grossissement
pour choisir le niveau de détail). Nous l'avons amélioré, sans le dupliquer.

Commits du core (dans l'ordre) :
1. `Stabilize camera zoom: immutable snapshot, hysteresis and grace period`
2. `Use the tree's tick position for adjacent LOD detail checks`
3. `Prioritize LODs visible through a zoomed camera`
4. `Cache GPU buffers of dropped zoom LODs for quick re-zooming`

Corrections après relecture indépendante :
5. `Wait for the render buffer swap before ending a render build`
6. `Fix zoom buffer cache leak when closing the quad tree`
7. `Only restart the zoom grace period when the retained cone changes`
8. `Use a monotonic clock for zoom retention and cache ages`
9. `Only cache LODs that were refined because of the zoom`

#### Ce qui a changé, et pourquoi

**État du zoom thread-safe** (`CameraZoom`, `ZoomCone`, `CameraZoomUpdater`).
Avant, les champs de `CameraZoom.INSTANCE` étaient écrits par le thread de rendu et lus par le thread du
quad tree (toutes les 100 ms) sans synchronisation : un tick pouvait voir un grossissement d'une image et une
direction d'une autre. Désormais `CameraZoomUpdater` (thread de rendu, une fois par image, toujours ignoré
pendant la passe d'ombre d'Iris) calcule un instantané **immuable** `CameraZoom` publié via une référence
`volatile`. `LodQuadTree` le lit **une seule fois par tick** et l'utilise pour tout le tick.

**Hystérésis** (`ZoomStateMachine`, logique pure testée).
Le grossissement brut change à chaque image pendant une animation de zoom. Il est maintenant :
- quantifié par demi-niveau de détail (pas N = `quadraticBase^(N/2)`) ;
- augmenté immédiatement quand on zoome, mais diminué seulement quand il passe nettement sous le pas
  courant (marge d'un demi-pas) ;
- activé à partir de ×1,5 et désactivé seulement sous ×1,3 (les effets de FOV vanilla, l'arc, la nage ou le
  sprint ne déclenchent rien).
Résultat : l'arbre ne change d'avis que quelques fois pendant une animation de zoom, au lieu de chaque tick.

**Délai de grâce** : quand on dézoome (ou qu'on zoome moins fort), le cône précédent (le plus fort) est
conservé pendant `zoomQualityRetentionSeconds` secondes (5 par défaut). Les LOD fins restent donc affichés
et rezoomer dans ce délai est instantané. Le cône conservé sert uniquement à garder le détail, jamais à
prioriser le chargement. Il disparaît plus tôt si le nouveau zoom le couvre (même direction, au moins le même
grossissement). Le délai ne repart que lorsque le cône conservé est remplacé : des petits zooms répétés ailleurs
ne peuvent pas garder indéfiniment un cône fort. Les durées utilisent une horloge monotone (`System.nanoTime()`),
insensible aux changements de l'heure système.

**Priorité au cône de zoom.**
Pendant un zoom, tout le travail est ordonné par **distance apparente** (distance ÷ grossissement, augmentée
jusqu'à ×2 vers le bord du cône pour que le centre de l'écran passe en premier) au lieu de la distance réelle :
- chargement des données de rendu (`LodQuadTree.loadQueuedSections`) : les sections dans le cône sont
  soumises en premier (l'exécuteur de chargement est FIFO, l'ordre de soumission est donc la priorité) ;
  à l'intérieur du cône on garde « détail grossier d'abord » (raffinement progressif, pas de trous) ;
- recherche des positions à générer et file des positions manquantes (`LodQuadTree`,
  `QuadTreeTickNodeHolder`) ;
- file de génération du monde en solo (`WorldGenerationQueue`) ;
- file de requêtes LOD en multijoueur (`AbstractFullDataNetworkRequestQueue`, donc `RemoteWorldRetrievalQueue`).
Sans zoom (ou avec l'option désactivée), chaque comparateur retombe exactement sur l'ordre d'origine.
Sur un serveur dédié, aucun zoom n'est jamais publié : aucun changement de comportement côté serveur.

**Cache des LOD zoomés abandonnés** (`SizeBoundedLruCache`, `LodQuadTree`, `LodRenderSection`,
`LodBufferContainer`).
Quand une section qui n'existait qu'à cause du zoom est supprimée (fin du délai de grâce, ou panoramique
pendant le zoom), son `LodBufferContainer` déjà envoyé au GPU est placé dans un cache LRU borné au lieu d'être
libéré. Quand l'arbre recrée une section à cette position (on rezoome au même endroit), elle reprend ces
buffers immédiatement : ni lecture SQLite, ni reconstruction de la géométrie, ni nouvel envoi au GPU.
- *Choix des buffers GPU plutôt qu'un cache CPU* : le coût d'un rezoom vient de toute la chaîne (lecture SQLite
  des données + voisines, transformation, construction des quads, envoi au GPU). Garder les buffers GPU
  supprime toute cette chaîne et n'est pas invasif ici : `LodBufferContainer` est déjà un objet autonome dont
  la libération (`close()`) met elle-même les appels GL en file sur le thread de rendu. Un cache CPU
  (`ColumnRenderSource`) n'économiserait que la lecture SQLite et garderait la construction et l'envoi.
- *Quelles sections* : uniquement celles qui n'existaient qu'à cause du zoom. Pendant le parcours de l'arbre,
  quand un nœud n'est découpé qu'à cause du grossissement (sans zoom il serait déjà au bon détail), ses enfants
  et tous leurs descendants sont marqués `refinedForZoom` ; seules les sections marquées vont dans le cache.
  Les sections abandonnées en marchant, après une téléportation ou un changement de réglage de qualité
  (effondrement de l'arbre sur plusieurs niveaux) ne sont pas mises en cache.
- *Comptabilité mémoire* : taille des données de sommets + index envoyées (calculée avant l'envoi), plafond
  `zoomQualityCacheSizeInMb` (128 Mo par défaut, 0 = désactivé). C'est une estimation : surcoût du pilote et
  petit buffer d'uniformes non comptés.
- *Invalidation* : quand la position est rechargée (données modifiées par la génération, le réseau ou une
  modification de chunk, y compris les voisines qui sont rechargées avec elle), quand elle sort de l'arbre,
  quand le cache de rendu est vidé (changement de ressources ou de réglages), à la fermeture de l'arbre, et au
  bout de 5 minutes dans tous les cas. Des buffers créés pour un autre moteur de rendu ne sont jamais réutilisés.
- *Libération* : toute sortie du cache sans réutilisation appelle `LodBufferContainer.close()`, qui fait la
  suppression GL sur le thread de rendu (jamais d'appel GL depuis le thread du quad tree). À la fermeture de
  l'arbre, le cache est vidé dans la tâche de nettoyage, sous le verrou de tick et après la fermeture des
  sections ; un indicateur `closed` empêche tout nouveau tick et toute nouvelle mise en cache (sinon un tick
  concurrent pouvait remettre des buffers dans le cache après son vidage : fuite de VRAM).
- *Course corrigée* : le thread de construction attendait la fin de l'envoi GPU mais pas le remplacement de
  `renderBufferContainer` sur le thread de rendu ; la section pouvait alors passer pour « non occupée » trop tôt
  et l'ANCIEN container être mis en cache (données périmées) pendant que le nouveau fuyait. La construction
  attend maintenant la fin du remplacement.

**Cohérence du test des voisines (sans effet visible)** : `LodRenderSection.isAdjacentPosSameDetailLevel`
utilisait la position du joueur (`MC.getPlayerBlockPos()`) et l'état de zoom « en direct », alors que l'arbre
choisit les détails depuis la position de la caméra (par défaut) et l'instantané de zoom de son dernier tick.
Il utilise maintenant ceux du dernier tick de l'arbre. **Ce changement ne corrige aucun raccord visible** : la
relecture a montré que le résultat (`adjacentIsSameDetailLevel`) n'est jamais lu dans
`ColumnBox.makeAdjVerticalQuad`, il n'influence donc pas la géométrie dans DH 3.4.0. Le code est gardé
(inoffensif, cohérent si DH se remet à l'utiliser).

#### Limite « détail de section < 12 » : évaluée, conservée
Le boost de zoom ne s'applique qu'aux nœuds de détail de section < 12
(`FullDataUpdatePropagatorV2.HIGHEST_DOWNSAMPLE_DETAIL_LEVEL`). Au-delà, le propagateur ne pousse pas les
données d'un parent vers ses enfants (`setApplyToChild(false)`) : les enfants d'une section 12+ n'ont des
données que si elles ont été générées/reçues à leur propre niveau. Lever la limite ferait découper ces
sections en enfants vides ou partiels (trous ou scintillements) et demanderait de générer d'énormes zones
lointaines (chaque niveau en plus ×4 sections). En pratique la limite ne concerne que les très grandes
distances : le détail 12 n'est choisi qu'au-delà de ~4 096 blocs (qualité horizontale LOWEST),
~8 192 (LOW), ~12 288 (MEDIUM, par défaut) et ~36 000 blocs (EXTREME). **Décision : limite conservée.**
L'assouplir supposerait de propager les données vers le bas au-delà du niveau 12 (coût disque et CPU) ; à
revoir seulement si le besoin apparaît.

#### Qualité visuelle lointaine (objectif secondaire)
Pas de changement : la qualité verticale est déjà appliquée par niveau de détail des données
(`EDhApiVerticalQuality.calculateMaxNumberOfVerticalSlicesAtDetailLevel`), donc les LOD plus fins obtenus en
zoomant ont automatiquement plus de tranches verticales.

#### Options (Config → Avancé → Graphismes → Qualité)
| Option | Défaut | Rôle |
|---|---|---|
| `increaseQualityWhenZoomedIn` (existante) | `true` | Active tout le mécanisme. |
| `maxZoomQualityIncrease` (existante) | `4` (1-6) | Nombre max de niveaux de détail ajoutés par le zoom. |
| `zoomQualityRetentionSeconds` | `5` (0-60) | Délai de grâce après un dézoom ; 0 = abandon immédiat. |
| `zoomQualityCacheSizeInMb` | `128` (0-2048) | Mémoire GPU max du cache des LOD zoomés ; 0 = désactivé. |
| `prioritizeZoomedLods` | `true` | Charge et génère d'abord ce qui est visible dans le zoom. |

Clés de traduction ajoutées dans `en_us.json` et `fr_fr.json` (nom + `.@tooltip`), JSON validé.

#### Ce qui a été testé (et comment)
- Compilation : `./gradlew neoforge:assemble -PmcVer=1.21.1` → BUILD SUCCESSFUL.
- Tests unitaires JUnit (core) :
  `./gradlew core:test --tests tests.ZoomStateMachineTest --tests tests.SizeBoundedLruCacheTest --tests tests.QuadTreeTest --tests tests.DhSectionPosTest -PmcVer=1.21.1`
  → 54 tests, 0 échec (après les corrections de relecture) :
  - `ZoomStateMachineTest` (15) : seuils d'entrée/sortie, quantification, hystérésis des pas, absence de
    nouvel instantané quand le grossissement oscille, délai de grâce (expiration, dézoom progressif, rezoom au
    même endroit ou ailleurs, regard vertical, pas de prolongation par des zooms plus faibles ailleurs),
    grossissement par cône, ordre de priorité, marquage des sections affinées à cause du zoom ;
  - `SizeBoundedLruCacheTest` (7) : éviction LRU par taille, transfert de propriété, valeur trop grosse ou cache
    désactivé, réduction du plafond, remplacement, invalidation, expiration ;
  - `QuadTreeTest` et `DhSectionPosTest` (existants) : toujours verts.
- **En jeu** (avant les corrections de relecture ; 2026-12-07, branche locale d'intégration brouillard + zoom, serveur dédié de dev + client connecté,
  seed 8675309, caméra en (16.5, 150, 80.5) regard sud) : le zoom ×2 est simulé sans entrée clavier en mettant la
  vitesse de déplacement du joueur à 0 par RCON (`attribute Dev minecraft:generic.movement_speed base set 0`),
  ce qui divise le FOV par ~2 comme un mod de zoom.
  - zoom ×2, à 2 s : plaine lointaine encore en LOD grossier (plat, sans arbres) ; à 45 s : même zone en haute
    qualité (arbres distincts, cerisiers visibles) → montée en qualité dans le cône confirmée ;
  - dézoom 10 s (au-delà du délai de grâce de 5 s) puis rezoom : la haute qualité réapparaît en 1 s → cache confirmé ;
  - aucune erreur dans les logs client et serveur.
  Pas encore testé en jeu : longue-vue / mod de zoom réel, zoom en solo, plafond mémoire du cache, raccords.

#### À tester en jeu
1. **Longue-vue** (solo, monde déjà généré, distance de rendu ≥ 256 chunks) : viser une montagne lointaine ;
   le centre de la vue doit s'affiner en premier, puis le reste du cône. Pas de trous, pas de raccords visibles
   entre LOD de détails différents.
2. **Mod de zoom à animation progressive** (ex. Zoomify/OK Zoomer) : zoom/dézoom lents ; les LOD ne doivent
   pas se recharger en boucle pendant l'animation (activer `showRenderSectionStatus` en debug : peu de sections
   jaunes pendant l'animation).
3. **Dézoom puis rezoom en moins de 5 s** : affichage instantané (rien à recharger). Rezoom après 5 s au même
   endroit : quasi instantané grâce au cache (pas de passage par des LOD grossiers).
4. **Panoramique pendant le zoom** puis retour sur la zone initiale : réaffichage immédiat (cache).
5. **Plafond mémoire** : mettre `zoomQualityCacheSizeInMb` à 0, puis à une petite valeur (ex. 16) ; vérifier
   qu'il n'y a ni fuite de mémoire GPU (compteur VRAM du pilote/F3 stable après plusieurs cycles zoom/dézoom
   sur différentes zones), ni erreur GL dans les logs. Remettre 128.
6. **Données modifiées pendant la mise en cache** : zoomer sur une zone, dézoomer, attendre la fin du délai,
   modifier des blocs (ou laisser la génération finir) dans cette zone, rezoomer : les LOD doivent montrer
   l'état à jour.
7. **Changement de ressources / shaders (Iris)** et changement de réglage de qualité pendant qu'il y a des LOD
   en cache : pas de géométrie incorrecte ni de crash.
8. **Options** : `zoomQualityRetentionSeconds = 0` (abandon immédiat), `prioritizeZoomedLods = false` (ordre
   d'origine), `increaseQualityWhenZoomedIn = false` (aucun effet du zoom).
9. **Multijoueur** (serveur avec DH) : zoom sur une zone pas encore téléchargée ; les requêtes doivent viser
   d'abord le centre du zoom, sans dépasser les limites de débit du serveur ni provoquer d'erreurs réseau.
10. **Caméra libre / troisième personne** avec `useCameraPositionForQualityDropOff` activé : pas de raccords
   entre LOD de détails différents.
11. **Téléportation** dans la distance de rendu et **changement de qualité horizontale** sans zoom : le cache
   doit rester vide (aucun gain de VRAM inattendu).
12. **Changer de dimension / quitter le monde** juste après un zoom : pas de fuite de VRAM (le cache est vidé à
   la fermeture de l'arbre).

#### Risques connus
- Les buffers en cache occupent de la VRAM en plus (au maximum le plafond configuré).
- Une section reprise du cache garde la géométrie construite à l'époque. Les modifications de données (de la
  section ou de ses voisines) l'invalident ; pour le reste (non suivi), l'expiration à 5 minutes sert de filet.
- Les tâches déjà dans la file FIFO du chargeur avant le début du zoom restent devant les sections du cône ;
  la priorité ne s'applique qu'aux nouvelles soumissions.
- La priorité dans `WorldGenerationQueue` utilise le zoom du joueur local (solo / hôte LAN uniquement).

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
