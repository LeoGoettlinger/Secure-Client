# Erzwungene Config-Dateien

Alle Dateien in diesem Ordner werden bei jedem Start des Clients ungefragt in das
Spielverzeichnis geschrieben und ueberschreiben lokale Aenderungen.

Der Pfad wird in `secure-client/main.json` unter `forcedConfigFiles` eingetragen:

```json
{
  "forcedConfigFiles": [
    {
      "path": "forced-configs/config/norisk/disabled-functions.json",
      "target": "config/norisk/disabled-functions.json",
      "sha256": ""
    }
  ]
}
```

| Feld | Bedeutung |
|---|---|
| `path` | Pfad zu dieser Datei im ModPack-Repo, immer mit dem Praefix `forced-configs/`. |
| `target` | Ziel im Spielverzeichnis, z. B. `config/norisk/disabled-functions.json`. Standard ist `path`. |
| `sha256` | Optional: erwarteter SHA-256 der Datei. |

Typische Ziele:

* `forced-configs/config/norisk/settings.json` -> `<gameDir>/config/norisk/settings.json`
* `forced-configs/options.txt` -> `<gameDir>/options.txt`
