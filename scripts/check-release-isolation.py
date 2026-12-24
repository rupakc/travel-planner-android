#!/usr/bin/env python3
"""Fails when a workflow job that can read the signing key also runs Gradle.

Gradle runs code from every plugin and dependency, so it never shares a machine
with the key. In a job that names a signing secret this refuses: Gradle, also
inside the scripts it calls; actions from outside GitHub's own `actions/`; and
handing over all secrets at once.

Usage: scripts/check-release-isolation.py <workflow.yml>...
"""

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
KEY = re.compile(r"secrets\s*(\.|\[\s*['\"])\s*VOYAGER_KEY", re.IGNORECASE)
ALL_SECRETS = re.compile(r"toJSON\(\s*secrets\s*\)|secrets:\s*inherit|secrets\s*\[(?!\s*['\"])", re.IGNORECASE)
GRADLE = re.compile(r"gradle", re.IGNORECASE)
SCRIPT = re.compile(r"scripts/[\w./-]+\.(?:sh|py)")
USES = re.compile(r"^\s*(?:-\s+)?uses:\s*([^\s#]+)", re.MULTILINE)


def without_comments(text: str) -> str:
    return "\n".join(re.sub(r"(^|\s)#.*$", "", line) for line in text.splitlines())


def jobs(workflow: str) -> dict[str, str]:
    """Each job's own lines (jobs are the two-space keys under `jobs:`)."""
    body = re.split(r"^jobs:\s*$", workflow, maxsplit=1, flags=re.MULTILINE)[1]
    parts = re.split(r"^  ([\w-]+):\s*$", body, flags=re.MULTILINE)
    return dict(zip(parts[1::2], parts[2::2], strict=True))


def scripts_used(text: str, seen: set[str] | None = None) -> set[str]:
    seen = set() if seen is None else seen
    for name in SCRIPT.findall(text):
        if name not in seen and (ROOT / name).is_file():
            seen.add(name)
            scripts_used(without_comments((ROOT / name).read_text()), seen)
    return seen


def problems(workflow: str) -> list[str]:
    text = without_comments(workflow)
    head = re.split(r"^jobs:\s*$", text, maxsplit=1, flags=re.MULTILINE)[0]
    found = []
    if KEY.search(head) or ALL_SECRETS.search(text):
        found.append("secrets are handed to every job, or all of them to one")
    for name, body in jobs(text).items():
        if not KEY.search(body):
            continue
        if GRADLE.search(body):
            found.append(f"job {name} reads the signing key and runs Gradle")
        found += [
            f"job {name} reads the signing key and {script} runs Gradle"
            for script in sorted(scripts_used(body))
            if GRADLE.search(without_comments((ROOT / script).read_text()))
        ]
        found += [
            f"job {name} reads the signing key and uses {action}"
            for action in USES.findall(body)
            if not action.startswith("actions/")
        ]
    return found


def main() -> int:
    failed = False
    for path in sys.argv[1:]:
        for problem in problems(Path(path).read_text()):
            print(f"::error file={path}::{problem}")
            failed = True
    if not failed:
        print("The signing key and Gradle never share a job.")
    return int(failed)


if __name__ == "__main__":
    sys.exit(main())
