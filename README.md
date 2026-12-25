# Secure Client Additions

Die **Secure Client Additions**-Mod ist die Erweiterung fuer den [NoRisk Client](https://github.com/NoRiskClient).
Sie ist eine reine Fabric-Mod fuer **Minecraft 26.3** und wird mit dem Gradle Wrapper (`./gradlew build`)
und ueber GitHub Actions gebaut.

> Wichtig: Die gesamte Konfiguration liegt **nicht** in diesem Repo, sondern im ModPack-Repo
> **[LeoGoettlinger/SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack)**.
> Dieses Repo enthaelt ausschliesslich die Mod.

## Funktionen

| Funktion | Beschreibung |
|---|---|
| **Allowlist-Pruefung** | Installierte Mods, Resource Packs, Shader und Injections werden gegen die Allowlist des ModPack-Repos geprueft - nach **Name**, **SHA-256** und **Version**. |
| **Reset & Neustart** | Alles was nicht erlaubt ist, wird **gesperrt** (umbenannt, nicht geloescht), erlaubte Dateien werden aus dem ModPack-Repo nachgeladen und das Spiel wird neu gestartet. |
| **Injections** | Java-Agents (`-javaagent`, `-agentpath`, `-agentlib`) werden erkannt und geprueft. |
| **Erzwungene Config-Dateien** | Config-Dateien aus dem ModPack-Repo werden in das Spielverzeichnis geschrieben und überschreiben lokale Änderungen. |
| **NoRisk-Funktionen deaktivieren** | Eine Datei im ModPack-Repo legt fest, welche NoRisk-Funktionen deaktiviert werden. |
| **"Server Spielen"-Button** | Der Mehrspieler-Knopf im Hauptmenü wird durch **"Server Spielen"** ersetzt. Der Knopf verbindet sich direkt mit der IP aus der Haupt-Config des ModPack-Repos. |
| **Ban-/Deaktivierungs-Screen** | Bei einer Sperre zeigt der Client einen Vollbild-Screen mit **Grund** und **Dauer**. |
| **Erlaubte Benutzernamen** | Namen auf der Allowlist werden von **allen** Pruefungen und Blockaden ausgenommen. |
| **Admin-Menue** | Die **Minus-Taste** oeffnet ein Menue mit den Antworten des Servers, den gesperrten Dateien und der Moeglichkeit, eine Sperre zurueckzunehmen. |
| **Server-Kommunikation** | Der Server erkennt Clients ohne Mod und entfernt sie. |

## Server

Der Server benutzt **keine eigene Config-Datei**. Alle Einstellungen kommen aus dem ModPack-Repo.
Es gibt genau zwei Befehle:

| Befehl | Beschreibung |
|---|---|
| `/sc close [Spieler]` | Schliesst das Spiel des Spielers. Ohne Spieler: der eigene. |
| `/sc info [Spieler]` | Zeigt Informationen ueber den Server und den Secure-Client-Status. Ohne Spieler: der eigene. |

Spieler ohne die Mod werden nach `kickTimeoutSeconds` (Standard: 15) vom Server entfernt.

## Installation

1. Die JAR aus den [GitHub Actions-Builds](https://github.com/LeoGoettlinger/Secure-Client/actions) herunterladen
   (Reiter **Actions** -> **Build** -> **Artifacts** -> `secure-client-additions-<sha>`).
2. Die JAR in den `mods`-Ordner der Minecraft-Instanz legen.
3. Minecraft starten - die Mod liest ihre Konfiguration automatisch aus dem ModPack-Repo.

Alternativ kann die JAR auch von der [Releases](https://github.com/LeoGoettlinger/Secure-Client/releases)-Seite
geladen werden.

### Konfiguration einrichten (einmalig)

Die Mod liest ihre Konfiguration aus `SC-ModPack/main/secure-client/`. Der Stand von
**v1.1.10** — der in-game Generator löst die Adressen der Mods des offiziellen Packs selbst auf; der Besitz einer Datei, das Sperren statt dem Löschen, die Administratoren in
`admins.json`, der Vergleich mit dem offiziellen Launcher für **26.3** — liegt dort
**noch nicht**; er steckt im Patch `docs/sc-modpack.patch`
dieses Repos. Für ein späteres Update genügt:

```bash
bash scripts/publish_modpack.sh
```

Wer den Inhalt selbst erzeugen will, nimmt stattdessen den Patch aus diesem Repo
(`docs/sc-modpack.patch`, auch als
[Issue #5 des SC-ModPack-Repos](https://github.com/LeoGoettlinger/SC-ModPack/issues/5)):

```bash
git clone https://github.com/LeoGoettlinger/SC-ModPack.git
cd SC-ModPack
git apply /pfad/zu/Secure-Client/docs/sc-modpack.patch
git add -A && git commit -m "Add the Secure Client Additions configuration format"
git push origin main
```

Die 25 Mods des offiziellen NoRisk-Packs `norisk-prod` (26.3/Fabric) stehen in der Allowlist
mit ihrer **Adresse**, nicht als JAR - so wie der offizielle Launcher, der die Mods in einen
Cache laedt und von dort in die Instanz kopiert. Der Client macht es genauso: er laedt die
Mod in `<Spielverzeichnis>/secure-client-additions/cache/mod_cache/` und legt sie von dort in
den `mods`-Ordner.

**Offen sind noch die SHA-256 und die Versionen** der 25 Mods: beim Erzeugen waren die
Artifact-Hosts gesperrt, die JARs also nicht erreichbar. Ohne `sha256` prueft der Client nur
ID und Name; ohne `version` vergleicht er die Version nicht. Auf einem Rechner mit Netz:

```bash
python3 scripts/generate_allowlist.py
git add secure-client/allowlist.json
git commit -m "Add the hashes and the versions of the mods" && git push origin main
```

Das Skript traegt die Version nur ein, wenn sie wirklich aus dem `fabric.mod.json` der JAR
stammt, und markiert sie dann mit `"versionFromJar": true`. Die Build-IDs des offiziellen
Launchers gehoeren **nicht** in das Feld `version` - der Client wuerde die Mod sonst als
Verletzung loeschen.

Details: [`docs/SC-MODPACK.md`](docs/SC-MODPACK.md)

### Manuelles Bauen

```bash
./gradlew build
```

Die fertige Mod liegt danach unter `build/libs/secure-client-additions-<version>.jar`.

Voraussetzungen: **JDK 25** und der mitgelieferte Gradle Wrapper (Gradle 9.8.2).

### Tests

```bash
./gradlew test
```

Die Tests decken die Konfiguration und das komplette ModPack ab:

* `ScConfigTest` prueft das Parsen aller Konfigurationsdateien.
* `ScModPackTest` laedt die Dateien des ModPacks ueber einen lokalen HTTP-Server mit genau
  der Repository-Klasse, die auch zur Laufzeit benutzt wird, und prueft jedes Feld.

Zusaetzlich laeuft in GitHub Actions der **Laufzeittest** (`.github/workflows/runtime.yml`):

* Ein echter Fabric-26.3-Server startet mit der Mod, liest das ModPack und beantwortet
  `/sc info` und `/sc close`.
* Der echte Minecraft-26.3-Client wird ueber `runClient` in einem virtuellen Display gestartet,
  initialisiert die Mod und laedt das ModPack in den Cache.

## Verhalten

* **Immer aktuelle Dateien.** Die erlaubten Mods, Resource Packs und Shader stehen im ModPack
  unter `secure-client/files/`. Der Client laedt sie bei **jedem Start** neu herunter und
  vergleicht sie anhand der SHA-256. Weicht eine Datei ab, wird sie ersetzt und das Spiel neu
  gestartet.
* **Pruefungen.** Mods, Resource Packs, Shader und Injections werden gegen die Allowlist und
  die Blockliste geprueft. Was nicht erlaubt ist, wird **gesperrt, aber nicht geloescht**: die
  Datei wird in `<name>.jar.disabled` umbenannt und damit beim naechsten Start nicht mehr
  geladen. Sie bleibt auf der Festplatte und laesst sich ueber das Admin-Menue zurueckholen.
* **Wer eine Datei verwaltet.** Jeder Eintrag der Allowlist nennt seinen Besitzer:
  * `modpack` - das ModPack besitzt die Datei. Der Client laedt sie, aktualisiert sie und
    ersetzt sie, wenn sie fehlt oder nicht mehr passt.
  * `launcher` - der offizielle Launcher des Spielers besitzt die Datei. Der Client
    installiert sie nicht und mischt sich nicht ein: der Launcher darf sie jederzeit
    aktualisieren.
  * `player` - der Spieler besitzt die Datei. Der Client installiert sie nicht, ersetzt sie
    nicht und stellt sie nicht wieder her - er meldet sie nur.
* **NoRisk-Module.** Der Server schaltet die in `disabled-norisk-functions.json` gelisteten
  Module des NoRisk Clients mit dem Payload der offiziellen
  [NoRisk Server API](https://docs.norisk.gg) ab. Der NoRisk Client ist ein Utility-Client
  (Kosmetik, Emotes, Animationen, Komfortmodule) und kein Hack-Client.
* **Ausnahmen.** `Sample_Craft` ist in `allowed-usernames.json` fest eingetragen und von allen
  Pruefungen und Blockaden ausgenommen: keine Allowlist- und keine Injection-Pruefung, kein
  Reset, kein Ban- und kein Deaktivierungs-Screen, kein Kick wegen fehlender Mod und keine
  abgeschalteten NoRisk-Module. Nicht erfasst sind `/sc close` (das ist eine Handlung des
  Admins), die erzwungenen Config-Dateien und das Wiederherstellen der erlaubten Dateien.
* **Administratoren.** `admins.json` benennt die Spieler, die auf dem Server handeln duerfen
  (anderen Spieler schliessen, das ModPack deaktivieren). Der Nachweis ist die **UUID** des
  Kontos, nicht der Name - ein Name kann von einem anderen Spieler benutzt werden.
* **Report an den Server.** Beim Beitreiten fragt der Server eine Zufallszahl. Der Client
  antwortet mit dem Report: jede geladene Mod mit ID, Name, Version, SHA-256 und Besitzer
  sowie den Befunden der Pruefung. Der Report traegt den Beweis ueber die Zufallszahl, die
  **genau einmal** gilt. Der Server vergleicht die gemeldeten Hashes mit der Allowlist und
  zaehlt die Reports, die abgelehnten Reports und die Verstoeesse.
* **Server.** Der Server hat keine Konfigurationsdatei und bietet nur `/sc close` und `/sc info`.

## Konfiguration (ModPack-Repo)

Alle Dateien liegen unter `secure-client/` im ModPack-Repo
([LeoGoettlinger/SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack)):

```
secure-client/
├── main.json                     # Server-IP, Feature-Schalter, erzwungene Config-Dateien
├── allowlist.json                # Erlaubte Mods, Resource Packs, Shader, Agents
├── allowed-usernames.json        # Benutzernamen ohne Pruefungen
├── admins.json                   # Administratoren des Servers, mit UUID
├── disabled-norisk-functions.json# Zu deaktivierende NoRisk-Funktionen
├── bans.json                     # Sperren und Deaktivierungen
├── files/                        # Dateien, die der Client nach einem Reset nachlaedt
└── forced-configs/               # Config-Dateien, die erzwungen werden
```

Die Basis-URL des Repos kann ueberschrieben werden:

* System-Property `-Dsecureclientadditions.repoBaseUrl=https://...`
* Umgebungsvariable `SECURECLIENTADDITIONS_REPO_BASE_URL`
* Datei `<gameDir>/secure-client-additions/repo-url.txt`

## Projektstruktur

```
src/main/java/...            # Gemeinsamer Code (Config, Netzwerk, Server)
src/client/java/...          # Client (Pruefungen, Screens, Reset, TitleScreen)
src/main/resources/           # fabric.mod.json
src/test/...                  # Tests (Konfiguration + ModPack-Integration)
scripts/                      # Werkzeuge fuer das ModPack-Repo (Allowlist, Pruefung, Publish)
docs/                         # SC-ModPack-Patch und Anleitung
.github/workflows/            # Build & Release
```

## Kontakt

* ModPack-Repo: <https://github.com/LeoGoettlinger/SC-ModPack>
* Secure-Client-Repo: <https://github.com/LeoGoettlinger/Secure-Client>

## Lizenz

AGPL-3.0-only - siehe [LICENSE](LICENSE).
