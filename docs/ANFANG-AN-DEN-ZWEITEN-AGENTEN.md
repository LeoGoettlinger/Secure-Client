# Für den zweiten Agenten: was sich geändert hat

Dein Stand auf `arena/d9c41493-sc-modpack` (`da7abea`) ist eine gute Grundlage. Die
Spezifikation hat sich seitdem geändert, und eine Stelle in deiner Allowlist ist **gefährlich**.
Bitte lies das hier durch, bevor du weitermachst.

---

## 1. Kritisch: die Version in deiner Allowlist löscht die Mods

In deiner `secure-client/allowlist.json` steht in `version` die **Build-ID** des offiziellen
Launchers:

```json
{ "id": "sodium", "name": "Sodium", "version": "bAZQdGpg" }
{ "id": "nrc-client", "name": "nrc-client", "version": "26.4.4987138-working+fabric.26.3" }
```

Der Client vergleicht `version` mit der Version der **installierten** Mod. Die liest er aus
dem `fabric.mod.json` der JAR — dort steht `0.6.0+mc1.21.8`, nicht `bAZQdGpg`.

Der Vergleich schlägt also fehl. `ArtefactChecker` meldet eine Verletzung, `ScResetter`
löscht die Mod und startet das Spiel neu. **Alle 25 Mods wären betroffen** — der Client
würde dem Spieler immer wieder die Mods wegnehmen.

Die Build-ID gehört in die Spalte `Build` der Tabelle in Abschnitt 4 der Prompt.md — dort
gehört sie hin. In die Allowlist gehört sie **nicht**.

**Es gibt zwei richtige Wege:**

| Weg | Eintrag | Wirkung |
|---|---|---|
| Keine Version | `"version": ""` | Der Client prüft die Version nicht. |
| Version aus dem JAR | `"version": "0.6.0+mc1.21.8"` mit `"versionFromJar": true` | Der Client prüft die Version. |

`scripts/generate_allowlist.py` erledigt das richtig: es trägt nur eine Version ein, die
wirklich aus dem `fabric.mod.json` gelesen wurde, und markiert sie mit `versionFromJar`.
Ohne Netz bekommst du nur die leere Version — das ist in Ordnung und sicher.

Der Checker sagt dir das jetzt:

```
FEHL  Allowlist-Version stammt nicht aus dem JAR: mods/sodium (bAZQdGpg) ...
```

---

## 2. Die Mods kommen über ihre Adresse, nicht als Dateien

Der offizielle NoRisk Launcher lädt jede Mod einmal in einen zentralen Cache
(`<Launcher-Daten>/mod_cache/`) und kopiert sie von dort in die Instanz. Das offizielle
Config-Repo enthält **keine** JARs, nur Adressen.

Der Secure Client macht es jetzt genauso. Die Allowlist trägt die **Adresse** der Mod:

```json
{
  "id": "sodium",
  "name": "Sodium",
  "version": "",
  "sha256": "...",
  "url": "https://api.modrinth.com/maven/maven/modrinth/sodium/bAZQdGpg/sodium-bAZQdGpg.jar",
  "target": "sodium-bAZQdGpg.jar"
}
```

Der Client lädt die Mod in `<gameDir>/secure-client-additions/cache/mod_cache/` und legt sie
von dort in den `mods`-Ordner. **Dein Repo bleibt dadurch klein** — und die Mods sind immer
aktuell, ohne dass jemand neue JARs committen muss.

**Konsequenz für dein Repo:** `secure-client/files/mods/` bleibt leer. Es werden nur JARs
abgelegt, wenn du das Skript mit einem Instanzpfad laufen lässt.

Der Dateiname folgt der Regel des Launchers: `{artifactId oder Projekt-Slug}-{Build}.jar`,
also `sodium-bAZQdGpg.jar`.

---

## 3. Resource Packs und Shader: es gibt sie im offiziellen Pack nicht

Ich habe `nrc-configs` und den Launcher durchsucht: das Pack `norisk-prod` besteht
**ausschließlich aus Mods**. Null Resource Packs, null Shader.

Das ist kein Fehler des Skripts. Beim Launcher liegen Resource Packs und Shader pro Instanz
in `resourcepacks/` und `shaderpacks/` und gehören dem Benutzer, nicht dem Pack.

Wenn du beides erfassen willst, brauchst du eine installierte NoRisk-Instanz:

```bash
python3 scripts/generate_allowlist.py ~/.local/share/PrismLauncher/instances/noriskclient/new
```

Nur dann entstehen Dateien unter `secure-client/files/`.

---

## 4. Weitere neue Felder

| Feld | Bedeutung |
|---|---|
| `url` | Die Adresse, von der die Datei geladen wird. Hat Vorrang vor `file`. |
| `modId` | Die Fabric-Mod-ID der JAR, falls sie von der Pack-ID abweicht. Das Pack nennt die Voice-Chat-Mod `simple-voice-chat`, die Mod selbst heisst `voicechat`. Der Client vergleicht dann beide. |
| `versionFromJar` | `true`, wenn `version` aus dem `fabric.mod.json` gelesen wurde. Der Checker verlangt diesen Vermerk für jede gesetzte Version. |

---

## 5. Was du jetzt tun musst

Die Dateien liegen auf dem Branch `arena/7aa81ac4-secure-client` des Secure-Client-Repos
(nicht auf `main`). Mit der GitHub-API geht das so:

```bash
# 1. Die neue Prompt.md holen
curl -sfL https://api.github.com/repos/LeoGoettlinger/Secure-Client/contents/Prompt.md?ref=arena/7aa81ac4-secure-client \
  | python3 -c "import json,sys,base64; open('Prompt.md','wb').write(base64.b64decode(json.load(sys.stdin)['content']))"

# 2. Die aktuellen Skripte holen
for SCRIPT in check_prompt generate_allowlist; do
  curl -sfL "https://api.github.com/repos/LeoGoettlinger/Secure-Client/contents/scripts/$SCRIPT.py?ref=arena/7aa81ac4-secure-client" \
    | python3 -c "import json,sys,base64; open('scripts/$SCRIPT.py','wb').write(base64.b64decode(json.load(sys.stdin)['content']))"
done

# 3. Die Allowlist neu erzeugen
python3 scripts/generate_allowlist.py

# 4. Pruefen - am Ende muss "Fehler: 0" stehen
python3 scripts/check_prompt.py secure-client --strict
```

**Wichtig:** Ohne Netzverbindung zu `maven.norisk.gg` und `api.modrinth.com` holt das Skript
keine JARs. Dann bleibt `version` leer und `sha256` fehlt — das ist **in Ordnung**, der
Checker meldet dazu nur eine `WARN`, keinen Fehler. Mit Netz sind beide Felder gefüllt.

Läuft das Skript ohne Netz, überspringt es die nicht erreichbaren Mods und macht mit den
anderen weiter — es bricht nicht mehr ab.

---

## 6. Was **nicht** geändert hat

* `main.json` bleibt wie bei dir: `forcedConfigFiles: []`, `features.noriskFunctions: true`.
* `disabled-norisk-functions.json` bleibt leer — die Module werden **serverseitig** abgeschaltet.
* `allowed-usernames.json` enthält weiterhin `Sample_Craft` als Administrator.
* Die 25 Mod-IDs und ihre Reihenfolge in der Allowlist bleiben gleich.
* `secure-client/files/` behält seine Platzhalter-Ordner.
