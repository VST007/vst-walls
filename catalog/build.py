#!/usr/bin/env python3
"""Publish catalog.json and daily.json for VST Walls from the pictures in catalog/pool.json.

The pool is one fixed list. Its first pictures are the launch set, the rest is the reserve. From the weekly start date,
the next 12 of the reserve come out every 7 days. What is out on a date follows from the date alone, so a missed night
or a failed run changes nothing, and nothing that is out ever leaves or moves (except ids in blocklist.txt).

Usage:
    python catalog/build.py --out site                                  launch set only
    python catalog/build.py --out site --weekly-start 2027-01-04        plus every week released so far
    python catalog/build.py --out site --weekly-start 2027-01-04 --today 2027-03-01     as it will be on that date

Standard library only. New pictures are added to the pool with collect.py.
"""
from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import re
import shutil
import sys
import urllib.error
import urllib.request
from collections import Counter
from dataclasses import dataclass
from pathlib import Path
from typing import Iterable

POOL = Path(__file__).with_name("pool.json")
NATURE = Path(__file__).with_name("nature.json")
LAUNCH = 2000
PER_WEEK = 12
DAILY_DAYS = 30
LOW_RESERVE_WEEKS = 8

LICENSES = {
    "CC0-1.0": {"label": "CC0 1.0", "url": "https://creativecommons.org/publicdomain/zero/1.0/", "credit_required": False},
    "PDM-1.0": {"label": "Public domain", "url": "https://creativecommons.org/publicdomain/mark/1.0/", "credit_required": False},
    "PD-NASA": {"label": "Public domain (NASA)", "url": "https://www.nasa.gov/nasa-brand-center/images-and-media/", "credit_required": False},
}

# The nature photos have a list of their own, nature.json, which only 1.3.0 and newer read. They are never in catalog.json,
# so they can't become the picture of the day.
NATURE_LICENSES = {
    "PD-NPS": {"label": "Public domain (NPS)", "url": "https://www.nps.gov/aboutus/disclaimer.htm", "credit_required": False},
}

# For the museum's text about a picture (see stories.py). A picture itself is never taken with any of the extra ones here.
STORY_LICENSES = {
    "CC0-1.0": LICENSES["CC0-1.0"],
    "PD-NASA": LICENSES["PD-NASA"],
    "CC-BY-4.0": {"label": "CC BY 4.0", "url": "https://creativecommons.org/licenses/by/4.0/", "credit_required": True},
}


# --------------------------------------------------------------------------- the pool

@dataclass
class Pool:
    launch: int        # how many of the first items are the launch set
    items: list[dict]  # in the order of release


def read_pool(path: Path) -> Pool:
    data = json.loads(path.read_text(encoding="utf-8"))
    return Pool(data["launch"], data["items"])


def write_pool(path: Path, pool: Pool) -> None:
    """One picture per line, so a change in git shows exactly which pictures it touches."""
    lines = ",\n".join(json.dumps(e, ensure_ascii=False, separators=(",", ":")) for e in pool.items)
    path.write_text(f'{{"launch":{pool.launch},"items":[\n{lines}\n]}}\n', encoding="utf-8")


def validate(entry: dict, licenses: dict = LICENSES) -> list[str]:
    problems = []
    if entry["license"] not in licenses:
        problems.append("unknown license")
    for k in ("image", "thumb", "sourceUrl"):
        if not str(entry.get(k, "")).startswith("https://"):
            problems.append(f"{k} is not https")
    if entry.get("story") and entry.get("storyLicense") not in STORY_LICENSES:
        problems.append("story without a known license")
    return problems


def read_blocklist(path: Path) -> set[str]:
    """Ids of reported images, one per line. Everything after a # is a comment."""
    if not path.exists():
        return set()
    lines = (line.split("#")[0].strip() for line in path.read_text(encoding="utf-8").splitlines())
    return {line for line in lines if line}


# --------------------------------------------------------------------------- what is out on a date

def released(pool: Pool, start: dt.date | None, today: dt.date) -> list[dict]:
    """The launch set and every week that has begun, in pool order. Weekly pictures carry their release date.
    A week is counted by place in the pool, so a blocked picture never moves the others to another week."""
    out = [dict(e) for e in pool.items[:pool.launch]]
    if start is None:
        return out
    weeks = max(0, (today - start).days // 7 + 1)
    for i, e in enumerate(pool.items[pool.launch:pool.launch + weeks * PER_WEEK]):
        out.append({**e, "released": (start + dt.timedelta(weeks=i // PER_WEEK)).isoformat()})
    return out


def daily_pick(date: dt.date, ids: Iterable[str]) -> str | None:
    """Rendezvous hashing: the id with the smallest hash of 'date|id' wins.
    Adding or removing a few entries rarely changes other days' picks.
    The Android app uses the same rule (DailyPick.kt) when daily.json is stale."""
    best, best_h = None, None
    for i in ids:
        h = hashlib.sha256(f"{date.isoformat()}|{i}".encode()).hexdigest()
        if best_h is None or h < best_h:
            best, best_h = i, h
    return best


def build_daily(entries: list[dict], start: dt.date, days: int = DAILY_DAYS) -> list[dict]:
    pool = [e["id"] for e in entries if e["fit"] == "crop"] or [e["id"] for e in entries]
    return [{"date": (start + dt.timedelta(d)).isoformat(), "id": daily_pick(start + dt.timedelta(d), pool)}
            for d in range(days)] if pool else []


def build(pool: Pool, today: dt.date, start: dt.date | None = None, blocked: Iterable[str] = ()) -> tuple[dict, dict]:
    blocked = set(blocked)
    entries = [e for e in released(pool, start, today) if e["id"] not in blocked]
    broken = [e["id"] for e in entries if validate(e)]
    if broken:
        raise ValueError(f"not allowed in the app: {broken[:5]}")
    catalog = {
        "version": 1,
        "generated": today.isoformat(),
        "licenses": {**LICENSES, **STORY_LICENSES},
        "sources": dict(Counter(e["source"] for e in entries).most_common()),
        "count": len(entries),
        "items": entries,
    }
    return catalog, {"version": 1, "generated": today.isoformat(), "days": build_daily(entries, today)}


def build_nature(items: list[dict], blocked: Iterable[str] = ()) -> dict:
    """nature.json: all the nature photos at once, without a place in the weekly pictures."""
    entries = [e for e in items if e["id"] not in set(blocked)]
    broken = [e["id"] for e in entries if validate(e, NATURE_LICENSES)]
    if broken:
        raise ValueError(f"not allowed in the app: {broken[:5]}")
    return {"version": 1, "licenses": NATURE_LICENSES, "count": len(entries), "items": entries}


# --------------------------------------------------------------------------- the safety check before publishing

def lost_or_moved(live: list[str], new: list[str], blocked: Iterable[str] = ()) -> str | None:
    """Phones already have the live list. The new one must start with exactly the same pictures."""
    kept = [i for i in live if i not in set(blocked)]
    if new[:len(kept)] == kept:
        return None
    gone = set(kept) - set(new)
    return f"{len(gone)} released pictures would disappear, such as {sorted(gone)[:3]}" if gone else "released pictures would move"


def live_ids(url: str) -> list[str]:
    """Ids in the published catalog; empty before the very first publish. Any other problem stops the run."""
    try:
        with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "VST Walls"}), timeout=60) as r:
            return [e["id"] for e in json.loads(r.read())["items"] if e["id"] != UPDATE_CARD]
    except urllib.error.HTTPError as e:
        if e.code == 404:
            return []
        raise


# --------------------------------------------------------------------------- telling phones about a new version

UPDATE_CARD = "app-update"  # the same id as in CatalogRepository.kt, which hides it from 1.1.0 on
CARD_TILE = Path(__file__).with_name("update-card.jpg")
CARD_PICTURE = Path(__file__).with_name("update-card-open.jpg")  # as tall as a phone, which shows an opened picture from edge to edge
PAGES = "https://vst007.github.io/vst-walls/"


def app_release(release: dict) -> dict:
    """app.json for the app's own update notice, from GitHub's answer about the newest published release."""
    version = re.fullmatch(r"v(\d+)\.(\d\d?)\.(\d\d?)", release["tag_name"])
    apks = [a for a in release["assets"] if a["name"].endswith(".apk")]
    if not version or len(apks) != 1:
        raise ValueError(f"release {release['tag_name']} needs a tag like v1.2.3 and exactly one APK")
    digest = apks[0].get("digest") or ""
    if not re.fullmatch(r"sha256:[0-9a-f]{64}", digest):
        raise ValueError(f"GitHub gave no SHA-256 for {apks[0]['name']}")
    major, minor, patch = map(int, version.groups())
    return {
        "versionCode": major * 10000 + minor * 100 + patch,
        "versionName": f"{major}.{minor}.{patch}",
        "apk": apks[0]["browser_download_url"],
        "sha256": digest.removeprefix("sha256:"),
        "page": release["html_url"],
        "notes": (release.get("body") or "").replace("\r\n", "\n"),
    }


def update_card(app: dict) -> dict:
    """1.0.0 has no update notice, but it shows this list: so the first "picture" in Explore tells it about the new version.
    It must never become a wallpaper by itself: it isn't in daily.json, and "blur" keeps it out of the app's own daily pick."""
    return {
        "id": UPDATE_CARD, "title": f"Version {app['versionName']} is here", "creator": "Update VST Walls", "year": "",
        "source": "VST Walls", "sourceUrl": app["apk"], "license": "Free update",
        "credit": "Tap \u201cView on source site\u201d below to download the new version. Open the file to install it. Your favorites stay.",
        "image": PAGES + CARD_PICTURE.name, "thumb": PAGES + CARD_TILE.name, "width": 1080, "height": 2400,
        "focus": [0.5, 0.5], "fit": "blur", "collections": [], "colors": [], "aspect": 0.667, "tags": ["update"],
    }


# --------------------------------------------------------------------------- main

def a_date(text: str) -> dt.date | None:
    text = text.strip()
    if not text:
        return None
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", text):
        raise argparse.ArgumentTypeError(f"write the date like 2027-01-04, not {text!r}")
    return dt.date.fromisoformat(text)


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--out", type=Path, required=True, help="output folder for catalog.json and daily.json")
    ap.add_argument("--weekly-start", type=a_date, default=None, help="date of the first 12 new pictures; empty = none yet")
    ap.add_argument("--today", type=a_date, default=None, help="pretend it is this date")
    ap.add_argument("--live", help="address of the published catalog.json; stop if a picture in it would be lost or moved")
    ap.add_argument("--release", type=Path, help="GitHub's answer about the newest release; adds app.json and the card for 1.0.0")
    ap.add_argument("--pool", type=Path, default=POOL)
    ap.add_argument("--nature", type=Path, default=NATURE)
    ap.add_argument("--blocklist", type=Path, default=Path(__file__).with_name("blocklist.txt"))
    args = ap.parse_args(argv)

    pool, blocked = read_pool(args.pool), read_blocklist(args.blocklist)
    today = args.today or dt.datetime.now(dt.timezone.utc).date()
    catalog, daily = build(pool, today, args.weekly_start, blocked)
    nature = build_nature(json.loads(args.nature.read_text(encoding="utf-8"))["items"], blocked)
    if not catalog["items"]:
        print("The catalog would be empty; nothing written.", file=sys.stderr)
        return 1
    if args.live:
        problem = lost_or_moved(live_ids(args.live), [e["id"] for e in catalog["items"]], blocked)
        if problem:
            print(f"::error::Not published: {problem}. Check WEEKLY_START and catalog/pool.json.", file=sys.stderr)
            return 1

    args.out.mkdir(parents=True, exist_ok=True)
    if args.release:
        try:
            app = app_release(json.loads(args.release.read_text(encoding="utf-8")))
        except (KeyError, ValueError) as e:
            # The pictures matter more: publish them, without an update notice.
            print(f"::warning::No update notice: {e}")
        else:
            (args.out / "app.json").write_text(json.dumps(app, ensure_ascii=False, indent=1), encoding="utf-8")
            if app["versionCode"] > 10000:
                catalog["items"].insert(0, update_card(app))
                shutil.copy(CARD_TILE, args.out)
                shutil.copy(CARD_PICTURE, args.out)
            print(f"app.json: {app['versionName']}")
    (args.out / "catalog.json").write_text(json.dumps(catalog, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    (args.out / "nature.json").write_text(json.dumps(nature, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    (args.out / "daily.json").write_text(json.dumps(daily, indent=1), encoding="utf-8")
    weekly = sum("released" in e for e in catalog["items"])
    left = len(pool.items) - len(released(pool, args.weekly_start, today))
    print(f"{today}: {catalog['count']} pictures, {weekly} of them weekly; {left // PER_WEEK} weeks left in the reserve")
    print(f"sources: {catalog['sources']}")
    print(f"nature.json: {nature['count']} photos")
    if args.weekly_start and left < LOW_RESERVE_WEEKS * PER_WEEK:
        print(f"::warning::Only {left // PER_WEEK} weeks of new pictures left. Add more, see RELEASING.md.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
