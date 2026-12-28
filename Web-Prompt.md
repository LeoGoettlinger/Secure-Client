# Web-Prompt

**Auftrag:** Baue eine **öffentliche Website** für das Projekt *Secure Client Additions*.
Die Seite erklärt Menschen, **was die Mod ist und was sie macht**.

Sie ist eine Website, kein Handbuch. Wer sie öffnet, will wissen: *Was ist das? Was
macht es? Kann ich das benutzen?* — und dann ist die Seite gut. Alles, was darüber
hinausgeht, hat einen Link zum Repository und gut.

**Leitgedanke:** *Die Seite erklärt. Das Repository beweist.* Die Seite kopiert nicht
die Allowlist, die Checklisten oder die Spezifikation — sie verlinkt darauf. Wer
nachprüfen will, prüft im Repository nach.

---

## 1. Was das Projekt ist

Kurz, damit du es in eigenen Worten erklären kannst:

*Secure Client Additions* ist eine **Fabric-Mod für Minecraft 26.3**, die den
**NoRisk Client** erweitert. Sie ist eine Schutz- und Kontrollschicht: Sie prüft, was
auf einem Rechner installiert ist, und hält den Client sauber.

| | |
|---|---|
| Minecraft | 26.3 |
| Fabric Loader | ≥ 0.20.1 |
| Java | ≥ 25 |
| Benötigt | `fabric-api` |
| Lizenz | AGPL-3.0-only |
| Autor | SampleCraft |

Die gesamte Konfiguration liegt **nicht** im Mod-Repo, sondern im ModPack-Repo
[SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack) — öffentlich und für jeden
lesbar. Der Server liest dieselben Dateien wie der Client.

**Server:** `play.samplecraft.net` · Port `25565` · Der Mehrspieler-Knopf wird zu
„Server Spielen".

### Der Stand der veröffentlichten Seite

Die Seite unter <https://leogoettlinger.github.io/Secure-Client-Additions-WEB/> ist
**deutsch, statisch und ohne JavaScript**. Was fehlt, ist deine Aufgabe:

* **keine Live-Daten** — Version, Größe und SHA-256 stehen gar nicht auf der Seite,
* **kein Download-Abschnitt** und **kein SHA-256-Block** zum Nachprüfen,
* **keine Fragen und Antworten** (Abschnitt 2),
* **keine Links** nach außen (Mod-Repo, ModPack-Repo, Issues, `Prompt.md`, `CHANGELOG.md`),
* und sie behauptet an zwei Stellen, der Client **lösche** Dateien — und an anderen,
  er **sperre** sie. Beides stimmt nicht mehr: der Client ändert **keine** Datei. Er prüft
  nur und meldet. Diese Stellen müssen raus und durch die Meldung ersetzt werden.

Der Ordner `web/` enthält heute nur `index.html` und `style.css`.

---

## 2. Was auf die Seite muss

### Kopf

* Name, ein Satz: „Eine Fabric-Mod für Minecraft 26.3, die prüft, was auf deinem
  Rechner installiert ist."
* Knopf **„Download"**, Knopf **„Server beitreten"**, Knopf **„GitHub"**
* Plaketten: `Minecraft 26.3` · `Fabric` · `Java 25+` · `AGPL-3.0-only`

### „Was ist das?"

Zwei bis drei Absätze, ohne Fachbegriffe. Sinn:

* Die Mod ist eine **Erweiterung für den NoRisk Client** — sie macht aus einem normalen
  Client einen geprüften Client.
* Sie prüft **installierte Mods, Resource Packs, Shader und Injections** gegen eine
  Allowlist — eine Liste, die öffentlich im Repository liegt und jeder nachlesen kann.
* Was nicht auf der Liste steht, wird **gemeldet** — die Datei bleibt unverändert auf
  der Platte, bis der Spieler sie selbst entfernt. Was darauf steht, aber fehlt, wird
  ebenfalls gemeldet (die Mod lädt nichts nach). Die einzige Datei, die die Mod selbst
  lädt, ist ihre eigene JAR bei einer Aktualisierung.
* Steht in der Liste ein **SHA-256**, wird die Datei **festgepinnt** geprüft: nur genau
  diese Datei gilt als erlaubt. Das ist die wichtigste Sicherheitseigenschaft des
  Projekts.

### „Was macht die Mod?"

Stichpunkte, je ein Satz, mit Kickertext warum das wichtig ist:

| | |
|---|---|
| **Prüft** | Mods, Resource Packs, Shader und Injections — nach Name, SHA-256 und Version. |
| **Meldet** | Alles, was nicht erlaubt ist — im Spiel (Warnbildschirm) und an den Server, der den Spieler hinauswirft. Die Datei bleibt unverändert liegen: **umbenannt, gelöscht oder nachgeladen wird nichts**. |
| **Ändert nichts** | Keine Datei wird heruntergeladen, ersetzt oder geschrieben — auch keine Config-Datei. Die einzige Ausnahme ist die Mod selbst bei ihrer Aktualisierung. |
| **Blockiert den Beitritt** | Solange ein Verstoss vorliegt, geht es nicht auf den Server — mit einem „Erneut prüfen"-Knopf nach jeder eigenen Änderung. |
| **Schaltet Module ab** | Bestimmte Funktionen des NoRisk Clients werden serverseitig deaktiviert. |
| **Ersetzt den Mehrspieler-Knopf** | „Mehrspieler" wird zu „Server Spielen" und verbindet direkt mit dem eigenen Server. |
| **Zeigt Sperren an** | Bei einer Sperre erscheint ein Bildschirm mit Grund und Dauer. |
| **Kennt Ausnahmen** | Bestimmte Benutzernamen sind von allen Prüfungen ausgenommen. |
| **Erkennt Clients ohne Mod** | Der Server entfernt Spieler, die ohne die Mod verbunden sind. |

### „Wie funktioniert die Prüfung?"

Vier Schritte, als Ablauf dargestellt, in normaler Sprache:

1. **Liste holen.** Beim Start liest die Mod die Allowlist aus dem öffentlichen
   Repository.
2. **Prüfen.** Jede installierte Datei wird verglichen: Name, SHA-256, Version.
3. **Melden.** Was nicht erlaubt ist, wird dem Spieler gezeigt — die Datei bleibt
   unverändert auf der Platte. Der Beitritt zum Server ist blockiert, bis alles passt.
4. **Server entscheidet.** Der Server prüft denselben Report gegen dieselbe Liste und
   wirft Spieler mit Verstössen hinaus. Entfernen muss die Datei der Spieler selbst.

Der dritte Schritt ist die Kernzusage des Projekts: nichts wird angefasst. Hebe ihn hervor.

### „Download und Installation"

* Aktuelle Version, Dateiname, Dateigröße — **live** (siehe Abschnitt 4)
* Direkter Download-Link
* Der **SHA-256** der Datei, als kopierbarer Block, mit dem `sha256sum`-Befehl zum
  Nachprüfen
* Voraussetzungen: Minecraft 26.3, Fabric Loader ≥ 0.20.1, Java ≥ 25, `fabric-api`
* Installation in drei Schritten: JAR herunterladen → in den `mods`-Ordner legen →
  Minecraft starten. Die Mod liest ihre Konfiguration von selbst.

### „Fragen, die Leute stellen"

* *Brauche ich den NoRisk Client?* — Die Mod ist eine **Erweiterung** für ihn.
* *Was passiert mit meinen Mods?* — Geprüft. Was nicht erlaubt ist, wird gemeldet; die Datei bleibt liegen, bis du sie selbst entfernst.
* *Kann ich selbst eine Mod hinzufügen?* — Die Allowlist liegt im ModPack-Repository;
  ein Pull Request dort genügt.
* *Warum gilt eine Mod als Verstoss?* — Weil sie nicht auf der Allowlist steht oder ihr SHA-256 bzw. ihre Version nicht zum Eintrag passt.
* *Kann ich nachsehen, was erlaubt ist?* — Ja, die Liste ist öffentlich im Repository.

### Fuß

* Links: Mod-Repo, ModPack-Repo, Issues, `Prompt.md` (die vollständige Spezifikation),
  `CHANGELOG.md`
* Lizenz AGPL-3.0-only, Autor SampleCraft
* Ein Satz, wie man Kontakt aufnimmt (über die Issues)

---

## 3. Wie es klingen soll

* **Ruhig, sachlich, technisch.** Das ist ein Werkzeug für Leute, die einem
  Sicherheitsversprechen glauben sollen. Keine Superlative, keine Marketing-Sprache,
  keine erfundenen Zahlen („12.000 Spieler", „geprüft von …").
* **Deutsch**, wie das ganze Projekt. Code und Dateinamen bleiben englisch.
* **Dunkel** passt, muss aber auch hell funktionieren.
* **Eine Akzentfarbe**, die nur für Bedeutung trägt: vorhanden / fehlt.
* Hashes und Zahlen in Monospace, damit man sie abgleichen kann. Zeilenumbrüche in
  langen Hashes erlauben.
* Responsiv ab 360 px, tastaturbedienbar, Status nie nur über Farbe.

---

## 4. Zwei Regeln

**1. Nichts erfinden, nichts hartkodieren.** Version, Dateiname, Größe und Digest
stehen nicht als Konstante im Code — die Seite liest sie zur Laufzeit aus den
öffentlichen Quellen:

* Release: `https://api.github.com/repos/LeoGoettlinger/Secure-Client/releases/latest`
  (darin `assets[0].digest`, Form `sha256:<hex>`)
* Allowlist: `https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/allowlist.json`

Wichtig: **Ein erfundener oder veralteter SHA-256 ist schlimmer als keiner.** Zeige
lieber „Daten gerade nicht erreichbar" und einen Link zur Release-Seite, als einen alten
Wert als aktuell auszugeben. Und: **Zeige nur Digests, die wirklich aus der API oder
der Allowlist stammen** — erfundene Beispiel-Hashes, auch als „nur so als Beispiel",
sind tabu.

*Randnotiz:* In manchen Sandboxen ist `raw.githubusercontent.com` blockiert. Für die
Prüfung nimm dann `gh api "repos/LeoGoettlinger/SC-ModPack/contents/secure-client/allowlist.json?ref=main" --jq .content | base64 -d`.
Im echten Browser funktioniert die Raw-Adresse problemlos.

**2. Die Lücke benennen, aber nicht zum Hauptthema machen.**

Von den 26 Einträgen der Allowlist trägt derzeit genau einer einen SHA-256 — die Mod
selbst. Die 25 NoRisk-Mods haben ihre Adresse, aber keinen Hash, weil die
Artifact-Hosts beim Erzeugen der Liste nicht erreichbar waren. **Diese 25 werden
deshalb nicht geladen.** Das ist Sicherheit, keine Auslassung.

Ein Satz auf der Seite reicht dafür. Keine Tabelle, keine Zählerstände, keine Liste
der 25 Einträge — dafür gibt es den Link auf die Allowlist. Wer es genauer wissen
will, öffnet das Repository.

---

## 5. Technik in einem Absatz

Statische Seite: HTML, CSS, JavaScript. **Kein Framework, kein Build-Schritt, kein
`npm install`** — eine Node-Toolchain wäre in einem Projekt ohne Node fremd. **Keine
externen Abhängigkeiten**, keine CDN-Links, keine Tracker, keine
Cookies: die Seite soll funktionieren, wenn das Netz halb tot ist.

**Wo die Seite liegt:** im Repository **[Secure-Client-Additions-WEB](https://github.com/LeoGoettlinger/Secure-Client-Additions-WEB)**,
im Ordner `web/`. Dort wird sie bereits veröffentlicht — `.github/workflows/pages.yml`
lädt genau diesen Ordner zu GitHub Pages hoch, die Seite ist öffentlich unter
<https://leogoettlinger.github.io/Secure-Client-Additions-WEB/> erreichbar. **Arbeite in
diesem Repository**, nicht im Java-/Gradle-Repo `Secure-Client`: dort gibt es keinen
`web/`-Ordner, und eine zweite Seite an einem zweiten Ort würde nur auseinanderlaufen.
Das Java-/Gradle-Repo bleibt unangetastet — es wird nichts daran geändert.

Der Ordner `web/` enthält `index.html` und `style.css`. JavaScript kommt **dazu** (eine
eigene Datei, kein Framework), weil die Seite ihre Live-Werte aus den öffentlichen
Quellen holen muss.

Zum Entwickeln reicht ein einfacher Server (`python3 -m http.server 8000`); die Seite
darf nicht per Doppelklick über `file://` geöffnet werden, sonst blockiert der Browser
das Nachladen der Daten.

---

## 6. Fertig, wenn

- [ ] Die Seite zeigt die **aktuelle** Version, Größe und den **echten** SHA-256 des
      Releases, live geholt.
- [ ] Dieser SHA-256 stimmt mit dem in der Allowlist überein.
- [ ] Kein SHA-256 und keine Version steht als Konstante im Code.
- [ ] Keine erfundenen Zahlen, keine erfundenen Hashes, keine erfundenen Nutzerzahlen.
- [ ] Die Seite funktioniert bei 360 px Breite und mit der Tastatur.
- [ ] Der Workflow `Pages` läuft nach dem Merge durch, und die Seite ist öffentlich
      unter <https://leogoettlinger.github.io/Secure-Client-Additions-WEB/> erreichbar.
- [ ] Das Java-/Gradle-Repo `Secure-Client` ist **unverändert** — dort wurde nichts
      angefasst.
- [ ] Die Seite behauptet **nirgends**, dass der Client Dateien löscht, sperrt,
      umbenennt oder nachlädt. Richtig ist: er prüft nur und meldet.

---

## 7. Vorgehen

1. **Branch anlegen** nach dem Muster `arena/<kürzel>-secure-client-additions-web`.
   **Nicht** auf `main` arbeiten, **nicht** mergen.
2. Seite bauen, lokal prüfen, Live-Werte gegen Abschnitt 4 abgleichen.
3. **PR eröffnen** mit dem, was die Seite zeigt, woher die Daten kommen und wo sie
   veröffentlicht wird.
4. **Nicht mergen.** Das Mergen bleibt eine Entscheidung, die nicht dir gehört.

**Melde am Ende:** PR-Nummer und Link, die geprüften Live-Werte (Version, Dateiname,
Größe, Digest) und den Abgleich gegen die Allowlist, den Ort der Veröffentlichung, und
was du absichtlich weggelassen hast.
