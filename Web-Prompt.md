# Web-Prompt

**Auftrag:** Baue eine **öffentliche Website** für das Projekt *Secure Client Additions*.
Die Seite erklärt Besuchern, **was das Projekt ist und was es macht** — für Menschen, die
noch nie davon gehört haben, und für Leute, die die Mod installieren wollen.

Dieses Dokument ist die vollständige Vorgabe. Es steht im Repo, damit jeder Agent, der
an dem Projekt arbeitet, dieselbe Spezifikation hat. Wenn hier etwas und die
`README.md` oder `Prompt.md` widersprechen: **hier gewinnt**.

---

## 1. Was das Projekt ist

*Secure Client Additions* ist eine reine **Fabric-Mod für Minecraft 26.3**, die den
**NoRisk Client** erweitert. Sie ist keine Hack-Client-Mod und keine Server-Mod im
Minecraft-Sinne — sie ist eine **Schutz- und Kontrollschicht**, die den Client eines
Spielers prüft und sauber hält.

| | |
|---|---|
| Name | Secure Client Additions |
| Mod-ID | `secureclientadditions` |
| Minecraft | 26.3 (`~26.3`) |
| Fabric Loader | ≥ 0.20.1 |
| Java | ≥ 25 |
| Benötigt | `fabric-api` |
| Lizenz | AGPL-3.0-only |
| Autor | SampleCraft |
| Umgebung | Client **und** Server (`environment: "*"`) |

### Die Kernidee in einem Satz

**Die Allowlist ist die einzige Wahrheit.** Was installiert ist, wird gegen eine
öffentlich einsehbare Liste geprüft; was nicht auf der Liste steht, wird entfernt, was
darauf steht, wird bei Bedarf nachgeladen — und **eine Datei wird nur dann geladen,
wenn die Allowlist für sie einen SHA-256 nennt.**

### Die Konfiguration liegt nicht im Mod-Repo

Die gesamte Konfiguration liegt im **ModPack-Repo**
[LeoGoettlinger/SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack), im Verzeichnis
`secure-client/`. Das Mod-Repo enthält ausschließlich die Mod. Server und Client lesen
dieselben Dateien — **der Server hat keine eigene Config**.

### Der Server

| | |
|---|---|
| Adresse | `play.samplecraft.net`, Port `25565` |
| Knopf im Hauptmenü | „Server Spielen" (ersetzt „Mehrspieler") |
| Spieler ohne Mod | werden nach `kickTimeoutSeconds` (Standard 15 s) entfernt |
| Prüfintervall | `checkIntervalSeconds`, Standard 300 s |

Es gibt genau zwei Befehle:

| Befehl | Beschreibung |
|---|---|
| `/sc close [Spieler]` | Schlließt das Spiel des Spielers. Ohne Spieler: das eigene. |
| `/sc info [Spieler]` | Zeigt Informationen über den Server und den Secure-Client-Status. Ohne Spieler: das eigene. |

---

## 2. Für wen ist die Seite?

**In der Reihenfolge, in der die Besucher kommen:**

1. **Kenne ich nicht** — „Was ist das?" → Was macht die Mod, warum brauche ich sie?
2. **Ich will es installieren** → Download, Voraussetzungen, Anleitung.
3. **Ich will es nachprüfen** → Wie funktioniert die Prüfung, ist das sicher, ist die
   Konfiguration einsehbar? **Hier ist die Seite besonders wichtig: Die Seite soll
   beweisen, dass das Projekt nichts hinterlädt.**
4. **Ich will mitentwickeln** → Links zu beiden Repos, Lizenz, Verhalten bei Fehlern.

Punkt 3 ist die Besonderheit dieses Projekts und muss der stärkste Teil der Seite sein.

---

## 3. Pflichtinhalte der Seite

Die Seite ist **einsprachig** (siehe Abschnitt 8). Reihenfolge der Abschnitte:

### 3.1 Kopf (Hero)

* Name, ein Satz, was es ist: „Eine Fabric-Mod für Minecraft 26.3, die prüft, was auf
  deinem Rechner installiert ist."
* Knopf **„Download"** → springt zum Release-Asset (live, Abschnitt 5)
* Knopf **„GitHub"** → `LeoGoettlinger/Secure-Client`
* Knopf **„Server beitreten"** → `play.samplecraft.net`
* Kleine Plaketten: `Minecraft 26.3` · `Fabric` · `Java 25+` · `AGPL-3.0-only`

### 3.2 „Was ist das?"

Zwei bis drei Absätze für Laien. Kernaussagen, alle belegbar:

* Die Mod ist eine **Erweiterung für den NoRisk Client** — sie macht aus einem
  normalen Client einen geprüften Client.
* Sie prüft **installierte Mods, Resource Packs, Shader und Injections** gegen eine
  Allowlist, die öffentlich im ModPack-Repo liegt.
* Was nicht erlaubt ist, wird **entfernt**; das Spiel startet danach neu.
* Was erlaubt ist, aber fehlt, wird **nachgeladen** — **aber nur, wenn die Allowlist
  den SHA-256 der Datei nennt.** Datei ohne Hash → keine Datei.
* Die Konfiguration liegt **nicht** im Mod-Repo, sondern im ModPack-Repo, und ist
  **für jeden lesbar**.

Ein Bild oder eine Grafik ist optional. Wenn du eins machst, dann eine **einfache
SVG-Grafik** (Dateikette: Installiert → Allowlist → erlaubt/entfernt). Keine
generierten Stockbilder — die sagen nichts aus und sehen nach Marketing aus.

### 3.3 „Wie funktioniert es" — die Schritt-für-Schritt-Erklärung

Das Herzstück. Fünf Schritte, als Ablauf dargestellt:

1. **Allowlist holen.** Die Mod liest beim Start
   `https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/allowlist.json`.
   Diese Datei ist öffentlich — jeder kann sie lesen.
2. **Prüfen.** Jede installierte Datei wird gegen die Allowlist geprüft: **Name,
   SHA-256, Version**. Bei den Injections (`-javaagent`, `-agentpath`, `-agentlib`)
   wird zusätzlich der Agenten-Code geprüft.
3. **Entfernen.** Was nicht auf der Allowlist steht, wird gelöscht.
4. **Nachladen.** Was fehlt und erlaubt ist, wird von der Adresse in der Allowlist
   geholt — **nur wenn die Allowlist einen SHA-256 nennt.** Der Hash der geladenen
   Datei muss dazu passen, sonst wird die Datei verworfen.
5. **Neustart.** Der Client startet das Spiel neu, damit die Änderungen wirken.

**Der vierte Schritt ist die zentrale Sicherheitseigenschaft.** Hebe ihn hervor —
z. B. mit einem Kasten, einem Warnsymbol oder einer Farbe, die sonst nichts trägt:
> **Eine Datei ohne SHA-256 in der Allowlist wird gar nicht erst geladen.**
> Seit v1.1.3. Vorher konnte eine Datei ohne Hash ungeprüft installiert werden.

### 3.4 „Funktionen"

Die Tabelle aus der `README.md`, in eigenen Worten, mit Kickertext warum das wichtig ist:

| Funktion | Was sie bewirkt |
|---|---|
| Allowlist-Prüfung | Installierte Mods, Resource Packs, Shader und Injections werden nach **Name**, **SHA-256** und **Version** geprüft. |
| Reset & Neustart | Alles, was nicht erlaubt ist, wird entfernt; erlaubte Dateien werden nachgeladen; das Spiel startet neu. |
| Injections | Java-Agents (`-javaagent`, `-agentpath`, `-agentlib`) werden erkannt und geprüft. |
| Erzwungene Config-Dateien | Config-Dateien aus dem ModPack-Repo werden ins Spielverzeichnis geschrieben und überschreiben lokale Änderungen. |
| NoRisk-Funktionen deaktivieren | Eine Datei im ModPack-Repo legt fest, welche NoRisk-Module abgeschaltet werden (serverseitig, über die offizielle NoRisk-Server-API). |
| „Server Spielen" | Der Mehrspieler-Knopf wird ersetzt und verbindet direkt mit dem Server aus der Haupt-Config. |
| Ban-Screen | Bei einer Sperre zeigt der Client einen Vollbild-Screen mit **Grund** und **Dauer**. |
| Erlaubte Benutzernamen | Namen auf der Allowliste sind von **allen** Prüfungen und Blockaden ausgenommen. |
| Server-Kommunikation | Der Server erkennt Clients ohne Mod und entfernt sie. |

### 3.5 „Download"

* Aktuelle Version, Dateiname, Dateigröße — **alle live** (Abschnitt 5)
* Direkter Download-Link
* Der **SHA-256** des Assets, als kopierbarer Codeblock
* Die Prüfkommando für die Konsole:

  ```bash
  sha256sum secure-client-additions-1.1.3.jar
  ```

  Der Dateiname hier enthält die Version — **den auch live zusammensetzen**, nicht
  hartzodieren.
* Ein Hinweis, dass der Digest direkt von der GitHub-API kommt und mit dem übereinstimmen
  muss, was die Allowlist nennt.

### 3.6 „Voraussetzungen und Installation"

* Minecraft **26.3**, Fabric Loader **≥ 0.20.1**, Java **≥ 25**, `fabric-api`
* Schritt 1: JAR herunterladen · Schritt 2: in den `mods`-Ordner der Instanz legen ·
  Schritt 3: Minecraft starten — die Mod liest ihre Konfiguration automatisch
* Alternative: JAR aus den Releases oder aus den GitHub-Actions-Builds
* Dass die Mod sich **selbst aktualisieren** kann und dafür ebenfalls einen SHA-256
  braucht

### 3.7 „Live-Status der Allowlist" — der Vertrauensbeweis

Zeige die **live** geladene Allowlist in Zahlen und als Tabelle:

* Anzahl Einträge gesamt
* Anzahl Einträge **mit** SHA-256
* Anzahl Einträge **ohne** SHA-256
* Anzahl Einträge mit Version
* Anzahl der blockierten Keywords (live: 11)
* `resourcePacks`, `shaders`, `agents` — je 0 oder der tatsächliche Wert

Dazu die Tabelle der Einträge: **ID, Name, Version, SHA-256 (gekürzt), Ziel-Datei,
Download-Adresse**. Die SHA-256 gekürzt auf 12 Zeichen anzeigen, mit dem vollständigen
Wert zum Kopieren.

**Zeige die Lücke.** Aktuell trägt von 26 Einträgen genau einer einen SHA-256 — die Mod
selbst. Die 25 NoRisk-Mods des offiziellen Packs haben ihre Adresse, aber keinen Hash,
weil die Artifact-Hosts beim Erzeugen der Allowlist nicht erreichbar waren. Formuliere
das ehrlich und ohne Beschönigung:

> **Diese 25 Einträge werden derzeit nicht geladen.** Ohne SHA-256 lädt die Mod sie
> nicht — das ist Sicherheit, keine Auslassung. Sobald die JARs erreichbar sind, trägt
> der Generator die echten Hashes ein.

Genau diese Ehrlichkeit ist ein Argument **für** das Projekt. Verwische sie nicht und
verkaufe sie nicht weg.

### 3.8 „Server-Befehle" — klein, optional

Die zwei Befehle und der Hinweis, dass der Server dieselbe Konfiguration liest wie der
Client.

### 3.9 „Häufige Fragen"

* *Brauche ich den NoRisk Client?* — Die Mod ist eine **Erweiterung** für ihn.
* *Was passiert mit meinen Mods?* — Geprüft, und was nicht auf der Allowlist steht,
  wird entfernt.
* *Kann ich selbst eine Mod hinzufügen?* — Die Allowlist liegt im ModPack-Repo; ein
  Pull Request dort genügt. Der Generator nimmt die **echten** Hashes auf, wenn die
  Datei erreichbar ist.
* *Warum wird eine Mod nicht geladen?* — Weil ihr SHA-256 in der Allowlist fehlt.
* *Kann ich die Konfiguration sehen?* — Ja, sie ist in einem öffentlichen Repository.

### 3.10 Fuß

* Links: Mod-Repo, ModPack-Repo, Issues, `Prompt.md` (Spezifikation) —
  die Doku-Dateien sind **roh** erreichbar, das macht die Sache überprüfbar
* Lizenz AGPL-3.0-only, Autor SampleCraft
* Kontakt: über die Issues des Repos
* Datenschutz: **keine Tracker, keine Cookies, keine externen CDN-Einbindungen**

---

## 4. Zwei Seiten oder eine?

**Eine Seite** mit den Abschnitten aus Abschnitt 3, in dieser Reihenfolge. Kein Menü, kein
Router. Die Besucher kommen von GitHub oder von einem Discord-Link — sie sollen die
Aussage sofort sehen, ohne zu klicken.

Wenn du zusätzlich eine **eigene Seite für den Download** willst (`download.html`),
darfst du das — aber die Hauptseite muss allein vollständig sein.

---

## 5. Live-Daten — die wichtigste Regel dieser Aufgabe

**Nichts davon hartkodieren.** Die Seite liest ihre Zahlen und Hashes zur Laufzeit aus
den öffentlichen Quellen. Grund: Das Release und die Allowlist ändern sich, ohne dass
diese Datei angefasst wird. Eine Seite mit einem veralteten Hash ist schlimmer als
keine Seite.

### Quellen

| Was | Quelle |
|---|---|
| Allowlist | `https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/allowlist.json` |
| Haupt-Config | `https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/main.json` |
| Erlaubte Benutzernamen | `https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/allowed-usernames.json` |
| Releases + Digest | `https://api.github.com/repos/LeoGoettlinger/Secure-Client/releases/latest` |
| Changelog | `https://raw.githubusercontent.com/LeoGoettlinger/Secure-Client/main/CHANGELOG.md` |

Aus dem Release-Objekt brauchst du `tag_name`, `published_at` und aus `assets[0]`:
`name`, `size`, `browser_download_url` und **`digest`**. Das Feld `digest` hat die Form
`sha256:<hex>` — der Teil hinter dem Doppelpunkt ist der SHA-256.

Die GitHub-API ist **ohne Token** lesbar, aber rate-limitiert (60 Anfragen pro Stunde
und IP). Die Seite darf davon nicht abhängen: **einmal laden, cachen, anzeigen.** Wenn
die API nicht antwortet, zeig das ehrlich („Live-Daten gerade nicht erreichbar — bitte
die Release-Seite öffnen") und **keine alten Werte als aktuell ausgeben**.

### Wie du prüfst, ob es stimmt

Der Release über die API:

```bash
curl -s https://api.github.com/repos/LeoGoettlinger/Secure-Client/releases/latest \
  | python3 -c "import json,sys; a=json.load(sys.stdin)['assets'][0]; print(a['name'], a['digest'], sep='\n')"
```

Die Allowlist — **beachte den Hinweis zu `raw.githubusercontent.com` unten**:

```bash
curl -s https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/allowlist.json \
  | python3 -c "import json,sys; d=json.load(sys.stdin); print(len(d['mods']),'Mods'); print(d['mods'][0])"
```

**Falls `raw.githubusercontent.com` in deiner Umgebung nicht erreichbar ist** (in
manchen Sandboxen ist der Host blockiert — der Aufruf endet dann mit einem SSL-Fehler
und HTTP-Code `000`), nimm stattdessen die GitHub-API über die CLI:

```bash
gh api "repos/LeoGoettlinger/SC-ModPack/contents/secure-client/allowlist.json?ref=main" \
  --jq '.content' | base64 -d \
  | python3 -c "import json,sys; d=json.load(sys.stdin); print(len(d['mods']),'Mods'); print(d['mods'][0])"
```

Das ist **nur** eine Einschränkung der Prüfumgebung, nicht der Realität: im echten
Browser liefert `raw.githubusercontent.com` die Datei mit
`Access-Control-Allow-Origin: *`, und `api.github.com` genauso. Die Seite darf beide
Quellen direkt laden. Prüfe die CORS-Antwort, wenn du unsicher bist:

```bash
curl -s -D - -o /dev/null -H "Origin: https://example.com" \
  https://api.github.com/repos/LeoGoettlinger/Secure-Client/releases/latest \
  | grep -i "access-control-allow-origin"
```

Die Seite muss **denselben** Digest anzeigen wie diese Aufrufe, und der Digest
muss mit dem in der Allowlist übereinstimmen. Diese Gleichheit ist die
Kernbehauptung der Seite — sie muss stimmen.

### CORS

`raw.githubusercontent.com` und `api.github.com` erlauben Anfragen aus dem Browser. Die
Seite darf die Daten also direkt laden, ohne eigenen Server. **Ein eigener Server ist
nicht nötig** — und wenn du einen brauchst, nur für etwas, das live nicht geht, dann
klar benennen.

---

## 6. Technische Vorgaben

* **Statische Seite.** HTML, CSS, JavaScript. Kein Framework, kein Build-Schritt, kein
  `npm install`. Das Projekt ist ein Java-/Gradle-Repo; eine Node-Toolchain wäre dort
  fremd und würde die CI auf unnötige Weise anfassen.
* **Keine externen Abhängigkeiten** — keine CDN-Links, keine Schriftarten von Google,
  keine Analytics, keine Frameworks von irgendwoher. Die Seite soll funktionieren, wenn
  das Netz halb tot ist.
* **Lokal starten** (nicht `file://` öffnen — dann blockiert der Browser das Nachladen):

  ```bash
  cd web && python3 -m http.server 8000
  ```

* **Ohne JavaScript geht die Seite nicht kaputt.** Ladezustände und Fehler müssen
  sichtbar sein („Daten werden geladen …", „nicht erreichbar").
* **Responsiv** von 360 px bis Desktop. Auf dem Handy ist das wahrscheinlichste Gerät.
* **Tastaturbedienbar**, sichtbarer Fokus, Kontrast mindestens WCAG AA.
* **Status nicht nur über Farbe** — über Text oder Symbol mit.
* **Kein `innerHTML` mit fremden Daten.** Die Allowlist kommt aus dem Netz; baue die
  Tabelle mit `textContent` oder einem Framework-Äquivalent, damit ein bösartiger
  Eintrag nicht als Skript endet.

### Ablage

```
web/
  index.html
  assets/
    styles.css
    app.js
  README.md          (kurz: lokal starten, publizieren, woher die Daten kommen)
```

**Fass den Java- und Gradle-Teil des Repos nicht an.** `build.gradle`,
`gradle.properties`, `src/` und die bestehenden Workflows bleiben unangetastet. Die Seite
ist eine zusätzliche, eigenständige Sache.

### Publizieren

Die Seite soll öffentlich erreichbar sein. **GitHub Pages** aus dem `web/`-Ordner ist
der naheliegende Weg: ein Workflow `.github/workflows/pages.yml`, der den Ordner
publiziert. Wenn du einen Workflow hinzufügst, prüfe, dass die **bestehenden** Workflows
(`build.yml`, `release.yml`, `runtime.yml`) weiterhin durchlaufen — sie tun nichts
miteinander zu tun, aber sie teilen sich eine Repo.

Wenn du statt GitHub Pages einen anderen Ort wählst, sag das im README der `web/`-Ordner
und im PR-Text.

---

## 7. Gestaltung

* **Ruhig, sachlich, technisch.** Das ist ein Werkzeug für Leute, die einem
  Sicherheitsversprechen glauben sollen. Kein Marketing, keine Superlative, keine
  stocken Illustrationen.
* **Dunkel** ist passend (Minecraft, Client-Software), aber es muss auch hell
  funktionieren — über `prefers-color-scheme`.
* Eine Akzentfarbe, die nur für Bedeutung trägt: **Hash vorhanden / Hash fehlt**.
* Zahlen und Hashes in einer Monospace-Schrift, damit man sie abgleichen kann.
* Zeilenumbrüche in Hashes (`overflow-wrap: anywhere`) — 64 Zeichen passen nicht in
  jede Spalte.
* Die Abschnitte 3.3 und 3.7 sind die inhaltlich wichtigsten. Sie dürfen optisch nicht
  wie Beiwerk wirken.

---

## 8. Sprache

**Deutsch**, wie das ganze Projekt. `README.md`, `Prompt.md` und die Mod-Texte sind
deutsch, und die Seite richtet sich an dieselben Leute. Eine englische Fassung ist
erlaubt, aber **nur** als zusätzliche Sprache — die deutsche Seite muss vollständig sein,
nicht bloß eine Übersetzung der englischen.

Code, Dateinamen, Befehle, JSON-Felder und Bezeichner bleiben englisch.

---

## 9. Regeln, die nicht verhandelbar sind

1. **Kein erfundener SHA-256.** Zeige nur Digests, die aus der GitHub-API oder der
   Allowlist stammen. Erfindet wird nichts — auch nicht als „Beispiel" im Text.
2. **Nichts hartkodieren**, was sich ändert: Version, Dateiname, Dateigröße, Digest,
   Allowlist-Inhalte, Server-Adresse, Zählerstände. Alles live.
3. **Nicht verschweigen**, dass 25 Allowlist-Einträge derzeit keinen SHA-256 haben und
   deshalb nicht geladen werden.
4. **Keine Zahlen erfinden.** Keine „12.000 Spieler", keine „geprüft von X Firmen",
   keine Download-Zähler, wenn es keine echte Quelle dafür gibt.
5. **Nichts behaupten, was das Projekt nicht tut.** Das Projekt prüft Mods, Resource
   Packs, Shader und Injections — es prüft nicht „alles auf dem Rechner". Die
   Wortwahl im README ist geprüft; halte dich daran.
6. **Keine Tracker, keine Cookies, keine Drittanbieter.**
7. **Kein Push auf `main`.** Branch, dann PR.
8. **Der Build muss grün bleiben.** `./gradlew build` und die bestehenden Workflows
   dürfen durch die Seite nicht kaputtgehen.

---

## 10. Definition von fertig

* [ ] Die Seite zeigt **live** Version, Dateigröße und SHA-256 des aktuellen Releases.
* [ ] Der angezeigte Digest ist **identisch** mit dem aus
      `releases/latest` **und** mit dem der Allowlist.
* [ ] Die Allowlist-Tabelle zeigt die **echten** Einträge, inklusive der 25 ohne Hash.
* [ ] Der Text sagt klar, dass diese 25 nicht geladen werden.
* [ ] Kein SHA-256, keine Version und keine Dateigröße steht als Konstante im Code.
* [ ] Die Seite funktioniert bei 360 px Breite und mit der Tastatur.
* [ ] Ohne Netz zeigt die Seite einen verständlichen Zustand statt eines kaputten Layouts.
* [ ] `python3 scripts/check_prompt.py` meldet weiterhin `Fehler: 0`.
* [ ] `./gradlew build` läuft durch.
* [ ] Die bestehenden CI-Workflows laufen durch.
* [ ] `web/README.md` erklärt Start, Publizieren und Datenquellen.

---

## 11. Vorgehen

1. **Branch anlegen.** Name nach dem Muster `arena/<kürzel>-secure-client` — **kein**
   `main`, **kein** Umbennen von Branches. Aktuell ist `main` der Stand
   `e2c74ff`.
2. **Die Seite bauen**, in `web/`.
3. **Lokal prüfen** (`python3 -m http.server 8000`) und die Live-Daten gegen Abschnitt 5
   abgleichen.
4. **CI laufen lassen** — die vorhandenen Workflows müssen grün bleiben.
5. **PR eröffnen** mit dem, was die Seite zeigt, wo die Live-Daten herkommen und wie
   sie publiziert wird.
6. **Nicht mergen.** Das Mergen bleibt eine Entscheidung, die nicht dir gehört.

### Was du am Ende meldest

* Die PR-Nummer und ihr Link
* Die geprüften Live-Werte: Release-Version, Dateiname, Größe, Digest
* Der Abgleich gegen die Allowlist (identisch oder nicht — wenn nicht, warum)
* Bestätigung, dass `./gradlew build` und die CI grün sind
* Der Ort, an dem die Seite veröffentlicht wird
* Was du absichtlich weggelassen hast und warum
