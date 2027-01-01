# Audit complet de Nota — 2027-01-01 (0.1.1 → 0.2.0)

Audit du code publié en 0.1.1 (`Core`, `MainActivity`, `UpdateChecker`,
`UpdateLogic`, `ApkProvider`, manifeste, `build.sh`, tests), puis
améliorations en prenant les comportements publics d'Obsidian comme
inspiration. Réimplémentation originale en boîte noire licite : aucun
code, asset ni texte repris d'Obsidian.

Chaque point est classé : **bug prouvé** (preuve dans le code, corrigé
en 0.2.0), **amélioration retenue** (faite en 0.2.0), ou **reporté**
(avec raison). Ce qui n'est pas prouvé n'a pas été « corrigé » au hasard.

## Bugs prouvés, corrigés en 0.2.0

1. **Perte possible si le fichier de notes est illisible.**
   `loadData()` repartait à vide après copie de secours, et la première
   sauvegarde écrasait le fichier d'origine : les notes ne survivaient
   que dans une copie `nota-illisible-*.json` sans moyen de la restaurer
   dans l'appli. → Sauvegarde atomique renforcée : écriture + `fsync`,
   copie de la dernière version saine en `nota.json.bak` avant chaque
   remplacement, et au chargement, repli automatique sur ce `.bak`
   avant de repartir à vide.
2. **Écriture disque à chaque autosave, même sans changement.**
   `saveEditor()` appelait `saveData()` inconditionnellement : tout le
   fichier JSON était réécrit toutes les 450 ms de frappe, même à
   l'identique. → Écriture seulement si le contenu a changé, délai
   porté à 700 ms.
3. **Gras d'un titre de section perdu.**
   Le gras décoratif d'un titre était un vrai `StyleSpan` gras ;
   `extractSpans()` le confondait avec un gras utilisateur de même
   plage et le jetait, et retirer le titre supprimait ce gras.
   → Le gras est porté par le span de titre lui-même
   (`updateDrawState`/`updateMeasureState`), plus aucun span décoratif.
4. **Aperçu des cartes : styles décalés après des lignes vides.**
   Le bloc d'aperçu reconstruisait le texte ligne à ligne sans les
   lignes vides, donc les positions des spans ne correspondaient plus
   au corps. → Le bloc est la sous-chaîne exacte du corps.
5. **Changement de couleur = éditeur rouvert.**
   Choisir une couleur rouvrait tout l'éditeur : curseur, défilement
   et styles en attente perdus. → Seul le fond change, sur place.
   Même traitement pour l'épingle (curseur et défilement restaurés).
6. **Recherche recalculée en entier à chaque frappe.**
   Normalisation (accents) de toutes les notes à chaque caractère.
   → Cache de recherche par note, invalidé quand le contenu change.
7. **Analyse d'`update.json` fragile.**
   Les champs étaient cherchés par `indexOf` : un champ cité dans le
   texte des notes pouvait être pris pour le vrai. → Vrai parseur JSON
   (celui de `Core`), validations inchangées (URL exacte, SHA-256).
8. **Import sans limite de taille.** Un fichier énorme était lu en
   mémoire en entier. → Refus au-delà de 50 Mo, avant analyse.
   Lecture de flux corrigée au passage (`read() != -1`).
9. **Libellés fantômes conservés.** Un `labelId` sans libellé
   correspondant survivait à l'import et au chargement. → Retirés à
   l'analyse (notes conservées), doublons dédupliqués, dates négatives
   et couleurs de libellé hors limites assainies.
10. **Note vide épinglée/libellée supprimée à la fermeture.**
    Une nouvelle note vide mais épinglée, colorée ou libellée était
    jetée. → Conservée si elle porte un de ces réglages.
11. **Partage entrant vide créait une note vide.** → Ignoré.
12. **Icônes émojis incohérentes** (📌/📍/🎨/🏷 dans l'éditeur, la
    sélection et les cartes) : rendu variable selon l'appareil, 📍
    trompeur pour « épingler ». Confirmé « pas fini ». → Icônes
    dessinées maison (épingle, palette, étiquette, menu, retour,
    graphe, calendrier, palette d'actions), même trait partout.
13. **Zones tactiles sous 48 dp** (boutons d'en-tête 42 dp, chips,
    actions de sélection, options de dialogue) et **texte blanc sur
    accent clair** (orange/vert) au contraste faible. → Cibles
    agrandies, descriptions d'accessibilité ajoutées, couleur de texte
    sur accent choisie selon la luminance.
14. **`build.sh` pouvait signer en silence avec une clé de dev**
    si la clé stable était absente : APK impossible à installer
    par-dessus la version publiée, sans avertissement. → Avertissement
    explicite. Chemins de classes passés en tableau (espaces tolérés).
15. **`ApkProvider` ne vérifiait que le nom du fichier.** →
    Contrôle du chemin canonique dans `cache/updates` en plus.

## Améliorations retenues (cœur Obsidian adapté mobile, 0.2.0)

- **Liens `[[Titre]]`** : colorés et cliquables dans l'éditeur et les
  aperçus, suggestions pendant la frappe de `[[` (notes existantes +
  création), alias `[[Titre|texte]]` et `[[Titre#Section]]` reconnus,
  lien vers une note absente = création proposée, **renommage d'une
  note = liens mis à jour** dans les autres notes (spans recalés).
- **Rétroliens** : « Notes qui mentionnent celle-ci » et « Liens vers »
  sous le corps de la note, tap pour ouvrir.
- **Tags `#mot`** : reconnus (hors liens), chips cliquables sur les
  cartes et dans l'éditeur, chips de filtre à l'accueil, écran Tags
  avec compteurs.
- **Graphe** : écran dédié, nœuds = notes (taille selon les liens),
  traits = liens, tap ouvre la note, pincer pour zoomer, glisser pour
  déplacer ; au-delà de 300 notes, les plus liées sont affichées et la
  limite est annoncée dans l'écran.
- **Note du jour** : bouton calendrier à l'accueil et dans la palette,
  crée ou rouvre la note datée (une seule par jour, retrouvée par sa
  date même si le titre change).
- **Modèles** : Réunion, Projet, Journal, Idée, avec `{{date}}`.
- **Sommaire** de la note (titres de section, tap = défilement),
  **compteur mots/caractères et temps de lecture** dans l'éditeur.
- **Recherche avancée** : `tag:`, `#tag`, `libellé:`, `titre:`,
  `épinglée`, `liste`, `journal`, phrases entre guillemets, extrait
  surligné sur les cartes, aide intégrée.
- **Palette d'actions** filtrable (bouton dédié, appui long sur +,
  menu) : nouvelle note, note du jour, modèle, graphe, tags,
  libellés, archive, corbeille, aide recherche, réglages.
- **Dupliquer une note**, grille d'accueil équilibrée en hauteur,
  compteurs tags/liens dans les Réglages.

Compatibilité : les données et exports 0.1.1 s'ouvrent sans perte
(champ `dailyDate` optionnel, format JSON inchangé en version 1, un
ancien export reste importable, liens et tags sont du texte donc
conservés tels quels en Markdown).

## Comparatif Obsidian (état après 0.2.0)

| Fonction | Nota |
|---|---|
| Liens `[[...]]` + suggestions | Présent |
| Rétroliens | Présent |
| Graphe | Présent (300 notes max affichées, annoncé) |
| Tags `#mot` + compteurs | Présent |
| Note du jour | Présent |
| Modèles | Partiel (4 intégrés, pas de modèles perso) |
| Sommaire / plan de la note | Présent |
| Compteur de mots | Présent |
| Recherche avancée | Partiel (opérateurs de base, pas de regex) |
| Palette de commandes | Présent (actions de l'appli) |
| Signets | Partiel (épinglées = signets) |
| Dossiers | Absent (libellés + tags à la place) |
| Propriétés / frontmatter | Absent (reporté, voir plus bas) |
| Pièces jointes / images | Absent (vague 2 prévue) |
| Historique des versions | Absent (vague 2 prévue) |
| Canvas | Absent |
| Plugins / thèmes communautaires | Absent (volontaire : aucune dépendance) |
| Synchro multi-appareils | Absent (vague 3 : synchro par dossier) |
| Édition Markdown source | Partiel (export/import Markdown, édition riche) |
| Blocs / transclusion `![[...]]` | Absent |
| Alias de note | Partiel (alias de lien seulement) |

## Reporté, avec raison

- **Propriétés/frontmatter YAML à l'export Markdown** : la ligne `---`
  sert déjà de séparateur entre notes dans l'import actuel ; ajouter du
  frontmatter sans refondre le format risquerait de casser les imports
  existants. À faire avec un format d'export v2 réfléchi.
- **Modèles personnalisés, dossiers, canvas, plugins** : hors du
  périmètre « hybride rapide » validé ; les libellés et tags couvrent
  l'organisation pour l'instant.
- **Images, rappels, widget, verrouillage, historique** : vague 2 du
  cahier des charges, inchangée.
- **Ancrage du défilement sur la première carte visible** : la position
  en pixels est conservée après chaque action et au retour de
  l'éditeur ; un ancrage par carte demanderait de refondre la grille
  en liste recyclée, non prouvé nécessaire à ce stade.
- **`allowBackup=true`** : la sauvegarde Android peut inclure les notes
  (utile en cas de changement de téléphone, mais contraire au « tout
  sur l'appareil » strict). Non tranché sans l'avis de Damien.
- **Mot de passe de la clé de signature** (`android`, dans `build.sh`) :
  la clé vit hors dépôt ; la changer imposerait de re-signer et de
  réinstaller. Signalé, non modifié.
- **Version dupliquée** (`build.sh` et `MainActivity`) : risque de
  dérive connu, vérifié à chaque livraison ; pas de génération
  automatique pour l'instant.

## Vérification

- Tests JVM : **79/79** (52 existants adaptés + liens, rétroliens,
  renommage avec spans recalés, tags, opérateurs de recherche, graphe,
  note du jour, modèles, sommaire, compteurs, migration 0.1.1,
  export/import, 1000 notes).
- Build complet, signature vérifiée, même certificat que la 0.1.1,
  permissions inchangées (`INTERNET` + `REQUEST_INSTALL_PACKAGES`,
  mise à jour uniquement), prénom absent du code et des docs.
- **Non testé sur Pixel** : rendu des icônes dessinées, tap sur les
  liens/tags dans l'éditeur, suggestions `[[`, graphe (gestes, zoom),
  palette, note du jour. Le premier lancement sur l'appareil reste le
  vrai test de l'interface.
