# Auftrag an den lokalen Agenten

*Was sich geändert hat — sonst nichts. Die Spezifikation steht in `Prompt.md`; bei
Widersprüchen gilt sie.*

Du arbeitest auf diesem Rechner. Es geht nur um **eine** Allowlist:
`secure-client/allowlist.json` im SC-ModPack-Repo.

**1. Ein Lauf gegen die Instanz löscht die offiziellen Mods nicht mehr.**
`scripts/generate_allowlist.py` hat die 23 Mods des offiziellen Produktionspacks
(`sodium`, `simple-voice-chat`, `fabric-api`, `modmenu`, …) aus der Allowlist entfernt —
sie liegen nicht in der Instanz, sondern im Mod-Cache des offiziellen Launchers. Jetzt
bleiben sie stehen. **Prüfe das nach dem Lauf:** die 25 offiziellen Mods müssen noch da
sein, dazu die eigenen Mods des Administrators.

**2. Deine eigenen Mods kommen in die Allowlist, nicht in die `Prompt.md`.**
Der Checker nimmt jetzt Einträge an, die einen `sha256` aus einer JAR haben und **keine**
`url` nennen. Dafür musst du **nichts** in `Prompt.md` eintragen.

**3. Neues Werkzeug: `scripts/check_launcher.py`.**
Es liest die Listendatei des offiziellen Launchers (`nrc_fabric_mods_*.txt`), teilt jede
Datei genau so zu wie der Client (Mod-Cache ⇒ Launcher, Dateien im Spielverzeichnis ⇒
Spieler) und vergleicht sie mit der Allowlist:

```bash
python3 scripts/check_launcher.py "<Instanz>" \
    --allowlist secure-client/allowlist.json \
    --loader-mods "<Pfad aus fabric.modsFolder>"
```

`Fehler: 0` heißt: alles, was bei diesem Spieler läuft, ist abgedeckt. Findet das
Skript eine Mod, die läuft, aber nicht in der Allowlist steht, hole sie nach. Es meldet
auch Hash-Abweichungen (Allowlist und `.noriskpack` stammen nicht aus derselben JAR).

**4. Neu prüfen: der Mod-Installer des Launchers.**
Füge über den **Mod-Installer** des offiziellen Launchers eine Mod hinzu, die nicht in
der Allowlist steht, und prüfe in fünf Schritten:

1. Vorher `<Instanz>/mods` mit `ls` und `sha256sum` festhalten.
2. Mod über den Mod-Installer installieren (nicht von Hand) — den genauen Dateinamen merken.
3. Belegen, dass sie geladen wird: sie liegt im **flachen** `<Instanz>/mods/` **und** in der
   Listendatei (`grep -F "<Dateiname>" "<nrc_fabric_mods_*.txt>"`). Ohne diesen Treffer ist
   der Test ungültig.
4. Nach dem Start muss sie als **Verstoss** gemeldet sein (Warnbildschirm, Beitritts-
   Blockade mit „Erneut prüfen") — die `.jar` liegt **weiterhin unverändert** da: der
   Client benennt nichts um und löscht nichts.
5. Entferne die Datei (wie es der Spieler tun muss) und prüfe erneut (Knopf oder
   Neustart): sie steht **nicht mehr** in der Listendatei und wird nicht mehr geladen.
   Solange sie im Spiel liegt und nicht in der Allowlist steht, wirft der Server den
   Spieler hinaus. Das ist richtig.

Mit dem Werkzeug aus Punkt 3 muss dabei, solange die Mod läuft, ein **Fehler** stehen
(`fehlt_in_allowlist`); nach dem Entfernen wieder `Fehler: 0`.

**5. Der Client ändert keine Datei.** Eine fremde Datei wird **gemeldet** (Spieler und
Server) — sie bleibt unverändert liegen, bis der Spieler sie selbst entfernt. Ein
Hash-Unterschied bei einer gepinnten Datei ist derselbe Fall: Verstoss, Datei bleibt.

**6. Fertig, wenn** `check_prompt.py secure-client --strict` und `check_launcher.py`
beide `Fehler: 0` melden. Commit im ModPack-Repo, **kein Push** — das entscheidet der
Benutzer.
