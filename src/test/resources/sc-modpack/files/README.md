# Dateien des ModPacks

Dieser Ordner enthaelt die Dateien, die der **Secure Client Additions**-Client nach einem Reset
wieder herunterlaed, wenn eine erlaubte Mod, ein Resource Pack oder ein Shader fehlt oder einen
anderen SHA-256 Hash hat.

Die Zuordnung erfolgt ueber das Feld `file` in `allowlist.json`:

```json
{
  "mods": [
    {
      "id": "sodium",
      "name": "Sodium",
      "sha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      "file": "files/mods/sodium-0.6.0.jar",
      "target": "sodium-0.6.0.jar"
    }
  ]
}
```

| Feld | Bedeutung |
|---|---|
| `file` | Pfad zu dieser Datei im ModPack-Repo. |
| `target` | Dateiname im Zielordner (`mods/`, `resourcepacks/`, `shaderpacks/`). Standard ist der Name aus `file`. |

Der Zielordner ergibt sich aus der Liste, in der der Eintrag steht:

* `mods` -> `<gameDir>/mods/`
* `resourcePacks` -> `<gameDir>/resourcepacks/`
* `shaders` -> `<gameDir>/shaderpacks/`
