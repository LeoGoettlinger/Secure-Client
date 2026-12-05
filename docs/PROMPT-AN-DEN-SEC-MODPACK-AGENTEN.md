# Anweisung an den Agenten im SC-ModPack-Repo

Stand: 2026-12-05. Du arbeitest im Repo
[SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack). Dein Stand ist
`arena/d9c41493-sc-modpack` (Commit `1536e56`), und er ist bereits über **PR #6** in
`main` gelandet (Merge-Commit `03e693d`). `main` ist damit live, und die Mod liest ihre
Konfiguration von dort.

Es gibt **drei Änderungen**, die du übernehmen musst. Alle stammen aus dem Mod-Repo
[Secure-Client](https://github.com/LeoGoettlinger/Secure-Client), dessen `main` den
Stand `f388588` hat (Release `v1.1.1`).

**Der einfachste Weg:** Das Skript `scripts/update_modpack.py` im Mod-Repo macht alles in
einem Schritt - Allowlist erzeugen, Artefakte kopieren, prüfen, committen:

```bash
python3 scripts/update_modpack.py /pfad/zu/deiner/Instanz /pfad/zu/SC-ModPack
```

Es committet, aber **pusht nicht**. Das Pushen bleibt deine Entscheidung:

```bash
cd /pfad/zu/SC-ModPack && git push
```

**Oder mit dem Patch:** Im Mod-Repo liegt fertig `docs/sc-modpack.patch`. Er enthält
alle drei Änderungen. Im SC-ModPack-Repo:

```bash
git apply /pfad/zu/sc-modpack.patch
python3 scripts/check_prompt.py secure-client --strict
```

Der letzte Befehl muss `Fehler: 0` melden.

Weitere Wege des Skripts:

```bash
# nur zeigen, was sich ändern würde - es wird nichts geschrieben
python3 scripts/update_modpack.py INSTANZ REPO --dry-run

# eine eigene Nachricht für den Commit
python3 scripts/update_modpack.py INSTANZ REPO --message "Text"

# Resource Packs und Shader von Hand angeben
python3 scripts/update_modpack.py INSTANZ REPO --resourcepacks PFAD --shaders PFAD
```

Das Skript fasst die Dateien `allowed-usernames.json`, `bans.json`,
`disabled-norisk-functions.json` und `forced-configs/` **nicht** an - die gehören
dem Betreiber, nicht dem Build.

---

## 1. Der Generator muss Resource Packs und Shader richtig behandeln

Beim Allowlisten einer installierten Instanz sind zwei Fehler aufgefallen. Beide sind
gefunden und gefixt worden, mit einer Testinstanz geprüft (Mod + Resource Pack + Shader).

### Fehler 1: Die Version war nicht als `versionFromJar` markiert

`scan_mods()` liest die Version korrekt aus dem `fabric.mod.json` der JAR, hat sie aber
nicht markiert. Der Checker verlangt den Vermerk für jede gesetzte Version und hat sie
deshalb als Verletzung gemeldet:

```
FEHL  Allowlist-Version stammt nicht aus dem JAR: mods/sodium (0.6.0+mc26.3)
```

**Fix** in `scripts/generate_allowlist.py`, in der Funktion `scan_mods()`:

```python
        entries.append(
            {
                "id": mod_id,
                "name": name,
                "version": version,
                "sha256": sha256_of(jar),
                "file": f"files/mods/{jar.name}",
                "target": jar.name,
                # Die Version stammt aus dem fabric.mod.json des JARs. Das wird
                # vermerkt, damit der Checker sieht, dass sie nicht aus dem
                # offiziellen Pack uebernommen wurde.
                **({"versionFromJar": True} if version else {}),
            }
        )
```

### Fehler 2: Resource Packs und Shader wurden nicht kopiert

Die Allowlist bekam die Eintraege, aber die Dateien wurden nicht nach `files/` kopiert.
Die Quelle wurde nur fuer die Mods gefuellt, deshalb fand `copy_files()` fuer die
Resource Packs und Shader nichts. Zwei Folgen: der Checker meldete die fehlenden Dateien,
und der Client haette die Packs nicht wiederherstellen koennen.

**Fix** in `scripts/generate_allowlist.py`, in `main()`:

```python
    resource_packs: list[dict] = []
    shaders: list[dict] = []
    sources: dict[str, Path] = {}
    pack_sources: dict[str, Path] = {}
    shader_sources: dict[str, Path] = {}
```

```python
        print(f"Resource Packs aus {resource_packs_folder}:")
        resource_packs = scan_folder(resource_packs_folder, "resourcepacks")

        for entry in resource_packs:
            pack_sources[entry["target"]] = resource_packs_folder / entry["target"]

        print(f"Shader aus {shaders_folder}:")
        shaders = scan_folder(shaders_folder, "shaderpacks")

        for entry in shaders:
            shader_sources[entry["target"]] = shaders_folder / entry["target"]
```

und beim Kopieren:

```python
        copy_files(mods, sources, files_root, "mods")
        copy_files(resource_packs, pack_sources, files_root, "resourcepacks")
        copy_files(shaders, shader_sources, files_root, "shaderpacks")
```

---

## 2. Die `Prompt.md` ist weitergegangen

Die Spezifikation hat drei neue Abschnitte bekommen:

* **„Die Allowlist erzeugen"** — die beiden Wege des Generators (offizielles Pack und
  installierte Instanz), was in welchem Ordner landet und warum das offizielle Pack
  keine Resource Packs und keine Shader enthaelt.
* **„Was der Checker verlangt"** — der `versionFromJar`-Vermerk, die Existenz jeder
  `file`-Datei und die Regel, dass die Allowlist genau den Mods der Tabelle
  *Die Mods des offiziellen Produktionspacks* entsprechen muss.
* Der Abschnitt zu `allowed-usernames.json` sagt jetzt genau, was die Ausnahme abdeckt:
  alle Pruefungen und Blockaden, aber nicht `/sc close`, nicht die erzwungenen
  Config-Dateien und nicht das Wiederherstellen der erlaubten Dateien.

Die neue `Prompt.md` holst du dir aus dem Mod-Repo. Sie ist **byteweise** die, die der
Checker im Mod-Repo sieht:

```bash
curl -sfL "https://api.github.com/repos/LeoGoettlinger/Secure-Client/contents/Prompt.md?ref=main" -o /tmp/prompt.json
python3 -c "
import json, base64
data = json.load(open('/tmp/prompt.json'))
open('Prompt.md', 'wb').write(base64.b64decode(data['content']))"
```

Die beiden Skripte liegen dort ebenfalls. Zieh sie am besten alle drei aus dem Mod-Repo,
dann sind sie garantiert gleich:

```bash
for SCRIPT in check_prompt generate_allowlist; do
  curl -sfL "https://api.github.com/repos/LeoGoettlinger/Secure-Client/contents/scripts/${SCRIPT}.py?ref=main" -o "/tmp/${SCRIPT}.json"
  python3 -c "
import json, base64, sys
name = sys.argv[1]
data = json.load(open('/tmp/' + name + '.json'))
open('scripts/' + name + '.py', 'wb').write(base64.b64decode(data['content']))" "${SCRIPT}"
done
```

> `raw.githubusercontent.com` ist in manchen Netzen gesperrt - der Weg über die API geht
> immer. Zuerst prüfen, ob `curl` bei dir durchkommt, sonst die API nehmen.

---

## 3. Die Allowlist braucht einen Eintrag fuer die Mod selbst

Seit der Version **1.1.0** aktualisiert sich die Mod selbst aus dem ModPack-Repo (aktuell
ist die Version **1.1.1**). Dafuer
muss die Allowlist die Mod selbst benennen:

```json
{
  "id": "secureclientadditions",
  "name": "Secure Client Additions",
  "version": "1.1.1",
  "versionFromJar": true,
  "sha256": "8eb0fb04a2f9c6abfa81e2b878258e814610da733e089b5a6ece4aa3f9e1eb42",
  "url": "https://github.com/LeoGoettlinger/Secure-Client/releases/download/v1.1.1/secure-client-additions-1.1.1.jar",
  "target": "secure-client-additions-1.1.1.jar"
}
```

Diesen Eintrag **als erstes** in die Liste `mods` der `secure-client/allowlist.json`
eintragen. Er steht in der `Prompt.md` (Abschnitt *Die Mod aktualisiert sich selbst*) und im
Mod-Repo in `src/test/resources/sc-modpack/allowlist.json` - dort kannst du ihn dir holen.
Im fertigen `docs/sc-modpack.patch` ist er schon enthalten.

So funktioniert es: Der Client vergleicht die `version` aus der Allowlist mit der laufenden
Version. Sind sie gleich, passiert nichts. Sind sie verschieden, holt er die Datei von der
`url`, prueft sie gegen die `sha256` und ersetzt die laufende JAR. Danach startet das Spiel
neu und die neue Version wird verwendet.

Die Mod prueft sich dabei **nicht selbst** - der Eintrag der Mod in der Allowlist ist nur der
Auftrag fuer das Update, nicht eine Erlaubnis, die die Mod pruefen muss. Das ist wichtig,
weil ein Client mit einer aelteren Version sonst seine eigene JAR loeschen wuerde: der Hash
der installierten Datei passt nicht zum Hash der Allowlist, bis das Update durch ist.

**Wichtig:** Steht in der `version` eine **Build-ID** des Launchers statt der echten Version,
startet der Client jedes Mal ein Update, das nichts aendert. Die `version` muss die Version
sein, die im `fabric.mod.json` der JAR steht - hier also die Version des aktuellen
Releases.

**Wenn du eine neue Version veroeffentlichst**, aktualisierst du diesen Eintrag: neue
`version`, neue `sha256` und die `url` des neuen Releases. Den SHA-256 des Release-Assets
liefert die GitHub-API - ohne Angabe des Tags kommt immer das juengste Release:

```bash
gh api repos/LeoGoettlinger/Secure-Client/releases/latest \
  --jq '.assets[] | .digest'
```

Der Eintrag fuer die Mod selbst wird vom Checker **nicht** in der Tabelle *Die Mods des
offiziellen Produktionspacks* verlangt - die 25 Mods des NoRisk-Packs bleiben wie sie sind.

### Den SHA-256 selbst nachsehen

Der Hash im Eintrag muss der des Release-Assets sein. Die GitHub-API liefert ihn - immer
das **juengste** Release:

```bash
gh api repos/LeoGoettlinger/Secure-Client/releases/latest \
  --jq '.assets[] | .name + " " + .digest'
```

Erwartet wird (Stand 1.1.1):

```
secure-client-additions-1.1.1.jar sha256:8eb0fb04a2f9c6abfa81e2b878258e814610da733e089b5a6ece4aa3f9e1eb42
```

**Achtung:** Der Hash muss zur Version im Eintrag gehoeren. Der Hash des Releases 1.0.0
lautet `b58f218c73421ed3822a314fa32604ec0f0617e2df0ed5c7cec9c7b64a82e465`, der von 1.1.0
`476d01e2d9048a7c64988bb9055b6ccba0f9ca350287cefb7844f009207ca5d2` - ein Hash passt immer
nur zu **einer** Version. Mit dem falschen Hash wuerde der Client die Datei als falsch
verwerfen und kein Update machen.

### Wenn eine neue Version der Mod herauskommt

Das Skript `scripts/update_modpack.py` erledigt das von allein. Es uebernimmt den Eintrag
aus der bisherigen Allowlist und holt die Adresse und den Hash des juengsten Releases
ueber die GitHub-API. Danach prueft es das Ergebnis und committet.

Wenn du den Eintrag von Hand pflegst, sind es diese Felder:

1. `version` - die Version aus dem `fabric.mod.json` der JAR (die aus dem Release),
2. `sha256` - der Hash desselben Release-Assets,
3. `url` und `target` - der Dateiname des Release-Assets, meist
   `secure-client-additions/<version>.jar`.

---

## 4. Was du **nicht** änderst

* Die **25 Mods** des offiziellen Packs `norisk-prod` (26.3/Fabric) in
  `secure-client/allowlist.json` bleiben, wie sie sind: alle mit `url`, ohne `version` und
  ohne `sha256`. Nur die Mod selbst kommt dazu (siehe Abschnitt 3).
* `secure-client/main.json` bleibt mit `server.address = play.samplecraft.net`.
* `secure-client/disabled-norisk-functions.json` bleibt leer — die Module werden
  serverseitig abgeschaltet.
* `secure-client/files/` bleibt leer — das offizielle Pack besteht nur aus Mods.
* `scripts/` nicht von Hand aendern - die Skripte stammen aus dem Mod-Repo und werden
  uebernommen. `scripts/update_modpack.py` macht das automatisch.

## 5. Was du **nicht** tust

* **Keine Build-ID in `version`.** Die Spalte `Build` der Tabelle in der `Prompt.md` ist
  die Build-ID des offiziellen Launchers, nicht die Version der Mod. Der Client vergleicht
  `version` mit dem `fabric.mod.json` der installierten Mod — eine Build-ID wuerde als
  Verletzung gelten und die Mod loeschen. Lieber `version: ""` oder die echte Version aus
  dem JAR mit `"versionFromJar": true`.
* **Keine eigene Mod in die Allowlist, die nicht in der Tabelle steht.** Resource Packs
  und Shader darfst du frei ergaenzen, eigene Mods nicht — der Checker vergleicht die
  Allowlist mit der Tabelle *Die Mods des offiziellen Produktionspacks*. **Eine Ausnahme
  gibt es:** die Mod `secureclientadditions` selbst. Sie wird nicht in der Tabelle
  verlangt, aber sie steht in der Allowlist — sonst könnte sich der Client nicht
  aktualisieren.
* **Keine JARs der offiziellen Mods ins Repo legen.** Das offizielle Pack nennt nur
  Adressen; die Allowlist traegt die `url`. Nur Resource Packs und Shader aus einer
  installierten Instanz kommen als Datei nach `files/`.

---

## 6. So pruefst du

```bash
# 1. Alles in einem Schritt: Allowlist erzeugen, pruefen, committen
#    (nimmt eine echte Instanz als Argument, sonst gibt es nichts zu sehen)
python3 scripts/update_modpack.py /pfad/zu/deiner/Instanz /pfad/zu/SC-ModPack
#    Erwartet: "Fehler: 0" und ein Commit. Gepusht wird nicht.

# 2. Nur die Konfiguration pruefen
python3 scripts/check_prompt.py secure-client --strict
#    muss mit "Fehler: 0" enden

# 3. Nur der Generator, ohne Commit
python3 scripts/generate_allowlist.py /pfad/zu/deiner/Instanz
#    Erwartet: Mods, Resource Packs und Shader in der Allowlist,
#    die Dateien unter files/, und der Checker meldet weiterhin "Fehler: 0"
```

**Was nach dem Lauf in der Allowlist stehen muss:**

* die 25 Mods des offiziellen Packs `norisk-prod`,
* die Mod `secureclientadditions` mit `version`, `sha256` und `url` des juengsten
  Releases — als **erster** Eintrag,
* die Resource Packs und Shader der Instanz, mit ihren Dateien unter `files/`.

Und was **nicht** veraendert sein darf: `allowed-usernames.json`, `bans.json`,
`disabled-norisk-functions.json` und `forced-configs/`.

Wenn der Generator bei dir ohne Netz laeuft, ueberspringt er die nicht erreichbaren
Adressen und macht mit den anderen weiter. Das dauert ein paar Minuten, weil je Adresse
erst das Zeitlimit ablaeuft.

**Wenn `Fehler: 0` nicht steht, schick die Ausgabe des Checkers mit** — dann schaue ich
mir das an.
