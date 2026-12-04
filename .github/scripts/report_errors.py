#!/usr/bin/env python3
"""Collects the interesting lines of a Gradle build log.

The result is written as a GitHub Actions multiline output value so that the
build step can publish them as annotations. Annotations can be read through the
GitHub API, which makes the build errors visible without downloading the
complete workflow log.
"""

import os
import re
import sys

PATTERN = re.compile(
    r"error: |\.java:\d+: |error: could not |FAILURE:|What went wrong"
    r"|Could not (resolve|find|download)|> Task .* FAILED|Caused by:|\berror\b"
)

MAX_BLOCKS = 40
MAX_BLOCK_LINES = 8


def escape(text: str) -> str:
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def main() -> int:
    if len(sys.argv) < 2:
        return 0

    path = sys.argv[1]

    try:
        with open(path, "r", errors="replace") as handle:
            lines = handle.read().splitlines()
    except OSError:
        return 0

    blocks = []
    index = 0

    while index < len(lines):
        if PATTERN.search(lines[index]):
            start = max(0, index - 2)
            end = min(len(lines), index + MAX_BLOCK_LINES)
            block = "\n".join(lines[start:end]).strip()

            if block and block not in blocks:
                blocks.append(block)

            index = end
        else:
            index += 1

    blocks = blocks[:MAX_BLOCKS]

    for block in blocks:
        print("::error title=Gradle::" + escape(block))

    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as out:
        out.write("errors=" + str(len(blocks)) + "\n")

    return 0


if __name__ == "__main__":
    sys.exit(main())
