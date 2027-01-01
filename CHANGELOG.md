# Changelog

Die Aenderungen an der Mod. Der Stand des ModPack-Repos steht in
[SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack); die vollstaendige
Spezifikation des Konfigurationsformats in [Prompt.md](Prompt.md).

## Unreleased

## v1.2.4

### Geaendert

* **Der In-Game-Generator nagelt eine aktualisierte Mod neu fest.** Bisher uebernahm
  der Entwurf jeden Eintrag der Allowlist unveraendert - eine Mod, die der Administrator
  in seiner Instanz aktualisiert hatte, stand im Entwurf weiter mit dem alten Pin, und
  der neue SHA-256 musste von Hand in die Allowlist. Jetzt wird der Eintrag einer Mod,
  die in der Instanz liegt, aus ihrer Datei neu gebaut (SHA-256, Version, Dateiname),
  an derselben Stelle und mit demselben `optional`-Marker. Unveraendert bleiben
  Eintraege fuer Mods, die nicht in der Instanz liegen, Dateien, die sich nicht
  geaendert haben, der Eintrag der Mod selbst - und eine Adresse des offiziellen
  Packs, die nie durch den Hash einer Instanz ersetzt wird.

## v1.2.3

### Behoben

* **Der Dateivergleich erkennt Versionen mit `+`-Anhang.** Die Datei von Fabric Language
  Kotlin heisst bei den Spielern `...-1.14.4+kotlin.2.5.0.jar` - der Anhang hinter dem
  Plus enthaelt Buchstaben und wurde nicht als Version erkannt. Der Client liess die Mod
  als Teil der Installation ohnehin durch, der Server meldete sie aber bei jedem Report
  (etwa alle 30 Sekunden) als "nicht die erlaubte Datei der Allowlist". Die strenge
  Server-Regel bleibt: sie prueft weiterhin jede gemeldete Datei gegen ihren Eintrag -
  sie erkennt jetzt nur die Datei.

## v1.2.2

### Behoben

* **Ein Namens-Eintrag fuer Agenten erlaubt nur die Option, keine Datei.** Der Eintrag
  `log4j` (nur Name, ohne SHA-256) liess bisher auch eine Agent-Datei gleichen Stammes
  durch (`log4j.jar` zu `log4j`). Er gilt jetzt nur fuer die Angabe ohne Datei; eine
  Agent-Datei muss mit vollem Namen eingetragen sein. Dazu ist in `Prompt.md` der Satz
  korrigiert, Agenten ausserhalb des Spielverzeichnisses wuerden nicht gemeldet - sie
  werden gemeldet, wie bisher auch (der Runtime-Test prueft genau das).

## v1.2.1

### Geaendert

* **`owner` ist ganz aus dem Format entfernt.** Ein Eintrag kennt keine Herkunft
  mehr: ob eine Datei aus dem Mod-Cache des Launchers kommt, der Spieler sie
  hingelegt hat oder sie aus dem ModPack stammt, steht nicht in der Allowlist und
  entscheidet nichts. Die Generatoren schreiben kein `owner` mehr; ein altes Feld
  in einer bestehenden Allowlist wird beim Einlesen ignoriert und beim Schreiben
  gestrichen. Damit entfallen auch der Besitzer-Nachweis ueber die `.noriskpack`:
  der Entwurf und das Skript nageln **jede** Mod der Instanz mit SHA-256 und
  Version fest - die Mods des offiziellen Packs bekommen ihre Adresse aus dem
  Pack, wie bisher.

### Behoben

* **Die Konfigurationsoption `log4j` ist erlaubbar.** Der offizielle Launcher startet
  das Spiel mit `-Dlog4j2.configurationFile=...` - eine Option ohne Datei. Ihr
  `agents`-Eintrag nennt nur den Namen (`log4j`); der Entwurf erzeugt ihn jetzt
  selbst, statt die Option als "nicht eingetragen" zu melden.
* **Shader sind nur ZIP-Dateien.** Die Einstellungsdateien von Iris
  (`<pack>.zip.txt`) im `shaderpacks`-Ordner werden nicht mehr als Shader geprueft -
  ihr Inhalt aendert sich mit jeder Einstellung, ein Hash wuerde nie stabil bleiben.
* **Der Dateivergleich kennt gemischte Build-Angaben.** `sodium-mc26.3-0.9.4-fabric.jar`
  und `sodium-WpLMZKBh.jar` (Version oder mc-Version statt Build-ID) sind dieselbe
  Datei; ein Name ohne jede Build-Angabe bleibt eine andere Datei. Damit passen auch
  die Modrinth-Dateinamen aus dem Mods-Ordner zu den Eintraegen des offiziellen Packs.

## v1.2.0

Das Besitzer-Modell ist gefallen. Der Client **prueft nur noch** - er laedt keine
Datei herunter (ausser sich selbst beim Selbst-Update), benennt nichts um, sperrt
nichts und schreibt keine erzwungenen Config-Dateien mehr.

### Geaendert

* **Jede Datei wird gleich geprueft.** Ob eine Mod, ein Resource Pack, ein Shader
  oder eine Injection erlaubt ist, entscheidet allein die Allowlist - nach Name,
  `version` und `sha256`. Wo eine Datei liegt (auch im Mod-Cache des Launchers) und
  wer sie hingelegt hat, ist nur noch eine Information fuer die Ausgabe.
* **`owner` ist reine Herkunftsdokumentation.** Das Feld bleibt im Format
  (`modpack`, `launcher`, `player`), die Pruefung liest es nicht mehr. Dadurch
  entfallen die Aktionen pro Besitzer (Nachladen, Sperren, Wiederherstellen) - und
  mit ihnen `ScResetter`, die Dateisperre, das Config-Schreiben und der Reset.
* **Verstoesse meldet der Client dem Spieler.** Beim Start erscheint ein
  schliessbarer Warnbildschirm mit jedem Problem und der Loesung. Beitreten geht erst,
  wenn alles passt; der Beitritts-Bildschirm hat den Knopf **"Erneut pruefen"**,
  der nach einer Aenderung des Spielers von selbst nachprueft.
* **Der Server setzt die Allowlist durch.** Sein Audit entscheidet jetzt ueber jede
  gemeldete Datei - auch ueber Dateien im Cache des Launchers, die die Allowlist
  nicht nennt - und entfernt den Spieler (`kickOnNotAllowedMod`). Das Report-
  Protokoll ist auf Version 3: Status `checks-ok`/`checks-violated`, kein Besitzer
  mehr im Report.
* **Neues Feld `optional`.** Ein Eintrag mit `"optional": true` darf fehlen; ist die
  Datei da, muss sie zum Eintrag passen. Damit koennen die Alternativen eines Packs
  (`nrc-mini`, `nrc-standalone`) in einer Allowlist stehen, ohne sie jedem Spieler
  vorzuschreiben.
* **Der Entwurf im Admin-Menue** pinnt jede noch nicht gelistete Mod aus der Instanz
  fest - als fertigen Eintrag mit Hinweis, was der Administrator zu pruefen hat.
  Ob eine Mod zum offiziellen Pack gehoert, entscheidet der Pack selbst (Datei,
  ID oder Name), nicht mehr der Ordner, aus dem die Datei kommt.
* **`restoreMissingFiles` und `forcedConfigFiles` werden noch gelesen, aber nicht
  mehr angewendet** - der Client stellt keine Datei wieder her und schreibt keine
  Config-Datei mehr.

## v1.1.10

Der Generator im Spiel loest jetzt selbst die Adressen der Mods des offiziellen
Packs auf - statt sie festgenagelt und als nicht fertig in den Entwurf zu legen.

### Neu

* **Die Mods des offiziellen Packs bekommen ihre Adresse automatisch.** Der
  in-game Generator laedt das offizielle Pack (`norisk-prod`) fuer die Spielversion
  und den Loader aus dem Konfigurations-Repository von NoRisk und loest jede Mod
  auf - wie das Skript `scripts/generate_allowlist.py`: Elternpacks zuerst,
  spaetere ueberschreiben fruehere, `excludeMods` zuletzt, und die Adresse aus der
  Quelle der Mod (direkte URL, Maven-Repository oder Modrinth). Eine Mod aus dem
  Cache des Launchers, die das Pack nennt, bekommt im Entwurf ihren fertigen
  Eintrag: `owner: "launcher"`, die Adresse und den Dateinamen des Packs - ohne
  SHA-256 und ohne Version, genau wie der Eintrag des Skripts. Gefunden wird sie
  ueber den Dateinamen, dann ueber die ID des Packs, dann ueber den Anzeigenamen.
  Ohne Netz oder ohne Pack bleibt es beim festgenagelten Eintrag aus der Instanz,
  markiert als nicht fertig - der Entwurf kommt immer heraus.

## v1.1.9

Dieses Release macht die Identitaet einer Datei genau, zeichnet das Admin-Menue
selbst und behebt einen Fehler, der den Bauen abbrach.

Die Mod wird weiterhin gegen **Minecraft 26.3** mit Fabric geprueft.

### Behoben

* **Der Bauen ist nicht mehr abgebrochen.** Der Report des Clients nennt jetzt zu
  jeder Mod auch die **Datei**, aus der sie geladen wurde. Nur so kann der Server
  unterscheiden, ob die Datei auf der Platte die erlaubte ist - die Allowlist
  kann eine Datei benennen und nicht nur eine Mod. Vorher bekam der Server diese
  Angabe nicht, was den Bauen und alle Laufzeittests abbrach.
* **Der lokale Testlauf uebersetzt jetzt auch den Server.** Genau diese Luecke
  hat den Fehler durchgelassen: der Testlauf hat den Server nie uebersetzt, also
  konnte ein Fehler dort unentdeckt bleiben. Jetzt uebersetzt er den Server, die
  Befehle und den Einstiegspunkt der Mod.

### Neu

* **Die Identitaet einer Datei ist genau.** Drei Faelle waren vorher falsch:
  * `sodium-evil.jar` passte auf `sodium-WpLMZKBh.jar`, weil der Name am Ende
    einfach abgeschnitten wurde. Jetzt gilt: `sodium.jar` und `sodium-0.6.0.jar`
    sind gleich, `sodium-0.6.0.jar` und `sodium-WpLMZKBh.jar` aber **nicht**.
  * Eine Datei, die sich nur so nennt, erbte den **Besitz des Launchers** und
    damit die Ausnahme von der Pruefung. Jetzt gehoert eine getarnte Datei dem
    Spieler.
  * Dateien im Cache des Launchers, die nicht bekannt sind, wurden dem Spieler
    zugerechnet, obwohl der Launcher sie gelegt hat. Jetzt zaehlt die Datei
    `.noriskpack` als Nachweis, dass der Launcher sie gelegt hat.

  Ein Eintrag der Allowlist schuetzt jetzt nur die Datei, die er wirklich
  trifft - nicht jede Datei einer gleichnamigen Mod.

* **Das Admin-Menue zeichnet sich selbst.** Der Bildschirm und die Vorschau
  benutzen jetzt dieselben Regeln fuer die Geometrie, damit eine Schaltflaeche
  nicht an einer Stelle gezeichnet und an einer anderen anklickbar ist. Dazu
  gehoeren: der Inhalt bleibt im Feld, die Zeilen springen um ganze Zeilen, ein
  Abstand von zwei Pixeln zwischen den Schaltflaechen, die Farbe beim Ueberfahren
  und ein passender Griff der Bildlaufleiste.

### Unveraendert

* Der Server schreibt, benennt, sperrt oder loescht **keine** Datei. Er
  protokolliert und straft Spieler und Sitzungen. Das Sperren auf dem Client
  benennt die Dateien der Spieler zu `.disabled` um.
* Das Admin-Menue bleibt geschlossen, ausser fuer die ausgenommenen Spieler, die
  Administratoren und den Besitzer der Maschine.

## v1.1.8

Dieses Release schliesst den Vergleich mit dem offiziellen NoRisk-Launcher ab,
korrigiert eine Meldung des Servers, die dem Spieler etwas Falsches sagte, und
schliesst das Admin-Menue gegen alle anderen zu.

Die Mod wird weiterhin gegen **Minecraft 26.3** mit Fabric geprueft.

### Neu

* **Das Admin-Menue oeffnet nicht mehr fuer jeden.** Es zeigt, welche Mods geladen
  sind, was die Allowlist sagt und was der Server ueber den Spieler melden wuerde -
  das sind Angaben ueber die **Maschine** des Spielers. Duerfen oeffnen es nur noch:
  * die Spieler aus `allowed-usernames.json` - sie sind von den Pruefungen ausgenommen
    und sehen deshalb den Zustand ihrer eigenen Maschine;
  * die Administratoren aus `admins.json` - erkannt **ueber die UUID**. Der Name reicht
    nur, wenn die Liste ueberhaupt keine UUID nennt (auf einem Server im Offline-Modus
    kann jeder jeden Namen benutzen);
  * der Besitzer der Maschine, wenn er die Pruefungen auch fuer sich laufen laesst
    (`checksForMe` in `admin.json` neben dem Cache der Mod - eine lokale Datei, die nur
    der Besitzer der Maschine schreiben kann).
  * Alle anderen sehen eine kurze Meldung und **keinen** Inhalt des Menues.
  * Laesst sich die Konfiguration des ModPacks nicht lesen, bleibt das Menue ebenfalls
    zu. Ohne die Listen der ausgenommenen Spieler und der Administratoren laesst sich
    niemand erkennen - eine leere Liste heisst nicht "alle duerfen".
* **Das Admin-Menue hat die Seite "Modpack".** Sie vergleicht die Mods, die gerade
  geladen sind, mit der Allowlist des ModPacks und sagt, ob sie zusammenpassen. Zu
  jeder Mod steht, ob sie erlaubt ist, ob ihr SHA-256 abweicht und ob ihre Version
  abweicht. Die Mods des Launchers werden mit verglichen - der Client sperrt sie nie,
  aber der Administrator soll sehen, wenn seine Allowlist eine Mod des offiziellen
  Packs nicht nennt. Die Eintraege der Allowlist, die nicht geladen sind, werden
  ebenfalls genannt: `nrc-mini` und `nrc-standalone` sind Alternativen zum
  Produktionspack und werden bei `norisk-prod` nie geladen.
* **Ein Knopf erzeugt die Allowlist aus dem laufenden Spiel.** "Allowlist erzeugen"
  schreibt die Eintraege der geladenen Mods als JSON nach
  `<gameDir>/secure-client-additions/allowlist-entwurf.json` und legt sie in die
  Zwischenablage. Der Administrator kopiert sie in die `mods`-Liste der
  `allowlist.json` des ModPack-Repos. Unter dem Entwurf stehen die **Hinweise** zu den
  neuen Eintraegen und die Mods, die **nicht eingetragen** wurden.
  * Der Entwurf ist die Allowlist, wie sie ist, **plus** die Mods, die gerade laufen und
    die Allowlist noch nicht nennt. Die Eintraege, die nicht geladen sind, bleiben
    stehen: `nrc-mini` und `nrc-standalone` sind Alternativen zum Produktionspack und
    werden bei `norisk-prod` nie geladen.
  * Eine Mod, die schon in der Allowlist steht, **behaelt ihren Eintrag**. Ihr SHA-256
    ist der Beweis, dass die Datei nicht ausgetauscht wurde - ein neuer Eintrag, der aus
    einem laufenden Spiel gebaut wird, wuerde eine ausgetauschte Datei als "richtig"
    aufnehmen.
  * Eine Mod des **offiziellen Packs** bekommt **weder SHA-256 noch Version**: der
    offizielle Launcher liefert die Mods des offiziellen Packs in einer anderen Baustufe
    fuer jeden Spieler. Ihre Adresse muss aus dem offiziellen Pack uebernommen werden.
    **Offiziell ist eine Mod nur, wenn die Allowlist sie als Launcher-Mod nennt**
    (`owner: "launcher"`) - der offizielle Launcher laedt die Mods des offiziellen Packs
    in seinen Mod-Cache und die Mods, die der Spieler mit dem eingebauten
    Mod-Downloader installiert, in denselben Cache.
  * Eine **eigene Mod des Administrators** - eine aus `overrides/mods/` seiner
    `.noriskpack` - wird festgenagelt: sie bekommt ihren SHA-256 und ihre Version aus
    dem JAR und nennt den **Launcher** als Besitzer (`owner: "launcher"`). Der Client
    darf sie nicht selbst installieren - sonst laeuft die Mod zweimal im Spiel und das
    Spiel startet nicht. Sie nennt deshalb **kein** `file`: ihre JAR gehoert in die
    `.noriskpack`, nicht ins ModPack-Repository.
  * Eine Mod, die der **Launcher nur geholt** hat - eine aus dem Mod-Installer oder aus
    dem Mod-Cache des Launchers, die die Allowlist nicht nennt - wird **nicht
    eingetragen**. Die Allowlist ist die Erlaubnisliste des ModPacks: ein Eintrag
    wuerde die Mod allen Spielern erlauben. Sie bleibt eine Mod des **Spielers** und
    damit eine Meldung. Der Entwurf nennt sie unter "Nicht eingetragen", damit der
    Administrator sie sieht.
  * Der Marker `versionFromJar` wird unveraendert uebernommen - der Entwurf aendert
    keinen Eintrag der Allowlist hinter dem Ruecken des Administrators.

### Behoben

* **Der Server hat dem Spieler gesagt, dass eine Mod gesperrt wurde, die nur gemeldet
  wurde.** Eine Mod, die der Spieler ueber den Mod-Installer des Launchers holt, liegt
  im Mod-Cache des Launchers. Der Client kann sie nicht umbenennen - der Launcher
  laedt sie beim naechsten Start wieder herunter - er meldet sie also nur. Der Server
  warf den Spieler hinaus und schrieb: "Sie wurde gesperrt und das Spiel startet neu".
  Das war falsch: es war nichts gesperrt. Der Spieler verband sich wieder, bekam
  dieselbe Meldung und wiederholte das ohne Ende.
  * Der Server liest jetzt die **findings** des Reports. Sie sagen, was der Client mit
    der Datei gemacht hat: `BLOCK` heisst umbenannt, `REPORT` heisst nur gemeldet.
  * Die Meldung nennt nur noch das, was wirklich geschehen ist. Im Fall der gemeldeten
    Mod weist sie darauf hin, sie ueber den Mod-Installer des Launchers zu entfernen.
* **Eine Mod, die der Spieler ueber den eingebauten Mod-Downloader des offiziellen
  Launchers installiert hat, wurde nicht geprueft.** Der offizielle Launcher laedt die
  Mods des offiziellen Packs in seinen Mod-Cache und uebergibt sie dem Loader mit
  `fabric.addMods`. Die Mods, die der Spieler selbst installiert, landen in **denselben**
  Cache und in **dieselbe** Listendatei. Der Pfad allein kann die beiden nicht
  unterscheiden - der Client hat eine solche Mod deshalb als "gehoert dem Launcher"
  behandelt: sie wurde weder gesperrt noch gemeldet und stand nie im Report an den
  Server. Sie lief dabei vollstaendig - Mixins und Client-Entrypoints sind gesetzt,
  bevor der Client seine erste Pruefung macht.
  * Jetzt entscheidet **die Allowlist**, nicht der Pfad: eine Mod, die die Allowlist
    nicht nennt, gehoert dem Spieler. Sie wird gemeldet, und der Server entfernt den
    Spieler (wie bei jeder anderen nicht erlaubten Mod des Spielers).
  * **Die Datei selbst wird nie umbenannt.** Der Launcher schreibt seine Listendatei bei
    jedem Start neu und laedt die Datei bei Bedarf erneut herunter - ein umbenanntes
    JAR im Cache waere beim naechsten Start wieder da. Solche Mods werden deshalb nur
    gemeldet.
  * Die Mods des **offiziellen Packs** sind nicht betroffen: sie stehen mit
    `owner: "launcher"` in der Allowlist und bleiben unangetastet.
* **Der Entwurf der Allowlist hat eine eigene Mod als "Mod des Launchers" geschrieben.**
  Sie stand damit mit `owner: "launcher"` in der Allowlist - und wurde dort nie
  gesperrt, nie geprueft und nie nachgeladen. Sie stand damit aber auch ohne ihre
  Adresse da, obwohl sie eine eigene Mod des Administrators ist.
  * Jetzt bekommt sie ihren SHA-256 und ihre Version aus dem JAR und nennt den
    **Launcher** als Besitzer (`owner: "launcher"`) - der Launcher liefert sie aus der
    `.noriskpack`, der Client darf sie nicht selbst installieren. Sie nennt kein `file`:
    ihre JAR gehoert in die `.noriskpack`, nicht ins ModPack-Repository. Das ist genau
    der Eintrag, den `scripts/generate_allowlist.py` schreibt.
  * Und eine Mod, die der Launcher **nur geholt** hat, wird gar nicht mehr eingetragen.
    Vorher stand sie mit `owner: "modpack"` und einem Pfad im ModPack-Repository in der
    Allowlist - der Client haette sie selbst installiert, also waere sie zweimal im
    Spiel gelaufen und das Spiel haette nicht gestartet. Jetzt bleibt sie eine Meldung.

## v1.1.6

Dieses Release bringt den Besitz einer Datei in die Allowlist und einen Weg, auf dem
der Server sieht, was wirklich in einem Spiel laeuft.

### Neu

* **Der Besitz einer Datei steht in der Allowlist.** Jeder Eintrag nennt jetzt seinen
  Besitzer:
  * `modpack` - das ModPack besitzt die Datei. Der Client laedt sie, aktualisiert sie und
    ersetzt sie, wenn sie fehlt oder nicht mehr passt. Das ist der Default.
  * `launcher` - der offizielle Launcher des Spielers besitzt die Datei. Sie liegt in
    seinem Mod-Cache oder in seinem eigenen Mod-Ordner. Der Client installiert sie nicht
    (das Spiel startet nicht mit zwei Kopien derselben Mod) und mischt sich nicht ein:
    der Launcher darf sie jederzeit aktualisieren.
  * `player` - der Spieler besitzt die Datei. Der Client installiert sie nicht, ersetzt
    sie nicht und stellt sie nicht wieder her - er meldet sie nur.
* **Nicht erlaubte Dateien werden gesperrt, nicht geloescht.** Bisher hat der Client
  eine fremde Mod aus dem Ordner der Mods entfernt. Das ist bei einer Datei, die der
  Spieler selbst dorthin gelegt hat, der falsche Rat: der Spieler verliert die Datei
  und weiss nicht warum. Jetzt wird die Datei in `<name>.jar.disabled` umbenannt und
  damit beim naechsten Start nicht mehr geladen. Sie bleibt auf der Festplatte, der
  Spieler kann sie zurueckholen, verschieben oder selbst in die Allowlist aufnehmen.
  Das Zurueckholen geht auch ueber das Admin-Menue.
  * Das Umbenennen passiert **atomar** und ueberlebt einen Absturz mitten in der
    Aktion: die Datei kann nicht halb umbenannt werden.
  * Ein Name, der schon belegt ist, wird nicht ueberschrieben - es gibt dann
    `<name>.disabled-1`, `<name>.disabled-2` und so weiter.
  * Die Sperre bleibt, auch wenn das Spiel beendet wird. Sie wird nur von Hand
    aufgehoben - im Admin-Menue oder durch das Zurueckbenennen der Datei. So
    bleibt der Grund fuer die Sperre sichtbar, auch wenn das Spiel neu startet.
* **Die Administratoren stehen in `admins.json`.** Bis jetzt gab es keine Liste der
  Spieler, die auf dem Server handeln duerfen - `allowed-usernames.json` befreit nur von
  den Pruefungen. Die neue Datei benennt die Spieler, die einen anderen Spieler
  schliessen oder das ModPack deaktivieren duerfen.
  * Der Nachweis ist die **UUID** des Kontos, nicht der Name. Ein Name kann von einem
    anderen Spieler benutzt werden - auf einem Server im Offline-Modus darf jeder jeden
    Namen benutzen, und Mojang gibt einen Namen nach einer Aenderung zurueck. Die UUID
    gehoert zum Konto und kann niemandem weggenommen werden.
  * Ein Eintrag ohne UUID wird nur ueber den Namen erkannt. Das ist schwaecher, und der
    Server schreibt dann eine Warnung in sein Log.
  * Eine leere Liste heisst: niemand darf handeln.
* **Der Client meldet dem Server, was wirklich laeuft.** Beim Beitreiten schickt der
  Server eine Challenge mit einer Zufallszahl. Der Client antwortet mit einem Report:
  jede geladene Mod mit ID, Name, Version, SHA-256 und Besitzer, dazu die Befunde der
  Pruefung.
  * Der Report traegt den **Beweis**: den SHA-256 ueber die Zufallszahl und die Liste
    der Mods. Der Server rechnet ihn nach.
  * Die Zufallszahl gilt **genau einmal**. Ein Report, der eine verbrauchte Zahl traegt,
    ist eine Aufzeichnung und wird abgelehnt. Der Server fragt beim Beitreiten und dann
    alle 30 Sekunden nach einem neuen Report - der Client muss immer wieder beweisen,
    dass er jetzt da ist.
  * Der Server vergleicht die gemeldeten Hashes mit der Allowlist und **protokolliert
    das Verhalten**: ein Report, ein abgelehnter Report, ein Verstoss und eine zwischen
    zwei Reports geaenderte Hash werden gezaehlt und ueber `/sc info` sichtbar.
  * Der alte Ablauf (`hello`, `ban`, `close_game`, `info`) bleibt genau so bestehen. Ein
    Server, der den neuen Kanal nicht kennt, uebersieht ihn einfach.
* **Das Admin-Menue** (Minus-Taste) zeigt die Server-Antworten und die Dateien, die
  gesperrt sind. Die Sperren lassen sich von dort zurueckholen.

### Veraendert

* **Das Client-Menue braucht kein Tasten-Binding im Spiel mehr - aber es hat jetzt
  eines.** Die Taste ist eine normale Key-Binding der Mod: sie steht in den Optionen
  und kann dort geaendert werden. Sie wird beim Start registriert, denn das Spiel nimmt
  neue Tasten nur an, bevor es seine Optionen baut.
* **Die Pruefung der Artefakte folgt dem Besitzer.** Der Besitz des Launchers
  umgeht die Pruefung vollstaendig, der Besitz des ModPacks darf repariert werden, und
  der Besitz des Spielers wird gesperrt. Die Dateien der Installation (Java-Runtime,
  Bibliotheken des Loaders) werden nur gemeldet.

### Geprueft

* Die Regeln des Besitzes, die Sperre und das Zurueckholen, die Liste der Administratoren
  und der Report mit seinem Beweis liegen in eigenen Klassen und werden einzeln geprueft:
  `ArtefactOwnership`, `ArtefactRules`, `FileBlocking`, `ServerAdmins`, `ChallengeLedger`,
  `ModReportProof` und `ServerReportAudit`.

### Tests

* `FileBlockingTest` prueft das Umbenennen, den Namenskonflikt, das Zurueckholen und
  das Aufraeumen beim Beenden.
* `ArtefactOwnershipTest` und `ArtefactRulesTest` pruefen, was mit einer Datei je nach
  Besitzer geschieht.
* `ServerAdminsTest` prueft das Lesen der Administratoren und die Erkennung an der UUID.
* `ChallengeLedgerTest` prueft, dass eine Zufallszahl nur einmal gilt und dass die Quelle
  der Zufallszahlen benutzt wird.
* `ServerReportAuditTest` prueft die Allowlist, die Blockliste, den Besitzer, den Hash
  und die Zaehlung des Verhaltens.

## v1.1.5

Dieses Release ist der zweite Sicherheitsdurchgang. Die Regeln, die entscheiden, was mit
einer installierten Datei geschieht, liegen jetzt in eigenen Klassen und werden ohne Spiel
geprueft. Dabei sind sechs Fehler gefunden worden, die das Verhalten des Clients aendern.

### Behoben

* **Beim Entfernen wurde die falsche Datei geloescht.** Eine Verletzung wurde anhand des
  Anzeigenamens gesucht. Zwei Mods koennen aber denselben Anzeigenamen haben und zu
  verschiedenen Dateien gehoeren - etwa eine erlaubte Mod und ein Hack Client, der sich
  so nennt. Dann wurde die erlaubte Datei geloescht und der Hack Client blieb. Die
  Verletzung traegt jetzt den Pfad der Datei, und die Datei wird nach diesem Pfad gesucht.
* **Ein Ziel aus der Mod-Pack-Konfiguration zeigte aus dem Ordner heraus.** Das Ziel einer
  erlaubten Datei wurde ungeprueft uebernommen. Ein Ziel wie `../../x.jar` haette eine Datei
  ausserhalb des Ordners der Mods geschrieben - auf jedem Rechner, auf dem die Mod laeuft.
  Dasselbe galt fuer die Dateien des Zwischenspeichers und fuer die erzwungenen
  Konfigurationsdateien. Neue Klasse `ConfigPaths` begrenzt alle diese Pfade auf ihren
  Ordner; ein Ziel, das herausfuehrt, wird nicht benutzt und der Client meldet das.
* **Das Ersetzen der eigenen Datei konnte die Mod verlieren.** Ist auf Windows das alte JAR
  gesperrt, wird es erst geloescht und dann durch das neue ersetzt. Schlug das Verschieben
  danach fehl, war die Mod weg - das Spiel startete ohne sie und ohne Schutz. Jetzt wird
  vorher eine Kopie aufbewahrt, die zurueckgelegt wird, falls das Ersetzen nicht gelingt.
* **Das Selbst-Update hat sich in einem NoRisk-Profil nie aktualisiert.** Die Mod darf sich
  nur ersetzen, wenn ihre eigene Datei in dem Ordner liegt, aus dem der Loader seine Mods
  wirklich liest. Geprueft wurde aber der feste Ordner `<Spielverzeichnis>/mods` - bei einem
  offiziellen NoRisk-Profil stimmt der nicht, also hat sich die Mod nie aktualisiert. Jetzt
  wird derselbe Ordner benutzt wie bei der Pruefung der Artefakte, und die Datei, aus der
  die Mod geladen wurde, wird genauso bestimmt wie bei allen anderen Artefakten.
* **Das Intervall aus der Mod-Pack-Konfiguration hatte keine Wirkung.** `checkIntervalSeconds`
  ist in `Prompt.md` als Intervall fuer erneute Pruefungen beschrieben - die Mod hat aber
  immer alle fuenf Minuten geprueft, egal was der Administrator eingestellt hat. Jetzt gilt
  das Intervall aus der Konfiguration; ein laengeres als das eigene wird auf dieses
  verkuerzt.
* **Zwei Mods mit demselben Dateinamen teilten sich einen Platz im Zwischenspeicher.** Der
  Zwischenspeicher der Mods war nur nach dem Dateinamen sortiert. Zwei verschiedene
  Adressen mit demselben Dateinamen - etwa mit einer Version oder einem Zeichenkette in der
  Adresse - haben dann dieselbe Datei bekommen. Die zweite Mod wurde dadurch nie installiert,
  weil ihr Hash nicht passte. Der Name im Zwischenspeicher traegt jetzt einen Fingerabdruck
  der Adresse.

### Veraendert

* **Ein erzwungenes Ziel ausserhalb des Spielverzeichnisses wird nicht mehr geschrieben.**
  Bisher durfte die Mod-Pack-Konfiguration eine Datei an einen beliebigen Ort schreiben. Das
  ist jetzt auf das Spielverzeichnis und seine Unterordner begrenzt.
* **Der Client meldet unbrauchbare Ziele.** Steht in der Allowlist ein Ziel, das kein
  einfacher Dateiname ist, wird die Datei nicht installiert und der Grund steht im Log.

### Geprueft

* Die Regeln der Allowlist, die Blockliste, die Normalisierung der Namen und die Frage,
  welche Datei dem Spiel gehoert, liegen jetzt in `ArtefactRules` und werden einzeln
  geprueft.
* Die Entscheidung des Selbst-Updates liegt in `SelfUpdate.plan` und wird fuer jeden
  Abbruchgrund geprueft: keine Adresse, kein Hash, abgeschaltete Downloads, keine Datei.
* Das Ersetzen der eigenen Datei wird auf einer Datei im Dateisystem geprueft - auch der
  Fall, dass der Ordner nicht geschrieben werden kann.

### Tests

Die Testumgebung kann jetzt auch `BeforeEach` und `AfterEach` und laesst sich mit den
Testressourcen starten. Der Test des Mod-Packs laeuft damit auch lokal: er startet einen
kleinen HTTP-Server und liest die Dateien des Mod-Packs mit derselben Klasse, die auch zur
Laufzeit benutzt wird.

Drei weitere Pruefungen in GitHub Actions:

* **Pfade:** eine Allowlist, deren Ziel aus dem Ordner der Mods herauszeigt. Die Datei
  darf nirgends geschrieben werden.
* **Gleiche Namen:** zwei Mods mit demselben Anzeigenamen, von denen nur eine erlaubt ist.
  Die erlaubte muss bleiben, die andere muss entfernt werden.
* **Ohne Netz:** ist das ModPack nicht erreichbar, wird nichts entfernt. Eine leere
  Allowlist bedeutet, dass nichts geprueft wird - sonst wuerde der Spieler seine Mods
  verlieren, sobald das Netz weg ist.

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
