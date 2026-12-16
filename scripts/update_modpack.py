#!/usr/bin/env python3
"""Baut den SC-ModPack aus einer Spielinstanz und committet die Aenderung.

Der Plan ist einfach:

1. Die Allowlist wird aus der Spielinstanz erzeugt - Mods, Resource Packs
   und Shader kommen in **eine** Datei (`secure-client/allowlist.json`), die
   Artefakte werden unter `secure-client/files/` abgelegt.
2. Die Dateien des ModPack-Repos (`Prompt.md`, `scripts/`, `main.json`, ...)
   werden aus dem Mod-Repo uebernommen, damit die beiden Repos nicht
   auseinanderlaufen.
3. Der Checker prueft das Ergebnis. Erst wenn er `Fehler: 0` meldet, wird
   committet.

**Es wird nicht gepusht.** Das Pushen bleibt eine eigene Entscheidung:

    git push

Aufruf:

    python3 scripts/update_modpack.py /pfad/zu/minecraft/instance /pfad/zu/SC-ModPack

Weitere Beispiele:

    # nur die Resource Packs und Shader von Hand angeben
    python3 scripts/update_modpack.py INSTANZ REPO --resourcepacks PFAD --shaders PFAD

    # nichts committen, nur zeigen, was sich aendern wuerde
    python3 scripts/update_modpack.py INSTANZ REPO --dry-run

    # eine eigene Nachricht fuer den Commit
    python3 scripts/update_modpack.py INSTANZ REPO --message "Text"
"""

from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
from pathlib import Path

# Der Ordner, in dem dieses Skript liegt - er ist zugleich die Wurzel des
# Mod-Repos.
ROOT = Path(__file__).resolve().parent.parent

# Die Dateien, die aus dem Mod-Repo in das ModPack-Repo uebernommen werden.
# Sie sind die Spezifikation und die Werkzeuge - der Inhalt des ModPacks
# selbst wird erzeugt, nicht uebernommen.
SHARED_FILES = [
    Path("Prompt.md"),
    Path("scripts/generate_allowlist.py"),
    Path("scripts/check_prompt.py"),
    Path("scripts/test_generate_allowlist.py"),
    Path("scripts/check_launcher.py"),
    Path("scripts/test_check_launcher.py"),
]

# Die Dateien des ModPack-Repos, die nicht angefasst werden.
UNTOUCHED = [
    Path("secure-client/allowed-usernames.json"),
    Path("secure-client/admins.json"),
    Path("secure-client/bans.json"),
    Path("secure-client/disabled-norisk-functions.json"),
    Path("secure-client/forced-configs"),
]

# Die Dateien, die der Helper selbst schreibt. Nur sie werden committet -
# alles andere im Arbeitsverzeichnis bleibt unberuehrt.
STAGED = [
    Path("Prompt.md"),
    Path("scripts"),
    Path("secure-client/allowlist.json"),
    Path("secure-client/files"),
]


def run(command: list[str], cwd: Path | None = None) -> subprocess.CompletedProcess:
    """Fuehrt ein Kommando aus und gibt es zurueck."""
    return subprocess.run(command, cwd=cwd, text=True, capture_output=True)


def step(text: str) -> None:
    print(f"\n=== {text} ===")


def git(repo: Path, *arguments: str) -> subprocess.CompletedProcess:
    """Ruft git auf und bricht bei einem Fehler ab."""
    result = run(["git", *arguments], cwd=repo)

    if result.returncode != 0:
        print(result.stdout)
        print(result.stderr, file=sys.stderr)
        raise SystemExit(f"git {' '.join(arguments)} ist fehlgeschlagen")

    return result


def check_git(repo: Path) -> None:
    """Prueft, dass das Verzeichnis ein Git-Repo mit einem Stand ist."""
    if not (repo / ".git").exists():
        raise SystemExit(f"{repo} ist kein Git-Repo")

    result = run(["git", "status", "--porcelain"], cwd=repo)

    if result.returncode != 0:
        raise SystemExit(f"{repo} ist kein Git-Repo oder git ist nicht installiert")

    branch = run(["git", "rev-parse", "--abbrev-ref", "HEAD"], cwd=repo).stdout.strip()

    if branch == "HEAD":
        # Auf einem losen HEAD ist der Commit nicht auffindbar - er kann nicht
        # gepusht werden. Das wird vorher gesagt, nicht nachher.
        raise SystemExit(
            f"{repo} steht auf einem losen HEAD (detached).\n"
            f"Ein Commit waere danach nicht mehr auffindbar und nicht zu pushen.\n"
            f"Erstelle erst einen Branch:\n"
            f"    git -C {repo} switch -c <name>"
        )


def generate_allowlist(instance: Path, repo: Path, args: argparse.Namespace) -> None:
    """Erzeugt die Allowlist und legt die Artefakte ab."""
    output = repo / "secure-client"

    command = [
        sys.executable,
        str(ROOT / "scripts" / "generate_allowlist.py"),
        str(instance),
        "--output",
        str(output),
    ]

    if args.resourcepacks:
        command += ["--resourcepacks", str(args.resourcepacks)]

    if args.shaders:
        command += ["--shaders", str(args.shaders)]

    if args.blocked:
        command += ["--blocked", args.blocked]

    result = run(command)

    print(result.stdout, end="")

    if result.returncode != 0:
        print(result.stderr, file=sys.stderr)
        raise SystemExit("Die Allowlist konnte nicht erzeugt werden")


def generate_allowlist_dry(instance: Path, args: argparse.Namespace) -> None:
    """Zeigt die Allowlist, ohne etwas zu schreiben.

    Der Generator kann in einen Ordner neben dem Repo schreiben - so bleibt
    das Repo unberuehrt.
    """
    import tempfile

    with tempfile.TemporaryDirectory(prefix="sc-modpack-") as temporary:
        output = Path(temporary) / "secure-client"

        command = [
            sys.executable,
            str(ROOT / "scripts" / "generate_allowlist.py"),
            str(instance),
            "--output",
            str(output),
        ]

        if args.resourcepacks:
            command += ["--resourcepacks", str(args.resourcepacks)]

        if args.shaders:
            command += ["--shaders", str(args.shaders)]

        if args.blocked:
            command += ["--blocked", args.blocked]

        result = run(command)

        print(result.stdout, end="")

        if result.returncode != 0:
            print(result.stderr, file=sys.stderr)
            raise SystemExit("Die Allowlist konnte nicht erzeugt werden")

        allowlist = json.loads((output / "allowlist.json").read_text(encoding="utf-8"))

        print(f"\nDie Allowlist wuerde {len(allowlist.get('mods', []))} Mods, "
              f"{len(allowlist.get('resourcePacks', []))} Resource Packs und "
              f"{len(allowlist.get('shaders', []))} Shader enthalten.")


def copy_shared_files(repo: Path) -> list[str]:
    """Uebernimmt die gemeinsamen Dateien aus dem Mod-Repo."""
    changed: list[str] = []

    for relative in SHARED_FILES:
        source = ROOT / relative
        target = repo / relative

        if not source.is_file():
            print(f"WARNUNG  {relative} fehlt im Mod-Repo")
            continue

        target.parent.mkdir(parents=True, exist_ok=True)

        if target.is_file() and target.read_bytes() == source.read_bytes():
            continue

        shutil.copy2(source, target)
        changed.append(str(relative))

    return changed


def run_checker(repo: Path) -> None:
    """Prueft das Ergebnis mit dem Checker des Mod-Repos."""
    checker = ROOT / "scripts" / "check_prompt.py"

    result = run([sys.executable, str(checker), str(repo / "secure-client"), "--strict"])

    print(result.stdout, end="")

    if result.returncode != 0:
        print(result.stderr, file=sys.stderr)
        raise SystemExit("Der Checker hat Fehler gemeldet - es wird nichts committet")


def describe_changes(repo: Path) -> None:
    """Zeigt, was sich aendern wuerde."""
    result = run(["git", "status", "--short"], cwd=repo)
    print(result.stdout, end="")

    result = run(["git", "diff", "--stat"], cwd=repo)

    if result.stdout.strip():
        print(result.stdout, end="")


def commit(repo: Path, message: str) -> None:
    """Committet die Aenderung - ohne zu pushen."""

    # Es wird nur committet, was der Helper selbst angefasst hat. Alles andere
    # im Arbeitsverzeichnis bleibt unberuehrt - sonst wuerde ein Commit
    # entstehen, der fremde Aenderungen mit einschliesst.
    for relative in STAGED:
        path = repo / relative

        if path.exists():
            git(repo, "add", "--", relative)
        else:
            # Die Datei ist weg - die Loeschung soll mit in den Commit.
            git(repo, "add", "-A", "--", relative)

    staged = run(["git", "diff", "--cached", "--quiet"], cwd=repo)

    if staged.returncode == 0:
        print("Es gibt nichts zu committen.")
        return

    # Ohne Namen und Adresse kann git nicht committen. Der Nutzer soll die
    # Warnung sehen, aber nicht erst selbst alles nachlesen muessen.
    identity = run(["git", "config", "user.name"], cwd=repo)

    if identity.returncode != 0 or not identity.stdout.strip():
        print("\nWarnung: git kennt keinen Namen. Der Commit braucht ihn:")
        print(f"    git -C {repo} config user.name \"Dein Name\"")
        print(f"    git -C {repo} config user.email \"deine@adresse.de\"")

    result = run(["git", "commit", "-m", message], cwd=repo)

    if result.returncode != 0:
        print(result.stdout)
        print(result.stderr, file=sys.stderr)
        raise SystemExit("Der Commit ist fehlgeschlagen.")

    branch = git(repo, "rev-parse", "--abbrev-ref", "HEAD").stdout.strip()

    if branch == "HEAD":
        # Ohne Branch kann nicht gepusht werden - der Commit waere sonst nicht
        # mehr auffindbar.
        print("\nWarnung: das Repo steht auf einem losen HEAD (detached).")
        print("Der Commit ist da, aber zum Pushen braucht es einen Branch:")
        print(f"    git -C {repo} switch -c <name>")
        return

    print(f"\nCommit erstellt auf Branch '{branch}'.")
    print("Nicht gepusht - das bleibt eine eigene Entscheidung:")
    print(f"    cd {repo} && git push")


def main() -> int:
    parser = argparse.ArgumentParser(
        description=__doc__,
        formatter_class=argparse.RawDescriptionHelpFormatter,
    )
    parser.add_argument("instance", type=Path,
                        help="Spielverzeichnis der Instanz (mit mods/, resourcepacks/, shaderpacks/)")
    parser.add_argument("repo", type=Path,
                        help="Verzeichnis des SC-ModPack-Repos")
    parser.add_argument("--resourcepacks", type=Path, default=None,
                        help="Resource-Pack-Ordner (Standard: <instance>/resourcepacks)")
    parser.add_argument("--shaders", type=Path, default=None,
                        help="Shader-Ordner (Standard: <instance>/shaderpacks)")
    parser.add_argument("--blocked", type=str, default=None,
                        help="zusaetzliche Keywords fuer die Blockliste, kommagetrennt")
    parser.add_argument("--message", type=str, default=None,
                        help="Nachricht des Commits")
    parser.add_argument("--dry-run", action="store_true",
                        help="nichts schreiben und nichts committen")
    args = parser.parse_args()

    instance = args.instance.expanduser().resolve()
    repo = args.repo.expanduser().resolve()

    if not instance.is_dir():
        raise SystemExit(f"Die Instanz {instance} gibt es nicht.")

    if not (instance / "mods").is_dir():
        raise SystemExit(f"In {instance} gibt es keinen Ordner 'mods'.")

    check_git(repo)

    step("Allowlist erzeugen")

    if args.dry_run:
        generate_allowlist_dry(instance, args)
    else:
        generate_allowlist(instance, repo, args)

    step("Gemeinsame Dateien uebernehmen")

    if args.dry_run:
        print("Trockenlauf - es wird nichts geschrieben.")
    else:
        changed = copy_shared_files(repo)

        for name in changed:
            print(f"uebernommen: {name}")

        if not changed:
            print("Alle Dateien sind schon aktuell.")

    step("Pruefen")

    if args.dry_run:
        describe_changes(repo)
        print("\nTrockenlauf - es wurde nichts geschrieben und nichts committet.")
        return 0

    run_checker(repo)

    step("Aenderungen")

    describe_changes(repo)

    step("Committen")

    message = args.message or (
        "Allowlist aus der Spielinstanz erzeugen\n"
        "\n"
        "Mods, Resource Packs und Shader stehen in einer Allowlist, die "
        "Artefakte liegen unter files/.\n"
        "Erzeugt mit scripts/update_modpack.py aus dem Mod-Repo."
    )

    commit(repo, message)

    print("\nDie Dateien, die nicht angefasst werden:")
    for relative in UNTOUCHED:
        print(f"  {relative}")

    return 0


if __name__ == "__main__":
    sys.exit(main())
