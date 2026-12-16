"""Sorts each catalog image into the Explore screen's color buckets, using its thumbnail.

Adds to every entry:
    colors  buckets that clearly stand out, strongest first (may be empty)
    aspect  width / height of the thumbnail, so the grid can reserve the right space (0 = unknown)
"""
from __future__ import annotations

import base64
import io
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from typing import Callable

try:
    from PIL import Image, ImageStat
except ImportError:
    Image = None

GetBytes = Callable[[str], bytes]

MAX_THUMB_BYTES = 8_000_000
SAMPLE = 48
MIN_CONTRAST = 8  # spread of brightness, 0-128; below this it is an almost empty sheet or a black frame

# Share of the picture a bucket needs. Old varnish and paper make amber very common,
# so it needs more; a little strong red is already what the eye notices.
MIN_SHARE = {"blue": 0.18, "green": 0.15, "amber": 0.35, "red": 0.12, "dark": 0.50, "light": 0.40}


def http_get_bytes(url: str, user_agent: str) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": user_agent})
    with urllib.request.urlopen(req, timeout=30) as r:
        data = r.read(MAX_THUMB_BYTES + 1)
    if len(data) > MAX_THUMB_BYTES:
        raise ValueError("thumbnail is too large")
    return data


def bucket(h: int, s: int, v: int) -> str | None:
    """Bucket for one pixel, in Pillow's HSV (each 0-255). None = grey, brown or purple."""
    hue, sat, val = h * 360 / 255, s / 255, v / 255
    if val < 0.22:
        return "dark"
    if sat < 0.15:
        return "light" if val > 0.68 else None
    if hue < 18 or hue >= 340:
        return "red" if sat > 0.35 and val > 0.28 else None
    if hue < 62:
        if val > 0.80 and sat < 0.30:
            return "light"  # cream paper
        return "amber" if sat > 0.28 and val > 0.38 else None
    if hue < 165:
        return "green"
    if hue < 260:
        return "blue"
    return None


def classify(img) -> list[str]:
    small = img.convert("RGB").resize((SAMPLE, SAMPLE)).convert("HSV")
    raw = small.tobytes()
    counts = dict.fromkeys(MIN_SHARE, 0)
    for i in range(0, len(raw), 3):
        b = bucket(raw[i], raw[i + 1], raw[i + 2])
        if b:
            counts[b] += 1
    total = SAMPLE * SAMPLE
    found = [b for b in counts if counts[b] / total >= MIN_SHARE[b]]
    return sorted(found, key=lambda b: -counts[b])


def sample(entry: dict, get_bytes: GetBytes) -> tuple[list[str], float]:
    preview = entry.get("_preview")
    data = base64.b64decode(preview.split(",", 1)[1]) if preview else get_bytes(entry["thumb"])
    with Image.open(io.BytesIO(data)) as img:
        if not preview and ImageStat.Stat(img.convert("L")).stddev[0] < MIN_CONTRAST:
            raise ValueError("nearly blank")
        # The inline preview is only a few pixels wide: take the shape from the real size.
        w, h = (entry["width"], entry["height"]) if preview and entry["height"] else img.size
        return classify(img), round(w / h, 3)


def enrich(entries: list[dict], get_bytes: GetBytes | None, log=print) -> set[str]:
    """Fills in colors and aspect. Returns the ids whose thumbnail did not load or is nearly blank."""
    failed: set[str] = set()

    def work(entry: dict):
        try:
            return sample(entry, get_bytes)
        except Exception as e:
            return e

    if Image is None or get_bytes is None:
        log("[colors] skipped (needs Pillow and network access)")
        results = [([], 0)] * len(entries)
    else:
        with ThreadPoolExecutor(6) as pool:
            results = list(pool.map(work, entries))
    for entry, result in zip(entries, results):
        if isinstance(result, Exception):
            failed.add(entry["id"])
            if len(failed) <= 3:
                log(f"[colors] {entry['id']}: {result}")
            result = ([], 0)
        entry["colors"], entry["aspect"] = result
        entry.pop("_preview", None)
    log(f"[colors] {sum(bool(e['colors']) for e in entries)} of {len(entries)} have colors, {len(failed)} failed")
    return failed
