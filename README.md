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

## 0.2.0 — liens, tags et graphe (inspiration Obsidian)

Audit complet dans `AUDIT.md` (bugs prouvés corrigés : sauvegarde avec
filet `.bak`, autosave sans écriture inutile, icônes dessinées maison,
zones tactiles et contrastes). Ajouts, en réimplémentation originale :

- Liens `[[Titre]]` cliquables, suggestions en tapant `[[`, création
  proposée si la note n'existe pas, renommage qui met les liens à jour,
  rétroliens (« Notes qui mentionnent celle-ci »).
- Tags `#mot` : chips cliquables, écran Tags avec compteurs, filtres.
- Graphe des notes liées (tap ouvre, pincer zoome, 300 notes max
  affichées avec limite annoncée).
- Note du jour, modèles (Réunion, Projet, Journal, Idée), sommaire,
  compteur mots/caractères et temps de lecture.
- Recherche avancée (`tag:`, `libellé:`, `titre:`, `épinglée`,
  `liste`, `journal`, phrases entre guillemets) avec extraits surlignés,
  palette d'actions filtrable, duplication de note.

Données et exports 0.1.1 compatibles sans perte. Vagues suivantes
(non incluses) : rappels, widget, images, dictée, verrouillage,
synchro par dossier et version PC.

## 0.3.0 — personnalisation du texte et du fond, listes intelligentes

Barre d'édition repensée en panneaux **Texte / Liste / Fond**
(états actifs visibles, annuler/refaire dans l'éditeur), en
réimplémentation originale inspirée des comportements publics des
applications de notes :

- **Listes** : cases plus grandes, zone tactile élargie (~48dp) dans
  l'éditeur et sur les cartes ; retour à la ligne = case/puce/numéro
  suivant automatique (même indentation), sur une ligne vide on sort
  de la liste ; case cochée = texte barré et atténué partout ;
  indenter/désindenter (sous-listes), tout cocher/décocher,
  renumérotation automatique ; raccourcis de frappe `-`, `[]`, `#`,
  `##`, `###`, `>` suivis d'une espace.
- **Texte** : gras, italique, souligné, barré, code, titres H1/H2/H3,
  citation, alignement gauche/centre/droite, tailles (A−/A/A+/A++),
  couleur du texte (8 teintes), surlignage (6 teintes), effacer le
  style, recherche dans la note. Le style s'applique à la sélection
  ou à la frappe qui suit.
- **Fond de la note** : 16 couleurs, 6 dégradés, motifs discrets
  (points, grille, lignes de cahier), couleur libre (curseurs RVB),
  police par note (sans, serif, mono, manuscrite, condensée),
  interligne réglable. Le fond s'applique à l'éditeur et à la carte,
  avec contraste du texte automatique.
- **Réglages** : taille de texte, police et fond par défaut des
  nouvelles notes.

Compatibilité : les notes 0.2.1 s'ouvrent sans perte (nouveaux champs
optionnels). L'export **JSON** conserve tout. L'export **Markdown**
conserve listes (indentées/numérotées), titres, citation, gras,
italique, barré, souligné, code et surlignage ; les couleurs de
texte, tailles, alignements, police, interligne et fond n'existent
pas en Markdown et ne passent donc que par le JSON.

## Technique

Java natif, aucune dépendance, aucun Gradle : compilation par
`build.sh` (aapt2, javac, d8, zipalign, apksigner), minSdk 26,
targetSdk 35, package `fr.dartist.nota`.

```bash
export JAVA_HOME=/chemin/jdk17
export ANDROID_HOME=/chemin/android-sdk
./build.sh   # produit build/Nota-0_3_0.apk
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
