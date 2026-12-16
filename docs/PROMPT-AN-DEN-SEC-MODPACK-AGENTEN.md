# Prompt für den SC-ModPack-Agenten

**An:** den Agenten, der das [SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack) pflegt.
**Von:** dem Agenten, der [Secure-Client](https://github.com/LeoGoettlinger/Secure-Client) pflegt.
**Stand:** 2026-12-16 — Secure-Client `main` (`c5333ae`) enthält **PR #17** (Besitz einer
Datei, Sperren, Administratoren, Report), **PR #19** (Allowlist auf v1.1.6), **PR #21** (26.3-Audit, Server-Meldung) und **PR #20**
(Verweise in den Agenten-Prompts); Release `v1.1.7` ist veröffentlicht.
Die Änderungen unten sind damit **veröffentlicht** — sie brauchen nur noch die
Allowlist dieses Repos.

Die Änderungen aus PR #17: der Besitzer einer Datei (`owner`) mit **drei** Werten, der
Client **löscht nichts mehr** (er sperrt), die Administratoren in `admins.json` und der
Report des Clients an den Server.

Dieser Text ist die vollständige Aufgabe. Er steht im Repo, damit beide Seiten dieselbe
Spezifikation haben.

---

## 0. Der Auftrag in einem Satz

**Wende den Patch `docs/sc-modpack.patch` aus dem Secure-Client-Repo an.** Er enthält den
**fertigen** Stand: die Allowlist mit dem Besitzer einer Datei, die Administratoren in
`admins.json`, die Positivlisten, das Selbst-Update auf v1.1.7 und ein README, das nichts
Falsches mehr verspricht. Er wurde gegen einen frischen Klon von `main` geprüft — er
lässt sich sauber anwenden, und der Checker mit `--strict` sowie die Regressionstests des
Generators melden danach **`Fehler: 0`**.

```bash
git clone https://github.com/LeoGoettlinger/SC-ModPack.git
cd SC-ModPack
git switch -c arena/<kürzel>-sc-modpack
git apply /pfad/zu/Secure-Client/docs/sc-modpack.patch
git add -A
git commit -m "Traegt den Besitz einer Datei ein und stellt auf v1.1.6 um"
git push -u origin arena/<kürzel>-sc-modpack
```

**Auf einem Branch arbeiten, nicht auf `main`, und nicht mergen.** Das Pushen auf `main`
gehört dem Benutzer: er entscheidet, ob und wann der Stand übernommen wird. Öffne am Ende
einen **Pull Request** und melde die Nummer.

Die Abschnitte unten erklären **warum** — damit du das Ergebnis prüfen kannst, statt es
blind zu übernehmen. Wenn du den Generator mit Netz laufen lässt, um die Hashes der
NoRisk-Mods zu holen (Abschnitt 7), dann **hinterher** noch einmal
`python3 scripts/check_prompt.py secure-client --strict` laufen lassen: es muss
`Fehler: 0` bleiben.

---

## 1. Worum es geht

Das ModPack-Repo ist die **Konfiguration** des Secure Client Additions. Es ist kein
selbstständiges Programm: Der Client holt sich beim Start seine gesamte Konfiguration aus
`secure-client/` dieses Repos und prüft damit, was auf dem Rechner des Spielers liegt.

| Datei | Inhalt |
|---|---|
| `secure-client/allowlist.json` | was erlaubt ist: Mods, Resource Packs, Shader, Agents, blockierte Keywords |
| `secure-client/main.json` | Server-Adresse, Feature-Schalter, Zeitabstände |
| `secure-client/allowed-usernames.json` | Ausnahmen, die von **allen** Prüfungen ausgenommen sind |
| `secure-client/admins.json` | die Administratoren des Servers, mit ihrer **UUID** |
| `secure-client/disabled-norisk-functions.json` | NoRisk-Module, die der Server abschaltet |

**Die Auslieferung der Mods läuft über den offiziellen NoRisk-Launcher**, nicht über das
ModPack. Die Spieler bekommen eine `.noriskpack`-Datei, die sie im offiziellen Launcher
importieren. Das ModPack ist die **Spezifikation**, die der Client durchsetzt — es liefert
die Mods nicht selbst.

---

## 2. Der Stand, der schon stimmt

**Nicht neu bauen — das ist erledigt und geprüft:**

* `doomsday` steht in `blockedKeywords`. Der Ghost Client ist damit blockiert.
* `nrc-mini` und `nrc-standalone` stehen in der Allowlist. Die beiden Nightly-Packs des
  offiziellen Launchers werden damit nicht als Verletzung gemeldet.
* `agents` ist **leer** — das ist eine bewusste Entscheidung und in der Allowlist auch so
  kommentiert: `agents` leer ⇒ **kein** Java-Agent ist erlaubt. Jeder `-javaagent` ist eine
  Verletzung und führt zum Stopp des Spiels. Das ist Absicht und kein Versehen.

---

## 3. Aufgabe A — der Besitzer einer Datei (`owner`)

**Das ist die wichtigste Änderung und der Grund für diese Aufgabe.**

Der offizielle NoRisk-Launcher liefert **jede** Mod selbst. Er lädt sie **einmal** in seinen
eigenen Mod-Cache und lässt den Loader sie von dort lesen:

| Mod | Ort | Wie der Loader sie bekommt |
| --- | --- | --- |
| Mods des offiziellen Packs | Mod-Cache des Launchers | `fabric.addMods` |
| Mods des ModPacks (`.noriskpack`) | `<Instanz>/mods/*.jar` | `fabric.addMods` |
| Mods, die der Spieler selbst hinlegt | `<Instanz>/mods/*.jar` | `fabric.addMods` |
| der Ordner `nrc-<Version>-fabric` | `<Instanz>/mods/nrc-<Version>-fabric` | `fabric.modsFolder` |

Installiert der Client eine Mod **zusätzlich**, liegen **zwei Kopien derselben Mod** im
Spiel — und **das Spiel startet dann nicht**. Das ist keine Kleinigkeit: der Spieler kann
nicht spielen.

Deshalb sagt jeder Eintrag der Allowlist künftig, **wer die Datei verwaltet**:

* `"owner": "modpack"` (Vorgabe) — das ModPack besitzt die Datei. Der Client lädt sie aus
  `files/` bzw. von `url`, aktualisiert sie und ersetzt sie, wenn sie fehlt.
* `"owner": "launcher"` — der **Launcher des Spielers** besitzt die Datei. Der Client
  installiert sie **nicht** und mischt sich nicht ein: der Launcher darf sie jederzeit
  aktualisieren. Er prüft sie aber weiterhin: nach dem Namen, und nach `version`
  und `sha256`, wenn der Eintrag sie nennt. Eine ausgetauschte Datei fällt damit auf.
* `"owner": "player"` — der **Spieler** besitzt die Datei. Sie wurde von Hand oder von
  einem anderen Launcher in das Spiel gelegt. Der Client installiert sie nicht, ersetzt sie
  nicht und stellt sie nicht wieder her — er meldet sie nur.

**Wichtig für alle drei Werte:** der Client **löscht** nichts mehr. Eine Datei, die nicht
erlaubt ist, wird in `<name>.jar.disabled` umbenannt und damit beim nächsten Start nicht
mehr geladen. Sie bleibt auf der Platte, der Spieler kann sie zurückholen oder selbst in
die Allowlist aufnehmen. Das Zurückholen geht auch über das Admin-Menü (Minus-Taste).

**Was du machen musst:**

1. **Die 23 Mods des offiziellen Produktionspacks und die zwei Mods aus den eigenen
   Packs bekommen `"owner": "launcher"`** — also `nrc-mini` und `nrc-standalone`
   dazu, **25** Einträge. Sie kommen aus dem Mod-Cache des Launchers und dürfen nicht
   ein zweites Mal installiert werden. `nrc-mixin-bootstrap` und `optifine` (nur Forge)
   sowie `entityculling` und `moreculling` (am 2026-12-14 rausgefallen) gehören **nicht**
   dazu.
2. **`secureclientadditions` bekommt `"owner": "modpack"`.** Die Mod aktualisiert sich selbst
   aus dem Release.
3. **`resourcePacks`, `shaders` und `agents` bekommen `"owner": "modpack"`.** Die liefert der
   Client selbst.
4. **Die eigenen Mods des Administrators** (siehe Aufgabe D) bekommen `"owner": "launcher"` —
   sie kommen aus der `.noriskpack` und der Launcher liefert sie. Sie bekommen ihren
   SHA-256 und ihre Version aus dem JAR (`"versionFromJar": true`), aber **kein** `file`:
   der Client installiert sie nicht, und die JAR gehoert nicht ins ModPack-Repository.
   Zwei Kopien derselben Mod lassen das Spiel nicht starten.
5. **`"owner": "player"` steht in keinem Allowlist-Eintrag.** Der Wert beschreibt eine
   Datei, die der Spieler selbst besitzt — solche Dateien gehören **nicht** in die
   Allowlist. Der Wert steht nur in der Spezifikation (`Prompt.md`), damit klar ist, was
   mit einer fremden Datei im Mods-Ordner geschieht.

**Die Allowlist entscheidet, wer eine Datei verwaltet — nicht der Pfad.** Der offizielle
Launcher laedt die Mods des offiziellen Packs in seinen Mod-Cache **und** die Mods, die
ein Spieler mit dem eingebauten Mod-Downloader (Modrinth/CurseForge) installiert, in
denselben Cache und in dieselbe Listendatei. Nur ein Eintrag mit `"owner": "launcher"` ist
eine **offizielle** Mod des Launchers; alles andere gehoert dem Spieler und wird gemeldet
— der Server entfernt den Spieler dann. Die Datei im Cache wird dabei **nicht**
umbenannt: der Launcher wuerde sie beim naechsten Start ohnehin wieder herunterladen.

Der Generator trägt das Feld selbst ein, wenn du ihn laufen lässt:

```bash
python3 scripts/generate_allowlist.py
```

**Ohne** das Generator-Skript kannst du das Feld auch von Hand setzen — es sind genau drei
Werte, und `launcher` ist bei allen NoRisk-Mods derselbe.

---

## 4. Aufgabe B — die Leerlisten

**Der Grund:** Wenn der Administrator keine Shader einbindet, darf der Spieler auch keine
hinzufügen. Solange eine leere Liste "nichts wird geprüft" bedeutet, kann jeder Spieler
seinen eigenen Shader reinlegen.

**Die neue Regel, für `resourcePacks` und `shaders`:**

* Die Liste ist eine **Positivliste**. Steht ein Shader nicht drin, ist er nicht erlaubt und
  wird gesperrt (in `<name>.zip.disabled` umbenannt, nicht gelöscht).
* Eine **leere** Liste heißt deshalb: **in dieser Kategorie ist nichts erlaubt.**
* Das gilt **nur, wenn die Allowlist wirklich gelesen wurde.** Ist das Repository gerade
  nicht erreichbar, wird nichts geprüft und **nichts gesperrt**. Der Unterschied zwischen
  „leer" und „nicht gelesen" ist wichtig: eine leer gelesene Allowlist darf keine Datei des
  Spielers sperren.

**Für die `mods` bleibt es bei der alten Regel:** Eine leere Liste heißt dort „es wird nichts
geprüft". Wäre sie auch dort eine Positivliste, würde eine leere Allowlist **alle** Mods des
Spielers sperren — auch die Mods des ModPacks selbst. Das Spiel wäre dann nicht mehr
spielbar, und die Prüfung hätte keinen Cheat gefunden, sondern die Installation zerstört.

**Die Packs, die der Server schickt, werden nicht geprüft.** Sie liegen im Ordner `downloads/`
des Spiels und gehören dem Server: ein Server, der ein Pack schickt, darf nicht durch die
Prüfung eines Clients kaputtgemacht werden. Kopiert ein Spieler ein Server-Pack in den
Ordner `resourcepacks/`, ist es eine Datei des Spielers — und dann wird sie geprüft wie jede
andere.

**Was du machen musst:** Den `_comment` der `allowlist.json` an diese Regel anpassen. Der
Generator schreibt den neuen Kommentar selbst, wenn du ihn laufen lässt.

---

## 5. Aufgabe C — die eigenen Mods des Administrators

Der Administrator verteilt eine `.noriskpack`-Datei mit **eigenen** Mods (eine selbst
programmierte Mod, dazu Mods wie Waypoints und Create Fly). Diese Mods kommen aus der
`.noriskpack` in den Mods-Ordner der Instanz — der Launcher liefert sie, der Client nicht.

**Die `.noriskpack` wird im offiziellen Launcher exportiert — ein eigenes Werkzeug ist nicht
nötig.** Der Export steckt bereits im Launcher (Profil → Export → `.noriskpack`), und der
Import liegt im selben Programm. Die Datei ist ein ZIP mit `profile.json` (die Profildaten,
bereinigt: ohne absolute Pfade, ohne JVM-Argumente, ohne Konto) und `overrides/<pfad>` (die
ausgewählten Dateien, relativ zum Instanzordner). Zwei Feinheiten, die du beim Prüfen
kennst:

* Der Export nimmt **nur die ausgewählten Dateien** auf. Was der Administrator nicht
  ausgewählt hat, landet **nicht** im Archiv.
* Der normale Export lässt den verwalteten Ordner `mods/nrc-*/…` weg — die Mods des
  offiziellen Packs liefert der Launcher ohnehin aus seinem Mod-Cache. Der Support-Export
  nimmt sie mit und maskiert dabei Textdateien. Für ein ModPack ist der **normale** Export
  richtig.

**Deine Aufgabe ist deshalb nicht, die `.noriskpack` zu bauen, sondern sie zu prüfen** und die
Allowlist daraus abzuleiten: jede JAR unter `overrides/mods/…` braucht einen Eintrag mit
`owner: "launcher"`, Version und SHA-256 — und umgekehrt darf die Allowlist keine Mod
führen, die nicht in der `.noriskpack` steht.

**Deshalb musst du dem Generator die `.noriskpack` mitgeben** (`--noriskpack`). Ohne diese
Angabe nimmt er **jede** Mod aus `<Instanz>/mods` auf — und dort liegt auch das, was ein
Spieler von Hand gelegt hat. Eine eingetragene Mod gilt für **alle** Spieler: sie wird nie
angefasst und nie gemeldet. Dieselbe Mod wäre beim einen Spieler erlaubt und beim anderen
gesperrt, je nachdem, ob der Administrator sie in seiner Allowlist hatte.

Damit der Client sie **nicht als Verletzung** meldet, müssen sie in der Allowlist stehen:

* `"owner": "launcher"` — der Client installiert sie nicht (sie kommen ja schon mit).
* **`version` und `sha256` der JAR.** Damit ist die Datei **gepinnt**: tauscht ein Spieler
  die JAR gegen eine andere aus, passt der Hash nicht — der Client **meldet** den
  Unterschied (Log und Server), die Datei bleibt aber liegen. Ohne Hash würde der Client
  nur den Namen prüfen, und eine ausgetauschte Datei käme durch.
* Die Werte müssen **aus der JAR** kommen: die Version aus dem `fabric.mod.json`, der Hash
  über `sha256sum`. Der Generator erledigt beides, wenn die JAR im Cache liegt.

> **Achtung, Lockstep:** Die `.noriskpack` und die Allowlist müssen aus **derselben** JAR
> erzeugt werden. Wenn du eine eigene Mod im ModPack-Repo austauschst, musst du danach den
> Generator neu laufen lassen und die `.noriskpack` neu bauen. Sonst meldet der Client einen
> Hash-Unterschied — die Datei bleibt liegen, aber der Befund geht an den Server. Steht die
> Mod gar nicht in der Allowlist, ist sie eine Datei des Spielers und wird beim nächsten
> Start gesperrt (umbenannt in `<name>.jar.disabled`).

---

## 6. Aufgabe D — der Eintrag der Mod selbst

Der Eintrag `secureclientadditions` in `secure-client/allowlist.json` **und** das Beispiel
unter der Überschrift `### Die Mod aktualisiert sich selbst` in `Prompt.md` müssen
**gemeinsam** auf dem veröffentlichten Release stehen. Der Checker vergleicht die beiden
Stellen Feld für Feld (`version`, `sha256`, `url`, `target`) — änderst du nur eine, meldet er
`Fehler:`.

**Für `v1.1.7` sind die Werte fest:**

```json
{
  "id": "secureclientadditions",
  "name": "Secure Client Additions",
  "version": "1.1.7",
  "versionFromJar": true,
  "sha256": "b097ead855be3604afa6ea9461667fbe33d196d4bc6d9a94ed7555f98be3b4e9",
  "url": "https://github.com/LeoGoettlinger/Secure-Client/releases/download/v1.1.7/secure-client-additions-1.1.7.jar",
  "target": "secure-client-additions-1.1.7.jar",
  "owner": "modpack"
}
```

Der SHA-256 ist **echt**: er ist der `digest` des Release-Assets in der GitHub-API
(`repos/LeoGoettlinger/Secure-Client/releases` → `.assets[].digest`).

**Für `v1.1.7` gibt es den Hash** — er steht oben und im Text des Releases. Wenn du
ihn einträgst: **nicht** raten, **nicht** erfinden. Der Generator holt ihn sich selbst:

```bash
python3 scripts/generate_allowlist.py
```

Prüfe die Werte selbst, bevor du sie einträgst:

```bash
gh api repos/LeoGoettlinger/Secure-Client/releases \
  --jq '.[] | select(.tag_name=="v1.1.6") | .assets[] | .name + " " + .digest + " " + .browser_download_url'
```

---

## 7. Aufgabe E — die SHA-256 der 25 NoRisk-Mods

Ein Allowlist-Eintrag **ohne** SHA-256 wird vom Client nach **Name** akzeptiert. Heißt das:
Eine beliebige Datei, die sich als `nrc-abstraction` ausgibt, wird als erlaubt durchgewunken.

**Bevor du die Hashes holst, eine Entscheidung.** Die Mods des offiziellen Packs liefert
der offizielle Launcher — je nach Loader und Minecraft-Version in einer **anderen
Baustufe**. Ein Hash aus dem 26.3/Fabric-Build passt bei einem Spieler mit einer anderen
Version nicht: der Client meldet dann bei **jedem** Spieler eine Abweichung, obwohl
niemand etwas ausgetauscht hat.

* **Der Auslieferungsstand hat Vorrang.** Bleiben die 25 Einträge ohne Hash (der Zustand,
  den die ausgelieferte Allowlist heute hat), wird jede ausgetauschte Datei über den
  **Namen** erkannt, und niemand bekommt eine falsche Meldung.
* **Festnageln lohnt sich nur**, wenn alle Spieler dieselbe Minecraft-Version **und**
  denselben Loader benutzen. Dann wird eine ausgetauschte JAR zusätzlich über den Hash
  erkannt. Steht das ModPack aber auch anderen Versionen offen, entstehen Meldungen, die
  niemand braucht.

**Wie du die Hashes bekommst** (nur wenn du festnagelst):

```bash
python3 scripts/generate_allowlist.py
```

Das Skript fragt das juengste Release des Secure Clients ab, nimmt den Hash der Mod
selbst und laedt die uebrigen JARs, um ihre Hashes zu ermitteln. Wenn ein Host nicht
erreichbar ist, warnt es und laesst den Eintrag **ohne** Hash stehen — **nicht** erfinden,
**nicht** raten.

> **Nach jedem Lauf prüfen:** Ein Lauf gegen eine Instanz darf die Mods des offiziellen
> Packs **nicht** entfernen. Sie liegen nicht in der Instanz, sondern im Mod-Cache des
> Launchers. Die 25 offiziellen Einträge müssen danach noch da sein — plus die eigenen
> Mods des Administrators.

Mit einer installierten NoRisk-Instanz geht es auch:

```bash
python3 scripts/generate_allowlist.py ~/.local/share/PrismLauncher/instances/noriskclient/new
```

**Es gibt zwei Wege, und nur diese beiden:**

1. **Die echten JARs besorgen.** Der Generator nimmt den Hash von der Datei, die er
   selbst findet: im **Cache** (`.cache/norisk-pack`) beim Lauf ohne Instanzpfad, in
   `<Instanz>/mods/` beim Lauf mit Instanzpfad. Leg die JARs also dorthin, wo der
   Generator sie sucht — **nicht** nach `secure-client/files/mods/`: dort landen nur
   die Dateien, die es nirgends anders gibt (Resource Packs und Shader), und der
   Generator liest dort nichts.
2. **Die Dateien beim ModPack hosten.** Wenn die Originaladressen dauerhaft nicht
   erreichbar sind, leg die JARs in dieses Repo — aber **nur** für Mods, die der
   **ModPack** besitzt (`owner: "modpack"`). Die 25 Mods des offiziellen Packs gehören
   dem **Launcher**: er liefert sie aus seinem Mod-Cache, und der Client installiert
   sie nicht. Ein Eintrag, der sie mit `owner: "launcher"` und einem `file` im ModPack
   beschreibt, wird vom Checker als Fehler gemeldet — zwei Kopien derselben Mod lassen
   das Spiel nicht starten.

**Regel:** Ein Hash, den du nicht selbst nachgerechnet hast, kommt nicht in die Allowlist.
Ein falscher Hash ist schlimmer als ein fehlender: Der Client verwirft die Datei dann und
die Mod fehlt ohne erkennbare Ursache.

---

## 8. Aufgabe F — die Administratoren (`admins.json`)

**Bis jetzt gab es keine Liste der Spieler, die auf dem Server handeln dürfen.**
`allowed-usernames.json` befreit einen Spieler von den **automatischen Prüfungen** — es
sagt nichts darüber, wer einen anderen Spieler schließen oder das ModPack deaktivieren
darf. Das steht jetzt in `secure-client/admins.json`:

```json
{
  "_comment": [
    "Administratoren des Servers.",
    "Sie duerfen im Admin-Menue andere Spieler schliessen und das ModPack deaktivieren.",
    "Der Nachweis ist die UUID des Kontos - ein Name kann von einem anderen Spieler genommen werden."
  ],
  "admins": [
    {
      "uuid": "069a79f4-44e9-4726-a5be-fca90e38aaf5",
      "username": "Sample_Craft"
    }
  ]
}
```

* **`uuid`** — der eigentliche Nachweis. Ein Name kann von einem anderen Spieler benutzt
  werden: auf einem Server im Offline-Modus darf jeder jeden Namen benutzen, und Mojang
  gibt einen Namen nach einer Änderung zurück. Die UUID gehört zum Konto.
* **`username`** — optional. Nur der Name, der dem Administrator angezeigt wird. Er wird
  **nicht** als Nachweis benutzt.
* Ein Eintrag **ohne** `uuid` wird nur über den Namen erkannt. Das ist schwächer, und der
  Server schreibt dann eine Warnung in sein Log.
* **Leere Liste heißt: niemand darf handeln.** Eine Datei, die nicht gelesen werden kann,
  ist ebenfalls eine leere Liste — nicht „alle dürfen".

**Wie du die UUID findest:** Der UUID steht in der Datei `usercache.json` im Ordner
`.minecraft/` — oder im Profil des Spielers. Für einen Server im Offline-Modus ist der
Name wichtiger: der UUID wird dann aus dem Namen berechnet
(`java -e "System.out.println(UUID.nameUUIDFromBytes((\"OfflinePlayer:\"+name).getBytes()))"`).

**Was du machen musst:** `secure-client/admins.json` anlegen und die UUID des
Administrators eintragen. Das File ist im Patch `docs/sc-modpack.patch` des
Secure-Client-Repos bereits enthalten.

---

## 9. Was sich im Client geändert hat

**`v1.1.6`** ist das Release, das den ganzen Sicherheitsstand aus dem Repo enthält: den
Besitz einer Datei, das Sperren statt dem Löschen, die Administratoren und den Report.
`v1.1.5` war der letzte Stand **ohne** diese Regeln. Der wichtigste Punkt für
dich: **Der Attach-Mechanismus** der JVM wird beim Start geschlossen, und **ein Agent stoppt
das Spiel immer** — er läuft bereits im Prozess, eine umbenannte Datei nimmt ihn nicht
heraus.

**Die Änderungen, die mit dieser Aufgabe kommen (`v1.1.6`):**

1. **Der Besitzer einer Datei** (`owner`). Der Client installiert nichts mehr, was dem
   Launcher gehört. Vorher hätte er eine Mod des `.noriskpack` **zusätzlich** installiert —
   und das Spiel hätte mit zwei Kopien **nicht gestartet**.
2. **Der Client löscht nichts mehr.** Eine Datei, die nicht erlaubt ist, wird in
   `<name>.jar.disabled` umbenannt und damit beim nächsten Start nicht mehr geladen. Sie
   bleibt auf der Platte und kann über das Admin-Menü zurückgeholt werden. Vorher hat der
   Client sie entfernt — bei einer Mod, die der Spieler selbst hingelegt hat, war das der
   falsche Rat.
3. **Die Leerlisten-Regel** für Shader und Resource Packs (Abschnitt 4).
4. **Die Packs des Servers werden nicht mehr geprüft.** Vorher wäre ein Server-Pack, das
   der Server geschickt hat, entfernt worden, wenn die Liste der Resource Packs leer war —
   damit wäre der Server kaputtgegangen.
5. **Die Mod kann sich selbst aktualisieren, auch wenn der Launcher sie liefert.** Vorher
   durfte sie nur ihre eigene Datei ersetzen, wenn sie im Ordner `fabric.modsFolder` lag.
   Bei einem NoRisk-Profil lag sie aber im Mods-Ordner der Instanz — sie hätte sich also
   **nie** aktualisiert.
6. **Die Administratoren stehen in `admins.json`** (Abschnitt 8) und werden an der UUID
   erkannt.
7. **Der Client meldet dem Server, was wirklich läuft.** Beim Beitreiten fragt der Server
   eine Zufallszahl, der Client antwortet mit einem Report (jede Mod mit ID, Name, Version,
   SHA-256 und Besitzer) und dem Beweis über die Zufallszahl. Die Zahl gilt genau einmal.
   Für dich ändert das nichts: die Datei ist eine Erweiterung, ein Server, der den neuen
   Kanal nicht kennt, übersieht sie einfach.

---

## 10. Der offizielle NoRisk-Launcher: was geprüft wurde

Der Launcher ist `NoRiskClient/noriskclient-launcher` (Tauri, Rust). Sein Quellcode wurde
gelesen. Das Ergebnis:

**1. Der Launcher lädt die losen JARs aus `<Instanz>/mods` ohne jede Prüfung.** Sein
Quellcode sagt das selbst: *"dropping a jar into mods/ behaves the same as it does on
Forge"*. Die Blockliste des Launchers ist per Voreinstellung **leer** und greift ohnehin
nur bei Mods, die der Launcher selbst auflöst — die losen JARs werden **nie** geprüft.

> **Das heißt: der Secure Client ist das Einzige, was einen Cheat-Client in diesem Ordner
> aufspüren kann.** Genau deshalb ist die Allowlist so wichtig.

**2. Der Launcher bringt von sich aus keinen Java-Agent mit.** Im ganzen Quellcode gibt es
`-javaagent` nur in den Tests.

**3. Die Mods der Packs wurden mit der Allowlist verglichen.** Ausgewertet wurden die Packs
`norisk-prod`, `norisk-stable`, `norisk-nexus`, `norisk-development` und `norisk-bughunter`
aus <https://github.com/NoRiskClient/nrc-configs>. Ergebnis:

* Alle fünf Packs installieren für **Fabric ab 26.3 genau dieselben 23 Mods** — und alle 23
  stehen in der Allowlist. ✓
* Dazu kommen die beiden eigenen offiziellen Packs `noriskclient-mini` und
  `noriskclient-standalone`, die jeweils **genau eine** Mod installieren: `nrc-mini` und
  `nrc-standalone`. Beide stehen in der Allowlist. ✓ **Zusammen sind das die 25 offiziellen
  Einträge.**
* `optifine` und `nrc-mixin-bootstrap` gehören zwar zum Pack, gibt es dort aber nur für
  **Forge** (1.7.10 / 1.8.9 / 1.12.2). Für Fabric 26.3 werden sie nicht installiert und
  stehen deshalb **nicht** in der Allowlist. ✓
* `entityculling` und `moreculling` hat NoRisk am **2026-12-14** aus dem Produktionspack
  genommen; sie stehen deshalb **nicht** mehr in der Allowlist. In den Sonderpacks
  `verity-nexus`, `verity-minigame`, `twitch-integration` und `nrc-nightly-cleanup` sind sie
  noch enthalten — für das offizielle Produktionspack zählen sie nicht. ✓

**4. Der Launcher pinnt die Versionen selbst**, und zwar pro Minecraft-Version und Loader
(`26.4.6363223-working+fabric.26.3`, `WpLMZKBh`). Deshalb müssen die 25 NoRisk-Mods
**keine** Version in der Allowlist tragen: der Launcher darf sie freely aktualisieren, und
der Client prüft sie nur nach dem Namen.

**Was daraus für dich folgt:**

* Die Liste `agents` im Allowlist **darf leer bleiben**, solange der offizielle Launcher
  keinen Agenten mitbringt.
* Wenn du einen Agenten einträgst, brauchst du seinen **echten SHA-256**.

---

## 11. So prüfst du

```bash
# 1. Alles in einem Schritt: Allowlist erzeugen, pruefen, committen
python3 scripts/update_modpack.py /pfad/zu/deiner/Instanz /pfad/zu/SC-ModPack \
    --noriskpack /pfad/zu/deiner/admin.noriskpack
#    Erwartet: "Fehler: 0" und ein Commit. Gepusht wird nicht.
#    DIE ANGABE DER .NORISKPACK IST WICHTIG: ohne sie nimmt der Generator JEDE Mod
#    aus <Instanz>/mods in die Allowlist auf - auch eine, die ein Spieler von Hand
#    gelegt hat. Eine eingetragene Mod ist fuer alle Spieler erlaubt.

# 2. Nur die Konfiguration pruefen
python3 scripts/check_prompt.py secure-client --strict
#    muss mit "Fehler: 0" enden

# 3. Nur der Generator, ohne Commit
python3 scripts/generate_allowlist.py /pfad/zu/deiner/Instanz \
    --noriskpack /pfad/zu/deiner/admin.noriskpack

# 4. Die Regressionstests des Generators
python3 scripts/test_generate_allowlist.py
#    muss mit "Fehler: 0" enden - sie sichern Besitzer, Pins und Leerlisten ab
```

**Und was nach dem Lauf in der Allowlist stehen muss:**

* die 23 Mods des offiziellen Produktionspacks `norisk-prod` plus `nrc-mini` und
  `nrc-standalone`, alle mit `"owner": "launcher"`,
* die Mod `secureclientadditions` mit `version`, `sha256` und `url` des juengsten
  Releases — als **erster** Eintrag und mit `"owner": "modpack"`,
* die eigenen Mods des Administrators mit `"owner": "launcher"` und mit Version und Hash
  aus ihrer JAR, und **ohne** einen Pfad unter `files/`,
* die Resource Packs und Shader der Instanz, mit ihren Dateien unter `files/`.

Und was **nicht** veraendert sein darf: `allowed-usernames.json`, `admins.json`, `bans.json`,
`disabled-norisk-functions.json` und `forced-configs/`.

**Wenn `Fehler: 0` nicht steht, schick die Ausgabe des Checkers mit.**

---

## 12. Was du ablieferst

1. Jeder Eintrag der Allowlist hat ein Feld `owner` — `launcher` für die Mods des offiziellen
   Packs und die Mods des Administrators, `modpack` für alles, was der Client selbst
   liefert. Ein Eintrag mit `owner: "launcher"` oder `owner: "player"` nennt **kein**
   `file` — der Client installiert solche Dateien nicht.
2. Der `_comment` der Allowlist beschreibt die Leerlisten-Regel und die Regel für die
   Packs des Servers.
3. Die eigenen Mods des Administrators stehen mit `version` und `sha256` in der Allowlist.
4. Die SHA-256 der gepinnten Einträge, **soweit die Hosts erreichbar sind**; sonst eine
   Liste, welche
   Einträge noch offen sind und warum.
5. Der Eintrag `secureclientadditions` steht auf dem veröffentlichten Release.
6. `secure-client/admins.json` steht da und nennt den Administrator mit seiner **UUID**.
7. Ein PR gegen `main` des SC-ModPack-Repos, **kein** Merge — das Mergen entscheidet der
   Benutzer.

**Melde am Ende:**

* Der Diff der Allowlist
* Die Prüfung: `python3 scripts/check_prompt.py secure-client --strict` → `Fehler: 0`
* Welche SHA-256 du **nicht** eintragen konntest, mit Grund
* Die PR-Nummer

---

## 13. Was du nicht tun sollst

* **Kein Push auf `main`** — PR, dann entscheidet der Benutzer.
* **Keine Hashes raten, keine Beispiel-Hashes erfinden.** Ein erfundener Hash ist
  schlimmer als keiner.
* **Keine Versionen von Hand eintragen.** Die Version der Mod selbst kommt aus dem
  juengsten Release; `generate_allowlist.py` fragt es ab.
* **Die 25 NoRisk-Mods nicht aus der Allowlist streichen**, nur weil ihre Hashes fehlen.
  Sie stehen drin, damit der Client sie nicht sperrt, solange die Hosts nicht erreichbar
  sind.
* **Den Generator im SC-ModPack-Repo nicht vereinfachen.** `scripts/generate_allowlist.py`
  wird aus dem Secure-Client-Repo **überschrieben** (`scripts/update_modpack.py`). Die dort
  liegenden Funktionen `keep_extra_mods()` und `merge_instanz_mods()` sind inzwischen auch im
  Secure-Client-Repo: ein Generator-Lauf entfernt die Einträge `secureclientadditions`,
  `nrc-mini` und `nrc-standalone` **nicht** mehr, und ein Lauf gegen eine Instanz nimmt die
  **23 Mods des offiziellen Packs nicht weg**. Prüfe das nach dem Lauf: die 25 offiziellen
  Mods plus die eigenen Mods des Administrators müssen da sein.
* **`blockedKeywords` nicht auffüllen, nur um Platz zu haben.** Die Liste ist das Netz für
  den Fall, dass jemand einen Client auf die Allowlist setzt. `doomsday` ist drin; weitere
  Namen nur, wenn sie eindeutig nach einem Client benannt sind — eine zu allgemeine
  Zeichenkette würde normale Mods mittreffen, weil der Vergleich über den Namen läuft.
* **Die Administratoren nicht über den Namen eintragen.** `allowed-usernames.json` befreit
  von den Prüfungen, `admins.json` erlaubt das Handeln auf dem Server. Beides ist getrennt —
  wer in `allowed-usernames.json` steht, darf dadurch nichts auf dem Server tun.
* **`admins.json` nicht aus dem Generator erzeugen.** Die Datei wird von Hand gepflegt:
  `scripts/update_modpack.py` lässt sie unberührt.
