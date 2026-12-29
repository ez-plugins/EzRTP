#!/usr/bin/env python3
"""Merges the built Fabric and Forge jars into one jar that both loaders accept.

Each loader reads its own metadata file and entry point and never loads the other's classes.
The shared classes are compiled by both builds. The Fabric build's copy is kept, because it
is compiled against unmodified Minecraft and so cannot depend on anything Forge adds. All other
shared files must be identical.
"""

import sys
import zipfile

MANIFEST = "META-INF/MANIFEST.MF"
SHARED_PACKAGES = ("com/skyblockexp/ezrtp/mod/", "com/skyblockexp/ezrtp/effects/")
# A fixed timestamp keeps the output identical for identical inputs.
TIMESTAMP = (1980, 1, 1, 0, 0, 0)


def read(jar):
    with zipfile.ZipFile(jar) as archive:
        return {n: archive.read(n) for n in archive.namelist() if not n.endswith("/")}


def merge(fabric_jar, forge_jar, output):
    fabric = read(fabric_jar)
    forge = read(forge_jar)
    entries = dict(fabric)
    for name, data in forge.items():
        if entries.setdefault(name, data) == data or name == MANIFEST:
            continue
        if not (name.startswith(SHARED_PACKAGES) and name.endswith(".class")):
            sys.exit(f"{name} differs between {fabric_jar} and {forge_jar}")

    uneven = {n for n in fabric.keys() ^ forge.keys() if n.startswith(SHARED_PACKAGES)}
    if uneven:
        sys.exit(f"shared classes are not in both jars: {sorted(uneven)}")

    for required in ("fabric.mod.json", "META-INF/mods.toml"):
        if required not in entries:
            sys.exit(f"{required} is missing from the inputs")

    with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as archive:
        for name in sorted(entries, key=lambda n: (n != MANIFEST, n)):
            archive.writestr(zipfile.ZipInfo(name, TIMESTAMP), entries[name], zipfile.ZIP_DEFLATED)


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit("usage: merge.py FABRIC_JAR FORGE_JAR OUTPUT_JAR")
    merge(*sys.argv[1:])
