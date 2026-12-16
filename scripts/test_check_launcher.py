#!/usr/bin/env python3
"""Regressionstests fuer scripts/check_launcher.py.

Das Skript vergleicht die Mods, die der offizielle NoRisk-Launcher dem Loader
gibt, mit der Allowlist des ModPack-Repos. Fehler darin sind teuer: eine Mod
des Spielers, die nicht in der Allowlist steht, wird vom Client gesperrt und
der Spieler wird vom Server hinausgeworfen — das Spiel ist dann nicht mehr
spielbar.

Diese Tests bauen einen synthetischen Launcher auf:

* ein **Mod-Cache** ausserhalb der Instanz (die Mods des offiziellen Packs),
* ein **Loader-Ordner** in der Instanz (``profiles/<Profil>/mods/nrc-26.3-fabric``),
* der **Mods-Ordner** der Instanz mit einer eigenen Mod des Administrators,
* die **Listendatei** des Launchers, in der alle Wege stehen.

Aufruf:

    python3 scripts/test_check_launcher.py
"""

from __future__ import annotations

import hashlib
import importlib.util
import json
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CHECKER = ROOT / "scripts" / "check_launcher.py"

fehler: list[str] = []


def pruefe(bedingung: bool, meldung: str) -> None:
    """Prueft eine Bedingung und merkt sich den Fehler."""
    if bedingung:
        print(f"OK    {meldung}")
    else:
        print(f"FEHL  {meldung}")
        fehler.append(meldung)


def lade_checker():
    """Laedt das Skript als Modul - ohne es auszufuehren."""
    spec = importlib.util.spec_from_file_location("check_launcher", CHECKER)

    if spec is None or spec.loader is None:
        raise SystemExit(f"{CHECKER} laesst sich nicht laden")

    modul = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(modul)

    return modul


def schreibe_mod(pfad: Path, mod_id: str, name: str, version: str) -> None:
    """Legt eine JAR mit fabric.mod.json an."""
    with zipfile.ZipFile(pfad, "w") as archiv:
        archiv.writestr(
            "fabric.mod.json",
            json.dumps({
                "schemaVersion": 1,
                "id": mod_id,
                "name": name,
                "version": version,
                "environment": "*",
            }),
        )


def baue_launcher(wurzel: Path) -> tuple[Path, Path, Path]:
    """Baut eine synthetische Installation mit Launcher.

    Gibt die Instanz, die Listendatei und den Loader-Ordner zurueck.
    """
    instanz = wurzel / "instanz"
    (instanz / "mods").mkdir(parents=True)
    (instanz / "profiles" / "default" / "mods" / "nrc-26.3-fabric").mkdir(parents=True)

    # Der Mod-Cache des Launchers liegt ausserhalb der Instanz.
    cache = wurzel / "launcher-cache"
    cache.mkdir(parents=True)

    # Die Mods des offiziellen Packs: im Cache des Launchers und im Ordner,
    # den der Loader liest.
    schreibe_mod(cache / "sodium-0.6.0.jar", "sodium", "Sodium", "0.6.0")
    schreibe_mod(cache / "nrc-client-26.4.6297484.jar", "nrc-client", "nrc-client",
                 "26.4.6297484")
    schreibe_mod(instanz / "profiles" / "default" / "mods" / "nrc-26.3-fabric"
                 / "nrc-voicechat-26.4.jar", "nrc-voicechat", "nrc-voicechat", "26.4.1")

    # Die eigene Mod des Administrators liegt im Mods-Ordner der Instanz.
    schreibe_mod(instanz / "mods" / "waypoints-1.2.3.jar", "waypoints", "Waypoints", "1.2.3")

    # Die Listendatei des Launchers nennt alle Wege - so macht es der Launcher.
    meta = wurzel / "nrc_fabric_mods_12345.txt"
    meta.write_text("\n".join([
        "# die Mods, die der Loader bekommen soll",
        str(cache / "sodium-0.6.0.jar"),
        str(cache / "nrc-client-26.4.6297484.jar"),
        str(instanz / "profiles" / "default" / "mods" / "nrc-26.3-fabric"
            / "nrc-voicechat-26.4.jar"),
        str(instanz / "mods" / "waypoints-1.2.3.jar"),
        "",
    ]), encoding="utf-8")

    return instanz, meta, instanz / "profiles" / "default" / "mods" / "nrc-26.3-fabric"


def baue_allowlist(wurzel: Path, instanz: Path, mit_waypoints: bool = True,
                   falscher_hash: bool = False) -> Path:
    """Baut eine Allowlist mit den Mods des offiziellen Packs."""
    eintraege = [
        {"id": "sodium", "name": "Sodium", "version": "", "owner": "launcher",
         "url": "https://example.invalid/sodium.jar"},
        {"id": "nrc-client", "name": "nrc-client", "version": "", "owner": "launcher",
         "url": "https://example.invalid/nrc-client.jar"},
        {"id": "nrc-voicechat", "name": "nrc-voicechat", "version": "", "owner": "launcher",
         "url": "https://example.invalid/nrc-voicechat.jar"},
    ]

    if mit_waypoints:
        eintraege.append({
            "id": "waypoints",
            "name": "Waypoints",
            "version": "1.2.3",
            "sha256": "a" * 64 if falscher_hash else hashlib.sha256(
                (instanz / "mods" / "waypoints-1.2.3.jar").read_bytes()).hexdigest(),
            "owner": "launcher",
        })

    pfad = wurzel / "allowlist.json"
    pfad.write_text(json.dumps({"mods": eintraege}, indent=2), encoding="utf-8")

    return pfad


def test_besitzer(checker, instanz: Path, meta: Path, loader: Path) -> None:
    """Die Dateien werden so geteilt, wie der Client sie teilt."""
    dateien = checker.lies_meta_datei(meta)
    cache = instanz.parent / "launcher-cache"

    besitzer_von_cache = checker.besitzer(cache / "sodium-0.6.0.jar", instanz, dateien)
    besitzer_von_loader = checker.besitzer(loader / "nrc-voicechat-26.4.jar", instanz, dateien)
    besitzer_von_mods = checker.besitzer(instanz / "mods" / "waypoints-1.2.3.jar",
                                         instanz, dateien)

    pruefe(besitzer_von_cache == "launcher",
           "eine Mod aus dem Mod-Cache gehoert dem Launcher")
    pruefe(besitzer_von_loader == "player",
           "eine Mod im Ordner des Loaders gehoert dem Spieler, wenn der Ordner "
           "nicht unterhalb des Mods-Ordners liegt")
    pruefe(besitzer_von_mods == "player",
           "eine Mod im Mods-Ordner gehoert dem Spieler")

    # Mit einem eigenen Ordner des Loaders unterhalb des Mods-Ordners gehoert
    # dessen Inhalt dem Launcher - so entscheidet der Client.
    eigener = instanz / "mods" / "nrc-26.3-fabric"
    eigener.mkdir(parents=True, exist_ok=True)
    schreibe_mod(eigener / "lithium.jar", "lithium", "Lithium", "0.2.0")

    besitzer = checker.besitzer(eigener / "lithium.jar", instanz, dateien, eigener)
    pruefe(besitzer == "launcher",
           "ein eigener Ordner des Loaders unterhalb des Mods-Ordners gehoert "
           "dem Launcher")


def test_pruefung(checker, instanz: Path, meta: Path) -> None:
    """Eine Mod des Spielers ohne Eintrag in der Allowlist ist ein Fehler."""
    with tempfile.TemporaryDirectory(prefix="sc-launcher-test-") as temp:
        wurzel = Path(temp)

        # Alles passt: die eigene Mod steht mit ihrem echten Hash drin.
        ergebnis = checker.pruefe(instanz, meta, baue_allowlist(wurzel, instanz))
        arten = [befund["art"] for befund in ergebnis["befunde"]]

        pruefe(not checker.fehler_vorhanden(ergebnis),
               "eine Allowlist, die zu den Dateien passt, meldet keinen Fehler")

        # Ein falscher Hash: die Allowlist und die Datei stammen nicht aus
        # derselben JAR.
        ergebnis = checker.pruefe(instanz, meta,
                                  baue_allowlist(wurzel, instanz, falscher_hash=True))
        arten = [befund["art"] for befund in ergebnis["befunde"]]

        pruefe("hash" in arten,
               "ein falscher SHA-256 wird gemeldet (die Allowlist nennt einen "
               "anderen als die Datei)")

        # Ohne den Eintrag fuer die eigene Mod: sie wird gesperrt.
        ergebnis = checker.pruefe(instanz, meta,
                                  baue_allowlist(wurzel, instanz, mit_waypoints=False))
        arten = [befund["art"] for befund in ergebnis["befunde"]]

        pruefe("fehlt_in_allowlist" in arten,
               "eine Mod des Spielers ohne Eintrag in der Allowlist wird gemeldet")

        mods = {eintrag["id"]: eintrag for eintrag in ergebnis["mods"]}

        pruefe(mods.get("sodium", {}).get("besitzer") == "launcher",
               "die Mod aus dem Mod-Cache gehoert dem Launcher")
        pruefe(mods.get("nrc-voicechat", {}).get("besitzer") == "player",
               "die Mod aus dem Ordner des Loaders gehoert dem Spieler")
        pruefe(mods.get("waypoints", {}).get("erlaubt") is False,
               "die eigene Mod ohne Eintrag ist nicht erlaubt")


def test_liste_des_launchers(checker, instanz: Path) -> None:
    """Die Listendatei des Launchers wird gefunden."""
    with tempfile.TemporaryDirectory(prefix="sc-launcher-test-") as temp:
        wurzel = Path(temp)

        meta = wurzel / "nrc_fabric_mods_999.txt"
        meta.write_text(str(instanz / "mods" / "x.jar") + "\n", encoding="utf-8")

        gefunden = checker.finde_meta_datei(wurzel, None)
        pruefe(gefunden is None or gefunden.name == meta.name,
               "ohne Angabe wird keine Datei ausserhalb der Suche genommen")

        gefunden = checker.finde_meta_datei(wurzel, meta)
        pruefe(gefunden == meta, "eine angegebene Listendatei wird benutzt")

        # Kommentare und Leerzeilen gehoeren nicht zur Liste.
        meta.write_text("# Kommentar\n\n  " + str(instanz / "mods" / "x.jar") + "  \n",
                        encoding="utf-8")
        dateien = checker.lies_meta_datei(meta)

        pruefe(len(dateien) == 1, "Kommentare und Leerzeilen werden uebersprungen")
        pruefe(str(dateien[0]).endswith("x.jar"), "der Pfad wird ohne Leerzeichen gelesen")


def main() -> int:
    checker = lade_checker()

    with tempfile.TemporaryDirectory(prefix="sc-launcher-test-") as temp:
        wurzel = Path(temp)
        instanz, meta, loader = baue_launcher(wurzel)

        print("Die Besitzverhaeltnisse:")
        test_besitzer(checker, instanz, meta, loader)

        print()
        print("Die Pruefung gegen die Allowlist:")
        test_pruefung(checker, instanz, meta)

        print()
        print("Die Listendatei des Launchers:")
        test_liste_des_launchers(checker, instanz)

    print()
    print("Fehler:", len(fehler))

    return 1 if fehler else 0


if __name__ == "__main__":
    sys.exit(main())
