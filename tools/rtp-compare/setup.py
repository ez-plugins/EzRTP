"""Builds one Paper server per plugin, with the settings used for the published results.

Usage: python setup.py <workdir> --ezrtp <EzRTP.jar> --ezrtp-paper <ezrtp-paper.jar> --accept-eula

--accept-eula writes eula=true: only pass it if you accept https://aka.ms/MinecraftEULA.
Downloads Paper and the other plugins and checks their SHA-256. Each server is started once to
generate its default configs, which are then changed as listed in EDITS.
"""

import argparse
import hashlib
import pathlib
import re
import shutil
import subprocess
import threading
import time
import urllib.request

PAPER = (
    "https://fill-data.papermc.io/v1/objects/"
    "2b1e11c038d4ea44d7932c3bbd00c41b120f7e5b7824dd008fdc4dd18e5e8db1/paper-1.21.11-133.jar",
    "2b1e11c038d4ea44d7932c3bbd00c41b120f7e5b7824dd008fdc4dd18e5e8db1",
)

PLUGINS = {
    "leafrtp": (
        "LeafRTP.jar",
        "https://cdn.modrinth.com/data/TZNIQSHX/versions/kJoltl8X/LeafRTP-3.3.3.jar",
        "59d102ab9052b07750a03546d46a058b1c325890f8aec3109f0ac6fae54a413c",
    ),
    "betterrtp": (
        "BetterRTP.jar",
        "https://hangarcdn.papermc.io/plugins/Ronan/BetterRTP/versions/3.6.8/PAPER/BetterRTP-3.6.8.jar",
        "8f88c3c975e4037ecd5ef90ad9de09ceb3a6aa761d1bc7123734c5632722847f",
    ),
    "simplertp": (
        "Simple_RTP.jar",
        "https://cdn.modrinth.com/data/bdnfYpi8/versions/A8OM2vTO/Simple_RTP-1.0.10.jar",
        "cbf28548a5018bc72df81c025f0aac95861243244410d8253d76ebaef38d3d48",
    ),
}

PORTS = {"ezrtp": 25606, "leafrtp": 25608, "betterrtp": 25610, "simplertp": 25620}

# (file under plugins/, pattern, replacement). Everything else stays at the plugin's default.
# BetterRTP and LeafRTP keep their delay and cooldown: the bots are operators, which skips them.
EDITS = {
    "ezrtp": [
        ("EzRTP/rtp.yml", r"(?m)^countdown-seconds: 5", "countdown-seconds: 0"),
        ("EzRTP/gui.yml", r"(?m)^enabled: true", "enabled: false"),
        ("EzRTP/limits.yml", r"cooldown-seconds: \d+", "cooldown-seconds: 0"),
    ],
    "leafrtp": [
        ("RTP/config.yml", r"teleportDelay: 2\b", "teleportDelay: 0"),
        ("RTP/config.yml", r"radius: 4096b", "radius: 2000b"),
        ("RTP/config.yml", r"centerRadius: 64\b", "centerRadius: 500b"),
    ],
    "betterrtp": [
        ("BetterRTP/config.yml", r"MaxRadius: 1000\b", "MaxRadius: 2000"),
        ("BetterRTP/config.yml", r"MinRadius: 10\b", "MinRadius: 500"),
    ],
    "simplertp": [
        ("Simple_RTP/config.yml", r"cooldown-time: 300", "cooldown-time: 0"),
        ("Simple_RTP/config.yml", r"countdown-time: 5", "countdown-time: 0"),
        ("Simple_RTP/config.yml", r"(?m)^(\s*)radius: (30000|5000|7000)\b", r"\1radius: 2000"),
        ("Simple_RTP/config.yml", r"open-on-rtp: true", "open-on-rtp: false"),
    ],
}


def fetch(url, sha256, target):
    if not target.exists():
        print("downloading", url)
        request = urllib.request.Request(url, headers={"User-Agent": "rtp-compare"})
        with urllib.request.urlopen(request) as response, open(target, "wb") as out:
            shutil.copyfileobj(response, out)
    actual = hashlib.sha256(target.read_bytes()).hexdigest()
    if actual != sha256:
        raise SystemExit(f"{target}: SHA-256 is {actual}, expected {sha256}")


def boot_once(server):
    """Starts the server, waits until it is up, and stops it."""
    process = subprocess.Popen(
        ["java", "-Xmx2G", "-jar", "paper.jar", "--nogui"],
        cwd=server,
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        errors="replace",
    )
    watchdog = threading.Timer(600, process.kill)
    watchdog.start()
    started = False
    for line in process.stdout:
        if not started and "Done (" in line:
            started = True
            time.sleep(5)
            process.stdin.write("stop\n")
            process.stdin.flush()
    process.wait()
    watchdog.cancel()
    if not started:
        raise SystemExit(f"{server}: the server did not start, see {server}/logs/latest.log")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("workdir", type=pathlib.Path)
    parser.add_argument("--ezrtp", type=pathlib.Path, required=True)
    parser.add_argument("--ezrtp-paper", type=pathlib.Path, required=True)
    parser.add_argument("--accept-eula", action="store_true", required=True)
    args = parser.parse_args()

    downloads = args.workdir / "downloads"
    downloads.mkdir(parents=True, exist_ok=True)
    fetch(*PAPER, downloads / "paper.jar")

    for name, port in PORTS.items():
        server = args.workdir / "servers" / name
        plugins = server / "plugins"
        plugins.mkdir(parents=True, exist_ok=True)
        shutil.copy(downloads / "paper.jar", server / "paper.jar")
        (server / "eula.txt").write_text("eula=true\n")
        (server / "server.properties").write_text(
            f"online-mode=false\nserver-port={port}\nlevel-seed=12345\n"
            "max-players=20\nview-distance=6\nsimulation-distance=4\n"
        )
        (server / "bukkit.yml").write_text("settings:\n  connection-throttle: -1\n")
        if name == "ezrtp":
            shutil.copy(args.ezrtp, plugins / "EzRTP.jar")
            shutil.copy(args.ezrtp_paper, plugins / "ezrtp-paper.jar")
        else:
            jar, url, sha256 = PLUGINS[name]
            fetch(url, sha256, downloads / jar)
            shutil.copy(downloads / jar, plugins / jar)

        print("generating configs for", name)
        boot_once(server)
        (plugins / "RTP" / "addons" / "LeafRTPCountdownAddon.jar").unlink(missing_ok=True)
        for relative, pattern, replacement in EDITS[name]:
            path = plugins / relative
            text = path.read_text(encoding="utf-8")
            text, count = re.subn(pattern, replacement, text)
            if count == 0:
                raise SystemExit(f"{path}: nothing matched {pattern}")
            path.write_text(text, encoding="utf-8")
    print("done")


if __name__ == "__main__":
    main()
