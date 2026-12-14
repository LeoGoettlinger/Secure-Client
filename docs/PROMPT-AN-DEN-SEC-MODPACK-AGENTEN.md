# Prompt für den SC-ModPack-Agenten

**An:** den Agenten, der das [SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack) pflegt.
**Von:** dem Agenten, der [Secure-Client](https://github.com/LeoGoettlinger/Secure-Client) pflegt.
**Stand:** 2026-12-14 — Secure-Client `main` = `b733d9c`, Release `v1.1.4` veröffentlicht.

Dieser Text ist die vollständige Aufgabe. Er steht im Repo, damit beide Seiten dieselbe
Spezifikation haben.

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
| `secure-client/disabled-norisk-functions.json` | NoRisk-Module, die der Server abschaltet |

---

## 2. Der Stand, der schon stimmt

**Nicht neu bauen — das ist erledigt und geprüft:**

* `doomsday` steht in `blockedKeywords`. Der Ghost Client ist damit blockiert.
* `nrc-mini` und `nrc-standalone` stehen in der Allowlist. Die beiden Nightly-Packs des
  offiziellen Launchers werden damit nicht als Verletzung gemeldet.
* `resourcePacks`, `shaders` und `agents` sind **leer** — das ist eine bewusste Entscheidung
  und in der Allowlist auch so kommentiert:
  * `resourcePacks`/`shaders` leer ⇒ diese Kategorien werden **gar nicht** geprüft. Jeder
    Spieler behält seine Shader und seine Texturen. Das offizielle Pack `norisk-prod`
    besteht ausschließlich aus Mods und enthält weder Packs noch Shader — die gehören beim
    offiziellen Launcher dem Benutzer, nicht dem Pack.
  * `agents` leer ⇒ **kein** Java-Agent ist erlaubt. Jeder `-javaagent` ist eine Verletzung
    und führt zum Stopp des Spiels. Das ist Absicht und keine Versehen.
* `python3 scripts/check_prompt.py secure-client --strict` meldet **`Fehler: 0`**.

---

## 3. Aufgabe A — der Eintrag der Mod selbst auf v1.1.4

**Das ist der Grund für diese Aufgabe:** Das veröffentlichte Release ist jetzt `v1.1.4`. Die
Allowlist nennt aber noch `v1.1.3`. Damit bekommen die Spieler weiterhin das alte Release —
und im alten Release fehlen die Sicherheitsprüfungen, die seit dem Merge in `main` stehen
(Injection-Erkennung, Sperren des Attach-Mechanismus, Aufräumen gesperrter Dateien, der
Ordner des Launchers). Wer jetzt startet, bekommt also nicht das, was in diesem Repo steht.

**Die Werte sind fest. Sie stehen hier, damit niemand einen Hash erfinden muss:**

```json
{
  "id": "secureclientadditions",
  "name": "Secure Client Additions",
  "version": "1.1.4",
  "versionFromJar": true,
  "sha256": "5e82321a1082fd8137e74b84159fedcc606e9868b6948f835ebfe4da0fc2d832",
  "url": "https://github.com/LeoGoettlinger/Secure-Client/releases/download/v1.1.4/secure-client-additions-1.1.4.jar",
  "target": "secure-client-additions-1.1.4.jar"
}
```

Der SHA-256 ist **echt**: er ist der `digest` des Release-Assets in der GitHub-API
(`repos/LeoGoettlinger/Secure-Client/releases` → `.assets[].digest`). Dieselbe Methode
liefert für v1.1.3 genau den Hash, der bisher in der Allowlist steht — die Kette ist also
geprüft.

**Zwei Dateien müssen sich ändern, und zwar im selben Commit:**

1. `secure-client/allowlist.json` — der Eintrag `secureclientadditions` bekommt genau die
   Werte von oben. Der Eintrag bleibt an erster Stelle stehen.
2. `Prompt.md` — das Beispiel unter der Überschrift `### Die Mod aktualisiert sich selbst`
   bekommt genau dieselben Werte.

Der Checker vergleicht die beiden Stellen Feld für Feld (`version`, `sha256`, `url`,
`target`). Änderst du nur eine, meldet er `Fehler:`.

**Diese vier Felder wandern gemeinsam:** `version`, `sha256`, `url` und `target`. Ein Hash
gehört immer zu genau einer Version.

**Prüfe die Werte selbst**, bevor du sie einträgst:

```bash
gh api repos/LeoGoettlinger/Secure-Client/releases \
  --jq '.[] | select(.tag_name=="v1.1.4") | .assets[] | .name + " " + .digest + " " + .browser_download_url'
```

---

## 4. Aufgabe B — die 25 SHA-256 nachtragen

**Der Grund, warum das wichtig ist:** Ein Allowlist-Eintrag **ohne** SHA-256 wird vom
Client nach **Name** akzeptiert. Heute heißt das: Eine beliebige Datei, die sich als
`nrc-abstraction` ausgibt, wird als erlaubt durchgewunken. Ein Cheat-Client, der sich eine
dieser 25 IDs gibt, käme durch.

Mit SHA-256 in der Liste gilt: nur die echte Datei passt, jede andere wird entfernt.

**Wie du die Hashes bekommst:**

```bash
python3 scripts/generate_allowlist.py
```

Das Skript fragt das juengste Release des Secure Clients ab, nimmt den Hash der Mod
selbst und laedt die uebrigen JARs, um ihre Hashes zu ermitteln. Wenn ein Host nicht
erreichbar ist, warnt es und laesst den Eintrag **ohne** Hash stehen — **nicht** erfinden,
**nicht** raten.

Mit einer installierten NoRisk-Instanz geht es auch:

```bash
python3 scripts/generate_allowlist.py ~/.local/share/PrismLauncher/instances/noriskclient/new
```

**Es gibt zwei Wege, und nur diese beiden:**

1. **Die echten JARs besorgen.** Wenn du an die JARs kommst (aus einer installierten
   Instanz oder vom NoRisk-Server), lege sie unter `secure-client/files/mods/` ab. Der
   Generator uebernimmt den Hash von der Datei, die er dort findet. Das ist der bessere
   Weg, weil die Datei dann auch ohne Netz laenger laeuft.
2. **Die Dateien beim ModPack hosten.** Wenn die Originaladressen dauerhaft nicht
   erreichbar sind, leg die JARs in dieses Repo (`secure-client/files/mods/`) und lass den
   Generator die Allowlist daraus bauen. Dann zeigt die Allowlist auf den ModPack statt
   auf NoRisk.

Laeuft der Generator ohne Netz, ueberspringt er die nicht erreichbaren Adressen und macht
mit den anderen weiter. Das dauert ein paar Minuten, weil je Adresse erst das
Zeitlimit ablaeuft.

**Regel:** Ein Hash, den du nicht selbst nachgerechnet hast, kommt nicht in die Allowlist.
Ein falscher Hash ist schlimmer als ein fehlender: Der Client verwirft die Datei dann und
die Mod fehlt ohne erkennbare Ursache.

---

## 5. Was sich im Client geändert hat (Release v1.1.4)

Das Release `v1.1.4` (Commit `b733d9c`) ist das erste, das den ganzen Sicherheitsstand aus
dem Repo enthält. Das veröffentlichte `v1.1.3` war **älter** als diese Prüfungen — dort
gab es noch keine Injection-Prüfung, kein Aufräumen nach dem Beenden und keine Behandlung
gesperrter Dateien. Was sich für dich ändert:

1. **Die Prüfung läuft beim Start**, nicht erst zwei Sekunden später im Tick. Eine nicht
   erlaubte Datei wird gefunden, bevor der Spieler ins Spiel kommt.
2. **Eine gesperrte Datei wird nach dem Beenden des Spiels gelöscht.** Auf Windows hält die
   JVM die JAR einer geladenen Mod offen — ein Löschen während des Spiels schlägt fehl. Der
   Client startet erst neu, wenn die Datei wirklich weg ist.
3. **Lässt sich eine Datei nicht entfernen, läuft das Spiel nicht weiter.** Vorher konnte
   der Spieler den Bildschirm wegklicken und mit der gefundenen Datei weiterspielen.
4. **Ein Agent außerhalb des Spielverzeichnisses wird nicht gelöscht.** Er gehört dann der
   Installation (zum Beispiel dem Launcher). Das Spiel wird stattdessen gestoppt. Wenn dein
   Launcher einen Agenten mitbringt, ist das der Fall, in dem die `agents`-Liste gebraucht
   wird.
5. **JVM-Injektionen werden erkannt:** ein Agent, ein Klassenpfad (`-Xbootclasspath`), ein
   ersetzter Klassenlader (`-Djava.system.class.loader`), ein Programm beim Absturz
   (`-XX:OnError`) und Optionen aus `JDK_JAVA_OPTIONS`, `JAVA_TOOL_OPTIONS` oder
   `_JAVA_OPTIONS`.
6. **Der Attach-Mechanismus** der JVM wird beim Start geschlossen. Ein Agent kann damit
   nicht mehr von aussen in das laufende Spiel geladen werden. Nachteil: `jcmd` und
   `jstack` funktionieren auf dem Spiel danach nicht mehr.
7. **Ein Agent stoppt das Spiel immer.** Ein Agent läuft bereits im Prozess; eine gelöschte
   Datei nimmt ihn nicht heraus. Deshalb wird das Spiel gestoppt und **nicht** neu gestartet
   — die Kommandozeile enthält den Agenten ja weiterhin.
8. **Jede installierte Resource Pack-Datei wird geprüft**, auch eine, die gerade nicht
   ausgewählt ist. Ein Pack, das nur im Ordner liegt, kann jederzeit eingeschaltet werden.
   Bei Shader wird jede gewöhnliche Shader-Datei geprüft. Eine leere Liste heißt: die
   Kategorie wird gar nicht geprüft.
9. **Der Client benutzt den Ordner, den der Loader wirklich liest.** Das ist der Grund für
   den Eintrag `fabric.modsFolder` in deiner `Prompt.md` — siehe Abschnitt 6.
10. **Die Mod sucht ihre eigenen Dateien im Ordner des Launchers.** Vorher hat sie immer
    gegen `<Spielverzeichnis>/mods` geprüft und sich beim Selbst-Update selbst
    ausgesperrt: Sie darf sich nur ersetzen, wenn ihre eigene Datei in dem Ordner liegt,
    aus dem der Loader seine Mods liest. Bei einem NoRisk-Profil war das immer der falsche
    Ordner — sie hätte sich also nie aktualisiert.

**Punkt 4 ist für dich wichtig:** Wenn ein Launcher das Spiel mit einem Java-Agent startet,
dann ist das eine Verletzung und das Spiel wird gestoppt. Der Agent wird **nicht**
gelöscht, wenn er außerhalb des Spielverzeichnisses liegt — er gehört dann der Installation.

---

## 6. Der offizielle NoRisk-Launcher: was geprüft wurde

Der Launcher ist `NoRiskClient/noriskclient-launcher` (Tauri, Rust), Default-Branch `v3`.
Sein Quellcode wurde gelesen. Das Ergebnis:

**1. Der Launcher legt die Mods nicht in `<gameDir>/mods`.** Er übergibt dem Loader

```
-Dfabric.modsFolder=<Instanz>/profiles/<Profil>/mods/nrc-<Minecraft-Version>-fabric
```

Der Loader nimmt seine Mods also aus einem **eigenen Ordner je Profil und Version**. Auf
Windows liegt der Profilordner unter

```
%APPDATA%\norisk\NoRiskClientV3\data\profiles\<Profil>\mods\nrc-<Version>-fabric
```

Der Profilname hat ein Leerzeichen (zum Beispiel „Fabric 26.3"). Das ist kein Problem für
den Launcher — er gibt den Pfad als einzelnes Argument an die JVM. Der Client benutzt jetzt
denselben Ordner, sonst hätte er bei NoRisk **keine** Mod-Datei gefunden: jede nicht
erlaubte Mod hätte zur Meldung geführt, aber nicht zur Entfernung.

**2. Der Launcher bringt von sich aus keinen Java-Agent mit.** Im ganzen Quellcode gibt es
`-javaagent` nur in den Tests. Für die Regeln, die der Server an den Launcher liefert, gibt
es sogar eine eigene Whitelist (`is_allowed_jvm_flag`), die ausdrücklich ablehnt:

```
-javaagent:…   -agentpath:…   -Xbootclasspath/a:…   -XX:OnError=…
-XX:OnOutOfMemoryError=…   -XX:HeapDumpPath=…   -Djava.system.class.loader=…
-Djava.security.manager=…   -Dlog4j2.configurationFile=…   -Dfabric.addMods=…
```

Ein manipulierter „Pack" kann dem Spiel also keinen Agenten unterjubeln.

**3. Der Launcher kann eigene JVM-Argumente bekommen** (Einstellung „zusätzliche JVM-Argumente"
und die Profileinstellungen). Wenn dort ein `-javaagent` steht, ist das eine Verletzung und das
Spiel wird gestoppt — das ist gewollt und kein Fehler.

**4. Die Mods der Packs wurden mit der Allowlist verglichen.** Ausgewertet wurden die Packs
`norisk-prod`, `norisk-stable`, `norisk-nexus`, `norisk-development` und `norisk-bughunter`
aus <https://github.com/NoRiskClient/nrc-configs>. Ergebnis:

* Alle fünf Packs installieren für **Fabric ab 26.3 genau dieselben 25 Mods** — und alle 25
  stehen in der Allowlist. ✓
* `norisk-prod` hat zwar 27 Mods, aber `optifine` und `nrc-mixin-bootstrap` gibt es dort nur
  für **Forge** (1.8.9 / 1.12.2). Für Fabric 26.3 werden sie nicht installiert. ✓
* Die beiden Nightly-Mods `nrc-mini` und `nrc-standalone` stehen jetzt in der Allowlist. ✓

**Was daraus für dich folgt:**

* Die Liste `agents` im Allowlist **darf leer bleiben**, solange der offizielle Launcher
  keinen Agenten mitbringt. Füge nur etwas ein, wenn du an einer echten Installation einen
  Agenten gefunden hast, der vom Launcher selbst kommt.
* Wenn du einen Agenten einträgst, brauchst du seinen **echten SHA-256**. Ein Agent ohne
  Hash wird nicht heruntergeladen und nicht geprüft — er wird nur nach seinem Namen erkannt.

---

## 7. So prüfst du

```bash
# 1. Alles in einem Schritt: Allowlist erzeugen, pruefen, committen
#    (nimmt eine echte Instanz als Argument, sonst gibt es nichts zu sehen)
python3 scripts/update_modpack.py /pfad/zu/deiner/Instanz /pfad/zu/SC-ModPack
#    Erwartet: "Fehler: 0" und ein Commit. Gepusht wird nicht.

# 2. Nur die Konfiguration pruefen
python3 scripts/check_prompt.py secure-client --strict
#    muss mit "Fehler: 0" enden

# 3. Nur der Generator, ohne Commit
python3 scripts/generate_allowlist.py /pfad/zu/deiner/Instanz
#    Erwartet: Mods, Resource Packs und Shader in der Allowlist,
#    die Dateien unter files/, und der Checker meldet weiterhin "Fehler: 0"
```

**Und was nach dem Lauf in der Allowlist stehen muss:**

* die 25 Mods des offiziellen Packs `norisk-prod`,
* die Mod `secureclientadditions` mit `version`, `sha256` und `url` des juengsten
  Releases — als **erster** Eintrag,
* die Resource Packs und Shader der Instanz, mit ihren Dateien unter `files/`.

Und was **nicht** veraendert sein darf: `allowed-usernames.json`, `bans.json`,
`disabled-norisk-functions.json` und `forced-configs/`.

**Wenn `Fehler: 0` nicht steht, schick die Ausgabe des Checkers mit.**

---

## 8. Was du ablieferst

1. Der Eintrag `secureclientadditions` in `secure-client/allowlist.json` **und** das Beispiel
   in `Prompt.md` stehen auf **v1.1.4** mit dem SHA-256
   `5e82321a1082fd8137e74b84159fedcc606e9868b6948f835ebfe4da0fc2d832`.
2. Die 25 SHA-256, **soweit die Hosts erreichbar sind**; sonst eine Liste, welche
   Einträge noch offen sind und warum.
3. Ein PR gegen `main` des SC-ModPack-Repos, **kein** Merge — das Mergen entscheidet der
   Benutzer.

**Melde am Ende:**

* Der Diff der Allowlist
* Die Prüfung: `python3 scripts/check_prompt.py secure-client --strict` → `Fehler: 0`
* Welche SHA-256 du **nicht** eintragen konntest, mit Grund
* Die PR-Nummer

---

## 9. Was du nicht tun sollst

* **Kein Push auf `main`** — PR, dann entscheidet der Benutzer.
* **Keine Hashes raten, keine Beispiel-Hashes erfinden.** Ein erfundener Hash ist
  schlimmer als keiner.
* **Keine Versionen von Hand eintragen.** Die Version der Mod selbst kommt aus dem
  juengsten Release; `generate_allowlist.py` fragt es ab.
* **Die 25 NoRisk-Mods nicht aus der Allowlist streichen**, nur weil ihre Hashes fehlen.
  Sie stehen drin, damit der Client sie nicht entfernt, solange die Hosts nicht erreichbar
  sind.
* **`blockedKeywords` nicht auffüllen, nur um Platz zu haben.** Die Liste ist das Netz für
  den Fall, dass jemand einen Client auf die Allowlist setzt. `doomsday` ist drin; weitere
  Namen nur, wenn sie eindeutig nach einem Client benannt sind — eine zu allgemeine
  Zeichenkette würde normale Mods mittreffen, weil der Vergleich über den Namen läuft.
