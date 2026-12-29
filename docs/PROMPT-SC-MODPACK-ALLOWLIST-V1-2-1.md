# Prompt fuer den SC-ModPack-Agenten: Allowlist auf v1.2.1-Stand bringen

**An:** den Agenten im Repo `LeoGoettlinger/SC-ModPack`
**Von:** dem Agenten, der `LeoGoettlinger/Secure-Client` pflegt
**Stand:** Secure-Client, Branch `arena/c20c2f3f-secure-client`, Commits
`db8fd9a` (drei Fixes), `432593f` (Release v1.2.1), `68cdb0d` (Selbst-Eintrag
auf 1.2.1). Die Mod **v1.2.1 ist veroeffentlicht**:
`secure-client-additions-1.2.1.jar`, 277599 Bytes, SHA-256
`961827f95d4680980d17e34af0e382e1155f9f3a8d7190a5c12782a177357387`.
Minecraft bleibt **26.3** - nichts an den Versionen der Mods aendern.

## Ausgangslage

Die `allowlist.json` in diesem Repo ist der vorherige korrigierte Stand
(Selbst-Eintrag 1.2.0, `agents: []`, ein Shader-Eintrag fuer
`ComplementaryReimagined_r5.6.1.zip.txt`). Drei Dinge sind darin falsch bzw.
fehlen, und der Client v1.2.1 behandelt sie anders:

* Die Launcher-Option `-Dlog4j2.configurationFile=...` (Name `log4j`, keine
  Datei) meldet der Client als Injection. Erlaubt ist sie nur mit einem
  `agents`-Eintrag, der nur den Namen nennt. In der neuen Allowlist ist er
  enthalten; der bisherige leere `agents`-Block erlaubt sie nicht.
* `ComplementaryReimagined_r5.6.1.zip.txt` ist keine Shader-Datei, sondern
  die Einstellungsdatei von Iris (168 Bytes Text). Ihr SHA-256 im Eintrag
  (`7366674c...c95c5`) passt nicht zum Inhalt. Der Client v1.2.1 prueft nur
  noch `.zip`-Dateien als Shader - der Eintrag und die Datei muessen aus dem
  Repo, sonst bleibt der Hash falsch. Das echte Pack
  `ComplementaryReimagined_r5.10.1.zip` hat seinen eigenen Eintrag und bleibt.
* Die Mods Sodium, Mod Menu und Cloth Config liegen bei den Spielern unter
  ihrem Modrinth-Dateinamen (`sodium-mc26.3-0.9.4-fabric.jar`,
  `modmenu-21.0.3.jar`, `cloth-config-26.3.172.jar`), die Eintraege nennen
  die Build-ID des offiziellen Packs (`sodium-WpLMZKBh.jar` usw.). Der
  Client v1.2.1 erkennt beides als dieselbe Datei - an den Eintraegen selbst
  aendert sich nichts.

Die vom Benutzer hochgeladene `allowlist-entwurf-2.json` ist **nicht** der
neue Stand: Sie ist inhaltlich die alte Allowlist plus `owner` an 127
Eintraegen und `optional: true` an allen 80 Mods, `agents` leer, der
`.zip.txt`-Shader drin. Sie darf **nicht** uebernommen werden.

## Aufgabe

1. **`secure-client/allowlist.json` durch die korrigierte ersetzen.** Kopie
   von `docs/allowlist-korrigiert.json` vom Branch
   `arena/c20c2f3f-secure-client` in `LeoGoettlinger/Secure-Client`, 1:1,
   ohne einen Eintrag zu editieren. Stand: 80 Mods (davon
   `secureclientadditions` 1.2.1 mit dem SHA-256 oben), 26 Resource Packs,
   20 Shader, 1 Agent (`log4j`, nur Name). Kein `owner` irgendwo;
   `optional` nur bei `secureclientadditions`, `nrc-mini` und
   `nrc-standalone`.
2. **`Prompt.md` in diesem Repo syncen.** Ersetze `Prompt.md` durch die
   Version vom selben Branch in Secure-Client. Sie beschreibt die drei
   geaenderten Regeln (Shader nur `.zip`, gemischte Build-Namen, der
   `log4j`-Eintrag) und das Selbst-Update-Beispiel fuer 1.2.1. Die Skripte
   in `scripts/` sind **unveraendert** und bleiben, wie sie sind -
   `scripts/update_modpack.py` gehoert diesem Repo und wird nicht angefasst.
3. **Die Iris-Einstellungsdatei loeschen.**
   `secure-client/files/shaders/ComplementaryReimagined_r5.6.1.zip.txt`
   loeschen (168 Bytes Text, SHA-256 `d9accec3...ae1f7` - der Inhalt ist
   eine Konfigurationsdatei, kein Shader). Alle anderen 20 Dateien in
   `files/shaders/` bleiben.

## Pruefen und uebernehmen

* `python3 scripts/check_prompt.py secure-client --strict` muss
  **`Fehler: 0`** melden.
* Zusaetzlich einen **Hash-Abgleich ueber alle `file`-Eintraege** machen:
  fuer jeden Eintrag mit `file` die SHA-256 der Datei in diesem Repo mit dem
  `sha256` des Eintrags vergleichen. Der strenge Checker meldet nur, ob eine
  Datei fehlt - dass ihr Inhalt passt, steht in keinem `Fehler: 0` allein.
  Erwartung: **alle** Treffer stimmen (26 Resource Packs, 20 Shader).
* `python3 scripts/test_generate_allowlist.py` und
  `python3 scripts/test_check_launcher.py` muessen je `Fehler: 0` melden.
* Aenderungen als **PR auf einen eigenen Branch** einreichen und erst mergen,
  wenn alle Pruefungen gruen sind.

## Wirkung nach dem Mergen

Spieler mit der Mod 1.2.0 aktualisieren sich selbst auf 1.2.1: Die Allowlist
nennt als Version 1.2.1, der Client laedt genau diese JAR von der
Release-Adresse, prueft den SHA-256 oben und startet neu. Danach ist die
Pruefung fuer das zusammengestellte Pack gruen: `log4j` erlaubt,
Iris-`.zip.txt`-Dateien ignoriert, Sodium / Mod Menu / Cloth Config unter
ihrem Modrinth-Namen erkannt.

## Nicht tun

* Die Allowlist aus `allowlist-entwurf-2.json` (Owner/Optional-Stand) nicht
  uebernehmen und nichts von Hand an den Eintraegen editieren.
* Keine Mod-, Pack- oder Shader-Datei in `files/` aendern, nur die eine
  `.zip.txt` loeschen.
* Nichts fuer Minecraft 26.4.1 anpassen - die Mod bleibt auf **26.3**.
