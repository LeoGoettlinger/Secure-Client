# Auftrag an den SC-ModPack-Agenten

*Was sich geändert hat — sonst nichts. Die vollständige Spezifikation steht in
`docs/PROMPT-AN-DEN-SEC-MODPACK-AGENTEN.md` im Secure-Client-Repo; bei Widersprüchen
gilt sie.*

Im SC-ModPack-Repo geht es nur um den Patch `docs/sc-modpack.patch` aus dem
Secure-Client-Repo. Er ist **neu** — die alte Fassung ist überholt.

**1. Nimm die aktuelle Fassung des Patches.** Nach dem Merge des Branches
`arena/9ebefac2-secure-client` im Secure-Client-Repo liegt sie auf `main`; bis dahin
hier:
`https://raw.githubusercontent.com/LeoGoettlinger/Secure-Client/arena/9ebefac2-secure-client/docs/sc-modpack.patch`

**2. Die Identität einer Datei ist jetzt genau.** Ein Eintrag mit `target` erlaubt
**nur diese Datei** — und nur dieselbe Datei in einer anderen Baustufe. Ein Wort am
Ende des Namens ist **keine** Baustufe: `sodium-evil.jar` ist **nicht**
`sodium-WpLMZKBh.jar`. Ein Name ganz ohne Build (`sodium.jar`) ist auch nicht der
Name mit einem Build. Und die Build-Nummer in der Mitte des Namens
(`nrc-client-26.4.6297484-working+fabric.26.3.jar`) darf sich ändern, ohne dass die
Datei eine andere wird — sonst würde der Client nach jedem Update des offiziellen
Packs alle Spieler melden.

**3. Ein Eintrag erlaubt genau die Datei, die er nennt.** Eine Datei, die sich nur
wie eine erlaubte Mod nennt, ist eine andere Datei — sie wird als Verstoss gemeldet
wie jeder andere Fund, auch im Mod-Cache des Launchers. Einen Besitz-Schutz gibt es
nicht mehr: `owner` dokumentiert nur die Herkunft und wird von der Prüfung nicht
gelesen. Client und Server richten sich nach derselben Allowlist.

**4. Die Herkunft folgt dem Beleg.** Ein Lauf
gegen eine Instanz **ohne** `--noriskpack` trägt die Mods des Mods-Ordners als
`owner: "player"` ein — der Pfad kann die eigenen Mods des Administrators und die
Mods des Spielers nicht unterscheiden. Mit `--noriskpack` ist die Herkunft der
eigenen Mods bewiesen (`owner: "launcher"`). Der Entwurf im Admin-Menü (Seite
„Modpack“) sagt dasselbe und **rät nicht**.

**5. Eine Datei des Launchers und eine Datei des Spielers gehören nicht ins
ModPack-Repository.** Sie stehen mit ihrer Adresse in der Allowlist, und ihre JAR
gehört in die `.noriskpack` des Administrators. Der Generator kopiert nur die
Dateien des ModPacks (Resource Packs und Shader aus einer Instanz) — der Client
lädt ohnehin keine Datei nach.

**6. Prüfe das nach jedem Lauf.** Ein Lauf gegen eine Instanz darf die 25 offiziellen
Mods nicht verlieren — `nrc-mini`, `nrc-standalone` und die Mod selbst bleiben
stehen.

**7. Branch statt `main`.** Commit, Push auf deinen Branch, **Pull Request** eröffnen.
Nicht mergen und nicht auf `main` pushen — das entscheidet der Benutzer. (Issue #12
nennt noch `git push origin main`; das ist überholt.)

**Fertig, wenn** `python3 scripts/check_prompt.py secure-client --strict`,
`python3 scripts/test_generate_allowlist.py` **und** `python3 scripts/test_check_launcher.py`
alle `Fehler: 0` melden.
