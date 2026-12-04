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
* die **erzwungenen Config-Dateien** fuer den NoRisk Client,
* die **deaktivierten NoRisk-Funktionen**,
* die **erlaubten Benutzernamen** (von allen Pruefungen ausgenommen),
* **Sperren und Deaktivierungen** (mit Grund und Dauer).

Die Mod laedt die Dateien ueber HTTP von `main` dieses Repos. Aenderungen wirken beim
naechsten Start des Clients (Cache: `<gameDir>/secure-client-additions/cache/`).

---

## 2. Verzeichnisstruktur

```
SC-ModPack/
├── README.md
├── Prompt.md                        # dieses Dokument
└── secure-client/
    ├── main.json                    # Hauptkonfiguration
    ├── allowlist.json               # Allowlist
    ├── allowed-usernames.json       # Benutzernamen ohne Pruefungen
    ├── disabled-norisk-functions.json
    ├── bans.json
    ├── files/                       # optional: Dateien fuer den Reset
    │   └── mods/
    │       └── beispiel-mod.jar
    └── forced-configs/              # optional: erzwungene Config-Dateien
        └── config/
            └── norisk/
                └── settings.json
```

Alle Pfade sind **relativ** zu `secure-client/`.

---

## 3. `main.json` - Hauptkonfiguration

```json
{
  "server": {
    "address": "play.example.com",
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

  "deactivation": {
    "deactivated": false,
    "reason": "Die Nutzung wurde deaktiviert.",
    "duration": "permanent"
  },

  "forcedConfigFiles": [
    {
      "path": "forced-configs/config/norisk/settings.json",
      "target": "config/norisk/settings.json",
      "sha256": ""
    }
  ]
}
```

### Erklaerung der Felder

| Feld | Typ | Standard | Bedeutung |
|---|---|---|---|
| `server.address` | String | `""` | IP oder Hostname des Servers. Wird fuer den "Server Spielen"-Button benutzt. |
| `server.port` | int | `25565` | Port des Servers. |
| `server.label` | String | `"Server Spielen"` | Beschriftung des Buttons im Hauptmenue. |
| `features.modCheck` | bool | `true` | Installierte Mods werden geprueft. |
| `features.resourcePackCheck` | bool | `true` | Resource Packs werden geprueft. |
| `features.shaderCheck` | bool | `true` | Shader werden geprueft. |
| `features.injectionCheck` | bool | `true` | Java-Agents (`-javaagent`) werden geprueft. |
| `features.forceConfigFiles` | bool | `true` | `forcedConfigFiles` werden geschrieben. |
| `features.noriskFunctions` | bool | `true` | `disabled-norisk-functions.json` wird angewendet. |
| `features.requireModOnServer` | bool | `true` | Spieler ohne Mod werden vom Server entfernt. |
| `features.kickTimeoutSeconds` | int | `15` | Wartezeit, bevor ein Spieler ohne Mod entfernt wird. |
| `features.checkIntervalSeconds` | int | `300` | Intervall fuer erneute Pruefungen (Minimum 30). |
| `deactivation.deactivated` | bool | `false` | Deaktiviert den Client **global** (Ban-Screen fuer alle). |
| `deactivation.reason` | String | - | Grund, der im Ban-Screen angezeigt wird. |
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
      "sha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
    }
  ],

  "resourcePacks": [
    {
      "name": "MyPack.zip",
      "version": "",
      "sha256": "5e884898da28047151d0e56f8dc6292773603d0d6aabbdd62a11ef721d1542d8"
    }
  ],

  "shaders": [
    {
      "name": "Complementary.zip",
      "version": "",
      "sha256": "2c26b46b68ffc68ff99b453c1d30413413422d706483bfa0f98a5e886266e7ae"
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

  "restoreMissingFiles": true
}
```

### Regeln der Allowlist

* **Jedes Feld ist optional.** Ein Eintrag darf nur aus `name` bestehen.
* **`name`** - der Anzeigename der Mod bzw. der **Dateiname** von Resource Pack / Shader / Agent.
  Der Vergleich ist case-insensitiv. Bei Mods kann alternativ `id` (die Mod-ID) benutzt werden.
* **`id`** - die Fabric-Mod-ID, z. B. `sodium`. Wird ebenfalls case-insensitiv verglichen.
  Damit ist der Eintrag unabhaengig vom Anzeigenamen stabil.
* **`version`** - die Version der Mod. Wird nur geprueft, wenn sie angegeben ist.
  Bei Resource Packs und Shadern ist sie optional.
* **`sha256`** - der SHA-256 der Datei. Wird nur geprueft, wenn er angegeben ist.
  **Ohne `sha256` wird nur der Name geprueft.**
* **Nicht gelistete Mods sind verboten.** Jede Mod, die nicht auf der Allowlist steht, wird als
  Verletzung behandelt, entfernt und das Spiel wird neu gestartet.
  Ausgenommen sind nur `secureclientadditions` (die Mod selbst) und `fabric-api` / `fabricloader`.
* **Dateinamen mit Versionssuffix** werden ebenfalls erkannt: `sodium-0.6.0.jar` passt auf
  den Eintrag `name: "sodium"`.
* **`blockedKeywords`** - Keywords, die in ID **oder** Name einer Mod vorkommen. Eine so
  benannte Mod ist immer verboten - auch wenn sie auf der Allowlist steht.
  Praktisch fuer bekannte Cheat-Clients.
* **`restoreMissingFiles`** - wenn `true`, laedt die Mod erlaubte Dateien aus `files/` nach,
  falls sie fehlen oder einen anderen Hash haben.

### Mods ohne `sha256`

Ein Eintrag **ohne** `sha256` erlaubt die Mod, prueft aber nur den Namen. Das ist praktisch,
wenn sich der Hash bei jedem Update aendert - dann aber muss `version` stimmen.

---

## 5. `allowed-usernames.json` - Benutzernamen ohne Pruefungen

```json
{
  "usernames": [
    "SampleCraft",
    "Admin"
  ]
}
```

Auch ein reines JSON-Array (`["SampleCraft", "Admin"]`) wird gelesen.

Diese Benutzernamen werden von **allen** Pruefungen und Blockaden ausgenommen:

* keine Allowlist-Pruefung,
* kein Reset, kein Neustart,
* kein Ban-/Deaktivierungs-Screen,
* der Server entfernt sie **nicht**, auch wenn sie keine Mod installiert haben.

Der Vergleich ist case-insensitiv.

---

## 6. `disabled-norisk-functions.json` - NoRisk-Funktionen deaktivieren

```json
{
  "functions": [
    "KillAura",
    "Reach",
    "AutoCrystal"
  ]
}
```

Auch ein reines Array (`["KillAura", "Reach"]`) wird gelesen.

Die Mod schreibt diese Liste nach
`<gameDir>/config/norisk/disabled-functions.json`:

```json
{
  "disabledFunctions": [
    "KillAura",
    "Reach",
    "AutoCrystal"
  ]
}
```

**Wichtig fuer den Agenten dieses Repos:** Die Datei `config/norisk/disabled-functions.json`
im erzwungenen Config-Bereich (`forced-configs/config/norisk/disabled-functions.json`) wird
**nach** dem Schreiben durch die Mod ueberschrieben, wenn `features.noriskFunctions` aktiv ist.
Sie ist damit der kanonische Ort fuer die NoRisk-Seite.

Wenn der NoRisk Client die Deaktivierungen ueber die **Launcher-Profile** steuert
(`disabled_norisk_mods_detailed` in `nrc-26.3.json`), dann hier die entsprechenden
Mod-IDs eintragen:

```json
{
  "functions": ["nrc-mcreal", "nrc-voicechat"]
}
```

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

## 8. `files/` - Dateien fuer den Reset

Wenn der Client etwas zuruecksetzt, laedt er die erlaubten Dateien aus diesem Ordner nach.
Der Pfad in der Allowlist (`file`) ist relativ zu `secure-client/`:

```json
{
  "mods": [
    {
      "id": "sodium",
      "name": "Sodium",
      "version": "0.6.0",
      "sha256": "...",
      "file": "files/mods/sodium-0.6.0.jar",
      "target": "sodium-0.6.0.jar"
    }
  ]
}
```

| Feld | Bedeutung |
|---|---|
| `file` | Datei in diesem Repo, die heruntergeladen wird. |
| `target` | Dateiname im Zielordner (`mods/`, `resourcepacks/`, `shaderpacks/`). Standard: `file`. |

Der Zielordner ergibt sich aus der Liste, in der der Eintrag steht:
`mods` -> `mods/`, `resourcePacks` -> `resourcepacks/`, `shaders` -> `shaderpacks/`.

---

## 9. `forced-configs/` - Erzwungene Config-Dateien

Dateien in diesem Ordner werden ungefragt in das Spielverzeichnis geschrieben und
**ueberschreiben** lokale Aenderungen bei jedem Start des Clients.

Beispiel: `forced-configs/config/norisk/settings.json` wird nach
`<gameDir>/config/norisk/settings.json` geschrieben.

Verzeichnisse, die dafuer gedacht sind:

* `forced-configs/config/norisk/` - NoRisk-Einstellungen,
* `forced-configs/config/` - sonstige Mod-Configs,
* `forced-configs/options.txt` - Minecraft-Optionen (wird nach `<gameDir>/options.txt` geschrieben).

Der Pfad in `main.json` ist dabei **immer relativ zu `secure-client/`**, also mit dem
Praefix `forced-configs/`.

---

## 10. Server-Verhalten

Der Server hat **keine Config-Datei**. Er liest dieselben Dateien wie der Client.

* Spieler, die sich verbinden, senden automatisch ein `hello`-Paket.
* Spieler **ohne** `hello` werden nach `kickTimeoutSeconds` entfernt
  (Ausnahme: Benutzernamen aus `allowed-usernames.json`).
* Befehle des Servers:
  * `/sc close [Spieler]` - schliesst das Spiel des Spielers,
  * `/sc info [Spieler]` - zeigt Server- und Secure-Client-Informationen.
* Es gibt **keine** weiteren Befehle, insbesondere keinen Konfigurationsbefehl.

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

## 12. Checkliste fuer den Agenten dieses Repos

1. `secure-client/main.json` anlegen - mindestens mit `server.address`, `server.port` und `server.label`.
2. `secure-client/allowlist.json` anlegen und **alle** Mods des NoRisk-Packs eintragen
   (ID + Version + SHA-256 der JAR aus dem Paket).
3. SHA-256 der Dateien mit `sha256sum <datei>` ermitteln.
4. `secure-client/allowed-usernames.json` mit den Namen anlegen, die nicht geprueft werden.
5. `secure-client/disabled-norisk-functions.json` mit den zu deaktivierenden NoRisk-Funktionen.
6. `secure-client/bans.json` anlegen (darf leer sein).
7. Optional: `secure-client/files/` mit den Mod-JARs, damit der Client sie nach einem Reset
   wiederherstellen kann.
8. Optional: `secure-client/forced-configs/` mit den Config-Dateien, die erzwungen werden sollen.
9. Alles auf `main` pushen - der Client liest die Dateien ohne Build-Schritt.

---

## 13. Verweise

* Mod-Repo: <https://github.com/LeoGoettlinger/Secure-Client>
* NoRisk Client Launcher (Open Source): <https://github.com/NoRiskClient/noriskclient-launcher>
* NoRisk Configs (offizielle Packs): <https://github.com/NoRiskClient/nrc-configs>
* NoRisk Profil `nrc-26.3.json`: <https://github.com/NoRiskClient/nrc-configs/blob/main/versions/prod/nrc-26.3.json>
* Fabric: <https://fabricmc.net/develop/>
