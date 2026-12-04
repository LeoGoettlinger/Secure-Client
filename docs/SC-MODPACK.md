# SC-ModPack einrichten

Die Mod lädt ihre gesamte Konfiguration zur Laufzeit aus

```
https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client/
```

Das Verzeichnis `secure-client/` liegt also **nicht** in diesem Repo, sondern in
[SC-ModPack](https://github.com/LeoGoettlinger/SC-ModPack). Der Server liest dieselben Dateien
und hat keine eigene Konfiguration.

## Patch anwenden

`docs/sc-modpack.patch` enthält das vollständige, getestete Konfigurationsformat als Patch.
Er wurde gegen den aktuellen Stand von `SC-ModPack` (`main`, Commit `15b1404`) geprüft und
lässt sich ohne Konflikte anwenden:

```bash
git clone https://github.com/LeoGoettlinger/SC-ModPack.git
cd SC-ModPack
git apply /pfad/zu/Secure-Client/docs/sc-modpack.patch
git add -A
git commit -m "Add the Secure Client Additions configuration format"
git push origin main
```

Derselbe Patch steht auch als
[Issue #4](https://github.com/LeoGoettlinger/SC-ModPack/issues/4) im SC-ModPack-Repo.

## Danach anpassen

1. **Server-Adresse** in `secure-client/main.json`:
   ```json
   "server": { "address": "dein-server.example.com", "port": 25565, "label": "Server Spielen" }
   ```
   Leer bedeutet: der Knopf „Server Spielen" verbindet nicht.
2. **SHA-256 der Mods** in `secure-client/allowlist.json`:
   ```bash
   sha256sum ~/.local/share/PrismLauncher/instances/noriskclient/new/mods/*.jar
   ```
   Der Wert gehört zu dem Eintrag mit der passenden `id`. Ohne `sha256` wird nur der Name
   geprüft.
3. **Ausnahmen** in `secure-client/allowed-usernames.json` und
   `secure-client/disabled-norisk-functions.json`.
4. **Sperren** in `secure-client/bans.json`.

Die vollständige Spezifikation steht in [`Prompt.md`](../Prompt.md) dieses Repos und in
`Prompt.md` des SC-ModPack-Repos.

## Prüfung

Die Dateien in `src/test/resources/sc-modpack/` sind eine Kopie des Inhalts von
`secure-client/`. Der Test `ScModPackTest` lädt sie über einen lokalen HTTP-Server mit genau
der Repository-Klasse, die auch zur Laufzeit benutzt wird, und prüft, dass jedes Feld in der
Konfiguration landet. Jede Änderung am Mod-Pack sollte dort nachgezogen werden, damit der
Build sie abdeckt.
