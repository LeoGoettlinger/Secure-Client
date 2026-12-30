# SC-ModPack einrichten

Die Mod lädt ihre gesamte Konfiguration zur Laufzeit aus

```
https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/
```

Das Verzeichnis `secure-client/` liegt also **nicht** in diesem Repo, sondern in
[SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack). Der Server liest dieselben Dateien
und hat keine eigene Konfiguration.

## Der Stand liegt auf `main` — aber noch nicht der von v1.1.6

Der Stand von **PR #6** liegt auf `main` des SC-ModPack-Repos (Merge-Commit `03e693d`).
Die Mod liest von `main` und findet dort alles, was sie braucht:

| Datei | Stand |
|---|---|
| `Prompt.md` | 636 Zeilen, die vollständige Spezifikation |
| `secure-client/allowlist.json` | 25 Mods des offiziellen Packs `norisk-prod` (26.3/Fabric), alle mit `url` |
| `secure-client/main.json` | `server.address = play.samplecraft.net`, Port `25565` |
| `secure-client/allowed-usernames.json` | `Sample_Craft` - Ausnahme von allen Prüfungen |
| `secure-client/disabled-norisk-functions.json` | leer - die Module werden serverseitig abgeschaltet |
| `secure-client/files/` | leer - das offizielle Pack besteht nur aus Mods |

`python3 scripts/check_prompt.py secure-client --strict` meldet dort **`Fehler: 0`**.

**Der Stand von v1.1.6 liegt noch nicht dort.** Er steckt im Patch
`docs/sc-modpack.patch` dieses Repos: der Besitz einer Datei (`owner` — inzwischen
ganz aus dem Format entfernt, siehe Abschnitt unten), das Sperren
statt dem Löschen (ebenfalls inzwischen gefallen: der Client meldet nur noch), die Administratoren in `admins.json`, die Positivlisten für die
Shader und die Resource Packs, das Selbst-Update auf v1.1.6 und ein README, das nichts
Falsches mehr verspricht. Der Patch wurde gegen einen frischen Klon von `main`
geprüft: er lässt sich sauber anwenden, und der Checker mit `--strict` sowie die
Regressionstests des Generators melden dort **`Fehler: 0`**.

Anwenden braucht Schreibrechte auf dem SC-ModPack-Repo:

```bash
git clone https://github.com/LeoGoettlinger/SC-ModPack.git
cd SC-ModPack
git apply /pfad/zu/Secure-Client/docs/sc-modpack.patch
git add -A
git commit -m "Traegt den Besitz einer Datei ein und stellt auf v1.1.6 um"
git push origin main
```

Für ein späteres Update reicht das Skript in diesem Repo:

```bash
bash scripts/publish_modpack.sh
```

Es holt den Stand vom Branch, prüft ihn und schiebt ihn nach `main`.

Derselbe Patch steht auch als
[Issue #5](https://github.com/LeoGoettlinger/SC-ModPack/issues/5) im SC-ModPack-Repo und kann
direkt geladen werden:

```
https://raw.githubusercontent.com/LeoGoettlinger/Secure-Client/main/docs/sc-modpack.patch
```

## Der offene Punkt: die SHA-256 fehlen

Die 25 Einträge der Allowlist (ohne die Mod selbst) tragen ihre **Adresse**, aber keinen
`sha256` und keine `version`. Grund: `maven.norisk.gg` und `api.modrinth.com` waren beim Erzeugen gesperrt, die
JARs konnten also nicht geholt werden.

Was das bedeutet:

* Der Client lädt die Mod über ihre `url` und prüft **nur ID und Name** - ohne Hash kann er
  den Inhalt nicht gegenprüfen.
* Die **Version** bleibt leer, damit der Client sie nicht mit der installierten Mod
  vergleicht. Eine Build-ID des offiziellen Launchers (`bAZQdGpg`,
  `26.4.4986007-working+fabric.26.3`) steht **nicht** im `fabric.mod.json` - sie würde als
  Verletzung gelten und die Mod löschen.

Auf einem Rechner mit Netz genügt:

```bash
python3 scripts/generate_allowlist.py
git add secure-client/allowlist.json
git commit -m "Add the hashes and the versions of the mods"
git push origin main
```

Dann trägt der Generator die SHA-256 und - falls im `fabric.mod.json` lesbar - die echte
Version ein, markiert letztere mit `"versionFromJar": true`. Der Checker verlangt diesen
Vermerk für jede gesetzte Version.

## Danach anpassen

1. **Server-Adresse** in `secure-client/main.json`:
   ```json
   "server": { "address": "dein-server.example.com", "port": 25565, "label": "Server Spielen" }
   ```
   Leer bedeutet: der Knopf „Server Spielen" verbindet nicht.
2. **Allowlist und Dateien** mit dem Skript aus dem ModPack erzeugen:
   ```bash
   python3 scripts/generate_allowlist.py
   git add secure-client/allowlist.json
   git commit -m "Update the allowed mods" && git push origin main
   ```
   Das Skript lädt das offizielle NoRisk-Pack `norisk-prod` für Minecraft 26.3 mit Fabric
   aus <https://github.com/NoRiskClient/nrc-configs>, ermittelt ID, Name, Version und
   SHA-256 jeder Mod und schreibt `secure-client/allowlist.json`. Eine installierte
   NoRisk-Instanz ist dafür **nicht** nötig. Mit einem Pfad als Argument liest das Skript
   stattdessen eine bereits installierte Instanz:
   ```bash
   python3 scripts/generate_allowlist.py ~/.local/share/PrismLauncher/instances/noriskclient/new
   ```

   ### Die JARs liegen nicht im Repo

   Das offizielle NoRisk-Pack nennt nur **Adressen**, keine Dateien. Der offizielle
   Launcher lädt die Mods aus den offiziellen NoRisk-Repositories in einen Cache
   (`<Launcher-Daten>/mod_cache/`) und gibt sie von dort an den Loader.

   Das Secure Client Additions installiert sie **nicht** - wie keine andere Datei.
   Ihr Eintrag nennt die Adresse der Datei; der Launcher darf seine Dateien
   jederzeit aktualisieren. Woher eine Datei kommt, steht nicht im Eintrag und
   entscheidet nichts. Der Client **prüft** sie wie jede Datei: nach dem Namen, und
   nach `version` und `sha256`, wenn der Eintrag sie nennt. Das ModPack-Repo
   bleibt dadurch klein und die Mods sind immer die des offiziellen Packs.

   Nur eine installierte Instanz liefert Dateien, die es nirgends sonst gibt (Resource Packs
   und Shader). Nur in diesem Fall kopiert das Skript sie nach `secure-client/files/`.

   ### Resource Packs und Shader

   Das offizielle NoRisk-Pack `norisk-prod` besteht **ausschließlich aus Mods** - es enthält
   weder Resource Packs noch Shader. Das ist keine Lücke des Skripts, sondern so beim
   offiziellen Launcher: Resource Packs und Shader liegen dort pro Instanz in den Ordnern
   `resourcepacks/` und `shaderpacks/` und gehören zum Benutzer, nicht zum Pack.

   Wer beides erfassen will, braucht eine installierte NoRisk-Instanz:
   ```bash
   python3 scripts/generate_allowlist.py ~/.local/share/PrismLauncher/instances/noriskclient/new
   ```
   Nur dann legt das Skript Dateien unter `secure-client/files/` ab.

   Das offizielle Pack `norisk-prod` enthält **keine** Resource Packs und **keine** Shader.
   Es liefert nur Mods. Resource Packs und Shader wären nur mit einer installierten
   NoRisk-Instanz erfassbar.
3. **Ausnahmen** in `secure-client/allowed-usernames.json`. `Sample_Craft` ist fest
   eingetragen und darf nicht entfernt werden.
4. **Administratoren** in `secure-client/admins.json`. Die Datei nennt die Spieler, die auf
   dem Server handeln dürfen — einen anderen Spieler schließen, das ModPack deaktivieren.
   Der Nachweis ist die **UUID** des Kontos, nicht der Name: ein Name kann von einem anderen
   Spieler benutzt werden. Eine leere Liste heißt: niemand darf handeln.
5. **NoRisk-Module** in `secure-client/disabled-norisk-functions.json`, z. B. `ZoomModule`.
   Der NoRisk Client ist ein Utility-Client, deshalb geht es um Module und nicht um Cheats.
   Das ist die Konfiguration des **Servers**: er schickt beim Beitreten das offizielle
   `module_deactivate`-Payload, und die genannten Module sind in dieser Sitzung abgeschaltet.
   Der Client hat keine eigene Liste.
6. **Sperren** in `secure-client/bans.json`.

Die vollständige Spezifikation steht in [`Prompt.md`](../Prompt.md) dieses Repos und in
`Prompt.md` des SC-ModPack-Repos.

## Prüfung

Die Dateien in `src/test/resources/sc-modpack/` sind eine Kopie des Inhalts von
`secure-client/`. Der Test `ScModPackTest` lädt sie über einen lokalen HTTP-Server mit genau
der Repository-Klasse, die auch zur Laufzeit benutzt wird, und prüft, dass jedes Feld in der
Konfiguration landet. Jede Änderung am Mod-Pack sollte dort nachgezogen werden, damit der
Build sie abdeckt.
