#!/usr/bin/env python3
"""Prueft, ob die Prompt.md und die ausgelieferten Dateien zusammenpassen.

Die Prompt.md ist die Spezifikation des ModPack-Formats. Damit der andere Agent
im SC-ModPack-Repo nicht gegen eine veraltete Beschreibung arbeitet, prueft dieser
Test, dass

* jede Datei der Beispielstruktur wirklich existiert,
* die Beispiel-Dateien in der Prompt.md identisch zu den ausgelieferten Dateien sind,
* jede erzwungene Config-Datei und jede Allowlist-Datei vorhanden ist,
* die Liste der NoRisk-Module in der Prompt.md der des Mods entspricht,
* der Administrator ``Sample_Craft`` erlaubt und dokumentiert ist.

Aufruf:

    python3 scripts/check_prompt.py [PFAD/ZUM/MODPACK]

Der Pfad ist das Verzeichnis mit den ausgelieferten Dateien (``main.json`` und
Co.). Standard ist der Testordner dieses Repos. Im SC-ModPack-Repo wird

    python3 scripts/check_prompt.py secure-client

aufgerufen.
"""

from __future__ import annotations

import argparse
import ast
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
PROMPT = ROOT / "Prompt.md"
MODULES = (ROOT / "src" / "main" / "java" / "com" / "samplecraft" / "secureclientadditions"
           / "config" / "NoRiskModules.java")

errors: list[str] = []
warnings: list[str] = []


def is_plain_file_name(name: str) -> bool:
    """Whether a name is a plain file name - no path, no "..", no drive letter."""
    if not name:
        return False

    if "/" in name or "\\" in name:
        return False

    if name in (".", ".."):
        return False

    if len(name) >= 2 and name[1] == ":" and name[0].isalpha():
        return False

    return True


def stays_in_the_game_directory(path: str) -> bool:
    """Whether a path of the mod pack stays inside the game directory."""
    if not path:
        return False

    normalised = path.replace("\\", "/")

    if normalised.startswith("/"):
        return False

    if len(normalised) >= 2 and normalised[1] == ":" and normalised[0].isalpha():
        return False

    return ".." not in normalised.split("/")


def check(condition: bool, message: str) -> None:
    if condition:
        print("OK   ", message)
    else:
        print("FEHL ", message)
        errors.append(message)


def hashes_beim_eintrag(inhalt: str, eintrags_id: str) -> tuple[list[str], list[str]]:
    """Die SHA-256-Werte, die der Patch bei einem Eintrag der Allowlist aendert.

    Der Patch ist ein Unified Diff: eine Zeile mit ``+`` ist neu, eine mit ``-`` ist
    weg. Gesucht sind die Hashes, die zu dem Eintrag mit der given ID gehoeren. In
    der JSON-Datei steht der Hash ein paar Zeilen neben der ID - deshalb wird das
    Fenster klein gehalten, damit der Hash des naechsten Eintrags nicht mitgefasst
    wird.

    :param inhalt: der Text des Patches
    :param eintrags_id: die ID des Eintrags
    :return: die neuen Hashes und die entfernten Hashes
    """
    hinzugefuegt: list[str] = []
    entfernt: list[str] = []
    zeilen = inhalt.splitlines()

    for i, zeile in enumerate(zeilen):
        if f'"{eintrags_id}"' not in zeile:
            continue

        for nachbar in zeilen[i:i + 6]:
            wert = re.search(r'"sha256":\s*"([0-9a-f]{64})"', nachbar)

            if wert is None:
                continue

            if nachbar.startswith("+"):
                hinzugefuegt.append(wert.group(1))
            elif nachbar.startswith("-"):
                entfernt.append(wert.group(1))

    return hinzugefuegt, entfernt


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("modpack", nargs="?", type=pathlib.Path,
                        default=ROOT / "src" / "test" / "resources" / "sc-modpack",
                        help="Verzeichnis mit den ausgelieferten Dateien")
    parser.add_argument("--strict", action="store_true",
                        help="auch die Dateien ausserhalb von secure-client/ pruefen")
    args = parser.parse_args()

    modpack = args.modpack.resolve()

    if not (modpack / "main.json").is_file():
        print(f"FEHL  {modpack} enthaelt keine main.json")
        return 1

    # Ein Test-Repository ist kein ausgeliefertes ModPack: es hat eigene Mods
    # und eine eigene Konfiguration. Der Vergleich mit der Prompt.md gilt nur
    # fuer das echte ModPack.
    test_repository = (modpack / "TEST-Repository").is_file()

    prompt = PROMPT.read_text(encoding="utf-8")

    # 1. every json file of the mod pack is valid
    for path in sorted(modpack.rglob("*.json")):
        try:
            json.loads(path.read_text(encoding="utf-8"))
            print("OK    json", path.relative_to(modpack))
        except ValueError as error:
            print("FEHL  json", path.relative_to(modpack), error)
            errors.append(str(path))

    main_json = json.loads((modpack / "main.json").read_text(encoding="utf-8"))
    allowlist = json.loads((modpack / "allowlist.json").read_text(encoding="utf-8"))
    usernames = json.loads((modpack / "allowed-usernames.json").read_text(encoding="utf-8"))

    # 2. the example of the prompt has to match the real main.json
    example = re.search(r"## 3\. `main\.json`.*?```json\n(.*?)\n```", prompt, re.S)
    check(example is not None, "das Beispiel fuer main.json ist vorhanden")

    if example and not test_repository:
        parsed = json.loads(example.group(1))

        # Die Adresse ist der einzige Wert, der vom Deployment abhaengt: im Beispiel
        # der Prompt.md ist sie leer, in der ausgelieferten Datei steht die echte
        # Adresse. Alles andere muss exakt uebereinstimmen.
        server_example = dict(parsed.get("server") or {})
        server_real = dict(main_json.get("server") or {})
        address_example = server_example.pop("address", None)
        address_real = server_real.pop("address", None)
        check(server_example == server_real, "server ist identisch (ohne die Adresse)")
        check(address_example is not None and address_real is not None,
              "der Server nennt eine Adresse")

        check(parsed.get("features") == main_json.get("features"), "features sind identisch")
        check(parsed.get("deactivated") == main_json.get("deactivated"), "deactivated ist identisch")
        check(parsed.get("deactivation") == main_json.get("deactivation"),
              "deactivation ist identisch")
        check(parsed.get("forcedConfigFiles") == main_json.get("forcedConfigFiles"),
              "forcedConfigFiles sind identisch")

    # 2b. the example of the mod itself has to match the allow list
    #
    # Die Prompt.md zeigt, wie der Eintrag fuer die Mod selbst aussieht. Steht
    # dort ein Hash, der nicht zur Allowlist gehoert, dann traegt der naechste
    # Agent den falschen Hash ein - und der Client verwirft die Datei, weil der
    # Hash nicht passt. Genau das ist einmal passiert: der Hash in der
    # Dokumentation gehoerte zu einer aelteren Version.
    selbst_beispiel = re.search(r"### Die Mod aktualisiert sich selbst.*?```json\n(.*?)\n```",
                                 prompt, re.S)
    check(selbst_beispiel is not None, "das Beispiel fuer den Eintrag der Mod ist vorhanden")

    if selbst_beispiel:
        try:
            beispiel = json.loads(selbst_beispiel.group(1))
        except ValueError as error:
            check(False, "das Beispiel fuer den Eintrag der Mod ist gueltiges JSON: " + str(error))
            beispiel = None

        if beispiel is not None:
            eintrag = next((entry for entry in allowlist.get("mods", [])
                            if entry.get("id") == "secureclientadditions"), None)

            if eintrag is None:
                # Ohne Eintrag fuer die Mod kann sie sich nicht aktualisieren. Das
                # ist erlaubt - dann steht aber auch kein Beispiel in der Prompt.md.
                # Im Test-Repository ist es so gewollt: dort soll sich die Mod nicht
                # selbst aktualisieren.
                if not test_repository:
                    check(False,
                          "die Allowlist nennt die Mod selbst "
                          "(sonst kann sie sich nicht aktualisieren)")
            else:
                for feld in ("version", "sha256", "url", "target"):
                    check(beispiel.get(feld) == eintrag.get(feld),
                          f"das Beispiel der Mod stimmt mit der Allowlist ueberein: {feld} "
                          f"(Beispiel {beispiel.get(feld)!r}, Allowlist {eintrag.get(feld)!r})")

    # 2c. the patch of the mod repo has to carry the same hash
    #
    # Der Patch liegt im Mod-Repo unter docs/sc-modpack.patch. Er bringt das
    # ModPack auf den Stand der Allowlist. Traegt er einen anderen Hash als die
    # Allowlist, traegt der naechste Agent den falschen Hash ein - und der
    # Client verwirft die Datei, weil der Hash nicht passt.
    #
    # Der Hash muss aber nicht im Patch stehen: wenn der Patch den Eintrag der Mod
    # selbst gar nicht anfasst, steht der richtige Hash schon in der Basis. Der
    # Patch darf ihn aber weder entfernen noch durch einen anderen ersetzen.
    patch = ROOT / "docs" / "sc-modpack.patch"

    if patch.is_file():
        inhalt = patch.read_text(encoding="utf-8")
        eintrag = next((e for e in allowlist.get("mods", [])
                        if e.get("id") == "secureclientadditions"), None)

        if eintrag is not None and eintrag.get("sha256"):
            hash_ = eintrag["sha256"]
            hinzugefuegt, entfernt = hashes_beim_eintrag(inhalt, "secureclientadditions")

            check(hash_ not in entfernt,
                  "der Patch entfernt den Hash der Allowlist nicht")
            check(not hinzugefuegt or set(hinzugefuegt) == {hash_},
                  f"der Patch traegt den Hash der Allowlist: {hash_}")

    # 3. every forced config file and every file of the allowlist has to exist
    for forced in main_json.get("forcedConfigFiles", []):
        check((modpack / forced["path"]).is_file(),
              "erzwungene Config-Datei vorhanden: " + forced["path"])

        # Das Ziel liegt im Spielverzeichnis oder in einem Unterordner davon. Ein
        # Ziel, das herausfuehrt, wird vom Client nicht geschrieben.
        target = forced.get("target") or forced.get("path") or ""

        check(stays_in_the_game_directory(target),
              f"erzwungene Config-Datei bleibt im Spielverzeichnis: {target}")

    for entry in allowlist.get("mods", []):
        if entry.get("file"):
            check((modpack / entry["file"]).is_file(),
                  "Allowlist-Datei vorhanden: " + entry["file"])

    # 3b. the sources of the allow list have to be right
    #
    # A source is optional: an entry without a source only allows the file, it does
    # not deliver it. An entry with an address is downloaded by the client, so the
    # address has to be secure and the hash has to be known.
    for kind in ("mods", "resourcePacks", "shaders", "agents"):
        for entry in allowlist.get(kind, []):
            name = entry.get("id") or entry.get("name") or "?"

            if entry.get("url"):
                check(entry["url"].startswith("https://"),
                      f"Allowlist-Adresse ist sicher: {kind}/{name}")

            # Der Besitzer sagt, wer die Datei verwaltet. "modpack" - der Client
            # laedt und aktualisiert sie. "launcher" - der offizielle NoRisk-Launcher
            # liefert sie, der Client installiert sie nicht. "player" - der Spieler
            # besitzt sie, der Client meldet sie nur. Ein unbekannter Besitzer
            # waere ein stiller Fehler: der Client wuerde die Datei behandeln, als
            # gehoerte sie dem ModPack.
            owner = entry.get("owner") or "modpack"

            check(owner in ("modpack", "launcher", "player"),
                  f"Allowlist-Besitzer ist bekannt: {kind}/{name} ({owner})")

            # Der Client laedt eine Datei nur, wenn die Allowlist ihren SHA-256 nennt.
            # Ohne Hash wird die Datei nicht geladen - der Eintrag waere damit
            # wirkungslos.
            #
            # Eine Datei im ModPack kann immer gehasht werden - das ist ein Fehler.
            # Eine Datei von einem fremden Server braucht die JAR, um den Hash zu
            # bekommen. Das ist eine Warnung: der Hash kommt nach, sobald die JAR
            # einmal vorliegt.
            if entry.get("file") and not entry.get("sha256") and not test_repository:
                # Im Test-Repository ist genau das gewollt: eine Datei ohne Hash,
                # die der Client nicht laden darf.
                check(False,
                      f"Allowlist-Datei ohne Hash: {kind}/{name} ({entry['file']}) "
                      f"- bitte scripts/generate_allowlist.py laufen lassen")

            if entry.get("url") and not entry.get("sha256"):
                message = (f"Allowlist-Eintrag ohne Hash: {kind}/{name} "
                           f"- der Client laedt die Datei nicht, ohne SHA-256 "
                           f"(bitte scripts/generate_allowlist.py laufen lassen)")

                print(f"WARN  {message}")
                warnings.append(f"{kind}/{name}")

            if entry.get("file"):
                check((modpack / entry["file"]).is_file(),
                      f"Allowlist-Datei vorhanden: {entry['file']}")

            # Das Ziel muss ein einfacher Dateiname sein. Ein Pfad, ein ".." oder
            # eine absolute Angabe wuerde die Datei ausserhalb des Zielordners
            # schreiben - der Client benutzt ein solches Ziel nicht.
            target = entry.get("target") or ""

            if target:
                check(is_plain_file_name(target),
                      f"Allowlist-Ziel ist ein einfacher Dateiname: {kind}/{name} ({target})")

            # Die Version wird mit der Version der installierten Mod verglichen.
            # Der Client liest sie aus dem fabric.mod.json des JARs. Eine Build-ID
            # aus dem offiziellen Pack steht dort nicht - die Mod wuerde als
            # Verletzung gelten und geloescht werden.
            #
            # Erlaubt sind deshalb nur:
            #   - eine leere Version (dann prueft der Client nichts)
            #   - eine Version, die aus dem JAR gelesen wurde
            # Der Generator traegt sie als "versionFromJar" ein, damit der
            # Unterschied sichtbar bleibt.
            version = entry.get("version") or ""

            if version and not entry.get("versionFromJar"):
                check(False,
                      f"Allowlist-Version stammt nicht aus dem JAR: {kind}/{name} ({version}) "
                      f"- die Version muss aus dem fabric.mod.json kommen, sonst wird die "
                      f"Mod als Verletzung geloescht")

    # 4. the administrator
    check("Sample_Craft" in usernames.get("usernames", []), "Sample_Craft ist ausgenommen")
    check("Sample_Craft" in prompt, "Sample_Craft ist dokumentiert")

    # 4b. the specification has to describe the rules that the client uses
    #
    # Der Besitzer einer Datei, die Positivliste der Shader und der Resource Packs
    # und der Unterschied zwischen "leer" und "nicht gelesen" sind Verhalten des
    # Clients. Steht das nicht in der Prompt.md, arbeitet der naechste Agent gegen
    # eine veraltete Beschreibung.
    check("`owner`" in prompt, "der Besitzer einer Datei ist dokumentiert")
    check("launcher" in prompt and "modpack" in prompt and "player" in prompt,
          "alle drei Besitzer sind dokumentiert")

    check(re.search(r"Positivliste", prompt) is not None,
          "die Positivliste der Shader und der Resource Packs ist dokumentiert")

    check(re.search(r"nicht geprueft", prompt) is not None,
          "der Unterschied zwischen einer leeren und einer nicht gelesenen Allowlist "
          "ist dokumentiert")

    # Die alte Regel "jede nicht gelistete Mod wird entfernt" ist abgeschafft. Der
    # Client sperrt fremde Dateien, aber er loescht sie nie. Steht die alte Regel
    # noch in der Prompt.md, arbeitet der naechste Agent gegen eine veraltete
    # Beschreibung und laesst den Client loeschen, was er nicht loeschen darf.
    check(re.search(r"Nicht gelistete Mods sind nicht verboten", prompt) is not None,
          "die Sperre statt der Loeschung ist dokumentiert")

    check(re.search(r"\.jar\.disabled", prompt) is not None,
          "die .disabled-Umbenennung ist dokumentiert")

    check(re.search(r"nie geloescht", prompt) is not None,
          "das Verbot des Loeschens ist dokumentiert")

    check(re.search(r"admins\.json", prompt) is not None,
          "die Liste der Administratoren ist dokumentiert")

    check(re.search(r"UUID", prompt) is not None,
          "die UUID als Nachweis der Administratoren ist dokumentiert")

    # Der Client laedt eine Datei mit dem Besitzer "launcher" nicht. Ein solcher
    # Eintrag darf deshalb keine Datei im ModPack nennen - sie wuerde dort liegen,
    # ohne dass der Client sie je benutzt.
    for kind in ("mods", "resourcePacks", "shaders", "agents"):
        for entry in allowlist.get(kind, []):
            name = entry.get("id") or entry.get("name") or "?"

            if (entry.get("owner") or "modpack") == "launcher" and entry.get("file"):
                check(False,
                      f"Allowlist-Eintrag des Launchers nennt eine Datei im ModPack: "
                      f"{kind}/{name} ({entry['file']}) - der Client installiert sie nicht")

            # Auch eine Datei des Spielers installiert der Client nicht.
            if (entry.get("owner") or "modpack") == "player" and entry.get("file"):
                check(False,
                      f"Allowlist-Eintrag des Spielers nennt eine Datei im ModPack: "
                      f"{kind}/{name} ({entry['file']}) - der Client installiert sie nicht")


    # 5. the modules of the prompt have to be the ones of the mod
    table = re.search(r"## 6\..*?\n\| Enum \| Modul \|\n\| --- \| --- \|\n((?:\| `.*\n)+)",
                      prompt, re.S)
    check(table is not None, "die Tabelle der Module ist vorhanden")

    if table and MODULES.is_file():
        documented = set(re.findall(r"\| `([A-Z_]+)` \|", table.group(1)))
        source = MODULES.read_text(encoding="utf-8")
        block = source.split("ALL = List.of(")[1].split(");")[0]
        code = set(re.findall(r'"([A-Z_]+)"', block))
        check(documented == code,
              "die Module der Prompt.md stimmen mit dem Mod ueberein: "
              + str(sorted(documented ^ code)))

    # 6. the structure block has to list files that really exist
    structure = re.search(r"## 2\. Verzeichnisstruktur.*?```\n(.*?)\n```", prompt, re.S)
    check(structure is not None, "die Verzeichnisstruktur ist beschrieben")

    if structure:
        listed = set(re.findall(r"([\w./-]+\.(?:json|py|md|jar))", structure.group(1)))
        real = {
            str(path.relative_to(ROOT))
            for path in ROOT.rglob("*")
            if path.is_file() and ".git/" not in str(path)
        }
        real |= {
            str(path.relative_to(modpack))
            for path in modpack.rglob("*")
            if path.is_file()
        }
        missing = {name for name in listed if not any(name in item for item in real)}
        # Die Dateien ausserhalb von secure-client/ gehoeren dem SC-ModPack-Repo. Sie werden
        # nur geprueft, wenn das Skript dort laeuft.
        missing = {name for name in missing
                   if args.strict or name.startswith("secure-client/")}
        check(not missing, "jede gelistete Datei existiert: " + str(sorted(missing)))

    # 7. the scripts have to be valid python
    for script in sorted((ROOT / "scripts").glob("*.py")):
        ast.parse(script.read_text(encoding="utf-8"))
        print("OK    python", script.relative_to(ROOT))

    # 8. the mods of the prompt have to be the ones of the allow list
    pack_table = re.search(r"### Die Mods des offiziellen Produktionspacks.*?"
                            r"\n\| Mod-ID \|[^\n]*\n\| --- \|[^\n]*\n((?:\| `[^\n]*\n)+)",
                            prompt, re.S)
    check(pack_table is not None, "die Tabelle der Produktionsmods ist vorhanden")

    if pack_table and not test_repository:
        documented = set(re.findall(r"\| `([a-z0-9-]+)` \|", pack_table.group(1)))
        erlaubt = {entry.get("id") for entry in allowlist.get("mods", [])}

        # Die Mod selbst darf in der Allowlist stehen - sie aktualisiert sich damit
        # selbst. Jede andere Mod muss in der Prompt.md dokumentiert sein.
        erlaubt = erlaubt - {"secureclientadditions"}

        # Die eigenen Mods des Administrators stehen nicht in der Tabelle: sie
        # kommen aus seiner Instanz und nicht aus dem offiziellen Pack. Der
        # Checker erkennt sie daran, dass ihr SHA-256 aus einer JAR gelesen wurde
        # und sie keine Adresse haben - eine Mod des offiziellen Packs hat immer
        # eine Adresse, weil der Launcher sie ausliefert.
        eigene = set()

        for entry in allowlist.get("mods", []):
            if entry.get("id") == "secureclientadditions":
                continue

            if entry.get("sha256") and not entry.get("url"):
                eigene.add(entry.get("id"))

        # Jede Mod der Tabelle muss in der Allowlist stehen - eine Tabelle mit
        # einer Mod, die es nicht mehr gibt, arbeitet gegen eine falsche
        # Beschreibung.
        check(documented <= erlaubt,
              "jede Mod der Tabelle steht in der Allowlist: "
              + str(sorted(documented - erlaubt)))

        # Und jede Mod der Allowlist, die nicht in der Tabelle steht, muss eine
        # eigene Mod des Administrators sein.
        check((erlaubt - documented) <= eigene,
              "jede Mod der Allowlist ist entweder dokumentiert oder eine eigene "
              "Mod des Administrators: " + str(sorted((erlaubt - documented) - eigene)))

    print()
    print("Fehler:", len(errors))

    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
