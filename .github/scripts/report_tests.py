#!/usr/bin/env python3
"""Publishes the results of the unit tests as workflow annotations.

The totals are published as a notice so that they can be read through the
GitHub API without downloading the complete workflow log. Every failed test is
published as an error annotation with the reason of the failure.
"""

import glob
import os
import sys
import xml.etree.ElementTree as ET


def escape(text: str) -> str:
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def main() -> int:
    if len(sys.argv) < 2:
        return 0

    directory = sys.argv[1]
    files = sorted(glob.glob(os.path.join(directory, "*.xml")))

    if not files:
        return 0

    tests = skipped = failures = errors = 0

    for path in files:
        try:
            root = ET.parse(path).getroot()
        except (OSError, ET.ParseError):
            continue

        tests += int(root.get("tests", 0))
        skipped += int(root.get("skipped", 0))
        failures += int(root.get("failures", 0))
        errors += int(root.get("errors", 0))

        for case in root.iter("testcase"):
            for problem in list(case.findall("failure")) + list(case.findall("error")):
                message = problem.get("message") or problem.text or "unknown failure"
                title = case.get("classname", "test")
                title = title.rsplit(".", 1)[-1] + "." + case.get("name", "")
                print("::error title=Unit test::" + escape(f"{title}: {message}"))

    print(
        "::notice title=Unit tests::"
        + escape(
            f"tests={tests}, skipped={skipped}, failures={failures}, errors={errors}"
        )
    )

    return 0


if __name__ == "__main__":
    sys.exit(main())
