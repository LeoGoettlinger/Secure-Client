#!/usr/bin/env python3
"""Regressionstests fuer scripts/generate_allowlist.py.

Der Generator schreibt die Allowlist des ModPack-Repos. Fehler darin sind
teuer: eine falsche ``owner``-Angabe laesst den Client eine Mod installieren,
die der Launcher ohnehin liefert (das Spiel startet dann nicht), und ein
fehlender ``sha256`` laesst eine gepinnte Datei durchwinken.

Diese Tests decken die Regeln ab, die in der Allowlist-Beschreibung
(``Prompt.md``) stehen:

* Die Mods einer Instanz gehoeren dem **Launcher**: ``owner: "launcher"``,
  mit Version aus dem ``fabric.mod.json`` und mit dem SHA-256 der Datei - und
  **ohne** ``file``, weil der Client sie nicht installieren darf.
* Die Mods des offiziellen Packs gehoeren dem Launcher und bleiben
  **namens-only**, solange die JAR nicht vorliegt.
* Resource Packs und Shader gehoeren dem **ModPack** und werden als Datei
  abgelegt.
* Die Eintraege, die nicht aus dem Pack kommen (die Mod selbst, ``nrc-mini``,
  ``nrc-standalone``), ueberleben einen Generator-Lauf.

Aufruf:

    python3 scripts/test_generate_allowlist.py
"""

from __future__ import annotations

import importlib.util
import json
import shutil
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
GENERATOR = ROOT / "scripts" / "generate_allowlist.py"

fehler: list[str] = []


def pruefe(bedingung: bool, meldung: str) -> None:
    """Prueft eine Bedingung und merkt sich den Fehler."""
    if bedingung:
        print(f"OK    {meldung}")
    else:
        print(f"FEHL  {meldung}")
        fehler.append(meldung)


def lade_generator():
    """Laedt das Generatorskript als Modul - ohne es auszufuehren."""
    spec = importlib.util.spec_from_file_location("generate_allowlist", GENERATOR)

    if spec is None or spec.loader is None:
        raise SystemExit(f"{GENERATOR} laesst sich nicht laden")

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


def baue_instanz(wurzel: Path) -> Path:
    """Baut eine synthetische Spielinstanz mit Mods, Packs und Shadern."""
    instanz = wurzel / "instance"
    (instanz / "mods").mkdir(parents=True)
    (instanz / "resourcepacks").mkdir(parents=True)
    (instanz / "shaderpacks").mkdir(parents=True)

    # Zwei Mods des Administrators (sie liegen in der .noriskpack) und eine
    # Datei, die keine Mod ist.
    schreibe_mod(instanz / "mods" / "waypoints-1.2.3.jar", "waypoints", "Waypoints", "1.2.3")
    schreibe_mod(instanz / "mods" / "createfly-0.9.jar", "createfly", "Create Fly", "0.9")

    (instanz / "mods" / "not-a-mod.jar").write_bytes(b"kein fabric.mod.json")

    # Ein Resource Pack und ein Shader.
    with zipfile.ZipFile(instanz / "resourcepacks" / "MyPack.zip", "w") as archiv:
        archiv.writestr("pack.mcmeta", "{}")

    with zipfile.ZipFile(instanz / "shaderpacks" / "MyShader.zip", "w") as archiv:
        archiv.writestr("shaders.txt", "")

    return instanz


def test_instanz_mods(generator, instanz: Path, ausgabe: Path) -> None:
    """Die Mods der Instanz gehoeren dem Launcher und sind festgenagelt."""
    mods = generator.scan_mods(instanz / "mods")

    by_id = {eintrag["id"]: eintrag for eintrag in mods}

    pruefe("waypoints" in by_id, "die Mod der Instanz wird gefunden")
    pruefe("createfly" in by_id, "die zweite Mod der Instanz wird gefunden")
    pruefe(len(mods) == 2, "eine Datei ohne fabric.mod.json wird uebersprungen")

    if "waypoints" not in by_id:
        return

    eintrag = by_id["waypoints"]

    pruefe(eintrag.get("owner") == "launcher",
           "die Mod der Instanz gehoert dem Launcher")
    pruefe(eintrag.get("version") == "1.2.3",
           "die Version kommt aus dem fabric.mod.json")
    pruefe(eintrag.get("versionFromJar") is True,
           "die Version ist als 'aus dem JAR' markiert")
    pruefe(len(eintrag.get("sha256") or "") == 64,
           "der SHA-256 der Datei steht im Eintrag")
    pruefe("file" not in eintrag,
           "die Mod der Instanz nennt keine Datei im ModPack")
    pruefe("url" not in eintrag,
           "die Mod der Instanz nennt auch keine Adresse")


def test_packs_und_shader(generator, instanz: Path) -> None:
    """Resource Packs und Shader gehoeren dem ModPack."""
    packs = generator.scan_folder(instanz / "resourcepacks", "resourcepacks")
    shader = generator.scan_folder(instanz / "shaderpacks", "shaderpacks")

    pruefe(len(packs) == 1, "das Resource Pack wird gefunden")
    pruefe(len(shader) == 1, "der Shader wird gefunden")

    if not packs or not shader:
        return

    pruefe(packs[0].get("owner") == "modpack",
           "das Resource Pack gehoert dem ModPack")
    pruefe(packs[0].get("file") == "files/resourcepacks/MyPack.zip",
           "das Resource Pack nennt seine Datei im ModPack")
    pruefe(len(packs[0].get("sha256") or "") == 64,
           "das Resource Pack traegt seinen SHA-256")
    pruefe(shader[0].get("owner") == "modpack",
           "der Shader gehoert dem ModPack")
    pruefe(shader[0].get("file") == "files/shaderpacks/MyShader.zip",
           "der Shader nennt seine Datei im ModPack")


def test_pack_mod_ohne_jar(generator) -> None:
    """Eine Mod des offiziellen Packs ohne JAR bleibt namens-only."""
    eintrag = generator.entry_without_jar({
        "id": "sodium",
        "name": "Sodium",
        "url": "https://example.invalid/sodium.jar",
        "filename": "sodium-0.6.0.jar",
    })

    pruefe(eintrag.get("owner") == "launcher",
           "die Mod des offiziellen Packs gehoert dem Launcher")
    pruefe(eintrag.get("version") == "",
           "ohne JAR wird keine Version behauptet")
    pruefe("sha256" not in eintrag,
           "ohne JAR wird kein SHA-256 behauptet")
    pruefe("file" not in eintrag,
           "ohne JAR wird keine Datei im ModPack behauptet")


def test_keep_extra_mods(generator) -> None:
    """Die Eintraege ausserhalb des Packs ueberleben einen Lauf."""
    vorher = [
        {"id": "secureclientadditions", "name": "Secure Client Additions",
         "version": "1.1.5", "sha256": "a" * 64},
        {"id": "sodium", "name": "Sodium", "version": ""},
        {"id": "nrc-mini", "name": "nrc-mini", "version": ""},
        {"id": "nrc-standalone", "name": "nrc-standalone", "version": ""},
        {"id": "weg", "name": "Weg", "version": ""},
    ]

    mods = [{"id": "sodium", "name": "Sodium", "version": ""},
            {"id": "lithium", "name": "Lithium", "version": ""}]

    ergebnis = generator.keep_extra_mods(mods, vorher)
    ids = [eintrag["id"] for eintrag in ergebnis]

    pruefe("secureclientadditions" in ids, "die Mod selbst bleibt erhalten")
    pruefe("nrc-mini" in ids, "nrc-mini bleibt erhalten")
    pruefe("nrc-standalone" in ids, "nrc-standalone bleibt erhalten")
    pruefe("weg" not in ids, "eine fremde Mod aus der alten Liste fliegt raus")
    pruefe(ids.count("sodium") == 1, "eine Mod kommt nicht doppelt vor")
    pruefe(ids.index("secureclientadditions") == 0,
           "die Mod selbst bleibt an erster Stelle")

    # Der Eintrag aus dem aktuellen Pack gewinnt gegen den alten.
    alt = [{"id": "sodium", "name": "Sodium", "version": "", "sha256": "b" * 64}]
    neu = [{"id": "sodium", "name": "Sodium", "version": "", "sha256": "c" * 64}]

    ergebnis = generator.keep_extra_mods(neu, alt)

    pruefe(len(ergebnis) == 1 and ergebnis[0]["sha256"] == "c" * 64,
           "der aktuelle Eintrag gewinnt gegen den alten")


def test_lauf(generator, instanz: Path, wurzel: Path) -> None:
    """Ein vollstaendiger Lauf erzeugt die erwartete Allowlist."""
    ausgabe = wurzel / "ausgabe"

    argv = sys.argv
    sys.argv = ["generate_allowlist.py", str(instanz), "--output", str(ausgabe)]

    try:
        code = generator.main()
    finally:
        sys.argv = argv

    pruefe(code == 0, "der Lauf endet ohne Fehler")

    allowlist = json.loads((ausgabe / "allowlist.json").read_text(encoding="utf-8"))
    mods = {eintrag["id"]: eintrag for eintrag in allowlist["mods"]}

    pruefe("waypoints" in mods, "die Mod der Instanz steht in der Allowlist")
    pruefe("createfly" in mods, "die zweite Mod der Instanz steht in der Allowlist")

    if "waypoints" in mods:
        pruefe(mods["waypoints"].get("owner") == "launcher",
               "die Mod der Instanz steht als Besitz des Launchers drin")
        pruefe("file" not in mods["waypoints"],
               "die Mod der Instanz nennt keine Datei im ModPack")

    packs = {eintrag["name"]: eintrag for eintrag in allowlist["resourcePacks"]}
    shader = {eintrag["name"]: eintrag for eintrag in allowlist["shaders"]}

    pruefe("MyPack.zip" in packs, "das Resource Pack steht in der Allowlist")
    pruefe("MyShader.zip" in shader, "der Shader steht in der Allowlist")

    if "MyPack.zip" in packs:
        pruefe(packs["MyPack.zip"].get("owner") == "modpack",
               "das Resource Pack steht als Besitz des ModPacks drin")

    # Die Dateien des Launchers duerfen nicht im ModPack liegen.
    mods_ordner = ausgabe / "files" / "mods"

    if mods_ordner.is_dir():
        abgelegt = sorted(p.name for p in mods_ordner.iterdir() if p.is_file())
    else:
        abgelegt = []

    pruefe("waypoints-1.2.3.jar" not in abgelegt,
           "die Mod des Launchers wird nicht in das ModPack kopiert")
    pruefe("createfly-0.9.jar" not in abgelegt,
           "die zweite Mod des Launchers wird nicht in das ModPack kopiert")

    # Die Packs und Shader des ModPacks werden dagegen sehr wohl abgelegt.
    pruefe((ausgabe / "files" / "resourcepacks" / "MyPack.zip").is_file(),
           "das Resource Pack wird in das ModPack kopiert")
    pruefe((ausgabe / "files" / "shaderpacks" / "MyShader.zip").is_file(),
           "der Shader wird in das ModPack kopiert")

    # Die Leerlisten: Shader und Resource Packs sind Positivlisten.
    pruefe(allowlist["shaders"] == [] or all(
        eintrag.get("owner") == "modpack" for eintrag in allowlist["shaders"]),
        "jeder Shader gehoert dem ModPack")
    pruefe(allowlist.get("agents") == [],
           "die Liste der Agents bleibt leer")


def main() -> int:
    generator = lade_generator()

    with tempfile.TemporaryDirectory(prefix="sc-generator-test-") as temp:
        wurzel = Path(temp)
        instanz = baue_instanz(wurzel)

        print("Die Mods der Instanz:")
        test_instanz_mods(generator, instanz, wurzel)

        print()
        print("Die Packs und die Shader:")
        test_packs_und_shader(generator, instanz)

        print()
        print("Eine Mod des offiziellen Packs ohne JAR:")
        test_pack_mod_ohne_jar(generator)

        print()
        print("Die Eintraege ausserhalb des Packs:")
        test_keep_extra_mods(generator)

        print()
        print("Ein vollstaendiger Lauf:")
        test_lauf(generator, instanz, wurzel)

    print()
    print("Fehler:", len(fehler))

    return 1 if fehler else 0


if __name__ == "__main__":
    sys.exit(main())
