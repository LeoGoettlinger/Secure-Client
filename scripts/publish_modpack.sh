#!/usr/bin/env bash
#
# Veroeffentlicht den Stand des SC-ModPack-Repos.
#
# Die Mod laedt ihre Konfiguration aus
#
#     https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/
#
# Der Inhalt des ModPack-Repos und die beiden Skripte stammen aus diesem Repo:
# die Konfiguration kommt vom Branch arena/d9c41493-sc-modpack, die Skripte aus
# dem Ordner scripts/ hier. Das Skript holt beides, prueft es und schiebt es
# nach main.
#
# Aufruf:
#
#     bash scripts/publish_modpack.sh
#
# Voraussetzung: Schreibrechte auf LeoGoettlinger/SC-ModPack.

set -euo pipefail

REPO="https://github.com/LeoGoettlinger/SC-ModPack.git"
BRANCH="arena/d9c41493-sc-modpack"
TARGET="main"
MOD_REPO="$(cd "$(dirname "$0")/.." && pwd)"

WORKDIR="$(mktemp -d)"
trap 'rm -rf "$WORKDIR"' EXIT

echo "== Klone $REPO"
git clone --quiet "$REPO" "$WORKDIR/repo"
cd "$WORKDIR/repo"

echo "== Hole $BRANCH"
git fetch --quiet origin "$BRANCH"

echo "== Bereite $TARGET vor"
git checkout --quiet -B "$TARGET" "origin/$TARGET"

if git show-ref --verify --quiet "refs/remotes/origin/$BRANCH"; then
    echo "== Uebernehme die Konfiguration von $BRANCH"
    git checkout --quiet "origin/$BRANCH" -- secure-client/
else
    echo "   Achtung: der Branch $BRANCH gibt es nicht mehr - die Konfiguration bleibt unveraendert."
fi

echo "== Uebernehme die Skripte aus dem Mod-Repo"
for SCRIPT in check_prompt generate_allowlist test_generate_allowlist; do
    if [ -f "$MOD_REPO/scripts/$SCRIPT.py" ]; then
        cp "$MOD_REPO/scripts/$SCRIPT.py" "scripts/$SCRIPT.py"
        echo "   scripts/$SCRIPT.py"
    fi
done

echo "== Pruefe die Konfiguration (Fehler: 0 wird erwartet)"
python3 scripts/check_prompt.py secure-client --strict

git add -A

if git diff --cached --quiet; then
    echo
    echo "== Alles ist schon auf $TARGET - es gibt nichts zu veroeffentlichen."
else
    git -c user.email="arena@local" -c user.name="Arena" commit --quiet -m \
        "Die Konfiguration des Secure Client Additions aktualisieren

Die Konfiguration kommt vom Branch $BRANCH, die Skripte aus dem Mod-Repo."

    echo "== Push nach origin/$TARGET"
    git push origin "$TARGET":"$TARGET"
fi

echo
echo "== Fertig. Die Mod liest ihre Konfiguration jetzt aus:"
echo "   https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/"
echo "   https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/allowlist.json"
