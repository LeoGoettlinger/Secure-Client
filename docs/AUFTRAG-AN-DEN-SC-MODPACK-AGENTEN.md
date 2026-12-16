# Auftrag an den SC-ModPack-Agenten

*Was sich geändert hat — sonst nichts. Die vollständige Spezifikation steht in
`docs/PROMPT-AN-DEN-SEC-MODPACK-AGENTEN.md` im Secure-Client-Repo; bei Widersprüchen
gilt sie.*

Im SC-ModPack-Repo geht es nur um den Patch `docs/sc-modpack.patch` aus dem
Secure-Client-Repo. Er ist **neu** — die alte Fassung ist überholt.

**1. Nimm die aktuelle Fassung des Patches.** Nach dem Merge von PR #21 im
Secure-Client-Repo liegt sie auf `main`; bis dahin hier:
`https://raw.githubusercontent.com/LeoGoettlinger/Secure-Client/arena/26f5c33e-secure-client/docs/sc-modpack.patch`

**2. Ein Lauf gegen eine Instanz löscht die offiziellen Mods nicht mehr.** Vorher
blieben von 26 Einträgen nur 4 übrig (die Mod selbst, `nrc-mini`, `nrc-standalone` und
die eine Mod der Instanz). Jetzt bleiben die **25 offiziellen Mods** stehen und die
eigenen Mods des Administrators kommen dazu. **Prüfe das nach jedem Lauf.**

**3. Der Checker akzeptiert die eigenen Mods des Administrators.** Sie stehen nicht in
der Tabelle der `Prompt.md`, sondern in der Allowlist — erkennbar an einem `sha256` aus
einer JAR **ohne** `url`. In der `Prompt.md` wird dafür nichts eingetragen. Eine **neue**
offizielle Mod, die nicht in der Tabelle steht, fällt weiterhin auf.

**4. Der Besitzer wird festgeschrieben.** Eine Allowlist **ohne** `owner`-Feld erkannte
die Mods des offiziellen Packs nicht — bei einem Lauf gegen die Instanz wären alle
25 **weggefallen**, und der Spieler wäre nicht mehr spielbar gewesen. Jetzt gilt: eine
Mod mit **Adresse und ohne Hash** gehört dem offiziellen Launcher, und ihr `owner` wird
auf `"launcher"` gesetzt. Ebenso bekommen `nrc-mini` und `nrc-standalone` ihren
Besitzer — sie liefert der Launcher aus seinem Mod-Cache. Die eigene Mod des
Administrators (Hash, **keine** Adresse) bleibt unberührt.

**5. Zwei neue Dateien im Patch:** `scripts/check_launcher.py` und
`scripts/test_check_launcher.py`. Sie gehören zu den gemeinsamen Dateien und werden von
`update_modpack.py` mitgenommen. Das Werkzeug vergleicht die Mods, die der offizielle
Launcher dem Loader gibt, mit der Allowlist — der Gegenpart zum Generator.

**6. Die Hashes der 25 offiziellen Mods: nur holen, wenn wirklich alle Spieler 26.3
mit Fabric benutzen.** Der offizielle Launcher liefert diese Mods je nach Loader und
Minecraft-Version in einer **anderen Baustufe** — ein Hash aus dem 26.3/Fabric-Build
erzeugt sonst bei jedem Spieler eine Meldung, obwohl niemand etwas ausgetauscht hat.
Ohne Hash erkennt der Client eine ausgetauschte Datei über den **Namen**. Die
Entscheidung ist deine — sie steht in der `Prompt.md`.

**7. Branch statt `main`.** Commit, Push auf deinen Branch, **Pull Request** eröffnen.
Nicht mergen und nicht auf `main` pushen — das entscheidet der Benutzer. (Issue #12
nennt noch `git push origin main`; das ist überholt.)

**Fertig, wenn** `python3 scripts/check_prompt.py secure-client --strict`,
`python3 scripts/test_generate_allowlist.py` **und** `python3 scripts/test_check_launcher.py`
alle `Fehler: 0` melden.
