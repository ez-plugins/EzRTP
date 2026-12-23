"""Draws the benchmark chart from result files.

Usage: python chart.py <folder with result-full-*.json> <output.png>
Needs Pillow. Uses Segoe UI or DejaVu Sans, whichever is installed.
"""

import json
import math
import os
import statistics
import sys

from PIL import Image, ImageDraw, ImageFont

PLUGINS = [
    ("ezrtp-default", "EzRTP (default)", True),
    ("ezrtp-pool", "EzRTP, pool size: auto", True),
    ("ezrtp-nopool", "EzRTP, pool off", True),
    ("leafrtp", "LeafRTP", False),
    ("betterrtp", "BetterRTP", False),
    ("simplertp", "Simple RTP", False),
]

SURFACE = "#fcfcfb"
INK = "#0b0b0b"
MUTED = "#52514e"
OURS = "#2a78d6"
OTHERS = "#b4b2ac"
BASELINE = "#c3c2b7"

WIDTH = 1600
NAME_RIGHT = 330
BAR_LEFT = 350
BAR_MAX = 720
BAR_HEIGHT = 40
ROW = 62


def font(size, bold=False):
    names = (
        ["C:/Windows/Fonts/segoeuib.ttf", "DejaVuSans-Bold.ttf"]
        if bold
        else ["C:/Windows/Fonts/segoeui.ttf", "DejaVuSans.ttf"]
    )
    for name in names:
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            continue
    raise SystemExit("No usable font found")


def load(folder, name):
    with open(os.path.join(folder, f"result-{name}.json"), encoding="utf-8") as handle:
        result = json.load(handle)
    times = sorted(r["ms"] if isinstance(r, dict) else r for r in result["results"])
    failures = result["failures"]
    failures = failures if isinstance(failures, int) else len(failures)
    return {
        "median": statistics.median(times),
        "p90": times[math.ceil(0.9 * len(times)) - 1],
        "ok": len(times),
        "total": len(times) + failures,
    }


def seconds(ms):
    return f"{ms / 1000:.2f} s" if ms < 1000 else f"{ms / 1000:.1f} s"


def panel(draw, top, title, rows):
    draw.text((60, top), title, font=font(34, True), fill=INK)
    y = top + 70
    longest = max(data["median"] for _, _, data in rows)
    for label, ours, data in sorted(rows, key=lambda row: row[2]["median"]):
        middle = y + BAR_HEIGHT / 2
        draw.text((NAME_RIGHT, middle), label, font=font(28, ours), fill=INK, anchor="rm")
        length = max(6, BAR_MAX * data["median"] / longest)
        draw.rounded_rectangle(
            (BAR_LEFT, y, BAR_LEFT + length, y + BAR_HEIGHT),
            radius=min(8, length / 2),
            fill=OURS if ours else OTHERS,
            corners=(False, True, True, False),
        )
        value = seconds(data["median"])
        x = BAR_LEFT + length + 16
        draw.text((x, middle), value, font=font(28, True), fill=INK, anchor="lm")
        x += draw.textlength(value, font=font(28, True)) + 18
        detail = f"90% within {seconds(data['p90'])}"
        if data["ok"] < data["total"]:
            detail += f" · {data['total'] - data['ok']} of {data['total']} failed"
        draw.text((x, middle), detail, font=font(23), fill=MUTED, anchor="lm")
        y += ROW
    draw.line((BAR_LEFT, top + 60, BAR_LEFT, y - 14), fill=BASELINE, width=2)
    return y


def main(folder, output):
    single = [(label, ours, load(folder, f"full-{key}")) for key, label, ours in PLUGINS]
    burst = [(label, ours, load(folder, f"full-burst-{key}")) for key, label, ours in PLUGINS]
    image = Image.new("RGB", (WIDTH, 1350), SURFACE)
    draw = ImageDraw.Draw(image)
    draw.text((60, 40), "Time from /rtp to teleport", font=font(46, True), fill=INK)
    draw.text((60, 106), "Median, shorter is better", font=font(28), fill=MUTED)
    y = panel(draw, 180, f"1 player, {single[0][2]['total']} teleports", single)
    y = panel(draw, y + 30, f"10 players at once, {burst[0][2]['total']} teleports", burst)
    notes = [
        "Paper 1.21.11, one machine, radius about 500 to 2000 blocks, GUI, countdown and cooldown off.",
        "Other plugins use their default search settings. Times of failed teleports are not counted.",
        "The default EzRTP pool holds 5 destinations; size: auto held 10 with 10 players online.",
        "EzRTP 3.7.0 with its Paper module (ezrtp-paper), LeafRTP 3.3.3, BetterRTP 3.6.8, Simple RTP 1.0.10.",
        "Measured by the EzRTP developers.",
    ]
    for i, note in enumerate(notes):
        draw.text((60, y + 24 + i * 34), note, font=font(22), fill=MUTED)
    image.crop((0, 0, WIDTH, y + 24 + len(notes) * 34 + 30)).save(output, optimize=True)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
