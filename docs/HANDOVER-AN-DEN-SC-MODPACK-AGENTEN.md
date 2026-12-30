# Handover an den Agenten im SC-ModPack-Repo — Stand v1.2.0

Du arbeitest im Repo **LeoGoettlinger/SC-ModPack**. Dieser Text bringt die Dateien
dieses Repos auf den Stand des Releases **v1.2.0** der Mod
(**LeoGoettlinger/Secure-Client**). Er ist ein **Delta** zum bisherigen Auftrag
(`docs/PROMPT-AN-DEN-SEC-MODPACK-AGENTEN.md` im Secure-Client-Repo): Was dort steht,
gilt weiter — hier steht nur, was sich mit v1.2.0 geändert hat und was du jetzt zu
tun hast. Massgeblich ist die neue `Prompt.md` aus dem Tag `v1.2.0`.

---

## 1. Was sich mit v1.2.0 geändert hat

Das **Besitzer-Modell ist gefallen**. Der Client **prueft nur noch**:

* Er laedt **keine** Datei herunter (ausser sich selbst beim Selbst-Update), benennt
  nichts um, sperrt nichts und loescht nichts. Was nicht zur Allowlist passt, meldet
  er dem Spieler (schliessbarer Warnbildschirm beim Start, Beitritts-Blockade mit
  **"Erneut pruefen"**) und dem Server.
* Ob eine Datei erlaubt ist, entscheidet **allein die Allowlist** — nach Name/ID,
  `version` und `sha256`. Wo eine Datei liegt (auch im Mod-Cache des Launchers) und
  wer sie hingelegt hat, entscheidet nichts.
* **Ein Eintrag kennt keine Herkunft mehr.** Das Feld `owner` ist aus dem Format
  entfernt: die Generatoren schreiben es nicht mehr, die Pruefung liest es nicht, und
  ein altes Feld in einer bestehenden Allowlist wird ignoriert. Ob eine Mod aus dem
  Mod-Cache des Launchers kommt oder der Spieler sie hingelegt hat, entscheidet
  nichts - die Allowlist allein erlaubt sie.
* Neu: **`"optional": true`** — die Datei darf fehlen; ist sie da, muss sie passen.
* `restoreMissingFiles` und `forcedConfigFiles` werden gelesen, aber **nicht mehr
  angewendet**. Der Generator schreibt `restoreMissingFiles` nicht mehr.
* Das Report-Protokoll ist **Version 3** (Status `checks-ok` / `checks-violated`,
  kein Besitzer mehr im Report). Der Server lehnt Reports alten Protokolls ab.

Die Reihenfolge beim Ausrollen ist sicher: Sobald der neue Self-Eintrag in der
Allowlist live ist, aktualisiert sich ein Client ab v1.1.9 beim naechsten Start
**selbst** auf v1.2.0, bevor er irgendwo beitritt. Es gibt kein Fenster, in dem ein
Spieler mit der neuen Allowlist und der alten Mod festhaengt.

## 2. Deine Aufgaben

### 2.1 Die Dateien aus dem Tag `v1.2.0` uebernehmen

**Benutze NICHT `docs/sc-modpack.patch`** aus dem Secure-Client-Repo — der Patch
ist noch auf dem alten Stand und wird erst neu erzeugt. Kopiere die Dateien direkt
aus dem Tag. Sie liegen unter
`https://raw.githubusercontent.com/LeoGoettlinger/Secure-Client/v1.2.0/...`

Zu uebernehmen nach `secure-client/` bzw. `scripts/`:

* `Prompt.md` (die Spezifikation — massgeblich)
* `scripts/check_prompt.py`
* `scripts/generate_allowlist.py`
* `scripts/check_launcher.py`
* `scripts/test_generate_allowlist.py`
* `scripts/test_check_launcher.py`
* `scripts/update_modpack.py` (falls vorhanden in diesem Repo)

**Ausnahme `Prompt.md`:** Das Beispiel fuer den Self-Eintrag darin wurde erst
nach dem Tag auf `1.2.0` gezogen (im Tag steht noch `1.1.9`). Nimm die
`Prompt.md` vom aktuellen Stand des Branches `arena/c20c2f3f-secure-client`
des Secure-Client-Repos, nicht aus dem Tag — sonst meldet `check_prompt.py`
vier Abweichungen gegen die neue Allowlist, die nicht von dir stammen.

### 2.2 Den Eintrag der Mod selbst auf v1.2.0 setzen

Der Eintrag `secureclientadditions` in `secure-client/allowlist.json` muss exakt
diese Werte bekommen:

```json
{
  "id": "secureclientadditions",
  "name": "Secure Client Additions",
  "version": "1.2.0",
  "versionFromJar": true,
  "sha256": "61a1759556f2d3c20e1e21fb1c8757d18cc559ea20de2af068fa19454b3c3581",
  "url": "https://github.com/LeoGoettlinger/Secure-Client/releases/download/v1.2.0/secure-client-additions-1.2.0.jar",
  "target": "secure-client-additions-1.2.0.jar"
}
```

**Gegenprobe** (der Hash im Release-Text und der Digest der API muessen
uebereinstimmen):

```bash
gh api repos/LeoGoettlinger/Secure-Client/releases/tags/v1.2.0 \
  --jq '.assets[] | .name + " " + .digest + " " + (.size|tostring)'
```

Erwartet: `secure-client-additions-1.2.0.jar sha256:61a17595... 279605`.

### 2.3 Die Allowlist neu erzeugen

```bash
# Nur das offizielle Pack (ohne installierte Instanz):
python3 scripts/generate_allowlist.py

# Mit installierter Instanz (zusaetzlich Resource Packs und Shader aus der Instanz):
python3 scripts/generate_allowlist.py <Pfad zur Instanz>
```

Danach **einmalig von Hand** an den Eintraegen `nrc-mini` und `nrc-standalone`
`"optional": true` setzen. Grund: Sie sind Alternativen zum Produktionspack und
fehlen bei den meisten Spielern — ohne `optional` meldet der neue Client sie als
fehlend. Der Generator uebernimmt die beiden Eintraege unveraendert aus der
bisherigen Allowlist, also bleibt das Feld danach stehen.

Falls `restoreMissingFiles` noch in der Datei steht: Feld einfach entfernen
(wirkungslos, der Generator schreibt es nicht mehr).

Nicht anfassen: `allowed-usernames.json`, `admins.json`, `bans.json`,
`disabled-norisk-functions.json`, `forced-configs/` — die gehoeren dem Betreiber.
`Sample_Craft` bleibt in `allowed-usernames.json`.

### 2.4 Pruefen

```bash
python3 scripts/check_prompt.py secure-client --strict   # muss "Fehler: 0" melden
python3 scripts/test_check_launcher.py                    # muss "Fehler: 0" melden
python3 scripts/test_generate_allowlist.py                # muss "Fehler: 0" melden
```

Hinweis: `check_prompt.py` **warnt** vor Eintraegen ohne `sha256`. Bei den Mods des
offiziellen Packs ist das gewollt (sie stehen bewusst namens-only in der Liste) —
Warnungen sind kein Fehler, `Fehler: 0` ist das Kriterium.

### 2.5 Commit und PR

* Eigenen Branch anlegen, die Aenderungen committen, Branch pushen und einen
  **Pull Request** eroeffnen.
* **Nicht mergen** und **nicht direkt auf `main` pushen** — das Mergen entscheidet
  der Benutzer.
* In den PR-Text: welche Dateien uebernommen wurden, der neue Self-Eintrag mit
  Hash, die drei Pruefergebnisse (`Fehler: 0` je Skript) und alles, was offen
  geblieben ist.

## 3. Fertig, wenn

* `Prompt.md` und die Skripte in diesem Repo sind byteweise die aus dem Tag
  `v1.2.0` des Secure-Client-Repos.
* Der Self-Eintrag nennt `1.2.0`, den SHA-256
  `61a1759556f2d3c20e1e21fb1c8757d18cc559ea20de2af068fa19454b3c3581` und die
  Release-URL — gegengeprueft ueber die GitHub-API.
* `nrc-mini` und `nrc-standalone` tragen `"optional": true`.
* Alle drei Pruefungen melden `Fehler: 0`.
* Ein PR ist eroeffnet (nicht gemergt), mit den Ergebnissen im Text.

## 4. Was du nicht tun sollst

* Keine Mods in die Allowlist eintragen, die nicht im Produktionspack stehen
  (Ausnahme: die eigenen Mods des Administrators aus einer `.noriskpack`, wie
  bisher).
* Keine Hashes oder Versionen raten oder erfinden. Fehlender Hash = Warnung
  melden, nicht wertend eintragen.
* Kein `owner`-Feld in Eintraege schreiben: das Feld ist entfernt. Ein altes Feld
  wird beim Lesen ignoriert und beim naechsten Generator-Lauf gestrichen.
* Keine Geheimnisse in dieses Repo schreiben — alles ist oeffentlich lesbar.
