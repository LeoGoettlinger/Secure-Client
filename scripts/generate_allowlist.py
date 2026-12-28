#!/usr/bin/env python3
"""Erzeugt die Allowlist des Secure Client Additions.

Es gibt zwei Quellen fuer die Mods:

1. **Eine installierte NoRisk-Client-Instanz.** Das Skript liest die Mods aus dem
   ``mods``-Ordner der Instanz::

       python3 scripts/generate_allowlist.py \\
           ~/.local/share/PrismLauncher/instances/noriskclient/new

2. **Das offizielle NoRisk-Pack.** Ohne installierte Instanz laesst sich dieselbe
   Allowlist auch direkt aus dem offiziellen Config-Repo ermitteln::

       python3 scripts/generate_allowlist.py

   Das Skript laedt das Pack (Standard: ``norisk-prod``) aus
   https://github.com/NoRiskClient/nrc-configs, rechnet die Vererbung und die
   Ausschluesse genauso nach wie der offizielle Launcher und laedt fuer jede Mod
   die passende JAR aus dem Maven- oder Modrinth-Repository. Damit ist die
   Allowlist dieselbe, die der offizielle Launcher benutzt - ohne dass eine
   NoRisk-Instanz installiert sein muss.

In beiden Faellen ermittelt das Skript fuer jede Mod die Fabric-Mod-ID, den
Anzeigenamen, die Version und den SHA-256 des JARs und schreibt die Allowlist
``secure-client/allowlist.json``.

Beim offiziellen Pack steht in der Allowlist die **Adresse** der JAR, nicht die
JAR selbst. Die Mods liegen also nicht als Dateien im Repo - der offizielle
Launcher liefert sie aus seinem Mod-Cache. Der Client laedt **keine** Datei -
nicht die Mods des Packs, nicht die eigenen Mods des Administrators und nicht
die des Spielers. Er vergleicht nur, was im Spiel liegt, mit dieser Liste.
Die einzige Datei, die er je holt, ist er selbst (siehe ``merge_self_update``).

Die JARs der eigenen Mods des Administrators gehoeren in die ``.noriskpack``,
nicht in dieses Repo. Unter ``secure-client/files`` landen nur die Dateien, die
es nirgends anders gibt: Resource Packs und Shader aus einer installierten
Instanz.

Damit ist das ModPack die einzige Quelle der Wahrheit fuer die Pruefung: was
nicht in der Allowlist steht oder nicht zum Eintrag passt, meldet der Client
dem Spieler - und der Spieler aendert es selbst. Auf dem Server gilt dieselbe
Liste.

Optionen:

    --output DIR        Zielordner des ModPacks (Standard: secure-client)
    --no-copy           die JARs nicht kopieren, nur die Allowlist schreiben
    --resourcepacks D   der Resource-Pack-Ordner der Instanz
    --shaders D         der Shader-Ordner der Instanz
    --noriskpack F      die .noriskpack des Administrators - sie belegt, welche Mod
                        aus dem Mods-Ordner der Instanz der Launcher liefert
    --blocked K[,K]     zusaetzliche Keywords fuer die Blockliste
    --print-modules     nur die gefundenen Mods ausgeben, nichts schreiben

    --pack ID           offizielles NoRisk-Pack (Standard: norisk-prod)
    --minecraft V       Minecraft-Version des Packs (Standard: 26.3)
    --loader L          fabric, forge oder vanilla (Standard: fabric)
    --configs URL       Basis-URL der offiziellen NoRisk-Configs
    --cache DIR         Ordner fuer die geladenen JARs
    --no-download       nur die Download-URLs aufloesen, nichts laden
"""

from __future__ import annotations

import argparse
import base64
import hashlib
import json
import re
import shutil
import sys
import time
import urllib.error
import urllib.request
import zipfile
from pathlib import Path

DEFAULT_BLOCKED = [
    "wurst",
    "liquidbounce",
    "meteorclient",
    "inertia",
    "bleach",
    "freya",
    "flarial",
    "arisada",
    "toxicity",
]

# Die offiziellen Configs des NoRisk Clients. Aus ihnen kommen die Packs und die
# Maven-Repositories, aus denen der Launcher seine Mods laedt.
DEFAULT_CONFIGS_URL = "https://raw.githubusercontent.com/NoRiskClient/nrc-configs/main"

# Der Maven-Proxy von Modrinth. Der Launcher benutzt genau diese Adresse.
MODRINTH_MAVEN_URL = "https://api.modrinth.com/maven"

# Basis der rohen Dateien auf GitHub. Wenn sie nicht erreichbar ist, geht das
# Skript ueber die GitHub-API.
RAW_PREFIX = "https://raw.githubusercontent.com/"

USER_AGENT = "SecureClientAdditions-allowlist/1.0 (+https://github.com/LeoGoettlinger/Secure-Client)"

# Die Mod, die sich selbst aktualisiert. Ihr Eintrag in der Allowlist braucht
# die Adresse des Releases - ohne Adresse kann der Client die Datei nicht
# holen und sich nicht aktualisieren.
SELF_MOD_ID = "secureclientadditions"

# Die Besitzer der Dateien in der Allowlist.
#
# Das Feld dokumentiert nur die **Herkunft** einer Datei. Die Pruefung liest
# es nicht: jede Datei wird gegen die Allowlist verglichen, egal wo sie liegt
# und wer sie hingelegt hat. Der Client aendert keine Datei - er installiert
# nichts, stellt nichts wieder her und sperrt nichts. Was nicht passt, meldet
# er dem Spieler.
#
# "modpack" heisst: die Datei steht als Artefakt im ModPack-Repo (unter
# ``files/``) - zum Beispiel ein Resource Pack oder ein Shader aus einer
# installierten Instanz. Der Client laedt sie trotzdem nicht; die Datei liegt
# im Repo, damit die erlaubte Datei als solche dokumentiert ist.
#
# "launcher" heisst: der offizielle NoRisk-Launcher liefert die Datei - die
# Mods des offiziellen Packs aus seinem Mod-Cache oder die eigenen Mods des
# Administrators aus der ``.noriskpack``. Ihre JAR gehoert nicht ins Repo.
#
# "player" heisst: der Spieler hat die Datei selbst hingelegt (von Hand oder
# ueber einen Mod-Installer). Sie wird wie jede andere Datei geprueft.
OWNER_MODPACK = "modpack"
OWNER_LAUNCHER = "launcher"
OWNER_PLAYER = "player"

# Alle Besitzer, die die Allowlist kennen darf. Ein unbekannter Besitzer waere
# ein Tippfehler, der die Herkunftsangabe still verlieren wuerde - die
# Pruefung bliebe richtig, aber ein Mensch koennte die Liste nicht mehr lesen.
# ``check_prompt.py`` prueft diese Werte.
KNOWN_OWNERS = (OWNER_MODPACK, OWNER_LAUNCHER, OWNER_PLAYER)

# Die Mods, die nicht aus dem offiziellen Pack kommen: die Mod selbst und die
# beiden Nightly-Packs (nrc-mini, nrc-standalone). Der Generator kennt nur das
# Pack - ohne diesen Schritt wuerde ein Lauf die Eintraege wieder entfernen.
SELE_IDS = {
    "secureclientadditions",
    "nrc-mini",
    "nrc-standalone",
}

# Die Herkunft, die diese Eintraege bekommen. Die beiden Nightly-Packs liefert
# der offizielle Launcher aus seinem Mod-Cache. Die Mod selbst gehoert dem
# ModPack - sie ist die einzige Datei, die der Client je laedt (Selbst-Update).
SELE_OWNER = {
    "secureclientadditions": OWNER_MODPACK,
    "nrc-mini": OWNER_LAUNCHER,
    "nrc-standalone": OWNER_LAUNCHER,
}


def ist_offizieller_eintrag(eintrag: dict) -> bool:
    """Ob der Eintrag zu einem Mod des offiziellen Packs gehoert.

    Die Mods des offiziellen Packs nennen ihre **Adresse**: der offizielle
    Launcher liefert sie von dort. Sie stehen ohne festgenagelten Hash in der
    Allowlist, weil der Launcher fuer jede Minecraft-Version und jeden Loader
    eine andere Baustufe liefert - ein Hash aus einem Build wuerde bei jedem
    anderen Spieler eine Meldung erzeugen, obwohl niemand etwas ausgetauscht
    hat.

    Die eigenen Mods des Administrators haben **keine** Adresse: sie kommen aus
    der .noriskpack des Administrators und stehen mit dem SHA-256 und der
    Version ihrer JAR festgenagelt in der Allowlist.

    Der Unterschied entscheidet, welcher Eintrag beim Zusammenfuehren ueberlebt:
    die Mods des offiziellen Packs bleiben, die eigenen Mods des Administrators
    kommen aus der Instanz.

    **Ein Eintrag ohne `owner`** kommt aus einer Allowlist, die es vor dem
    Besitzer-Feld gab. Er wird an der **Adresse** erkannt: eine Datei mit
    Adresse, aber ohne festgenagelten Hash, ist eine Mod des offiziellen Packs.
    Ohne diese Regel wuerde ein Lauf gegen die Instanz alle Mods des
    offiziellen Packs verlieren - die Spieler wuerden ihre Mods als Verletzung
    gemeldet bekommen.
    """

    besitzer = eintrag.get("owner")

    if besitzer is not None and besitzer != OWNER_LAUNCHER:
        return False

    if besitzer == OWNER_LAUNCHER:
        # Eine Adresse haben nur die Mods, die der offizielle Launcher liefert.
        # Sie sind festgenagelt oder nicht - das aendert nichts daran, dass sie
        # von ihm kommen und nicht aus der Instanz.
        return bool(eintrag.get("url"))

    # Kein Besitzer angegeben: die Adresse entscheidet. Eine festgenagelte Datei
    # (mit Hash) gehoert dem ModPack - sie kommt aus der .noriskpack.
    return bool(eintrag.get("url")) and not eintrag.get("sha256")


def merge_instanz_mods(instanz_mods: list[dict], previous: list[dict],
                      pack_mods: list[dict] | None = None) -> list[dict]:
    """Fuehrt die Mods der Instanz mit den Mods des offiziellen Packs zusammen.

    Die Mods des offiziellen Packs liegen nicht in der Instanz - der offizielle
    Launcher haelt sie in seinem Mod-Cache. Ohne sie waere die Allowlist nach
    einem Lauf gegen eine Instanz unvollstaendig: die Spieler wuerden ihre
    Mods als Verletzung gemeldet bekommen.

    Die Mods des offiziellen Packs kommen aus der bisherigen Allowlist - sie
    stehen dort mit ihrer Adresse und ihrem Dateinamen. Fehlen sie dort (eine
    neue Allowlist), kommen sie aus dem offiziellen Pack.

    Eine Mod, die in beiden steht, gewinnt der Eintrag des offiziellen Packs:
    die Mod des Launchers ist nicht festgenagelt, weil der Launcher sie in
    einer anderen Baustufe ausliefert. Ein Eintrag aus der Instanz wuerde den
    Hash der JAR des Administrators festnageln - das wuerde bei jedem Spieler
    mit einer anderen Baustufe eine Meldung erzeugen.
    """

    offiziell = [dict(eintrag) for eintrag in previous if ist_offizieller_eintrag(eintrag)]

    if not offiziell and pack_mods:
        offiziell = [dict(eintrag) for eintrag in pack_mods]
        print(f"  {len(offiziell)} Mods des offiziellen Packs aus dem Pack geholt",
              file=sys.stderr)

    # Der Besitzer wird festgeschrieben: der offizielle Launcher liefert diese
    # Mods. Die Herkunft steht damit in der Liste, auch wenn die bisherige
    # Allowlist sie nicht genannt hat. Die Pruefung liest das Feld nicht - es
    # dokumentiert nur, woher die Datei kommt.
    for eintrag in offiziell:
        if eintrag.get("owner") != OWNER_LAUNCHER:
            eintrag["owner"] = OWNER_LAUNCHER

    ids = {eintrag.get("id") for eintrag in offiziell}
    eigene = [eintrag for eintrag in instanz_mods if eintrag.get("id") not in ids]

    for eintrag in eigene:
        if eintrag.get("id") not in ids:
            print(f"  eigene Mod: {eintrag.get('id')}", file=sys.stderr)

    return offiziell + eigene


def keep_extra_mods(mods: list[dict], previous: list[dict]) -> list[dict]:
    """Haelt die Mods, die nicht aus dem Pack stammen, in der Allowlist.

    Ohne diesen Schritt wuerde jeder Generator-Lauf die Eintraege fuer die Mod
    selbst und fuer die Nightly-Packs entfernen: das offizielle Produktionspack
    kennt sie nicht. Die Eintraege kommen unveraendert aus der bisherigen
    Allowlist - insbesondere behalten sie ihre Adresse und ihren Hash.

    Die **Herkunft** wird dabei festgeschrieben: die beiden Nightly-Packs
    (`nrc-mini`, `nrc-standalone`) liefert der offizielle Launcher aus seinem
    Mod-Cache. Die Mod selbst gehoert dem ModPack. Das Feld dokumentiert nur
    die Herkunft - die Pruefung liest es nicht.
    """

    bekannt = {item.get("id") for item in mods}
    extra = [dict(item) for item in previous
             if item.get("id") in SELE_IDS and item.get("id") not in bekannt]

    for item in extra:
        print(f"  uebernommen (nicht im Pack): {item.get('id')}", file=sys.stderr)

    # Reihenfolge: die bisherige Reihenfolge bleibt erhalten, damit die Diffs klein
    # bleiben. Ein Eintrag, der schon dastand, behaelt seinen Platz.
    nach_id = {item.get("id"): item for item in mods}
    offen = {item.get("id"): item for item in extra}
    ergebnis: list[dict] = []
    gesetzt: set[str] = set()

    for item in previous:
        alt = item.get("id")

        if alt in gesetzt:
            continue

        if alt in offen:
            ergebnis.append(offen[alt])
        elif alt in nach_id:
            ergebnis.append(nach_id[alt])
        else:
            continue

        gesetzt.add(alt)

    ergebnis += [item for item in mods if item.get("id") not in gesetzt]
    ergebnis += [item for mid, item in offen.items() if mid not in gesetzt]

    # Die Herkunft wird festgeschrieben - auch fuer die Eintraege, die schon
    # dastanden. Eine Allowlist ohne Besitzerangabe ist aelter als das Feld;
    # die beiden Nightly-Mods wuerden sonst als Dateien des ModPacks
    # dokumentiert, obwohl der Launcher sie liefert.
    for item in ergebnis:
        soll = SELE_OWNER.get(item.get("id"))

        if soll and item.get("owner") != soll:
            item["owner"] = soll

    return ergebnis


def sha256_of(path: Path) -> str:
    digest = hashlib.sha256()

    with path.open("rb") as handle:
        for block in iter(lambda: handle.read(1 << 16), b""):
            digest.update(block)

    return digest.hexdigest()


def read_mod_metadata(jar: Path) -> dict | None:
    """Liest die Metadaten einer Mod aus dem ``fabric.mod.json`` des JARs."""

    try:
        with zipfile.ZipFile(jar) as archive:
            if "fabric.mod.json" not in archive.namelist():
                return None

            with archive.open("fabric.mod.json") as handle:
                return json.loads(handle.read().decode("utf-8"))
    except (OSError, zipfile.BadZipFile, ValueError):
        return None


def fetch_bytes(url: str, timeout: int = 120) -> bytes:
    """Laedt eine Datei herunter und bricht bei einem Fehler ab."""

    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})

    with urllib.request.urlopen(request, timeout=timeout) as response:
        return response.read()


def api_fallback(url: str) -> dict | None:
    """Holt eine Datei ueber die GitHub-API.

    Manche Netze erreichen ``raw.githubusercontent.com`` nicht, aber die API schon."""

    if not url.startswith(RAW_PREFIX):
        return None

    path = url[len(RAW_PREFIX):]
    owner, _, rest = path.partition("/")
    repository, _, rest = rest.partition("/")
    branch, _, file = rest.partition("/")

    if not owner or not repository or not branch or not file:
        return None

    api_url = (f"https://api.github.com/repos/{owner}/{repository}/contents/{file}"
               f"?ref={branch}")

    try:
        payload = json.loads(fetch_bytes(api_url).decode("utf-8"))
        content = payload.get("content")

        if not content:
            return None

        return json.loads(base64.b64decode(content).decode("utf-8"))
    except (urllib.error.URLError, OSError, ValueError, KeyError):
        return None


def fetch_json(url: str) -> dict:
    """Laedt eine json-Datei herunter."""

    try:
        return json.loads(fetch_bytes(url).decode("utf-8"))
    except (urllib.error.URLError, OSError, ValueError) as error:
        fallback = api_fallback(url)

        if fallback is not None:
            print(f"  (ueber die GitHub-API geladen: {url})", file=sys.stderr)
            return fallback

        raise SystemExit(f"Konnte {url} nicht laden: {error}") from error


def download(url: str, destination: Path, retries: int = 3) -> Path | None:
    """Laedt eine Datei herunter und legt sie unter ``destination`` ab.

    Gibt ``None`` zurueck, wenn die Datei nicht erreichbar ist. Ein einzelner
    nicht erreichbarer Host darf die ganze Allowlist nicht verhindern - der
    Eintrag bekommt dann nur die Adresse und keinen Hash."""

    destination.parent.mkdir(parents=True, exist_ok=True)
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    error: Exception | None = None

    for attempt in range(retries):
        try:
            with urllib.request.urlopen(request, timeout=300) as response:
                data = response.read()

            destination.write_bytes(data)
            return destination
        except (urllib.error.URLError, OSError) as problem:
            error = problem
            time.sleep(2 * (attempt + 1))

    print(f"  nicht erreichbar (ohne Hash in der Allowlist): {url} ({error})",
          file=sys.stderr)

    return None


def maven_url(repository: str, group_id: str, artifact_id: str, version: str, filename: str) -> str:
    """Baut die Maven-Adresse einer Datei - so wie es der Launcher macht."""

    group_path = group_id.replace(".", "/")

    return f"{repository.rstrip('/')}/{group_path}/{artifact_id}/{version}/{filename}"


def load_pack(configs_url: str, pack_id: str) -> tuple[dict[str, dict], dict[str, str]]:
    """Laedt ein Pack, alle Elternpacks und die Maven-Repositories."""

    repositories = fetch_json(f"{configs_url.rstrip('/')}/repositories.json")
    packs: dict[str, dict] = {}

    def load(current: str) -> dict:
        if current in packs:
            return packs[current]

        try:
            data = fetch_json(f"{configs_url.rstrip('/')}/packs/{current}.json")
        except SystemExit as error:
            raise SystemExit(f"Das Pack '{current}' gibt es nicht: {error}") from error

        packs[current] = data

        for parent in data.get("inheritsFrom") or []:
            load(parent)

        return data

    load(pack_id)

    return packs, repositories


def mods_excluded_by(packs: dict[str, dict], pack_id: str,
                     visited: frozenset[str] = frozenset()) -> set[str]:
    """Die Mod-IDs, die ein Pack ueber seinen ganzen Vererbungsbaum ausschliesst.

    Ein Ausschluss in einem Elternpack gilt fuer den ganzen Baum: auch eine
    Mod, die ein Geschwisterpack mitbringt, ist ausgeschlossen. Deshalb werden
    die Ausschluesse erst am Ende angewendet.

    ``visited`` ist der Vererbungspfad: ein Pack, das schon auf dem Pfad
    steht, wird nicht noch einmal gegangen - der Baum bleibt endlich, auch
    wenn ein Pack von sich selbst erbt.
    """
    if pack_id in visited:
        return set()

    visited = visited | {pack_id}
    pack = packs.get(pack_id) or {}
    excluded = set(pack.get("excludeMods") or [])

    for parent_id in pack.get("inheritsFrom") or []:
        excluded.update(mods_excluded_by(packs, parent_id, visited))

    return excluded


def resolve_pack_mods(packs: dict[str, dict], pack_id: str) -> list[dict]:
    """Mods eines Packs inklusive Vererbung und Ausschluessen.

    Die Reihenfolge ist wie im offiziellen Launcher: die Elternpacks kommen zuerst,
    spaetere Eltern ueberschreiben fruehere, die Mods des Packs selbst ueberschreiben
    die geerbten, und erst danach werden die ausgeschlossenen Mods entfernt."""

    def resolve(current: str, visited: frozenset[str]) -> dict[str, dict]:
        if current in visited:
            raise SystemExit(f"Das Pack '{current}' erbt von sich selbst")

        visited = visited | {current}
        base = packs[current]
        resolved: dict[str, dict] = {}

        # Die Ausschluesse der Elternpacks gelten auch fuer die Mods der
        # Geschwister: ein Pack, das eine Mod ausschliesst, schliesst sie aus
        # dem ganzen Baum aus. Deshalb gelten sie erst am Ende.
        excluded: set[str] = set()

        for parent_id in base.get("inheritsFrom") or []:
            resolved.update(resolve(parent_id, visited))
            excluded.update(mods_excluded_by(packs, parent_id, visited))

        for mod in base.get("mods") or []:
            resolved[mod["id"]] = mod

        excluded.update(base.get("excludeMods") or [])

        for excluded_mod in excluded:
            resolved.pop(excluded_mod, None)

        return resolved

    return list(resolve(pack_id, frozenset()).values())


def resolve_download(source: dict, target: dict, repositories: dict[str, str]) -> tuple[str, str] | None:
    """Die Download-Adresse und der Dateiname einer Mod.

    Liefert ``None``, wenn sich die Quelle nicht auflösen lässt."""

    kind = source.get("type")
    identifier = target.get("identifier", "")

    if kind == "url":
        filename = target.get("filename")

        if not filename:
            return None

        return identifier, filename

    if kind == "maven":
        repository = repositories.get(source.get("repositoryRef", ""))

        if not repository:
            return None

        artifact_id = source.get("artifactId", "")
        filename = target.get("filename") or f"{artifact_id}-{identifier}.jar"

        return maven_url(repository, source.get("groupId", ""), artifact_id, identifier, filename), filename

    if kind == "modrinth":
        slug = source.get("projectSlug", "")
        filename = target.get("filename") or f"{slug}-{identifier}.jar"

        return maven_url(MODRINTH_MAVEN_URL, "maven.modrinth", slug, identifier, filename), filename

    return None


def entry_for(jar: Path, filename: str, fallback_id: str, url: str | None = None,
              owner: str = OWNER_MODPACK) -> dict:
    """Baut den Allowlist-Eintrag einer Mod aus ihrem JAR.

    Ist eine Adresse bekannt, steht sie im Eintrag und die JAR wird nicht im
    ModPack abgelegt: der offizielle Launcher liefert die Mod von dieser
    Adresse. Der Client laedt keine Datei - auch diese nicht. Er vergleicht
    nur, was im Spiel liegt.

    Die Version kommt **ausschliesslich** aus dem ``fabric.mod.json`` des JARs.
    Der Client vergleicht sie mit der Version der installierten Mod - eine
    Build-ID aus dem offiziellen Pack (``bAZQdGpg``) steht dort nicht und wuerde
    als Verletzung gelten. Darum wird hier nichts eingesetzt, was nicht im JAR
    steht.

    ``owner`` dokumentiert nur die Herkunft der Datei (siehe die Konstanten
    oben). Die Pruefung liest das Feld nicht."""

    metadata = read_mod_metadata(jar) or {}
    fabric_id = str(metadata.get("id") or "").strip()
    name = str(metadata.get("name") or metadata.get("id") or fallback_id).strip()
    version = str(metadata.get("version") or "").strip()

    if version and not looks_like_a_version(version):
        print(f"  Warnung: die Version {version!r} der Mod {fallback_id} ist keine "
              f"gewoehnliche Versionsangabe - bitte pruefen", file=sys.stderr)

    entry = {
        "id": fallback_id,
        "name": name,
        "version": version,
        "sha256": sha256_of(jar),
        "target": filename,
        "owner": owner,
    }

    # Die Version stammt aus dem fabric.mod.json des JARs. Das wird vermerkt,
    # damit der Checker sieht, dass sie nicht aus dem offiziellen Pack
    # uebernommen wurde - dort steht eine Build-ID, die der Client nicht kennt.
    if version:
        entry["versionFromJar"] = True

    # Die Pack-ID und die Fabric-Mod-ID koennen verschieden sein - die Pack nennt
    # die Voice-Chat-Mod "simple-voice-chat", die Mod selbst "voicechat".
    if fabric_id and fabric_id != fallback_id:
        entry["modId"] = fabric_id

    if url:
        entry["url"] = url
    elif owner == OWNER_MODPACK:
        entry["file"] = f"files/mods/{filename}"
    elif owner == OWNER_LAUNCHER:
        # Eine Mod des offiziellen Packs ohne Adresse ist unvollstaendig
        # dokumentiert: die Adresse steht im offiziellen Pack und gehoert in
        # den Eintrag. Ohne sie kann ein Mensch nicht sehen, woher der
        # Launcher die Mod bekommt.
        print(f"Warnung: {fallback_id} hat keine Adresse - woher der Launcher "
              f"sie bekommt, steht nicht im Eintrag", file=sys.stderr)

    return entry


def looks_like_a_version(value: str) -> bool:
    """Ob eine Angabe wie eine Version aussieht.

    Die Version einer Mod steht in ``fabric.mod.json`` und sieht aus wie
    ``0.6.0+mc1.21.8`` oder ``26.4.4986007``. Eine Build-ID aus dem offiziellen
    Pack (``bAZQdGpg``) sieht anders aus."""

    return bool(re.match(r"^\d", value))


def entry_without_jar(item: dict) -> dict:
    """Baut den Allowlist-Eintrag einer Mod, ohne dass die JAR vorliegt.

    Ohne JAR sind weder die Fabric-Mod-ID noch der Hash bekannt. Deshalb
    bleiben Version und Hash leer - eine falsche Version wuerde beim Client
    als Abweichung gelten und die Mod als Verletzung melden.

    Der Eintrag erlaubt die Mod dann nur nach dem Namen (und nach der Datei,
    wenn ``target`` sie nennt). Das ist bei den Mods des offiziellen Packs
    gewollt: der Launcher liefert fuer jede Version eine andere Baustufe.
    Sobald die JAR vorliegt, kann der Hash festgenagelt werden.

    Der Besitzer ist ``launcher``: die Mods des offiziellen Packs liefert der
    offizielle Launcher aus seinem eigenen Mod-Cache."""

    print(f"  Warnung: {item['id']} hat keinen SHA-256 in der Allowlist - "
          f"der Eintrag prueft nur den Namen, bis die JAR vorliegt.",
          file=sys.stderr)

    return {
        "id": item["id"],
        "name": item["name"],
        "version": "",
        "url": item["url"],
        "target": item["filename"],
        "owner": OWNER_LAUNCHER,
    }


def merge_self_update(mods: list[dict], previous: list[dict]) -> list[dict]:
    """Sorgt dafuer, dass die Mod selbst ihre Release-Adresse behaelt.

    Die Mod aktualisiert sich aus dem ModPack-Repo. Dafuer muss ihr Eintrag
    die Adresse des Releases nennen - der Generator allein kennt sie nicht,
    weil er nur die lokale Instanz sieht. Der Eintrag aus der bisherigen
    Allowlist wird deshalb uebernommen.

    Fehlt er, wird die Adresse aus dem Release geholt. Ohne sie kann sich der
    Client nicht aktualisieren, deshalb wird darauf hingewiesen.
    """

    entry = next((item for item in previous if item.get("id") == SELF_MOD_ID), None)

    installed = next((item for item in mods if item.get("id") == SELF_MOD_ID), None)

    if entry is None and installed is None:
        return mods

    # Das Release ist die Quelle der Wahrheit: es nennt die aktuelle Version,
    # die Adresse und den Hash. Ein alter Eintrag aus der bisherigen Allowlist
    # darf nicht uebernommen werden - sonst zeigte die Allowlist weiterhin eine
    # alte Version, und der Client wuerde sich auf eine alte JAR aktualisieren
    # oder gar nicht.
    release = fetch_latest_release()

    if release is None:
        if entry is None:
            print(f"Warnung: der Eintrag fuer '{SELF_MOD_ID}' fehlt in der bisherigen "
                  f"Allowlist und das Release war nicht erreichbar. Die Mod kann sich "
                  f"nicht selbst aktualisieren, bis der Eintrag mit einer Adresse "
                  f"ergaenzt wird.", file=sys.stderr)

            return mods

        # Das Release war nicht erreichbar. Der alte Eintrag wird behalten, aber
        # es wird deutlich gesagt, dass er nicht geprueft werden konnte.
        print(f"Warnung: das Release war nicht erreichbar. Der Eintrag fuer "
              f"'{SELF_MOD_ID}' bleibt unveraendert - Version und Hash sind "
              f"dann nicht auf dem neuesten Stand.", file=sys.stderr)

        merged = dict(entry)
        merged["versionFromJar"] = True

        result = [merged]
        result += [item for item in mods if item.get("id") != SELF_MOD_ID]

        return result

    merged = dict(entry) if entry else {}
    merged["id"] = SELF_MOD_ID
    merged["name"] = (entry or {}).get("name") or (installed or {}).get("name") \
        or "Secure Client Additions"
    merged["url"] = release["url"]
    merged["sha256"] = release["sha256"]
    merged["version"] = release["version"]
    merged["versionFromJar"] = True

    # Die Mod selbst gehoert dem ModPack. Sie ist die einzige Datei, die der
    # Client laedt: er aktualisiert sich selbst aus dem Release. Ein Launcher,
    # der sie liefert, ist nicht beteiligt.
    merged["owner"] = OWNER_MODPACK

    # Der Name der Datei im Spiel folgt der Version. Ein alter Name wuerde die
    # neue Version unter dem Namen der alten speichern - dann laege sie als
    # zweite Kopie im mods-Ordner.
    merged["target"] = release["url"].rsplit("/", 1)[-1]

    result = [merged]
    result += [item for item in mods if item.get("id") != SELF_MOD_ID]

    return result


def fetch_latest_release() -> dict | None:
    """Holt die Adresse und den Hash des letzten Releases der Mod.

    Die GitHub-API liefert beides. Der Hash wird nicht berechnet, sondern
    gelesen - so ist er genau der, den der Client spaeter vergleicht.
    """

    repository = "LeoGoettlinger/Secure-Client"

    try:
        request = urllib.request.Request(
            f"https://api.github.com/repos/{repository}/releases/latest",
            headers={"User-Agent": USER_AGENT},
        )

        with urllib.request.urlopen(request, timeout=30) as response:
            payload = json.loads(response.read().decode("utf-8"))
    except (urllib.error.URLError, OSError, ValueError) as error:
        print(f"Das Release konnte nicht geladen werden: {error}", file=sys.stderr)
        return None

    tag = payload.get("tag_name") or ""
    version = tag.removeprefix("v")

    for asset in payload.get("assets") or []:
        name = asset.get("name") or ""

        if not name.endswith(".jar"):
            continue

        digest = asset.get("digest") or ""
        sha256 = digest.removeprefix("sha256:")

        if not sha256:
            continue

        return {
            "version": version,
            "url": asset.get("browser_download_url"),
            "sha256": sha256,
        }

    print("Das Release hat keine JAR-Datei.", file=sys.stderr)
    return None


def read_noriskpack(pfad: Path) -> set[str]:
    """Liest die Mod-Dateinamen aus der ``.noriskpack`` des Administrators.

    Die ``.noriskpack`` ist ein ZIP. Sie enthaelt ``profile.json`` und die Dateien
    unter ``overrides/`` - relativ zum Instanzordner. Die Mods des Administrators
    landen damit unter ``overrides/mods/``.

    **Nur diese Dateien belegen, dass eine Mod aus dem Mods-Ordner die eigene
    Mod des Administrators ist.** Der Pfad allein kann es nicht: im Mods-Ordner
    der Instanz liegen auch die Mods, die ein Spieler von Hand abgelegt hat.
    Der Eintrag dokumentiert die Herkunft - ``launcher`` fuer die Mods aus
    diesem Archiv, ``player`` fuer alles andere. Die Pruefung liest das Feld
    nicht; es steht da, damit ein Mensch die Liste lesen kann.
    """

    dateien: set[str] = set()

    try:
        with zipfile.ZipFile(pfad) as archiv:
            for name in archiv.namelist():
                if not name.startswith("overrides/mods/"):
                    continue

                dateien.add(Path(name).name)
    except (OSError, zipfile.BadZipFile) as error:
        print(f"Warnung: die .noriskpack {pfad} kann nicht gelesen werden: {error}",
              file=sys.stderr)
        return set()

    return dateien


def scan_mods(folder: Path, launcher_mods: set[str] | None = None) -> list[dict]:
    """Liest alle Mods aus einem Ordner.

    ``launcher_mods`` sind die Dateinamen, die die ``.noriskpack`` als eigene
    Mods des Administrators nennt. Fuer diese wird ``launcher`` als Besitzer
    eingetragen, fuer alle anderen ``player`` - der Pfad allein kann die
    beiden nicht unterscheiden. Das Feld dokumentiert nur die Herkunft; die
    Pruefung vergleicht jede Datei gleich.
    """

    entries: list[dict] = []

    if not folder.is_dir():
        print(f"Warnung: {folder} existiert nicht", file=sys.stderr)
        return entries

    for jar in sorted(folder.glob("*.jar")):
        if jar.name.endswith((".jar.disabled", "-sources.jar", "-dev.jar")):
            continue

        metadata = read_mod_metadata(jar)

        if not metadata:
            print(f"  uebersprungen (kein fabric.mod.json): {jar.name}")
            continue

        mod_id = str(metadata.get("id") or "").strip()
        name = str(metadata.get("name") or mod_id).strip()
        version = str(metadata.get("version") or "").strip()

        if not mod_id:
            print(f"  uebersprungen (keine ID): {jar.name}")
            continue

        entries.append(
            {
                "id": mod_id,
                "name": name,
                "version": version,
                "sha256": sha256_of(jar),
                "target": jar.name,
                # Die Herkunft folgt dem Beleg. Die `.noriskpack` nennt die
                # eigenen Mods des Administrators - fuer sie steht ``launcher``
                # im Eintrag. Eine Mod, die nicht im Archiv steht, bekommt
                # ``player``: im Mods-Ordner der Instanz liegen auch die Mods,
                # die ein Spieler von Hand abgelegt hat, und der Pfad kann die
                # beiden nicht unterscheiden. Geprueft wird jede Datei gleich -
                # nach dem Namen und, weil der Eintrag Hash und Version nennt,
                # auch nach ihnen. Eine ausgetauschte Datei faellt damit auf.
                "owner": OWNER_LAUNCHER if jar.name in (launcher_mods or ()) else OWNER_PLAYER,
                # Die Version stammt aus dem fabric.mod.json des JARs. Das wird
                # vermerkt, damit der Checker sieht, dass sie nicht aus dem
                # offiziellen Pack uebernommen wurde.
                **({"versionFromJar": True} if version else {}),
            }
        )

        print(f"  {mod_id:38} {version:18} {jar.name}")

    return entries


def scan_folder(folder: Path | None, kind: str) -> list[dict]:
    """Liest Resource Packs oder Shaderpack-Ordner."""

    entries: list[dict] = []

    if not folder or not folder.is_dir():
        return entries

    for item in sorted(folder.iterdir()):
        if not item.is_file() or item.suffix.lower() not in (".zip", ".jar"):
            continue

        entries.append(
            {
                "name": item.name,
                "sha256": sha256_of(item),
                "file": f"files/{kind}/{item.name}",
                "target": item.name,
                # Resource Packs und Shader gibt es nur in einer installierten
                # Instanz - sie werden als Dateien des ModPacks abgelegt. Der
                # Client laedt sie nicht nach; die Datei im Repo dokumentiert
                # die erlaubte Datei.
                "owner": OWNER_MODPACK,
            }
        )

        print(f"  {kind}: {item.name}")

    return entries


def resolve_pack(args: argparse.Namespace) -> list[dict]:
    """Ermittelt fuer jede Mod des offiziellen Packs die Download-Adresse."""

    packs, repositories = load_pack(args.configs, args.pack)
    resolved = resolve_pack_mods(packs, args.pack)
    downloads: list[dict] = []

    for mod in resolved:
        mod_id = mod.get("id", "")
        compatibility = mod.get("compatibility") or {}
        target = (compatibility.get(args.minecraft) or {}).get(args.loader)

        if target is None:
            print(f"  uebersprungen (kein Build fuer {args.minecraft}/{args.loader}): {mod_id}")
            continue

        source = target.get("source") or mod.get("source") or {}
        download_info = resolve_download(source, target, repositories)

        if download_info is None:
            print(f"  uebersprungen (keine Quelle): {mod_id}")
            continue

        url, filename = download_info
        print(f"  {mod_id:38} {url}")
        downloads.append({
            "id": mod_id,
            "name": mod.get("displayName") or mod_id,
            "version": target.get("identifier", ""),
            "url": url,
            "filename": filename,
        })

    return downloads


def scan_pack(args: argparse.Namespace) -> tuple[list[dict], dict[str, Path]]:
    """Laedt die Mods des offiziellen Packs und baut die Allowlist-Eintraege."""

    downloads = resolve_pack(args)
    entries: list[dict] = []
    sources: dict[str, Path] = {}

    for item in downloads:
        filename = item["filename"]
        jar = args.cache / filename

        if not jar.is_file():
            if args.no_download:
                print(f"  {item['id']:38} (ohne JAR - nur die Adresse)", file=sys.stderr)
                entries.append(entry_without_jar(item))
                continue

            if download(item["url"], jar) is None:
                # Die Datei war nicht erreichbar. Der Eintrag bekommt nur die
                # Adresse - ohne Hash prueft der Eintrag nur den Namen.
                entries.append(entry_without_jar(item))
                continue

        # Die Mods des offiziellen Packs liefert der offizielle Launcher aus
        # seinem Mod-Cache - als Besitzer steht das im Eintrag.
        entries.append(entry_for(jar, filename, item["id"], item["url"], OWNER_LAUNCHER))
        sources[filename] = jar

    return entries, sources


def copy_files(entries: list[dict], sources: dict[str, Path], files_root: Path, kind: str) -> None:
    """Kopiert die Dateien in den ModPack, damit der Client sie laden kann."""

    target = files_root / kind
    target.mkdir(parents=True, exist_ok=True)

    for entry in entries:
        if (entry.get("owner") or OWNER_MODPACK) != OWNER_MODPACK:
            # Abgelegt werden nur die Dateien des ModPacks - die Artefakte, die
            # es nur als Kopie im Repo gibt (Resource Packs und Shader aus
            # einer Instanz). Eine Datei des Launchers kommt aus seinem
            # Mod-Cache, eine Datei des Spielers aus seinem Mod-Installer -
            # beide gehoeren nicht ins Repo.
            continue

        source = sources.get(entry.get("target", ""))

        if source is None:
            continue

        shutil.copy2(source, target / entry["target"])


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("instance", type=Path, nargs="?", default=None,
                        help="Spielverzeichnis der NoRisk-Instanz (mit mods/, resourcepacks/, shaderpacks/)")
    parser.add_argument("--output", type=Path, default=Path("secure-client"),
                        help="Zielordner des ModPacks (Standard: secure-client)")
    parser.add_argument("--no-copy", action="store_true",
                        help="die JARs nicht in den ModPack kopieren")
    parser.add_argument("--resourcepacks", type=Path, default=None,
                        help="Resource-Pack-Ordner (Standard: <instance>/resourcepacks)")
    parser.add_argument("--shaders", type=Path, default=None,
                        help="Shader-Ordner (Standard: <instance>/shaderpacks)")
    parser.add_argument("--noriskpack", type=Path, default=None,
                        help="die .noriskpack des Administrators - sie belegt, welche Mod "
                             "aus dem Mods-Ordner der Instanz der Launcher liefert")
    parser.add_argument("--blocked", type=str, default=None,
                        help="zusaetzliche Keywords fuer die Blockliste, kommagetrennt")
    parser.add_argument("--print-modules", action="store_true",
                        help="nur ausgeben, nichts schreiben")
    parser.add_argument("--pack", type=str, default="norisk-prod",
                        help="offizielles NoRisk-Pack (Standard: norisk-prod)")
    parser.add_argument("--minecraft", type=str, default="26.3",
                        help="Minecraft-Version des Packs (Standard: 26.3)")
    parser.add_argument("--loader", type=str, default="fabric",
                        help="Loader des Packs: fabric, forge oder vanilla (Standard: fabric)")
    parser.add_argument("--configs", type=str, default=DEFAULT_CONFIGS_URL,
                        help="Basis-URL der offiziellen NoRisk-Configs")
    parser.add_argument("--cache", type=Path, default=Path(".cache/norisk-pack"),
                        help="Ordner fuer die geladenen JARs (Standard: .cache/norisk-pack)")
    parser.add_argument("--no-download", action="store_true",
                        help="nur die Download-URLs aufloesen, nichts laden")
    args = parser.parse_args()

    resource_packs: list[dict] = []
    shaders: list[dict] = []
    sources: dict[str, Path] = {}
    pack_sources: dict[str, Path] = {}
    shader_sources: dict[str, Path] = {}

    output = args.output
    files_root = output / "files"

    allowlist_path = output / "allowlist.json"

    # Die bisherige Allowlist wird vor dem Scan gelesen: sie weiss, welche Mods
    # des offiziellen Packs schon eingetragen sind. Ohne sie waere die Allowlist
    # nach einem Lauf gegen eine Instanz unvollstaendig.
    if allowlist_path.is_file():
        with allowlist_path.open(encoding="utf-8") as handle:
            allowlist = json.load(handle)
    else:
        allowlist = {}

    previous_mods = allowlist.get("mods") or []

    if args.instance:
        instance = args.instance.expanduser()
        mods_folder = instance / "mods"
        resource_packs_folder = args.resourcepacks or (instance / "resourcepacks")
        shaders_folder = args.shaders or (instance / "shaderpacks")

        # Die `.noriskpack` belegt, welche Mod aus dem Mods-Ordner der Instanz
        # die eigene Mod des Administrators ist. Ohne sie ist die Herkunft der
        # Mods nicht bewiesen - der Pfad kann die Mods des Administrators und
        # die Mods des Spielers nicht unterscheiden.
        launcher_mods: set[str] = set()

        if args.noriskpack:
            launcher_mods = read_noriskpack(args.noriskpack.expanduser())

            print(f".noriskpack gelesen: {len(launcher_mods)} Mods liefert der Launcher")
        else:
            print("Keine .noriskpack angegeben - die Mods des Mods-Ordners werden als "
                  "Spieler-Mods eingetragen. Mit --noriskpack belegt das Archiv, welche "
                  "Mod der Launcher liefert.", file=sys.stderr)

        print(f"Mods aus {mods_folder}:")
        instanz_mods = scan_mods(mods_folder, launcher_mods)

        for entry in instanz_mods:
            sources[entry["target"]] = mods_folder / entry["target"]

        print(f"Resource Packs aus {resource_packs_folder}:")
        resource_packs = scan_folder(resource_packs_folder, "resourcepacks")

        for entry in resource_packs:
            pack_sources[entry["target"]] = resource_packs_folder / entry["target"]

        print(f"Shader aus {shaders_folder}:")
        shaders = scan_folder(shaders_folder, "shaderpacks")

        for entry in shaders:
            shader_sources[entry["target"]] = shaders_folder / entry["target"]

        # Die Mods des offiziellen Packs gehoeren dem Launcher und liegen nicht in
        # der Instanz. Sie kommen aus der bisherigen Allowlist - oder, wenn die
        # Allowlist noch keine kennt, aus dem offiziellen Pack.
        pack_mods = None

        if not any(ist_offizieller_eintrag(eintrag) for eintrag in previous_mods):
            print("Die Allowlist kennt noch keine Mods des offiziellen Packs - "
                  "sie werden aus dem Pack geholt:")

            try:
                pack_mods = [entry_without_jar(item) for item in resolve_pack(args)]
            except SystemExit as error:
                raise SystemExit(
                    "Die Allowlist kennt noch keine Mods des offiziellen Packs und "
                    "das offizielle Pack war nicht erreichbar. Ohne diese Mods waere "
                    "die Allowlist unvollstaendig - die Spieler wuerden ihre Mods "
                    "als Verletzung gemeldet bekommen. Bitte den Lauf mit Netz "
                    "wiederholen: " + str(error)
                ) from error

        mods = merge_instanz_mods(instanz_mods, previous_mods, pack_mods)
    else:
        print(f"Mods aus dem offiziellen Pack '{args.pack}' "
              f"({args.minecraft}/{args.loader}):")
        mods, sources = scan_pack(args)

    if args.print_modules:
        print(json.dumps({"mods": mods}, indent=2, ensure_ascii=False))
        return 0

    if not mods:
        print("Keine Mods gefunden - es wird nichts geschrieben.")
        return 1

    allowlist.setdefault("_comment", [
        "Allowlist des Secure Client Additions.",
        "Erzeugt mit scripts/generate_allowlist.py.",
        "",
        "Jeder Eintrag erlaubt eine Mod, ein Resource Pack, einen Shader oder eine",
        "Injection. Geprueft wird jede Datei, die im Spiel liegt - egal, woher sie",
        "kommt. Der Client aendert keine Datei: er laedt nichts herunter (ausser",
        "sich selbst), benennt nichts um und loescht nichts. Was nicht zur Liste",
        "passt, meldet er dem Spieler, und der Spieler aendert es selbst.",
        "Auf einem Server entscheidet dieselbe Liste: ein Spieler, dessen Report",
        "nicht passt, wird entfernt (siehe 'kickOnNotAllowedMod').",
        "",
        "Feld 'optional': true heisst, dass die Datei fehlen darf. Ist sie da, muss",
        "sie zum Eintrag passen. Ohne 'optional' muss jede genannte Datei da sein.",
        "",
        "Feld 'owner' dokumentiert nur die Herkunft: 'modpack' (Vorgabe), 'launcher'",
        "(der offizielle NoRisk-Launcher liefert die Datei) oder 'player' (der Spieler",
        "hat sie selbst hingelegt). Die Pruefung liest das Feld nicht - es steht nur",
        "da, damit ein Mensch die Liste lesen kann.",
        "",
        "Die Listen der Shader und der Resource Packs sind Positivlisten: steht eine",
        "Datei nicht in der Liste, ist sie nicht erlaubt. Eine leere Liste heisst",
        "dort 'nichts ist erlaubt'. Das gilt nur, wenn die Allowlist wirklich",
        "gelesen wurde - ist das Repository nicht erreichbar, wird nichts geprueft.",
        "Die Liste der Mods bleibt die Ausnahme: eine leere Liste heisst dort",
        "'nichts wird geprueft'.",
        "",
        "Die Packs, die der Server schickt, werden nicht geprueft - sie gehoeren dem",
        "Server. Kopiert ein Spieler ein Server-Pack in den Resource-Pack-Ordner,",
        "ist es eine Datei wie jede andere und wird geprueft.",
    ])

    blocked = list(allowlist.get("blockedKeywords") or DEFAULT_BLOCKED)

    if args.blocked:
        for keyword in args.blocked.split(","):
            keyword = keyword.strip()

            if keyword and keyword not in blocked:
                blocked.append(keyword)

    allowlist["mods"] = merge_self_update(keep_extra_mods(mods, allowlist.get("mods") or []),
                                          allowlist.get("mods") or [])
    allowlist["resourcePacks"] = resource_packs
    allowlist["shaders"] = shaders
    allowlist.setdefault("agents", [])
    allowlist["blockedKeywords"] = blocked

    output.mkdir(parents=True, exist_ok=True)

    with allowlist_path.open("w", encoding="utf-8") as handle:
        json.dump(allowlist, handle, indent=2, ensure_ascii=False)
        handle.write("\n")

    print(f"\n{allowlist_path} geschrieben ({len(mods)} Mods)")

    if args.no_download:
        print("\nNur die URLs aufgeloest - es wurde nichts geladen. "
              "Die Allowlist enthaelt deshalb keine Hashes.")

    if args.instance and not args.no_copy:
        # Die JARs der Mods des Launchers und des Spielers werden nicht
        # abgelegt. Abgelegt werden nur die Dateien des ModPacks, die es
        # nirgends anders gibt: Resource Packs und Shader.
        copy_files(mods, sources, files_root, "mods")
        copy_files(resource_packs, pack_sources, files_root, "resourcepacks")
        copy_files(shaders, shader_sources, files_root, "shaderpacks")

        print(f"Dateien nach {files_root} kopiert")
    elif not args.instance:
        print(f"Die JARs bleiben im Cache {args.cache} - die Allowlist nennt ihre Adresse.")

    return 0


if __name__ == "__main__":
    sys.exit(main())
