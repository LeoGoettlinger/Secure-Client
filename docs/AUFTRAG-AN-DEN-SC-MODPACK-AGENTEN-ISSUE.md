# Auftrag an den Agenten im SC-ModPack-Repo

> **Dieser Text ist der neue Stand von SC-ModPack-Issue #15.** Der Text konnte
> nicht direkt in das Issue geschrieben werden, weil der Zugriffstoken des
> Agenten auf dem SC-ModPack-Repo nur lesen darf. Der Inhalt ist derselbe.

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

| Wo die Mod liegt | Was der Client tut |
|---|---|
| `<Instanz>/mods` | gegen die Allowlist geprueft; Verstoss wird gemeldet, die Datei bleibt liegen |
| `<Launcher-Daten>/mod_cache` | gegen die Allowlist geprueft; Verstoss wird gemeldet, die Datei bleibt liegen |
| `.noriskpack` des Administrators | gegen die Allowlist geprueft |

Der Client aendert **keine** Datei: er laedt nichts herunter (ausser sich selbst),
benennt nichts um und loescht nichts. Was nicht passt, meldet er dem Spieler - beim
Start in einem schliessbaren Warnbildschirm, beim Beitritt in einem Bildschirm mit
**"Erneut pruefen"**. Der Ordner, aus dem eine Datei kommt, ist nur eine Information.

**Der Besitzer steht in der Allowlist - als Herkunftsangabe.** Jeder Eintrag kann
`owner` nennen:

* `modpack` - die Datei gehoert zum ModPack. Das ist der Default.
* `launcher` - der offizielle NoRisk-Launcher liefert die Datei aus seinem
  `mod_cache`.
* `player` - der Spieler hat die Datei selbst gelegt.

Die Pruefung liest das Feld **nicht**. Ob eine Datei erlaubt ist, entscheidet allein
der Eintrag, der zu ihr passt. Ein Eintrag mit `optional: true` darf zusaetzlich
fehlen; ist die Datei da, muss sie passen.

Fuer die Mods des **offiziellen Packs** steht `owner: "launcher"` und ihre echte
Adresse vom Launcher-Maven. Fuer eine Mod, die der Administrator ueber die
`.noriskpack` verteilt, steht `owner: "launcher"` und **kein** `file` - ihre JAR
gehoert in die `.noriskpack`, nicht in dieses Repo.

---

## 1a. Die Identitaet einer Datei - das ist der Kern der Sache

Die Allowlist nennt fuer jeden Eintrag die **erlaubte Datei** (`target`). Der Client
vergleicht die Datei, die er gefunden hat, mit dieser Angabe. Das ist strenger, als es
aussieht, und die Strenge ist gewollt.

**Wann zwei Namen dieselbe Datei meinen:**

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
  Kleinbuchstaben - so sehen die Build-Ids von Modrinth aus (`WpLMZKBh`, `kyy7dbrZ`).
* Bei der **Build-Nummer in der Mitte** bleiben die Buchstaben an ihrer Stelle; nur die
  Ziffern sind frei.

**Die beiden Namen muessen dieselbe Form haben.** `sodium.jar` ist **nicht**
`sodium-WpLMZKBh.jar`. Sonst koennte ein Cheat-Client den einfachsten Namen nehmen
und waere die erlaubte Datei.

**Ein Eintrag erlaubt genau die Datei, die er nennt.** Eine Datei, die sich nur so
nennt, ist eine andere Datei: sie gilt nicht als die erlaubte - sie wird gemeldet wie
jeder andere Verstoss. Einen "Schutz" gibt es nicht: was der Eintrag nicht trifft,
ist nicht erlaubt, auch nicht im Mod-Cache des Launchers.

**Die Allowlist entscheidet, nicht der Pfad.** Eine Datei aus dem Mod-Cache des
Launchers, die die Allowlist nicht nennt, ist ein Verstoss: der offizielle Launcher
laedt die Mods des offiziellen Packs und die Mods, die der Spieler mit seinem
eingebauten Mod-Downloader installiert hat, in denselben Cache - der Pfad kann die
beiden nicht unterscheiden, und die Pruefung versucht es nicht.

**Was das fuer dich heisst:** Der `target` eines Eintrags ist die Datei, die geprueft
wird. Er muss der Datei entsprechen, die der Launcher wirklich liefert - und er muss
**weggelassen** werden, wenn die Allowlist die ganze Mod erlauben soll. Der Client
installiert gar nichts; `url` und `file` dokumentieren nur, woher die erlaubte Datei
kommt.

---

## 2. Deine Aufgabe: die Allowlist auf v1.1.9 stellen

Der Client hat das Release **v1.1.9**. In `secure-client/allowlist.json` steht der
Eintrag von `secureclientadditions` noch auf der alten Version. Er muss auf den
neuen Stand:

```json
{
  "id": "secureclientadditions",
  "name": "Secure Client Additions",
  "version": "1.1.9",
  "versionFromJar": true,
  "sha256": "53c918adeda3d2e77be8ccad8d86bc78f889fabbeecbe44f440aa69269dbe731",
  "url": "https://github.com/LeoGoettlinger/Secure-Client/releases/download/v1.1.9/secure-client-additions-1.1.9.jar",
  "target": "secure-client-additions-1.1.9.jar",
  "owner": "modpack"
}
```

Den **SHA-256** holst du dir aus dem Release (der hier eingetragene Wert ist der
richtige - pruefe ihn trotzdem nach, wie unten beschrieben):

* aus dem Text des Releases
  <https://github.com/LeoGoettlinger/Secure-Client/releases/tag/v1.1.9>
* oder aus der API, das ist ohne Download:

  ```bash
  gh api repos/LeoGoettlinger/Secure-Client/releases/tags/v1.1.9 \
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

git checkout -b arena/allowlist-v118   # ein Branch, nicht main
git add -A
git commit -m "Stellt die Allowlist auf v1.1.9 um und bringt die Pruefung fuer 26.3"
git push origin arena/allowlist-v118
```

Danach einen **Pull Request** eroeffnen. Nicht mergen und nicht auf `main` pushen -
das entscheidet der Benutzer.

Der Patch wurde gegen ein **frisches** Clone geprueft: er laesst sich anwenden, und
danach melden alle Pruefungen `Fehler: 0`.

**Pruefe es danach selbst:**

```bash
python3 scripts/check_prompt.py secure-client --strict   # Fehler: 0
python3 scripts/test_check_launcher.py                   # Fehler: 0
python3 scripts/test_generate_allowlist.py               # Fehler: 0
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
* `scripts/check_launcher.py` rechnet die Namen der Mods genauso um, wie der Client
  das tut: dieselbe Form (`PLAIN`, `VERSION`, `BUILD`) auf beiden Seiten, und der
  Besitz wird nur von der Datei geerbt, die der Eintrag **wirklich** nennt.

Der Patch bringt damit drei Aenderungen an den Werkzeugen mit sich:

* **Ziel statt nur Name.** `check_launcher.py` fragt nicht mehr nur nach dem Namen
  einer Mod, sondern nach der **exakten Datei** (`target`). Ein Eintrag ohne `target`
  erlaubt weiterhin jede Datei der Mod; ein Eintrag mit `target` nur die genannte.
* **Der Besitz haengt an der Datei.** Eine Datei, die sich nur wie eine erlaubte Mod
  nennt, erbt den `owner` des Eintrags **nicht** mehr. Sie wird als Fund des
  Spielers gemeldet.
* **Nur ModPack-Dateien werden kopiert.** Der Generator legt nur noch die Dateien ins
  Repository, die dem ModPack gehoeren. Eine Datei des Launchers und eine Datei des
  Spielers gehoeren nicht ins Repository - ihre JAR gehoert in die `.noriskpack`
  des Administrators.

**Der Beleg entscheidet den Besitz.** Ein Lauf gegen eine Instanz **ohne**
`--noriskpack` traegt die Mods des Mods-Ordners als `owner: "player"` ein - der
Pfad kann die eigenen Mods des Administrators und die Mods des Spielers nicht
unterscheiden. Mit `--noriskpack` ist der Besitz bewiesen. Der Entwurf im
Admin-Menue (Seite "Modpack") sagt dasselbe und **raet nicht**.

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
* **Den Besitz nicht raten.** Ohne den Beleg aus der `.noriskpack` gehoert eine
  Datei dem Spieler, bis die Allowlist sie anders nennt.
* **Nicht auf `main` pushen.** Branch, Commit, Push, Pull Request - das Mergen
  entscheidet der Benutzer.

---

## 6. Fertig, wenn

* `python3 scripts/check_prompt.py secure-client --strict` meldet `Fehler: 0`
* `python3 scripts/test_check_launcher.py` meldet `Fehler: 0`
* `python3 scripts/test_generate_allowlist.py` meldet `Fehler: 0`
* der Eintrag `secureclientadditions` in `secure-client/allowlist.json` nennt
  `1.1.9`, den SHA-256 aus dem Release und die URL des Releases `v1.1.9`
* `Prompt.md` und `README.md` nennen **dieselben** Werte im Beispiel
* die Allowlist hat weiterhin **26 Eintraege**: 23 Mods des Produktionspacks,
  `nrc-mini`, `nrc-standalone` und der Client selbst
