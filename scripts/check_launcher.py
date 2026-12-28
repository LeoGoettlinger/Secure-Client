#!/usr/bin/env python3
"""Prueft den offiziellen NoRisk-Launcher gegen die Allowlist.

Der offizielle Launcher haelt die Mods des offiziellen Packs in seinem eigenen
Mod-Cache und gibt sie dem Loader mit ``fabric.addMods`` mit. Die Liste der
geladenen Mods steht in einer **Listendatei** mit einem Pfad je Zeile — der
Launcher nennt sie ``nrc_fabric_mods_<Build>.txt``.

Dieses Skript vergleicht diese Datei mit der Allowlist des ModPack-Repos. Es
beantwortet die Frage, die sich bei jedem neuen ModPack stellt:

* **Welche Mods laufen bei diesem Spieler ueberhaupt?**
* **Welche davon stehen in der Allowlist** — und welche nicht?
* **Woher kommt jede Datei** (Mod-Cache, verwalteter Ordner, Mods-Ordner)?

Jede geladene Mod wird gegen die Allowlist geprueft - egal, wo ihre Datei
liegt. Der Ordner entscheidet nichts: eine Mod im Mod-Cache, die nicht in der
Allowlist steht, ist eine Verletzung wie eine im Mods-Ordner. Der Client
aendert keine Datei - er sperrt nichts und benennt nichts um; er meldet dem
Spieler, was nicht passt, und der Server wirft den Spieler hinaus. Die
Allowlist allein entscheidet, ob eine Mod erlaubt ist; das ``owner``-Feld
eines Eintrags dokumentiert nur die Herkunft und wird hier nicht gelesen.

Aufruf:

    python3 scripts/check_launcher.py <INSTANZ> [OPTIONEN]

Optionen:

    --meta DATEI        die Listendatei des Launchers (sonst wird sie gesucht)
    --allowlist DATEI   die Allowlist (Standard: secure-client/allowlist.json)
    --json              das Ergebnis als JSON ausgeben

Beispiel:

    python3 scripts/check_launcher.py ~/.local/share/PrismLauncher/instances/noriskclient/new
"""

from __future__ import annotations

import argparse
import json
import os
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from generate_allowlist import read_mod_metadata, sha256_of  # noqa: E402

# Die Woerter, nach denen die Listendatei des Launchers benannt ist.
META_MUSTER = "nrc_fabric_mods_*.txt"

# Die Ordner, in denen der offizielle Launcher seine Daten ablegt. Sie werden
# nach der Listendatei durchsucht, wenn sie nicht gefunden wurde.
LAUNCHER_DATEN = [
    Path("~/.local/share/noriskclient"),
    Path("~/.cache/noriskclient"),
    Path("~/.config/noriskclient"),
    Path("~/.local/share/PrismLauncher"),
    Path("~/.local/share/ATLauncher"),
]

# Der Launcher darf seinen Datenordner selbst waehlen. Deshalb werden die
# ueblichen Sammelordner eine Ebene tief nach einem Ordner "noriskclient*"
# durchsucht.
SAMMELORDNER = [
    Path("~/.local/share"),
    Path("~/.cache"),
    Path("~/.config"),
]


def launcher_ordner() -> list[Path]:
    """Alle Ordner, in denen der Launcher seine Daten haben koennte."""
    ordner: list[Path] = []

    for pfad in LAUNCHER_DATEN:
        ordner.append(pfad.expanduser())

    for sammel in SAMMELORDNER:
        sammel = sammel.expanduser()

        if not sammel.is_dir():
            continue

        try:
            for eintrag in sammel.iterdir():
                if eintrag.is_dir() and eintrag.name.lower().startswith("norisk"):
                    ordner.append(eintrag)
        except OSError:
            continue

    # Auf Windows liegt der Datenordner unter %APPDATA%.
    appdata = os.environ.get("APPDATA")

    if appdata:
        ordner.append(Path(appdata) / "noriskclient")

    return ordner


def finde_meta_datei(instanz: Path, angegeben: Path | None) -> Path | None:
    """Findet die Listendatei, mit der der Launcher dem Loader seine Mods gibt."""
    if angegeben is not None:
        return angegeben if angegeben.is_file() else None

    kandidaten: list[Path] = []

    for wurzel in [instanz.expanduser(), *launcher_ordner()]:
        if wurzel.is_dir():
            kandidaten.extend(sorted(wurzel.rglob(META_MUSTER)))

    # Die neueste Datei gewinnt: sie gehoert zum letzten Start.
    kandidaten = [pfad for pfad in kandidaten if pfad.is_file()]

    if not kandidaten:
        return None

    return max(kandidaten, key=lambda pfad: pfad.stat().st_mtime)


def lies_meta_datei(pfad: Path) -> list[Path]:
    """Liest die Pfade aus der Listendatei des Launchers."""
    dateien: list[Path] = []

    try:
        zeilen = pfad.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError:
        return dateien

    for zeile in zeilen:
        name = zeile.strip()

        if not name or name.startswith("#"):
            continue

        dateien.append(Path(name).expanduser())

    return dateien


def lies_allowlist(pfad: Path) -> list[dict]:
    """Liest die Mod-Eintraege der Allowlist."""
    try:
        daten = json.loads(pfad.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        raise SystemExit(f"Die Allowlist {pfad} kann nicht gelesen werden: {error}") from error

    return list(daten.get("mods") or [])


def finde_eintrag(allowlist: list[dict], mod_id: str, name: str,
                  dateiname: str = "") -> dict | None:
    """Findet den Eintrag einer Mod in der Allowlist.

    Gesucht wird nach denselben Regeln wie im Client: nach der Pack-ID, nach der
    Fabric-Mod-ID, nach dem Anzeigenamen und nach dem Dateinamen. Der Vergleich
    ist genauso tolerant wie dort - ein Bindestrich, ein Unterstrich und ein
    Leerzeichen sind kein Unterschied, und eine Datei darf eine andere Baustufe
    tragen (``sodium-WpLMZKBh.jar`` und ``sodium-Q5eO2uNw.jar`` sind dieselbe Mod).
    """

    for eintrag in allowlist:
        if passt_zu_eintrag(eintrag, mod_id, name, dateiname):
            return eintrag

    return None


def passt_zu_eintrag(eintrag: dict, mod_id: str, name: str, dateiname: str) -> bool:
    """Ob der Eintrag zu der Mod gehoert."""

    kandidaten = [mod_id, name]

    if dateiname:
        kandidaten.append(dateiname)
        kandidaten.append(ohne_endung(dateiname))
        kandidaten.append(ohne_version(ohne_endung(dateiname)))

    for kandidat in kandidaten:
        if not kandidat:
            continue

        for feld in ("id", "modId", "name"):
            wert = eintrag.get(feld)

            if wert and wert.lower() == kandidat.lower():
                return True

            if wert and normalisiere(str(wert)) == normalisiere(kandidat):
                return True

    return False


def normalisiere(wert: str) -> str:
    """Vergleicht wie der Client: kein Fall und kein Trennzeichen sind Unterschiede."""

    return "".join(z for z in wert.lower() if z.isalnum())


def ohne_endung(name: str) -> str:
    """Der Name der Datei ohne ihre Endung.

    Mehrere Endungen werden entfernt: eine gesperrte Datei heisst
    ``sodium.jar.disabled`` und ist dieselbe Datei wie ``sodium.jar``.
    """

    ergebnis = name

    while True:
        for endung in (".jar", ".zip", ".disabled"):
            if ergebnis.lower().endswith(endung) and len(ergebnis) > len(endung):
                ergebnis = ergebnis[: -len(endung)]
                break
        else:
            return ergebnis


def ohne_version(name: str) -> str:
    """Der Name ohne seine Versionsangabe am Ende."""

    if "-" not in name:
        return name

    teil = name.rsplit("-", 1)[1]

    if not teil or not teil[0].isdigit():
        return name

    if all(z.isdigit() or z in ".-+_" for z in teil):
        return name.rsplit("-", 1)[0]

    return name


def ohne_letzten_teil(name: str) -> str:
    """Der Name ohne seinen letzten Teil - die Baustufe der Datei."""

    if "-" not in name:
        return name

    teil = name.rsplit("-", 1)[0]

    return teil if teil else name


def ist_build_teil(teil: str) -> bool:
    """Ob ein Teil des Namens eine Baustufe ist.

    Die Baustufen des offiziellen Packs sind die Build-Ids von Modrinth: genau
    acht Zeichen aus Buchstaben und Ziffern, mit gemischten Gross- und
    Kleinbuchstaben (``WpLMZKBh``, ``kyy7dbrZ``). Ein Wort ist keine Baustufe -
    ``client`` in ``nrc-client`` ist ein Wort, und ``evil`` in ``sodium-evil``
    auch.

    Die Regel ist bewusst streng. Eine nicht erkannte Baustufe bedeutet, dass
    der Client eine Datei meldet, die er nicht kennt - eine Beschwerde, kein
    Verlust. Andersherum wuerde eine Datei durch die Pruefung der Allowlist
    rutschen und weder als Verletzung gemeldet werden.
    """

    if not teil or len(teil) != 8:
        return False

    if not all(z.isalnum() and z.isascii() for z in teil):
        return False

    return any(z.isupper() for z in teil)


def ist_versionsteil(teil: str) -> bool:
    """Ob ein Teil des Namens eine Version ist.

    Eine Version beginnt mit einer Ziffer und besteht aus Ziffern, Punkten,
    Bindestrichen, Pluszeichen und Unterstrichen: ``0.6.0``, ``26.3``.
    """

    if not teil or not teil[0].isdigit():
        return False

    return all(z.isdigit() or z in ".-+_" for z in teil)


def form(name: str) -> str:
    """Die Form eines Namens ohne Endung.

    * ``VERSION`` - der Name endet in einer Version,
    * ``BUILD`` - der Name endet in einer Baustufe,
    * ``PLAIN`` - der Name sagt am Ende nichts ueber den Build.

    Zwei Namen muessen dieselbe Form haben, sonst waere ``sodium.jar`` auch
    ``sodium-WpLMZKBh.jar`` - und ein Cheat koennte sich mit dem einfachsten
    Namen tarnen.
    """

    if "-" not in name:
        return "PLAIN"

    teil = name.rsplit("-", 1)[1]

    if not teil:
        return "PLAIN"

    if ist_versionsteil(teil):
        return "VERSION"

    if ist_build_teil(teil):
        return "BUILD"

    return "PLAIN"


def reduziere(name: str, die_form: str) -> str:
    """Der Name ohne den Teil, der den Build nennt."""

    if die_form == "VERSION":
        return ohne_version(name)

    if die_form == "BUILD":
        return ohne_letzten_teil(name)

    return name


def maskiere_ziffern(name: str) -> str:
    """Der Name, in dem jede Folge von Ziffern ersetzt ist.

    Die Mods des offiziellen Packs tragen ihre Build-Nummer in der Mitte des
    Namens: ``nrc-client-26.4.6297484-working+fabric.26.3.jar``. Ein neuer Build
    hat an derselben Stelle eine andere Nummer - und die Nummer der
    Spielversion dahinter haengt von der Version ab, auf der der Spieler spielt.
    Beides ist dieselbe Datei.
    """

    ergebnis = []
    letzte_was_ziffer = False

    for zeichen in name:
        if zeichen.isdigit():
            if not letzte_was_ziffer:
                ergebnis.append("#")

            letzte_was_ziffer = True
            continue

        letzte_was_ziffer = False
        ergebnis.append(zeichen)

    return "".join(ergebnis)


def gleiche_datei(erste: str, zweite: str) -> bool:
    """Ob zwei Namen dieselbe Datei meinen.

    Der offizielle Pack liefert fuer jede Minecraft-Version eine andere Baustufe
    - die Baustufe steht am Ende des Dateinamens. Zwei Namen, die sich nur darin
    unterscheiden, meinen dieselbe Datei. Zwei ganz verschiedene Namen nicht.

    Die Regel kennt drei Arten von Unterschieden:

    * die **Version** - ein Teil, der mit einer Ziffer beginnt,
    * die **Baustufe am Ende** - acht Zeichen, gemischte Gross- und
      Kleinbuchstaben, und zwar in *beiden* Namen,
    * die **Build-Nummer in der Mitte** - die Ziffern stehen an denselben
      Stellen.

    **Die beiden Namen muessen dieselbe Form haben.** Ein Name ohne Build ist
    nicht der Name mit einem Build - sonst koennte sich ein Cheat mit dem
    einfachsten Namen tarnen.
    """

    if not erste or not zweite:
        return False

    if erste.lower() == zweite.lower():
        return True

    basis_eins = ohne_endung(erste)
    basis_zwei = ohne_endung(zweite)

    if basis_eins.lower() == basis_zwei.lower():
        return True

    form_eins = form(basis_eins)
    form_zwei = form(basis_zwei)

    if (form_eins == form_zwei
            and normalisiere(reduziere(basis_eins, form_eins))
            == normalisiere(reduziere(basis_zwei, form_zwei))):
        return True

    # Die Build-Nummer in der Mitte des Namens. Der Vergleich ist direkt: das
    # Zeichen der Maske darf nicht wegfallen, sonst waere "sodium" auch
    # "sodium-0.6.0".
    if maskiere_ziffern(basis_eins).lower() == maskiere_ziffern(basis_zwei).lower():
        return True

    return False


def erlaubt_die_datei(eintrag: dict | None, dateiname: str) -> bool:
    """Ob der Eintrag zu dieser Datei gehoert.

    Ein Eintrag, der eine Datei benennt, erlaubt genau diese Datei. Ein Eintrag,
    der nur die Mod benennt, erlaubt jede Datei dieser Mod. Ohne diese Regel
    wuerde eine Datei, die sich nur wie eine erlaubte Mod nennt, mit durchgehen.
    """

    if eintrag is None:
        return False

    target = str(eintrag.get("target") or "").strip()

    if not target:
        return True

    if not dateiname:
        return True

    return gleiche_datei(Path(target).name, dateiname)


def quelle(pfad: Path, instanz: Path, dateien_des_launchers: list[Path],
           loader_ordner: Path | None = None) -> str:
    """Woher die Datei kommt - fuer die Ausgabe.

    Nur eine Information: die Herkunft entscheidet nichts. Geprueft wird jede
    geladene Mod gegen die Allowlist, egal wo ihre Datei liegt.

    * ``Mod-Installer`` - der flache Mods-Ordner der Instanz.
    * ``verwalteter Ordner`` - der eigene Ordner des Loaders unterhalb des
      Mods-Ordners.
    * ``Mod-Cache`` - der Cache des Launchers, ausserhalb der Instanz.
    * ``Spielverzeichnis`` - sonstwo im Spielverzeichnis.
    """
    aufgeloest = pfad.expanduser()

    try:
        aufgeloest = aufgeloest.resolve()
    except OSError:
        pass

    try:
        spielverzeichnis = instanz.expanduser().resolve()
    except OSError:
        spielverzeichnis = instanz.expanduser()

    mods_ordner = spielverzeichnis / "mods"

    if loader_ordner is not None:
        try:
            eigener_ordner = loader_ordner.expanduser().resolve()
        except OSError:
            eigener_ordner = loader_ordner.expanduser()

        if eigener_ordner != mods_ordner and eigener_ordner.is_relative_to(mods_ordner):
            if aufgeloest.is_relative_to(eigener_ordner):
                return "verwalteter Ordner"

    if aufgeloest.parent == mods_ordner:
        return "Mod-Installer"

    if aufgeloest.is_relative_to(spielverzeichnis):
        return "Spielverzeichnis"

    return "Mod-Cache"


def pruefe(instanz: Path, meta: Path | None, allowlist_pfad: Path,
           loader_ordner: Path | None = None) -> dict:
    """Prueft die Mods des Launchers gegen die Allowlist."""
    allowlist = lies_allowlist(allowlist_pfad)

    dateien: list[Path] = []

    if meta is not None:
        dateien = lies_meta_datei(meta)

    # Jede Datei, die der Launcher dem Loader gibt oder die im Mods-Ordner
    # der Instanz liegt, wird geprueft - egal, woher sie kommt.
    mods_ordner = instanz.expanduser() / "mods"

    if mods_ordner.is_dir():
        # Der flache Ordner: hier landet alles, was der Spieler (und der
        # Mod-Installer des Launchers) hinzufuegt. Auch diese Dateien werden
        # gegen die Allowlist geprueft.
        dateien.extend(sorted(mods_ordner.glob("*.jar")))

        # Der verwaltete Ordner des Launchers (`mods/nrc-<Version>-fabric`):
        # der Loader liest dort, der Launcher raeumt ihn auf.
        for verwaltet in sorted(mods_ordner.glob("nrc-*-fabric*")):
            if verwaltet.is_dir():
                dateien.extend(sorted(verwaltet.rglob("*.jar")))

    # Eine Datei kann zweimal vorkommen: in der Listendatei des Launchers und
    # im Mods-Ordner der Instanz. Sie wird nur einmal geprueft.
    eindeutig: list[Path] = []
    gesehen: set[str] = set()

    for pfad in dateien:
        try:
            schluessel = str(pfad.expanduser().resolve())
        except OSError:
            schluessel = str(pfad)

        if schluessel in gesehen:
            continue

        gesehen.add(schluessel)
        eindeutig.append(pfad)

    dateien = eindeutig

    eintraege: list[dict] = []
    befunde: list[dict] = []

    for pfad in dateien:
        if not pfad.is_file():
            # Die Datei selbst fehlt, aber eine umbenannte Kopie liegt noch da:
            # ein frueherer Client hat nicht erlaubte Mods in
            # `<name>.jar.disabled` umbenannt. Sie wird nicht mehr geladen.
            gesperrt = pfad.with_name(pfad.name + ".disabled")

            if gesperrt.is_file():
                befunde.append({
                    "art": "gesperrt",
                    "datei": str(pfad),
                    "text": f"Von dieser Mod liegt nur noch die umbenannte Datei "
                            f"`{gesperrt.name}` vor - ein frueherer Client hat nicht "
                            f"erlaubte Mods so umbenannt. Sie wird nicht mehr "
                            f"geladen. Der Client benennt heute nichts mehr um: "
                            f"was nicht erlaubt ist, meldet er nur.",
                })
                eintraege.append({
                    "datei": str(pfad),
                    "id": pfad.stem,
                    "name": pfad.stem,
                    "version": "",
                    "sha256": "",
                                        "quelle": quelle(pfad, instanz, dateien, loader_ordner),
                    "erlaubt": False,
                    "geprueft": False,
                    "gesperrt": True,
                })
                continue

            befunde.append({
                "art": "fehlt",
                "datei": str(pfad),
                "text": "Die Datei gibt es nicht mehr - der Launcher hat sie vielleicht "
                        "ersetzt. Der Pfad kommt aber noch in seiner Liste vor.",
            })
            continue

        if pfad.suffix != ".jar":
            continue

        metadata = read_mod_metadata(pfad)

        if metadata is None:
            eintraege.append({
                "datei": str(pfad),
                "id": pfad.stem,
                "name": pfad.stem,
                "version": "",
                "sha256": sha256_of(pfad),
                                "quelle": quelle(pfad, instanz, dateien, loader_ordner),
                "erlaubt": False,
                "geprueft": False,
            })
            continue

        mod_id = str(metadata.get("id") or pfad.stem)
        name = str(metadata.get("name") or mod_id)
        version = str(metadata.get("version") or "")
        hash_ = sha256_of(pfad)

        eintrag = finde_eintrag(allowlist, mod_id, name, pfad.name)

        # Die Allowlist kann eine Datei benennen und nicht nur eine Mod. Dann ist
        # genau diese Datei erlaubt - eine andere Datei derselben Mod nicht.
        erlaubt = erlaubt_die_datei(eintrag, pfad.name)
        geprueft = False

        if eintrag is not None and erlaubt:
            # Nur wenn dies die erlaubte Datei ist: der Hash einer anderen Datei
            # zu vergleichen waere ein Befund ohne Aussage.
            erwartet = eintrag.get("sha256")
            erwartete_version = eintrag.get("version") or ""

            if erwartet and erwartet != hash_:
                befunde.append({
                    "art": "hash",
                    "datei": str(pfad),
                    "mod": mod_id,
                    "text": f"Der SHA-256 der Datei passt nicht zum Eintrag der Allowlist. "
                            f"Erwartet {erwartet}, da {hash_}. Die Allowlist und die "
                            f"`.noriskpack` muessen aus derselben JAR stammen.",
                })
            elif erwartet:
                geprueft = True

            if erwartete_version and version and erwartete_version != version:
                befunde.append({
                    "art": "version",
                    "datei": str(pfad),
                    "mod": mod_id,
                    "text": f"Die Version der Datei ({version}) weicht von der Version "
                            f"der Allowlist ({erwartete_version}) ab.",
                })
            elif erwartete_version:
                geprueft = True

        if not erlaubt:
            if eintrag is not None:
                # Die Allowlist nennt die Mod, aber nicht diese Datei. Der Client
                # erkennt die Datei an ihrem Namen, aber er darf sie nicht
                # freigeben: der Besitz des Eintrags gehoert zu der Datei, die er
                # nennt.
                befunde.append({
                    "art": "nicht_die_erlaubte_datei",
                    "datei": str(pfad),
                    "mod": mod_id,
                    "text": f"Die Allowlist erlaubt diese Mod, aber nicht diese Datei. "
                            f"Erlaubt ist '{eintrag.get('target')}'. Eine Datei, die sich "
                            f"nur so nennt, ist eine andere Datei - der Client meldet "
                            f"sie wie jede andere Verletzung.",
                })
            else:
                befunde.append({
                    "art": "fehlt_in_allowlist",
                    "datei": str(pfad),
                    "mod": mod_id,
                    "text": "Diese Mod steht nicht in der Allowlist "
                            f"(gefunden: {quelle(pfad, instanz, dateien, loader_ordner)}). "
                            "Der Client meldet sie dem Spieler als Verletzung, und der "
                            "Server wuerde den Spieler hinauswerfen, bis die Allowlist "
                            "sie nennt oder die Datei entfernt ist.",
                })

        eintraege.append({
            "datei": str(pfad),
            "id": mod_id,
            "name": name,
            "version": version,
            "sha256": hash_,
            "quelle": quelle(pfad, instanz, dateien, loader_ordner),
            "erlaubt": erlaubt,
            "geprueft": geprueft,
        })

    # Was in der Allowlist steht, aber nicht laeuft, ist kein Fehler: der
    # offizielle Launcher installiert je nach Pack nicht alle Mods (die beiden
    # Nightly-Packs sind eigene Packete mit je einer Mod).
    laufend = {eintrag["id"] for eintrag in eintraege}
    fehlend = [eintrag.get("id") for eintrag in allowlist
               if eintrag.get("id") not in laufend]

    return {
        "instanz": str(instanz),
        "meta": str(meta) if meta else None,
        "allowlist": str(allowlist_pfad),
        "mods": eintraege,
        "befunde": befunde,
        "in_der_allowlist_nicht_gefunden": fehlend,
    }


# Die Befunde, die ein Fehler sind. Eine frueher umbenannte Datei ("gesperrt")
# ist keiner: sie wird nicht mehr geladen.
FEHLER_ARTEN = ("fehlt_in_allowlist", "nicht_die_erlaubte_datei", "hash", "version",
                "fehlt")


def fehler_vorhanden(ergebnis: dict) -> bool:
    """Ob der Befund einen Fehler enthaelt."""
    return any(befund["art"] in FEHLER_ARTEN for befund in ergebnis["befunde"])


def drucke(ergebnis: dict) -> None:
    """Druckt das Ergebnis in einer lesbaren Form."""
    print(f"Instanz:      {ergebnis['instanz']}")
    print(f"Allowlist:    {ergebnis['allowlist']}")
    print(f"Listendatei:  {ergebnis['meta'] or 'nicht gefunden'}")
    print()

    if not ergebnis["mods"]:
        print("Es wurden keine Mods gefunden. Der Launcher hat keine Listendatei "
              "gefunden und der Mods-Ordner ist leer.")
        return

    print(f"{'Mod-ID':26} {'Quelle':19} {'Version':20} erlaubt")
    print("-" * 96)

    for eintrag in ergebnis["mods"]:
        zustand = "ja" if eintrag["erlaubt"] else "NEIN"

        if eintrag.get("gesperrt"):
            zustand = "GESPERRT"

        print(f"{eintrag['id'][:26]:26} "
              f"{eintrag.get('quelle', '')[:19]:19} {eintrag['version'][:20]:20} "
              f"{zustand}")

    fehler = [befund for befund in ergebnis["befunde"]
              if befund["art"] in FEHLER_ARTEN]
    hinweise = [befund for befund in ergebnis["befunde"]
                if befund["art"] in ("gesperrt",)]

    if ergebnis["befunde"]:
        print()
        print("Befunde:")

        for befund in ergebnis["befunde"]:
            print(f"  [{befund['art']}] {befund.get('mod', '')} {befund['text']}")

    if ergebnis["in_der_allowlist_nicht_gefunden"]:
        print()
        print("In der Allowlist, aber hier nicht gefunden (das ist normal, wenn der "
              "Spieler eines der beiden Nightly-Packs benutzt):")
        print("  " + ", ".join(str(wert) for wert in ergebnis["in_der_allowlist_nicht_gefunden"]))

    print()
    print(f"Fehler: {len(fehler)}   Hinweise: {len(hinweise)}")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("instance", type=Path,
                        help="Spielverzeichnis der Instanz (mit mods/)")
    parser.add_argument("--meta", type=Path, default=None,
                        help="die Listendatei des Launchers (sonst wird sie gesucht)")
    parser.add_argument("--allowlist", type=Path, default=Path("secure-client/allowlist.json"),
                        help="die Allowlist des ModPack-Repos")
    parser.add_argument("--loader-mods", type=Path, default=None,
                        help="der Ordner, aus dem der Loader seine Mods liest "
                             "(der Wert von fabric.modsFolder)")
    parser.add_argument("--json", action="store_true",
                        help="das Ergebnis als JSON ausgeben")
    args = parser.parse_args()

    instanz = args.instance.expanduser()

    if not instanz.is_dir():
        raise SystemExit(f"Die Instanz {instanz} gibt es nicht.")

    allowlist_pfad = args.allowlist.expanduser()

    if not allowlist_pfad.is_file():
        raise SystemExit(f"Die Allowlist {allowlist_pfad} gibt es nicht.")

    meta = finde_meta_datei(instanz, args.meta)

    if meta is None:
        print("Warnung: die Listendatei des Launchers wurde nicht gefunden. Es werden "
              "nur die Mods im Mods-Ordner der Instanz geprueft.", file=sys.stderr)
    elif args.meta is not None and not meta.is_file():
        raise SystemExit(f"Die Listendatei {meta} gibt es nicht.")

    ergebnis = pruefe(instanz, meta, allowlist_pfad, args.loader_mods)

    if args.json:
        print(json.dumps(ergebnis, indent=2, ensure_ascii=False))
    else:
        drucke(ergebnis)

    fehler = [befund for befund in ergebnis["befunde"]
              if befund["art"] in FEHLER_ARTEN]

    return 1 if fehler else 0


if __name__ == "__main__":
    sys.exit(main())
