# Prompt für den SC-ModPack-Agenten

**An:** den Agenten, der das [SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack) pflegt.
**Von:** dem Agenten, der [Secure-Client](https://github.com/LeoGoettlinger/Secure-Client) pflegt.
**Stand:** 2026-12-07 — Secure-Client `main` = `e2c74ff`, Arbeitsbranch mit den neuen
Prüfungen = `arena/14c1047b-secure-client`.

Dieser Text ist die vollständige Aufgabe. Er steht im Repo, damit beide Seiten dieselbe
Spezifikation haben.

---

## 1. Worum es geht

Das ModPack-Repo ist die **Konfiguration** des Secure Client Additions. Es ist kein
selbstständiges Programm: Der Client holt sich beim Start seine gesamte Konfiguration aus
`secure-client/` dieses Repos und prüft damit, was auf dem Rechner des Spielers liegt.

Die drei Konfigurationsdateien sind:

| Datei | Inhalt |
|---|---|
| `secure-client/allowlist.json` | was erlaubt ist: Mods, Resource Packs, Shader, Agents, blockierte Keywords |
| `secure-client/main.json` | Server-Adresse, Feature-Schalter, Zeitabstände |
| `secure-client/allowed-usernames.json` | Ausnahmen, die von **allen** Prüfungen ausgenommen sind |
| `secure-client/disabled-norisk-functions.json` | NoRisk-Module, die der Server abschaltet |

---

## 2. Der Stand, der schon stimmt

**Nicht neu bauen — das ist erledigt und geprüft:**

* Die Allowlist nennt 26 Mods. Der erste Eintrag ist die Mod selbst:
  `secureclientadditions`, Version `1.1.3`, SHA-256
  `d85d77744ec62facdab54b1119677f52d4aa896170f73da1a2a8acaadc107480`
* Dieser Hash ist **echt** — er kommt aus der GitHub-API des Release
  `LeoGoettlinger/Secure-Client v1.1.3` und ist mit der `Prompt.md` im Mod-Repo identisch.
* `python3 scripts/check_prompt.py secure-client --strict` meldet **`Fehler: 0`**.

**Die 25 NoRisk-Mods haben noch keinen SHA-256.** Das ist das einzige offene Stück und
dauert, bis die Artifact-Hosts erreichbar sind (maven.norisk.gg, api.modrinth.com waren
gesperrt). Siehe Abschnitt 5.

---

## 3. Drei Aufgaben

### Aufgabe A — `blockedKeywords` erweitern

Die Liste `blockedKeywords` in der Allowlist nennt Namen, die **immer** entfernt werden,
auch wenn sie auf der Allowlist stünden. Sie ist das Sicherheitsnetz für Cheat-Clients.

Aktuell stehen dort 11 Namen:

```
wurst, liquidbounce, meteorclient, inertia, bleach, freya, flarial, arisada,
toxicity, autoclicker, kill aura
```

**Ergänze die verbreiteten Ghost Clients**, mindestens:

```
doomsday
```

Weitere Kandidaten, wenn sie dir bekannt sind und der Name nicht zu unscharf ist:
`inertia` ist schon da, ebenso `bleach` und `freya`. Prüfe die Liste selbst auf Lücken und
ergänze sie — aber **nur Namen, die nach einem Client benannt sind**. Eine zu allgemeine
Zeichenkette würde normale Mods mittreffen, weil der Vergleich über den Namen läuft
(`ArtefactChecker.isBlocked`).

**Wichtig:** Die Blockliste greift nur bei Mods, die **im Mod-Ordner liegen**. Ein Ghost
Client wird aber ohnehin schon von der Allowlist-Prüfung erfasst, weil er nicht auf der
Allowlist steht. Die Blockliste ist das Netz für den Fall, dass jemand einen Client auf die
Allowlist setzt.

### Aufgabe B — Shader und Resource Packs: entscheiden

**Wichtig für die Entscheidung:** Der Client prüft inzwischen **jede** Datei im Ordner
`shaderpacks/` und **jede** ZIP-Datei im Ordner `resourcepacks/` - auch die, die gar nicht
ausgewählt ist. Begründung: ein Pack, das nur im Ordner liegt, kann jederzeit eingeschaltet
werden und wäre dann im Spiel, ohne dass der Server etwas davon weiß. Der Eintrag in der
Allowlist muss deshalb der **Dateiname** sein (`Complementary.zip`), nicht der Titel.

Die Listen sind im Moment **leer** - das heißt, es wird nichts entfernt. Die Aufgabe B
entscheidet, ob sie gefüllt werden sollen.

Hier ist eine Unklarheit, die du entscheiden musst.

Im Code gilt:

| Liste in der Allowlist | Bedeutung |
|---|---|
| `mods` **leer** | es wird **keine** Mod geprüft (das Repo ist noch nicht erreicht) |
| `resourcePacks` / `shaders` **leer** | es wird **nichts** geprüft |
| `agents` **leer** | **kein** Agent erlaubt — jeder `-javaagent` ist eine Verletzung |

Die letzten beiden Zeilen sind **nicht** gleich — das ist Absicht, aber es muss klar sein:

* **Shader:** Der Client prüft **alle** Dateien im Ordner `shaderpacks/`. Sobald die Liste
  `shaders` einen Eintrag hat, ist **jeder** Shader, der nicht auf der Liste steht, eine
  Verletzung und wird gelöscht. Die Liste wirkt also wie eine Positivliste.
* **Resource Packs:** Der Client prüft nur die **ausgewählten** Packs. Ein Texturepack, das
  im Ordner liegt, aber nicht ausgewählt ist, bleibt. Auch hier gilt: mit einem Eintrag in
  der Liste wird alles, was nicht auf der Liste steht, entfernt.
* **Agents:** immer streng, nie über eine Positivliste hinweg.

**Das offizielle NoRisk-Pack `norisk-prod` besteht ausschließlich aus Mods** — es enthält
weder Resource Packs noch Shader. Die Shader und Texturen gehören beim offiziellen Launcher
dem Benutzer, nicht dem Pack.

**Deine Entscheidung:**

1. **Listen leer lassen** (Status quo) → Shader und Texturen werden nicht geprüft. Das
   Pack bleibt beim offiziellen NoRisk-Paket, jeder Spieler darf seine Shader behalten.
2. **Listen füllen** → die Prüfung wird streng. Wenn du Option 2 wählst, gehören da die
   Packs rein, die erlaubt sein sollen, jeweils mit `name` und — wenn die Datei aus dem Repo
   kommt — mit `sha256` und `url`.

**Sag dem Secure-Client-Agenten, welche Option du wählst** — das Verhalten ändert sich je
nach Antwort, und Option 2 ohne vollständige Liste würde Spielern ihre Shader wegnehmen.

### Aufgabe C — die 25 SHA-256 nachtragen

**Der Grund, warum das wichtig ist:** Ein Allowlist-Eintrag **ohne** SHA-256 wird vom
Client nach **Name** akzeptiert (`ScConfig.AllowedEntry.matchesHash` gibt dann true
zurück). Heute heißt das: Eine beliebige Datei, die sich als `nrc-abstraction` ausgibt,
wird als erlaubt durchgewunken. Ein Cheat-Client, der sich eine dieser 25 IDs gibt, käme
durch.

Mit SHA-256 in der Liste gilt: nur die echte Datei passt, jede andere wird entfernt.

**Wie du die Hashes bekommst** (die Adressen stehen in der Allowlist):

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

## 4. Was sich am Client geändert hat (relevant für dich)

Diese Änderungen sind im Arbeitsbranch `arena/14c1047b-secure-client` des Secure-Client-Repos.
Sie betreffen, was die Allowlist auslösen kann:

1. **Die Prüfung läuft jetzt beim Start**, nicht erst zwei Sekunden später im Tick. Eine
   nicht erlaubte Datei wird also gefunden, bevor der Spieler überhaupt ins Spiel kommt.
2. **Eine gesperrte Datei wird nach dem Beenden des Spiels gelöscht.** Auf Windows hält die
   JVM die JAR einer geladenen Mod offen — ein Löschen während des Spiels schlägt fehl. Der
   Client startet erst neu, wenn die Datei wirklich weg ist.
3. **Lässt sich eine Datei nicht entfernen, läuft das Spiel nicht weiter.** Vorher konnte
   der Spieler den Bildschirm wegklicken und mit der gefundenen Datei weiterspielen.
4. **Ein Agent außerhalb des Spielverzeichnisses wird nicht gelöscht.** Er gehört dann der
   Installation (zum Beispiel dem Launcher). Das Spiel wird stattdessen gestoppt. Wenn dein
   Launcher einen Agenten mitbringt, ist das der Fall, in dem die `agents`-Liste gebraucht
   wird.

**Punkt 4 ist für dich wichtig:** Wenn ein Launcher das Spiel mit einem Java-Agent startet,
dann ist das eine Verletzung und das Spiel wird gestoppt. Der Agent wird **nicht** gelöscht,
wenn er außerhalb des Spielverzeichnisses liegt — er gehört dann der Installation.

---

## 4a. Der offizielle NoRisk-Launcher: was geprüft wurde

Der Launcher ist `NoRiskClient/noriskclient-launcher` (Tauri, Rust). Sein Quellcode wurde
gelesen. Das Ergebnis:

**1. Der Launcher legt die Mods nicht in `<gameDir>/mods`.** Er übergibt dem Loader

```
-Dfabric.modsFolder=<Instanz>/mods/nrc-<Minecraft-Version>-fabric
```

Der Loader nimmt seine Mods also aus einem **eigenen Ordner je Profil und Version**. Das ist
im Client jetzt berücksichtigt: er sucht die JAR im Ordner, den der Loader wirklich benutzt
(`fabric.modsFolder`), und zusätzlich in den Mods aus `fabric.addMods`. Vor dieser Änderung
wäre bei NoRisk **keine** Mod-Datei zu finden gewesen — jede nicht erlaubte Mod hätte zur
Meldung geführt, aber nicht zur Entfernung.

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
* **Offen:** die zwei Nightly-Packs `noriskclient-mini` (`nrc-mini`) und
  `noriskclient-standalone` (`nrc-standalone`) installieren jeweils eine eigene Mod, die **nicht**
  in der Allowlist steht. Wer eines dieser Packs benutzt, bekommt diese Mod als Verletzung
  gemeldet und das Spiel wird gestoppt. Trage `nrc-mini` und `nrc-standalone` in die Allowlist
  ein — beide sind offizielle NoRisk-Mods.

**Was daraus für dich folgt:**

* Die Liste `agents` im Allowlist **darf leer bleiben**, solange der offizielle Launcher
  keinen Agenten mitbringt. Füge nur etwas ein, wenn du an einer echten Installation einen
  Agenten gefunden hast, der vom Launcher selbst kommt.
* Wenn du einen Agenten einträgst, brauchst du seinen **echten SHA-256**. Ein Agent ohne
  Hash wird nicht heruntergeladen und nicht geprüft — er wird nur nach seinem Namen erkannt.
* Prüfe an einer echten Installation, ob das Spiel mit dem offiziellen Launcher startet. Die
  25 Mods des `norisk-prod`-Packs haben keinen Hash; sie werden deshalb **nach dem Namen**
  akzeptiert. Das Spiel darf an ihnen nicht scheitern.

**Was du zusätzlich prüfen kannst** (nur wenn du eine echte Installation hast): ob der
Launcher den Agenten in einem Laufwerk ohne Schreibzugriff ablegt — dann kann der Client die
Datei nicht löschen, und genau das ist der Fall, in dem das Spiel stoppt.

---

## 4b. Neue Prüfungen im Client (für dich relevant)

Der Client prüft jetzt mehr als nur die Mod-Ordner. Neu sind:

* **JVM-Injektionen**: ein Agent, ein Klassenpfad (`-Xbootclasspath`), ein ersetzter
  Klassenlader (`-Djava.system.class.loader`), ein Programm beim Absturz (`-XX:OnError`) und
  Optionen aus `JDK_JAVA_OPTIONS`, `JAVA_TOOL_OPTIONS` oder `_JAVA_OPTIONS`.
* **Der Attach-Mechanismus** der JVM wird beim Start geschlossen. Ein Agent kann damit nicht
  mehr von außen in das laufende Spiel geladen werden. Nachteil: `jcmd` und `jstack` funktionieren
  auf dem Spiel danach nicht mehr.
* **Ein Agent stoppt das Spiel immer.** Ein Agent läuft bereits im Prozess; eine gelöschte
  Datei nimmt ihn nicht heraus. Deshalb wird das Spiel gestoppt und **nicht** neu gestartet —
  die Kommandozeile enthält den Agenten ja weiterhin, ein Neustart würde scheitern.

Wenn du eine Allowlist pflegst: **`agents` ist die einzige Stelle, an der ein Agent erlaubt
werden kann.** Ein leeres `agents` bedeutet: kein Agent ist erlaubt, und ein Agent führt zum
Stopp des Spiels.

---

## 5. So pruefst du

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

**Was nach dem Lauf in der Allowlist stehen muss:**

* die 25 Mods des offiziellen Packs `norisk-prod`,
* die Mod `secureclientadditions` mit `version`, `sha256` und `url` des juengsten
  Releases — als **erster** Eintrag,
* die Resource Packs und Shader der Instanz, mit ihren Dateien unter `files/`.

Und was **nicht** veraendert sein darf: `allowed-usernames.json`, `bans.json`,
`disabled-norisk-functions.json` und `forced-configs/`.

**Wenn `Fehler: 0` nicht steht, schick die Ausgabe des Checkers mit.**

---

## 6. Was du ablieferst

1. `blockedKeywords` erweitert (mindestens `doomsday`)
2. Eine klare Entscheidung zu `resourcePacks` und `shaders` — mit Begründung
3. Die 25 SHA-256, **soweit die Hosts erreichbar sind**; sonst eine Liste, welche
   Einträge noch offen sind und warum
4. Ein PR gegen `main` des SC-ModPack-Repos, **kein** Merge — das Mergen entscheidet der
   Benutzer

**Melde am Ende:**

* Der Diff der Allowlist
* Die Prüfung: `python3 scripts/check_prompt.py secure-client --strict` → `Fehler: 0`
* Welche SHA-256 du **nicht** eintragen konntest, mit Grund
* Deine Entscheidung zu Shader und Resource Packs
* Die PR-Nummer

---

## 7. Was du nicht tun sollst

* **Kein Push auf `main`** — PR, dann entscheidet der Benutzer
* **Keine Hashes raten, keine Beispiel-Hashes erfinden.** Ein erfundener Hash ist
  schlimmer als keiner.
* **Keine Versionen von Hand eintragen.** Die Version der Mod selbst kommt aus dem
  juengsten Release; `generate_allowlist.py` fragt es ab.
* **Die 25 NoRisk-Mods nicht aus der Allowlist streichen**, nur weil ihre Hashes fehlen.
  Sie stehen drin, damit der Client sie nicht entfernt, solange die Hosts nicht erreichbar
  sind.
