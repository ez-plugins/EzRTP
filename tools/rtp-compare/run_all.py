"""Runs every setup of the published comparison and draws the chart.

Usage: python run_all.py <workdir> [--only NAME]

<workdir> is the folder setup.py filled. Takes about an hour. Each run starts with a fresh world.
Do not let the machine sleep: a stalled server shows up as a few very slow teleports.
"""

import argparse
import os
import pathlib
import re
import shutil
import subprocess
import sys

HERE = pathlib.Path(__file__).resolve().parent

# name, server folder, command, EzRTP destination pool setting
RUNS = [
    ("leafrtp", "leafrtp", "/rtp world=world", None),
    ("betterrtp", "betterrtp", "/rtp", None),
    ("simplertp", "simplertp", "/rtp", None),
    ("ezrtp-default", "ezrtp", "/rtp", "default"),
    ("ezrtp-pool", "ezrtp", "/rtp", "auto"),
    ("ezrtp-nopool", "ezrtp", "/rtp", "off"),
]


def set_pool(server, mode):
    """default: the shipped settings (size 5). auto: size auto. off: pool disabled."""
    path = server / "plugins" / "EzRTP" / "rtp.yml"
    text = path.read_text(encoding="utf-8")
    enabled = "false" if mode == "off" else "true"
    size = "auto" if mode == "auto" else "5"
    text, count = re.subn(
        r"(destination-pool:\s*\n\s*enabled: )\w+(\s*\n\s*size: )\w+",
        rf"\g<1>{enabled}\g<2>{size}",
        text,
    )
    if count != 1:
        raise SystemExit(f"{path}: destination-pool settings not found")
    path.write_text(text, encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("workdir", type=pathlib.Path)
    parser.add_argument("--only", help="run a single setup, for example ezrtp-default")
    args = parser.parse_args()

    results = (args.workdir / "results").resolve()
    results.mkdir(parents=True, exist_ok=True)
    environment = dict(os.environ, OUT_DIR=str(results), TMO="60000")

    for name, folder, command, pool in RUNS:
        if args.only and args.only != name:
            continue
        server = (args.workdir / "servers" / folder).resolve()
        if pool:
            set_pool(server, pool)
        for script, run_name, extra, settle in (
            ("bench.js", f"full-{name}", ["20"], "30000"),
            ("burst.js", f"full-burst-{name}", ["10", "8"], None),
        ):
            for world in server.glob("world*"):
                shutil.rmtree(world)
            env = dict(environment, WARM=settle) if settle else environment
            print("running", run_name, flush=True)
            subprocess.run(
                ["node", str(HERE / script), str(server), run_name, *extra, command],
                env=env,
                check=True,
            )

    if not args.only:
        chart = str(args.workdir / "rtp-benchmark.png")
        subprocess.run([sys.executable, str(HERE / "chart.py"), str(results), chart], check=True)


if __name__ == "__main__":
    main()
