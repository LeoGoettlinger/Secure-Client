# Handover an den lokalen Agenten — Stand v1.2.0

Dieser Text ist das Delta zum vollständigen Prompt
`docs/PROMPT-FUER-DEN-LOKALEN-AGENTEN.md` im Secure-Client-Repo (dort alles
ausführlich: Rückfragen, Behauptungen B1–B10, Werkzeuge, Bericht). Was dort steht,
gilt weiter — hier steht nur, was sich mit dem Release **v1.2.0** geändert hat und
was du jetzt an der echten Installation prüfen sollst. Maßgeblich ist die neue
`Prompt.md` aus dem Tag `v1.2.0`.

---

## 1. Was sich mit v1.2.0 geändert hat

Das **Besitzer-Modell ist gefallen**. Der Client **prüft nur noch**:

* Er lädt **keine** Datei herunter (außer sich selbst beim Selbst-Update), benennt
  nichts um, sperrt nichts und löscht nichts. Verstösse meldet er dem Spieler
  (schließbarer Warnbildschirm beim Start, Beitritts-Blockade mit **„Erneut
  prüfen“**) und dem Server, der den Spieler hinauswirft.
* Erlaubt ist allein, was die Allowlist nennt — nach Name/ID, `version`, `sha256`.
  Wo eine Datei liegt (auch im Mod-Cache des Launchers) und wer sie hingelegt hat,
  entscheidet nichts mehr. Ein Eintrag kennt keine Herkunft: das Feld `owner`
  ist entfernt und wird, wenn eine ältere Allowlist es noch trägt, ignoriert.
* Neu: **`"optional": true`** — die Datei darf fehlen; ist sie da, muss sie passen.
* `forcedConfigFiles` und `restoreMissingFiles` werden gelesen, aber **nicht mehr
  angewendet**.
* Das Report-Protokoll ist **Version 3**. Ein Client ab v1.1.9 aktualisiert sich
  beim Start selbst auf v1.2.0, sobald der neue Self-Eintrag in der Allowlist
  steht — die Spieler müssen nichts von Hand tun.

Für deine Prüfungen heißt das: Die alten Erwartungen „die Datei wird gesperrt
(umbenannt in `.disabled`)“ und „erlaubte Dateien werden nachgeladen“ sind
**überholt**. Richtig ist jetzt: Verstoss wird gemeldet, Datei bleibt unverändert
liegen, der Spieler entfernt sie selbst, und „Erneut prüfen“ bestätigt danach den
sauberen Stand.

## 2. Deine Aufgaben

### 2.1 Werkzeuge aktualisieren

Hole dir `Prompt.md` und die Skripte aus dem Tag `v1.2.0` des Secure-Client-Repos
(z. B. Checkout dieses Repos auf dem Stand des Tags), statt die alten Fassungen zu
benutzen:

* `Prompt.md`
* `scripts/check_launcher.py`, `scripts/check_prompt.py`
* `scripts/generate_allowlist.py`
* `scripts/test_generate_allowlist.py`, `scripts/test_check_launcher.py`

`docs/sc-modpack.patch` aus dem Secure-Client-Repo ist noch auf dem alten Stand —
nicht verwenden.

### 2.2 Allowlist bereitstellen

Du brauchst die neue `allowlist.json` aus dem SC-ModPack-Repo
(LeoGoettlinger/SC-ModPack). Stand der Dinge: Der Agent dort aktualisiert sie auf
v1.2.0 (eigener Handover-Prompt). Falls sie dort noch nicht liegt, erzeuge sie
lokal mit dem neuen Generator:

```bash
python3 scripts/generate_allowlist.py "<Pfad zur Instanz>"
```

Prüfe danach im Ergebnis: Der Self-Eintrag nennt `1.2.0` mit SHA-256
`61a1759556f2d3c20e1e21fb1c8757d18cc559ea20de2af068fa19454b3c3581`;
`nrc-mini` und `nrc-standalone` tragen `"optional": true`.

### 2.3 Gegen den Launcher prüfen (Kernstück)

```bash
python3 scripts/check_launcher.py "<Instanz>" \
    --allowlist secure-client/allowlist.json \
    --loader-mods "<Pfad aus fabric.modsFolder>"
```

Erwartung: `Fehler: 0`. Wichtig ist die neue Strenge: Eine Mod im **Mod-Cache** des
Launchers, die nicht in der Allowlist steht — etwa eine über den eingebauten
Mod-Downloader installierte — ist jetzt ein **Fehler**, kein Hinweis mehr. Die
`quelle`-Spalte (Mod-Cache / verwalteter Ordner / Mods-Ordner) ist nur noch
Information zur Herkunft. Melde jeden Fehler mit Dateiname und Herkunft; baue die
Allowlist nicht eigenmächtig um, ohne es zu berichten.

### 2.4 Mod-Installer-Test mit neuer Erwartung

Der wichtigste Einzelfall (Abschnitt 5.6 im vollständigen Prompt), jetzt mit
geänderten Erwartungen:

1. Mod über den **Mod-Installer des Launchers** installieren, die **nicht** in der
   Allowlist steht. Belegen, dass sie geladen wird (liegt im flachen
   `<Instanz>/mods` und in der Meta-Datei des Launchers).
2. Spiel starten: Die Mod muss als **Verstoss** gemeldet werden — Warnbildschirm
   beim Start, Beitritt blockiert. Die Datei **bleibt unverändert liegen** (kein
   `.disabled`, kein Löschen). Fehlt die Meldung, ist das ein Fehler — melde ihn.
3. `check_launcher.py` muss für diese Mod einen **Fehler** melden
   (`fehlt_in_allowlist`) — auch wenn die JAR im Cache läge.
4. Datei entfernen (wie es der Spieler tun muss) und im Beitritts-Bildschirm
   **„Erneut prüfen“** drücken: Der Stand muss sauber werden, Beitritt möglich.
   `check_launcher.py` muss wieder `Fehler: 0` melden.

### 2.5 Behauptungen B1–B10 kurz nachziehen

Arbeite die Liste im vollständigen Prompt ab und markiere jede Behauptung
`bestätigt` / `widerlegt` / `nicht prüfbar` — mit den **neuen** Konsequenzen aus
Abschnitt 1 oben (kein Sperren, kein Nachladen, Cache-Mods sind Verstoesse, wenn
sie nicht in der Allowlist stehen).

## 3. Was du ablieferst

* Die Ausgabe von `check_launcher.py` (Fehlerfreiheit oder die einzelnen Befunde
  mit Dateiname und Herkunft).
* Das Ergebnis des Mod-Installer-Tests (Schritt für Schritt mit Belegen).
* Die B1–B10-Tabelle mit Belegen.
* Den Diff der Allowlist, falls du sie lokal erzeugt hast.
* Alles Offene explizit benannt (fehlende `.noriskpack`, unerreichbare Hosts,
  Fragen ohne Antwort).

**Kein Push** ohne Freigabe des Benutzers — Commit lokal bzw. im ModPack-Repo nur
nach Rückfrage (Abschnitt 1 des vollständigen Prompts).

## 4. Fertig, wenn

* `check_launcher.py` gegen die neue Allowlist `Fehler: 0` meldet **oder** jeder
  verbleibende Fehler mit Beleg im Bericht steht.
* Der Mod-Installer-Test das neue Verhalten belegt (Meldung statt Sperre, Datei
  bleibt, „Erneut prüfen“ wird sauber).
* Der Bericht vollständige Angaben zu Instanz, Repo und offen gebliebenen Punkten
  enthält.
