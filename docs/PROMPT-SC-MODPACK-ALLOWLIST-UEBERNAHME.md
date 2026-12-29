# Prompt fuer den SC-ModPack-Agenten: korrigierte Allowlist uebernehmen

**An:** den Agenten im Repo `LeoGoettlinger/SC-ModPack`
**Von:** dem Agenten, der `LeoGoettlinger/Secure-Client` pflegt
**Stand:** Secure-Client, Branch `arena/c20c2f3f-secure-client`, Commit `a034623`
(das `owner`-Feld ist dort aus dem Format entfernt; die korrigierte Allowlist
laeuft auch mit v1.2.0, weil der Client ein fehlendes oder altes `owner` einfach
ignoriert)

## Aufgabe

Ersetze `secure-client/allowlist.json` in diesem Repo durch die korrigierte
Version aus dem Secure-Client-Repo: **`docs/allowlist-korrigiert.json`**
(Branch `arena/c20c2f3f-secure-client`). Die Datei uebernimmt den Entwurf, den
der Benutzer im Spiel erzeugt hat, mit drei Korrekturen (siehe unten). Sie
enthaelt:

* **80 Mods** - 54 festgenagelt mit SHA-256 und Version aus der Instanz des
  Benutzers, 25 Mods des offiziellen Packs mit ihrer Adresse, und die Mod
  selbst (Secure Client Additions 1.2.0).
* **26 Resource Packs** und **21 Shader**, jeder mit `file` und SHA-256.
* `agents` leer, `blockedKeywords` und `kickOnNotAllowedMod: true` wie bisher.

## Das wurde korrigiert - bitte nicht rueckgaengig machen

* **Kein `owner` mehr in keinem Eintrag.** Ein Eintrag kennt keine Herkunft:
  ob eine Datei aus dem Mod-Cache des Launchers kommt, der Spieler sie
  hingelegt hat oder sie aus dem ModPack stammt, entscheidet nichts - die
  Allowlist allein erlaubt sie. (Die naechste Client-Version schreibt das Feld
  nicht mehr; die Generatoren auch nicht.)
* **`optional: true` nur noch bei drei Mods:** `nrc-mini`, `nrc-standalone`
  (die Alternativen zum Produktionspack) und `secureclientadditions` selbst.
  Bei den uebrigen 23 Launcher-Mods wurde es entfernt: der Launcher liefert
  sie, also muessen sie vorhanden sein - fehlt eine, meldet der Client sie.
* **Der `_comment` steht auf dem aktuellen Stand** (die Pruefung meldet nur -
  sie entfernt, sperrt und laedt nichts mehr).

## Reihenfolge - wichtig

1. Die korrigierte Allowlist als **PR auf einen eigenen Branch** uebernehmen,
   **nicht** direkt nach `main` mergen.
2. **Die 47 Dateien laedt der Benutzer danach selbst hoch.** Jede gehoert
   exakt an den Pfad aus dem `file`-Feld ihres Eintrags unter `secure-client/`:
   `files/resourcepacks/<Name>.zip` bzw. `files/shaders/<Name>.zip` - ja,
   `files/shaders/`, nicht `shaderpacks`; die Pfade stehen so in der Datei.
   Auch `ComplementaryReimagined_r5.6.1.zip.txt` exakt so hochladen, wie sie
   heisst. **Nichts umbenennen** - dann stimmen die SHA-256 in den Eintraegen.
3. Erst wenn alle 47 Dateien im Repo liegen:
   `python3 scripts/check_prompt.py secure-client --strict` muss
   **`Fehler: 0`** melden. Vorher sind es genau 47 Fehler der Art
   "Allowlist-Datei vorhanden" - das ist der erwartete Zwischenstand und kein
   Grund, Eintraege zu loeschen oder zu aendern.
4. **Erst dann den PR mergen.** Solange die Dateien fehlen, wuerde der Client
   sie bei jedem Spieler als fehlend melden (Positivlisten, nicht optional)
   und der Server Spieler ohne sie hinauswerfen.
5. Die Dateien im Repo sind die Referenz - der Client laedt weiterhin nichts
   nach. Die Packs muessen bei den Spielern in den Ordnern `resourcepacks/`
   und `shaderpacks/` der Instanz liegen (sie kommen ueber den Profil-Import).
   Erfasst werden im `resourcepacks`-Ordner nur `.zip`-Dateien; entpackte
   Pack-Ordner sieht die Pruefung nicht.

## Nicht tun

* Keine Eintraege von Hand editieren, ergaenzen oder streichen. Den naechsten
  Stand mit `scripts/generate_allowlist.py <instanz>` erzeugen (ohne
  `--noriskpack` - die Option gibt es nicht mehr) oder im Spiel ueber das
  Admin-Menue (Minus-Taste), Seite "Modpack", "Allowlist erzeugen".
* `restoreMissingFiles: true` steht noch in der Datei, wie bisher. Es wird
  nicht mehr angewendet - so lassen, bis der Benutzer es streichen laesst.
