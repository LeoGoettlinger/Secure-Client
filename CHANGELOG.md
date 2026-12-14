# Changelog

Die Aenderungen an der Mod. Der Stand des ModPack-Repos steht in
[SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack); die vollstaendige
Spezifikation des Konfigurationsformats in [Prompt.md](Prompt.md).

## v1.1.4

Dieses Release ist das erste, das den ganzen Sicherheitsstand aus dem Repo enthaelt. Das
veroeffentlichte v1.1.3 war aelter als die Pruefungen, die inzwischen im Repo lagen - dort
gab es noch keine Injection-Pruefung, kein Aufraeumen nach dem Beenden und keine
Behandlung von gesperrten Dateien.

### Behoben

* **Die Mod hat ihren eigenen Ordner nicht erkannt.** Der offizielle NoRisk-Launcher gibt
  dem Loader mit `-Dfabric.modsFolder` einen eigenen Ordner fuer die Mods des Profils - der
  liegt nicht in `<Spielverzeichnis>/mods`. Die Mod hat aber immer gegen
  `<Spielverzeichnis>/mods` geprueft. Bei einem NoRisk-Profil hat sie damit:
  * einen Hack Client im Ordner des Launchers nicht gesehen, weil sie dort nicht gesucht hat,
  * sich beim Selbst-Update selbst ausgesperrt: sie darf sich nur ersetzen, wenn ihre eigene
    Datei in dem Ordner liegt, aus dem der Loader seine Mods liest - und der war fuer sie
    immer der falsche. Sie haette sich also nie aktualisiert.
  Jetzt wird der Ordner benutzt, aus dem der Loader seine Mods wirklich liest. Der Ordner
  steht auch einmal im Log, damit man sehen kann, was geprueft wurde.
* **Nur die ausgewaehlten Resource Packs wurden geprueft.** Ein Pack, das nur im Ordner lag
  und nicht ausgewaehlt war, wurde nicht geprueft - es konnte aber jederzeit eingeschaltet
  werden. Jetzt wird jede installierte Datei im Ordner geprueft, auch die nicht ausgewaehlte.
  Eine leere Allowlist bedeutet weiterhin: diese Art von Datei wird gar nicht geprueft.
* **Eine gesperrte Datei blieb liegen.** Auf Windows laesst sich eine geladene JAR waehrend
  des Spiels nicht loeschen. Die Datei wurde dann als "geprueft" gemeldet, aber sie war noch
  da - der Hack Client lief in derselben Sitzung weiter. Jetzt wird sie nach dem Beenden des
  Spiels geloescht, das Spiel startet danach neu.
* **Fremde Dateien koennten mitgeloescht werden.** Ein Mod, das Minecraft, Fabric,
  MixinExtras, Java oder dem Launcher gehoert, wird nicht angefasst. Fuer solche Dateien
  wird jetzt der wahre Ort der Mod bestimmt, statt sie ueber den Dateinamen zu erraten.
* **Die Mods wurden am falschen Ort wiederhergestellt.** Eine erlaubte Datei wurde nach
  `<Spielverzeichnis>/mods` gelegt. Der Loader laesst sie dort aber nicht laden, wenn er
  einen anderen Ordner bekommen hat. Jetzt wird sie in denselben Ordner gelegt, aus dem der
  Loader seine Mods liest.

### Neu

* **Injectionen werden erkannt.** Die Mod sieht sich den Start der JVM an: einen
  `-javaagent`, einen fremden Class-Loader, einen Boot-Class-Path, veraenderte Module, einen
  veraenderten Log und auffaellige Umgebungsvariablen. Wird so etwas gefunden, wird das Spiel
  **beendet** und ein Bildschirm gezeigt, der nicht weggeklickt werden kann. Die fremde Datei
  wird **nicht** geloescht: sie gehoert dem Spieler, nicht dem Projekt. Steht sie in der
  Allowlist des ModPack-Repos, ist sie erlaubt.
* **Der Attach-Mechanismus wird gesperrt.** Ueber die Datei `/tmp/.java_pid<pid>` konnte ein
  Programm von aussen an das laufende Spiel andocken (etwa mit `jcmd`). Der Weg wird jetzt
  gesperrt, solange das Spiel laeuft.
* **Resource Packs und Shader werden ueber den Dateinamen geprueft.** Bei Mods entscheidet
  die Mod-ID, bei Packs und Shadern der Dateiname (`Complementary.zip`). Fuer Shader wird
  jede gewoehnliche Shader-Datei geprueft; eine leere Liste bedeutet: Shader werden gar nicht
  geprueft.
* Der Ordner mit den Mods steht als eine Zeile im Log: `The mods of the game are in ...`

## v1.1.3

### Behoben

* **Eine Datei ohne SHA-256 wurde ungeprueft installiert.** Der Client hat die Allowlist
  geprueft, aber nur, wenn ein Hash daselbst stand. Ein Eintrag ohne Hash wurde geladen und
  ohne Pruefung in das Spiel gelegt - ein fremder Server koennte damit beliebige Dateien
  einschleusen. Jetzt wird eine Datei nur noch geladen, wenn die Allowlist ihren SHA-256
  nennt. Das gilt fuer die Mods, die Resource Packs, die Shader und die Mod selbst.
* **Der Generator hat eine alte Version uebernommen.** Stand in der Allowlist schon ein
  Eintrag fuer die Mod selbst, uebernahm der Generator ihn unveraendert - inklusive
  Version und Hash. Die Allowlist zeigte damit eine alte Version, auch wenn ein neues
  Release vorlag. Jetzt fragt der Generator immer das juengste Release ab.
* **Der Generator hat den Dateinamen nicht angepasst.** Der Name der Datei im Spiel folgte
  nicht der Version. Die neue Version waere unter dem Namen der alten gelandet - als zweite
  Kopie im mods-Ordner. Der Name folgt jetzt der Version.
* **Der Generator hat nicht gesagt, wenn eine JAR fehlt.** Ein Eintrag ohne Hash ist
  wirkungslos - die Datei wird nicht geladen. Das wird jetzt deutlich gesagt.

### Werkzeuge

* Der Helper bricht ab, wenn das Repo auf einem losen HEAD steht. Ein Commit waere danach
  nicht auffindbar und nicht zu pushen.
* Der Helper committet nur noch die Dateien, die er selbst geschrieben hat. Vorher hat er
  alles gestaged - auch fremde Aenderungen im Arbeitsverzeichnis.

## v1.1.2

### Behoben

* **Die Mod konnte sich selbst loeschen.** Seit die Allowlist des ModPack-Repos die Mod
  selbst nennt (damit sich der Client aus dem Repo aktualisieren kann), wurde die
  installierte JAR mit dem Hash und der Version aus der Allowlist verglichen. Auf einem
  Client mit einer aelteren Version passt der Hash nicht - die Mod haette ihre eigene
  JAR entfernt und das Spiel ohne die Mod neu gestartet. Die Artefakt-Pruefung erkennt
  die Mod jetzt selbst und laesst sie immer zu. Den Hash prueft das Selbst-Update, und
  zwar bevor etwas installiert wird.
* Die Mod wird nicht mehr unter `files/` abgelegt - das Spiel startet nicht mit zwei
  Kopien derselben Mod.

## v1.1.1

### Behoben

* **Eine Version mit Leerzeichen galt als andere Version.** Der Client verglich die
  laufende Version unbeschritten mit der Version aus der Allowlist. Eine Version wie
  `"1.1.1 "` haette deshalb bei jedem Start ein Update gestartet, das nichts geaendert
  hat.
* **Eine liegengebliebene Datei im `mods`-Ordner.** Blaet der Schreibvorgang fehl, blieb
  die temporaere Datei liegen - beim naechsten Start waere sie als Mod gelesen worden.

## v1.1.0

### Neu

* **Ein Skript baut den SC-ModPack.** `scripts/update_modpack.py` erzeugt die Allowlist aus
  einer Spielinstanz, legt die Artefakte unter `secure-client/files/` ab, uebernimmt
  `Prompt.md` und die Skripte aus dem Mod-Repo, prueft das Ergebnis und committet die
  Aenderung. **Gepusht wird nicht** - das bleibt eine eigene Entscheidung. Aufruf:

  ```bash
  python3 scripts/update_modpack.py /pfad/zu/minecraft/instance /pfad/zu/SC-ModPack
  ```

  Mit `--dry-run` wird nichts geschrieben, mit `--message` eine eigene Commit-Nachricht.
  Die Dateien `allowed-usernames.json`, `bans.json`, `disabled-norisk-functions.json` und
  `forced-configs/` fasst das Skript nicht an - die gehoeren dem Betreiber, nicht dem Build.

* **Die Mod aktualisiert sich selbst.** Named die Allowlist des ModPack-Repos die Mod selbst
  mit einer anderen Version, holt der Client die neue Datei von der Adresse aus der Allowlist,
  prueft sie gegen den SHA-256 und ersetzt die laufende JAR. Danach startet das Spiel neu.
  Die Version aus der Allowlist gewinnt immer - der Administrator entscheidet, welche Version
  die Spieler bekommen.
  Aktualisiert wird nur eine Mod, die im `mods`-Ordner des Spiels liegt; eine Mod aus einer
  Entwicklungsumgebung wird nie angefasst. Die erste Installation bleibt eine Handarbeit,
  weil ein Client ohne die Mod das ModPack nicht lesen kann.
* `ScResetter.fetch()` und `ScResetter.hash()` sind jetzt auch fuer das Selbst-Update
  benutzbar.

## v1.0.0

Die erste Fassung. Die Mod laeuft auf Client und Server und ist **eine** Mod, keine
Plugin - sie hat auf beiden Seiten eine eigene Rolle.

### Client

* Prueft die installierten Mods, Resource Packs, Shader und Java-Agents gegen die
  Allowlist des ModPack-Repos - nach Name, SHA-256 und Version, falls die Allowlist
  eines davon nennt.
* Entfernt alles, was nicht erlaubt ist, und startet das Spiel neu.
* Laedt erlaubte Mods ueber ihre Adresse in einen Cache
  (`<Spielverzeichnis>/secure-client-additions/cache/mod_cache/`) und legt sie von dort
  in den `mods`-Ordner - so wie der offizielle NoRisk Launcher mit seinem `mod_cache`.
* Schreibt die erzwungenen Config-Dateien aus `forced-configs/` und stellt die erlaubten
  Dateien aus `files/` wieder her.
* Zeigt den "Server Spielen"-Knopf im Hauptmenue.

### Server

* Erkennt die Mod beim Beitreten ueber das `hello`-Paket und entfernt Spieler, die sie
  nicht installiert haben, nach `kickTimeoutSeconds`.
* Schaltet die in `disabled-norisk-functions.json` genannten NoRisk-Module ab - mit dem
  Payload der offiziellen [NoRisk Server API](https://docs.norisk.gg). Das ist der einzige
  serverseitig gesteuerte Teil; der Client haelt keine eigene Liste.
* Hat zwei Befehle: `/sc close [Spieler]` und `/sc info [Spieler]`.

### Konfiguration

* Die Mod liest ihre Konfiguration zur Laufzeit aus
  `SC-ModPack/main/secure-client/`. Der Server hat keine eigene Konfigurationsdatei und
  liest dieselben Dateien wie der Client.
* Die Basis-URL ist ueberschreibbar per System-Property
  `secureclientadditions.repoBaseUrl`, per Umgebungsvariable
  `SECURECLIENTADDITIONS_REPO_BASE_URL` oder per Datei
  `<gameDir>/secure-client-additions/repo-url.txt`.
* Benutzernamen aus `allowed-usernames.json` sind von allen Pruefungen und Blockaden
  ausgenommen.

### Noch offen

* Die 25 Mods des offiziellen Packs `norisk-prod` tragen ihre Adresse, aber noch keinen
  `sha256` und keine `version`. Grund: beim Erzeugen der Allowlist waren die
  Artifact-Hosts (`maven.norisk.gg`, `api.modrinth.com`) nicht erreichbar.
  * **Ohne `sha256`** prueft der Client nur ID und Name einer Mod, nicht deren Inhalt.
  * **Ohne `version`** vergleicht er die Version nicht.

  Beides laesst sich auf einem Rechner mit Netz nachholen:

  ```bash
  python3 scripts/generate_allowlist.py
  ```

  Der Generator traegt die SHA-256 und die Version aus dem `fabric.mod.json` der JAR ein
  und markiert letztere mit `"versionFromJar": true`. Der Checker verlangt diesen Vermerk
  fuer jede gesetzte Version - eine Build-ID des offiziellen Launchers (`bAZQdGpg`,
  `26.4.4986007-working+fabric.26.3`) gehoert **nicht** in das Feld `version`, weil der
  Client sie mit der installierten Mod vergleichen und die Mod sonst loeschen wuerde.
