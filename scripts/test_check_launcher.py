#!/usr/bin/env python3
"""Regressionstests fuer scripts/check_launcher.py.

Das Skript vergleicht die Mods, die der offizielle NoRisk-Launcher dem Loader
gibt, mit der Allowlist des ModPack-Repos. Fehler darin sind teuer: eine Mod,
die nicht in der Allowlist steht, meldet der Client dem Spieler als Verletzung
und der Spieler wird vom Server hinausgeworfen — das Spiel ist dann fuer ihn
nicht mehr spielbar. Entscheidend ist allein die Allowlist: wo eine Datei
liegt (Mod-Cache, verwalteter Ordner, Mods-Ordner), ist nur eine Information
fuer die Ausgabe.

Diese Tests bauen einen synthetischen Launcher auf. Er bildet ab, was der
Quellcode des offiziellen Launchers tut:

* ein **Mod-Cache** ausserhalb der Instanz (die Mods des offiziellen Packs),
* der **verwaltete Ordner** des Launchers ``mods/nrc-26.3-fabric`` — er liegt
  *unterhalb* des Mods-Ordners der Instanz, nicht in einem ``profiles``-Ordner,
* der **flache Mods-Ordner** der Instanz: dort landet alles, was der Spieler
  hinzufuegt — auch alles, was der **Mod-Installer** des Launchers hinzufuegt,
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


def baue_launcher(wurzel: Path) -> tuple[Path, Path, Path, Path]:
    """Baut eine synthetische Installation mit Launcher.

    Gibt Instanz, Listendatei, verwalteten Ordner und die Mod des
    Mod-Installers zurueck.
    """
    instanz = wurzel / "instanz"
    (instanz / "mods").mkdir(parents=True)

    # Der verwaltete Ordner des Launchers. Er liegt unterhalb des Mods-Ordners
    # der Instanz - so setzt der offizielle Launcher `fabric.modsFolder`.
    verwaltet = instanz / "mods" / "nrc-26.3-fabric"
    verwaltet.mkdir(parents=True)

    # Der Mod-Cache des Launchers liegt ausserhalb der Instanz.
    cache = wurzel / "launcher-cache"
    cache.mkdir(parents=True)

    # Die Mods des offiziellen Packs: im Cache des Launchers und im verwalteten
    # Ordner, den der Loader liest.
    schreibe_mod(cache / "sodium-0.6.0.jar", "sodium", "Sodium", "0.6.0")
    schreibe_mod(cache / "nrc-client-26.4.6297484.jar", "nrc-client", "nrc-client",
                 "26.4.6297484")
    schreibe_mod(verwaltet / "nrc-voicechat-26.4.jar", "nrc-voicechat", "nrc-voicechat",
                 "26.4.1")

    # Die eigene Mod des Administrators liegt im flachen Mods-Ordner.
    schreibe_mod(instanz / "mods" / "waypoints-1.2.3.jar", "waypoints", "Waypoints", "1.2.3")

    # Eine Mod, die der Spieler mit dem Mod-Installer hinzugefuegt hat. Sie
    # landet im flachen Mods-Ordner und wird von dort geladen.
    mod_vom_installer = instanz / "mods" / "createfly-0.9.jar"
    schreibe_mod(mod_vom_installer, "createfly", "Create Fly", "0.9")

    # Die Listendatei des Launchers nennt alle Wege - so macht es der Launcher.
    meta = wurzel / "nrc_fabric_mods_12345.txt"
    meta.write_text("\n".join([
        "# die Mods, die der Loader bekommen soll",
        str(cache / "sodium-0.6.0.jar"),
        str(cache / "nrc-client-26.4.6297484.jar"),
        str(verwaltet / "nrc-voicechat-26.4.jar"),
        str(instanz / "mods" / "waypoints-1.2.3.jar"),
        str(mod_vom_installer),
        "",
    ]), encoding="utf-8")

    return instanz, meta, verwaltet, mod_vom_installer


def baue_allowlist(wurzel: Path, instanz: Path, mit_waypoints: bool = True,
                   mit_mod_vom_installer: bool = True,
                   falscher_hash: bool = False,
                   ohne: list[str] | None = None) -> Path:
    """Baut eine Allowlist mit den Mods des offiziellen Packs."""
    eintraege = [
        {"id": "sodium", "name": "Sodium", "version": "", "owner": "launcher",
         "url": "https://example.invalid/sodium.jar"},
        {"id": "nrc-client", "name": "nrc-client", "version": "", "owner": "launcher",
         "url": "https://example.invalid/nrc-client.jar"},
        {"id": "nrc-voicechat", "name": "nrc-voicechat", "version": "", "owner": "launcher",
         "url": "https://example.invalid/nrc-voicechat.jar"},
    ]

    for id in ohne or []:
        eintraege = [eintrag for eintrag in eintraege if eintrag["id"] != id]

    if mit_waypoints:
        eintraege.append({
            "id": "waypoints",
            "name": "Waypoints",
            "version": "1.2.3",
            "sha256": "a" * 64 if falscher_hash else hashlib.sha256(
                (instanz / "mods" / "waypoints-1.2.3.jar").read_bytes()).hexdigest(),
            # Der Eintrag der eigenen Mod: die Herkunft steht als "player" drin.
            # Die Pruefung liest das Feld nicht - erlaubt ist, was die Allowlist
            # nennt.
            "owner": "player",
        })

    if mit_mod_vom_installer:
        eintraege.append({
            "id": "createfly",
            "name": "Create Fly",
            "version": "0.9",
            "sha256": hashlib.sha256(
                (instanz / "mods" / "createfly-0.9.jar").read_bytes()).hexdigest(),
            # Kein Besitzer-Feld: auch das darf nichts entscheiden.
        })

    pfad = wurzel / "allowlist.json"
    pfad.write_text(json.dumps({"mods": eintraege}, indent=2), encoding="utf-8")

    return pfad


def test_herkunft(checker, instanz: Path, meta: Path, verwaltet: Path) -> None:
    """Woher eine Datei kommt, ist nur eine Information fuer die Ausgabe."""
    dateien = checker.lies_meta_datei(meta)
    cache = instanz.parent / "launcher-cache"

    herkunft_cache = checker.quelle(cache / "sodium-0.6.0.jar", instanz, dateien)
    herkunft_loader = checker.quelle(verwaltet / "nrc-voicechat-26.4.jar", instanz, dateien)
    herkunft_mods = checker.quelle(instanz / "mods" / "waypoints-1.2.3.jar",
                                   instanz, dateien)

    pruefe(herkunft_cache == "Mod-Cache",
           "eine Mod aus dem Mod-Cache wird als Mod-Cache erkannt")
    pruefe(herkunft_loader == "Spielverzeichnis",
           "eine Mod im verwalteten Ordner wird ohne den Ordner des Loaders als "
           "im Spielverzeichnis liegend erkannt")
    pruefe(herkunft_mods == "Mod-Installer",
           "eine Mod im flachen Mods-Ordner wird als Mod-Installer erkannt")

    # Mit dem verwalteten Ordner als Ordner des Loaders wird er als solcher
    # erkannt.
    herkunft = checker.quelle(verwaltet / "nrc-voicechat-26.4.jar", instanz, dateien,
                              verwaltet)
    pruefe(herkunft == "verwalteter Ordner",
           "der verwaltete Ordner des Launchers unterhalb des Mods-Ordners wird "
           "als verwalteter Ordner erkannt")

    # Der Ordner des Loaders muss ein Unterordner des Mods-Ordners sein.
    falsch = instanz / "profiles" / "default" / "mods" / "nrc-26.3-fabric"
    falsch.mkdir(parents=True, exist_ok=True)
    schreibe_mod(falsch / "lithium.jar", "lithium", "Lithium", "0.2.0")

    herkunft = checker.quelle(falsch / "lithium.jar", instanz, dateien, falsch)
    pruefe(herkunft == "Spielverzeichnis",
           "ein Ordner des Loaders ausserhalb des Mods-Ordners zaehlt einfach "
           "als Spielverzeichnis")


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

        # Ohne den Eintrag fuer die eigene Mod: sie wird als Verletzung gemeldet.
        ergebnis = checker.pruefe(instanz, meta,
                                  baue_allowlist(wurzel, instanz, mit_waypoints=False))
        arten = [befund["art"] for befund in ergebnis["befunde"]]

        pruefe("fehlt_in_allowlist" in arten,
               "eine Mod des Spielers ohne Eintrag in der Allowlist wird gemeldet")

        mods = {eintrag["id"]: eintrag for eintrag in ergebnis["mods"]}

        pruefe(mods.get("sodium", {}).get("quelle") == "Mod-Cache",
               "die Mod aus dem Mod-Cache wird als solche erkannt")
        # Der Ordner entscheidet nichts: die Mod aus dem verwalteten Ordner ist
        # erlaubt, weil die Allowlist sie nennt - nicht wegen ihres Ordners.
        pruefe(mods.get("nrc-voicechat", {}).get("erlaubt") is True,
               "die Mod aus dem verwalteten Ordner ist erlaubt, weil die Allowlist "
               "sie nennt")
        pruefe(mods.get("waypoints", {}).get("erlaubt") is False,
               "die eigene Mod ohne Eintrag ist nicht erlaubt")


def test_mod_aus_dem_cache(checker, instanz: Path, meta: Path) -> None:
    """Eine Mod im Mod-Cache, die nicht in der Allowlist steht, ist ein Fehler.

    Der offizielle Launcher laedt die Mods des offiziellen Packs in seinen
    Mod-Cache - und die Mods, die der Spieler mit dem eingebauten
    Mod-Downloader installiert, in denselben Cache. Der Ordner kann die beiden
    nicht unterscheiden: allein die Allowlist entscheidet. Steht die Mod dort
    nicht, meldet der Client sie als Verletzung und der Server wuerde den
    Spieler hinauswerfen - auch wenn sie im Cache des Launchers liegt.
    """
    with tempfile.TemporaryDirectory(prefix="sc-launcher-test-") as temp:
        wurzel = Path(temp)

        # Alles passt: der Cache enthaelt nur Mods, die in der Allowlist stehen.
        ergebnis = checker.pruefe(instanz, meta, baue_allowlist(wurzel, instanz))

        pruefe(not checker.fehler_vorhanden(ergebnis),
               "eine Allowlist, die auch den Mod-Cache abdeckt, meldet keinen Fehler")

        # Ohne den Eintrag fuer nrc-client: die Mod liegt zwar im Cache des
        # Launchers, ist aber keine offizielle Mod des Packs.
        ergebnis = checker.pruefe(instanz, meta,
                                  baue_allowlist(wurzel, instanz, ohne=["nrc-client"]))
        arten = [befund["art"] for befund in ergebnis["befunde"]]

        pruefe("fehlt_in_allowlist" in arten,
               "eine Mod im Mod-Cache ohne Eintrag in der Allowlist wird gemeldet")

        mods = {eintrag["id"]: eintrag for eintrag in ergebnis["mods"]}

        pruefe(mods.get("nrc-client", {}).get("erlaubt") is False,
               "die Mod im Mod-Cache ohne Eintrag ist nicht erlaubt")

        # Dass sie im Cache liegt, macht sie nicht zu einem Hinweis: ohne
        # Eintrag ist sie ein Fehler wie jede andere Mod ohne Eintrag.
        pruefe(checker.fehler_vorhanden(ergebnis),
               "die Mod im Mod-Cache ohne Eintrag ist ein Fehler")


def test_mod_installer(checker, instanz: Path, meta: Path,
                       mod_vom_installer: Path) -> None:
    """Eine Mod des Mod-Installers wird gegen die Allowlist geprueft.

    Das ist der wichtigste Fall: der Spieler fuegt ueber den Mod-Installer
    des Launchers eine Mod hinzu. Der Launcher legt sie in den flachen
    Mods-Ordner der Instanz und laesst sie laden. Ob sie erlaubt ist,
    entscheidet allein die Allowlist - der Ordner nicht.
    """
    with tempfile.TemporaryDirectory(prefix="sc-launcher-test-") as temp:
        wurzel = Path(temp)

        ergebnis = checker.pruefe(instanz, meta,
                                  baue_allowlist(wurzel, instanz, mit_mod_vom_installer=False))
        mods = {eintrag["id"]: eintrag for eintrag in ergebnis["mods"]}
        befunde = [befund for befund in ergebnis["befunde"]
                   if befund.get("mod") == "createfly"]

        # 1. Die Mod steht in der Listendatei des Launchers - sie wird geladen.
        in_meta = str(mod_vom_installer) in meta.read_text(encoding="utf-8")
        pruefe(in_meta,
               "die Mod des Mod-Installers steht in der Listendatei des Launchers "
               "und wird also geladen")

        # 2. Sie liegt im flachen Mods-Ordner - der Quelle des Mod-Installers.
        pruefe(mods.get("createfly", {}).get("quelle") == "Mod-Installer",
               "die Mod des Mod-Installers wird als Zugang aus dem Mod-Installer "
               "erkannt")

        # 3. Ohne Eintrag ist sie nicht erlaubt - mit Eintrag waere sie es,
        #    obwohl sie im selben Ordner liegt. Der Ordner entscheidet nichts.
        ergebnis_mit = checker.pruefe(instanz, meta, baue_allowlist(wurzel, instanz))
        mods_mit = {eintrag["id"]: eintrag for eintrag in ergebnis_mit["mods"]}
        pruefe(mods_mit.get("createfly", {}).get("erlaubt") is True,
               "dieselbe Mod ist mit einem Eintrag in der Allowlist erlaubt")

        # 4. Sie steht nicht in der Allowlist und wird deshalb als Verletzung
        #    gemeldet.
        pruefe(any(befund["art"] == "fehlt_in_allowlist" for befund in befunde),
               "die Mod des Mod-Installers wird als fehlend in der Allowlist "
               "gemeldet - der Client meldet sie als Verletzung")

        pruefe(mods.get("createfly", {}).get("erlaubt") is False,
               "die Mod des Mod-Installers ist nicht erlaubt")

        # 5. Der fruehere Client hat nicht erlaubte Mods umbenannt
        #    (`.jar.disabled`). Danach darf der naechste Start sie nicht mehr
        #    laden - und der Checker darf daraus keinen Fehler machen.
        mod_vom_installer.rename(mod_vom_installer.with_name(
            mod_vom_installer.name + ".disabled"))

        ergebnis = checker.pruefe(instanz, meta,
                                  baue_allowlist(wurzel, instanz, mit_mod_vom_installer=False))
        arten = [befund["art"] for befund in ergebnis["befunde"]]
        gesperrt = [befund for befund in ergebnis["befunde"]
                    if befund["art"] == "gesperrt"]

        pruefe("gesperrt" in arten,
               "eine frueher umbenannte Mod wird als umbenannt erkannt "
               "(`.jar.disabled`)")

        pruefe(not checker.fehler_vorhanden(ergebnis),
               "eine umbenannte Mod ist kein Fehler - sie wird nicht mehr "
               "geladen")

        pruefe(len(gesperrt) == 1,
               "es wird genau eine umbenannte Mod gemeldet")

        # 6. Die umbenannte Mod wird nicht mehr geladen: sie taucht nicht mehr
        #    unter den geladenen Mods auf.
        geladen = {eintrag["id"] for eintrag in ergebnis["mods"]
                   if not eintrag.get("gesperrt")}

        pruefe("createfly" not in geladen,
               "die gesperrte Mod wird nicht mehr als geladen gefuehrt")

        # 7. Und sie steht auch nicht mehr im Mods-Ordner als JAR.
        jars = sorted(pfad.name for pfad in (instanz / "mods").glob("*.jar"))
        pruefe("createfly-0.9.jar" not in jars,
               "im Mods-Ordner liegt keine JAR der umbenannten Mod mehr")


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


def test_identitaet(checker) -> None:
    """Die Identitaet einer Datei - dieselben Regeln wie im Client."""

    print("Die Identitaet der Dateien:")

    # Zwei Namen, die sich nur in der Baustufe unterscheiden, meinen dieselbe
    # Datei: der offizielle Pack liefert fuer jede Minecraft-Version eine andere.
    pruefe(checker.gleiche_datei("sodium-WpLMZKBh.jar", "sodium-Q5eO2uNw.jar"),
           "zwei Baustufen derselben Mod sind dieselbe Datei")
    pruefe(checker.gleiche_datei("sodium-0.6.0.jar", "sodium-0.7.0.jar"),
           "zwei Versionen derselben Mod sind dieselbe Datei")
    pruefe(checker.gleiche_datei("sodium.jar", "sodium.jar.disabled"),
           "eine umbenannte Datei ist dieselbe Datei")
    pruefe(not checker.gleiche_datei("sodium-WpLMZKBh.jar", "evil.jar"),
           "eine andere Datei ist nicht dieselbe Datei")
    pruefe(not checker.gleiche_datei("sodium.jar", "sodium-WpLMZKBh.jar"),
           "ein Name ohne Build ist nicht der Name mit einem Build")

    # Ein neuer Build derselben Mod ist dieselbe Datei: die Build-Nummer steht
    # bei den Mods des offiziellen Packs in der Mitte des Namens.
    pruefe(checker.gleiche_datei("nrc-client-26.4.6297484-working+fabric.26.3.jar",
                                 "nrc-client-26.4.6351046-working+fabric.26.3.jar"),
           "ein neuer Build derselben Mod ist dieselbe Datei")
    pruefe(not checker.gleiche_datei("nrc-client-26.4.6297484-working+fabric.26.3.jar",
                                     "sodium-26.4.6297484-working+fabric.26.3.jar"),
           "eine andere Mod mit derselben Nummer ist eine andere Datei")

    # Ein Wort am Ende ist keine Baustufe - sonst wuerde eine fremde Datei als
    # erlaubte Baustufe einer Mod durchgehen.
    pruefe(not checker.gleiche_datei("sodium-evil.jar", "sodium-WpLMZKBh.jar"),
           "ein Wort am Ende ist keine Baustufe")
    pruefe(not checker.gleiche_datei("nrc-client.jar", "nrc-AbCdEfGh.jar"),
           "das Wort 'client' in nrc-client ist kein Build")
    pruefe(not checker.gleiche_datei("nrc-client.jar", "nrc-standalone.jar"),
           "zwei verschiedene Mods sind zwei Dateien")

    # Die Suche nach dem Eintrag: nach der Pack-ID, nach der Fabric-Mod-ID, nach
    # dem Anzeigenamen und nach dem Dateinamen.
    allowlist = [
        {"id": "wavey-capes", "modId": "waveycapes", "name": "Wavey Capes",
         "target": "wavey-capes-HzJI5xeL.jar", "owner": "launcher"},
        {"id": "sodium", "name": "Sodium", "target": "sodium-WpLMZKBh.jar",
         "owner": "launcher"},
    ]

    pruefe(checker.finde_eintrag(allowlist, "waveycapes", "Wavey Capes",
                                 "wavey-capes-HzJI5xeL.jar") is not None,
           "ein Eintrag wird ueber die Fabric-Mod-ID gefunden")
    pruefe(checker.finde_eintrag(allowlist, "wavey-capes", "Wavey Capes",
                                 "wavey-capes-HzJI5xeL.jar") is not None,
           "ein Eintrag wird ueber die Pack-ID gefunden")
    pruefe(checker.finde_eintrag(allowlist, "unbekannt", "Unbekannt",
                                 "unbekannt.jar") is None,
           "eine fremde Mod hat keinen Eintrag")

    # Ein Eintrag, der eine Datei benennt, erlaubt genau diese Datei.
    eintrag = allowlist[1]

    pruefe(checker.erlaubt_die_datei(eintrag, "sodium-WpLMZKBh.jar"),
           "die erlaubte Datei ist erlaubt")
    pruefe(checker.erlaubt_die_datei(eintrag, "sodium-Q5eO2uNw.jar"),
           "dieselbe Mod in einer anderen Baustufe ist erlaubt")
    pruefe(not checker.erlaubt_die_datei(eintrag, "evil.jar"),
           "eine andere Datei, die sich wie die erlaubte Mod nennt, ist nicht erlaubt")
    pruefe(checker.erlaubt_die_datei({"id": "x", "name": "X"}, "beliebig.jar"),
           "ein Eintrag ohne Dateinamen erlaubt jede Datei der Mod")


def test_ziel_und_gefahr(checker) -> None:
    """Ein Eintrag mit Ziel erlaubt genau diese Datei - und nichts, was sich so nennt."""

    print("Das Ziel einer Datei:")

    allowlist = [{
        "id": "sodium",
        "name": "Sodium",
        "version": "",
        "sha256": "",
        "target": "sodium-WpLMZKBh.jar",
        "owner": "launcher",
    }]

    # Die erlaubte Datei und dieselbe Mod in einer anderen Baustufe.
    pruefe(checker.erlaubt_die_datei(allowlist[0], "sodium-WpLMZKBh.jar"),
           "die erlaubte Datei ist erlaubt")
    pruefe(checker.erlaubt_die_datei(allowlist[0], "sodium-Q5eO2uNw.jar"),
           "dieselbe Mod in einer anderen Baustufe ist erlaubt")

    # Eine Datei, die sich nur so nennt.
    pruefe(not checker.erlaubt_die_datei(allowlist[0], "sodium-evil.jar"),
           "eine Datei mit einem anderen Suffix ist nicht erlaubt")
    pruefe(not checker.erlaubt_die_datei(allowlist[0], "sodium.jar.disabled"),
           "eine gesperrte Datei einer anderen Mod ist nicht erlaubt")

    # Das owner-Feld des Eintrags entscheidet nichts ueber die Datei: ein
    # Eintrag mit Besitzer "player" erlaubt die genannte Datei genauso, und
    # einer mit Besitzer "launcher" erlaubt eine fremde Datei nicht.
    eintrag_spieler = dict(allowlist[0])
    eintrag_spieler["owner"] = "player"
    pruefe(checker.erlaubt_die_datei(eintrag_spieler, "sodium-WpLMZKBh.jar"),
           "die erlaubte Datei ist auch mit Besitzer 'player' erlaubt")
    pruefe(not checker.erlaubt_die_datei(eintrag_spieler, "sodium-evil.jar"),
           "eine andere Datei ist auch mit Besitzer 'player' nicht erlaubt")


def main() -> int:
    checker = lade_checker()

    with tempfile.TemporaryDirectory(prefix="sc-launcher-test-") as temp:
        wurzel = Path(temp)
        instanz, meta, verwaltet, mod_vom_installer = baue_launcher(wurzel)

        print("Die Herkunft der Dateien:")
        test_herkunft(checker, instanz, meta, verwaltet)

        print()
        print("Die Pruefung gegen die Allowlist:")
        test_pruefung(checker, instanz, meta)

        print()
        print("Der Mod-Cache des Launchers:")
        test_mod_aus_dem_cache(checker, instanz, meta)

        print()
        print("Der Mod-Installer des Launchers:")
        test_mod_installer(checker, instanz, meta, mod_vom_installer)

        print()
        print("Die Listendatei des Launchers:")
        test_liste_des_launchers(checker, instanz)

        print()
        test_identitaet(checker)

        print()
        test_ziel_und_gefahr(checker)

    print()
    print("Fehler:", len(fehler))

    return 1 if fehler else 0


if __name__ == "__main__":
    sys.exit(main())
