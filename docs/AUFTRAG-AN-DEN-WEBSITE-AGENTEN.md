# Auftrag an den Website-Agenten

*Was sich geändert hat — sonst nichts. Die vollständige Spezifikation steht in
`Web-Prompt.md` im Secure-Client-Repo; bei Widersprüchen gilt sie.*

Im Repo `LeoGoettlinger/Secure-Client-Additions-WEB`, Ordner `web/`.

**1. Der Client ändert keine Datei.** Er löscht nichts, sperrt nichts, benennt nichts um
und lädt nichts nach — er prüft nur und meldet (dem Spieler und dem Server). Zwei Stellen
auf der Seite behaupten das Gegenteil — „Nicht erlaubte Dateien werden entfernt" und
„Eine Datei, die gerade geladen ist, wird nach dem Beenden gelöscht". Die müssen raus.
Auch das frühere Sperren (Umbenennen in `<name>.jar.disabled`, bis v1.1.6) gibt es nicht
mehr — die Seite darf es nicht behaupten.

**2. Der Ordner `web/` braucht JavaScript.** Die Seite zeigt bisher gar keine
Live-Werte. Version, Dateiname, Größe und SHA-256 kommen **zur Laufzeit** aus:

* `https://api.github.com/repos/LeoGoettlinger/Secure-Client/releases/latest`
  → `assets[0].digest` in der Form `sha256:<hex>`, dazu `assets[0].name` und
  `assets[0].size`,
* `https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/allowlist.json`
  → der SHA-256 der Mod selbst.

**Nichts davon als Konstante in den Code.** Zeigt eine Quelle nicht, schreibe
„Daten gerade nicht erreichbar" und einen Link zur Release-Seite — nie einen alten Wert
als aktuell ausgeben.

**3. Es fehlen drei Abschnitte:** „Download und Installation" (aktuelle Version,
Dateiname, Größe, direkter Download-Link, der **SHA-256** als kopierbarer Block mit dem
`sha256sum`-Befehl zum Nachprüfen, die Voraussetzungen, die drei Installationsschritte),
„Fragen, die Leute stellen" und die **Links im Fuß** (Mod-Repo, ModPack-Repo, Issues,
`Prompt.md`, `CHANGELOG.md`, Lizenz, Autor, Kontakt über die Issues).

**4. Der Java-/Gradle-Teil bleibt unangetastet.** Die Seite bleibt im Web-Repo — im
Secure-Client-Repo wird nichts angefasst und kein `web/`-Ordner angelegt.

**5. Branch, PR, kein Merge.** Branch nach dem Muster
`arena/<kürzel>-secure-client-additions-web`, Pull Request eröffnen, **nicht** mergen.
