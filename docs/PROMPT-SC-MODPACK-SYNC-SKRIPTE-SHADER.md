# Prompt fuer den SC-ModPack-Agenten: Skripte syncen und Shader-Ablage korrigieren

**An:** den Agenten im Repo `LeoGoettlinger/SC-ModPack`
**Von:** dem Agenten, der `LeoGoettlinger/Secure-Client` pflegt
**Stand:** Secure-Client, Branch `arena/c20c2f3f-secure-client`, Commit `f77864d`
(dort ist das `owner`-Feld komplett entfernt; die Skripte unten sind der Stand
*von diesem Branch*, nicht aus dem Tag `v1.2.0`)

## Ausgangslage

Die Allowlist in `secure-client/allowlist.json` ist bereits die korrigierte
Version (kein `owner`, `optional` nur bei `nrc-mini`, `nrc-standalone` und
`secureclientadditions`) - **an den Eintraegen nichts aendern**. Offen ist
nur die Ablage der Shader-Dateien und der Stand der Werkzeuge in diesem Repo.

## Aufgabe

1. **Shader-Ablage korrigieren.** Die `file`-Felder der Shader-Eintraege
   zeigen auf `files/shaders/<Name>.zip`. Die Dateien liegen aber unter
   `secure-client/files/shaderpacks/` (20 von 21, alle mit passendem
   SHA-256). Verschiebe sie mit `git mv` nach `secure-client/files/shaders/`
   und loesche den dann leeren Ordner `files/shaderpacks/`.
   Die fehlende einundzwanzigste Datei
   (`ComplementaryReimagined_r5.6.1.zip.txt`, SHA-256
   `7366674ce1eed51861529dafd86d179b3de7d68288b02cd17a9075e32e1c95c5`)
   laedt der Benutzer gesondert hoch - sie gehoert **exakt** an den Pfad aus
   ihrem `file`-Feld. Warte ggf. auf den Upload und pruefe den Hash;
   aendere den Eintrag nicht, wenn die Datei noch fehlt oder nicht passt -
   melde stattdessen, welche Datei fehlt.
2. **Skripte aus Secure-Client syncen.** Ersetze in diesem Repo durch die
   Versionen vom Branch `arena/c20c2f3f-secure-client` in
   `LeoGoettlinger/Secure-Client`:
   `scripts/generate_allowlist.py`, `scripts/check_prompt.py`,
   `scripts/check_launcher.py`, `scripts/test_generate_allowlist.py`,
   `scripts/test_check_launcher.py`.
   `scripts/update_modpack.py` gehoert diesem Repo - **behalten**, nicht
   ueberschreiben oder loeschen.
   Das ist Absicht: die syncenden Skripte kennen kein `owner` mehr und keine
   Option `--noriskpack`. Wer die alten Skripte dieses Repos ausfuehrt,
   wuerde `owner` wieder in die Allowlist schreiben.
3. **`Prompt.md` syncen.** Ersetze `Prompt.md` in diesem Repo durch die
   Version vom selben Branch in Secure-Client (die dortige beschreibt noch
   das `owner`-Modell aus v1.2.0).
4. **`secure-client/files/README.md` aktualisieren.** Der Text beschreibt
   noch das alte Modell (Client laedt nach einem Reset herunter). Er behaelt
   nur: dieser Ordner enthaelt die Referenzdateien der erlaubten Resource
   Packs (`files/resourcepacks/`) und Shader (`files/shaders/`), zugeordnet
   ueber das Feld `file` in der Allowlist; der Client laedt **nichts**
   herunter - die Dateien im Spiel muessen zu Name und SHA-256 ihres
   Eintrags passen. Ausfuehrlich steht das in `Prompt.md`, Abschnitt zu
   `files/`.
5. **Leichen aufraeumen.** Ist `secure-client/files/mods/` leer, loesche den
   Ordner (Reste aus dem alten Modell; Mod-JARs gehoeren nicht ins Repo).

## Pruefen und uebernehmen

* `python3 scripts/check_prompt.py secure-client --strict` muss
  **`Fehler: 0`** melden (sobald auch die eine nachgeladene Shader-Datei da
  ist; vorher ist es genau ein "Allowlist-Datei vorhanden"-Fehler).
* `python3 scripts/test_generate_allowlist.py` und
  `python3 scripts/test_check_launcher.py` muessen je `Fehler: 0` melden.
* Aenderungen als **PR auf einen eigenen Branch** einreichen und erst mergen,
  wenn beide Pruefungen gruen sind.

## Nicht tun

* Keine Eintraege in `secure-client/allowlist.json` von Hand editieren,
  ergaenzen oder streichen.
* Die Allowlist nicht mit den alten Skripten dieses Repos neu erzeugen.
