#!/usr/bin/env bash
#
# Legt den fertigen Inhalt des SC-ModPack-Repos auf main.
#
# Die Mod laedt ihre Konfiguration aus
#
#     https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/
#
# Der Inhalt liegt fertig auf dem Branch arena/d9c41493-sc-modpack (Commit 1536e56).
# Dieses Skript holt ihn, prueft ihn und schiebt ihn nach main.
#
# Aufruf:
#
#     bash scripts/publish_modpack.sh
#
# Voraussetzung: Schreibrechte auf LeoGoettlinger/SC-ModPack. Wer nur lesen darf,
# bekommt vorher einen sauberen Test und der Push wird abgelehnt - an main aendert
# sich dann nichts.

set -euo pipefail

REPO="https://github.com/LeoGoettlinger/SC-ModPack.git"
BRANCH="arena/d9c41493-sc-modpack"
TARGET="main"

WORKDIR="$(mktemp -d)"
trap 'rm -rf "$WORKDIR"' EXIT

echo "== Klone $REPO"
git clone --quiet "$REPO" "$WORKDIR/repo"
cd "$WORKDIR/repo"

echo "== Hole $BRANCH"
git fetch --quiet origin "$BRANCH"
git checkout --quiet "origin/$BRANCH"

echo "== Pruefe die Konfiguration (Fehler: 0 wird erwartet)"
python3 scripts/check_prompt.py secure-client --strict

echo "== Bereite $TARGET vor (Fast-Forward)"

if git merge-base --is-ancestor "origin/$TARGET" "origin/$BRANCH"; then
    echo "   $TARGET kann per Fast-Forward auf $BRANCH gesetzt werden."
    git checkout --quiet -B "$TARGET" "origin/$BRANCH"
elif git merge-base --is-ancestor "origin/$BRANCH" "origin/$TARGET"; then
    echo "   $TARGET enthaelt $BRANCH schon - es gibt nichts zu tun."
    echo
    echo "== Fertig. Die Mod liest ihre Konfiguration aus:"
    echo "   https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/"
    exit 0
else
    echo "   Achtung: $TARGET und $BRANCH sind auseinander - der Push wuerde abgelehnt."
    echo "   Bitte den Pull Request in GitHub zusammenfuehren."
    exit 1
fi

echo "== Push nach origin/$TARGET"
git push origin "$TARGET":"$TARGET"

echo
echo "== Fertig. Die Mod liest ihre Konfiguration jetzt aus:"
echo "   https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/"
echo "   https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/allowlist.json"
