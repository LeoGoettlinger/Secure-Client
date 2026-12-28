#!/usr/bin/env python3
"""Regressionstests fuer die Allowlist-Werkzeuge.

Der Generator schreibt die Allowlist des ModPack-Repos. Fehler darin sind
teuer: eine Mod ohne Eintrag meldet der Client jedem Spieler als Verletzung,
und ein fehlender ``sha256`` laesst eine gepinnte Datei ungeprueft
durchwinken. Das ``owner``-Feld dokumentiert nur die Herkunft - die Pruefung
liest es nicht.

Diese Tests decken die Regeln ab, die in der Allowlist-Beschreibung
(``Prompt.md``) stehen:

* Die Mods einer Instanz werden festgenagelt: Version aus dem
  ``fabric.mod.json``, SHA-256 der Datei und **ohne** ``file`` - ihre JAR
  gehoert nicht ins Repo. Der Besitzer dokumentiert die Herkunft:
  ``launcher`` fuer die eigenen Mods aus der ``.noriskpack``, ``player``
  fuer alles andere.
* Die Mods des offiziellen Packs bleiben **namens-only**, solange die JAR
  nicht vorliegt.
* Die Mods des offiziellen Packs ueberleben einen Lauf gegen eine Instanz -
  sie liegen nicht in der Instanz, sondern im Mod-Cache des Launchers.
* Resource Packs und Shader stehen als Dateien des **ModPack** in der Liste
  und werden als Datei abgelegt.
* Die Eintraege, die nicht aus dem Pack kommen (die Mod selbst, ``nrc-mini``,
  ``nrc-standalone``), ueberleben einen Generator-Lauf.
* Der Checker nimmt die **eigenen Mods des Administrators** an - und nur die:
  eine Mod des offiziellen Packs, die nicht in der Prompt.md steht, ist ein
  Fehler.

Aufruf:

    python3 scripts/test_generate_allowlist.py
"""

from __future__ import annotations

import contextlib
import importlib.util
import io
import json
import shutil
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
GENERATOR = ROOT / "scripts" / "generate_allowlist.py"
CHECKER = ROOT / "scripts" / "check_prompt.py"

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
    """Die Mods der Instanz sind festgenagelt - der Besitz folgt dem Beleg."""
    mods = generator.scan_mods(instanz / "mods")

    by_id = {eintrag["id"]: eintrag for eintrag in mods}

    pruefe("waypoints" in by_id, "die Mod der Instanz wird gefunden")
    pruefe("createfly" in by_id, "die zweite Mod der Instanz wird gefunden")
    pruefe(len(mods) == 2, "eine Datei ohne fabric.mod.json wird uebersprungen")

    if "waypoints" not in by_id:
        return

    eintrag = by_id["waypoints"]

    # Ohne die .noriskpack ist der Besitz nicht bewiesen: im Mods-Ordner der
    # Instanz liegen auch die Mods, die ein Spieler von Hand abgelegt hat.
    pruefe(eintrag.get("owner") == "player",
           "ohne .noriskpack gehoert die Mod der Instanz dem Spieler")

    # Mit der .noriskpack ist es bewiesen: der Launcher liefert die Datei.
    noriskpack = instanz / ".noriskpack"

    with zipfile.ZipFile(noriskpack, "w") as archiv:
        archiv.writestr("profile.json", "{}")
        archiv.writestr("overrides/mods/waypoints-1.2.3.jar", "x")

    bewiesen = generator.read_noriskpack(noriskpack)

    pruefe(bewiesen == {"waypoints-1.2.3.jar"},
           "die .noriskpack nennt die Mods des Administrators")

    with_noriskpack = {eintrag["id"]: eintrag
                       for eintrag in generator.scan_mods(instanz / "mods", bewiesen)}

    pruefe(with_noriskpack["waypoints"].get("owner") == "launcher",
           "mit der .noriskpack gehoert die Mod dem Launcher")
    pruefe(with_noriskpack["createfly"].get("owner") == "player",
           "eine Mod, die nicht in der .noriskpack steht, gehoert dem Spieler")
    pruefe(with_noriskpack["waypoints"].get("target") == "waypoints-1.2.3.jar",
           "der Eintrag nennt die erlaubte Datei")
    pruefe("file" not in with_noriskpack["waypoints"],
           "eine Datei des Launchers gehoert nicht ins ModPack-Repository")
    pruefe("file" not in with_noriskpack["createfly"],
           "eine Datei des Spielers gehoert nicht ins ModPack-Repository")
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


def test_merge_instanz_mods(generator) -> None:
    """Die Mods des offiziellen Packs ueberleben einen Lauf gegen die Instanz."""
    vorher = [
        {"id": "secureclientadditions", "name": "Secure Client Additions",
         "version": "1.1.6", "sha256": "a" * 64, "owner": "modpack"},
        {"id": "sodium", "name": "Sodium", "version": "",
         "url": "https://example.invalid/sodium.jar",
         "target": "sodium-0.6.0.jar", "owner": "launcher"},
        {"id": "nrc-mini", "name": "nrc-mini", "version": "",
         "url": "https://example.invalid/nrc-mini.jar",
         "target": "nrc-mini.jar", "owner": "launcher"},
        # Eine eigene Mod des Administrators: mit Hash, ohne Adresse.
        {"id": "waypoints", "name": "Waypoints", "version": "1.2.3",
         "sha256": "b" * 64, "target": "waypoints-1.2.3.jar", "owner": "launcher"},
    ]

    instanz = [
        {"id": "waypoints", "name": "Waypoints", "version": "1.2.3",
         "sha256": "c" * 64, "target": "waypoints-1.2.3.jar", "owner": "launcher"},
        # Eine Mod, die auch zum offiziellen Pack gehoert: sie liegt in der
        # Instanz, der offizielle Launcher liefert sie aber selbst.
        {"id": "sodium", "name": "Sodium", "version": "0.6.0",
         "sha256": "d" * 64, "target": "sodium-0.6.0.jar", "owner": "launcher"},
    ]

    ergebnis = generator.merge_instanz_mods(instanz, vorher)
    by_id = {eintrag["id"]: eintrag for eintrag in ergebnis}

    pruefe("sodium" in by_id, "die Mod des offiziellen Packs bleibt erhalten")
    pruefe("waypoints" in by_id, "die eigene Mod des Administrators bleibt erhalten")
    pruefe("sodium" in by_id and by_id["sodium"].get("sha256") is None,
           "die Mod des offiziellen Packs bleibt namens-only")
    pruefe(by_id.get("waypoints", {}).get("sha256") == "c" * 64,
           "die eigene Mod traegt den Hash der Instanz")
    pruefe(len(ergebnis) == 3,
           "eine Mod kommt nicht doppelt vor (es sind: Mod des Packs, "
           "eigene Mod, nrc-mini)")

    # Eine eigene Mod, die nicht mehr in der Instanz liegt, fliegt raus: sie
    # wuerde sonst bei jedem Spieler als fehlende Datei gemeldet.
    vorher_alt = vorher + [{"id": "createfly", "name": "Create Fly",
                             "version": "0.9", "sha256": "e" * 64,
                             "target": "createfly-0.9.jar", "owner": "launcher"}]

    ergebnis = generator.merge_instanz_mods([], vorher_alt)
    ids = [eintrag["id"] for eintrag in ergebnis]

    pruefe("createfly" not in ids,
           "eine eigene Mod, die nicht mehr in der Instanz liegt, fliegt raus")
    pruefe("sodium" in ids,
           "die Mods des offiziellen Packs bleiben auch ohne Instanz erhalten")

    # Ohne bisherige Allowlist kommen die Mods des Packs aus dem Pack.
    pack = [{"id": "lithium", "name": "Lithium", "version": "",
             "url": "https://example.invalid/lithium.jar",
             "target": "lithium.jar", "owner": "launcher"}]

    ergebnis = generator.merge_instanz_mods([], [], pack)
    ids = [eintrag["id"] for eintrag in ergebnis]

    pruefe(ids == ["lithium"],
           "ohne bisherige Allowlist kommen die Mods aus dem offiziellen Pack")

    # Eine Mod des offiziellen Packs mit Hash (der Generator hat die JAR
    # heruntergeladen) bleibt auch dann erhalten - sie kommt vom Launcher.
    gepinnt = [{"id": "sodium", "name": "Sodium", "version": "0.6.0",
                "versionFromJar": True, "sha256": "f" * 64,
                "url": "https://example.invalid/sodium.jar",
                "target": "sodium-0.6.0.jar", "owner": "launcher"}]

    ergebnis = generator.merge_instanz_mods([], gepinnt)
    ids = [eintrag["id"] for eintrag in ergebnis]

    pruefe(ids == ["sodium"],
           "eine Mod des offiziellen Packs mit Hash bleibt erhalten")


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


def test_besitzer_der_nightly_mods(generator) -> None:
    """Die Nightly-Mods gehoeren dem Launcher, nicht dem ModPack.

    Sie werden vom offizielle Launcher aus seinem Mod-Cache geliefert. Steht
    kein Besitzer in der Allowlist, wuerde der Client sie selbst installieren
    wollen - und das Spiel startet mit zwei Kopien derselben Mod nicht.
    """
    vorher = [
        {"id": "secureclientadditions", "name": "Secure Client Additions",
         "version": "1.1.5", "sha256": "a" * 64},
        {"id": "nrc-mini", "name": "nrc-mini", "version": "",
         "url": "https://example.invalid/nrc-mini.jar",
         "target": "nrc-mini.jar"},
        {"id": "nrc-standalone", "name": "nrc-standalone", "version": "",
         "url": "https://example.invalid/nrc-standalone.jar",
         "target": "nrc-standalone.jar"},
    ]

    ergebnis = generator.keep_extra_mods([], vorher)
    by_id = {eintrag["id"]: eintrag for eintrag in ergebnis}

    pruefe(by_id.get("nrc-mini", {}).get("owner") == "launcher",
           "nrc-mini gehoert dem Launcher")
    pruefe(by_id.get("nrc-standalone", {}).get("owner") == "launcher",
           "nrc-standalone gehoert dem Launcher")
    pruefe(by_id.get("secureclientadditions", {}).get("owner") == "modpack",
           "die Mod selbst gehoert dem ModPack")

    # Auch dann, wenn die Eintraege schon dastanden - der Besitzer wird
    # festgeschrieben.
    ergebnis = generator.keep_extra_mods(
        [{"id": "nrc-mini", "name": "nrc-mini", "version": ""}], vorher)
    by_id = {eintrag["id"]: eintrag for eintrag in ergebnis}

    pruefe(by_id.get("nrc-mini", {}).get("owner") == "launcher",
           "der Besitzer wird auch bei einem vorhandenen Eintrag festgeschrieben")


def test_allowlist_ohne_besitzer(generator) -> None:
    """Eine Allowlist ohne Besitzerangabe verliert die Mods des Packs nicht.

    Das SC-ModPack-Repo hatte vor dem Besitzer-Feld eine Allowlist ohne
    ``owner``. Ohne die Regel, dass eine Adresse ohne Hash den Launcher
    kennzeichnet, wuerde ein Lauf gegen die Instanz alle Mods des offiziellen
    Packs verlieren - und der Spieler waere nicht mehr spielbar.
    """
    vorher = [
        # Eine Mod des offiziellen Packs: Adresse, kein Hash, kein Besitzer.
        {"id": "sodium", "name": "Sodium", "version": "",
         "url": "https://example.invalid/sodium.jar", "target": "sodium-0.6.0.jar"},
        # Die eigene Mod des Administrators: Hash, keine Adresse.
        {"id": "waypoints", "name": "Waypoints", "version": "1.2.3",
         "sha256": "b" * 64, "target": "waypoints-1.2.3.jar"},
    ]

    pruefe(generator.ist_offizieller_eintrag(vorher[0]),
           "eine Mod mit Adresse und ohne Hash gehoert dem offiziellen Pack")
    pruefe(not generator.ist_offizieller_eintrag(vorher[1]),
           "eine eigene Mod des Administrators gehoert nicht zum offiziellen Pack")

    ergebnis = generator.merge_instanz_mods(
        [{"id": "waypoints", "name": "Waypoints", "version": "1.2.3",
          "sha256": "c" * 64, "target": "waypoints-1.2.3.jar"}], vorher)
    by_id = {eintrag["id"]: eintrag for eintrag in ergebnis}

    pruefe("sodium" in by_id,
           "die Mod des offiziellen Packs ueberlebt den Lauf auch ohne Besitzer")
    pruefe(by_id.get("sodium", {}).get("sha256") is None,
           "die Mod des offiziellen Packs bleibt namens-only")
    pruefe(by_id.get("sodium", {}).get("owner") == "launcher",
           "der Besitzer der Mod des offiziellen Packs wird festgeschrieben")
    pruefe(by_id.get("waypoints", {}).get("sha256") == "c" * 64,
           "die eigene Mod des Administrators traegt den Hash der Instanz")

    # Die Mod selbst hat eine Adresse **und** einen Hash - sie gehoert dem
    # ModPack und nicht zum offiziellen Pack.
    self_mod = {"id": "secureclientadditions", "name": "Secure Client Additions",
                "version": "1.1.6", "sha256": "a" * 64,
                "url": "https://example.invalid/sca.jar"}

    pruefe(not generator.ist_offizieller_eintrag(self_mod),
           "die Mod selbst gehoert nicht zum offiziellen Pack")


def test_lauf(generator, instanz: Path, wurzel: Path) -> None:
    """Ein vollstaendiger Lauf erzeugt die erwartete Allowlist."""
    ausgabe = wurzel / "ausgabe"
    ausgabe.mkdir(parents=True)

    # Eine Allowlist, die die Mods des offiziellen Packs schon kennt. Ohne sie
    # wuerde der Generator das offizielle Pack aus dem Netz holen - der Test
    # soll ohne Netz laufen.
    (ausgabe / "allowlist.json").write_text(json.dumps({
        "mods": [
            {"id": "sodium", "name": "Sodium", "version": "",
             "url": "https://example.invalid/sodium.jar",
             "target": "sodium-0.6.0.jar", "owner": "launcher"},
        ],
    }, indent=2), encoding="utf-8")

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

    # Die Mods des offiziellen Packs liegen nicht in der Instanz. Sie duerfen
    # durch den Lauf nicht verschwinden - sonst waeren sie bei den Spielern
    # nicht mehr erlaubt.
    pruefe("sodium" in mods,
           "die Mod des offiziellen Packs ueberlebt den Lauf gegen die Instanz")

    if "sodium" in mods:
        pruefe(mods["sodium"].get("sha256") is None,
               "die Mod des offiziellen Packs bleibt namens-only")
        pruefe(mods["sodium"].get("owner") == "launcher",
               "die Mod des offiziellen Packs gehoert dem Launcher")

    if "waypoints" in mods:
        # Ohne die .noriskpack ist der Besitz nicht bewiesen: der Pfad kann die
        # Mods des Administrators und die Mods des Spielers nicht unterscheiden.
        pruefe(mods["waypoints"].get("owner") == "player",
               "ohne .noriskpack gehoert die Mod der Instanz dem Spieler")
        pruefe("file" not in mods["waypoints"],
               "die Mod der Instanz nennt keine Datei im ModPack")
        pruefe(len(mods["waypoints"].get("sha256") or "") == 64,
               "die Mod der Instanz traegt ihren SHA-256")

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
           "die Mod des Spielers wird nicht in das ModPack kopiert")
    pruefe("createfly-0.9.jar" not in abgelegt,
           "die zweite Mod des Spielers wird nicht in das ModPack kopiert")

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


def modpack_vorlage() -> Path:
    """Das ausgelieferte ModPack - im Mod-Repo oder im Test-Ordner.

    Im SC-ModPack-Repo liegt es in ``secure-client/``, im Mod-Repo im
    Test-Ordner. Beide tragen dieselbe Allowlist.
    """
    for kandidat in (ROOT / "secure-client", ROOT / "src" / "test" / "resources" / "sc-modpack"):
        if (kandidat / "allowlist.json").is_file():
            return kandidat

    raise SystemExit("Es gibt keine Allowlist zum Testen - weder in secure-client/ "
                     "noch in src/test/resources/sc-modpack/")


def laufe_checker(modpack: Path) -> tuple[int, str]:
    """Laesst den Checker gegen ein ModPack laufen und gibt den Ausgang zurueck."""
    spec = importlib.util.spec_from_file_location("check_prompt", CHECKER)

    if spec is None or spec.loader is None:
        raise SystemExit(f"{CHECKER} laesst sich nicht laden")

    modul = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(modul)

    argv = sys.argv
    sys.argv = ["check_prompt.py", str(modpack)]

    puffer = io.StringIO()

    try:
        with contextlib.redirect_stdout(puffer):
            code = modul.main()
    finally:
        sys.argv = argv

    return code, puffer.getvalue()


def test_checker_und_erlaubliste() -> None:
    """Der Checker nimmt die eigenen Mods des Administrators an - und nur die."""
    with tempfile.TemporaryDirectory(prefix="sc-checker-test-") as temp:
        modpack = Path(temp) / "modpack"
        shutil.copytree(modpack_vorlage(), modpack)

        erlaubnis = modpack / "allowlist.json"

        # 1. Die ausgelieferte Allowlist muss den Checker bestehen.
        code, _ = laufe_checker(modpack)
        pruefe(code == 0, "die ausgelieferte Allowlist besteht den Checker")

        # 2. Eine eigene Mod des Administrators: Hash aus der JAR, keine Adresse.
        daten = json.loads(erlaubnis.read_text(encoding="utf-8"))
        daten["mods"].append({
            "id": "waypoints",
            "name": "Waypoints",
            "version": "1.2.3",
            "versionFromJar": True,
            "sha256": "a" * 64,
            "target": "waypoints-1.2.3.jar",
            "owner": "launcher",
        })
        erlaubnis.write_text(json.dumps(daten, indent=2, ensure_ascii=False), encoding="utf-8")

        code, _ = laufe_checker(modpack)
        pruefe(code == 0,
               "eine eigene Mod des Administrators besteht den Checker")

        # 3. Eine Mod des offiziellen Packs, die nicht in der Prompt.md steht:
        #    sie hat eine Adresse und wird deshalb nicht akzeptiert.
        daten["mods"].append({
            "id": "neue-offizielle-mod",
            "name": "Eine neue offizielle Mod",
            "version": "",
            "url": "https://example.invalid/neue-offizielle-mod.jar",
            "target": "neue-offizielle-mod.jar",
            "owner": "launcher",
        })
        erlaubnis.write_text(json.dumps(daten, indent=2, ensure_ascii=False), encoding="utf-8")

        code, ausgabe = laufe_checker(modpack)
        pruefe(code != 0,
               "eine Mod des offiziellen Packs ohne Eintrag in der Prompt.md "
               "faellt dem Checker auf")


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
        print("Der Lauf gegen eine Instanz:")
        test_merge_instanz_mods(generator)

        print()
        print("Der Besitzer der Nightly-Mods:")
        test_besitzer_der_nightly_mods(generator)

        print()
        print("Eine Allowlist ohne Besitzerangabe:")
        test_allowlist_ohne_besitzer(generator)

        print()
        print("Ein vollstaendiger Lauf:")
        test_lauf(generator, instanz, wurzel)

        print()
        print("Der Checker und die eigenen Mods:")
        test_checker_und_erlaubliste()

    print()
    print("Fehler:", len(fehler))

    return 1 if fehler else 0


if __name__ == "__main__":
    sys.exit(main())
