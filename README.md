# Nota

Application de notes Android, hybride : rapide comme un bloc-notes,
plus complète sans devenir une usine à gaz. Notes stockées
**uniquement sur l'appareil** — aucun compte, aucune publicité,
aucune télémétrie. Internet sert uniquement à la mise à jour
directe depuis GitHub (voir plus bas) : aucune note n'est envoyée.

## Vague 1 (0.1.0, mise à jour directe en 0.1.1)

- Notes texte (titre + contenu), enregistrement automatique local.
- Mise en forme : gras, italique, titres de section, listes à puces,
  listes à cocher (cases cliquables dans l'éditeur et sur les cartes).
- Épingler, archiver, corbeille (restaurer, suppression définitive
  confirmée, purge automatique réglable), couleurs de note.
- Libellés : créer, renommer, supprimer, filtrer.
- Recherche instantanée (insensible aux accents), filtres
  Tout / Épinglées / Listes / libellés, tri, grille ou liste,
  sélection multiple par appui long avec actions groupées et annulation.
- Partage entrant (texte d'une autre appli crée une note) et sortant.
- Export/import via le sélecteur de fichiers : JSON (sans perte) et
  Markdown. Import tout-ou-rien, jamais d'écrasement silencieux.
- Réglages : thème clair/sombre/système, couleur d'accent, affichage,
  tri par défaut, durée de corbeille, version.
- Mise à jour directe (0.1.1) : vérification discrète à l'ouverture et
  bouton « Vérifier les mises à jour » dans les Réglages ; proposition
  immédiate si une version plus récente est publiée, téléchargement
  avec progression, empreinte SHA-256 vérifiée avant installation.

Vagues suivantes (non incluses) : rappels, widget, images, dictée,
verrouillage, synchro par dossier et version PC.

## Technique

Java natif, aucune dépendance, aucun Gradle : compilation par
`build.sh` (aapt2, javac, d8, zipalign, apksigner), minSdk 26,
targetSdk 35, package `fr.dartist.nota`.

```bash
export JAVA_HOME=/chemin/jdk17
export ANDROID_HOME=/chemin/android-sdk
./build.sh   # produit build/Nota-0_1_1.apk
```

La clé de signature stable vit hors du dépôt
(`~/workspace/toolchains/nota.keystore` ou `$NOTA_KEYSTORE`) et ne
doit jamais être commitée.

## Mise à jour directe et publication d'une version

Nota lit `update.json` en brut sur la branche `main` du dépôt
(`https://raw.githubusercontent.com/dartist-fr/nota/main/update.json`,
sans API GitHub limitée), compare `versionCode` à la version installée
et, si une version plus récente existe, la propose immédiatement.
Le bouton « Vérifier les mises à jour » des Réglages répond toujours
explicitement : à jour, nouvelle version, ou vérification impossible
(un échec réseau ne dit jamais « à jour »). L'APK est téléchargé
depuis l'asset de la release GitHub, son SHA-256 est vérifié avant
installation (rejet si différent), puis l'installateur Android prend
le relais (autorisation « installer des applications » demandée par
Android la première fois).

Permissions : `INTERNET` et `REQUEST_INSTALL_PACKAGES`, uniquement
pour ce mécanisme.

Pour publier une nouvelle version :

1. Monter `VERSION_NAME`/`VERSION_CODE`/`APK_NAME` dans `build.sh`
   (et `VERSION`/`VERSION_CODE` dans `MainActivity.java`).
2. `./build.sh` avec la clé stable hors dépôt, lancer les tests
   (voir `TESTS.md`).
3. Calculer le SHA-256 de l'APK produit et mettre à jour
   `update.json` (version, versionCode, apkUrl, sha256, notes).
4. Publier le code et `update.json` sur `main`, créer la release
   GitHub `vX.Y.Z` (marquée Latest) avec l'asset `Nota-X_Y_Z.apk`
   exactement conforme à l'empreinte annoncée.
5. Relire `update.json` en ligne et vérifier l'empreinte de l'asset
   de la release avant d'annoncer la version.

## Licence

MIT — voir le fichier `LICENSE`.
