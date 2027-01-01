#!/usr/bin/env bash
# Compilation de Nota avec les outils officiels du SDK Android
# (aapt2, javac, d8, zipalign, apksigner), sans Gradle ni dépendance.
# Prérequis : JAVA_HOME (JDK 17), ANDROID_HOME (SDK Android).
# Produit : build/Nota-0_2_1.apk
# Signature : clé stable HORS du dépôt (NOTA_KEYSTORE, à défaut
# ~/workspace/toolchains/nota.keystore, sinon clé de dev dans build/).
set -euo pipefail
cd "$(dirname "$0")"

VERSION_NAME="0.2.1"
VERSION_CODE=4
MIN_SDK=26
TARGET_SDK=35
PACKAGE="fr.dartist.nota"
APK_NAME="Nota-0_2_1.apk"

JAVA_HOME="${JAVA_HOME:?Définis JAVA_HOME vers un JDK 17}"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Définis ANDROID_HOME vers le SDK Android}}"
PLATFORM="$(ls "$SDK/platforms" | sort -V | tail -1)"
BUILD_TOOLS="$(ls "$SDK/build-tools" | sort -V | tail -1)"
BT="$SDK/build-tools/$BUILD_TOOLS"
ANDROID_JAR="$SDK/platforms/$PLATFORM/android.jar"
echo "SDK : plateforme $PLATFORM, build-tools $BUILD_TOOLS"

OUT=build
rm -rf "$OUT/gen" "$OUT/classes" "$OUT/dex"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$ANDROID_JAR" \
  --manifest app/src/main/AndroidManifest.xml \
  "$OUT/res.zip" \
  --java "$OUT/gen" \
  --min-sdk-version "$MIN_SDK" --target-sdk-version "$TARGET_SDK" \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME"

find app/src/main/java "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 \
  -classpath "$ANDROID_JAR" -d "$OUT/classes" @"$OUT/sources.txt"

mapfile -t CLASS_FILES < <(find "$OUT/classes" -name '*.class')
"$BT/d8" --lib "$ANDROID_JAR" --min-api "$MIN_SDK" --output "$OUT/dex" \
  "${CLASS_FILES[@]}"
cp "$OUT/unsigned.apk" "$OUT/with-dex.apk"
(cd "$OUT/dex" && zip -q ../with-dex.apk classes*.dex)
"$BT/zipalign" -f -p 4 "$OUT/with-dex.apk" "$OUT/aligned.apk"

KEYSTORE="${NOTA_KEYSTORE:-}"
if [ -z "$KEYSTORE" ] && [ -f "$HOME/workspace/toolchains/nota.keystore" ]; then
  KEYSTORE="$HOME/workspace/toolchains/nota.keystore"
fi
if [ -z "$KEYSTORE" ]; then
  KEYSTORE="$OUT/dev.keystore"
  echo "ATTENTION : clé stable introuvable, clé de développement utilisée :"
  echo "cet APK ne s'installera PAS par-dessus la version publiée."
fi
if [ ! -f "$KEYSTORE" ]; then
  echo "Génération d'une clé de signature : $KEYSTORE"
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEYSTORE" \
    -storepass android -keypass android -alias nota \
    -dname "CN=Nota,O=dartist-fr,C=FR" -keyalg RSA -keysize 2048 \
    -validity 10000 >/dev/null 2>&1
fi
echo "Signature : $KEYSTORE"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android \
  --key-pass pass:android --out "$OUT/$APK_NAME" "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT/$APK_NAME"
"$BT/aapt" dump badging "$OUT/$APK_NAME" | head -5 || true
echo "APK produit : $OUT/$APK_NAME (version $VERSION_NAME, package $PACKAGE)"
