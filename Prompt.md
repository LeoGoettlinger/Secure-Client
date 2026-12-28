# Prompt fuer den Agenten im SC-ModPack-Repo

Dieses Dokument ist die **vollstaendige Spezifikation** fuer das Repo
**[LeoGoettlinger/SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack)**.

Die Mod **Secure Client Additions** (Repo: <https://github.com/LeoGoettlinger/Secure-Client>)
liest ihre gesamte Konfiguration zur Laufzeit aus diesem Repo. Es gibt **keine lokale
Konfigurationsdatei** auf dem Client und **keine Config-Datei auf dem Server**.

---

## 1. Ziel des Repos

Dieses Repo ist die **Single Source of Truth** fuer:

* die **Allowlist** aller erlaubten Mods, Resource Packs, Shader und Injections (Name + SHA-256 + Version),
* die **Server-IP**, zu der der "Server Spielen"-Button verbindet,
* die **erzwungenen Config-Dateien** fuer den NoRisk Client (der Client wendet sie
  nicht mehr an - sie bleiben nur im Format, siehe Abschnitt 9),
* die **deaktivierten NoRisk-Funktionen**,
* die **erlaubten Benutzernamen** (von allen Pruefungen ausgenommen),
* **Sperren und Deaktivierungen** (mit Grund und Dauer).

Die Mod laedt die Dateien ueber HTTP von `main` dieses Repos. Aenderungen wirken beim
naechsten Start des Clients (Cache: `<gameDir>/secure-client-additions/cache/`).

**Der Client laedt sich die Konfiguration bei jedem Start neu herunter - aber keine
Datei sonst.** Die erlaubten Mods, Resource Packs, Shader und Injectionen stehen in der
Allowlist mit ihrer SHA-256 und werden damit **geprueft**. Fehlt eine Datei oder hat sie
einen anderen Hash, meldet der Client das dem Spieler - er laedt nichts nach, benennt
nichts um und loescht nichts. Die einzige Datei, die der Client selbst laedt, ist seine
eigene JAR (Abschnitt "Die Mod aktualisiert sich selbst"). Damit ist dieses Repo die
Quelle der Wahrheit fuer die **Liste** - nicht fuer die Dateien selbst.

Die Mods des offiziellen NoRisk-Packs stehen dabei **nicht** als Dateien in diesem Repo,
sondern mit ihrer **Adresse** in der Allowlist. Der Eintrag nennt als `owner`
`"launcher"` - das dokumentiert nur, woher die Datei kommt (siehe Abschnitt 4). Der
Client laedt sie nicht: der offizielle NoRisk Launcher laedt sie in seinen `mod_cache`
und gibt sie von dort an den Loader, und er darf seine Dateien jederzeit aktualisieren.
Der Client **prueft** jede Datei gleich - egal, wo sie liegt und wer sie hingelegt hat:
nach dem Namen, und nach `version` und `sha256`, wenn der Eintrag sie nennt. Nur Dateien,
die es nirgends anders gibt, liegen unter `secure-client/files/` - als Dokumentation der
erlaubten Datei, nicht als Vorlage zum Nachladen. Siehe Abschnitt 8.

Was der Client mit einem Verstoss macht: Beim Start zeigt er einen schliessbaren
Warnbildschirm mit jedem Problem und einem Hinweis, wie der Spieler es selbst aendert.
Beitreten kann der Spieler erst, wenn alles passt - der Beitritts-Bildschirm nennt die
Probleme und hat einen Knopf **"Erneut pruefen"**, mit dem der Spieler nach seiner
Aenderung erneut pruefen lassen kann. Der Server entscheidet mit derselben Allowlist
und wirft einen Spieler hinaus, dessen Report nicht passt (Abschnitt 10).

---

## 2. Verzeichnisstruktur

```
SC-ModPack/
├── README.md
├── Prompt.md                        # dieses Dokument
├── scripts/
│   ├── check_prompt.py              # prueft, dass die Dateien zu dieser Prompt passen
│   ├── generate_allowlist.py        # erzeugt die Allowlist aus dem offiziellen NoRisk-Pack
│   ├── test_generate_allowlist.py   # Regressionstests des Generators (Herkunft, Pins, Leerlisten)
│   └── update_modpack.py            # erzeugt die Allowlist und committet das ModPack
└── secure-client/
    ├── main.json                    # Hauptkonfiguration
    ├── allowlist.json               # Allowlist
    ├── allowed-usernames.json       # Benutzernamen ohne Pruefungen
    ├── admins.json                  # Administratoren des Servers, mit UUID
    ├── disabled-norisk-functions.json
    ├── bans.json
    ├── files/                       # die erlaubten Dateien, die es nur lokal gibt
    │   ├── mods/                    # nur bei einer installierten Instanz
    │   ├── resourcepacks/           # nur bei einer installierten Instanz
    │   └── shaderpacks/             # nur bei einer installierten Instanz
    └── forced-configs/              # erzwungene Config-Dateien
        └── README.md
```

Alle Pfade sind **relativ** zu `secure-client/`.

---

## 3. `main.json` - Hauptkonfiguration

```json
{
  "server": {
    "address": "",
    "port": 25565,
    "label": "Server Spielen"
  },

  "features": {
    "modCheck": true,
    "resourcePackCheck": true,
    "shaderCheck": true,
    "injectionCheck": true,
    "forceConfigFiles": true,
    "noriskFunctions": true,
    "requireModOnServer": true,
    "kickTimeoutSeconds": 15,
    "checkIntervalSeconds": 300
  },

  "deactivated": false,

  "deactivation": {
    "reason": "Die Nutzung des Clients wurde deaktiviert.",
    "duration": "permanent"
  },

  "forcedConfigFiles": []
}
```

> `server.address` ist der einzige Wert, der vom Deployment abhaengt: im Beispiel
> oben ist er leer, in der ausgelieferten `main.json` steht die Adresse des Servers.
> `scripts/check_prompt.py` vergleicht deshalb alle Felder exakt, die Adresse aber
> nur daraufhin, dass beide sie nennen.

### Erklaerung der Felder

| Feld | Typ | Standard | Bedeutung |
|---|---|---|---|
| `server.address` | String | `""` | IP oder Hostname des Servers. Wird fuer den "Server Spielen"-Button benutzt. **Das ist der eine Wert, der von Hand eingetragen werden muss.** Leer heisst: der Button verbindet nicht. |
| `server.port` | int | `25565` | Port des Servers. |
| `server.label` | String | `"Server Spielen"` | Beschriftung des Buttons im Hauptmenue. |
| `features.modCheck` | bool | `true` | Installierte Mods werden geprueft. |
| `features.resourcePackCheck` | bool | `true` | Resource Packs werden geprueft. |
| `features.shaderCheck` | bool | `true` | Shader werden geprueft. |
| `features.injectionCheck` | bool | `true` | Java-Agents (`-javaagent`) werden geprueft. |
| `features.forceConfigFiles` | bool | `true` | Schalter fuer die erzwungenen Config-Dateien. Er wird gelesen, aber der Client schreibt keine Config-Dateien mehr - das Feld bleibt nur im Format (Abschnitt 9). |
| `features.noriskFunctions` | bool | `true` | Der Server schaltet die in `disabled-norisk-functions.json` genannten NoRisk-Module ab. |
| `features.requireModOnServer` | bool | `true` | Spieler ohne Mod werden vom Server entfernt. |
| `features.kickTimeoutSeconds` | int | `15` | Wartezeit, bevor ein Spieler ohne Mod entfernt wird. |
| `features.checkIntervalSeconds` | int | `300` | Intervall fuer erneute Pruefungen (Minimum 30). |
| `deactivated` | bool | `false` | Deaktiviert den Client **global** (Ban-Screen fuer alle). Kann auch oben in `deactivation` stehen. |
| `deactivation.reason` | String | - | Grund, der im Ban-Screen angezeigt wird. |
| `deactivation.deactivated` | bool | `false` | Alternative Form von `deactivated`. |
| `deactivation.duration` | String | `"permanent"` | Dauer, die im Ban-Screen angezeigt wird (z. B. `permanent`, `7d`, `12h`). |
| `forcedConfigFiles[].path` | String | - | Datei in diesem Repo, die geladen wird. |
| `forcedConfigFiles[].target` | String | `path` | Ziel im Spielverzeichnis, z. B. `config/norisk/settings.json`. |
| `forcedConfigFiles[].sha256` | String | `""` | Optional: erwarteter SHA-256 der Datei. |

> **Wichtig:** Alle Schalter duerfen auch als **flache Top-Level-Schluessel** stehen
> (`"modCheck": true` statt `"features": {"modCheck": true}`). Beide Formen werden gelesen.

---

## 4. `allowlist.json` - Allowlist

```json
{
  "mods": [
    {
      "name": "Sodium",
      "id": "sodium",
      "version": "0.6.0",
      "sha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      "url": "https://api.modrinth.com/maven/maven/modrinth/sodium/bAZQdGpg/sodium-bAZQdGpg.jar",
      "target": "sodium-bAZQdGpg.jar",
      "owner": "launcher"
    }
  ],

  "resourcePacks": [
    {
      "name": "MyPack.zip",
      "version": "",
      "sha256": "5e884898da28047151d0e56f8dc6292773603d0d6aabbdd62a11ef721d1542d8",
      "file": "files/resourcepacks/MyPack.zip",
      "target": "MyPack.zip",
      "owner": "modpack"
    }
  ],

  "shaders": [
    {
      "name": "Complementary.zip",
      "version": "",
      "sha256": "2c26b46b68ffc68ff99b453c1d30413413422d706483bfa0f98a5e886266e7ae",
      "file": "files/shaderpacks/Complementary.zip",
      "target": "Complementary.zip"
    }
  ],

  "agents": [
    {
      "name": "erlaubter-agent.jar",
      "version": "",
      "sha256": ""
    }
  ],

  "blockedKeywords": [
    "wurst",
    "liquidbounce",
    "meteor"
  ],

}
```

**Der Besitzer eines Eintrags (`owner`) dokumentiert nur die Herkunft:** `launcher`
heisst, dass der offizielle Launcher die Datei liefert, `player`, dass der Spieler sie
selbst hingelegt hat, `modpack` (oder ein Eintrag **ohne** `owner`), dass sie aus dem
ModPack kommt. **Die Pruefung liest das Feld nicht.** Ob eine Datei erlaubt ist,
entscheidet allein, ob ein Eintrag zu ihr passt - nach Name/ID, `version` und `sha256`.
Der Besitzer steht in der Liste, damit ein Mensch sie lesen kann, und er steht auch im
Entwurf des Admin-Menues. Der Entwurf aendert den Besitzer eines bestehenden Eintrags
**nicht**: er schreibt ihn unveraendert zurueck. Ein Eintrag ohne Besitzer bleibt ohne
Besitzer.

### Die Allowlist erzeugen

`scripts/generate_allowlist.py` hat zwei Wege:

```bash
# 1. Das offizielle NoRisk-Pack: nur die Mods, jede mit ihrer Adresse
python3 scripts/generate_allowlist.py

# 2. Eine installierte Instanz: Mods, Resource Packs und Shader
python3 scripts/generate_allowlist.py ~/.local/share/PrismLauncher/instances/noriskclient/new
```

Fuer das ModPack-Repo gibt es `scripts/update_modpack.py`. Das Skript erzeugt die
Allowlist, legt die Artefakte ab, prueft das Ergebnis und committet - **gepusht wird
nicht**:

```bash
python3 scripts/update_modpack.py ~/.local/share/PrismLauncher/instances/noriskclient/new /pfad/zu/SC-ModPack
```

Zwei Wege sind wichtig:

* Der Eintrag der Mod selbst wird **nicht** vom Generator erzeugt - der Generator sieht
  nur die lokale Instanz und kennt die Release-Adresse nicht. Das Skript uebernimmt den
  Eintrag aus der bisherigen Allowlist und holt die Adresse aus dem Release, wenn sie
  fehlt. Ohne diese Adresse kann sich der Client nicht aktualisieren.
* Das Skript fasst `allowed-usernames.json`, `bans.json`,
  `disabled-norisk-functions.json` und `forced-configs/` nicht an - die gehoeren dem
  Betreiber, nicht dem Build.

**Weg 1 - das offizielle Pack.** Das Pack `norisk-prod` besteht **ausschliesslich aus Mods**.
Es enthaelt keine Resource Packs und keine Shader. Beim offiziellen Launcher liegen die
beiden pro Instanz in `resourcepacks/` und `shaderpacks/` und gehoeren dem Benutzer, nicht
dem Pack. Der Generator loest fuer jede Mod die Download-Adresse auf und schreibt sie in die
Allowlist; die JARs bleiben im Cache und werden **nicht** ins Repo gelegt.

**Weg 2 - eine installierte Instanz.** Der Generator liest `mods/`, `resourcepacks/` und
`shaderpacks/` der Instanz. Resource Packs und Shader gibt es nirgends sonst, deshalb legt er
sie unter `secure-client/files/` ab und die Allowlist verweist mit `file` darauf. Die Mods
bekommen ihre ID, ihren Namen und ihre Version aus dem `fabric.mod.json` der JAR und ihren
SHA-256 aus der Datei.

**Die Mods des offiziellen Packs liegen nicht in der Instanz.** Der offizielle Launcher
haelt sie in seinem Mod-Cache. Sie stehen in der Allowlist mit ihrer Adresse und ohne
Hash - deshalb ueberleben sie einen Lauf gegen die Instanz: der Generator nimmt sie aus
der bisherigen Allowlist (fehlen sie dort, holt er sie aus dem offiziellen Pack). Ohne sie
waere die Allowlist unvollstaendig und die Spieler wuerden ihre Mods als Verletzung
gemeldet bekommen. Gehoert eine
Mod der Instanz auch zum offiziellen Pack, gewinnt der Eintrag des Packs - die Mod des
Launchers ist nicht festgenagelt, weil der Launcher sie in einer anderen Baustufe
ausliefert.

Beide Wege kann man mischen: die Mods des offiziellen Packs behalten ihre Adresse, eigene
Resource Packs und Shader kommen aus der Instanz dazu.

### Die Allowlist im Spiel erzeugen - die Seite "Modpack" im Admin-Menue

Der Administrator einer Instanz muss seine eigenen Mods in die Allowlist bekommen, und die
Mods des offiziellen Packs sind ueber den Launcher ueberall installiert. Das Admin-Menue des
Clients (Minus-Taste) hat dafuer die Seite **"Modpack"**:

* Sie vergleicht die **gerade geladenen** Mods mit der Allowlist des ModPacks und sagt,
  ob sie zusammenpassen. Zu jeder geladenen Mod steht, ob sie erlaubt ist, ob ihr SHA-256
  abweicht und ob ihre Version abweicht. Auch die Mods des Launchers werden mit
  verglichen - der Administrator soll sehen, wenn seine Allowlist eine Mod des
  offiziellen Packs nicht nennt. Der Client aendert an keiner Datei etwas; er zeigt nur,
  was nicht passt.
* Die Eintraege der Allowlist, die **nicht geladen** sind, werden ebenfalls genannt. Das
  ist kein Fehler: `nrc-mini` und `nrc-standalone` sind Alternativen zum Produktionspack.
* Ein Knopf **"Allowlist erzeugen"** schreibt die Eintraege der Allowlist als JSON in
  `<gameDir>/secure-client-additions/allowlist-entwurf.json` und legt sie in die
  Zwischenablage. Der Entwurf traegt **alle vier Listen** - `mods`, `resourcePacks`,
  `shaders` und `agents` - **und den Rest der `allowlist.json` des ModPacks dazu**:
  der Kommentar der Datei, die Blockliste (`blockedKeywords`) und
  `kickOnNotAllowedMod` bleiben stehen, wie sie sind. Der Entwurf kann damit **ueber die
  Datei im Repository gelegt werden**, ohne dass etwas verloren geht. Ein Entwurf, der nur
  die vier Listen traegt, wuerde beim Einfuegen die Blockliste und die Einstellungen des
  ModPacks loeschen - das waere ein stiller Verlust fuer alle Spieler. Unter dem Entwurf
  stehen die **Hinweise** zu den neuen Eintraegen (was der Administrator noch tun muss)
  und die Mods, die **nicht eingetragen** wurden und warum.
* **Ist eine der vier Listen in der `allowlist.json` des ModPacks kaputt** (sie ist
  keine Liste, sondern z. B. ein Text), bleibt sie im Entwurf **unveraendert** stehen
  und der Bildschirm sagt das in roter Schrift. Der Entwurf ersetzt sie nicht durch eine
  leere Liste: das waere ein stiller Verlust, den niemand sieht. Die Liste muss im
  Repository repariert werden. Ist die ganze `allowlist.json` nicht lesbar, gibt es
  keinen Entwurf - der Knopf bleibt verschwunden, und der Bildschirm sagt, warum.
* **Von Hand bleibt nur, was der Entwurf nicht wissen kann:** die **Datei** eines neuen
  Resource Packs oder Shaders muss in das Repository kopiert werden - der Eintrag nennt
  sie schon (`files/resourcepacks/...` bzw. `files/shaderpacks/...`). Die Datei liegt
  dann im Repo als die erlaubte Datei, gegen die geprueft wird; der Client laedt sie
  **nicht** nach - fehlt sie im Spiel, meldet er sie als fehlend. Die **Adresse** (`url`)
  einer Mod des offiziellen Packs loest der Entwurf selbst aus dem Pack auf (siehe
  unten); nur ohne Netz bleibt der festgenagelte Eintrag aus der Instanz stehen und die
  Adresse muss von Hand uebernommen werden. Die JAR einer Mod gehoert **nicht** ins
  Repository - der Eintrag pinnt Hash und Version aus der Instanz, und die Datei liefert
  der Launcher (bei den eigenen Mods aus der `.noriskpack`).
* Die **drei anderen Listen** werden genauso gebaut wie die der Mods: die Eintraege, die
  schon in der Allowlist stehen, bleiben unveraendert, und die Dateien, die noch nicht
  drin stehen, kommen mit Name, SHA-256 und dem Namen der Datei im Spielverzeichnis
  dazu. Neue **Resource Packs** und **Shader** kommen als Dateien des ModPacks in die
  Liste (`owner: "modpack"` mit `file` auf `files/resourcepacks/...` bzw.
  `files/shaderpacks/...`) - der Administrator kopiert nur die Datei in das Repository;
  der Client laedt sie nicht nach. Neue **Injectionen** bekommen `owner: "player"` als
  Herkunft: sie laufen bereits, wenn der Client startet.
  Eine Datei **ohne SHA-256 oder ohne Dateinamen** bekommt **keinen** Eintrag - ein
  Eintrag ohne Hash wuerde jede Datei dieses Namens erlauben. Solche Dateien stehen
  unter **"Nicht eingetragen"** und bleiben nicht erlaubt. Fuer die **Resource Packs**
  und die **Shader** ist die Liste eine Positivliste:
  eine leere Liste heisst, dass nichts von der Art erlaubt ist. Fuer die **Injectionen**
  ist sie eine Negativliste: eine leere Liste heisst, dass keine Injection erlaubt ist -
  eine Injection laeuft bereits, wenn der Client startet, und kann nicht mehr gestoppt
  werden.

**Die Regeln fuer den Entwurf - sie sind wichtig:**

* **Der Entwurf ist die Allowlist, wie sie ist, plus die Mods, die noch nicht drin
  stehen.** Die Reihenfolge der Allowlist bleibt erhalten, damit der Unterschied beim
  Einfuegen klein bleibt. Die Eintraege, die **nicht geladen** sind, bleiben auch stehen:
  `nrc-mini` und `nrc-standalone` sind Alternativen zum Produktionspack und werden bei
  `norisk-prod` nie geladen. Sie zu streichen waere ein Fehler - wer den Entwurf einfuegt,
  wuerde die beiden Nightly-Packs verlieren.
* **Ein Eintrag, der schon in der Allowlist steht, bleibt unveraendert.** Sein SHA-256 ist
  der Beweis, dass die Datei nicht ausgetauscht wurde. Ein Eintrag, der neu aus einem
  laufenden Spiel gebaut wird, wuerde eine ausgetauschte Datei als "richtig" aufnehmen -
  der Beweis waere aus dem Cheat selbst gebaut. Deshalb werden bestehende Eintraege
  niemals ueberschrieben; nur unbekannte Mods bekommen einen neuen Eintrag.
* **Eine Mod des offiziellen Packs bekommt weder SHA-256 noch Version.** Der offizielle
  Launcher liefert die Mods des offiziellen Packs in einer anderen Baustufe fuer jeden
  Loader und jede Minecraft-Version. Ein Hash aus einem Build wuerde bei jedem Spieler
  eine Meldung erzeugen. Ihre Adresse muss aus dem offiziellen Pack uebernommen und in der
  `Prompt.md` dokumentiert werden. **Offiziell ist eine Mod, wenn das offizielle Pack sie
  fuer diese Minecraft-Version und diesen Loader nennt** - gefunden ueber den Dateinamen,
  dann ueber die ID des Packs, dann ueber den Anzeigenamen. Der Eintrag ist dann fertig:
  Adresse und Dateiname aus dem Pack, `owner: "launcher"` als Herkunft, kein Hash und
  keine Version. Dass der Launcher dieselbe Datei auch fuer Mods des Spielers benutzt
  (Mod-Downloader in denselben Cache), spielt fuer den Entwurf keine Rolle: er nimmt die
  Mod aus **seiner** Instanz und fragt nur, ob das Pack sie nennt.
* **Der Entwurf nennt die ganze Instanz - auch die JARs, die nicht geladen sind.**
  Er liest nicht nur die Mods, die der Loader geladen hat, sondern jede JAR, die der
  Loader bekommen hat: aus dem Mods-Ordner des Loaders, aus `<Instanz>/mods` und aus
  der Liste des Launchers (`fabric.addMods`). Eine JAR, die gerade nicht laeuft (fuer
  eine andere Spielversion, eine andere Loaderart oder abgeschaltet), bekommt ihren
  Eintrag mit dem Hinweis, dass sie nicht geladen ist - der Administrator entscheidet,
  ob sie erlaubt sein soll. JARs ohne `fabric.mod.json` oder ohne Mod-ID und Mods ohne
  Datei oder ohne SHA-256 werden **nicht** eingetragen und stehen unter
  **"Nicht eingetragen"** - ein Eintrag ohne Hash waere eine Erlaubnis fuer jeden
  gleichnamigen File.
* **Die `.noriskpack` im Spielverzeichnis ist der Beleg fuer die Herkunft.** Liegt die
  exportierte `.noriskpack` des Administrators im Spielverzeichnis, liest der Entwurf
  die Dateinamen aus `overrides/mods/` - genau wie `scripts/generate_allowlist.py
  --noriskpack`. Eine Mod, deren Datei dort steht, ist die eigene Mod des Administrators:
  ihr Eintrag bekommt `owner: "launcher"` gleich mit - als Herkunftsangabe, denn die
  Pruefung liest das Feld nicht. Ohne die Datei im Spielverzeichnis bleibt es beim Pfad
  allein, und eine Mod aus dem Mods-Ordner bekommt den Spieler als Besitzer mit dem
  Hinweis, die `.noriskpack` zu pruefen.
* **Das offizielle Pack loest die Adressen selbst auf.** Der Generator laedt
  `packs/norisk-prod.json` (und die Elternpacks, die es nennt) aus dem
  Konfigurations-Repository von NoRisk - die Aufloesung wie das Skript
  `scripts/generate_allowlist.py`: Elternpacks zuerst, spaetere ueberschreiben
  fruehere, die Mods des Packs ueberschreiben die geerbten, `excludeMods` zuletzt;
  die Adresse kommt aus der Quelle der Mod (direkte URL, Maven-Repository aus
  `repositories.json` oder Modrinth ueber die Maven-Adresse mit dem Slug). Eine
  Mod, die das Pack fuer diese Spielversion und diesen Loader nennt, bekommt ihren
  fertigen Eintrag mit `owner: "launcher"`, der Adresse und dem Dateinamen des Packs -
  ohne SHA-256 und ohne Version. Gefunden wird sie ueber den Dateinamen (der Launcher
  liefert genau diese Datei), dann ueber die ID des Packs, dann ueber den Anzeigenamen.
  **Der Ordner, aus dem die Datei der Instanz kommt, entscheidet nichts** - auch eine
  Datei aus dem Mods-Ordner wird so ein fertiger Eintrag, wenn das Pack die Mod nennt.
  Ohne Netz bleibt es beim festgenagelten Eintrag aus der Instanz (der naechste Absatz).
* **Eine eigene Mod des Administrators wird festgenagelt.** Sie liegt in `mods/` der
  Instanz, weil der Import der `.noriskpack` sie dorthin entpackt. Ihr Eintrag bekommt
  ihren SHA-256 und ihre Version aus dem JAR und - mit dem Beleg aus der `.noriskpack` -
  den **Launcher** als Besitzer (`owner: "launcher"`). Der Client installiert ohnehin
  keine Datei; der Eintrag pinnt die erlaubte Datei fuer alle Spieler. Die JAR gehoert
  dabei **nicht** in das ModPack-Repository: der Eintrag braucht kein `file`, weil
  niemand die Datei aus dem Repository laedt - der Import der `.noriskpack` legt sie in
  die Instanz.

**Eine Mod aus der Instanz, die die Allowlist noch nicht nennt und die weder die
`.noriskpack` belegt noch das offizielle Pack nennt, wird festgenagelt eingetragen.**
Der Entwurf wird in der Instanz des Administrators gebaut, und sie laeuft dort. Sie
wegzulassen waere eine unvollstaendige Allowlist. Also bekommt sie einen **fertigen**
Eintrag mit `owner: "player"`, SHA-256 und Version aus genau dieser Instanz - und einen
Hinweis, der sagt, was der Administrator zu pruefen hat, bevor der Eintrag bleiben darf:

* Ist es eine **eigene Mod aus der `.noriskpack`**, bleibt der Eintrag so - festgenagelt,
  ohne `file`. (Ist die `.noriskpack` im Spielverzeichnis, hat der Entwurf das schon
  erkannt und der Eintrag traegt `owner: "launcher"`.)
* Ist es eine **Mod des offiziellen Packs**, gehoert die Adresse aus dem offiziellen Pack
  in den Eintrag - und SHA-256 und Version werden **entfernt**, weil der Launcher die Mod
  fuer jeden Loader und jede Spielversion in einer anderen Baustufe liefert. Ein Hash aus
  dem Build des Administrators wuerde bei jedem anderen Spieler eine Meldung erzeugen.
* Ist es eine **Mod, die nur ein Spieler geholt hat** (der offizielle Launcher legt die
  Mods des offiziellen Packs in seinen Mod-Cache - und die Mods, die der Spieler mit dem
  eingebauten Mod-Downloader installiert, in denselben Cache; der Pfad kann die beiden
  nicht unterscheiden), wird der Eintrag **geloescht**. Die Allowlist bleibt die
  Erlaubnisliste des ModPacks: was dort steht, ist fuer alle Spieler erlaubt.

Der Unterschied zur Pruefung bleibt: **die Pruefung kennt keinen Besitzer.** Eine Datei,
die die Allowlist nicht nennt, ist eine Verletzung - egal, ob sie im Mod-Cache des
Launchers, im Mods-Ordner des Spielers oder sonstwo liegt. Der Entwurf ist kein Checker,
er ist der Vorschlag des Administrators aus seiner eigenen Instanz. Deshalb darf er eine
Mod festnageln, die er nicht einordnen kann - aber nur mit dem Hinweis, der die
Entscheidung sichtbar macht. Stillschweigend duerfte er das nicht.

### Was der Checker verlangt

* Jede gesetzte `version` einer Mod muss aus dem `fabric.mod.json` stammen und ist dann mit
  `"versionFromJar": true` markiert. Eine Build-ID des offiziellen Launchers gehoert **nicht**
  in das Feld `version`.
* Jeder Eintrag mit `file` verweist auf eine Datei, die wirklich im ModPack liegt. Fehlt sie,
  meldet der Checker einen Fehler.
* Die Mods des **offiziellen Produktionspacks** in der Allowlist muessen genau den Mods
  der Tabelle *Die Mods des offiziellen Produktionspacks* entsprechen. Jede Mod der
  Tabelle muss in der Allowlist stehen - eine Tabelle mit einer Mod, die es nicht mehr
  gibt, arbeitet gegen eine falsche Beschreibung.
* **Eigene Mods des Administrators** - die Mods, die aus seiner Instanz kommen und nicht
  aus dem offiziellen Pack - stehen **nicht** in dieser Tabelle. Der Checker erkennt sie
  daran, dass ihr `sha256` aus einer JAR gelesen wurde und sie keine `url` nennen: eine
  Mod des offiziellen Packs hat immer eine `url`, weil der offizielle Launcher sie
  ausliefert. Sie duerfen deshalb nicht in die Tabelle der Produktionsmods - dort stehen
  nur die Mods des offiziellen Packs.
* **Resource Packs und Shader** sind davon nicht betroffen - die kann man frei ergaenzen.

### Der Cache der Hashes

Der Client merkt sich den SHA-256 einer Datei, damit er sie nicht bei jeder Pruefung
neu lesen muss - ein Pack mit fuenfzig Mods braucht sonst Sekunden, und das Admin-Menue
waere dann langsam. Der Cache liegt in
`<gameDir>/secure-client-additions/cache/hashes.json`.

Damit der Cache keine ausgetauschte Datei als erlaubt durchwinkt, merkt er sich zu der
Groesse und der Zeit der Datei noch einen **Fingerabdruck** des Inhalts: einen Hash
ueber den Anfang, die Mitte und das Ende der Datei. Eine Datei, die ausgetauscht wurde
und dabei ihre Groesse und ihre Zeit behaelt, hat trotzdem einen anderen Fingerabdruck -
bei einer JAR ist das das Verzeichnis am Ende der Datei, in dem die Pruefsummen der
Eintraege stehen.

Der Fingerabdruck ist eine **Stichprobe, kein Beweis**: wer die Datei und den Cache
aendern kann, kann auch eine Datei bauen, die die Stichprobe trifft. Der Cache ist eine
Beschleunigung und keine Entscheidung - die Entscheidung faellt die Allowlist.

### Die Mod aktualisiert sich selbst

Die Allowlist darf die **Mod selbst** benennen. Dann aktualisiert sich der Client von der
Adresse aus der Allowlist:

```json
{
  "id": "secureclientadditions",
  "name": "Secure Client Additions",
  "version": "1.1.9",
  "sha256": "53c918adeda3d2e77be8ccad8d86bc78f889fabbeecbe44f440aa69269dbe731",
  "url": "https://github.com/LeoGoettlinger/Secure-Client/releases/download/v1.1.9/secure-client-additions-1.1.9.jar",
  "target": "secure-client-additions-1.1.9.jar",
  "owner": "modpack"
}
```

So funktioniert es:

* Die Mod liest ihren eigenen Eintrag und vergleicht die `version` mit der laufenden Version.
  Sind sie gleich, passiert nichts. Sind sie verschieden, gewinnt die Version aus der
  Allowlist - der Administrator entscheidet also, welche Version die Spieler bekommen.
* Die Datei wird von der `url` (oder aus `files/`) geholt und gegen die `sha256` geprueft.
  Passt der Hash nicht, wird sie **nicht** installiert.
* Ein Eintrag **ohne** `sha256` wird **nicht** geladen. Ohne Hash laesst sich die Datei nicht
  pruefen - eine falsche Datei wuerde sonst im Spiel landen. Jeder Eintrag, der eine Datei
  liefern soll, braucht deshalb einen `sha256`. Der Generator traegt ihn automatisch ein.
* Die neue Datei ersetzt die JAR der laufenden Mod, danach startet das Spiel neu. Die neue
  Version wird beim nächsten Start verwendet.
* Aktualisiert wird nur eine Mod, die im `mods`-Ordner des Spiels liegt. Eine Mod aus einer
  Entwicklungsumgebung wird nie angefasst.
* Ist die JAR gesperrt (Windows), wird die alte zuerst geloescht. Das Spiel liest die JAR nur
  beim Start, deshalb ist das unproblematisch.
* **Die Mod prueft sich nicht selbst.** Die Artefakt-Pruefung erkennt die Mod selbst und
  laesst sie immer zu - sonst wuerde sie beim ersten Start mit einer aelteren Version ihre
  eigene JAR als Verletzung melden, weil der Hash der installierten Datei nicht zum Hash
  der Allowlist passt. Den Hash prueft das Selbst-Update, und zwar **bevor** etwas
  ersetzt wird.
* Die Mod wird nicht noch einmal unter `files/` abgelegt. Das Spiel startet nicht mit zwei
  Kopien derselben Mod - das Selbst-Update ersetzt die laufende JAR.

**Wichtig:** Ein Client ohne die Mod kann das ModPack nicht lesen und die Mod deshalb nicht
selbst nachladen. Die **erste** Installation bleibt immer eine Handarbeit - danach laeuft
alles ueber die Allowlist.

Damit die Aktualisierung funktioniert, muss die `version` in der Allowlist die echte Version
der Mod sein (sie steht im `fabric.mod.json` der JAR). Eine Build-ID des Launchers waere
falsch - sie wuerde einen Update ausloesen, der nichts aendert.

### Eine neue Version der Mod

Kommt eine neue Version der Mod heraus, wandern **drei** Felder im Eintrag mit: die
`version`, der `sha256` und die `url` samt `target`. Der Hash gehoert immer zu genau
einer Version - ein Hash passt nicht zu einer anderen.

Die Werte stehen im Release:

```bash
gh api repos/LeoGoettlinger/Secure-Client/releases/latest \
  --jq '.tag_name, (.assets[] | .name + " " + .digest + " " + .browser_download_url)'
```

Der Generator kann das nicht von allein - er sieht nur die lokale Instanz und kennt die
Release-Adresse nicht. `scripts/update_modpack.py` uebernimmt den Eintrag aus der
bisherigen Allowlist und holt die fehlenden Angaben ueber die GitHub-API.

### Regeln der Allowlist

* **Jedes Feld ist optional.** Ein Eintrag darf nur aus `name` bestehen.
* **`name`** - der Anzeigename der Mod bzw. der **Dateiname** von Resource Pack / Shader / Agent.
  Der Vergleich ist case-insensitiv. Bei Mods kann alternativ `id` (die Mod-ID) benutzt werden.
* **`id`** - die Fabric-Mod-ID, z. B. `sodium`. Wird ebenfalls case-insensitiv verglichen.
  Damit ist der Eintrag unabhaengig vom Anzeigenamen stabil.
* **`modId`** - die Fabric-Mod-ID der JAR, falls sie von der ID des offiziellen Packs
  abweicht. Das offizielle Pack nennt die Voice-Chat-Mod `simple-voice-chat`, die Mod
  selbst heisst `voicechat`. Trägt der Generator beide, wird `modId` gesetzt - der Client
  vergleicht dann beide.
* **Der Vergleich ignoriert die Trennzeichen.** `wavey-capes`, `wavey_capes` und
  `Wavey Capes` sind für den Client dieselbe Mod. Das ist wichtig, weil das offizielle
  Pack eine Mod nach dem **Slug ihres Projekts** nennt, die Mod selbst aber eine andere id
  in ihrer `fabric.mod.json` ankündigt. `modId` löst das Problem, wenn die JAR
  vorliegt - ohne sie bleibt nur die Regel mit den Trennzeichen.
* **`version`** - die Version der Mod. Wird nur geprueft, wenn sie angegeben ist.
  Bei Resource Packs und Shadern ist sie optional.
  **Wichtig: die Version muss aus dem `fabric.mod.json` der JAR stammen**, denn der Client
  vergleicht sie mit der Version der installierten Mod. Eine Build-ID aus dem offiziellen
  Pack (`bAZQdGpg`, `26.4.4986007-working+fabric.26.3`) steht dort nicht - die Mod
  wuerde als Verletzung gelten und dem Spieler gemeldet werden. Lieber keine Version angeben
  als eine falsche. `scripts/generate_allowlist.py` traegt nur eine Version ein, die
  wirklich aus dem JAR gelesen wurde, und markiert das mit `versionFromJar`.
* **`versionFromJar`** - `true`, wenn `version` aus dem `fabric.mod.json` gelesen wurde.
  Der Checker verlangt diesen Vermerk fuer jede gesetzte Version.
* **`sha256`** - der SHA-256 der Datei. Wird nur geprueft, wenn er angegeben ist.
  **Ohne `sha256` wird nur der Name geprueft.**
* **`url`** - die Adresse, von der die Datei kommt: bei den Mods des offiziellen Packs die
  Adresse aus dem Pack, von der der Launcher sie laedt. Der Client laedt von dieser Adresse
  **keine** Datei - die einzige Ausnahme ist der Eintrag der Mod selbst (Abschnitt
  "Die Mod aktualisiert sich selbst"), wo `url` Vorrang vor `file` hat.
* **`file`** - der Pfad der erlaubten Datei im ModPack, relativ zu `secure-client/`. Er
  dokumentiert die erlaubte Datei (vor allem Resource Packs und Shader aus einer
  Instanz). Der Client laedt sie **nicht** nach - fehlt die Datei im Spiel, meldet er sie.
* **`optional`** - wenn `true`, darf die Datei fehlen; ist sie da, muss sie zum Eintrag
  passen. Ohne `optional` wird eine fehlende, genannte Datei als Verletzung gemeldet.
  Praktisch fuer die Alternativen eines Packs (`nrc-mini`, `nrc-standalone`), die nicht
  jeder Spieler installiert hat.
* **`target`** - der Dateiname im Spielverzeichnis. Ohne `target` wird der Dateiname aus
  `file` bzw. `url` genommen. Das muss ein **einfacher Dateiname** sein: kein Pfad, kein
  `..`, keine absolute Angabe. Ein Ziel, das aus dem Zielordner herausfuehrt, wird nicht
  benutzt - der Eintrag passt dann nicht, und der Client schreibt den Grund in sein Log.
  Dass der Eintrag eine Datei nennt, laedt der Client **nie** nach: `file` und `url`
  dokumentieren die erlaubte Datei und ihre Herkunft; geprueft wird immer die Datei, die
  im Spiel liegt. Das gilt fuer die erzwungenen Konfigurationsdateien
  (`forcedConfigFiles[].target`) genauso - wobei der Client diese ohnehin nicht mehr
  schreibt (Abschnitt 9).

#### Die Identitaet einer Datei - der Name einer Mod ist nicht der Name einer Datei

Das ist die Regel, an der die meisten Fehler passieren, und sie hat zwei Seiten:

* **Ein Eintrag ohne `target` erlaubt die ganze Mod.** Jede Datei dieser Mod ist erlaubt -
  die Baustufe, die der Launcher liefert, und alles, was sich so nennt.
* **Ein Eintrag mit `target` erlaubt genau diese Datei.** Der offizielle Pack liefert fuer
  jede Minecraft-Version eine andere Baustufe: `sodium-WpLMZKBh.jar` fuer 26.3 und
  `sodium-Q5eO2uNw.jar` fuer 26.4. Das ist **dieselbe** Datei.

**Wann zwei Namen dieselbe Datei meinen.** Der Name einer Datei sagt am Ende, was er
enthaelt. Der Client vergleicht die Namen nach drei Regeln:

| Was sich unterscheidet | Beispiel | Dieselbe Datei? |
| --- | --- | --- |
| nichts | `sodium-WpLMZKBh.jar` | ja |
| nur die Endung | `sodium.jar` und `sodium.jar.disabled` | ja |
| nur die **Version** | `sodium-0.6.0.jar` und `sodium-0.7.0.jar` | ja |
| nur die **Baustufe** | `sodium-WpLMZKBh.jar` und `sodium-Q5eO2uNw.jar` | ja |
| nur die **Build-Nummer in der Mitte** | `nrc-client-26.4.6297484-working+fabric.26.3.jar` und `nrc-client-26.4.6351046-working+fabric.26.3.jar` | ja |
| ein **Wort** | `sodium-evil.jar` und `sodium-WpLMZKBh.jar` | **nein** |
| die **Form** | `sodium.jar` und `sodium-WpLMZKBh.jar` | **nein** |

* Eine **Version** ist ein Teil, der mit einer Ziffer beginnt: `0.6.0`, `26.3`.
* Eine **Baustufe** ist ein Teil aus **genau acht Zeichen** mit gemischten Gross- und
  Kleinbuchstaben - so sehen die Build-Ids von Modrinth aus (`WpLMZKBh`, `Q5eO2uNw`,
  `kyy7dbrZ`). Ein Wort ist **keine** Baustufe: `client` in `nrc-client` ist ein Wort,
  und `evil` in `sodium-evil` auch.
* Bei der **Build-Nummer in der Mitte** bleiben die Buchstaben an ihrer Stelle; nur die
  Ziffern sind frei. Die Mods des offiziellen Packs tragen sie dort, weil sie aus dem
  Maven-Repo des Launchers kommen.

**Die Form muss auf beiden Seiten gleich sein.** `sodium.jar` ist **nicht**
`sodium-WpLMZKBh.jar`: der nackte Name sagt nichts ueber den Inhalt. Sonst koennte ein
Cheat-Client den einfachsten Namen nehmen (`sodium.jar`) und waere die erlaubte Datei.

**Eine Datei, die sich nur so nennt, ist eine andere Datei.** Sie gilt nicht als die
erlaubte Datei: ein Cheat-Client, der sich `sodium` nennt und im Mods-Ordner des Spielers
liegt, wird als Verletzung gemeldet wie jeder andere Fund - er wird nicht deshalb
geschont, weil die offizielle Sodium in der Allowlist steht. Ob eine Datei erlaubt ist,
entscheidet allein der Eintrag, der zu ihr passt - nach Name, ID und Dateiname nach den
Regeln oben. **Wo die Datei liegt und wer sie hingelegt hat, entscheidet nichts**, und
das `owner`-Feld eines Eintrags liest die Pruefung nicht. Eine Datei im Mod-Cache des
Launchers, die die Allowlist nicht nennt - etwa eine Mod, die der Spieler ueber den
eingebauten Mod-Downloader (Modrinth/CurseForge) installiert hat - ist eine Verletzung
wie eine im Mods-Ordner. Der Pfad allein kann einen Launcher-Fund und einen Spieler-Fund
im selben Cache nicht unterscheiden; die Allowlist muss die Mod nennen, sonst gilt sie
als nicht erlaubt.

**Die Regel ist absichtlich streng.** Eine Datei, die der Client nicht erkennt, wird
**gemeldet** - das ist eine Beschwerde, kein Verlust. Andersherum wuerde eine Datei
durch die Allowlist rutschen, ohne als erlaubt erkannt oder als Verletzung gemeldet zu
werden. Wenn der Administrator
nach einem Update des offiziellen Packs eine Meldung ueber alle Mods sieht, ist die
Allowlist veraltet und muss neu erzeugt werden.

**Was der Server daraus macht:** Der Server arbeitet mit denselben Regeln. Er rechnet
nach, was in der Allowlist steht, und vergleicht es mit dem Report des Clients - er
uebernimmt nichts aus der Behauptung des Clients. Eine Datei, die die Allowlist nicht
nennt, ist auch fuer den Server eine Verletzung, wo immer sie liegt. Ein Besitzer wird
im Report gar nicht mehr gemeldet; die `owner`-Angabe eines Eintrags ist reine
Dokumentation fuer Menschen und steht nicht zur Entscheidung.

**Was der Client mit dem Fund macht:** Er meldet ihn - und aendert **keine** Datei. Eine
gefundene Datei wird nie geloescht und nie umbenannt. Beim Start zeigt der Client einen
schliessbaren Warnbildschirm mit jedem Verstoss: der Art, der Datei, dem erwarteten
und dem gefundenen Zustand und einem Hinweis, woher die erlaubte Datei kommt. Beitreten
kann der Spieler erst, wenn alles passt; nach seiner Aenderung prueft der Knopf
**"Erneut pruefen"** von selbst nach. Der Report an den Server traegt dieselben
Verstoesse, und der Server wirft den Spieler hinaus (Abschnitt 10).

* **`owner`** - dokumentiert nur, woher die Datei kommt. Drei Werte:
  * `modpack` (Vorgabe): die Datei gehoert zum ModPack. Der Client laedt sie **nicht** -
    `file` und `url` des Eintrags dokumentieren die erlaubte Datei, geprueft wird die
    Datei im Spiel.
  * `launcher`: der **Launcher des Spielers** liefert die Datei (Mod-Cache des
    offiziellen Launchers, dessen eigener Mod-Ordner, `fabric.addMods`). Der Client
    laedt sie nicht und ersetzt sie nicht - der Launcher darf sie jederzeit
    aktualisieren. Geprueft wird sie trotzdem wie jede andere Datei: nach dem Namen,
    und nach `version` und `sha256`, wenn der Eintrag sie nennt.
  * `player`: der **Spieler** hat die Datei selbst hingelegt (von Hand, ueber den
    Mod-Installer oder den eingebauten Mod-Downloader des Launchers). Auch sie wird
    geprueft wie jede andere - der Besitzer schuetzt vor nichts und belastet nichts.
* **Nicht gelistete Mods werden gemeldet - vom Client und vom Server.** Die Allowlist
  allein entscheidet, ob eine Datei erlaubt ist; der Ordner, aus dem sie kommt, und die
  angegebene Herkunft entscheiden nichts:
  * **Der Mod-Cache des Launchers macht keine Mod erlaubt.** Der offizielle Launcher
    laedt die Mods des offiziellen Packs in seinen Mod-Cache - und die Mods, die der
    Spieler mit dem eingebauten Mod-Downloader installiert, in denselben Cache und in
    dieselbe Listendatei (`fabric.addMods`). Der Pfad allein kann die beiden nicht
    unterscheiden, und die Pruefung versucht es gar nicht erst: **steht die Mod nicht in
    der Allowlist, ist sie eine Verletzung** - mit dem Grund "ist nicht auf der
    Allowlist". Vor dieser Regel wurde eine so installierte Mod stillschweigend
    akzeptiert: sie wurde nie geprueft, nie gemeldet und stand nie im Report an den
    Server.
  * **Jede Datei wird gleich behandelt, egal, wem sie gehoert.** Nennt der Eintrag
    `version` oder `sha256` und weicht die installierte Datei ab, ist das ein Verstoss -
    auch bei einer Datei des Launchers, die der Client nicht anfassen darf und nicht
    anfasst. Fehlt eine genannte Datei (und ist der Eintrag nicht `optional`), ist das
    ebenfalls ein Verstoss: der Hinweis nennt die Datei, den Ordner und die erwartete
    Version und - woher der Eintrag sie kennt - die Adresse oder den Dateipfad, von wo
    der Spieler sie bekommt. Installieren tut der Client sie nicht; das macht der
    Spieler (oder der Launcher, der sie ohnehin liefert).
  * **Der Besitz der Installation** (Java-Runtime, Bibliotheken des Loaders, Agenten des
    Systems) wird nie als Verletzung gemeldet. Der Client fasst diese Dateien nicht an.
  * Ausgenommen sind nur `secureclientadditions` (die Mod selbst) und `fabric-api` /
    `fabricloader` - sie gehoeren zur Installation.
* **Dateinamen mit Versionssuffix** werden ebenfalls erkannt: `sodium-0.6.0.jar` passt auf
  den Eintrag `name: "sodium"`.
* **`blockedKeywords`** - Keywords, die in ID **oder** Name einer Mod vorkommen. Eine so
  benannte Mod ist immer verboten - auch wenn sie auf der Allowlist steht.
  Praktisch fuer bekannte Cheat-Clients. Eine so benannte Mod ist immer ein Verstoss;
  geloescht wird von ihm nichts - die Datei bleibt liegen, der Spieler muss sie selbst
  entfernen.
* **`restoreMissingFiles`** - historisches Feld. Es wird noch gelesen, hat aber
  **keine Wirkung mehr**: der Client stellt keine Datei wieder her, weil er keine Datei
  laedt oder ersetzt. Eintraege duerfen es weglassen; es schadet nichts, wenn es steht.
* **`kickOnNotAllowedMod`** - wenn `true` (Vorgabe), entfernt der **Server** einen Spieler,
  dessen Report Verstoesse gegen die Allowlist enthaelt. Das ist der Hebel, mit dem der
  Server die Allowlist durchsetzt - der Client selbst aendert keine Datei, er meldet nur.
  **`false` setzen, wenn das offizielle NoRisk-Pack ein Mod
  bekommen hat, das die Allowlist noch nicht kennt:** dann werden die Spieler nur gemeldet
  und nicht entfernt, bis die Allowlist neu erzeugt wurde. Der Wert steht in der
  Allowlist-Datei, nicht in `main.json`.

### Agenten und Injektionen

Die Liste `agents` ist die einzige Stelle, an der ein Java-Agent erlaubt werden kann. Ein
Eintrag erlaubt den Agenten, wenn sein **Dateiname** zum `name` passt; mit `sha256` wird
zusaetzlich die Datei selbst geprueft.

Der Client prueft mehr als nur die Agenten:

* **Agenten** aus `-javaagent:`, `-agentpath:` und `-agentlib:`.
* **JVM-Injektionen**: `-Xbootclasspath`, `--patch-module`, `-Djava.system.class.loader=`,
  `-Djava.security.manager=`, `-XX:OnError=`, `-XX:OnOutOfMemoryError=`, `-Dlog4j2.configurationFile=`
  sowie Optionen aus den Umgebungsvariablen `JDK_JAVA_OPTIONS`, `JAVA_TOOL_OPTIONS` und
  `_JAVA_OPTIONS`.
* **Klassenpfad-Eintraege** aus `CLASSPATH`, die im Spielverzeichnis liegen.

Diese Injektionen lassen sich nicht aus einer Datei entfernen - sie stehen in der Kommandozeile
oder in der Umgebung, und ein Agent laeuft bereits im Prozess, wenn der Client startet. Der
Client kann sie deshalb nicht entfernen und aendert daran nichts: ein nicht erlaubter Agent
ist ein **Verstoss wie jeder andere**. Der Warnbildschirm beim Start nennt ihn, der
Beitritts-Bildschirm blockiert den Beitritt, und der Server wirft den Spieler hinaus, dessen
Report eine nicht erlaubte Injection nennt. Entfernen muss der Spieler die Angabe selbst -
in den Startoptionen des Launchers. Das Spiel **startet** dabei weiter; gestoppt wird es
durch einen Agenten-Fund nicht.

**Wichtig:** Ein Agent, der ausserhalb des Spielverzeichnisses liegt, ist eine Angabe der
Installation (zum Beispiel des Launchers) - als solcher wird er nicht als Verstoss gemeldet.
Soll ein Agent erlaubt sein, gehoert er mit echtem SHA-256 in `agents`.

Zusaetzlich schliesst der Client beim Start den Sockel des Attach-Mechanismus der JVM. Damit
kann von aussen kein Agent mehr in das laufende Spiel geladen werden. Preis: `jcmd` und
`jstack` funktionieren auf dem Spiel danach nicht mehr.

### Resource Packs und Shader

Die Liste `resourcePacks` und die Liste `shaders` werden **nach dem Dateinamen** geprueft:
der Eintrag `name` muss der Name der Datei sein, zum Beispiel `Complementary.zip`. Der Titel
des Packs ist egal.

* **Shader**: geprueft wird **jede** Datei im Ordner `shaderpacks/` des Spielverzeichnisses.
* **Resource Packs**: geprueft wird **jede** ZIP-Datei im Ordner `resourcepacks/` des
  Spielverzeichnisses - **auch wenn sie gar nicht ausgewaehlt ist**. Ein Pack, das nur im
  Ordner liegt, kann jederzeit eingeschaltet werden und waere dann im Spiel, ohne dass der
  Server etwas davon weiss.

Ob ein Pack im Spiel gerade **ausgewaehlt** ist, entscheidet nichts: geprueft wird, was im
Ordner liegt. Kopiert der Spieler ein erlaubtes Pack nur in den Ordner, ohne es zu
aktivieren, ist es erlaubt; liegt ein nicht erlaubtes Pack im Ordner, ist es ein Verstoss -
auch wenn es nie eingeschaltet wurde.

**Die Packs, die der Server schickt, werden nicht geprueft.** Sie liegen im Ordner
`downloads/` des Spiels und gehoeren dem Server, nicht dem Spieler: ein Server, der ein
Pack schickt, darf nicht durch die Pruefung eines Clients kaputtgemacht werden. Kopiert ein
Spieler ein Server-Pack in den Ordner `resourcepacks/`, ist es eine Datei des Spielers - und
dann wird sie geprueft wie jede andere.

**Die beiden Listen sind Positivlisten.** Steht ein Shader nicht in der Liste, ist er nicht
erlaubt und wird als Verstoss gemeldet. Eine **leere** Liste heisst deshalb: in dieser
Kategorie ist **nichts erlaubt**. Das gilt nur, wenn die Allowlist wirklich gelesen wurde -
ist das Repository nicht erreichbar, wird nichts geprueft. Der Unterschied zwischen "leer"
und "nicht gelesen" ist wichtig: eine nicht gelesene Allowlist darf keine Datei als
Verstoss melden, nur weil die Liste fehlt.

**Gemeldet heisst nicht entfernt.** Eine Datei wird vom Client nie umbenannt und nie
geloescht; sie bleibt liegen, bis der Spieler sie selbst entfernt oder deaktiviert. Der
Warnbildschirm sagt ihm, welche Datei es ist und wie er sie bekommt (mit dem `file` aus
dem Eintrag: die erlaubte Datei liegt im Repository). Fruehere Versionen des Clients
haben nicht erlaubte Shader und Resource Packs in `<name>.zip.disabled` (bzw.
`<name>.disabled`) umbenannt; diese Umbenennung gibt es nicht mehr.

Die Liste der **Mods** ist die Ausnahme: dort heisst eine leere Liste "es wird nichts
geprueft". Waere sie auch dort eine Positivliste, wuerde eine leere Allowlist jede Mod als
Verstoss melden - auch die Mods des ModPacks selbst. Das Spiel waere dann fuer jeden
Spieler unbenutzbar, und die Pruefung haette keinen Cheat gefunden, sondern die
Installation fuer kaputt erklaert.

### Der mods-Ordner

Der Client sucht die Mods **nicht** in `<Spielverzeichnis>/mods`, sondern in dem Ordner, den
der Loader wirklich benutzt. Der Loader kann mit der System-Eigenschaft `fabric.modsFolder`
auf einen anderen Ordner zeigen - der offizielle NoRisk-Launcher macht genau das
(`<Instanz>/mods/nrc-<Version>-fabric`). Mods aus `fabric.addMods` werden ebenfalls beruecksichtigt.

Das ist nur eine Information fuer das Verstaendnis: die Allowlist nennt Mods ueber ihren
Namen und ihre ID, nicht ueber ihren Pfad. Wer eine Mod in einem anderen Ordner installiert,
falsch herum - sie wird trotzdem erkannt.

**Woher die Mods im offiziellen Launcher kommen.** Der offizielle NoRisk-Launcher laedt
jede Mod **einmal** in seinen eigenen Mod-Cache und laesst den Loader sie von dort lesen:

| Mod | Ort | Wie der Loader sie bekommt |
| --- | --- | --- |
| Mods des offiziellen Packs | Mod-Cache des Launchers | `fabric.addMods` |
| Mods des ModPacks (`.noriskpack`) | `<Instanz>/mods/*.jar` | `fabric.addMods` |
| Mods, die der Spieler selbst hinlegt | `<Instanz>/mods/*.jar` | `fabric.addMods` |
| Mods aus dem **Mod-Installer** des Launchers | `<Instanz>/mods/*.jar` | `fabric.addMods` |
| der Ordner `nrc-<Version>-fabric` | `<Instanz>/mods/nrc-<Version>-fabric` | `fabric.modsFolder` |

Der Launcher laedt die lose JARs aus `<Instanz>/mods` **ohne jede Pruefung** - sie sollen
sich wie eine Mod verhalten, die der Spieler selbst hinzugefuegt hat. Der Client ist damit
das einzige, was einen Cheat-Client in diesem Ordner aufspueren kann.

**Die Liste des Launchers enthaelt beides.** Die Meta-Datei, die der Launcher mit
`fabric.addMods` uebergibt, enthaelt die Mods aus dem Cache des Launchers **und** die
Mods des Spielers aus `<Instanz>/mods` — in einer einzigen Liste. Die Liste allein kann
die beiden nicht unterscheiden; das kann nur der **Pfad**:

* Der Mod-Cache des Launchers liegt **ausserhalb** des Spielverzeichnisses
  (`<Launcher-Daten>/mod_cache` neben `<Launcher-Daten>/profiles`).
* `<Instanz>/mods` liegt **innerhalb** des Spielverzeichnisses.

Der Client wertet deshalb **jede** Datei der Liste - und entscheidet allein an der
Allowlist, ob sie erlaubt ist. Der Pfad ist nur eine Information: eine Datei der
Launcher-Liste, die im Spielverzeichnis liegt, wird gegen die Allowlist geprueft wie eine
aus dem Mod-Cache. Keine der beiden wird geschont, weil der Pfad "Launcher" sagt, und
keine wird belastet, weil der Pfad "Spieler" sagt. Wer Mods aus dem Cache stillschweigend
durchliesse, liesse genau die Mods durch, die der Spieler ueber den Mod-Downloader
geholt hat - in demselben Cache, in derselben Liste.

**Der Client fasst keine Datei an.** Der Launcher nimmt nur Dateien, deren Name auf
`.jar` endet (`collect_instance_root_mods`) - fruehere Versionen des Clients haben nicht
erlaubte Mods deshalb in `<name>.jar.disabled` umbenannt, damit der Launcher sie beim
naechsten Start nicht mehr laedt. Diese Umbenennung gibt es nicht mehr: der Client
meldet den Verstoss mit Datei und Ordner, und der Spieler entfernt die Datei selbst
oder schaltet sie im Launcher ab. Eine liegen gebliebene `<name>.jar.disabled` laedt
der Launcher weiterhin nicht - sie ist toter Bestand auf der Platte, kein Verstoss und
kein Fund.

**Der Mod-Installer des Launchers ist dasselbe.** Eine Mod, die der Spieler ueber den
Mod-Installer hinzufuegt, landet im flachen `<Instanz>/mods` und wird von dort geladen.
Sie wird gegen die Allowlist geprueft wie jede andere Mod: steht sie nicht darin, meldet
der Client sie als Verstoss, und der Server wirft den Spieler hinaus. Geloescht wird
nichts; der Spieler entfernt die Datei selbst - der Hinweis im Warnbildschirm nennt
ihm Datei und Ordner.

**Zwei Kopien derselben Mod verhindern den Start des Spiels.** Deshalb installiert der
Client **keine** Datei selbst - weder eine mit `owner: "launcher"` noch eine ohne
Besitzer: was im Spiel laeuft, hat der Launcher oder der Spieler hingelegt, und genau
das prueft der Client. Ein Eintrag mit `file` oder `url` liefert also nie eine zweite
Kopie ins Spiel. (Die einzige Ausnahme ist die Mod selbst, deren JAR das
Selbst-Update ersetzt, statt eine zweite abzulegen.)

**Die Mod selbst aktualisiert sich auch dann**, wenn sie der Launcher aus dem Mods-Ordner
der Instanz geliefert hat: der Client ersetzt die Datei, aus der er selbst geladen wurde,
wenn sie der Loader auch liest. Ein Mod aus einer Entwicklungsumgebung wird nie angefasst.

**Ein Ordner reicht nicht.** Die Mods des Spiels liegen beim offiziellen Launcher im
Mods-Ordner der Instanz, die Mods des Loaders in einem eigenen Ordner darunter. Beide
Ordner zaehlen als "hier kann der Spieler eine Mod hingelegt haben". Eine Datei, die sich
`minecraft` oder `java` nennt, wird deshalb **geprueft**, wenn sie in einem dieser Ordner
liegt - sie wird nur dann verschont, wenn sie zur Installation gehoert (das Spieljar liegt
in den Bibliotheken des Launchers).

### Die `.noriskpack` - der Export sitzt im offiziellen Launcher

Der offizielle Launcher kann ein Profil **selbst** als `.noriskpack` exportieren. Es gibt
**kein** eigenes Export-Werkzeug, das man bauen muesste: Profil im Launcher oeffnen, als
`.noriskpack` exportieren, fertig. Der Import liegt im selben Programm - er liest
`profile.json` und entpackt `overrides/…` in den Instanzordner.

Die Datei ist ein **ZIP** mit zwei Sorten Eintraegen:

| Eintrag | Inhalt |
| --- | --- |
| `profile.json` | die Profildaten, bereinigt: ohne absolute Pfade, ohne JVM-Argumente, ohne Konto |
| `overrides/<pfad>` | die **ausgewaehlten** Dateien, relativ zum Instanzordner |

**Zwei Exportarten, und der Unterschied ist wichtig:**

| Art | Was drin ist |
| --- | --- |
| normal | nur die ausgewaehlten Dateien des Profils. Die Mods des offiziellen Packs im verwalteten Ordner `mods/nrc-*/…` sind **nicht** dabei - der Launcher liefert sie ohnehin aus seinem Mod-Cache. |
| Support | zusaetzlich die Mods des verwalteten Ordners. Textdateien werden dabei maskiert, damit keine Kontodaten im Archiv landen. |

Fuer das ModPack ist die **normale** Exportart richtig: die `.noriskpack` enthaelt dann nur
die Mods des Administrators. Zwei Dinge sind dabei leicht falsch gedacht:

* Der Export nimmt **nur Dateien auf, die ausgewaehlt wurden.** Eine Datei, die nicht
  ausgewaehlt ist, kommt nicht ins Archiv - sie fehlt danach auf dem Spielrechner.
* Der **gewaehlte Dateiname** wird zum `overrides/`-Pfad. Ein Mod landet also als
  `overrides/mods/<name>.jar` im Archiv und nach dem Import als `<Instanz>/mods/<name>.jar`.
* Beim Import wird jeder Pfadbestandteil **entschaerft**: `..`, `.`, ein Wurzelverzeichnis und
  ein Laufwerkspraefix fallen weg, der Rest wird bereinigt. Ein Archiv kann also nicht aus dem
  Instanzordner heraus schreiben - aber es kann **umbenennen**, und dann passt der Name im
  Spiel nicht mehr zum Namen in der Allowlist.

**Was das fuer die Allowlist heisst:** Die Mods aus `overrides/mods/…` sind die Mods des
ModPacks. Sie kommen ueber den Import der `.noriskpack` in die Instanz - also
`"owner": "launcher"` **mit** `version` und `sha256`, festgenagelt. Sie brauchen **kein**
`file`: die Datei gehoert in die `.noriskpack`, nicht ins ModPack-Repo, und der Client
laedt ohnehin keine Datei nach.

**Der Beleg fuer die Herkunft - und warum der Pfad nicht reicht.** Im Mods-Ordner der
Instanz liegen die Mods des Administrators **und** die Mods, die ein Spieler von Hand
abgelegt hat. Der Pfad kann die beiden nicht unterscheiden. Das `owner`-Feld entscheidet
zwar nichts an der Pruefung, aber es dokumentiert fuer jeden Leser der Allowlist, woher
eine Mod kommt - eine geratene Angabe wuerde Menschen in die Irre fuehren und dem
Administrator verschleiern, dass er selbst entscheiden muss. Geraten wird deshalb nicht:

Deshalb gibt es zwei Wege, und der zweite ist der belegte:

| Weg | Was er tut | Wann |
| --- | --- | --- |
| `scripts/generate_allowlist.py --noriskpack <datei>` | liest `overrides/mods/` aus dem Archiv, markiert die Mods **dieser** Namen als `"owner": "launcher"` und alle anderen Mods des Mods-Ordners als `"owner": "player"` | der Administrator hat die `.noriskpack` |
| die Seite **"Modpack"** im Admin-Menue (Minus-Taste), **mit** der `.noriskpack` im Spielverzeichnis | liest `overrides/mods/` aus dem Archiv und markiert die Mods **dieser** Namen als `"owner": "launcher"`, festgenagelt mit SHA-256 und Version | der Administrator legt seinen Export in den Spielordner und erzeugt den Entwurf im Spiel |
| die Seite **"Modpack"** im Admin-Menue (Minus-Taste), **ohne** die `.noriskpack` | schreibt einen fertigen, festgenagelten Eintrag mit `"owner": "player"` - und sagt im Hinweis, dass die Herkunft zu pruefen ist (eigene Mod, Pack-Mod oder Spielermod) | der Administrator arbeitet im Spiel, hat das Archiv nicht zur Hand |

Ohne den Beleg wird **nicht** geraten: der Entwurf nennt den Spieler als Besitzer und
weist den Administrator im Hinweis darauf hin, was er zu pruefen hat - denn der Eintrag
ist damit **fertig und erlaubt die Mod fuer alle Spieler**, auch wenn sie eine Mod ist,
die nur ein Spieler geholt hat. Der Hinweis ist die einzige Stelle, die diese
Entscheidung sichtbar macht. Der Beleg kann im Spiel entstehen: wer die `.noriskpack`
in das Spielverzeichnis legt, bekommt im Entwurf dieselben `launcher`-Eintraege wie mit
`scripts/generate_allowlist.py --noriskpack`.

### Mods ohne `sha256`

Ein Eintrag **ohne** `sha256` erlaubt die Mod, prueft aber nur den Namen. Das ist praktisch,
wenn sich der Hash bei jedem Update aendert - dann aber muss `version` stimmen.

### Die Mods des offiziellen Produktionspacks

Die Allowlist des Produktionspacks (`norisk-prod` aus
<https://github.com/NoRiskClient/nrc-configs>) besteht fuer **Minecraft 26.3 mit Fabric**
aus genau diesen 25 Mods:

| Mod-ID | Anzeigename | Quelle | Build im Pack |
| --- | --- | --- | --- |
| `nrc-abstraction` | nrc-abstraction | norisk | `26.4.6363223-working+fabric.26.3` |
| `nrc-animations` | nrc-animations | norisk | `26.4.6351046-working+fabric.26.3` |
| `nrc-client` | nrc-client | norisk | `26.4.6297484-working+fabric.26.3` |
| `nrc-compat` | nrc-compat | norisk | `26.4.6362834-working+fabric.26.3` |
| `nrc-cosmetics` | nrc-cosmetics | norisk | `26.4.6349411-working+fabric.26.3` |
| `nrc-friends` | nrc-friends | norisk | `26.4.6297484-working+fabric.26.3` |
| `nrc-mcreal` | nrc-mcreal | norisk | `26.4.6297484-working+fabric.26.3` |
| `nrc-minigames` | nrc-minigames | norisk | `26.4.6297484-working+fabric.26.3` |
| `nrc-owolib` | nrc-owolib | norisk | `26.4.6335919-working+fabric.26.3` |
| `nrc-voicechat` | nrc-voicechat | norisk | `26.4.6297484-working+fabric.26.3` |
| `nrc-mini` | nrc-mini | norisk | `26.4.5916041-working+fabric.26.3` |
| `nrc-standalone` | nrc-standalone | norisk | `26.4.5916041-working+fabric.26.3` |
| `sodium` | Sodium | modrinth | `WpLMZKBh` |
| `fabric-language-kotlin` | Fabric Language Kotlin | modrinth | `SKW1BTL3` |
| `fabric-api` | Fabric API | modrinth | `LEklt8GT` |
| `immediatelyfast` | ImmediatelyFast | modrinth | `3MP9UR23` |
| `ferrite-core` | FerriteCore | modrinth | `d5ddUdiB` |
| `lithium` | Lithium | modrinth | `xS0Q8LSi` |
| `cloth-config` | Cloth Config API | modrinth | `fg2uyxOW` |
| `simple-voice-chat` | Simple Voice Chat | modrinth | `OLnMVWXy` |
| `modmenu` | Mod Menu | modrinth | `kyy7dbrZ` |
| `3dskinlayers` | 3D Skin Layers | modrinth | `gjM2TO0L` |
| `shulkerboxtooltip` | Shulker Box Tooltip | modrinth | `Cj9VEeGt` |
| `waveycapes` | WaveyCaps | modrinth | `HzJI5xeL` |
| `appleskin` | AppleSkin | modrinth | `PHjDtQay` |

Die Mods `nrc-mixin-bootstrap` und `optifine` gehoeren zwar zum Pack, gibt es aber nur fuer
Minecraft 1.7.10 bis 1.12.2 - fuer 26.3 sind sie nicht relevant.

Die frueheren Mods `entityculling` und `moreculling` hat NoRisk am 2026-12-14 aus dem
**Produktionspack** genommen - sie stehen deshalb nicht mehr in der Allowlist. In den
Sonderpacks `verity-nexus`, `verity-minigame`, `twitch-integration` und
`nrc-nightly-cleanup` sind sie noch enthalten; fuer das offizielle Produktionspack zaehlen
sie nicht. Wer sie in einer aelteren Instanz noch installiert hat, bekommt sie als
Verletzung gemeldet.

Die Mods `nrc-mini` und `nrc-standalone` gehoeren zu den Packs `noriskclient-mini`
beziehungsweise `noriskclient-standalone`, die jeweils nur diese eine Mod installieren.
Beide sind offizielle NoRisk-Mods und stehen deshalb in derselben Tabelle - sonst wuerde
ein Spieler mit einem dieser Packs seine Mod als Verletzung gemeldet bekommen.

Die IDs und Anzeigenamen sind die aus dem offiziellen Pack. Die Spalte `Build` ist die
Version, die der offizielle Launcher fuer diese Minecraft-Version benutzt. Bei den Mods von
Modrinth ist das die Modrinth-Version-ID.

**Diese Mods stehen in der Allowlist ohne `sha256` und ohne `version`.** Sie liefert der
offizielle Launcher, und zwar je nach Loader und Minecraft-Version eine **andere
Baustufe**. Ein Hash aus dem 26.3/Fabric-Build passt bei einem Spieler mit einer anderen
Version nicht - der Client wuerde bei jedem Spieler eine Abweichung melden, obwohl
niemand etwas ausgetauscht hat. Der Eintrag erlaubt die Mod also nach dem **Namen**.

Wer die Mods des offiziellen Packs festnageln will, muss das **bewusst** tun: dann wird
eine ausgetauschte JAR gemeldet, aber auch jede andere Baustufe des Launchers. Das lohnt
sich nur, wenn alle Spieler dieselbe Minecraft-Version **und** denselben Loader benutzen.
Die Mods des Administrators (aus der `.noriskpack`) stehen dagegen **festgenagelt** in der
Allowlist - die Baustufe steht dort nicht zur Wahl.

**Die Spalte `Build` gehoert NICHT in das Feld `version` der Allowlist.** Sie ist die
Build-ID des offiziellen Launchers, nicht die Version der Mod. Der Client vergleicht
`version` mit der Version aus dem `fabric.mod.json` der installierten Mod - dort steht
etwa `0.6.0+mc1.21.8`, nicht `WpLMZKBh`. Eine solche Angabe wuerde als Verletzung gelten
und die Mod bei jedem Spieler melden. In der Allowlist gehoert darum entweder **keine** Version hinein
(dann prueft der Client nichts) oder die Version, die wirklich aus dem JAR gelesen wurde.

`scripts/generate_allowlist.py` loest genau diese Liste auf und laedt die JARs dazu, sodass
in der Allowlist auch `version`, `sha256` und `url` stehen. Die **Adressen** der Mods stehen
in der Allowlist, nicht die JARs selbst - siehe Abschnitt 8. Das offizielle Pack enthaelt
**keine** Resource Packs und **keine** Shader.

---

## 5. `allowed-usernames.json` - Benutzernamen ohne Pruefungen

```json
{
  "usernames": [
    "Sample_Craft"
  ]
}
```

Auch ein reines JSON-Array (`["Sample_Craft"]`) wird gelesen.

**`Sample_Craft` ist der fest eintragene Administrator** und darf aus diesem Grund nicht
entfernt werden. Weitere Ausnahmen duerfen ergaenzt werden.

Diese Benutzernamen werden von **allen** Pruefungen und Blockaden ausgenommen:

* keine Allowlist-Pruefung (Mods, Shader, Resource Packs),
* keine Injection-Pruefung,
* kein Reset, kein Neustart,
* kein Ban- und kein Deaktivierungs-Screen - weder der Server schickt ihn, noch zeigt
  der Client ihn,
* der Server entfernt sie **nicht**, auch wenn sie keine Mod installiert haben,
* die NoRisk-Module dieser Spieler werden **nicht** abgeschaltet.

Der Vergleich ist case-insensitiv.

**Nicht** von der Ausnahme erfasst sind drei Dinge, weil sie keine Pruefungen sind:

* `/sc close <Spieler>` - der Server kann das Spiel auch eines ausgenommenen Spielers
  schliessen, das ist eine Handlung des Admins und keine automatische Pruefung.
* Die erzwungenen Config-Dateien aus `forced-configs/` und das Feld
  `restoreMissingFiles`: der Client wendet beides nicht mehr an (Abschnitt 9 und
  Abschnitt 4) - fuer niemanden, also auch nicht abhaengig vom Benutzernamen.

---

## 5a. `admins.json` - Administratoren des Servers

Die Datei `allowed-usernames.json` befreit einen Spieler von den **automatischen
Pruefungen**. Sie sagt aber nichts darueber, wer auf dem Server **handeln** darf - ein
Spieler schliessen, ein ModPack deaktivieren, die Liste der Online-Spieler sehen. Das
steht in `admins.json`:

```json
{
  "admins": [
    {
      "uuid": "069a79f4-44e9-4726-a5be-fca90e38aaf5",
      "username": "Sample_Craft"
    }
  ]
}
```

* **`uuid`** - die UUID des Kontos. Sie ist der eigentliche Nachweis. Ein Name kann
  von einem anderen Spieler genommen werden (auf einem Server im Offline-Modus darf
  jeder jeden Namen benutzen, und Mojang gibt einen Namen nach einer Aenderung
  zurueck) - die UUID gehoert zum Konto und kann niemandem weggenommen werden.
* **`username`** - optional. Nur der Name, der dem Administrator angezeigt wird. Er
  wird **nicht** als Nachweis benutzt.

Auch ein reines JSON-Array ist moeglich:

```json
[ "069a79f4-44e9-4726-a5be-fca90e38aaf5" ]
```

Die UUID darf mit oder ohne Bindestriche geschrieben werden - der Vergleich ignoriert
sie.

**Wichtig:** Ein Eintrag **ohne** `uuid` wird nur ueber den Namen erkannt. Das ist
schwaecher: der Name kann von einem anderen Spieler benutzt werden. Der Server
schreibt dann eine Warnung in sein Log. Fuern echte Administratoren gehoert deshalb
immer die UUID in die Datei.

**Leere Liste heisst: niemand darf handeln.** Eine Datei, die nicht gelesen werden
kann, ist ebenfalls eine leere Liste - nicht "alle duerfen".

Die Rechte aus `admins.json` gelten fuer die **Server**-Aktionen. Das lokale
Admin-Menue des Clients (Minus-Taste) zeigt die Daten des Clients: welche Mods geladen
sind, was die Pruefung gefunden hat und was ein Report an den Server melden wuerde. Es
aendert keine Datei - umbenannt wird nichts, also gibt es auch nichts zurueckzuholen.

**Das Admin-Menue oeffnet nicht fuer jeden.** Es zeigt, welche Mods geladen sind und
was der Server ueber den Spieler bekommen wuerde - das sind Angaben ueber die Maschine
des Spielers. Duerfen oeffnen es nur:

* die Spieler aus `allowed-usernames.json` - sie sind von den Pruefungen ausgenommen
  und sehen deshalb den Zustand ihrer eigenen Maschine;
* die Administratoren aus `admins.json` - sie entscheiden, was der Server mit einer
  Meldung macht. Erkannt werden sie **ueber die UUID**; der Name reicht nur, wenn die
  Liste ueberhaupt keine UUID nennt;
* der Besitzer der Maschine, wenn er die Pruefungen auch fuer sich laufen laesst
  (`checksForMe` in `admin.json` neben dem Cache der Mod - das ist eine lokale Datei,
  die nur der Besitzer der Maschine schreiben kann).

Fuer alle anderen bleibt das Menue zu. Sie sehen eine kurze Meldung, **keinen** Inhalt.
Laesst sich die Konfiguration des ModPacks nicht lesen, bleibt das Menue ebenfalls zu:
ohne die Listen der ausgenommenen Spieler und der Administratoren laesst sich niemand
erkennen.

---

## 6. `disabled-norisk-functions.json` - NoRisk-Module deaktivieren

Der NoRisk Client (<https://norisk.gg>) ist ein **Utility-Client** mit Kosmetik, Emotes,
Animationen und Komfortmodulen - er ist **kein Hack-Client**. Es gibt deshalb keine
Funktionen wie "Kill Aura" oder "Reach", sondern **Module**:

```json
{
  "functions": [
    "ZoomModule",
    "FreeLookModule"
  ]
}
```

Auch ein reines Array (`["ZoomModule"]`) wird gelesen.

Erlaubt sind die Module aus der Enum `gg.norisk.core.payloads.models.Modules` der
offiziellen [NoRisk Server API](https://github.com/NoRiskClient/nrc-server-api):

| Enum | Modul |
| --- | --- |
| `FOV_CHANGER` | FovChanger |
| `FULL_BRIGHT` | FullBright |
| `ZOOM` | Zoom |
| `FREE_LOOK` | FreeLook |
| `NO_FOG` | NoFog |
| `ARROW_TRAIL` | ArrowTrail |
| `PACK_TWEAKS` | PackTweaks |
| `ITEM_MODEL` | ItemModel |
| `AUTO_TEXT` | AutoText |
| `ITEM_HIGHLIGHTER` | ItemHighlighter |
| `TNT_TIMER` | TntTimer |
| `WEATHER_CHANGER` | WeatherChanger |
| `TIME_CHANGER` | TimeChanger |

Es darf der Name des Moduls (`ZoomModule`) oder der Name der Enum (`ZOOM`) angegeben
werden. Gross-/Kleinschreibung, Leerzeichen und Bindestriche sind egal. Unbekannte Namen
werden ignoriert.

Die Enum der Server API wurde umbenannt: aus `FULL_BRIGHT_MODULE`, `ZOOM_MODULE`,
`FREE_LOOK_MODULE` und `NO_FOG_MODULE` wurden `FULL_BRIGHT`, `ZOOM`, `FREE_LOOK` und
`NO_FOG`. Die alten Namen werden weiterhin akzeptiert, aber auf die neuen normalisiert.
Gesendet werden immer die Namen aus der Tabelle.

Diese Datei ist die **Konfiguration des Servers**. Der Client hat keine eigene Liste -
die Module werden ausschliesslich auf dem Server abgeschaltet.

**Wie wird das durchgesetzt?** Der Server schickt dem Client beim Verbinden das Payload
`module_deactivate` der offiziellen Server API auf dem Kanal `norisk:main`:

```json
{ "type": "module_deactivate", "packetId": "...", "payloadJson": "{\"modules\":[\"ZOOM\"]}" }
```

Das JSON geht als rohe UTF-8-Bytes in das Payload - ohne Laengenangabe davor. Ein Codec,
der das JSON als String schreibt, stellt eine Laenge voran, und der Client kann das Packet
dann nicht mehr lesen.

Das Payload wird nur an Spieler geschickt, die den Kanal registriert haben - also nur an
Spieler mit dem NoRisk Client. Die Deaktivierung gilt nur fuer die laufende Sitzung.

Die Liste wird nur angewendet, wenn `features.noriskFunctions` in `main.json` auf `true`
steht.

---

## 7. `bans.json` - Sperren und Deaktivierungen

```json
{
  "deactivated": false,
  "entries": [
    {
      "username": "Cheater",
      "reason": "Nicht erlaubte Mods installiert.",
      "duration": "7d",
      "permanent": false
    },
    {
      "username": "DauerSperre",
      "reason": "Regelverstoss.",
      "duration": "permanent",
      "permanent": true
    }
  ]
}
```

| Feld | Typ | Bedeutung |
|---|---|---|
| `deactivated` | bool | Deaktiviert den Client **global** fuer alle Spieler. |
| `entries[].username` | String | Der betroffene Benutzername (case-insensitiv). |
| `entries[].reason` | String | Grund, der im Ban-Screen angezeigt wird. |
| `entries[].duration` | String | Dauer, z. B. `permanent`, `7d`, `12h`, `30m`. |
| `entries[].permanent` | bool | `true` = dauerhaft. Wird aus `duration` abgeleitet, wenn nicht gesetzt. |

Ein gesperrter Spieler bekommt **beim Verbinden** den Ban-Screen mit Grund und Dauer zu sehen
und wird vom Server ebenfalls abgewiesen.

---

## 8. `files/` - Die erlaubten Dateien

Der Client laedt **keine** erlaubte Datei nach. Fehlt eine Datei im Spielverzeichnis oder
hat sie einen anderen Inhalt als die erlaubte, meldet der Client sie als Verstoss - mit
der Datei und dem Ordner, in den sie gehoert. Was der Spieler dann tut (Datei beschaffen,
alte Version entfernen, Pack deaktivieren), ist seine Sache; der Client fasst nichts an.
Nach einem Reset werden die Dateien genauso wenig wiederhergestellt - ein Reset loest in
diesem Client nichts aus, weil der Client keine Datei verwaltet.

`files/` im Repository dokumentiert damit nur die erlaubten Dateien, die es nirgends
anders gibt: Resource Packs und Shader aus einer installierten Instanz (und im
Entwurf des Admin-Menues die JARs von Mods des ModPacks, wenn der Administrator sie
dort ablegt). Der Eintrag in der Allowlist nennt den Pfad in `file`; die Datei im Repo
ist die Vorlage, gegen die `sha256` des Eintrags berechnet wurde. Dass sie im Repo
liegt, macht sie fuer den Client zu nichts, was er ausliefert - er vergleicht nur.

### Was `url`, `file` und `target` bedeuten

| Feld | Bedeutung |
|---|---|
| `url` | Die Adresse, von der die Datei kommt (bei Pack-Mods die Adresse aus dem offiziellen Pack, von der der Launcher sie laedt). Der Client laedt von dort **nichts** - Ausnahme: der Eintrag der Mod selbst fuer das Selbst-Update. Sie hat dort Vorrang vor `file`. |
| `file` | Die dokumentierte Datei in diesem Repo, unter `secure-client/`. Relativer Pfad. Wird vom Client nicht geladen. |
| `target` | Dateiname im Zielordner (`mods/`, `resourcepacks/`, `shaderpacks/`). Ein einfacher Dateiname - kein Pfad. |

Der Zielordner ergibt sich aus der Liste, in der der Eintrag steht:
`mods` -> `mods/`, `resourcePacks` -> `resourcepacks/`, `shaders` -> `shaderpacks/`.

### Die Mods des NoRisk Clients kommen ueber `url` - und der Client laedt sie nicht

Die Mods des offiziellen NoRisk-Packs liegen **nicht** als Dateien in diesem Repo. Sie werden
von den offiziellen NoRisk-Repositories geladen, genau so wie es der offizielle NoRisk Launcher
macht: der Launcher laedt jede Mod einmal in einen Cache
(`<Launcher-Daten>/mod_cache/`) und gibt sie von dort an den Loader.

**Der Client installiert sie nicht - wie jede andere Datei auch.** Eine Datei mit
`owner: "launcher"` wird vom Client weder heruntergeladen noch ersetzt noch
wiederhergestellt; das `owner` dokumentiert nur die Herkunft. Der Launcher liefert sie,
und zwei Kopien derselben Mod lassen das Spiel nicht starten. Der Client **prueft** sie
wie jede Datei: nach dem Namen, und nach `version` und `sha256`, wenn der Eintrag sie
nennt. Eine abweichende Datei wird als Verstoss gemeldet, nicht ersetzt.

Deshalb steht in der Allowlist der offiziellen Mods die Adresse und nicht der Dateipfad:

```json
{
  "mods": [
    {
      "id": "sodium",
      "name": "Sodium",
      "version": "0.6.0",
      "sha256": "...",
      "url": "https://api.modrinth.com/maven/maven/modrinth/sodium/bAZQdGpg/sodium-bAZQdGpg.jar",
      "target": "sodium-bAZQdGpg.jar",
      "owner": "launcher"
    }
  ]
}
```

Der Dateiname entspricht der Regel des offiziellen Launchers:
`<artifactId oder Projekt-Slug>-<Build>.jar`, zum Beispiel `sodium-bAZQdGpg.jar`.

**Der Hash wird an der installierten Datei geprueft, nicht an einer heruntergeladenen.**
Der Client laedt keine Datei, also gibt es keinen Download, der gegen `sha256` zu
pruefen waere. Passt der Hash der Datei im Spiel nicht zum Eintrag, ist das ein Verstoss.
Das gilt fuer jeden Eintrag gleich - fuer `owner: "modpack"` wie fuer `"launcher"` und
`"player"`. Die einzige heruntergeladene Datei ist die JAR der Mod selbst beim
Selbst-Update; dort wird der Hash geprueft, **bevor** die alte JAR ersetzt wird.

### `files/` wird nur von einer installierten Instanz befuellt

Das offizielle NoRisk-Pack `norisk-prod` besteht **nur aus Mods**. Es enthaelt **keine**
Resource Packs und **keine** Shader. Diese gibt es nur auf einer installierten NoRisk-Instanz.

Erst wenn das Skript mit einem Instanzpfad laeuft, entstehen Dateien unter `files/`:

```json
{
  "resourcePacks": [
    {
      "name": "MyPack.zip",
      "sha256": "...",
      "file": "files/resourcepacks/MyPack.zip",
      "target": "MyPack.zip"
    }
  ]
}
```

Der Pfad in `file` ist relativ zu `secure-client/`.

---

## 9. `forced-configs/` - Erzwungene Config-Dateien

**Der Client schreibt diese Dateien nicht mehr.** Fruehere Versionen haben die hier
genannten Dateien bei jedem Start in das Spielverzeichnis geschrieben und damit lokale
Aenderungen ueberschrieben. Das ist abgeschafft: der Client aendert keine Datei des
Spielers - auch keine Konfigurationsdatei. Der Ordner und das Feld `forcedConfigFiles`
in `main.json` bleiben im Format (der Client liest sie noch), damit bestehende
Repositories nicht brechen; sie haben nur keine Wirkung mehr.

Wer eine Einstellung fuer alle Spieler erzwingen will, muss sie ueber das ModPack
selbst ausliefern (eine Mod, ein Resource Pack) - nicht ueber eine Datei, die der
Client ungefragt schreibt.

Beispiel: `forced-configs/options.txt` wuerde frueher nach `<gameDir>/options.txt`
geschrieben - heute bleibt die Datei unberuehrt.

Der Pfad in `main.json` ist dabei **immer relativ zu `secure-client/`**, also mit dem
Praefix `forced-configs/`.

---

## 10. Server-Verhalten

Der Server hat **keine Config-Datei**. Er liest dieselben Dateien wie der Client.

* Spieler, die sich verbinden, senden automatisch ein `hello`-Paket.
* Die in `disabled-norisk-functions.json` genannten NoRisk-Module werden beim Beitreten
  abgeschaltet - nur wenn `features.noriskFunctions` auf `true` steht.
* Spieler **ohne** `hello` werden nach `kickTimeoutSeconds` entfernt
  (Ausnahme: Benutzernamen aus `allowed-usernames.json`).
* Befehle des Servers:
  * `/sc close [Spieler]` - schliesst das Spiel des Spielers,
  * `/sc info [Spieler]` - zeigt Server- und Secure-Client-Informationen.
* Es gibt **keine** weiteren Befehle, insbesondere keinen Konfigurationsbefehl.

### Der Report des Clients

Der Client meldet dem Server, was wirklich in seinem Spiel liegt. Das ist eine
**Erweiterung** des Protokolls: der Kanal `secureclientadditions:mod_report` ist neu,
und ein Server, der ihn nicht kennt, uebersieht ihn einfach. Der alte Ablauf
(`hello`, `ban`, `close_game`, `info`) bleibt genau so bestehen wie vorher.

* Beim Beitreten schickt der Server eine **Challenge** (`secureclientadditions:challenge`)
  mit einer Zufallszahl.
* Der Client antwortet mit seinem **Report** (`secureclientadditions:mod_report`). Der
  Report nennt jede geladene Mod mit ID, Name, Version, **SHA-256** und Dateiname, dazu
  alle Resource Packs und Shader im Spielverzeichnis und alle Injectionen - und den
  **Status** seiner Pruefung (`checks-ok` oder `checks-violated`). Einen Besitzer nennt
  der Report nicht: die Pruefung kennt keinen, und der Server entscheidet allein an der
  Allowlist.
* Der Report traegt den **Beweis**: den SHA-256 ueber die Zufallszahl, die Version des
  Protokolls, den Status der Pruefung, die Version der Mod, die Liste der Mods und die
  drei Listen fuer die Resource Packs, die Shader und die Injectionen. Der Server rechnet
  ihn nach und vergleicht. Alles, womit der Server entscheidet, steht damit im Beweis -
  ein Feld, das nicht im Beweis steht, koennte auf dem Weg geaendert werden: ein uralter
  Client koennte sich als neuer ausgeben, ein Report, der eine freie Pruefung behauptet,
  koennte das Gegenteil sagen, und eine falsche Version der Mod koennte durchgehen.
* Die Zufallszahl gilt **genau einmal**. Ein Report, der eine schon verbrauchte Zahl
  traegt, ist eine Aufzeichnung und wird abgelehnt. Der Server fragt beim Beitreiten und
  dann **alle 30 Sekunden** nach einem neuen Report - so hat der Client immer wieder neu
  zu beweisen, dass er jetzt da ist. Der Client beantwortet jede Challenge sofort; ohne
  den Abstand wuerden sich Server und Client nur gegenseitig fragen und antworten.
* Der Server vergleicht die gemeldeten Hashes mit der Allowlist. Passt ein Hash nicht,
  wird der Report **abgelehnt**.
* Der Server **protokolliert das Verhalten**: ein Report, ein abgelehnter Report, ein
  Verstoss und eine zwischen zwei Reports geaenderte Hash werden mitgezaehlt und
  ueber `/sc info` sichtbar.

**Was ein Report nicht beweist:** der Client ist der Angreifer, wenn er ein fremdes
Programm ist. Der Beweis macht den Report **unveraenderlich auf dem Weg**, aber er
beweist nicht, dass der Client keine nicht erlaubte Mod verschweigt. Dafuer gibt es
keine Technik, die allein auf dem Client laeuft. Nur das Verhalten des Spielers auf
dem Server (und die Hashes, die der Client selbst meldet) zeigen, was wirklich laeuft.
Die Pruefung bleibt deshalb eine **gestaffelte** Sicherung: Allowlist, Blockliste,
Hemmung des Attach-Mechanismus, Challenge mit einmaliger Zufallszahl, Audit auf dem
Server.

---

## 11. Base-URL / Ablageort

Standardmaessig liest die Mod aus:

```
https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/
```

Falls das Repo umgezogen wird, kann die Basis-URL auf Client-Seite ueberschrieben werden:

* System-Property: `-Dsecureclientadditions.repoBaseUrl=https://example.com/pfad/`
* Umgebungsvariable: `SECURECLIENTADDITIONS_REPO_BASE_URL=https://example.com/pfad/`
* Datei: `<gameDir>/secure-client-additions/repo-url.txt`

Die Datei `main.json` muss immer unter dem Basis-URL-Pfad liegen und heisst immer `main.json`.

---

## 12. Was der Agent dieses Repos beachten muss

* **Prompt.md ist die Spezifikation.** Wer die Dateien hier aendert, passt sie an diese
  Spezifikation an - und umgekehrt. Die Mod liest genau diese Felder.
* **Die Skripte unter `scripts/` sind Werkzeug, kein Inhalt.** Sie muessen nicht neu
  geschrieben werden - sie liegen fertig im Mod-Repo:
  * `scripts/check_prompt.py`:
    <https://github.com/LeoGoettlinger/Secure-Client/blob/main/scripts/check_prompt.py>
  * `scripts/generate_allowlist.py`:
    <https://github.com/LeoGoettlinger/Secure-Client/blob/main/scripts/generate_allowlist.py>
  * `scripts/update_modpack.py`:
    <https://github.com/LeoGoettlinger/Secure-Client/blob/main/scripts/update_modpack.py>
  * alle Beispiel-Dateien zusammen als Patch:
    <https://github.com/LeoGoettlinger/Secure-Client/raw/main/docs/sc-modpack.patch>

  Der Patch laesst sich ohne Konflikt anwenden und liefert ein Repo, das schon
  `Fehler: 0` bei `python3 scripts/check_prompt.py secure-client --strict` ergibt. Wer
  lieber eigene Skripte schreibt, muss dabei folgendes pruefen:
  * jede Datei aus Abschnitt 2 existiert wirklich,
  * die Beispiel-Dateien aus dieser Prompt sind identisch zu den ausgelieferten Dateien,
  * jede erzwungene Config-Datei und jede Allowlist-Datei ist vorhanden,
  * die Tabelle der NoRisk-Module aus Abschnitt 6 stimmt mit der des Mods ueberein,
  * die Mods aus Abschnitt 4 stimmen mit der Allowlist ueberein,
  * `Sample_Craft` ist erlaubt und dokumentiert,
  * alle Skripte sind gueltiges Python,
  * und am Ende steht `Fehler: 0`.
* **Die Allowlist wird mit einem Skript erzeugt**, nicht von Hand:
  ```bash
  python3 scripts/generate_allowlist.py
  ```
  Das Skript laedt das offizielle NoRisk-Pack `norisk-prod` fuer Minecraft 26.3 mit
  Fabric, ermittelt ID, Name, Version, SHA-256 und die Download-Adresse jeder Mod und
  schreibt `secure-client/allowlist.json`. Die JARs werden dabei **nicht** ins Repo
  kopiert - die Allowlist nennt ihre Adresse, und der Launcher laedt sie in seinen
  Cache. Der Client laedt keine Datei (ausser sich selbst beim Selbst-Update). Nur
  `secure-client/allowlist.json` gehoert dann mit committet und hochgeladen.
  Mit einem Pfad als Argument liest das Skript stattdessen eine bereits installierte
  NoRisk-Instanz. **Dann** entstehen auch Dateien unter `secure-client/files/`, weil nur
  eine installierte Instanz Resource Packs und Shader hat:
  ```bash
  python3 scripts/generate_allowlist.py ~/.local/share/PrismLauncher/instances/noriskclient/new
  ```
* **`Sample_Craft` bleibt in `allowed-usernames.json`.** Das ist der Administrator.
* **Die Mods des NoRisk Clients kommen ueber ihre Adresse, nicht ueber `files/`.** Ihr
  Eintrag nennt `owner: "launcher"` als Herkunft: der offizielle NoRisk Launcher laedt
  sie in seinen `mod_cache` und gibt sie von dort an den Loader. Der Client installiert
  **keine** Datei - er prueft auch diese nur, wie jede andere. `files/` braucht nur die
  Dateien, die es nirgends anders gibt: Resource Packs und Shader aus einer
  installierten Instanz.
* **Keine Geheimnisse.** Alles in diesem Repo ist oeffentlich lesbar - Passwoerter oder Tokens
  gehoeren hier nicht hinein.
* **Der Server bleibt konfigurationsfrei.** Es gibt keine Server-Config-Datei und keine
  weiteren Befehle ausser `/sc close` und `/sc info`.

---

## 13. Checkliste fuer den Agenten dieses Repos

1. `secure-client/main.json` anlegen - mindestens mit `server.address`, `server.port` und `server.label`.
2. `secure-client/allowlist.json` mit einem Lauf von
   `scripts/generate_allowlist.py` erzeugen:
   ```bash
   python3 scripts/generate_allowlist.py
   ```
   Das Skript laedt das offizielle NoRisk-Pack `norisk-prod` fuer Minecraft 26.3 mit
   Fabric, ermittelt ID, Name, Version, SHA-256 und die Download-Adresse jeder JAR und
   schreibt die Allowlist. Die JARs werden **nicht** ins Repo gelegt - der Launcher
   laedt sie ueber ihre Adresse; der Client laedt nichts und prueft nur. Ohne Netzverbindung zu den NoRisk-Repositories
   funktioniert der Lauf nicht - dann hilft nur eine installierte NoRisk-Instanz:
   ```bash
   python3 scripts/generate_allowlist.py ~/.local/share/PrismLauncher/instances/noriskclient/new
   ```
   Nur bei diesem zweiten Lauf entstehen auch Dateien unter `secure-client/files/`,
   denn nur eine installierte Instanz hat Resource Packs und Shader. Das offizielle
   Pack besteht ausschliesslich aus Mods.
3. `secure-client/allowed-usernames.json` anlegen - `Sample_Craft` ist der Administrator und
   darf nicht entfernt werden.
4. `secure-client/disabled-norisk-functions.json` mit den NoRisk-**Modulen**, die deaktiviert
   werden sollen (siehe Abschnitt 6).
5. `secure-client/bans.json` anlegen (darf leer sein).
6. Optional: `secure-client/forced-configs/` mit den Config-Dateien, die erzwungen werden sollen.
7. `python3 scripts/check_prompt.py secure-client --strict` laufen lassen. Am Ende muss
   `Fehler: 0` stehen - sonst passt das Repo nicht zu dieser Prompt.
8. Alles auf `main` pushen - der Client liest die Dateien ohne Build-Schritt.

---

## 14. Verweise

* Mod-Repo: <https://github.com/LeoGoettlinger/Secure-Client>
* NoRisk Client: <https://norisk.gg>
* NoRisk Client Launcher (Open Source): <https://github.com/NoRiskClient/noriskclient-launcher>
* NoRisk Configs (offizielle Packs): <https://github.com/NoRiskClient/nrc-configs>
* NoRisk Server API (Module deaktivieren): <https://github.com/NoRiskClient/nrc-server-api>
* Dokumentation der Server API: <https://docs.norisk.gg>
* NoRisk Profil `nrc-26.3.json`: <https://github.com/NoRiskClient/nrc-configs/blob/main/versions/prod/nrc-26.3.json>
* Fabric: <https://fabricmc.net/develop/>
