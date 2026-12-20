# SkyMap (Forge 1.20.1)

Carte du monde en direct, façon BlueMap/Dynmap (2D simplifiée), consultable **dans le jeu (touche O, sans navigateur)** ou dans un navigateur web.

- **Serveur** : requis.
- **Client** : requis seulement pour la carte en jeu. Un joueur sans le mod peut se connecter (et utiliser la carte web).

## Ce que fait le mod
- Serveur HTTP intégré (port **8100** par défaut) avec une carte Leaflet : zoom, déplacement, coordonnées sous la souris.
- Rendu vue de dessus avec relief et profondeur d'eau (couleurs de carte vanilla). Nether : le plafond est ignoré.
- Joueurs en direct (liste cliquable) + météo SkyWeather à leur position si installé.
- Pistes et balises NDB de **SkyATC** si installé (calque « Pistes & balises »).
- **Avions en direct** (IFS / Immersive Vehicles et autres mods d'aviation) : icône orientée selon le cap, traînée, pilote, altitude (ft) et vitesse (kt), rafraîchis chaque seconde, + liste cliquable.
- Une carte par dimension (sélecteur).
- Tuiles PNG stockées dans `<monde>/skymap/<dimension>/`.

## Comment la carte se remplit
Les chunks sont rendus : (1) toutes les 2 s autour de chaque joueur (rayon `renderRadius`), (2) juste avant leur déchargement.
Explore le monde pour le dévoiler. Les zones jamais chargées restent vides (pas de pré-rendu depuis les fichiers de région).

## Carte en jeu (touche O)
- Plein écran, molette = zoom, glisser = déplacer, clic sur un joueur/avion/train = le suivre, survol = infos.
- Boutons : Joueurs / Avions / Metro / Pistes (on/off), Dimension, Moi.
- Les tuiles sont envoyées par le serveur au client (pas besoin d'ouvrir de port pour la carte en jeu).
- Config : `inGameMap` (activer/couper), `webEnabled` (couper le serveur web si tu n'en veux pas).
- La touche se change dans Options > Contrôles > SkyMap.

## Métros et trains (MTR)
L'écran en jeu sait déjà dessiner lignes, stations et trains en mouvement (format décrit dans `TransitBridge.java`),
mais **la lecture des données de Minecraft Transit Railway n'est pas branchée** : ses trains ne sont pas des entités
et leurs données dépendent de la version exacte du mod. Il faut le jar de MTR pour écrire `TransitBridge.collect`.

## Afficher les avions d'IFS
Les avions sont des entités. Le mod les repère par leur id (config `aircraftEntities`, par défaut quelques modids courants), et affiche aussi **toute entité de mod pilotée par un joueur** (`showRiddenModdedEntities`).
Si ton avion n'apparaît pas : place-toi près de lui et tape `/skymap entities` pour lire l'id exact (ex. `ifs:plane`), puis ajoute-le (ou son modid) à `aircraftEntities`.
Vitesse et cap sont calculés depuis le déplacement réel ; l'altitude est relative à Y=63 comme dans SkyATC.

## Utilisation
- Ouvre `http://<ip-du-serveur>:8100/` (en solo : `http://localhost:8100/`).
- Ouvre le port TCP 8100 dans le pare-feu / redirection de ports.
- Commandes (OP 2) : `/skymap url`, `/skymap refresh [rayon]`.
- Config : `config/skymap-common.toml` (port, adresse d'écoute, rayon, joueurs visibles, calque ATC).
  Mets `bindAddress = "127.0.0.1"` pour un accès local seulement (ex. derrière un reverse proxy).

## Compiler
1. Récupère le MDK Forge **1.20.1-47.3.0**, copie `gradlew`, `gradlew.bat` et `gradle/` ici (ou Gradle 8.x).
2. `./gradlew build` → jar dans `build/libs/`.

## Limites connues
- 2D uniquement (pas de vue 3D comme BlueMap).
- La page charge Leaflet depuis unpkg.com : le navigateur doit avoir Internet.
- Pas d'authentification : la carte (positions des joueurs comprises) est publique pour qui a l'adresse. Désactive `showPlayers` si besoin.
- Rendu en jeu : une tuile arrive en ~0,1-0,5 s ; les zones jamais explorées restent vides.
- Non compilé ni testé en jeu ici : à valider avec `./gradlew runServer`.
