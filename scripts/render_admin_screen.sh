#!/usr/bin/env bash
#
# Zeichnet die Seiten des Admin-Menues als Bild, so wie der Client sie zeichnet.
#
# Das Werkzeug benutzt dieselbe Klasse wie der Bildschirm
# (AdminLayout) - was hier zu sehen ist, ist also das, was im Spiel zu sehen
# ist. Damit laesst sich das Layout pruefen, ohne das Spiel zu starten.
#
# Aufruf:
#
#     bash scripts/render_admin_screen.sh [ZIELORDNER] [BREITE] [HOEHE]
#
# Zusaetzlich werden die Masken gezeichnet und geprueft: in der Maske steht nur
# der Inhalt des Feldes. So laesst sich sehen, ob der Inhalt das Feld
# verlaesst - zum Beispiel auf die Zeile der Seiten oder auf die Schaltflaeche
# unten.
#
# Voraussetzung: eine JRE (JAVA) und der ECJ-Compiler (ECJ) - beide liefert
# scripts/local_java_toolchain.sh.

set -euo pipefail

cd "$(dirname "$0")/.."

JAVA="${JAVA:-/tmp/jdkroot/jdk4py/java-runtime/bin/java}"
ECJ="${ECJ:-/tmp/jdt/package/jar/ctxo-jdt-analyzer-17.jar}"
ZIEL="${1:-/tmp/admin-preview}"
BREITE="${2:-854}"
HOEHE="${3:-480}"

if [ ! -f "$ECJ" ]; then
	echo "Der ECJ-Compiler fehlt ($ECJ)."
	echo "Der Weg liefert ihn: bash scripts/local_java_toolchain.sh"
	exit 1
fi

OUT="/tmp/sc-preview-out"

rm -rf "$OUT"
mkdir -p "$OUT"

echo "Uebersetze ..."

"$JAVA" -cp "$ECJ" org.eclipse.jdt.internal.compiler.batch.Main \
	-nowarn -proc:none -d "$OUT" -source 21 -target 21 \
	src/client/java/com/samplecraft/secureclientadditions/client/AdminLayout.java \
	scripts/AdminScreenPreview.java

echo "Zeichne ..."

"$JAVA" -cp "$OUT" AdminScreenPreview "$ZIEL" "$BREITE" "$HOEHE"

echo "Zeichne die Masken ..."

MASKEN="${ZIEL}-maske"

rm -rf "$MASKEN"

"$JAVA" -cp "$OUT" AdminScreenPreview "$MASKEN" "$BREITE" "$HOEHE" maske

echo "Pruefe die Masken ..."

python3 scripts/check_admin_preview.py "$MASKEN" "$BREITE" "$HOEHE"

echo
echo "Die Bilder liegen in $ZIEL"
echo "Die Masken liegen in $MASKEN"
