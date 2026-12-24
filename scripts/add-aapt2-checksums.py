#!/usr/bin/env python3
"""Adds the Linux, macOS and Windows checksums of each aapt2 in gradle/verification-metadata.xml.

aapt2 is the one build dependency with a different file per operating system.
Usage: add-aapt2-checksums.py METADATA
"""

import hashlib
import re
import sys
import urllib.request

URL = "https://dl.google.com/android/maven2/com/android/tools/build/aapt2/{v}/aapt2-{v}-{os}.jar"
COMPONENT = re.compile(
    r'(<component group="com\.android\.tools\.build" name="aapt2" version="([^"]+)">\n)(.*?)(      </component>)',
    re.S,
)


def fetch(url: str) -> str:
    with urllib.request.urlopen(url, timeout=120) as response:
        return hashlib.sha256(response.read()).hexdigest()


def add(text: str, checksum=fetch) -> str:
    def fill(match: re.Match) -> str:
        head, version, body, tail = match.groups()
        for system in ("linux", "osx", "windows"):
            name = f"aapt2-{version}-{system}.jar"
            if f'"{name}"' in body:
                continue
            value = checksum(URL.format(v=version, os=system))
            body += (
                f'         <artifact name="{name}">\n'
                f'            <sha256 value="{value}" origin="Official Google Maven file"/>\n'
                "         </artifact>\n"
            )
        return head + body + tail

    return COMPONENT.sub(fill, text)


if __name__ == "__main__":
    path = sys.argv[1]
    with open(path, encoding="utf-8") as f:
        before = f.read()
    with open(path, "w", encoding="utf-8") as f:
        f.write(add(before))
