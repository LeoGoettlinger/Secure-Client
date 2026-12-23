#!/usr/bin/env bash
# Richtet eine lokale Java-Werkzeugkette ein, mit der der Quellbaum ohne Gradle
# uebersetzt werden kann.
#
#   bash scripts/local_java_toolchain.sh
#   echo "$ECJ" "$JAVA"
#
# Der Gradle-Build in der CI ist die eigentliche Pruefung - er baut gegen die
# genauen Abhaengigkeiten von Fabric und Minecraft. Dieser Weg ist nur da, um
# schnell zu sehen, ob der Code ueberhaupt uebersetzt wird und die Tests gruen
# sind, ohne dass Gradle laufen muss.
#
# Er braucht zwei Dinge, die beide ueber das Netz kommen:
#
#   * eine JRE - das Python-Paket "jdk4py" bringt sie mit,
#   * den Eclipse-Compiler (ECJ) - er steckt in der Sprachserver-Version von
#     "vscode-java", die das npm-Registry als Paket "@vscjava/java-language-server"
#     anbietet.
#
# Beide landen in /tmp - sie gehoeren nicht ins Repository.
set -euo pipefail

PREFIX="${PREFIX:-/tmp/sc-toolchain}"
VENV="$PREFIX/venv"
JLS="$PREFIX/jls"
JAR_VERSION="0.1.2"

mkdir -p "$PREFIX"

if [ ! -x "$VENV/bin/python" ]; then
	echo "Richte die JRE ein ..."

	python3 -m venv "$VENV"
	"$VENV/bin/pip" install --quiet --disable-pip-version-check jdk4py
fi

if [ ! -d "$JLS/package/server/plugins" ]; then
	echo "Richte den Eclipse-Compiler ein ..."

	rm -rf "$JLS"
	mkdir -p "$JLS"
	curl -sSL -o "$JLS/jls.tgz" \
		"https://registry.npmjs.org/@vscjava/java-language-server/-/java-language-server-${JAR_VERSION}.tgz"
	tar xzf "$JLS/jls.tgz" -C "$JLS"
fi

JAVA="$("$VENV/bin/python" -c 'import jdk4py; print(jdk4py.JAVA_HOME)')/bin/java"
ECJ="$(find "$JLS/package/server/plugins" -name 'org.eclipse.jdt.core.compiler.batch_*.jar' | head -1)"

if [ ! -x "$JAVA" ] || [ -z "$ECJ" ]; then
	echo "Die Werkzeugkette ist unvollstaendig." >&2
	exit 1
fi

export JAVA ECJ

echo "JAVA=$JAVA"
echo "ECJ=$ECJ"
