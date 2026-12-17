#!/usr/bin/env python3
"""Moods for Explore (Calm, Dark, Stormy, Cozy). People choose them by eye; moods.json keeps the choices, approved by the user.

Usage:
    python catalog/moods.py apply                   writes moods.json into pool.json, without moving a line
    python catalog/moods.py sheets id id id ...     prints small numbered pictures in the log, to look at (RAW lines: base64 of a zip of JPEGs)

"sheets" needs Pillow and the museums' servers; the "Nightly catalog" workflow runs it when its "moods" field holds ids.
"""
from __future__ import annotations

import base64
import io
import json
import sys
import time
import urllib.request
import zipfile
from pathlib import Path

import build

MOODS = ("calm", "dark", "stormy", "cozy")
CHOICES = Path(__file__).with_name("moods.json")
COLUMNS, ROWS, CELL, LABEL = 6, 5, 220, 18


def read_choices(path: Path = CHOICES) -> dict[str, list[str]]:
    """Picture id to its moods."""
    return json.loads(path.read_text(encoding="utf-8"))


def apply(pool: build.Pool, choices: dict[str, list[str]]) -> None:
    """Every picture gets exactly the moods chosen for it. Most have none, and then no field either."""
    unknown_ids = set(choices) - {e["id"] for e in pool.items}
    unknown_moods = {m for moods in choices.values() for m in moods} - set(MOODS)
    if unknown_ids or unknown_moods:
        raise ValueError(f"not in the pool: {sorted(unknown_ids)[:5]}, not a mood: {sorted(unknown_moods)}")
    for e in pool.items:
        e.pop("moods", None)
        if choices.get(e["id"]):
            e["moods"] = [m for m in MOODS if m in choices[e["id"]]]


def sheets(ids: list[str], pool: build.Pool) -> bytes:
    """A zip of contact sheets. Number n on sheet s is the picture ids[s * 30 + n]; a picture that won't load stays empty."""
    from PIL import Image, ImageDraw
    import collect

    thumbs = {e["id"]: e["thumb"] for e in pool.items}
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w") as z:
        for start in range(0, len(ids), COLUMNS * ROWS):
            sheet = Image.new("RGB", (COLUMNS * CELL, ROWS * (CELL + LABEL)), (20, 20, 20))
            draw = ImageDraw.Draw(sheet)
            for n, i in enumerate(ids[start:start + COLUMNS * ROWS]):
                x, y = n % COLUMNS * CELL, n // COLUMNS * (CELL + LABEL)
                draw.text((x + 4, y + 2), str(start + n), fill=(255, 255, 255), font_size=14)
                try:
                    request = urllib.request.Request(
                        thumbs[i], headers={"User-Agent": collect.USER_AGENT, "AIC-User-Agent": collect.USER_AGENT})
                    with urllib.request.urlopen(request, timeout=15) as answer:
                        picture = Image.open(io.BytesIO(answer.read())).convert("RGB")
                    picture.thumbnail((CELL - 6, CELL - 4))
                    sheet.paste(picture, (x, y + LABEL))
                except Exception as e:  # one missing picture must not stop the others
                    print(f"no picture for {i}: {e}", flush=True)
                if i.startswith("aic-"):
                    time.sleep(1)  # AIC asks for at most one request per second
            page = io.BytesIO()
            sheet.save(page, "JPEG", quality=80)
            z.writestr(f"{start // (COLUMNS * ROWS):02}.jpg", page.getvalue())
    return out.getvalue()


def main(argv: list[str]) -> int:
    pool = build.read_pool(build.POOL)
    if argv == ["apply"]:
        apply(pool, read_choices())
        build.write_pool(build.POOL, pool)
        print({m: sum(m in e.get("moods", ()) for e in pool.items) for m in MOODS})
    elif len(argv) > 1 and argv[0] == "sheets":
        packed = base64.b64encode(sheets(argv[1:], pool)).decode()
        for i in range(0, len(packed), 4000):
            print("RAW " + packed[i:i + 4000])
        print("RAW-END")
    else:
        print(__doc__, file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
