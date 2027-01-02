# Tests Nota

Tests JVM de la logique pure (`Core.java`) : recherche/filtres et
opérateurs avancés, tri, épinglage/archive/corbeille/purge, listes à
cocher, libellés, liens `[[...]]`/rétroliens/renommage (spans
recalés), tags et compteurs, graphe, note du jour, modèles, sommaire,
compteurs, migration des données 0.1.1 et 0.2.1, export→import JSON sans
perte, imports invalides rejetés, fusion sans écrasement, Markdown
aller-retour, volume de 1000 notes,
listes intelligentes 0.3.0 (retour à la ligne qui continue case/puce/
numéro, sortie de liste sur ligne vide, désindentation, raccourcis
Markdown `-`/`[]`/`#`/`>`, indentation, renumérotation, tout cocher),
styles riches et fond personnalisé en aller-retour JSON, Markdown
riche (titres, citation, listes indentées/numérotées, barré, code),
et logique de mise à jour (`UpdateLogic.java`) : comparaison de
versions (plus récent/égal/plus ancien), `update.json` invalides
rejetés, échec de vérification jamais « à jour », empreinte
SHA-256 conforme acceptée et différente rejetée.

```bash
export JAVA_HOME=/chemin/jdk17
mkdir -p build/test-classes
$JAVA_HOME/bin/javac -encoding UTF-8 -d build/test-classes \
  app/src/main/java/fr/dartist/nota/Core.java \
  app/src/main/java/fr/dartist/nota/UpdateLogic.java tests/NotaTests.java
$JAVA_HOME/bin/java -cp build/test-classes NotaTests
```

Dernier résultat (2027-01-02, 0.3.0 personnalisation) : **117/117 tests réussis**.
Le rendu et les gestes sur appareil réel (panneaux Texte/Liste/Fond,
zone tactile des cases, retour à la ligne au clavier du téléphone,
dégradés/motifs, annuler/refaire) restent à valider sur un vrai
appareil : les tests JVM ne prouvent pas l'interface.
