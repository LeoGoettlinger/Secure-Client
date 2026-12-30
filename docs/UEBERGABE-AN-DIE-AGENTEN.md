# Übergabe an die drei Agenten

**Stand:** 2026-12-16 · Secure-Client `main` = `c5333ae` · Arbeitsbranch =
`arena/26f5c33e-secure-client`

Dieses Dokument ist die **Übergabe an den Benutzer**. Es sagt, was fertig ist, was in
welchem Repository noch offen ist und welche Anweisungen aus früheren Runden **überholt**
sind und nicht mehr ausgeführt werden dürfen. Die eigentlichen Aufträge stehen in den
drei Prompts — dieses Dokument ersetzt sie nicht, es führt sie zusammen.

| Agent | Auftrag | Auftragsdokument | Wo gearbeitet wird |
|---|---|---|---|
| **Lokal** | Allowlist aus der echten Installation bauen und prüfen | [`docs/PROMPT-FUER-DEN-LOKALEN-AGENTEN.md`](PROMPT-FUER-DEN-LOKALEN-AGENTEN.md) | auf dem Rechner des Benutzers, Ergebnis im SC-ModPack-Repo |
| **SC-ModPack** | den Stand v1.1.9 ins ModPack-Repo übernehmen | [`docs/PROMPT-AN-DEN-SEC-MODPACK-AGENTEN.md`](PROMPT-AN-DEN-SEC-MODPACK-AGENTEN.md) + [`docs/sc-modpack.patch`](sc-modpack.patch) | `LeoGoettlinger/SC-ModPack` |
| **Website** | die öffentliche Seite auf den Live-Daten aufbauen | [`../Web-Prompt.md`](../Web-Prompt.md) | `LeoGoettlinger/Secure-Client-Additions-WEB`, Ordner `web/` |

**Zum Weiterschicken** gibt es drei **kurze** Aufträge, die nur sagen, was sich
**geändert** hat — nicht, wie alles sein soll:

| Datei | Für wen |
|---|---|
| [`docs/AUFTRAG-AN-DEN-LOKALEN-AGENTEN.md`](AUFTRAG-AN-DEN-LOKALEN-AGENTEN.md) | den lokalen Agenten |
| [`docs/AUFTRAG-AN-DEN-SC-MODPACK-AGENTEN.md`](AUFTRAG-AN-DEN-SC-MODPACK-AGENTEN.md) | den SC-ModPack-Agenten |
| [`docs/AUFTRAG-AN-DEN-WEBSITE-AGENTEN.md`](AUFTRAG-AN-DEN-WEBSITE-AGENTEN.md) | den Website-Agenten |

---

## 1. Was fertig ist

### 1.1 Die Mod

* Release **v1.1.9** ist veröffentlicht:
  `secure-client-additions-1.1.9.jar`, SHA-256
  `53c918adeda3d2e77be8ccad8d86bc78f889fabbeecbe44f440aa69269dbe731`, 246765 Byte.
  <https://github.com/LeoGoettlinger/Secure-Client/releases/tag/v1.1.9>
* Zusammengeführt: **PR #17** (Besitz einer Datei, Sperren, Administratoren, Report),
  **PR #19** (Allowlist auf v1.1.6), **PR #21** (26.3-Audit, Server-Meldung), **PR #20** (Verweise in den Agenten-Prompts),
  **PR #24** (genaue Identitaet einer Datei, Admin-Menue zeichnet sich selbst, Behebung des Baufehlers),
  **PR #25** (Version und CHANGELOG für v1.1.9).
* Der Workflow **Runtime** prüft den echten Fabric-26.3-Server mit dem gebauten JAR; er
  läuft seit dem Retry-Fix (`apt-get` scheitert manchmal) durch.

### 1.2 Die Regeln, die jetzt gelten

| Regel | Wie sie wirkt |
|---|---|
| **Besitz einer Datei** (`owner`) | Dokumentiert nur die Herkunft (`modpack`, `launcher`, `player`) — die Prüfung liest das Feld nicht. Erlaubt ist allein, was die Allowlist nennt. |
| **Prüfen statt ändern** | Der Client lädt **keine** Datei herunter (außer sich selbst beim Selbst-Update), benennt nichts um und löscht nichts. Verstösse meldet er dem Spieler (Warnbildschirm beim Start, Beitritts-Blockade mit „Erneut prüfen") und dem Server; der Server wirft den Spieler hinaus. |
| **Leerlisten** | `mods` leer ⇒ nichts wird geprüft. `resourcePacks`/`shaders` leer ⇒ nichts ist erlaubt (Positivliste). `agents` leer ⇒ **kein** Java-Agent ist erlaubt — ein gefundener Agent ist ein Verstoss wie jeder andere. |
| **Nur mit Hash** | Eine Datei wird nur **festgenagelt** geprüft, wenn die Allowlist ihren SHA-256 nennt; ohne Hash prüft der Eintrag nur den Namen. Geladen wird nichts. |
| **Administratoren** | `secure-client/admins.json` mit der **UUID** des Kontos; `allowed-usernames.json` bleibt davon getrennt (Ausnahmen von den Prüfungen). |
| **Report** | Jede geladene Datei wird gemeldet (ID, Name, Version, SHA-256, Dateiname); der Status ist `checks-ok` oder `checks-violated`. Dateien der Installation werden nie als Verstoss gemeldet. Verändert wird keine Datei. |
| **Server-Packs** | Packs aus `<gameDir>/downloads` gehören dem Server und werden nicht geprüft. |

### 1.3 Die geprüften Zahlen

* Das offizielle Produktionspack hat für **Fabric 26.3 genau 23 Mods** — in allen fünf
  Packs (`norisk-prod`, `-stable`, `-nexus`, `-development`, `-bughunter`) dieselben.
* `nrc-mini` und `nrc-standalone` sind zwei **eigene** offizielle Packs
  (`noriskclient-mini`, `noriskclient-standalone`) mit je **einer** Mod.
* Zusammen sind das die **25 offiziellen Allowlist-Einträge**; mit `secureclientadditions`
  sind es **26** Einträge.
* **Nicht** in der Allowlist: `entityculling` und `moreculling` (am 2026-12-14 aus dem
  Produktionspack genommen) sowie `nrc-mixin-bootstrap` und `optifine` (nur Forge 1.7–1.12).

### 1.4 Die Werkzeuge

Im Secure-Client-Repo unter `scripts/`:

| Datei | Was sie tut |
|---|---|
| `generate_allowlist.py` | baut die Allowlist — aus dem offiziellen Pack oder aus einer installierten Instanz |
| `check_prompt.py` | prüft, dass `Prompt.md` und die ausgelieferten Dateien zusammenpassen (`Fehler: 0`) |
| `test_generate_allowlist.py` | Regressionstests des Generators **und** der Checker-Regel |
| **`check_launcher.py`** | **neu:** vergleicht die Mods, die der offizielle Launcher dem Loader gibt, mit der Allowlist — das Gegenstück zu B1–B5 |
| **`test_check_launcher.py`** | **neu:** Regressionstests des Launcher-Vergleichs (läuft in der CI mit) |
| `update_modpack.py` | erzeugt, prüft und committet die Allowlist im ModPack-Repo — **pusht nicht** |
| `publish_modpack.sh` | veröffentlicht den Stand nach `SC-ModPack/main` (braucht Schreibrechte) |

`check_launcher.py` und `test_check_launcher.py` stehen jetzt in **beiden** Repos: sie
gehören zu den gemeinsamen Dateien, die `update_modpack.py` ins ModPack-Repo übernimmt.
Der lokale Agent arbeitet im ModPack-Repo und braucht das Werkzeug dort.

**In diesem Branch wurde an den Werkzeugen etwas geändert — das ist der Grund, warum der
Patch neu ist:**

1. **Ein Lauf gegen eine Instanz behält die Mods des offiziellen Packs.** Vorher
   ersetzte er die 26 Einträge durch vier (die Mod selbst, `nrc-mini`, `nrc-standalone` und
   die eine Mod der Instanz) — die 23 Produktionsmods waren danach **weg**. Sie liegen
   nicht in der Instanz, sondern im Mod-Cache des offiziellen Launchers; der Generator
   nimmt sie jetzt aus der bisherigen Allowlist (fehlen sie dort, holt er sie aus dem
   offiziellen Pack). Gehört eine Mod der Instanz auch zum offiziellen Pack, gewinnt der
   Eintrag des Packs: die Mod des Launchers ist nicht gepinnt, weil der Launcher sie in
   einer anderen Baustufe ausliefert.
2. **Der Checker nimmt die eigenen Mods des Administrators an.** Vorher verlangte er, dass
   die Allowlist **genau** den Mods der Tabelle *Die Mods des offiziellen Produktionspacks*
   entspricht — die eigene Mod des Administrators wäre damit ein Fehler gewesen. Jetzt
   gilt: jede Mod der Tabelle muss in der Allowlist stehen, und jede Mod der Allowlist
   außerhalb der Tabelle muss eine **eigene Mod des Administrators** sein (erkennbar
   daran, dass ihr `sha256` aus einer JAR gelesen wurde und sie keine `url` nennt). Eine
   **neue** Mod des offiziellen Packs, die nicht in der Tabelle steht, fällt weiterhin auf.
3. **Der Besitzer wird festgeschrieben.** Eine Allowlist ohne `owner`-Feld — der Stand,
   den das SC-ModPack-Repo bisher hatte — erkannte die Mods des offiziellen Packs nicht:
   sie wären bei einem Lauf gegen die Instanz **weggefallen**, und der Spieler wäre nicht
   mehr spielbar gewesen. Jetzt gilt: eine Mod mit **Adresse und ohne Hash** gehört dem
   offiziellen Launcher, und ihr `owner` wird auf `"launcher"` gesetzt. Ebenso bekommen
   `nrc-mini` und `nrc-standalone` ihren Besitzer — sie liefert der Launcher aus seinem
   Mod-Cache. Die eigene Mod des Administrators (Hash, **keine** Adresse) bleibt davon
   unberührt.
4. **Regressionstests** für beides (`test_merge_instanz_mods`, `test_checker_und_erlaubliste`,
   `test_besitzer_der_nightly_mods`, `test_allowlist_ohne_besitzer`).

### 1.4a Der Mod-Installer — was der Quellcode des Launchers sagt

Der Quellcode des offiziellen Launchers (`noriskclient-launcher`) wurde gelesen. Drei
Fakten, die vorher nur Vermutungen waren:

| | |
|---|---|
| **Pfad des verwalteten Ordners** | `<Instanz>/mods/nrc-<Version>-fabric` — bei gemeinsam genutzten Profilen mit einem Kürzel dahinter. **Nicht** `profiles/<Profil>/mods/…`; die alte Annahme im lokalen Prompt war falsch. |
| **Wie der Loader die Mods bekommt** | `-Dfabric.addMods=@<Meta-Datei>` — die Meta-Datei `nrc_fabric_mods_<Profil-ID>_<Version>.txt` enthält die Cache-Pfade des Launchers **und** die losen JARs aus `<Instanz>/mods`. |
| **Wo der Mod-Installer ablegt** | im **flachen** `<Instanz>/mods` (der Ordner `custom_mods/` wird nur noch als Rückwärtskompatibilität gelesen). |

**Daraus folgt:** eine Mod, die der Spieler über den Mod-Installer hinzufügt, landet im
Spielverzeichnis, wird vom Loader geladen und gegen die Allowlist geprüft wie jede
andere Mod. Steht sie nicht darin, meldet der Client sie als Verstoss, und der Server
wirft den Spieler hinaus. Der Client sperrt und benennt nichts mehr — ältere Versionen
haben solche Mods in `<name>.jar.disabled` umbenannt; eine so liegende Datei lädt der
Launcher nicht und meldet `check_launcher.py` als `GESPERRT`, ohne sie als Fehler zu
zählen (sie läuft nicht).

Der Ordner `<Instanz>/mods/nrc-<Version>-fabric` liegt **unterhalb** des Mods-Ordners.
Für die Prüfung ist das nur eine Information: die Herkunft steht im Report des Skripts,
entscheidet aber nichts. Erlaubt oder Verstoss entscheidet allein die Allowlist —
auch für Dateien in diesem Ordner. Genau das wird am Rechner geprüft (Abschnitt B2 des
lokalen Prompts).

### 1.4b Die Seite "Modpack" im Admin-Menue (neu)

Der Administrator eines ModPacks hatte zwei Probleme: er musste die Allowlist von Hand
pflegen, und er konnte nicht sehen, ob das, was bei den Spielern wirklich laeuft, zur
Allowlist passt. Beides gibt es jetzt im Admin-Menue (Minus-Taste), auf der neuen Seite
**"Modpack"**:

* Sie vergleicht die **gerade geladenen** Mods mit der Allowlist. Zu jeder Mod steht, ob
  sie erlaubt ist, ob ihr SHA-256 abweicht, ob ihre Version abweicht und ob der Name auf
  der Blockliste steht. Die Mods des Launchers werden mit verglichen - der Client
  aendert an keiner Datei etwas, aber der Administrator soll sie sehen, wenn seine
  Allowlist eine Mod des offiziellen Packs nicht nennt.
* Die Eintraege der Allowlist, die **nicht geladen** sind, werden genannt. Das ist **kein
  Fehler**: `nrc-mini` und `nrc-standalone` sind Alternativen zum Produktionspack und
  werden bei `norisk-prod` nie geladen.
* Der Knopf **"Allowlist erzeugen"** schreibt die Eintraege der **ganzen Instanz** als
  JSON nach `<gameDir>/secure-client-additions/allowlist-entwurf.json` und legt sie in die
  Zwischenablage: die geladenen Mods und die JARs aus den Mods-Ordnern, die der Loader
  bekommen hat (auch die, die gerade nicht geladen sind), dazu alle vier Listen der
  Allowlist. Unter dem Entwurf stehen die **Hinweise** zu den neuen Eintraegen (was der
  Administrator noch tun muss) und die Dateien, die **nicht eingetragen** wurden.

**Zwei Regeln, die dabei gelten — beide stehen in der `Prompt.md`:**

1. **Der Entwurf ist die Allowlist, wie sie ist, plus die Mods der Instanz, die die
   Allowlist noch nicht nennt - geladen oder nicht.** Die Reihenfolge der Allowlist
   bleibt erhalten, damit der
   Unterschied beim Einfuegen klein bleibt. **Die Eintraege, die nicht geladen sind, bleiben
   auch stehen** — bei `norisk-prod` werden `nrc-mini` und `nrc-standalone` nie geladen
   (sie sind Alternativen zum Produktionspack). Ein Entwurf nur aus den geladenen Mods
   wuerde sie aus der Allowlist streichen — wer ihn einfuegt, verliert die beiden
   Nightly-Packs.
2. **Ein Eintrag, der schon in der Allowlist steht, bleibt unveraendert.** Sein SHA-256
   ist der Beweis, dass die Datei nicht ausgetauscht wurde. Ein Eintrag, der neu aus einem
   laufenden Spiel gebaut wird, wuerde eine ausgetauschte Datei als "richtig" aufnehmen -
   der Beweis waere aus dem Cheat selbst gebaut.
3. **Eine Mod des offiziellen Packs bekommt weder SHA-256 noch Version.** Der offizielle
   Launcher liefert die Mods des offiziellen Packs in einer anderen Baustufe fuer jeden
   Loader und jede Minecraft-Version. Ein Hash aus einem Build wuerde bei jedem Spieler eine
   Meldung erzeugen. Ihre Adresse muss aus dem offiziellen Pack uebernommen und in der
   `Prompt.md` dokumentiert werden. **Offiziell ist eine Mod, wenn das offizielle Pack
   sie fuer diese Minecraft-Version und diesen Loader nennt** - gefunden ueber Dateiname,
   ID oder Anzeigenamen; der Ordner der Datei in der Instanz entscheidet nichts (siehe
   Abschnitt 1.4c).

Eine Mod des Spielers - auch eine aus dem Mod-Installer des Launchers - bekommt ihren
SHA-256 und ihre Version aus dem JAR und gehoert dem **Spieler** (`owner: "player"`),
solange nichts anderes belegt ist: der Pfad kann die eigenen Mods des Administrators aus
der `.noriskpack` nicht von den Mods eines Spielers unterscheiden. Das `owner` ist nur
die Herkunftsangabe - es schuetzt nichts und belastet nichts, weil die Pruefung das Feld
nicht liest; geraten wird trotzdem nicht, damit die Liste fuer den Leser stimmt. Zwei
Belege heben das auf: die `.noriskpack`, die der Administrator in das
**Spielverzeichnis** legt (der Entwurf liest `overrides/mods/` daraus und traegt diese
Mods gleich als `launcher` ein), und der Skript-Lauf mit `--noriskpack`. Eine Mod aus
der Instanz nennt **keinen** Pfad im ModPack-Repository: der Eintrag pinnt Hash und
Version, und niemand laedt die Datei aus dem Repository - der Client laedt ueberhaupt
keine Datei. Ihre JAR gehoert in die `.noriskpack` des Administrators.

**Das ist die Antwort auf die Frage nach der lokalen Mod, die nicht auf Modrinth oder
Curseforge liegt:** sie landet im `mods/`-Ordner der Instanz, der Generator
(`scripts/generate_allowlist.py`) nimmt sie mit Hash und Version auf, und ab jetzt auch das
Admin-Menue im Spiel.

**Eine Mod aus der Instanz, die die Allowlist noch nicht nennt und die weder die
`.noriskpack` belegt noch das offizielle Pack nennt, wird festgenagelt eingetragen.**
Der Entwurf entsteht in der Instanz des Administrators, und die Mod laeuft dort: sie
wegzulassen waere eine unvollstaendige Allowlist. Sie bekommt `owner: "player"` mit
SHA-256 und Version aus genau dieser Instanz - einen **fertigen** Eintrag - und der
Hinweis sagt dem Administrator, was zu pruefen ist: eigene Mod aus der `.noriskpack`
(Eintrag bleibt so; mit der `.noriskpack` im Spielverzeichnis traegt er gleich
`owner: "launcher"`), Mod des offiziellen Packs (Adresse aus dem offiziellen Pack statt
Hash und Version eintragen, sonst meldet jede andere Baustufe einen Verstoss) oder eine
Mod, die nur ein Spieler geholt hat (Eintrag loeschen - die Allowlist ist die
Erlaubnisliste des ModPacks). Die Pruefung kennt keinen Besitzer: fuer sie ist eine
Datei, die die Allowlist nicht nennt, ein Verstoss - wo immer sie liegt (siehe
Abschnitt 1.4c). Der Entwurf ist ein Vorschlag des Administrators, kein Checker.

Was gar nicht eingetragen wird, sind die Dateien, die nicht festgenagelt werden koennen:
eine Mod ohne Datei, ohne SHA-256 oder ohne Mod-ID (kein `fabric.mod.json`) und eine
Injection ohne Datei. Sie stehen unter **"Nicht eingetragen"** - ein Eintrag ohne Hash
wuerde jede Datei dieses Namens erlauben. Neue Resource Packs und Shader werden dagegen
Dateien des ModPacks (`owner: "modpack"`, `file` auf `files/resourcepacks/...` bzw.
`files/shaderpacks/...`); die Dateien kopiert der Administrator ins Repository, genau wie
beim Skript-Lauf.

### 1.4c Der eingebaute Mod-Downloader des Launchers — die Luecke, die gefunden wurde

Der Quellcode des offiziellen Launchers wurde erneut gelesen, diesmal mit der Frage: **wo
landet eine Mod, die der Spieler ueber den eingebauten Mod-Downloader (Modrinth/CurseForge)
installiert?** Die Antwort ist nicht der flache `mods/`-Ordner:

| Schritt | Was der Launcher tut (Quelle) |
|---|---|
| 1 | Die Mod kommt in die **Profil-Metadaten** (`profile.mods`) und wird als Modrinth/CurseForge-Quelle vermerkt. |
| 2 | Die JAR wird in den **zentralen Mod-Cache** des Launchers geladen: `LAUNCHER_DIRECTORY.meta_dir()/mod_cache/` — **ausserhalb** der Instanz, **global** fuer alle Profile. |
| 3 | Beim Start werden die Mods des Packs **und** die Mods des Profils in **eine** Liste zusammengefuehrt (`resolve_target_mods`) — beide landen im selben Cache. |
| 4 | Der Loader bekommt sie ueber die **Meta-Datei** `nrc_fabric_mods_<Profil-ID>_<Version>.txt` mit `-Dfabric.addMods=@<Meta-Datei>`. Die Datei wird bei **jedem Start neu geschrieben**. |
| 5 | Zusaetzlich liest der Loader die losen JARs aus `<Instanz>/mods` (das ist der Weg des **Mod-Installers**). `.jar.disabled` wird dabei uebersprungen. |

**Die Luecke, die daraus folgt:** der Mod-Cache enthaelt die Mods des **offiziellen Packs**
**und** die Mods, die der **Spieler** installiert hat — und beide stehen in derselben
Listendatei. Der Pfad kann die beiden nicht unterscheiden. Frueher hat der Client eine
nicht erlaubte Mod im Cache deshalb als „gehoert dem Launcher" behandelt: **sie wurde
weder gesperrt noch gemeldet und stand nie im Report an den Server.** Sie lief dabei
vollstaendig — Fabric laedt alle Mods, bevor der Client seine erste Pruefung macht, also
sind die Mixins und die Client-Entrypoints der Mod lange aktiv. Diese Luecke ist mit der
Umkehrung unten geschlossen - und mit dem Wegfall des Besitz-Modells ganz beseitigt: der
Client kennt keinen Besitzer mehr, nur noch die Allowlist.

**Die Regel: die Allowlist entscheidet, nicht der Pfad - und kein Besitzer.**

* Eine Mod, die die Allowlist **nennt**, ist erlaubt - egal, ob ihre Datei im Mod-Cache
  des Launchers, im verwalteten Ordner oder im Mods-Ordner des Spielers liegt. Das
  `owner`-Feld des Eintrags ist dabei nur die Herkunftsangabe und wird von der Pruefung
  nicht gelesen.
* Eine Mod, die die Allowlist **nicht nennt**, ist ein **Verstoss** - auch im Cache des
  Launchers. Der Client meldet sie dem Spieler (Warnbildschirm, Beitritts-Blockade mit
  „Erneut pruefen"), und der Server entfernt den Spieler.
* **Keine Datei wird umbenannt oder geloescht.** Der Client fasst keine Datei an - weder
  im Cache noch im Spielverzeichnis. Entfernen muss der Spieler die Datei selbst; der
  Hinweis im Warnbildschirm nennt ihm Datei und Ordner.
* `scripts/check_launcher.py` meldet eine Mod im Mod-Cache, die nicht in der Allowlist
  steht, als **Fehler** statt als Hinweis. `scripts/test_check_launcher.py` hat
  dafuer einen Regressionstest.

**Wichtig fuer den Betrieb:** der Server wirft den Spieler jetzt auch fuer eine Mod
heraus, die der Spieler ueber den eingebauten Downloader installiert hat. Das ist der
Sinn der Aenderung. **Wenn NoRisk dem Produktionspack eine Mod hinzufuegt**, die die
Allowlist noch nicht kennt, werden die Spieler entfernt, bis die Allowlist neu erzeugt
wurde. Der Hebel dafuer ist `kickOnNotAllowedMod` in der Allowlist (Vorgabe `true`):
auf `false` setzen, dann wird nur gemeldet. Der Wert ist bisher nirgends dokumentiert
gewesen und steht jetzt in beiden `Prompt.md`.

**Der Allowlist-Stand passt zum Live-Pack.** `norisk-prod` aus
`NoRiskClient/nrc-configs` fuehrt fuer Minecraft 26.3 / Fabric genau die **23** Mods, die
die Allowlist nennt. Die beiden weiteren Mods des Packs (`nrc-mixin-bootstrap` und
`optifine`) haben **keine** Kompatibilitaet fuer 26.3 — sie werden bei `norisk-prod` gar
nicht installiert.

| Datei | Was sie tut |
|---|---|
| `src/main/java/.../ModPackCompare.java` | der Vergleich der geladenen Mods mit der Allowlist (rein, ohne Spiel) |
| `src/main/java/.../AllowlistWriter.java` | baut die Eintraege der Allowlist aus den geladenen Mods (rein) |
| `src/test/java/.../ModPackCompareTest.java` | 12 Tests des Vergleichs |
| `src/test/java/.../AllowlistWriterTest.java` | 21 Tests des Entwurfs |

Die beiden Klassen liegen in `src/main`, damit sie **ohne laufendes Spiel** geprueft werden
koennen - wie `ArtefactRules` und `ArtefactOwnership`. Die CI fuehrt die Tests der Mod jetzt
in einem eigenen Schritt aus ("Test the rules of the mod"), damit sie sichtbar sind.

### 1.4d Die Grenze der Durchsetzung — was der Client **nicht** verhindern kann

Das muss der Betreiber wissen, sonst hält er den Client fuer einen Schutz, der er nicht
ist. Der Client ist ein **Melder**, kein **Riegel**:

* **Fabric laedt alle Mods, bevor der Client zum ersten Mal prueft.** Die Mixins und die
  Client-Entrypoints einer nicht erlaubten Mod sind also lange aktiv, bevor der Report
  den Server erreicht und der Server den Spieler entfernt. Bis dahin hat die Mod bereits
  gearbeitet.
* **Ein Kick beendet das Spiel nicht sofort.** Zwischen der Meldung und dem Kick liegt
  der Weg ueber den Server; ein Mod mit einem eigenen Thread kann in diesem Fenster noch
  handeln.
* **Was der Client wirklich erreicht:** die Datei wird beim naechsten Start **nicht mehr
  geladen** (umbenannt nach `.disabled`), der Report nennt sie, und der Server entfernt
  den Spieler. Der Schaden, den die Mod bis dahin angerichtet hat, bleibt.
* **Was der Client nicht erreicht:** er kann eine Mod nicht am Laden hindern, die er erst
  nach dem Start sieht, und er kann nichts rueckgängig machen, was sie vorher getan hat.

Der einzige Ort, an dem eine Mod **vor** ihrem ersten Code ausgeschlossen werden kann,
ist die Allowlist der Instanz bzw. die Liste des Launchers — also **vor** dem Start des
Spiels. Deshalb ist die Allowlist das entscheidende Instrument und nicht der Client.

### 1.4d-2 Die drei offenen Fragen — beantwortet

**Frage 1: Ist **jede** geladene Mod durchsetzbar, auch aus dem Mod-Installer des
Launchers?**

*Ja, mit einer wichtigen Nuance, die jetzt dokumentiert ist.*

`FabricLoader.getAllMods()` zaehlt **jede** geladene Mod auf — unabhaengig davon, woher
sie kommt. Der Client braucht also keine Dateisuche, um eine Mod zu finden: was geladen
wird, wird geprueft. Es gibt keinen Ort im Spiel, an dem sich eine Mod verstecken kann.

Danach entscheidet allein die **Allowlist**, ob eine Datei erlaubt ist. Der **Besitz**
gibt es als Massnahme nicht mehr - er steht nur noch als Herkunftsinformation im Report
des Skripts (`quelle`):

| Wo die Mod liegt | Massnahme des Clients | Was der Server tut |
|---|---|---|
| `<Instanz>/mods` (Spieler) | gegen die Allowlist geprueft; Verstoss wird gemeldet, Datei bleibt liegen | **Kick** bei `kickOnNotAllowedMod` |
| `<Launcher-Daten>/mod_cache` (unbekannt) | gegen die Allowlist geprueft; Verstoss wird gemeldet, Datei bleibt liegen | **Kick** bei `kickOnNotAllowedMod` |
| `<Launcher-Daten>/mod_cache` (offizielles Pack) | gegen die Allowlist geprueft - steht sie darin, ist sie erlaubt | nichts |
| `.noriskpack` des Administrators | gegen die Allowlist geprueft - steht sie darin, ist sie erlaubt | nichts |

Es gibt **keine** Massnahme pro Ordner mehr: umbenannt oder geloescht wird nirgends, und
eine Datei im Cache ist nicht „sicher", nur weil der Launcher sie gelegt hat. Die
Durchsetzung liegt beim Server (Kick) und beim Spieler (er entfernt die Datei selbst,
nach dem Hinweis des Clients) - der Client meldet nur.
fuer das Spielverzeichnis beim Client.**

Fuer den Spieler heisst das: eine Mod aus dem Mod-Installer des Launchers wird gemeldet
und der Spieler wird vom Server entfernt. Die Mod zu entfernen ist seine Aufgabe —
der Client kann sie nicht fuer ihn loeschen.

**Frage 2: Was macht der Generator der Allowlist im Spiel?**

Er ist **sicher**, und das ist an drei Stellen geprueft:

* Er nimmt **nur** Mods auf, deren Pfadbesitzer `PLAYER` ist. Mods aus dem Cache des
  Launchers und Mods fremder Spieler bekommen **keine** globale Erlaubnis.
* Bestehende Eintraege der Allowlist bleiben **unveraendert** — auch ihr SHA-256.
* Fuer die Mods des offiziellen Packs schreibt er die **echte** Adresse des Launchers,
  keine eigene.

Ein Mod des offiziellen Packs, das der Administrator nicht besitzt, wird also **nicht**
in die Allowlist des Spielers geschrieben. Es bleibt eine Meldung.

**Frage 3: Wer darf das Admin-Menue oeffnen?**

**Nur die ausgenommenen Spieler, die Administratoren und der Besitzer der Maschine.**

Das Menue zeigt, welche Mods geladen sind, was die Allowlist sagt und was der Server
ueber den Spieler melden wuerde. Das sind Angaben ueber die **Maschine** des Spielers -
sie gehoeren nicht jedem. Fuer alle anderen bleibt das Menue zu; sie sehen eine kurze
Meldung und sonst nichts.

| Wer | Woran das erkannt wird |
|---|---|
| ausgenommene Spieler | `allowed-usernames.json` (Name) |
| Administratoren | `admins.json` (**UUID**) - der Name reicht nur, wenn die Liste ueberhaupt keine UUID nennt |
| Besitzer der Maschine | `checksForMe` in `admin.json` neben dem Cache der Mod - eine **lokale** Datei, die nur der Besitzer schreiben kann |

Laesst sich die Konfiguration des ModPacks **nicht lesen**, bleibt das Menue ebenfalls
zu: ohne die Listen der ausgenommenen Spieler und der Administratoren laesst sich niemand
erkennen. Ein leeres `admins.json` heisst also nicht "alle duerfen", sondern
"niemand wird als Administrator erkannt".

Alles, was das Menue **tut**, ist zusaetzlich serverseitig geschuetzt:
`ScServer.handleAdminAction` weist `LIST`, `CLOSE`, `DEACTIVATE` und `INFO` zurueck,
wenn der Spieler kein Administrator ist.

Ein Spieler, der nur auf der Positivliste steht (`allowedUsernames`), ist von der
Mod-Pruefung befreit — er ist aber **kein** Administrator, ausser er steht auch in
`admins.json`. Er darf das Menue oeffnen (er ist ausgenommen), aber keine der
Server-Aktionen ausfuehren.

### 1.4e Der vollstaendige Vergleich mit dem offiziellen Launcher

Der Quellcode des offiziellen Launchers (`NoRiskClient/norisk-launcher`, Commit `d1be601`)
wurde **Stelle fuer Stelle** durchgesehen — nicht nur die vier Stellen, die am Anfang
dieser Arbeit bekannt waren. Das Ergebnis:

**Bestaetigt (das Verhalten des Clients passt):**

| Verhalten des Launchers | Fundstelle | Passt zum Client? |
|---|---|---|
| Mod-Cache: `<Launcher-Daten>/mod_cache` | `mod_downloader.rs:16`, `mod_resolver.rs:243`, `norisk_pack_downloader.rs:13` | ja |
| Meta-Datei Fabric: `nrc_fabric_mods_<Profil>_<Version>.txt` unter `<Launcher-Daten>/runtime` | `mod_resolver.rs:747` | ja |
| JVM-Argument: `-Dfabric.addMods=@<Meta>` | `mod_resolver.rs:781` | ja |
| JVM-Argument: `-Dfabric.modsFolder=<Instanz>/mods/nrc-<Version>-fabric` | `launcher.rs:448`, `profile_state.rs:2325` | ja |
| Der Loader-Ordner ist ein **Unterordner** von `<Instanz>/mods` | `profile_state.rs:2325` | ja — `loaderHasItsOwnFolder()` erkennt das |
| Geteilte Profile: `nrc-<Version>-fabric-<UUID-Kuerzel>` | `profile_state.rs:2357` | ja — der Test deckt den Fall ab |
| Lose JARs in `<Instanz>/mods` kommen ueber `fabric.addMods` in den Loader | `installer.rs:895`, `mod_resolver.rs:706` | ja — genau daraus folgt die Player-Regel |
| `.disabled` wird vom Launcher **uebersprungen** (nur `.jar` zaehlt) | `mod_resolver.rs:719` | ja — die Umbenennung funktioniert |
| Der Launcher kopiert **fremde** Mods nach `<Instanz>/mods` (Top-Level) | `path_utils.rs:116`, `profile_state.rs:2606` | ja — der Ort, an dem der Client Spielermods erkennt |

### 1.4e-2 Der zweite Vergleich — ausschliesslich fuer **26.3**

Der Server bleibt auf **26.3**. Deshalb wurde der Launcher **noch einmal** am Quelltext
geprueft, diesmal mit der Frage: *welcher Pfad verhaelt sich bei 26.3 anders als bei
26.4?* Geprueft wurde Commit `d1be601` erneut (derselbe Stand wie oben) gegen das
Produktionspack `packs/norisk-prod.json` aus `NoRiskClient/nrc-configs`.

**Das `jvm`-Feld des Produktionspacks — geprueft, unauffaellig:**

```json
"jvm": [
  { "id": "zgc-java21", "when": { "java": ">=21 <25", "heapMb": ">=3072" },
    "args": ["-XX:+UseZGC", "-XX:+ZGenerational", "-XX:+UseStringDeduplication"] },
  { "id": "zgc-java25", "when": { "java": ">=25", "heapMb": ">=3072" },
    "args": ["-XX:+UseZGC", "-XX:+UseCompactObjectHeaders", "-XX:+UseStringDeduplication"] }
]
```

Das sind reine GC-Flags. Sie landen als JVM-Argumente, nicht als Dateien — der Client
muss darauf nicht reagieren. Zwei Schutzmechanismen des Launchers sind dabei belegt
(`pack_jvm.rs:52-74`, `:160`):

* `is_allowed_jvm_flag` lässt **nur** `-XX:`-Flags und einfache `-D` schrumpfwerte zu.
* `BLOCKED_PROPERTIES` sperrt `java.`, `javax.`, `jdk.`, `sun.`, `com.sun.`, `log4j`,
  `file.`, `user.`, **`fabric.addmods`** und **`norisk.token`**.

Das heisst: **ein Pack kann `fabric.addMods` und `norisk.token` nicht ueberschreiben.**
Das ist eine wichtige Zusage fuer den Client — die Liste der Mods des Launchers kann
nicht von aussen manipuliert werden.

**Der Pfad, der bei 26.3 wirklich zaehlt — bestaetigt:**

| Frage | Antwort des Quelltextes | Fundstelle |
|---|---|---|
| Wohin laedt der Launcher die 23 Mods? | in `<Launcher-Daten>/mod_cache/<Dateiname>` — **flach**, nicht nach Version getrennt | `norisk_pack_downloader.rs:109`, `path_utils.rs:600` |
| Wie kommt der Loader an sie? | ueber die Meta-Datei `nrc_fabric_mods_<Profil>_<Version>.txt` mit `-Dfabric.addMods=@<Datei>` | `mod_resolver.rs:747`, `:781` |
| Welchen Ordner bekommt der Loader? | `-Dfabric.modsFolder=<Instanz>/mods/nrc-26.3-fabric` (geteilt: `-<UUID-Kuerzel>`) | `launcher.rs:448`, `profile_state.rs:2325` |
| Liegt der Cache ausserhalb des Spielverzeichnisses? | **ja** — `<Daten>/mod_cache` neben `<Daten>/profiles`, nicht darin | `config.rs:43`, `profile_state.rs:3576` |
| Was passiert mit einer Spieler-Mod in `<Instanz>/mods`? | der Launcher nimmt sie per `collect_instance_root_mods` **mit** in die Meta-Liste auf | `installer.rs:895`, `mod_resolver.rs:706` |
| Wird sie trotzdem blockiert? | **ja** — die `.disabled`-Umbenennung des Clients greift, weil der Launcher nur `.jar` nimmt | `mod_resolver.rs:719-725` |

**Die entscheidende Folgerung daraus — sie bestaetigt die Besitzlogik:**

Die Meta-Datei des Launchers enthaelt **beides** in derselben Liste: die Mods aus dem
Cache (ausserhalb des Spielverzeichnisses) **und** die Mods des Spielers aus
`<Instanz>/mods` (innerhalb). Die Liste allein kann die beiden nicht unterscheiden.

Der Client unterscheidet sie ueber den **Pfad** — und das ist genau richtig:

* `ArtefactOwnership.launcherFiles()` nimmt nur Dateien auf, die **nicht** im
  Spielverzeichnis liegen (`ArtefactOwnership.java:232`, `:258`).
* Eine Spielermod in `<Instanz>/mods` bleibt damit Spielereigentum, auch wenn sie in
  der Launcher-Liste steht.
* Sie wird also **blockiert** (umbenannt), nicht nur gemeldet.

Ein neuer Regressionstest haelt genau das fest
(`ArtefactOwnershipTest.aModOfThePlayerInTheListOfTheLauncherOf26Point3StaysWithThePlayer`):
eine Metaliste, die eine Cache-Mod und eine Spielermod enthaelt — die Cache-Mod wird
LAUNCHER, die Spielermod bleibt PLAYER und darf umbenannt werden.

**Was der Launcher bei 26.3 mit fremden Mods macht — und was nicht:**

| Verhalten | Bewertung |
|---|---|
| Bei Fabric/Forge/NeoForge ruft der Launcher `clean_managed_mods` auf, **nicht** `sync_mods_to_profile` (`installer.rs:971-973`) | **wichtig:** `sync_mods_to_profile` wuerde jede Datei in `<Instanz>/mods`, die nicht zum Pack gehoert, in den Papierkorb verschieben. Bei Fabric passiert das **nicht** — der Spieler behält seine Mods im Ordner, und der Client kann sie umbenennen. |
| `clean_managed_mods` verschiebt nur Dateien, deren **SHA1** zu einem Zielmod passt, oder deren Name zu einem Zielmod ohne SHA1 passt (`mod_downloader.rs:340-354`) | eine fremde Mod wird **nicht** angefasst |
| `repair_profile_mods` loescht den **Loader-Ordner** des Profils (`repair_utils.rs:117`) — nicht `<Instanz>/mods` | der Ort, an dem der Player-JAR liegt, bleibt unberuehrt |
| `mod_cache_cleanup` verschiebt verwaiste Cache-JARs in den Papierkorb (`mod_cache_cleanup.rs:99`) | ein Argument dafuer, den Cache **nicht** zu manipulieren |
| Die Keep-Liste des Cache-Cleanups enthaelt **alle** Packs mal **alle** Loader und Versionen (`mod_cache_cleanup.rs:16-48`) | eine Mod, die fuer 26.4 gebaut wurde, bleibt im Cache — sie wird nur bei 26.3 nicht geladen |
| `custom_mods/` ist Legacy, wird aber beim Start **noch gelesen** (`profile_state.rs:2420`, `mod_resolver.rs:633`) | die Mods dort gehen mit ihrem Pfad in die Meta-Liste; sie liegen im Spielverzeichnis und gehoeren dem Spieler |
| `startupHelper.additional_paths` ist im Produktionspack **leer** (`mc_utils.rs:888`) | der Launcher kopiert damit keine Dateien in die Instanz |

**Das Ergebnis des zweiten Vergleichs: keine Widersprueche.** Die Besitzlogik des
Clients, die `.disabled`-Konvention, die Trennung von `fabric.addMods` und
`fabric.modsFolder` sowie die Administrator-Regel (`.noriskpack`) passen **unveraendert**
auch fuer 26.3.

**Neu gefunden — war vorher nicht bekannt:**

| Verhalten des Launchers | Fundstelle | Bedeutung |
|---|---|---|
| Der Launcher **verschiebt verwaiste Cache-JARs in den Papierkorb** | `mod_cache_cleanup.rs:59` | die Keep-Liste enthaelt nur die Mods der Packs und der Profile. Eine Mod, die der Spieler **von Hand** in den Cache legt, wird beim naechsten Start geloescht. Das ist ein Argument dafuer, den Cache **nicht** zu manipulieren. |
| Der Launcher **traescht** Mods aus dem Profil-Ordner, die nicht zum Pack gehoeren | `mod_downloader.rs:250` | der Client darf dort nichts umbenennen, was der Launcher als Verwaltungssache behandelt |
| Der Launcher **loescht** bei einer Reparatur den ganzen Mod-Ordner | `repair_utils.rs:117` | Argument gegen Eingriffe in den Launcher-Ordner |
| Der Import aus anderen Launchern **befuellt den Cache** | `launcher_import/resolve.rs:394` | eine importierte Mod sieht aus wie eine Mod des Launchers — der Allowlist entscheidet, nicht der Pfad |
| Die **Overrides einer `.noriskpack`** landen in `<Instanz>/mods` (Top-Level) | `norisk_packs.rs:417`, `:503` | **das ist der entscheidende Beleg fuer die Administrator-Regel**: die eigene Mod des Administrators kommt vom Launcher in genau den Ordner, in dem sonst die Mods des Spielers liegen. Nur die Allowlist kann sie unterscheiden. |
| **Sync-Pack-Mods** laufen durch dieselbe Aufloesung und stehen in der Meta-Liste | `installer.rs:695`, `mod_resolver.rs:615` | sie stehen damit in `fabric.addMods` — der Client erkennt sie als Dateien des Launchers |

**Die eine echte Luecke: Forge und NeoForge.**

Der Launcher setzt fuer Forge und NeoForge **andere** JVM-Argumente:

* Fabric: `-Dfabric.addMods=@<Meta>` und `-Dfabric.modsFolder=<Pfad>`
* Forge/NeoForge: `-Dnrc.addMods=@<Meta>` und `-Dnrc.modsFolder=<Pfad>`
  (`launcher.rs:448-450`, `installer.rs:930`)

und schreibt die Meta-Datei unter einem **anderen Namen**: `nrc_forge_mods_<Profil>_<Version>.txt`
statt `nrc_fabric_mods_...` (`mod_resolver.rs:799`).

Der Client liest **nur** `fabric.addMods` und **nur** `fabric.modsFolder`. Bei Forge wuerde er
darum die Mods des Launchers nicht erkennen.

**Warum das heute nicht ausfuehrt:** der Client ist **Fabric-only**. `fabric.mod.json`
verlangt `fabricloader >= 0.20.1` und `minecraft ~26.3`, und der Client benutzt ueberall
`FabricLoader.getInstance()`. Bei Forge startet er gar nicht erst — die Luecke ist damit
**nicht ausnutzbar**, aber sie ist auch **nicht abgesichert**.

**Was daraus folgt:** sobald der Client auch Forge oder NeoForge unterstuetzen soll, muss
er `nrc.addMods` und `nrc.modsFolder` mitlesen und beide Meta-Dateinamen kennen. Die
Stelle ist `ModsFolder.resolve()` (nur `fabric.modsFolder`) und
`ArtefactOwnership.launcherFiles()` (nur `fabric.addMods`). Beide sind **rein** und ohne
laufendes Spiel pruefbar — die Aenderung waere also klein und testbar.

**Die Ordner, die der Client kennen muss — vollstaendig:**

| Ordner | Was der Launcher damit macht | Wie der Client ihn behandelt |
|---|---|---|
| `<Launcher-Daten>/mod_cache` | der gemeinsame Cache aller Mods | Dateien daraus stehen in der Meta-Liste → Launcher |
| `<Launcher-Daten>/runtime/nrc_fabric_mods_*.txt` | die Liste fuer Fabric | die Quelle von `fabric.addMods` |
| `<Launcher-Daten>/runtime/nrc_forge_mods_*.txt` | die Liste fuer Forge | die Quelle von `nrc.addMods` |
| `<Instanz>/mods/nrc-<Version>-fabric` | der Ordner des Launchers | gehoert dem Launcher (`loaderHasItsOwnFolder`) |
| `<Instanz>/mods/nrc-<Version>-forge`, `-neoforge` | dasselbe fuer die anderen Loader | gehoert dem Launcher |
| `<Instanz>/mods` (Top-Level) | **hier** landen die Overrides der `.noriskpack` **und** die Mods, die der Spieler von Hand legt | gehoert dem **Spieler** — die Allowlist entscheidet |
| `<Instanz>/custom_mods` | Legacy-Ordner fuer lokal importierte Mods; sie gehen mit ihrem Pfad in die Meta-Liste | gehoert dem Spieler (liegt im Spielverzeichnis) |
| `<Instanz>/mods/nrc-<Version>-fabric-<Kuerzel>` | geteilte Profile | gehoert dem Launcher |

**Was der Client nicht mit dem Launcher teilt:** die lokale Blockliste des Launchers
(`blocked_mods_commands.rs`) wird **nicht** gelesen. Der Client hat seine eigene
(`blockedKeywords` in der Allowlist). Das ist Absicht: die Blockliste des Launchers ist
lokal, kann fehlen und ist bei nicht ausgewaehltem NoRisk-Pack **aus** — der Client darf
sich nicht auf sie verlassen.

### 1.4f Der Test gegen das echte Produktionspack — und was er gefunden hat

Der Quellcode des echten Produktionspacks (`NoRiskClient/nrc-configs`, Commit vom
2026-12-04) wurde geholt und der Generator **live** dagegen laufen gelassen. Das Ergebnis:

| Prüfung | Ergebnis |
|---|---|
| `generate_allowlist.py --no-download` gegen `norisk-prod` | **23 Mods** fuer 26.3/Fabric |
| Diese 23 gegen die ausgelieferte Allowlist | **keine fehlt, keine ist zu viel** |
| URL und Dateiname der 23 | **0 Abweichungen** |
| Die 3 weiteren Eintraege | `secureclientadditions` (die Mod selbst), `nrc-mini`, `nrc-standalone` — genau die erwarteten |
| Besitzer der ausgelieferten Allowlist | 25 × `launcher`, 1 × `modpack` |
| `norisk-prod` in **26.4** | 19 Mods — **4 weniger** (`appleskin`, `ferrite-core`, `shulkerboxtooltip`, `waveycapes`). **Kein Risiko:** die Allowlist nennt **mehr** Mods als das Pack liefert, und der Client meldet eine fehlende Datei nur, wenn der Eintrag **gepinnt** ist (Version oder Hash). Die 25 offiziellen Einträge sind **nicht** gepinnt — es gibt **0** davon. |
| Die Build-IDs unterscheiden sich | `sodium-WpLMZKBh.jar` (26.3) gegen `sodium-Q5eO2uNw.jar` (26.4) |

**Zwei Befunde daraus — beide sind behoben.**

#### Befund 1: eine Mod, die sich nur durch einen Bindestrich unterscheidet, wurde nicht gefunden

Das Paket nennt eine Mod nach dem Slug ihres Projekts (`wavey-capes`), die Mod selbst
kündigt in ihrer `fabric.mod.json` eine andere id an (`waveycapes` oder `wavey_capes`). Ohne
die JAR zu haben, kann der Generator diese id nicht eintragen — das Feld `modId` ist bei
**allen 14** Modrinth-Mods leer, weil die JARs beim letzten Lauf nicht erreichbar waren.

Der Vergleich stützte sich auf `id`, `name` und den Dateinamen. Der Dateiname trägt aber den
Slug, und das Abschneiden der Version hilft nicht: die Modrinth-Build-Ids wie `WpLMZKBh`
beginnen **nicht** mit einer Ziffer. Eine Mod, deren id sich nur durch Bindestrich oder
Unterstrich unterscheidet, wurde deshalb nicht gefunden — sie galt als unbekannte Mod des
Spielers, und der Spieler wurde **gemeldet**.

**Behoben:** der Vergleich ignoriert jetzt den Unterschied zwischen Bindestrich,
Unterstrich und Leerzeichen (`ArtefactRules.findEntry`). Eine fremde Mod passt weiterhin
nicht — es muss sich derselbe Name ohne Trennzeichen ergeben.

#### Befund 2: der Generator trug eine fremde Mod des Spielers in die Allowlist ein

Der Generator nimmt **jede** Mod aus `<Instanz>/mods` auf. Dort liegen aber zweierlei: die
eigene Mod des Administrators (aus der `.noriskpack`) **und** eine Mod, die der Spieler von
Hand gelegt hat. Der Pfad kann die beiden nicht unterscheiden — nur die `.noriskpack`.

Das Ergebnis im Test: eine fremde Mod (`evilclient`) landete in der Allowlist mit
`owner: "launcher"`. Eine eingetragene Mod gilt für **alle** Spieler — sie wird nie
angefasst und nie gemeldet. Dieselbe Mod wäre beim einen Spieler erlaubt und beim anderen
gesperrt, je nachdem, ob der Administrator sie in seiner Allowlist hatte.

**Behoben:** der Generator liest die `.noriskpack` (`--noriskpack`) und übernimmt aus der
Instanz nur die Mods, die dort stehen. Die anderen werden gemeldet und **nicht** eingetragen.
Ohne die Angabe bleibt das alte Verhalten.

**Nachtrag:** Mit dem Wegfall des Besitzer-Modells ist die Richtung dieses Fehlers
entschärft - ein falsch eingetragener `evilclient` wäre heute nicht mehr „nie gemeldet
und nie angefasst", sondern für alle Spieler erlaubt, bis der Administrator den Eintrag
löscht. Der Hinweis des Entwurfs sagt ihm genau das. Der Beleg über die `.noriskpack`
entscheidet nur noch über die Herkunftsangabe (`owner`), nicht mehr über eine Aktion.

> Das ist übrigens der Beleg dafür, dass die Allowlist die richtige Stelle ist: die
> `.noriskpack` des Administrators ist die einzige Quelle, die sagt, welche Mod dem
> Administrator gehört. Der Client kann das nicht wissen — er sieht nur den Ordner.

### 1.5 Die Spezifikation

`Prompt.md` ist die **einzige** Format-Spezifikation und wird von `check_prompt.py`
geprüft. In diesem Branch wurden zwei Widersprüche darin aufgelöst:

* Der Besitz des Launchers **umgeht die Prüfung nicht vollständig** mehr: nennt der
  Eintrag `version` oder `sha256` und die installierte Datei weicht ab, wird der Befund
  **gemeldet** (die Datei bleibt liegen). Fehlt eine so festgenagelte Datei des Launchers,
  steht das im Log.
* Die Regel des Checkers für die **eigenen Mods des Administrators** ist beschrieben.

### 1.6 Eine offene Entscheidung: die Hashes der 25 NoRisk-Mods

Die 25 offiziellen Mods stehen in der ausgelieferten Allowlist **ohne** `sha256` und
**ohne** `version`. Der Grund ist nicht nachlässig: der offizielle Launcher liefert sie je
nach Loader und Minecraft-Version in einer **anderen Baustufe**. Ein Hash aus dem
26.3/Fabric-Build passt bei einem Spieler mit einer anderen Version nicht — der Client
meldete dann bei **jedem** Spieler eine Abweichung, obwohl niemand etwas ausgetauscht
hat.

* **Ohne Hash** wird eine ausgetauschte Datei über den **Namen** erkannt. Falsche
  Meldungen entstehen nicht.
* **Mit Hash** wird eine ausgetauschte Datei zusätzlich über den Hash erkannt — aber nur
  für Spieler mit derselben Minecraft-Version **und** demselben Loader.

Beides ist vertretbar; die Entscheidung gehört dem Betreiber. Die Prompts empfehlen jetzt
den Auslieferungsstand (ohne Hash) und nennen die Bedingungen, unter denen sich das
Festnageln lohnt. **Der Auftrag an den SC-ModPack-Agenten holt deshalb die Hashes nur,
wenn das ModPack ausschließlich für 26.3/Fabric gedacht ist.**

---

## 2. Der Auftrag an den lokalen Agenten

**Dokument:** [`docs/PROMPT-FUER-DEN-LOKALEN-AGENTEN.md`](PROMPT-FUER-DEN-LOKALEN-AGENTEN.md)

Der Agent arbeitet **auf dem Rechner des Benutzers** und hat die echten Dateien vor sich.
Kurzfassung:

1. **Fragen** (Abschnitt 1 des Prompts): Name und Ordner des ModPacks, Pfad zum
   SC-ModPack-Repo, Pfad zur Spielinstanz, vorhandene `.noriskpack`, und ob gepusht werden
   soll (Standard: **nein**).
2. **Behauptungen B1–B10 an der Installation prüfen** — jede mit `bestätigt` /
   `widerlegt` / `nicht prüfbar` **und Beleg**. Besteht eine Behauptung nicht, wird die
   Allowlist **nicht** danach gebaut, sondern der Widerspruch gemeldet.
3. **Allowlist bauen**: erst `secureclientadditions` (`owner: "modpack"`, Release-Adresse),
   dann die 23 Mods des Produktionspacks (`owner: "launcher"`, **ohne** Version und
   **ohne** Hash), dann `nrc-mini` und `nrc-standalone` (ebenso), dann die **eigenen Mods
   des Administrators** (`owner: "launcher"`, **mit** Version und SHA-256 aus der JAR),
   dann die freigegebenen Resource Packs und Shader (`owner: "modpack"`, mit `file`),
   `agents` bleibt **leer**.
4. **`.noriskpack` prüfen, nicht bauen** — der Export steckt im offiziellen Launcher.
5. **Prüfen**: `python3 scripts/check_prompt.py secure-client --strict` → `Fehler: 0`.
6. **Bericht** mit der Tabelle aller Behauptungen, dem Diff der Allowlist, der
   Checker-Ausgabe, den nicht erreichbaren SHA-256 **mit Grund** und den offenen Fragen.

**Wichtig:** `update_modpack.py` nimmt dem Agenten die Arbeit ab (erzeugen, prüfen,
committen). Das Skript **pusht nicht** — der Benutzer entscheidet über den Push.

---

## 3. Der Auftrag an den SC-ModPack-Agenten

**Dokumente:** [`docs/PROMPT-AN-DEN-SEC-MODPACK-AGENTEN.md`](PROMPT-AN-DEN-SEC-MODPACK-AGENTEN.md)
und [`docs/sc-modpack.patch`](sc-modpack.patch) · **Issue:** #12 im SC-ModPack-Repo

Kurzfassung:

1. `git clone https://github.com/LeoGoettlinger/SC-ModPack.git`
2. **Branch anlegen** (`arena/<kürzel>-sc-modpack`), **nicht** auf `main` arbeiten.
3. `git apply <Pfad>/docs/sc-modpack.patch` — der Patch bringt `Prompt.md`, `README.md`,
   die drei Skripte, `secure-client/admins.json` und die Allowlist mit v1.1.8.
4. Prüfen: `python3 scripts/check_prompt.py secure-client --strict` → `Fehler: 0`, und
   `python3 scripts/test_generate_allowlist.py` → `Fehler: 0`.
5. Committen, Branch pushen, **Pull Request** eröffnen. **Nicht mergen** und **nicht** auf
   `main` pushen — das entscheidet der Benutzer.

**Zugriff:** Der Token dieser Sitzung darf in `LeoGoettlinger/SC-ModPack` **nicht**
schreiben (HTTP 403). Issue #12 ist trotzdem als Übergabe eröffnet. Für Patch und PR
braucht es einen Token mit Schreibrechten auf dieses Repo — oder der Benutzer wendet den
Patch selbst an.

> **Issue #12 ist an zwei Stellen überholt** und lässt sich mit diesem Token nicht
> bearbeiten (403): es nennt noch `git push origin main` (siehe oben) und seinen
> Patch-Link auf `main`. Nach dem Merge von PR #21 stimmt der Patch-Link wieder; die
> Zeile mit dem Push auf `main` muss der Benutzer von Hand ändern — oder der Agent folgt
> dem Prompt im Repo, der ist maßgeblich.

---

## 4. Der Auftrag an den Website-Agenten

**Dokument:** [`../Web-Prompt.md`](../Web-Prompt.md)

Die Seite liegt im Repository
**[Secure-Client-Additions-WEB](https://github.com/LeoGoettlinger/Secure-Client-Additions-WEB)**
im Ordner `web/`; `.github/workflows/pages.yml` veröffentlicht genau diesen Ordner. Sie
ist öffentlich unter <https://leogoettlinger.github.io/Secure-Client-Additions-WEB/>
erreichbar. **Nicht** im Java-/Gradle-Repo `Secure-Client` — dort gibt es keinen
`web/`-Ordner, und eine zweite Seite an einem zweiten Ort würde nur auseinanderlaufen.

Was die veröffentlichte Seite heute **fehlt** (geprüft am 2026-12-16):

* **keine Live-Daten** — Version, Größe und SHA-256 stehen gar nicht auf der Seite
  (das Repo ist HTML/CSS-only, ohne JavaScript),
* **kein Download-Abschnitt** und **kein SHA-256-Block** zum Nachprüfen,
* **keine Fragen und Antworten**,
* **keine Links nach außen** (Mod-Repo, ModPack-Repo, Issues, `Prompt.md`, `CHANGELOG.md`),
* und sie behauptet an zwei Stellen, der Client **lösche** Dateien — seit v1.1.6 werden
  fremde Dateien umbenannt statt gelöscht; mit dem Wegfall des Besitzer-Modells benennt
  der Client **keine** Datei mehr um und löscht **keine** — er meldet nur.

Der Agent holt Version, Dateiname, Größe und Digest **zur Laufzeit** aus der
GitHub-Releases-API und der Allowlist des ModPack-Repos, **erfindet nichts**, arbeitet auf
einem Branch (`arena/<kürzel>-secure-client-additions-web`), eröffnet einen PR und
**mergt nicht**.

**Zugriff:** Der Token dieser Sitzung darf auch in dieses Repo nicht schreiben (HTTP 403).
Für den PR braucht es einen Token mit Schreibrechten auf
`LeoGoettlinger/Secure-Client-Additions-WEB`.

---

## 5. Was je Repository noch offen ist

### Secure-Client (dieses Repo)

* Die Änderungen dieses Branches (`Prompt.md`, `Web-Prompt.md`, beide Agenten-Prompts,
  die drei Skripte, der neu erzeugte Patch, dieses Dokument) sind auf dem Branch
  `arena/26f5c33e-secure-client` committet und als **Pull Request** vorgeschlagen.
  **Nicht selbst mergen** — das entscheidet der Benutzer.
* Nach dem Merge: `docs/sc-modpack.patch` ist neu; der SC-ModPack-Agent muss ihn neu
  anwenden (der alte Patch ist überholt).

### SC-ModPack

* Der Patch aus diesem Branch ist **bereit** (er ist gegen einen frischen Klon von
  `main` geprüft: `git apply --check` sauber, Checker `Fehler: 0`, Tests `Fehler: 0`).
* Die Aenderung ist auch **lokal** fertig: der Arbeitsbaum `/tmp/scmp` auf dem Branch
  `arena/26f5c33e-launcher-allowlist`, Commits `ec53abb` (Allowlist entscheidet den
  Besitzer), `c65be34` (Seite „Modpack“ in der `Prompt.md`), `e4f4bdb` (der Entwurf der
  Allowlist richtig beschrieben), `fc61f3f` (der Client laedt die Mods des Launchers
  nicht), `ecd24e0` (dasselbe in der README) und `28f2ae3` (der Generator liest nicht unter
  `files/mods/`), auf Basis von `eb87234` = `main`.
* Offen: branch pushen, PR eröffnen, nicht mergen. **Der Push scheitert an den Rechten,
  nicht am Inhalt.** Die App-Installation dieser Sitzung hat auf dem SC-ModPack-Repo nur
  Leserechte: `git push` gibt `403 Permission to … denied`, und die Schreib-Endpunkte der
  Git-Data-API (`POST /git/blobs`, `POST /git/refs`) antworten mit
  `403 Resource not accessible by integration`. Auf dem **Secure-Client**-Repo darf
  dieselbe App schreiben — dort liegt deshalb auch nur dieser Branch.

### Secure-Client-Additions-WEB

* Der Stand ist **lokal** fertig: Arbeitsbaum `/tmp/scweb`, Branch
  `arena/26f5c33e-web`, Commit `35e753d` („Allowlist-Regel praezise beschreiben und die
  Absicherung haerten“). Der Patch liegt als `docs/secure-client-additions-web-launcher.patch`
  in diesem Repo.
* Offen: die Seite nach dem Web-Prompt neu bauen (Live-Daten, Download-Abschnitt, FAQ,
  Links, Lösch-Wording raus), PR eröffnen, nicht mergen. Auch hier fehlen dem Token
  dieser Sitzung die Schreibrechte — derselbe 403 wie beim SC-ModPack.

---

## 6. Was **überholt** ist — nicht mehr ausführen

| Alt | Warum es nicht mehr gilt |
|---|---|
| `docs/ANFANG-AN-DEN-ZWEITEN-AGENTEN.md` | **Abgeschlossenes Protokoll.** Es beschreibt den alten Fehler „die Version in der Allowlist löscht die Mods". Der Fehler ist behoben (seit v1.1.6 wurde **gesperrt** statt gelöscht; mit dem Wegfall des Besitzer-Modells meldet der Client nur noch, ohne Datei zu verändern), die Version kommt aus dem `fabric.mod.json`. Das Dokument bleibt als Protokoll stehen — es ist **keine** Aufgabe. |
| `docs/secure-client-additions-web.patch` | **PR #9 der Website**, bereits gemergt (Stand `a9dd6dd`). Ein erneutes Anwenden schlägt fehl; die Rückrichtung (`git apply --reverse --check`) gelingt. Nicht als frischer Patch weitergeben. |
| „der Client **löscht** die Mod" | Seit v1.1.6: sperren statt löschen (umbenennen in `.disabled`). Inzwischen gilt: der Client **ändert keine Datei** — er meldet Verstösse nur. Erscheint ein Löschen- oder Sperren-Satz noch in einem Prompt oder auf der Website, ist er veraltet. |
| „ein Generator-Lauf entfernt die 23 Produktionsmods" | Falsch, war aber bis eben true: der Lauf gegen eine Instanz hat sie tatsächlich entfernt. Behoben in diesem Branch. |
| `git push origin main` (SC-ModPack) | Widersprach sich selbst mit Abschnitt 13 desselben Prompts. Richtig: **Branch → Commit → PR**, das Mergen entscheidet der Benutzer. Die Zeile steht auch noch in **Issue #12** — das kann dieser Token nicht ändern (403). |
| „der Besitz des Launchers umgeht die Prüfung vollständig" | **Überholt — das Besitzer-Modell ist gefallen.** Vorher stimmte es für jede Mod im Mod-Cache des Launchers: sie wurde weder gesperrt noch gemeldet und stand nie im Report an den Server. Jetzt entscheidet allein **die Allowlist**: jede Datei wird gegen ihren Eintrag geprüft (Name, Version, SHA-256), egal wo sie liegt und wer sie hingelegt hat. Das `owner`-Feld dokumentiert nur die Herkunft und wird von der Prüfung nicht gelesen (siehe Abschnitt 1.4c). |
| Issue #11 im SC-ModPack-Repo | Versehentlich beim Testen angelegt. Der Token darf es weder schließen noch kommentieren — der Benutzer muss es von Hand tun. |

---

## 6a. Müssen die Prompts noch einmal übergeben werden?

**Nein.** Alle vier Prompts liegen im Repo, sind auf diesem Stand und widersprechen sich
nicht mehr:

| Prompt | Für wen | Stand |
|---|---|---|
| `Prompt.md` | die **Spezifikation** — Format der Allowlist, Regeln | aktuell, geprüft durch `check_prompt.py` |
| `docs/PROMPT-FUER-DEN-LOKALEN-AGENTEN.md` | der Agent auf dem Rechner des Benutzers | aktuell, kennt die `.noriskpack` als einzige Unterscheidung |
| `docs/PROMPT-AN-DEN-SEC-MODPACK-AGENTEN.md` | der Agent am SC-ModPack-Repo | aktuell, nennt `--noriskpack` |
| `Web-Prompt.md` | der Agent an der Website | aktuell — beschreibt die Mod für Menschen, nicht die Technik |

**Was sich geändert hat** und beim nächsten Mal wichtig ist: der SC-ModPack-Agent muss die
`.noriskpack` **nennen** (`--noriskpack`), sonst steht in der Allowlist die falsche
Herkunft (`owner: "player"`) und der Hinweis zur Prüfung fehlt. Der lokale Agent muss sie
**prüfen** — sie ist die einzige Quelle, die belegt, welche Mod die eigene Mod des
Administrators ist.

### 7. Was der Benutzer noch liefern kann

Die Prüfungen, die **nur auf dem Rechner mit dem offiziellen Launcher** laufen können, sind
die entscheidenden — sie ersetzen den Abgleich mit einer Liste aus dem Internet durch den
Abgleich mit dem, was **wirklich läuft**. Zwei Dinge genügen:

**1. Die Ausgabe des neuen Werkzeugs.** Auf dem Rechner mit dem Launcher:

```bash
python3 scripts/check_launcher.py "<Instanz>" \
    --allowlist secure-client/allowlist.json \
    --loader-mods "<Pfad aus fabric.modsFolder>"
```

Steht der Pfad aus `fabric.modsFolder` nicht fest, reicht erstmal der Aufruf **ohne**
`--loader-mods` — das Skript findet die Listendatei des Launchers dann selbst. Die Ausgabe
beantwortet die Frage direkt: *läuft bei mir eine Mod, die nicht in der Allowlist steht?*
Fehler: 0 ⇒ ja, alles ist abgedeckt.

**2. Die Mod-Liste aus dem Launcher.** Der Tab, in dem der offizielle Launcher seine Mods
zeigt — als Text (Mod-ID, Version) oder als Screenshot. Damit lässt sich die Liste der 23
Produktionsmods gegen das prüfen, was **dieser** Launcher tatsächlich installiert. Das ist
die einzige Stelle, an der eine Abweichung von den 23 auftauchen kann: die Packs
`verity-nexus`, `verity-minigame`, `twitch-integration` und `nrc-nightly-cleanup` enthalten
zusätzliche Mods (`entityculling`, `moreculling`), und für **andere** Minecraft-Versionen
gibt es andere Baustufen.

**3. Der Mod-Installer — der wichtigste Einzelfall.** Die Allowlist steht und fällt mit
der Frage: *was passiert, wenn der Spieler über den Mod-Installer eine Mod hinzufügt?*
Der Quellcode des offiziellen Launchers sagt es eindeutig: der Mod-Installer legt die Mod
in den **flachen** `<Instanz>/mods`-Ordner, der Launcher gibt sie über `fabric.addMods` an
den Loader, und seine eigene Blockliste greift dafür **nie**. Die Mod wird wie jede andere
geprüft: steht sie nicht in der Allowlist, meldet der Client sie als Verstoss (die Datei
bleibt liegen — umbenannt oder gelöscht wird nichts mehr), und der Server wirft den Spieler
hinaus.

Der Nachweis dafür braucht **einen echten Start**: eine Mod über den Mod-Installer
installieren, belegen, dass sie in der Listendatei des Launchers steht, das Spiel starten
und im Warnbildschirm sehen, dass sie als Verstoss gemeldet wird; nach dem Entfernen der
Datei bestätigt **„Erneut prüfen"** den sauberen Stand. Das Skript `check_launcher.py`
erkennt zusätzlich von einer älteren Client-Version umbenannte Dateien selbst (`GESPERRT`,
kein Fehler — sie werden nicht geladen).

Was **nicht** nötig ist: die `.noriskpack` selbst (sie wird im Launcher exportiert), die
Allowlist (die steht im Repo) oder ein vollständiger Allowlist-Abdruck.

---

## 8. Prüfprotokoll dieses Branches

### 8a. Der Stand vom 23. Dezember 2026 (Release **v1.1.9**, PR #24 und PR #25)

| Prüfung | Ergebnis |
|---|---|
| Lokaler Java-Lauf (`scripts/run_local_tests.sh`) | **340 Tests, 0 Fehler**. Der Lauf übersetzt jetzt auch den Server, die Befehle und den Einstiegspunkt des Mods — genau die Lücke, durch die der Fehler beim Bauen gekommen war |
| Negativprobe | Das Weglassen des Dateinamens bricht den Lauf jetzt mit `exit=1` ab, statt still zu scheitern |
| **CI: Build** (`51425042822`) | **gruen** — das JAR wird gebaut, **345 Tests, 0 Fehler** |
| **CI: Runtime test** (`51425042689`) | **gruen** — alle **zehn** Jobs, darunter der Server-Lauf |
| **Release `v1.1.9`** (`51437896967`) | **gruen** — das JAR `secure-client-additions-1.1.9.jar` (246765 Byte) mit dem SHA-256 `53c918adeda3d2e77be8ccad8d86bc78f889fabbeecbe44f440aa69269dbe731` ist veröffentlicht |
| SC-ModPack-Patch | Der Patch umfasst **acht** Dateien (vorher sieben): zusätzlich stellt er `secure-client/allowlist.json` auf v1.1.9 um. Die sieben Skript- und Prompt-Dateien sind byteweise gleich, die Allowlist unterscheidet sich in genau den vier Zeilen des Eintrags von `secureclientadditions` |
| Admin-Vorschau | 854×480 und 320×240, keine Überläufe; der Selbsttest der Prüfung findet einen eingebauten Überlauf |
| SC-ModPack | Der Patch (`docs/sc-modpack.patch`, sieben Dateien, 1292 Zeilen) lässt sich sauber auf einen frischen Klon anwenden; `check_prompt.py --strict`, `test_check_launcher.py` und `test_generate_allowlist.py` melden dort je `Fehler: 0` |
| Schreiben in das SC-ModPack | **blockiert.** `PATCH` und `POST` auf Issue #15 und `git push` auf einen Zweig dort antworten mit HTTP 403 (`Resource not accessible by integration` bzw. `Permission denied`). Die App hat dort nur Leserechte. Der fertige Issue-Text liegt in `docs/AUFTRAG-AN-DEN-SC-MODPACK-AGENTEN-ISSUE.md`, der Patch in `docs/sc-modpack.patch` |

### 8a-2. Das SC-ModPack ist nachgezogen (vom 24. Dezember 2026)

Der Agent des SC-ModPack hat den Patch **selbst angewendet und gemergt** -
**PR #17** (`8bd5a5e`, Merge `4cce249`). Das Repo steht damit auf dem Stand
von v1.1.9:

| Pruefung | Ergebnis |
|---|---|
| Die sieben Skript- und Prompt-Dateien im SC-ModPack gegen dieses Repo | **byteweise gleich** |
| `secure-client/allowlist.json` gegen `src/test/resources/sc-modpack/allowlist.json` | **byteweise gleich** |
| Der Eintrag von `secureclientadditions` | Version **1.1.9**, SHA-256 `53c918adeda3d2e77be8ccad8d86bc78f889fabbeecbe44f440aa69269dbe731`, URL und `target` auf v1.1.9 |
| `check_prompt.py secure-client --strict` im SC-ModPack | `Fehler: 0` |
| `test_check_launcher.py` im SC-ModPack | `Fehler: 0` |
| `test_generate_allowlist.py` im SC-ModPack | `Fehler: 0` |
| Offene PRs im SC-ModPack | keine |

**Was noch offen ist:** Issue #15 dort steht im Text noch auf v1.1.8, obwohl die
Arbeit erledigt ist. Das Issue zu schliessen oder umzuschreiben ist nicht
moeglich - die App hat dort nur Leserechte. Es ist damit **nur der Text**
veraltet, nicht der Stand des Repos.

### 8b. Der Stand vom früheren Branch (`a617f04`, PR #21)

| Prüfung | Ergebnis |
|---|---|
| `python3 scripts/check_prompt.py` (Secure-Client) | `Fehler: 0` |
| `python3 scripts/test_generate_allowlist.py` | `Fehler: 0` (inklusive der neuen Tests) |
| `python3 scripts/test_check_launcher.py` | `Fehler: 0` (Herkunft, Hash-Abweichung, fehlender Eintrag, Listendatei, **Mod-Installer**, **Mod-Cache**, umbenannte Mod) |
| JUnit-Tests der Mod (`ModPackCompareTest`, `AllowlistWriterTest`, `ArtefactRulesTest`, …) | **12 + 6 neue Tests**, alle gruen (CI: "Test the rules of the mod") |
| **CI auf diesem Branch** (`a617f04`, PR #21) | **Build: success** (Schritt "Build mod" - die Mod **kompiliert** -, "Check the prompt against the mod pack", "Test the allow list generator", "Test the launcher check", "Test the rules of the mod"), **Runtime test: success** - alle vier Laeufe (Push und PR) gruen |
| `git apply --check docs/sc-modpack.patch` gegen einen frischen Klon von SC-ModPack `main` (`eb87234`) | sauber |
| Checker im gepatchten SC-ModPack: `check_prompt.py secure-client --strict` | `Fehler: 0` |
| Tests im gepatchten SC-ModPack: `test_generate_allowlist.py` und `test_check_launcher.py` | `Fehler: 0` |
| `update_modpack.py` gegen eine synthetische Instanz (eine eigene Mod), ausgehend vom **ungepatchten** SC-ModPack `main` | Allowlist mit **27** Einträgen (25 offizielle + die Mod selbst + die eigene Mod), alle offiziellen mit `owner: "launcher"`, die eigene Mod mit Hash und **ohne** Adresse, Checker `Fehler: 0`, Commit ohne Push |
| Generator im Pack-Modus gegen den frischen Klon | Allowlist **identisch** mit `src/test/resources/sc-modpack/allowlist.json` (alle 26 IDs und Felder) |
| `norisk-prod` aus `NoRiskClient/nrc-configs` gegen die Allowlist | fuer **MC 26.3 / Fabric** genau die **23** Mods der Allowlist; `nrc-mixin-bootstrap` und `optifine` haben keine Kompatibilitaet fuer 26.3 |
| **Live-Lauf des Generators gegen das echte `norisk-prod`** | **23 Mods**, keine fehlt, keine ist zu viel, **0 Abweichungen** bei URL und Dateiname (siehe 1.4f) |
| Generator gegen eine synthetische Instanz **mit** `.noriskpack` | 24 Eintraege: die 23 Pack-Mods, die Mod selbst, die Admin-Mod — **die fremde Mod des Spielers ist nicht drin** |
| Generator gegen dieselbe Instanz **ohne** `.noriskpack` | 25 Eintraege — die fremde Mod des Spielers **ist** drin. Genau der Fehler, den 1.4f beschreibt. |
| **JUnit-Tests der Mod** | **163 Tests**, alle gruen (CI: „Test the rules of the mod") |
| **Runtime-Test** | startet einen **echten Minecraft-Client** mit der Mod und prueft, dass sie initialisiert — gruen |
| Website | Seiten-Workflow des Web-Repos: die letzten acht Läufe erfolgreich; die Seite ist öffentlich erreichbar; die Live-Werte wurden gegen die Allowlist abgeglichen |
