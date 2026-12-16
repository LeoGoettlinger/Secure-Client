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

**4. Die Hashes der 25 offiziellen Mods: nur holen, wenn wirklich alle Spieler 26.3
mit Fabric benutzen.** Der offizielle Launcher liefert diese Mods je nach Loader und
Minecraft-Version in einer **anderen Baustufe** — ein Hash aus dem 26.3/Fabric-Build
erzeugt sonst bei jedem Spieler eine Meldung, obwohl niemand etwas ausgetauscht hat.
Ohne Hash erkennt der Client eine ausgetauschte Datei über den **Namen**. Die
Entscheidung ist deine — sie steht in der `Prompt.md`.

**5. Branch statt `main`.** Commit, Push auf deinen Branch, **Pull Request** eröffnen.
Nicht mergen und nicht auf `main` pushen — das entscheidet der Benutzer. (Issue #12
nennt noch `git push origin main`; das ist überholt.)

**Fertig, wenn** `python3 scripts/check_prompt.py secure-client --strict` **und**
`python3 scripts/test_generate_allowlist.py` beide `Fehler: 0` melden.
