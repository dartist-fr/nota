# Tests Nota

Tests JVM de la logique pure (`Core.java`) : recherche/filtres et
opérateurs avancés, tri, épinglage/archive/corbeille/purge, listes à
cocher, libellés, liens `[[...]]`/rétroliens/renommage (spans
recalés), tags et compteurs, graphe, note du jour, modèles, sommaire,
compteurs, migration des données 0.1.1, export→import JSON sans
perte, imports invalides rejetés, fusion sans écrasement, Markdown
aller-retour, volume de 1000 notes,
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

Dernier résultat (2027-01-01, 0.2.0 liens/tags/graphe) : **79/79 tests réussis**.
Le rendu, les gestes (liens cliquables, suggestions `[[`, graphe),
le téléchargement réel et l'installation depuis l'appli restent à
valider sur un vrai appareil.
