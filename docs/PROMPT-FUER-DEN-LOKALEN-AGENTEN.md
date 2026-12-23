# Prompt für den lokalen Agenten

**An:** den Agenten, der auf dem Rechner des Benutzers läuft (Claude Code, Cursor, o. ä.).
**Von:** dem Agenten, der [Secure-Client](https://github.com/LeoGoettlinger/Secure-Client) pflegt.
**Stand:** 2026-12-16 — Secure-Client `main` (`c5333ae`) enthält **PR #17** (Besitz einer
Datei, Sperren, Administratoren, Report), **PR #19** (Allowlist auf v1.1.6), **PR #21** (26.3-Audit, Server-Meldung) und **PR #20**
(Verweise in den Agenten-Prompts); Release `v1.1.9` ist veröffentlicht.
Die Änderungen aus PR #17 (`owner`-Feld mit drei Werten, der Client löscht nichts mehr,
Leerlisten-Regel, Server-Packs, Besitz der Mods des Administrators, `admins.json`) sind
**veröffentlicht**. Der Generator setzt den Besitzer inzwischen
**selbst** — siehe Abschnitt 5.2.

Dieser Text ist die vollständige Aufgabe. Kopiere ihn dem lokalen Agenten **im Ganzen** — er
enthält den Kontext, den der Agent für die Prüfung braucht, und die Regeln, an die er sich
halten muss.

**Verhältnis zu `docs/PROMPT-AN-DEN-SEC-MODPACK-AGENTEN.md`:** Beide Texte beschreiben
dieselben Regeln, aber für **verschiedene** Agenten. Der Prompt an den SC-ModPack-Agenten
arbeitet **im ModPack-Repo** und ändert dort die Dateien; dieser Prompt hier arbeitet **auf
dem Rechner des Benutzers** und erzeugt die Allowlist aus der **echten Installation**.
Zwei Dinge, die daraus folgen:

* Was der eine Agent feststellt, gilt für den anderen — die Zahlen zu den Mods (B4/B5) und
  die Regeln zum Besitzer (Abschnitt 3) sind in beiden Texten **gleich** und wurden aus
  denselben Live-Daten abgeleitet.
* Dieser Prompt ist der **ausführlichere**: er enthält zusätzlich die Rückfragen
  (Abschnitt 1), die Prüf-Schritte (Abschnitt 2) und den Bericht (Abschnitt 7). Fehlt dem
  SC-ModPack-Agenten etwas, ist die Quelle dafür dieser Text.

**Zwei Korrekturen gegenüber älteren Fassungen:**

* Der Export der `.noriskpack` **steckt schon im offiziellen Launcher**. Es gibt kein
  eigenes Export-Werkzeug, das man bauen müsste — der Administrator exportiert im Launcher,
  der Agent prüft das Ergebnis (B6).
* Das offizielle **Produktionspack** hat für Fabric 26.3 **23** Mods, nicht 25. Die 25 sind
  die 23 **plus** `nrc-mini` und `nrc-standalone` aus zwei eigenen offiziellen Packs. Details
  in B4 und B5.

---

## 0. Worum es geht

Der **Secure Client Additions** (SCA) ist eine Mod, die den **NoRisk Client** absichert. Sie
holt sich beim Start ihre gesamte Konfiguration aus einem **ModPack-Repo** und prüft damit,
was auf dem Rechner des Spielers liegt: Mods, Resource Packs, Shader und Java-Agenten.

Was **nicht** auf der Allowlist steht, wird **gesperrt** — die Datei wird umbenannt und
nicht mehr geladen, das Spiel wird neu gestartet. Die Datei selbst bleibt auf der Platte.
Die Allowlist ist damit das Einzige, was einen Cheat-Client auf einem NoRisk-Rechner
aufspüren kann — der offizielle Launcher prüft die losen JARs im Mods-Ordner **nicht**.

Deine Aufgabe:

1. den **Namen und den Ordner** des ModPacks und den **Ort des ModPack-Repos** erfragen,
2. die **Behauptungen aus Abschnitt 2 an der echten Installation prüfen** und jede einzelne
   mit `bestätigt` / `widerlegt` / `nicht prüfbar` belegen,
3. daraus die **Allowlist und den Rest des ModPacks** bauen,
4. das Ergebnis **prüfen** (`Fehler: 0`) und **berichten**.

Du arbeitest **lokal, auf dem Rechner des Benutzers**. Du hast die echten Dateien vor dir —
nutze sie, statt sie zu vermuten.

---

## 1. Rückfragen — **zuerst**, bevor du etwas änderst

Stelle genau diese Fragen und arbeite erst weiter, wenn du sie beantwortet hast:

1. **Wie heißt das ModPack** (der Anzeigename, z. B. `MeinPack`) und **in welchem Ordner**
   liegt es? (Der Name wird der Profilname der `.noriskpack` und der Titel in der Oberfläche.)
2. **Wo liegt das ModPack-Repo** (der Pfad zum lokalen Checkout von
   [SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack))?
3. **Wo liegt die Spielinstanz** (der Ordner mit `mods/`, `resourcepacks/`, `shaderpacks/` —
   bei PrismLauncher typischerweise
   `~/.local/share/PrismLauncher/instances/<Instanz>/new`)? Wenn es mehrere Instanzen gibt,
   frage nach der richtigen.
4. **Gibt es eine `.noriskpack`** mit den eigenen Mods des Administrators? Der offizielle
   Launcher kann ein Profil selbst als `.noriskpack` exportieren — der Export ist also **kein
   eigenes Werkzeug**, das man bauen müsste. Frage: Liegt eine exportierte `.noriskpack` vor
   (wo?), und enthält sie die Mods, die der Administrator im Spiel haben will? (Wenn der
   Administrator sie neu exportieren will, macht er das im Launcher — du baust sie nicht.)
5. **Soll gepusht werden?** Standard: **nein**. Der Agent committet, der Benutzer pusht.

Wenn eine Frage nicht beantwortet werden kann, arbeite mit dem, was da ist, und melde am Ende
explizit, was offen blieb.

---

## 2. Die Behauptungen — **prüfe jede einzelne an der Installation**

Der Secure-Client-Agent hat den **Quelltext des offiziellen NoRisk-Launchers**
(`NoRiskClient/noriskclient-launcher`, Tauri/Rust) gelesen und daraus die folgenden
Behauptungen abgeleitet. **Sie sind noch nicht an deiner Installation geprüft.** Das ist deine
wichtigste Aufgabe: Bestätige oder widerlege jede.

Arbeite die Liste **von oben nach unten** ab. Für jede Behauptung gilt:

* **bestätigt** = du hast es an der Installation (oder im Quelltext/Log des Launchers) gesehen,
* **widerlegt** = du hast das Gegenteil gesehen — dann darfst du die Allowlist **nicht** so
  bauen, wie diese Behauptung es vorschlägt,
* **nicht prüfbar** = die Information ist auf diesem Rechner nicht verfügbar (z. B. der
  Launcher war noch nie gestartet) — dann gilt die Behauptung als **ungeprüft** und du
  schreibst sie in den Bericht.

### B1 — Der Launcher holt die Mods des offiziellen Packs aus seinem **Mod-Cache**

> Der offizielle Launcher lädt **jede** Mod selbst, einmalig, in seinen eigenen Mod-Cache
> und übergibt sie dem Loader über `fabric.addMods`.

*Prüfen:*
* Der Cache des Launchers liegt je nach Installation unter
  `~/.local/share/noriskclient/…`, `~/.cache/noriskclient/…` oder in einem von der
  Installation abweichenden Ordner. **Suche ihn**, statt ihn zu raten:
  ```bash
  find ~ -type d \( -name "mod_cache" -o -name "mods_cache" -o -name "norisk*cache*" \) 2>/dev/null | head
  ```
* Die **Meta-Datei** des Launchers listet die geladenen Mods auf — eine Zeile pro JAR,
  absoluter Pfad. Sie heißt `nrc_fabric_mods_<Profil>_<Version>.txt` und liegt im
  Laufzeit-Ordner des Launchers (`…/noriskclient/meta/runtime/`):
  ```bash
  find ~ -name "nrc_fabric_mods_*.txt" 2>/dev/null | head -5
  ```
  → Der Pfad zeigt dir **beides**: den Cache (Mods des offiziellen Packs) und die losen JARs
  des Spielers.

*Erwartetes Bild:* In der Meta-Datei stehen **zwei Sorten** Pfade: die aus dem Mod-Cache
(offizielle Mods) und die aus `<Instanz>/mods/` (die Mods des Administrators).

### B2 — `fabric.modsFolder` zeigt auf einen **vom Launcher verwalteten** Ordner

> Der Launcher setzt `-Dfabric.modsFolder=<Instanz>/mods/nrc-<Minecraft-Version>-fabric` —
> bei gemeinsam genutzten Profilen hängt noch ein Kürzel dran
> (`nrc-<Version>-fabric-<8 Zeichen>`). **Der Ordner liegt also *unterhalb* des Mods-Ordners
> des Spielers**, nicht in einem `profiles/`-Ordner.

*Prüfen:*
```bash
find "<Instanz>/mods" -maxdepth 2 -type d -name "nrc-*-fabric*" 2>/dev/null
ls -la "<Instanz>/mods/nrc-<Version>-fabric" 2>/dev/null
```

*Erwartetes Bild:* Der Ordner existiert. Er ist **leer oder fast leer** — der Launcher lädt
die Mods des offiziellen Packs **nicht** dorthin, sondern übergibt sie aus dem Mod-Cache
über die Meta-Datei (B1). Er räumt den Ordner sogar auf.

**Wichtig für die Allowlist:** Der Ordner liegt **unterhalb** von `<Instanz>/mods/`. Damit
gilt er dem Client als **eigener Ordner des Loaders** — die Dateien darin sind
**launcher-eigen** (`"owner": "launcher"`) und werden **nie** gesperrt. (Wäre der Ordner
*oberhalb* des Mods-Ordners — etwa `profiles/<Profil>/mods/…` —, wären die Dateien
Spieler-Eigentum und würden gesperrt, wenn sie nicht auf der Allowlist stehen. Das ist ein
Unterschied, den du **am Rechner prüfen** musst: B2 gibt den Pfad an, B3 sagt, was mit
lockeren JARs passiert.)

### B3 — Lose JARs in `<Instanz>/mods/` werden **vom Loader geladen** — und gehören dem **Spieler**

> Der Launcher liest die losen JARs aus `<Instanz>/mods` **ohne jede Prüfung** und gibt sie
> über `fabric.addMods` an den Loader. Sein eigener Blocklist-Eintrag greift **nie** für
> diese Dateien.

*Prüfen:*
```bash
ls -la "<Instanz>/mods"
cat "<Meta-Datei von B1>" | grep -F "<Instanz>/mods"
```

*Erwartetes Bild:* Die JARs aus `<Instanz>/mods` stehen **in der Meta-Datei** (der Loader
lädt sie also) — und es gibt **keinen** Hinweis darauf, dass der Launcher sie geprüft hat.

*Konsequenz:* Genau diese Dateien sind der Grund, warum die Allowlist überhaupt existiert.
Sie liegen **im Spielverzeichnis**, gehören also dem **Spieler**, und der Client **sperrt**
sie, wenn sie nicht auf der Allowlist stehen. Auf dem Server gilt dasselbe: der Spieler wird
hinausgeworfen.

### B3a — Der Mod-Installer des Launchers legt die Mod in den **flachen** `mods`-Ordner

> Der Mod-Installer des offiziellen Launchers legt eine hinzugefügte Mod in
> `<Instanz>/mods/` — in den **flachen** Ordner, nicht in den verwalteten Ordner aus B2.
> Der alte Ordner `custom_mods/` wird nur noch als Rückwärtskompatibilität gelesen.

*Prüfen:*
```bash
ls -la "<Instanz>/mods" "<Instanz>/custom_mods" 2>&1
grep -c "<Instanz>/mods/" "<Meta-Datei von B1>"
```

*Erwartetes Bild:* Die JARs des Spielers liegen **direkt** in `<Instanz>/mods/`.

*Warum das wichtig ist:* Eine Mod, die der Spieler selbst hinzufügt, gehört damit dem
**Spieler** — der Client **sperrt** sie (umbenannt in `<name>.jar.disabled`, das Spiel startet
neu) und der Server **wirft** den Spieler hinaus. Genau das ist das gewünschte Verhalten:
eine neue Mod, die nicht auf der Allowlist steht, verschwindet. Auf der Allowlist stehen
darum die Mods, die der Spieler **durchaus** haben darf — jede andere wird weggemacht.

*Achtung:* Wenn eine Mod in `<Instanz>/mods/` **und** im Mod-Cache liegt, ist sie **zweimal**
im Spiel — das Spiel startet dann oft nicht. Der Launcher räumt den flachen Ordner deshalb
nicht auf; das muss der Administrator wissen.

### B4 — Die 23 Mods des offiziellen Produktionspacks

> Für **Fabric ab 26.3** installieren die Packs `norisk-prod`, `norisk-stable`,
> `norisk-nexus`, `norisk-development` und `norisk-bughunter` **genau dieselben 23 Mods**.

Die 23 IDs (das ist die **Soll-Liste** — gleiche sie mit dem Cache ab):
```
nrc-abstraction, nrc-animations, nrc-client, nrc-compat, nrc-cosmetics,
nrc-friends, nrc-mcreal, nrc-minigames, nrc-owolib, nrc-voicechat,
sodium, fabric-language-kotlin, fabric-api, immediatelyfast, ferrite-core,
lithium, cloth-config, simple-voice-chat, modmenu, 3dskinlayers,
shulkerboxtooltip, waveycapes, appleskin
```

*Prüfen:* Vergleiche die Liste mit dem Inhalt des Mod-Caches (B1) und mit dem Ordner aus B2.
**Abweichungen melden** — nicht stillschweigend übernehmen.

**Vier Mods, die man leicht falsch mitzählt:**

* `nrc-mixin-bootstrap` und `optifine` gehören zwar zum Pack, es gibt sie aber **nur für
  Forge** (1.7.10 / 1.8.9 / 1.12.2). Für **Fabric 26.3** werden sie **nicht** installiert —
  sie gehören deshalb **nicht** in die Allowlist.
* `entityculling` und `moreculling` hat NoRisk am **2026-12-14** aus dem Produktionspack
  genommen. Sie stehen **nicht** mehr in der Allowlist. (In den Sonderpacks `verity-nexus`,
  `verity-minigame`, `twitch-integration` und `nrc-nightly-cleanup` sind sie noch drin — für
  das offizielle Produktionspack zählen sie nicht.)

**Die Allowlist des offiziellen Packs hat deshalb 25 Einträge:** die 23 Mods aus B4 **plus**
`nrc-mini` und `nrc-standalone` aus B5.

### B5 — `nrc-mini` und `nrc-standalone` — zwei eigene offizielle Packs

> Die beiden Packs `noriskclient-mini` und `noriskclient-standalone` des offiziellen
> Launchers installieren jeweils **genau eine** Mod: `nrc-mini` bzw. `nrc-standalone`.
> Beide sind **offizielle** NoRisk-Mods.

*Prüfen:* Kommen sie im Cache vor? Wenn ja: welche Version, welcher SHA-256?
**Sie müssen in der Allowlist bleiben** — ein Generator-Lauf darf sie nicht entfernen, und ein
Spieler mit einem dieser Packs darf seine Mod **nicht** als Verletzung gemeldet bekommen.

*Zusammen mit B4 sind das die **25** offiziellen Einträge der Allowlist.*

### B6 — Die Mods des Administrators kommen aus der `.noriskpack`

> Die `.noriskpack` ist ein **ZIP**. Sie enthält `profile.json` (die Profildaten, ohne
> absolute Pfade, ohne JVM-Argumente, ohne Konto) und `overrides/<pfad>` (die Dateien, die
> relativ zum Instanzordner entpackt werden). Die Mods des Administrators landen damit in
> `<Instanz>/mods/*.jar`.

**Der Export steckt schon im offiziellen Launcher — es gibt kein eigenes Werkzeug, das man
bauen müsste.** Im Launcher lässt sich ein Profil als `.noriskpack` exportieren; der Import
liegt im selben Programm. Zwei Feinheiten, die man beim Prüfen kennen muss:

* Der Export nimmt **nur die Dateien auf, die ausgewählt wurden.** Eine Datei, die der
  Administrator nicht ausgewählt hat, landet **nicht** im Archiv — und damit auch nicht auf
  dem Spielrechner.
* Es gibt zwei Exportarten. **normal** nimmt nur die ausgewählten Dateien; der verwaltete
  Ordner `mods/nrc-*/…` (die Mods des offiziellen Packs) ist **nicht** dabei, weil der
  Launcher sie ohnehin aus seinem Mod-Cache liefert. **Support** nimmt zusätzlich die Mods
  dieses Ordners und maskiert dabei Textdateien. Für ein ModPack ist **normal** richtig.
* Beim Import wird jeder Pfadbestandteil **entschärft**: `..`, `.`, ein Wurzelverzeichnis und
  ein Laufwerkspräfix fallen weg, der Rest wird bereinigt. Ein von Hand gebautes Archiv kann
  also nicht aus dem Instanzordner heraus schreiben — aber es kann **umbenennen**: der Name
  im Spiel weicht dann vom Namen im Archiv ab, und die Allowlist passt nicht mehr.

*Prüfen:*
```bash
unzip -l "<Pfad zur .noriskpack>" | head -40
unzip -p "<Pfad zur .noriskpack>" profile.json | head -40
```

*Erwartetes Bild:* `profile.json` und Einträge unter `overrides/`, darunter `overrides/mods/…`.

*Wenn dort **keine** `overrides/mods/…` stehen, hat der Administrator keine Mods ausgewählt —
das ist ein Befund, den du meldest, kein Fehler, den du reparierst. Für ein ModPack **ohne**
eigene Mods ist das genau richtig.*

> **Warum die `.noriskpack` so wichtig ist:** in `<Instanz>/mods` liegen zweierlei — die
> eigene Mod des Administrators (aus der `.noriskpack`) **und** eine Mod, die der Spieler von
> Hand gelegt hat. Der Pfad kann die beiden nicht unterscheiden. **Nur die `.noriskpack` sagt,
> welche Mod dem Administrator gehört** — und damit, welche Mod in die Allowlist darf und
> welche nicht. Eine Mod, die dort nicht steht, gehört dem Spieler: sie wird gemeldet und
> beim nächsten Start gesperrt (umbenannt, **nicht gelöscht**).
>
> Deshalb musst du dem Generator die `.noriskpack` mitgeben (`--noriskpack`). Ohne diese
> Angabe nimmt er **jede** Mod aus `<Instanz>/mods` auf — und eine eingetragene Mod gilt für
> **alle** Spieler.

### B7 — Der Launcher bringt **keinen** Java-Agent mit

> Im ganzen Quelltext des Launchers gibt es `-javaagent` nur in den Tests.

*Prüfen:* In der Kommandozeile des gestarteten Spiels (Launcher-Log, `latest.log`) nach
`-javaagent` suchen. Wenn keiner da ist, bleibt `agents` **leer**.

*Wichtig:* Eine **leere** `agents`-Liste heißt **kein Agent ist erlaubt**. Jeder `-javaagent`
ist dann eine Verletzung und **stoppt das Spiel**. Das ist Absicht, kein Versehen.

### B8 — Die Resource Packs und Shader des Spielers sind **positive** Listen

> Der Client prüft `<gameDir>/resourcepacks` und `<gameDir>/shaderpacks` — das sind die
> Dateien **des Spielers**. Steht ein Shader nicht in der Liste, wird er gesperrt.
> Die vom **Server** geladenen Packs liegen in `<gameDir>/downloads` und werden **nicht**
> geprüft.

*Prüfen:*
```bash
ls -la "<Instanz>/resourcepacks" "<Instanz>/shaderpacks" "<Instanz>/downloads" 2>&1
```

*Konsequenz:* Shader und Resource Packs, die der Spieler selbst hinzugefügt hat, gehören
**nicht** in die Allowlist — sie werden gesperrt. Nur die, die der Administrator freigibt,
kommen hinein.

### B9 — Der Eintrag der Mod selbst

> `secureclientadditions` aktualisiert sich selbst aus dem Release. Der Eintrag in der
> Allowlist und die Angabe in `Prompt.md` müssen **feldweise identisch** sein — der Checker
> vergleicht sie.

*Prüfen:*
```bash
gh api repos/LeoGoettlinger/Secure-Client/releases \
  --jq '.[] | select(.tag_name=="v1.1.6") | .assets[] | .name + " " + .digest'
```

Für **v1.1.6** sind die Werte fest:
```json
{
  "id": "secureclientadditions",
  "name": "Secure Client Additions",
  "version": "1.1.9",
  "versionFromJar": true,
  "sha256": "53c918adeda3d2e77be8ccad8d86bc78f889fabbeecbe44f440aa69269dbe731",
  "url": "https://github.com/LeoGoettlinger/Secure-Client/releases/download/v1.1.9/secure-client-additions-1.1.9.jar",
  "target": "secure-client-additions-1.1.9.jar",
  "owner": "modpack"
}
```

**Wenn eine neuere Version existiert:** hol die Werte von der GitHub-API (oben). **Nicht
raten, nicht erfinden.**

### B10 — Die `.noriskpack` und die Allowlist müssen aus **derselben** JAR stammen

> Wenn du eine eigene Mod des Administrators austauschst, musst du danach die Allowlist neu
> bauen **und** die `.noriskpack` neu erzeugen. Sonst meldet der Client einen
> Hash-Unterschied: die Datei bleibt zwar liegen (der Client **löscht** nichts und sperrt
> sie nicht), aber der Befund geht ins Log und an den Server. Steht die Mod **gar nicht**
> in der Allowlist, ist sie eine Datei des Spielers — dann wird sie beim nächsten Start
> **gesperrt** (umbenannt in `<name>.jar.disabled`).

*Prüfen:* Für jede eigene Mod: SHA-256 in der Allowlist **und** SHA-256 der JAR in der
`.noriskpack` müssen **gleich** sein.

---

## 3. Die Regeln der Allowlist

### 3.0 Wer besitzt welche Datei — und was dann passiert

Diese Tabelle ist der Kern. Sie entscheidet, ob eine Datei gesperrt wird oder nicht. Der
Client richtet sich **nach dem Ort der Datei**, nicht nach dem Listenstatus allein:

| Wo die Datei liegt | Besitzer | Wird gesperrt? | Folge |
|---|---|---|---|
| `<Instanz>/mods/*.jar` — der flache Ordner, **auch der Mod-Installer** | **Spieler** | **ja**, wenn sie nicht auf der Allowlist steht | Datei wird umbenannt (`.disabled`), Spiel startet neu, Server wirft den Spieler raus |
| `<Instanz>/mods/nrc-<Version>-fabric/` — der verwaltete Ordner des Launchers | Launcher | nein | der Launcher darf sie jederzeit aktualisieren |
| Mod-Cache des Launchers (`…/noriskclient/meta/mod_cache/`) | Launcher | nein | wie oben |
| `files/` im ModPack-Repo (Eintrag mit `owner: "modpack"`) | ModPack | nein (sie wird ersetzt) | der Client lädt sie nach, wenn sie fehlt |
| Java-Runtime, Bibliotheken, Agenten des Systems | Installation | nein | nur **gemeldet** |

*Zwei Folgen daraus, die man leicht falsch versteht:*

* **Nur die Mods des Spielers werden geprüft** — vom Client **und** vom Server. Eine Mod
  des Launchers zu sperren wäre falsch: der Launcher würde sie beim nächsten Start neu
  holen, und das Spiel startet mit zwei Kopien derselben Mod nicht.
* **Eine Mod, die der Spieler hinzufügt, verschwindet.** Sie liegt im flachen `mods`-Ordner
  (B3a), gehört dem Spieler und steht nicht auf der Allowlist ⇒ sie wird gesperrt. Das ist
  der gewünschte Fall, **kein** Fehler.

### 3.1 `owner` — wer die Datei verwaltet

Jeder Eintrag trägt `owner`:

| `owner` | Bedeutung | Verhalten des Clients |
|---|---|---|
| `"modpack"` (Vorgabe) | Das ModPack besitzt die Datei. | Der Client **lädt** sie (von `url` oder `file`), **aktualisiert** sie und **ersetzt** sie, wenn sie fehlt oder der Hash abweicht. |
| `"launcher"` | Der **Launcher des Spielers** besitzt die Datei (Mod-Cache des offiziellen Packs oder Mods-Ordner der Instanz). | Der Client **installiert sie nicht** — zwei Kopien derselben Mod lassen das Spiel nicht starten — und **mischt sich nicht ein**: der Launcher darf sie jederzeit aktualisieren. Er **prüft** sie aber weiterhin: nach dem Namen, und nach `version`/`sha256`, wenn der Eintrag sie nennt. Ein **Unterschied wird gemeldet**, nicht repariert: die Datei bleibt liegen, der Befund geht ins Log und an den Server. |
| `"player"` | Der **Spieler** besitzt die Datei — er hat sie selbst hingelegt. | Der Client **installiert sie nicht**, **ersetzt sie nicht** und **stellt sie nicht wieder her**. Er **meldet** sie nur. |

*Für die 23 Mods des offiziellen Produktionspacks (B4) und die beiden Mods aus B5:*
`"owner": "launcher"`.
*Für die Mods des Administrators aus der `.noriskpack` (B6):* `"owner": "launcher"` **und**
**`version` + `sha256`** — damit ist die Datei gepinnt. Eine ausgetauschte JAR fällt damit auf.
*Für `secureclientadditions` (B9):* `"owner": "modpack"`.
*Für Resource Packs, Shader und Agents:* `"owner": "modpack"`.

**`"owner": "player"` steht in keinem Allowlist-Eintrag.** Der Wert beschreibt eine Datei,
die der Spieler selbst besitzt — solche Dateien gehören **nicht** in die Allowlist. Er
steht in der Spezifikation (`Prompt.md`), damit klar ist, was mit einer fremden Datei im
Mods-Ordner geschieht.

**Offizielle NoRisk-Einträge bleiben namens-only** (keine Version, kein Hash) — der Launcher
pinnt die Versionen selbst, pro Minecraft-Version und Loader, und darf sie frei aktualisieren.

### 3.1a Der Client löscht nichts mehr

Eine Datei, die nicht erlaubt ist, wird **gesperrt**, nicht gelöscht: sie wird in
`<name>.jar.disabled` umbenannt und damit beim nächsten Start nicht mehr geladen. Sie
bleibt auf der Platte — der Spieler kann sie zurückholen, verschieben oder selbst in die
Allowlist aufnehmen. Das Zurückholen geht auch über das Admin-Menü (Minus-Taste).

Für dich ändert das nichts an der Allowlist. Es ändert aber die Erwartung: eine fremde
Mod im Mods-Ordner ist **kein** Fall, in dem der Client die Installation des Spielers
zerstört.

### 3.2 Leerlisten

| Liste | Leer bedeutet | Begründung |
|---|---|---|
| `mods` | **nichts wird geprüft** | Sonst verschwänden alle Mods des Spielers — auch die des ModPacks. Das Spiel wäre nicht mehr spielbar. |
| `resourcePacks`, `shaders` | **nichts ist erlaubt** | Positivliste: ein Shader, den der Administrator nie gesehen hat, darf nicht erlaubt sein. |
| `agents` | **kein Agent ist erlaubt** | Ein Agent ist bereits im Prozess — ein gelöschter Dateipfad nimmt ihn nicht heraus. Der Client stoppt das Spiel. |

**Wichtig:** Diese Regeln gelten **nur, wenn die Allowlist wirklich gelesen wurde.** Ist das
Repository nicht erreichbar, wird **nichts** geprüft und **nichts** gesperrt. Eine leer
gelesene Allowlist darf **keine** Datei des Spielers sperren.

### 3.3 Was der Client prüft — und was nicht

* **Mods:** die Mods, die der Loader **wirklich geladen** hat (inklusive derer aus
  `fabric.addMods` und aus `fabric.modsFolder`).
* **Resource Packs / Shader:** jede Datei in `<gameDir>/resourcepacks` bzw.
  `<gameDir>/shaderpacks`. Server-Packs in `<gameDir>/downloads` bleiben **unangetastet**.
* **Agenten:** jeder `-javaagent` in der Kommandozeile. Ein Agent **außerhalb** des
  Spielverzeichnisses wird **nicht** gesperrt (er gehört zur Installation) — das Spiel wird
  stattdessen **gestoppt**.

### 3.4 `blockedKeywords`

Die Blockliste greift über den **Namen** einer Mod. `doomsday` ist bereits drin. Ergänze nur
Namen, die **eindeutig** nach einem Client benannt sind — eine zu allgemeine Zeichenkette
trifft normale Mods mit.

### 3.5 Was der Client meldet, wenn eine Datei des Launchers fehlt

Der Client installiert eine Datei mit `owner: "launcher"` **nicht** — der Launcher muss sie
liefern. Fehlt sie, kann der Client das nicht reparieren. Deshalb schreibt er **einmal pro
Sitzung** in sein Log:

```
The mod <Name> belongs to the launcher, but it is not installed - the launcher has to
deliver it, the client does not install it
```

Gemeldet werden **nur** die Einträge, die eine `version` **oder** einen `sha256` nennen —
also die Mods des Administrators aus der `.noriskpack`. Die Mods des offiziellen Packs
werden **nicht** gemeldet: der Launcher installiert sie je nach Loader, Minecraft-Version und
gewähltem Pack auch nicht alle. Wer das Produktionspack benutzt, hat `nrc-mini` und
`nrc-standalone` **nicht** installiert — und wer eines der beiden eigenen Packs benutzt, hat
die 23 Mods des Produktionspacks **nicht** installiert.

**Das ist der wichtigste Hinweis für den Spieler:** Fehlt eine Mod des Administrators im Log,
muss die `.noriskpack` neu importiert werden. Der Client prüft dann Name, Version und
SHA-256 der Datei.

---

## 4. Die Dateien des ModPacks

Das Repo [SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack) hat diese Struktur:

```
secure-client/
  allowlist.json                <- das ist das Ziel dieser Aufgabe
  main.json                     <- Server-Adresse, Feature-Schalter, Zeitabstaende
  allowed-usernames.json        <- Ausnahmen von ALLEN Pruefungen
  admins.json                   <- die Administratoren des Servers, mit ihrer UUID
  disabled-norisk-functions.json<- NoRisk-Module, die der Server abschaltet
  bans.json                     <- Sperren
  forced-configs/               <- Config-Dateien, die der Client ungefragt schreibt
  files/
    mods/ resourcepacks/ shaderpacks/
Prompt.md                       <- die Spezifikation des Formats
scripts/                        <- generate_allowlist.py, check_prompt.py
```

**Nicht anfassen:** `allowed-usernames.json`, `admins.json`, `bans.json`,
`disabled-norisk-functions.json` und `forced-configs/` — die gehören dem Administrator und
werden nur bei ausdrücklichem Auftrag geändert.

**`admins.json` und `allowed-usernames.json` sind zwei verschiedene Listen.**
`allowed-usernames.json` befreit von den **automatischen Prüfungen** — der Spieler wird
nicht geprüft und nicht zurückgesetzt. `admins.json` erlaubt das **Handeln auf dem
Server**: einen anderen Spieler schließen, das ModPack deaktivieren, die Liste der
Online-Spieler sehen. Der Nachweis ist dort die **UUID** des Kontos, nicht der Name — ein
Name kann von einem anderen Spieler benutzt werden (auf einem Server im Offline-Modus darf
jeder jeden Namen benutzen). Ein Eintrag ohne UUID wird nur über den Namen erkannt; das
ist schwächer, und der Server schreibt dann eine Warnung in sein Log. Eine leere Liste
heißt: niemand darf handeln.

### 4.1 Die Felder eines Allowlist-Eintrags

```json
{
  "id": "sodium",                       // Fabric-Mod-ID
  "name": "Sodium",                     // Anzeigename
  "version": "0.6.0",                   // optional - wird nur geprueft, wenn gesetzt
  "versionFromJar": true,               // optional - die Version steht in der JAR
  "sha256": "…",                        // optional - wird nur geprueft, wenn gesetzt
  "url": "https://…/sodium.jar",        // optional - woher der Client sie holt
  "file": "files/mods/sodium-0.6.0.jar",// optional - Datei im ModPack-Repo
  "target": "sodium-0.6.0.jar",         // optional - Dateiname im Zielordner
  "owner": "modpack"                    // modpack | launcher
}
```

* `url` **oder** `file`: woher der Client die Datei holt. **Beides** geht nicht.
* `file` zeigt auf eine Datei im ModPack-Repo; `target` ist der Name im Zielordner
  (`mods/`, `resourcepacks/`, `shaderpacks/`).
* `version`/`sha256` sind **optional**, aber ohne sie wird die Datei nur nach dem **Namen**
  geprüft. Eine beliebige Datei, die sich als erlaubte Mod ausgibt, käme durch.

### 4.2 `main.json`

```json
{
  "server": { "address": "", "port": 25565, "label": "Server Spielen" },
  "features": {
    "modCheck": true, "resourcePackCheck": true, "shaderCheck": true,
    "injectionCheck": true, "forceConfigFiles": true, "noriskFunctions": true,
    "requireModOnServer": true, "kickTimeoutSeconds": 15, "checkIntervalSeconds": 300
  },
  "deactivated": false,
  "deactivation": { "reason": "…", "duration": "permanent" },
  "forcedConfigFiles": []
}
```

* `server.address` leer lassen, solange der Server nicht läuft.
* `deactivated: true` schaltet den Client **global** ab.
* `checkIntervalSeconds` — wie oft der Client erneut prüft.
* `forcedConfigFiles[]` — `{ "path": "forced-configs/…", "target": "…", "sha256": "…" }`;
  `path` zeigt immer auf eine Datei im Ordner `forced-configs/`.

---

## 5. Die Werkzeuge

Sie liegen im **Secure-Client-Repo** (`scripts/`) und werden von `update_modpack.py` nach
SC-ModPack kopiert. **Nutze sie, statt die Allowlist von Hand zu tippen.**

### 5.1 Alles in einem Schritt (empfohlen)

```bash
python3 scripts/update_modpack.py "<Instanz>" "<Pfad zum SC-ModPack-Repo>" \
    --noriskpack "<Pfad zur .noriskpack>"
```

Das Skript:

1. erzeugt die Allowlist aus der Instanz,
2. legt die Artefakte unter `secure-client/files/` ab,
3. übernimmt `Prompt.md` und die drei Skripte (`generate_allowlist.py`, `check_prompt.py`,
   `test_generate_allowlist.py`) aus dem Secure-Client-Repo (damit die beiden Repos nicht
   auseinanderlaufen),
4. prüft das Ergebnis,
5. **committet** — **gepusht wird nicht**.

Optionen: `--dry-run` (nur zeigen), `--message "…"`, `--resourcepacks PFAD`,
`--shaders PFAD`, `--blocked "a,b"`.

### 5.2 Nur die Allowlist erzeugen

```bash
# aus der installierten Instanz (Resource Packs und Shader werden nach files/ kopiert)
python3 scripts/generate_allowlist.py "<Instanz>"

# nur die offiziellen URLs aufloesen, nichts herunterladen (keine Hashes!)
python3 scripts/generate_allowlist.py --no-download

# nur anzeigen, nichts schreiben
python3 scripts/generate_allowlist.py "<Instanz>" --print-modules
```

**Wichtig:** `generate_allowlist.py` **behält** die Einträge `secureclientadditions`,
`nrc-mini` und `nrc-standalone` **aus der bisherigen Allowlist** — sie stehen nicht im
offiziellen Pack und würden sonst bei jedem Lauf verschwinden. **Prüfe das nach dem Lauf:**
alle drei müssen noch da sein.

**Weg 2 behält außerdem die Mods des offiziellen Packs.** Sie liegen nicht in der Instanz —
der offizielle Launcher hält sie in seinem Mod-Cache. Ohne sie wäre die Allowlist nach dem
Lauf unvollständig und die Mods des Spielers wären gesperrt. Der Generator nimmt sie aus der
bisherigen Allowlist (fehlen sie dort, holt er sie aus dem offiziellen Pack). Gehört eine Mod
der Instanz auch zum offiziellen Pack, gewinnt der Eintrag des Packs: die Mod des Launchers
ist nicht gepinnt, weil der Launcher sie in einer anderen Baustufe ausliefert. **Prüfe das
nach dem Lauf:** die 25 offiziellen Mods müssen noch da sein — **plus** die eigenen Mods des
Administrators.

**Der Besitzer trägt sich selbst ein — seit dem Stand vom 2026-12-14:**

| Was der Generator findet | `owner` | `file` | `version`/`sha256` |
|---|---|---|---|
| Mods des offiziellen Packs (Weg 1 und Weg 2) | `launcher` | nein | nein |
| Mods aus `<Instanz>/mods/` (Weg 2, also die Mods des Administrators) | `launcher` | **nein** | **ja, beide** |
| Resource Packs und Shader (Weg 2) | `modpack` | ja | `sha256` |

**Ein Eintrag mit `owner: "launcher"` darf kein `file` nennen** — der Checker meldet das
als Fehler. Die Mods des Administrators liegen in der `.noriskpack`, nicht im ModPack-Repo;
der Generator legt sie deshalb **nicht** unter `files/mods/` ab.

**Prüfe nach dem Lauf trotzdem jeden Eintrag.** Der Generator kennt die Herkunft einer Datei
nicht — er sieht nur, dass sie in `<Instanz>/mods/` liegt. Eine Mod, die der **Spieler** selbst
hingelegt hat, landet damit auch als `launcher` in der Allowlist. Überlege bei jeder Mod,
ob der Administrator sie geliefert hat: **gehört sie dem Spieler, darf sie nicht auf der
Allowlist stehen** — sie wird dann als Verletzung gemeldet und gesperrt. Das ist gewollt.

### 5.3 Prüfen

```bash
python3 scripts/check_prompt.py secure-client --strict
```

Muss mit **`Fehler: 0`** enden. Der Checker prüft unter anderem:

* jede Datei der Beispielstruktur existiert,
* die Beispiel-Dateien in `Prompt.md` sind **identisch** zu den ausgelieferten Dateien,
* jede erzwungene Config-Datei und jede Allowlist-Datei ist vorhanden,
* die Liste der NoRisk-Module in `Prompt.md` stimmt mit der des Mods überein,
* der Administrator `Sample_Craft` ist erlaubt und dokumentiert,
* jede Mod der Tabelle *Die Mods des offiziellen Produktionspacks* steht in der Allowlist —
  und jede Mod der Allowlist, die **nicht** in dieser Tabelle steht, ist eine **eigene Mod
  des Administrators** (erkennbar daran, dass ihr `sha256` aus einer JAR gelesen wurde und
  sie keine `url` nennt).

### 5.4 Hashes selbst nachrechnen

```bash
sha256sum "<Pfad zur .jar>"
```

Ein Hash, den du nicht selbst nachgerechnet hast, kommt **nicht** in die Allowlist. Ein
**falscher** Hash ist schlimmer als ein **fehlender**: der Client verwirft die Datei dann und
die Mod fehlt ohne erkennbare Ursache.

### 5.5 Den Launcher gegen die Allowlist prüfen (neu)

Der offizielle Launcher übergibt dem Loader seine Mods über eine **Listendatei** mit einem
Pfad je Zeile (`nrc_fabric_mods_<Build>.txt`). Das Skript `scripts/check_launcher.py` liest
sie, ordnet jede Datei **genauso** zu wie der Client (Mod-Cache ⇒ Launcher, Dateien im
Spielverzeichnis ⇒ Spieler) und vergleicht sie mit der Allowlist:

```bash
python3 scripts/check_launcher.py "<Instanz>" \
    --allowlist secure-client/allowlist.json \
    --loader-mods "<Pfad aus fabric.modsFolder>"
```

Das Skript beantwortet die Frage, die bei jedem neuen ModPack gestellt wird: **läuft bei
diesem Spieler eine Mod, die nicht in der Allowlist steht?** Das ist kein Detail — der
Client **sperrt** eine solche Datei und der Server **wirft** den Spieler hinaus. Das Skript
findet außerdem Hash-Abweichungen (Allowlist und `.noriskpack` stammen nicht aus derselben
JAR) und sagt, welche Mods **dem Launcher** gehören — die werden nie gesperrt.

`Fehler: 0` heißt: alles, was bei diesem Spieler läuft, ist abgedeckt. Das Skript ist das
Gegenstück zu B1–B5: es vergleicht **das, was wirklich läuft**, mit der Allowlist, statt
die Allowlist mit einer Liste aus dem Internet zu vergleichen.

### 5.6 Der Mod-Installer — **der wichtigste Einzelfall**

Der Spieler kann über den **Mod-Installer** des offiziellen Launchers jederzeit eine Mod
hinzufügen. Das ist der Fall, an dem die ganze Allowlist hängt. Prüfe ihn **gesondert** —
nicht als Nebensatz in B3a.

**Der Test in fünf Schritten:**

1. **Vorher festhalten.** Welche Mods liegen in `<Instanz>/mods/`? Metadaten und SHA-256
   sichern:
   ```bash
   ls -la "<Instanz>/mods"
   for f in "<Instanz>/mods"/*.jar; do
       echo "== $f"; unzip -p "$f" fabric.mod.json; sha256sum "$f"
   done
   ```
2. **Mod hinzufügen.** Über den **Mod-Installer des offiziellen Launchers** (nicht von Hand!)
   eine Mod installieren, die **nicht** in der Allowlist steht. Nimm eine, die es nicht
   gibt — sie wird ohnehin gesperrt. Merke dir ihren **genauen Dateinamen**.
3. **Belegen, dass sie geladen wird.** Die neue JAR liegt jetzt im **flachen**
   `<Instanz>/mods/` (B3a) **und** in der Listendatei des Launchers:
   ```bash
   grep -F "<Name der neuen JAR>" "<Meta-Datei aus B1>"
   ```
   *Ohne* diesen Treffer ist die Mod **nicht** geladen — dann ist der Test ungültig und
   du musst den Grund klären, bevor du weiterarbeitest.
4. **Prüfen, wie der Client sie behandelt.** Startet das Spiel, muss die Datei **gesperrt**
   sein — umbenannt, **nicht gelöscht**:
   ```bash
   ls -la "<Instanz>/mods" | grep -F "<Name der neuen JAR>"
   ```
   Erwartet: `<Name>.jar.disabled` — die `.jar` ist **weg**. Fehlt der `.disabled`-Eintrag
   und liegt die `.jar` noch da, ist die Mod **noch aktiv** ⇒ das ist ein Fehler, den du
   meldest.
5. **Nach dem zweiten Start.** Jetzt noch einmal starten und prüfen:
   ```bash
   grep -F "<Name der neuen JAR>" "<Meta-Datei aus B1>"
   ```
   Erwartet: die Datei steht **nicht mehr** in der Liste — die Mod wird nicht mehr geladen.
   Und der Spieler wird vom Server **hinausgeworfen**, solange die Mod nicht in der
   Allowlist steht. Das ist **richtig** und kein Fehler.

**Was das beweist:** Der Client neutralisiert eine selbst hinzugefügte Mod **ohne sie zu
löschen** — der Spieler kann sie jederzeit zurückbenennen, und der Administrator sieht,
was passiert ist.

**Und wenn die Mod auf der Allowlist stehen soll?** Dann gehört sie in die Allowlist des
ModPack-Repos — mit **Version** und **SHA-256**, als `launcher`-Eintrag. Das ist eine
Entscheidung des Administrators, **nicht** deine: frage nach (Abschnitt 1).

**Prüfe zusätzlich mit dem Skript (5.5):**

```bash
python3 scripts/check_launcher.py "<Instanz>" --allowlist secure-client/allowlist.json
```

Nach Schritt 4 muss dort **`GESPERRT`** stehen und **`Fehler: 0`** gelten.

---

## 6. Der Ablauf

1. **Fragen** stellen (Abschnitt 1) und die Antworten festhalten.
2. **Bestandsaufnahme** der Installation:
   ```bash
   ls -la "<Instanz>"
   ls -la "<Instanz>/mods" "<Instanz>/resourcepacks" "<Instanz>/shaderpacks" "<Instanz>/downloads"
   ```
   Für jede JAR: ID, Name und Version aus dem `fabric.mod.json` **auslesen** (nicht raten):
   ```bash
   unzip -p "<Pfad zur .jar>" fabric.mod.json
   ```
3. **Behauptungen B1–B10 prüfen** und das Ergebnis festhalten (siehe Abschnitt 2).
   **Besteht eine Behauptung nicht**, baue die Allowlist nicht nach ihr — melde es.
4. **Allowlist bauen.** Reihenfolge:
   * zuerst `secureclientadditions` (B9, `"owner": "modpack"`),
   * dann die **23 Mods des offiziellen Produktionspacks** (B4, `"owner": "launcher"`, **ohne**
     Version und **ohne** Hash),
   * dann `nrc-mini` und `nrc-standalone` (B5, `"owner": "launcher"`, ebenfalls ohne Version
     und ohne Hash),
   * dann die **eigenen Mods des Administrators** (B6, `"owner": "launcher"`, **mit** Version
     und **mit** SHA-256 aus der JAR),
   * dann Resource Packs und Shader, die der Administrator freigibt
     (`"owner": "modpack"`; `file` zeigt auf `files/resourcepacks/…` bzw.
     `files/shaderpacks/…`),
   * `agents` bleibt **leer** (B7).
5. **`.noriskpack` prüfen**, nicht bauen (B6, B10). Sie wird vom Administrator **im offiziellen
   Launcher** exportiert — der Export steckt schon dort, ein eigenes Werkzeug wäre überflüssig
   und würde der `.noriskpack` des Launchers nur schaden. Du vergleichst den Inhalt von
   `overrides/mods/…` mit den Mods in `<Instanz>/mods/` und mit den SHA-256 in der Allowlist.
   Stimmt etwas nicht, **meldest du es** — du baust die `.noriskpack` nicht nach.
6. **Gegen den Launcher prüfen (5.5):**
   ```bash
   python3 scripts/check_launcher.py "<Instanz>" \
       --allowlist secure-client/allowlist.json \
       --loader-mods "<Pfad aus fabric.modsFolder>"
   ```
   Muss `Fehler: 0` enden. Findet das Skript eine Mod, die läuft, aber nicht in der
   Allowlist steht, ist die Allowlist **unvollständig** — dann kommt die Mod hinein (oder
   sie wird gemeldet, mit Beleg).
7. **Den Mod-Installer prüfen (5.6)** — in fünf Schritten, mit Belegen. Das ist der
   wichtigste Einzelpunkt: eine selbst hinzugefügte Mod muss **gesperrt** werden
   (`.jar.disabled`), **nicht gelöscht**, und beim nächsten Start **nicht mehr geladen**
   werden.
8. **Prüfen:** `python3 scripts/check_prompt.py secure-client --strict` → `Fehler: 0`.
9. **Bericht** (Abschnitt 7).

---

## 7. Was du ablieferst und meldest

**Abliefern:**

1. `secure-client/allowlist.json` — jeder Eintrag mit `owner`; die 25 offiziellen Mods als
   `launcher`, die Mods des Administrators als `launcher` **mit** Version und Hash,
   `secureclientadditions` als `modpack` mit Release, Version und Hash.
2. `secure-client/main.json` — Server-Adresse (leer lassen, wenn es keinen gibt) und die
   Feature-Schalter.
3. `secure-client/files/…` — die Resource Packs und Shader, die der Client liefern soll.
4. Die `.noriskpack` des Administrators — **geprüft, nicht gebaut.** Du gibst sie nur
   weiter, wenn sie zur Allowlist passt; sonst meldest du den Widerspruch.
5. Ein **Commit** im ModPack-Repo. **Kein Push** — das entscheidet der Benutzer.

**Melden** (das ist der wichtigste Teil — der Benutzer will wissen, was **wirklich** da ist):

* eine **Tabelle** aller Behauptungen B1–B10 mit `bestätigt` / `widerlegt` / `nicht prüfbar`
  und dem **Beleg** (Pfad, Datei, Kommandoausgabe),
* der **Diff** der Allowlist,
* die Ausgabe des Checkers (`Fehler: 0`),
* welche **SHA-256** du nicht eintragen konntest, **mit Grund**,
* was **offen** blieb (Fragen, die nicht beantwortet wurden),
* den **Namen und den Ort** des ModPacks, den **Ort des Repos** und den **Ort der Instanz**,
  wie du sie benutzt hast.

---

## 8. Was du **nicht** tun sollst

* **Keine Hashes raten, keine Beispiel-Hashes erfinden.** Nicht erreichbare Hosts ⇒ Eintrag
  **ohne** Hash stehen lassen, und das **melden**.
* **Keine Versionen von Hand erfinden.** Die Version der Mod selbst kommt aus dem
  juengsten Release; `generate_allowlist.py` fragt sie ab.
* **Die 25 NoRisk-Mods nicht aus der Allowlist streichen**, nur weil ihre Hashes fehlen.
  Sie stehen drin, damit der Client sie nicht sperrt, solange die Hosts nicht erreichbar
  sind.
* **Die 25 offiziellen Mods nicht mit `version`/`sha256` pinnen.** Der Launcher pinnt die
  Versionen selbst; der Client darf sie frei aktualisieren. Gepinnt werden nur die Mods, die
  **der Administrator** liefert.
* **Keine Mod hinzufügen, die das Produktionspack nicht mehr hat.** `entityculling` und
  `moreculling` sind am 2026-12-14 rausgefallen, `nrc-mixin-bootstrap` und `optifine` gibt es
  nur für Forge. Beide Gruppen gehören **nicht** in die Allowlist.
* **Die `.noriskpack` nicht selbst bauen.** Der Export steckt im offiziellen Launcher; eine
  von Hand gebaute ZIP kann Profil und Overrides verheeren, ohne dass es auffällt.
* **Kein Push auf `main`** und kein Push ohne Freigabe. PR/Commit, dann entscheidet der
  Benutzer.
* **`blockedKeywords` nicht auffüllen, nur um Platz zu haben.**
* **Die `owner`-Werte nicht vereinheitlichen.** „Alles `launcher`" ist genau der Fehler, den
  die neue Regel behebt: dann würde der Client die Mods des offiziellen Packs nicht
  installieren und der Spieler bekäme sein Pack nicht.
* **`allowed-usernames.json`, `bans.json`, `disabled-norisk-functions.json` und
  `forced-configs/` nicht ungefragt ändern.**
* **Den Generator nicht vereinfachen.** `scripts/generate_allowlist.py` wird aus dem
  Secure-Client-Repo **überschrieben** — die dortige Fassung ist die maßgebliche.

---

## 9. Kurzfassung der Fakten (Nachschlagewerk)

| Thema | Fakt |
|---|---|
| Wer prüft einen Cheat-Client? | **Nur** der SCA. Der Launcher prüft die losen JARs in `<Instanz>/mods` **nicht**. |
| Wo holt der Launcher die Mods her? | Aus seinem **Mod-Cache**, per `fabric.addMods=@<Meta-Datei>`. |
| Welchen Ordner liest der Loader? | `-Dfabric.modsFolder=<Instanz>/mods/nrc-<Version>-fabric` (bei gemeinsam genutzten Profilen mit einem Kürzel) — **plus** die losen JARs aus `<Instanz>/mods` über `fabric.addMods`. |
| Wie viele Mods hat das offizielle Produktionspack (Fabric 26.3)? | **23** — in allen fünf Packs (`norisk-prod`, `-stable`, `-nexus`, `-development`, `-bughunter`) dieselben. |
| Welche Mods stehen **nicht** in der Allowlist? | `entityculling` und `moreculling` (am 2026-12-14 aus dem Produktionspack genommen) sowie `nrc-mixin-bootstrap` und `optifine` (nur Forge 1.7–1.12). |
| Was ist `nrc-mini` / `nrc-standalone`? | Die beiden eigenen offiziellen Packs `noriskclient-mini` / `noriskclient-standalone` — je **eine** Mod. Zusammen mit den 23 aus dem Produktionspack sind das die **25** offiziellen Einträge. |
| Was ist `.noriskpack`? | Ein ZIP mit `profile.json` + `overrides/…`; der Import legt die Dateien in den Instanzordner. |
| Wer exportiert die `.noriskpack`? | Der **Administrator im offiziellen Launcher** — der Export ist dort eingebaut (Profil → Export → `.noriskpack`). Der Agent **prüft** sie, er baut sie nicht. |
| Wer setzt den `owner`? | **Der Generator.** Mods aus `<Instanz>/mods/` → `launcher` **mit** Version und SHA-256, ohne `file`. Offizielle Mods → `launcher`, nur Name. Resource Packs und Shader → `modpack`. |
| Was passiert, wenn eine Datei des Launchers fehlt? | Der Client **meldet es einmal im Log** und installiert sie nicht — der Launcher muss sie liefern. |
| Was bedeutet ein leeres `agents`? | **Kein** Agent erlaubt — jeder `-javaagent` stoppt das Spiel. |
| Was bedeutet ein leeres `shaders`? | **Kein** Shader erlaubt — Positivliste. |
| Was bedeutet ein leeres `mods`? | **Nichts** wird geprüft — die Mods des Spielers bleiben. |
| Wann wird nichts geprüft? | Wenn die Allowlist **nicht gelesen** werden konnte (Repository nicht erreichbar). |
| Wie heißen die Ordner für Packs? | `<gameDir>/resourcepacks`, `<gameDir>/shaderpacks`, `<gameDir>/downloads` (Server-Packs, ungeprüft). |
| Wo ist die Referenz-Allowlist? | `src/test/resources/sc-modpack/allowlist.json` im Secure-Client-Repo. |
| Wo ist die Format-Spezifikation? | `Prompt.md` im ModPack-Repo (wird von `check_prompt.py` geprüft). |
