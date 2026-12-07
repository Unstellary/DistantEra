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

## Benchmarks

_(À venir : protocole de mesure de référence, puis mesures avant/après pour chaque optimisation.)_
