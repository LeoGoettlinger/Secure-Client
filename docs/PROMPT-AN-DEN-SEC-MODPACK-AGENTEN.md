# Auftrag an den Agenten im SC-ModPack-Repo

Du arbeitest im Repo **LeoGoettlinger/SC-ModPack**. Der Client
(**LeoGoettlinger/Secure-Client**) ist fertig geprueft und hat ein Release.
Deine Aufgabe ist es, **die Allowlist dieses Repos auf den Stand des Releases zu
bringen** und nichts anderes. Die Allowlist, die der Client benutzt, ist fertig -
du musst sie nicht neu erfinden, sondern nur uebernehmen.

---

## 1. Was der Client macht - kurz, damit du weisst, wofuer die Allowlist da ist

Der Client prueft **jede geladene Mod**, unabhaengig davon, wo sie liegt. Er meldet
dem Server, was er gefunden hat, und der Server entfernt den Spieler, wenn eine Mod
nicht auf der Allowlist steht.

| Wo die Mod liegt | Wer besitzt sie | Was der Client tut |
|---|---|---|
| `<Instanz>/mods` | der Spieler | `.jar` wird zu `.jar.disabled` umbenannt (**nicht** geloescht) |
| `<Launcher-Daten>/mod_cache`, unbekannt | der Spieler | nur gemeldet - der Launcher laedt die Datei sonst wieder herunter |
| `<Launcher-Daten>/mod_cache`, offizielles Pack | der Launcher | nichts |
| `.noriskpack` des Administrators | der Launcher | nichts |

**Der Besitzer steht in der Allowlist.** Jeder Eintrag nennt `owner`:

* `modpack` - das ModPack besitzt die Datei. Der Client laedt sie, aktualisiert sie
  und ersetzt sie, wenn sie fehlt. Das ist der Default.
* `launcher` - der offizielle NoRisk-Launcher besitzt die Datei. Der Client laedt sie
  **nicht**: der Launcher liefert sie aus seinem `mod_cache`. Zwei Kopien derselben
  Mod lassen das Spiel nicht starten.
* `player` - der Spieler hat die Datei selbst gelegt.

Fuer die Mods des **offiziellen Packs** steht `owner: "launcher"` und ihre echte
Adresse vom Launcher-Maven. Fuer eine Mod, die der Administrator ueber die
`.noriskpack` verteilt, steht `owner: "launcher"` und **kein** `file` - ihre JAR
gehoert in die `.noriskpack`, nicht in dieses Repo.

---

## 2. Deine Aufgabe: die Allowlist auf v1.1.8 stellen

Der Client hat das Release **v1.1.8**. In `secure-client/allowlist.json` steht der
Eintrag von `secureclientadditions` noch auf der alten Version. Er muss auf den
neuen Stand:

```json
{
  "id": "secureclientadditions",
  "name": "Secure Client Additions",
  "version": "1.1.8",
  "versionFromJar": true,
  "sha256": "01dd67e4c4779bed82f81f765a32e9589d9495a8b97f3bfd221417e9949e1aad",
  "url": "https://github.com/LeoGoettlinger/Secure-Client/releases/download/v1.1.8/secure-client-additions-1.1.8.jar",
  "target": "secure-client-additions-1.1.8.jar",
  "owner": "modpack"
}
```

Den **SHA-256** holst du dir aus dem Release (der hier eingetragene Wert ist der
richtige - pruefe ihn trotzdem nach, wie unten beschrieben):

* aus dem Text des Releases
  <https://github.com/LeoGoettlinger/Secure-Client/releases/tag/v1.1.8>
* oder aus der API, das ist ohne Download:

  ```bash
  gh api repos/LeoGoettlinger/Secure-Client/releases/tags/v1.1.8 \
    --jq '.assets[] | .name + " " + .digest + " " + (.size|tostring)'
  ```

  `digest` ist `sha256:<Hash>` - der Teil hinter dem Doppelpunkt ist der SHA-256.
  **Beide Wege muessen uebereinstimmen.** Der Hash des Assets wird **nicht**
  aus dem Asset selbst berechnet, sondern von GitHub bei jedem Upload berechnet -
  er ist damit unabhaengig bestaetigt.

**Zwei Stellen muessen zugleich geaendert werden:** `secure-client/allowlist.json`
und das Beispiel in `Prompt.md` **und** in `README.md`. `scripts/check_prompt.py`
vergleicht Beispiel und Allowlist - aendert man nur eine Stelle, meldet das Skript
einen Fehler.

---

## 3. Den Patch anwenden - das ist der empfohlene Weg

Der Client liefert den fertigen Patch mit. Er traegt **beides**: die Allowlist auf
den neuen Stand **und** die zweite Pruefung des offiziellen Launchers fuer 26.3.

```bash
git clone https://github.com/LeoGoettlinger/SC-ModPack.git
cd SC-ModPack

curl -O https://raw.githubusercontent.com/LeoGoettlinger/Secure-Client/main/docs/sc-modpack.patch
git apply --check sc-modpack.patch     # erst pruefen
git apply sc-modpack.patch

git add -A
git commit -m "Stellt die Allowlist auf v1.1.8 um und bringt die Pruefung fuer 26.3"
git push origin main
```

Der Patch wurde gegen ein **frisches** Clone geprueft: er laesst sich anwenden, und
danach melden alle Pruefungen `Fehler: 0`.

**Pruefe es danach selbst:**

```bash
python3 scripts/check_prompt.py secure-client      # Fehler: 0
python3 scripts/test_check_launcher.py             # Fehler: 0
python3 scripts/test_generate_allowlist.py         # Fehler: 0
```

---

## 4. Was der Patch noch mitbringt (der Grund fuer die zweite Pruefung)

Der offizielle NoRisk-Launcher wurde am Quelltext geprueft (Commit `d1be601`), und
zwar **ausschliesslich fuer Minecraft 26.3**. Zwei Aenderungen gehen deshalb in die
Skripte:

* `scripts/generate_allowlist.py` kennt jetzt **`--noriskpack`**: die Mods, die der
  Administrator ueber die `.noriskpack` verteilt, werden **nicht** als Spieler-Mod
  eingetragen. **Ohne** diese Option nimmt der Generator eine fremde Spieler-Mod als
  Mod des Administrators auf und gibt sie frei.
* `scripts/check_launcher.py` normalisiert die Namen der Mods, bevor er sie
  vergleicht.

Die **Allowlist fuer 26.3 enthaelt 23 Mods** des Produktionspacks
`packs/norisk-prod.json` aus <https://github.com/NoRiskClient/nrc-configs>. Jeder
einzelne Eintrag wurde geprueft: `url`, `target`, `owner` und `name` stimmen mit den
Produktionsdaten ueberein.

Die zwei Mods des Produktionspacks, die **nicht** in der Allowlist stehen
(`nrc-mixin-bootstrap`, `optifine`), haben **keine** Kompatibilitaet fuer 26.3 - sie
gibt es nur fuer Legacy-Forge (1.7.10, 1.8.9, 1.12.2). Das Weglassen ist richtig.

Zusaetzlich gehoeren `nrc-mini` und `nrc-standalone` in die Allowlist: das sind
Alternativen zum Produktionspack, sie werden bei `norisk-prod` nie geladen.

---

## 5. Was du **nicht** aendern darfst

* **Nichts loeschen.** Der Client loescht keine Dateien des Spielers - er benennt sie
  in `.disabled` um. Wenn du hier oder dort ein Skript findest, das `rm` benutzt,
  ist das ein Fehler.
* **Die Mods des offiziellen Packs nicht als eigene Dateien ins Repo legen.** Sie
  gehoeren dem Launcher. Sie stehen mit ihrer Adresse in der Allowlist.
* **Die `owner`-Angaben nicht vereinheitlichen.** `launcher` und `modpack` haben
  verschiedene Bedeutung, und `player` bedeutet, dass der Spieler die Datei selbst
  gelegt hat.
* **Keine neuen Mods in die Allowlist eintragen**, die nicht im Produktionspack
  stehen. `check_prompt.py` meldet jede Mod, die entweder nicht dokumentiert oder
  keine eigene Mod des Administrators ist.

---

## 6. Fertig, wenn

* `python3 scripts/check_prompt.py secure-client` meldet `Fehler: 0`
* `python3 scripts/test_check_launcher.py` meldet `Fehler: 0`
* `python3 scripts/test_generate_allowlist.py` meldet `Fehler: 0`
* der Eintrag `secureclientadditions` in `secure-client/allowlist.json` nennt
  `1.1.8`, den SHA-256 aus dem Release und die URL des Releases `v1.1.8`
* `Prompt.md` und `README.md` nennen **dieselben** Werte im Beispiel
