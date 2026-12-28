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

**Nachtrag:** Nach diesem Stand ist das Besitzer-Modell gefallen. Der Client
**prüft nur noch** — er lädt keine Datei herunter (außer sich selbst), benennt nichts
um, sperrt nichts und löscht nichts; `owner` dokumentiert nur die Herkunft. Dieser
Text ist darauf abgestimmt; maßgeblich ist die `Prompt.md` im ModPack-Repo.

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

Was **nicht** auf der Allowlist steht, ist ein **Verstoss** — der Client meldet ihn dem
Spieler (Warnbildschirm beim Start, Beitritts-Blockade mit „Erneut prüfen") und dem
Server, der den Spieler hinauswirft. Die Datei **bleibt liegen**: der Client benennt
nichts um, löscht nichts und lädt nichts nach — entfernen muss sie der Spieler selbst.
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

**Für die Allowlist ist der Ordner nur eine Information:** Er liegt **unterhalb** von
`<Instanz>/mods/`. Ob eine Datei daraus erlaubt ist, entscheidet allein ihre
Allowlist-Zeile — der Ordner schützt nichts und belastet nichts. (Der Besitzer `launcher`
ist im Report des Skripts nur die Herkunftsangabe.) Prüfe den Pfad **am Rechner**
trotzdem: B2 gibt ihn an, B3 sagt, was mit lockeren JARs passiert.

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
Sie liegen **im Spielverzeichnis** und werden gegen die Allowlist geprüft wie jede andere
Datei. Stehen sie nicht darin, meldet der Client sie als Verstoss, und auf dem Server gilt
dasselbe: der Spieler wird hinausgeworfen. Die Datei selbst bleibt liegen — der Spieler
entfernt sie nach dem Hinweis des Clients selbst.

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

*Warum das wichtig ist:* Eine Mod, die der Spieler selbst hinzufügt, wird gegen die
Allowlist geprüft wie jede andere. Steht sie nicht darin, meldet der Client sie als
Verstoss — beim Start im Warnbildschirm, beim Beitritt in der Blockade — und der Server
**wirft** den Spieler hinaus. Genau das ist das gewünschte Verhalten. Die Datei bleibt
dabei liegen; entfernt wird sie vom Spieler selbst. Auf der Allowlist stehen darum die
Mods, die der Spieler **durchaus** haben darf.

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
> Hand gelegt hat. Der Pfad kann die beiden nicht unterscheiden. **Nur die `.noriskpack`
> belegt, welche Mod die eigene Mod des Administrators ist.** Eine Mod, die dort nicht
> steht, bekommt im Entwurf `owner: "player"` mit dem Hinweis des Administrators zu
> prüfen — sie wird **nicht** stillschweigend als Launcher-Mod eingetragen.
>
> Deshalb musst du dem Generator die `.noriskpack` mitgeben (`--noriskpack`). Ohne diese
> Angabe nimmt er **jede** Mod aus `<Instanz>/mods` auf — und eine eingetragene Mod gilt für
> **alle** Spieler.

### B7 — Der Launcher bringt **keinen** Java-Agent mit

> Im ganzen Quelltext des Launchers gibt es `-javaagent` nur in den Tests.

*Prüfen:* In der Kommandozeile des gestarteten Spiels (Launcher-Log, `latest.log`) nach
`-javaagent` suchen. Wenn keiner da ist, bleibt `agents` **leer**.

*Wichtig:* Eine **leere** `agents`-Liste heißt **kein Agent ist erlaubt**. Jeder `-javaagent`
ist dann eine Verletzung: der Client meldet ihn, der Beitritt wird blockiert, und der Server
wirft den Spieler hinaus. Das Spiel selbst läuft weiter — ein Agent lässt sich aus dem
laufenden Prozess nicht entfernen; entfernen muss der Spieler die Startoption.

### B8 — Die Resource Packs und Shader des Spielers sind **positive** Listen

> Der Client prüft `<gameDir>/resourcepacks` und `<gameDir>/shaderpacks` — das sind die
> Dateien **des Spielers**. Steht ein Shader nicht in der Liste, ist er ein Verstoss.
> Die vom **Server** geladenen Packs liegen in `<gameDir>/downloads` und werden **nicht**
> geprüft.

*Prüfen:*
```bash
ls -la "<Instanz>/resourcepacks" "<Instanz>/shaderpacks" "<Instanz>/downloads" 2>&1
```

*Konsequenz:* Shader und Resource Packs, die der Spieler selbst hinzugefügt hat, gehören
**nicht** in die Allowlist — solange sie nicht darin stehen, sind sie Verstoesse. Nur die,
die der Administrator freigibt, kommen hinein.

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
> Hash-Unterschied: die Datei bleibt liegen (der Client verändert **keine** Datei), aber
> der Befund geht an Spieler und Server. Steht die Mod **gar nicht** in der Allowlist,
> ist sie ein Verstoss — der Warnbildschirm nennt sie, der Beitritt wird blockiert, und
> der Server wirft den Spieler hinaus, bis die Allowlist sie nennt oder die Datei entfernt
> ist.

*Prüfen:* Für jede eigene Mod: SHA-256 in der Allowlist **und** SHA-256 der JAR in der
`.noriskpack` müssen **gleich** sein.

---

## 3. Die Regeln der Allowlist

### 3.0 Wer besitzt welche Datei — irrelevant für die Prüfung

Diese Tabelle ist der Kern — und ihre Aussage ist jetzt umgekehrt zur früheren Fassung:
**Niemand besitzt eine Datei im Sinne einer Aktion.** Der Client richtet sich
**ausschließlich nach der Allowlist**, nicht nach dem Ort der Datei und nicht nach einem
Besitzer:

| Wo die Datei liegt | Wird geprüft? | Folge bei Verstoss |
|---|---|---|
| `<Instanz>/mods/*.jar` — der flache Ordner, **auch der Mod-Installer** | ja | Verstoss wird gemeldet (Warnbildschirm, Beitritts-Blockade), Datei bleibt liegen; Server wirft den Spieler raus |
| `<Instanz>/mods/nrc-<Version>-fabric/` — der verwaltete Ordner des Launchers | ja | wie oben — steht die Mod in der Allowlist, ist sie erlaubt |
| Mod-Cache des Launchers (`…/noriskclient/meta/mod_cache/`) | ja | wie oben — der Cache schützt nichts; nur ein Eintrag in der Allowlist erlaubt die Mod |
| `files/` im ModPack-Repo (Eintrag mit `owner: "modpack"`) | die Datei **im Spiel** wird geprüft | `file` dokumentiert die erlaubte Datei; nachgeladen wird nichts |
| Java-Runtime, Bibliotheken, Agenten des Systems | nein | **Installation** — nie ein Verstoss |

*Zwei Folgen daraus, die man leicht falsch versteht:*

* **Jede Datei wird geprüft** — vom Client **und** vom Server, egal wo sie liegt. Eine
  Mod, die der Spieler über den eingebauten Mod-Downloader in den **Mod-Cache** des
  Launchers installiert hat, steht damit genauso unter der Allowlist wie eine im flachen
  `mods`-Ordner. Der Pfad kann die beiden Cache-Herkünfte nicht unterscheiden — die
  Allowlist muss die Mod nennen, sonst ist sie ein Verstoss.
* **Eine Mod, die der Spieler hinzufügt, bleibt liegen, bis er sie entfernt.** Sie liegt
  im flachen `mods`-Ordner (B3a) oder im Cache und steht nicht auf der Allowlist ⇒
  Verstoss. Der Client fasst die Datei nicht an; der Hinweis im Warnbildschirm nennt
  Datei und Ordner, damit der Spieler sie selbst entfernen kann.

### 3.1 `owner` — dokumentiert nur die Herkunft

Jeder Eintrag **kann** `owner` tragen. Das Feld sagt einem Menschen, der die Liste liest,
woher die Datei kommt. **Die Prüfung liest es nicht** — erlaubt ist allein, was die
Allowlist nennt:

| `owner` | Bedeutung (Herkunft) |
|---|---|
| `"modpack"` (Vorgabe) | Die Datei gehört zum ModPack (aus `files/` dokumentiert). |
| `"launcher"` | Der **Launcher des Spielers** liefert die Datei (Mod-Cache des offiziellen Packs oder Mods-Ordner der Instanz). |
| `"player"` | Der **Spieler** hat die Datei selbst hingelegt — oder der Generator konnte die Herkunft nicht belegen. |

*Für die 23 Mods des offiziellen Produktionspacks (B4) und die beiden Mods aus B5:*
`"owner": "launcher"`.
*Für die Mods des Administrators aus der `.noriskpack` (B6):* `"owner": "launcher"` **und**
**`version` + `sha256`** — damit ist die Datei gepinnt. Eine ausgetauschte JAR fällt damit auf.
*Für `secureclientadditions` (B9):* `"owner": "modpack"`.
*Für Resource Packs, Shader und Agents:* `"owner": "modpack"`.

**`"owner": "player"` ist der Eintrag, den der Entwurf für Mods ohne Herkunfts-Beleg
schreibt** — festgenagelt (Hash + Version), fertig, mit einem Hinweis an den
Administrator. Solche Einträge **erlauben** die Mod für alle Spieler, wie jeder andere
Eintrag auch; der Administrator muss sie prüfen und die löschen, die nur ein Spieler
geholt hat. Die Herkunft entscheidet nichts an der Prüfung — sie steht da, damit der
Administrator seine Entscheidung sehen kann.

**Offizielle NoRisk-Einträge bleiben namens-only** (keine Version, kein Hash) — der Launcher
pinnt die Versionen selbst, pro Minecraft-Version und Loader, und darf sie frei aktualisieren.

### 3.1a Der Client ändert keine Datei

Eine Datei, die nicht erlaubt ist, wird **gemeldet** — nicht gelöscht, nicht umbenannt,
nicht gesperrt. Sie bleibt auf der Platte, bis der Spieler sie selbst entfernt oder
deaktiviert. Der Warnbildschirm beim Start nennt den Verstoss mit Datei, Ordner und dem
Weg zur erlaubten Datei; der Beitritts-Bildschirm blockiert den Beitritt und bietet
**„Erneut prüfen"**, damit der Spieler nach seiner Änderung ohne Neustart weiterkommt.
Frühere Versionen haben fremde Dateien in `<name>.jar.disabled` umbenannt — eine so
liegende Datei lädt der Launcher nicht; sie ist kein Verstoss, nur toter Bestand.

Für dich ändert das nichts an der Allowlist. Es ändert aber die Erwartung: eine fremde
Mod im Mods-Ordner ist **kein** Fall, in dem der Client die Installation des Spielers
verändert — er meldet nur, und der Server wirft den Spieler hinaus.

### 3.2 Leerlisten

| Liste | Leer bedeutet | Begründung |
|---|---|---|
| `mods` | **nichts wird geprüft** | Sonst wäre jede Mod ein Verstoss — auch die des ModPacks. Das Spiel wäre für jeden Spieler unbenutzbar. |
| `resourcePacks`, `shaders` | **nichts ist erlaubt** | Positivliste: ein Shader, den der Administrator nie gesehen hat, darf nicht erlaubt sein. |
| `agents` | **kein Agent ist erlaubt** | Ein Agent ist bereits im Prozess — ein gelöschter Dateipfad nimmt ihn nicht heraus. Der Befund ist ein Verstoss; der Beitritt wird blockiert, der Server wirft hinaus. |

**Wichtig:** Diese Regeln gelten **nur, wenn die Allowlist wirklich gelesen wurde.** Ist das
Repository nicht erreichbar, wird **nichts** geprüft. Eine fehlende Allowlist darf
**keine** Datei als Verstoss melden, nur weil die Liste fehlt.

### 3.3 Was der Client prüft — und was nicht

* **Mods:** die Mods, die der Loader **wirklich geladen** hat (inklusive derer aus
  `fabric.addMods` und aus `fabric.modsFolder`).
* **Resource Packs / Shader:** jede Datei in `<gameDir>/resourcepacks` bzw.
  `<gameDir>/shaderpacks`. Server-Packs in `<gameDir>/downloads` bleiben **unangetastet**.
* **Agenten:** jeder `-javaagent` in der Kommandozeile. Ein Agent **außerhalb** des
  Spielverzeichnisses gehört zur Installation und ist **kein** Verstoss. Einer **innerhalb**
  ist ein Verstoss wie jede andere Datei — gemeldet, nicht entfernt (entfernen kann ihn nur
  der Spieler über seine Startoptionen).

### 3.4 `blockedKeywords`

Die Blockliste greift über den **Namen** einer Mod. `doomsday` ist bereits drin. Ergänze nur
Namen, die **eindeutig** nach einem Client benannt sind — eine zu allgemeine Zeichenkette
trifft normale Mods mit.

### 3.5 Was der Client meldet, wenn eine genannte Datei fehlt

Fehlt eine Datei, die ein Eintrag nennt (und der Eintrag ist nicht `"optional": true`),
ist das ein **Verstoss wie jeder andere**: der Warnbildschirm nennt die Datei, den
Ordner, die erwartete Version und — woher der Eintrag sie kennt — die Adresse oder den
Dateipfad, von wo der Spieler sie bekommt. Installieren tut der Client sie nicht; das
macht der Launcher (bei seinen Mods) oder der Spieler selbst.

Gemeldet werden **nur** die Einträge, die einen Namen nennen und nicht optional sind —
namenslose Einträge und `optional: true` werden übersprungen. Vorsicht bei den
Pack-Alternativen: Wer das Produktionspack benutzt, hat `nrc-mini` und `nrc-standalone`
**nicht** installiert — für diese beiden Einträge **gehört** `"optional": true` in die
Allowlist, sonst meldet der Client sie bei jedem Spieler als fehlend. Für die Mods des
Administrators aus der `.noriskpack` gilt ohne `optional` die volle Meldung.

**Das ist der wichtigste Hinweis für den Spieler:** Fehlt eine Mod des Administrators,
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
  forced-configs/               <- Config-Dateien (vom Client nicht mehr angewendet)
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
  "url": "https://…/sodium.jar",        // optional - woher die Datei kommt (der Launcher laedt sie)
  "file": "files/mods/sodium-0.6.0.jar",// optional - Datei im ModPack-Repo
  "target": "sodium-0.6.0.jar",         // optional - Dateiname im Zielordner
  "owner": "modpack",                   // Herkunft: modpack | launcher | player
  "optional": true                      // optional - die Datei darf fehlen
}
```

* `url` **oder** `file`: woher die erlaubte Datei kommt. Der Client lädt **beides
  nicht** — er vergleicht nur die Datei im Spiel mit dem Eintrag. (Einzige Ausnahme:
  der Eintrag der Mod selbst fürs Selbst-Update, dort hat `url` Vorrang.)
* `file` zeigt auf die dokumentierte Datei im ModPack-Repo; `target` ist der Name im
  Zielordner (`mods/`, `resourcepacks/`, `shaderpacks/`).
* `optional: true`: die Datei darf fehlen; ist sie da, muss sie zum Eintrag passen.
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
  `path` zeigt immer auf eine Datei im Ordner `forced-configs/`. **Der Client wendet
  das Feld nicht mehr an** — es wird gelesen, aber keine Config-Datei geschrieben.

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
Lauf unvollständig und die Spieler würden ihre Mods als Verstoss gemeldet bekommen. Der Generator nimmt sie aus der
bisherigen Allowlist (fehlen sie dort, holt er sie aus dem offiziellen Pack). Gehört eine Mod
der Instanz auch zum offiziellen Pack, gewinnt der Eintrag des Packs: die Mod des Launchers
ist nicht gepinnt, weil der Launcher sie in einer anderen Baustufe ausliefert. **Prüfe das
nach dem Lauf:** die 25 offiziellen Mods müssen noch da sein — **plus** die eigenen Mods des
Administrators.

**Die Herkunft trägt sich selbst ein** (das `owner`-Feld dokumentiert nur, woher eine
Datei kommt — die Prüfung liest es nicht):

| Was der Generator findet | `owner` | `file` | `version`/`sha256` |
|---|---|---|---|
| Mods des offiziellen Packs (Weg 1 und Weg 2) | `launcher` | nein | nein |
| Mods aus `<Instanz>/mods/` **mit** Beleg aus der `.noriskpack` (Weg 2) | `launcher` | **nein** | **ja, beide** |
| Mods aus `<Instanz>/mods/` **ohne** Beleg (Weg 2) | `player` | nein | **ja, beide** — fertiger Eintrag mit Hinweis zur Prüfung |
| Resource Packs und Shader (Weg 2) | `modpack` | ja | `sha256` |

Eine Mod aus der Instanz nennt **kein** `file`: die Mods des Administrators liegen in der
`.noriskpack`, nicht im ModPack-Repo — und der Client lädt ohnehin keine Datei nach. Der
Eintrag pinnt Hash und Version aus der JAR.

**Prüfe nach dem Lauf trotzdem jeden Eintrag.** Der Generator kennt die Herkunft einer Datei
nicht — er sieht nur, dass sie in `<Instanz>/mods/` liegt. Eine Mod, die der **Spieler** selbst
hingelegt hat, landet ohne `.noriskpack`-Beleg als `player`-Eintrag (festgenagelt, mit
Hinweis) in der Allowlist und wäre damit für **alle** Spieler erlaubt. Überlege bei jeder
Mod, ob der Administrator sie geliefert hat: **gehört sie dem Spieler, lösche den Eintrag
aus dem Entwurf** — sonst erlaubt die Allowlist sie für alle. Das ist gewollt: die
Entscheidung bleibt beim Administrator und wird vom Hinweis sichtbar gemacht.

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
**falscher** Hash ist schlimmer als ein **fehlender**: der Client meldet die Mod dann bei
jedem Spieler als Verstoss (Hash-Abweichung) — die Datei bleibt liegen, aber kein Spieler
kommt mehr ins Spiel.

### 5.5 Den Launcher gegen die Allowlist prüfen (neu)

Der offizielle Launcher übergibt dem Loader seine Mods über eine **Listendatei** mit einem
Pfad je Zeile (`nrc_fabric_mods_<Build>.txt`). Das Skript `scripts/check_launcher.py` liest
sie, gibt zu jeder Datei ihre **Herkunft** aus (Mod-Cache, verwalteter Ordner,
Mods-Ordner — nur eine Information) und vergleicht **jede** Datei mit der Allowlist:

```bash
python3 scripts/check_launcher.py "<Instanz>" \
    --allowlist secure-client/allowlist.json \
    --loader-mods "<Pfad aus fabric.modsFolder>"
```

Das Skript beantwortet die Frage, die bei jedem neuen ModPack gestellt wird: **läuft bei
diesem Spieler eine Mod, die nicht in der Allowlist steht?** Das ist kein Detail — der
Client meldet eine solche Datei als Verstoss und der Server **wirft** den Spieler hinaus,
egal ob sie im Cache des Launchers oder im Mods-Ordner liegt. Das Skript findet außerdem
Hash-Abweichungen (Allowlist und `.noriskpack` stammen nicht aus derselben JAR).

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
   gibt — sie wird ohnehin als Verstoss gemeldet. Merke dir ihren **genauen Dateinamen**.
3. **Belegen, dass sie geladen wird.** Die neue JAR liegt jetzt im **flachen**
   `<Instanz>/mods/` (B3a) **und** in der Listendatei des Launchers:
   ```bash
   grep -F "<Name der neuen JAR>" "<Meta-Datei aus B1>"
   ```
   *Ohne* diesen Treffer ist die Mod **nicht** geladen — dann ist der Test ungültig und
   du musst den Grund klären, bevor du weiterarbeitest.
4. **Prüfen, wie der Client sie behandelt.** Startet das Spiel, muss die Mod als
   **Verstoss** gemeldet sein — im Warnbildschirm beim Start (schließbar) und in der
   Beitritts-Blockade. Die Datei selbst **bleibt liegen** und wird **nicht** umbenannt:
   ```bash
   ls -la "<Instanz>/mods" | grep -F "<Name der neuen JAR>"
   ```
   Erwartet: die `.jar` liegt **noch da**, unverändert. Fehlt der Verstoss im
   Warnbildschirm, ist die Mod **nicht erkannt** ⇒ das ist ein Fehler, den du meldest.
   (Frühere Client-Versionen haben die Datei in `<Name>.jar.disabled` umbenannt — das
   gibt es nicht mehr.)
5. **Entfernen und erneut prüfen.** Entferne die Datei (wie es der Spieler tun muss) und
   drücke im Beitritts-Bildschirm **„Erneut prüfen"** — oder starte das Spiel neu und
   beitreten:
   ```bash
   grep -F "<Name der neuen JAR>" "<Meta-Datei aus B1>"
   ```
   Erwartet: die Datei steht **nicht mehr** in der Liste — die Mod wird nicht mehr
   geladen, und der Beitritt geht durch. **Solange** die Mod im Spiel liegt und nicht in
   der Allowlist steht, meldet der Client sie, und der Server **wirft** den Spieler
   hinaus. Das ist **richtig** und kein Fehler.

**Was das beweist:** Der Client findet eine selbst hinzugefügte Mod und meldet sie,
**ohne sie zu verändern** — der Spieler entfernt sie selbst (der Hinweis nennt Datei und
Ordner), und der Administrator sieht im Report, was los war.

**Und wenn die Mod auf der Allowlist stehen soll?** Dann gehört sie in die Allowlist des
ModPack-Repos — mit **Version** und **SHA-256** gepinnt. Ihre Herkunft (`owner`) richtet
sich nach dem Beleg: aus der `.noriskpack` → `launcher`, sonst → `player` (mit Hinweis).
Das ist eine Entscheidung des Administrators, **nicht** deine: frage nach (Abschnitt 1).

**Prüfe zusätzlich mit dem Skript (5.5):**

```bash
python3 scripts/check_launcher.py "<Instanz>" --allowlist secure-client/allowlist.json
```

Solange die Mod läuft und nicht in der Allowlist steht, muss dort ein **Fehler** stehen
(`fehlt_in_allowlist`) — auch wenn die JAR im Cache des Launchers liegt. Nach dem
Entfernen muss es wieder **`Fehler: 0`** heißen.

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
   wichtigste Einzelpunkt: eine selbst hinzugefügte Mod muss als **Verstoss** gemeldet
   werden (Warnbildschirm, Beitritts-Blockade, Server-Kick), die Datei bleibt
   **unverändert liegen**, und nach dem Entfernen durch den Spieler muss
   **„Erneut prüfen"** den sauberen Stand bestätigen.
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
3. `secure-client/files/…` — die Resource Packs und Shader, die der Administrator freigibt
   (die dokumentierten erlaubten Dateien; der Client lädt sie nicht nach).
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
  Sie stehen drin, damit ein Spieler mit einem dieser Packs seine Mod nicht als Verstoss
  gemeldet bekommt, solange die Hosts nicht erreichbar sind.
* **Die 25 offiziellen Mods nicht mit `version`/`sha256` pinnen.** Der Launcher liefert
  sie je nach Version und Loader in anderer Baustufe; ein Hash aus einem Build meldete
  die Mod bei jedem anderen Spieler als Verstoss. Gepinnt werden nur die Mods, die
  **der Administrator** liefert.
* **Keine Mod hinzufügen, die das Produktionspack nicht mehr hat.** `entityculling` und
  `moreculling` sind am 2026-12-14 rausgefallen, `nrc-mixin-bootstrap` und `optifine` gibt es
  nur für Forge. Beide Gruppen gehören **nicht** in die Allowlist.
* **Die `.noriskpack` nicht selbst bauen.** Der Export steckt im offiziellen Launcher; eine
  von Hand gebaute ZIP kann Profil und Overrides verheeren, ohne dass es auffällt.
* **Kein Push auf `main`** und kein Push ohne Freigabe. PR/Commit, dann entscheidet der
  Benutzer.
* **`blockedKeywords` nicht auffüllen, nur um Platz zu haben.**
* **Die `owner`-Werte nicht vereinheitlichen.** Sie dokumentieren die Herkunft —
  „alles `launcher`" würde den Leser über die Mods eines Spielers hinwegtäuschen, und
  der Entwurf verlöre seine Hinweise. Die Prüfung liest das Feld nicht; falsch ist eine
  Angabe trotzdem, weil die Liste sonst lügt.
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
| Wer setzt den `owner`? | **Der Generator** (nur Herkunft, die Prüfung liest das Feld nicht). Mods aus `<Instanz>/mods/` **mit** `.noriskpack`-Beleg → `launcher` **mit** Version und SHA-256, ohne `file`; **ohne** Beleg → `player`, gepinnt, mit Hinweis. Offizielle Mods → `launcher`, nur Name. Resource Packs und Shader → `modpack`. |
| Was passiert, wenn eine genannte Datei fehlt? | Ist der Eintrag nicht `optional`, ist das ein **Verstoss**: der Warnbildschirm nennt Datei, Ordner, erwartete Version und die Herkunft aus dem Eintrag. Der Client installiert nichts — liefern muss der Launcher oder der Spieler. |
| Was bedeutet ein leeres `agents`? | **Kein** Agent erlaubt — jeder `-javaagent` im Spielverzeichnis ist ein Verstoss (gemeldet, Beitritt blockiert, Server-Kick). |
| Was bedeutet ein leeres `shaders`? | **Kein** Shader erlaubt — Positivliste. |
| Was bedeutet ein leeres `mods`? | **Nichts** wird geprüft — die Mods des Spielers bleiben. |
| Wann wird nichts geprüft? | Wenn die Allowlist **nicht gelesen** werden konnte (Repository nicht erreichbar). |
| Wie heißen die Ordner für Packs? | `<gameDir>/resourcepacks`, `<gameDir>/shaderpacks`, `<gameDir>/downloads` (Server-Packs, ungeprüft). |
| Wo ist die Referenz-Allowlist? | `src/test/resources/sc-modpack/allowlist.json` im Secure-Client-Repo. |
| Wo ist die Format-Spezifikation? | `Prompt.md` im ModPack-Repo (wird von `check_prompt.py` geprüft). |
