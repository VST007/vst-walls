#!/usr/bin/env python3
"""Add the story behind each picture to catalog/pool.json: 2 or 3 whole sentences of the museum's own text.

Never rewritten, never written by AI: sentences are only left out, after the ones that are kept.
Only from sources whose TEXT is free to use, which is a separate question from the picture itself:
    Cleveland      the whole dataset is CC0
    Chicago        "description" is CC BY 4.0: the app names the museum, links the license and says when it was shortened
    Rijksmuseum    object descriptions are CC0; only the ones in English
    NASA           written by NASA itself, so a work of the US government; the same credit check as for the picture
The Met and the National Gallery of Art allow only the basic facts, so their pictures have no story.

Runs by hand on GitHub (Nightly catalog > Run workflow > stories), since it asks the museums. Pictures that already
have a story keep it. Lines in the pool never move.

Usage:
    python catalog/stories.py --raw raw.json        ask the museums, keep their texts in raw.json, fill pool.json
    python catalog/stories.py --raw raw.json --again     choose again from raw.json, without asking anyone
"""
from __future__ import annotations

import argparse
import base64
import gzip
import html
import json
import re
import sys
import time
import urllib.parse
import xml.etree.ElementTree as ET
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import Callable

from build import POOL, read_pool, write_pool
from collect import LANG, USER_AGENT, XML, http_get, http_get_json, nasa_is_free


# --------------------------------------------------------------------------- asking the museums

def aic_texts(ids: list[str], get=http_get_json, sleep=time.sleep, **_) -> dict[str, str]:
    out = {}
    for i in range(0, len(ids), 50):
        res = get("https://api.artic.edu/api/v1/artworks?" + urllib.parse.urlencode(
            {"ids": ",".join(ids[i:i + 50]), "fields": "id,description", "limit": 50}), {"AIC-User-Agent": USER_AGENT})
        out.update({str(a["id"]): a.get("description") or "" for a in res.get("data") or []})
        sleep(1.0)
    return out


def cma_text(nid: str, get=http_get_json, **_) -> str:
    a = get("https://openaccess-api.clevelandart.org/api/artworks/" + nid, {}).get("data") or {}
    return (a.get("description") or a.get("did_you_know") or "") if a.get("share_license_status") == "CC0" else ""


def rijks_text(nid: str, get_bytes=http_get, **_) -> str:
    root = ET.fromstring(get_bytes("https://data.rijksmuseum.nl/oai?" + urllib.parse.urlencode(
        {"verb": "GetRecord", "metadataPrefix": "edm", "identifier": "https://id.rijksmuseum.nl/" + nid})))
    work = next(root.iter(XML["edm"] + "ProvidedCHO"), None)
    found = [] if work is None else [d.text.strip() for d in work.iter(XML["dc"] + "description") if d.get(LANG) == "en" and d.text]
    return max(found, key=len, default="")


def nasa_text(nid: str, get=http_get_json, **_) -> str:
    items = (get("https://images-api.nasa.gov/search?" + urllib.parse.urlencode({"nasa_id": nid}), {}).get("collection") or {}).get("items") or []
    d = next((x for i in items for x in i.get("data") or [] if x.get("nasa_id") == nid), {})
    return d.get("description") or "" if nasa_is_free(d) else ""


def one_by_one(ask: Callable) -> Callable:
    def all_of(ids: list[str], sleep=time.sleep, **how) -> dict[str, str]:
        out, failed = {}, []
        for nid in ids:
            try:
                out[nid] = ask(nid, **how)
            except Exception as e:  # one broken record must not stop the others
                failed.append(f"{nid}: {str(e)[:80]}")
            sleep(0.15)
        if failed:
            print(f"{ask.__name__}: {len(failed)} failed, such as {failed[:3]}", file=sys.stderr)
        return out
    return all_of


SOURCES = {"aic": aic_texts, "cma": one_by_one(cma_text), "rijks": one_by_one(rijks_text), "nasa": one_by_one(nasa_text)}


def ask_all(ids: list[str]) -> dict[str, str]:
    """Catalog id -> the museum's whole text, as it came."""
    def one(name: str) -> dict[str, str]:
        mine = [i.split("-", 1)[1] for i in ids if i.startswith(name + "-")]
        try:
            return {f"{name}-{k}": v for k, v in SOURCES[name](mine).items() if v.strip()}
        except Exception as e:
            print(f"::warning::{name} failed: {e!r}")
            return {}
    with ThreadPoolExecutor(len(SOURCES)) as pool:
        return {k: v for part in pool.map(one, SOURCES) for k, v in part.items()}


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raw", type=Path, required=True)
    ap.add_argument("--again", action="store_true", help="use the texts in --raw instead of asking the museums")
    ap.add_argument("--print-raw", action="store_true", help="also print the texts, packed, so they can be read from the log")
    ap.add_argument("--pool", type=Path, default=POOL)
    args = ap.parse_args(argv)
    pool = read_pool(args.pool)
    if not args.again:
        raw = ask_all([e["id"] for e in pool.items if not e.get("story")])
        args.raw.write_text(json.dumps(raw, ensure_ascii=False, indent=0), encoding="utf-8")
    raw = json.loads(args.raw.read_text(encoding="utf-8"))
    print("texts:", dict(Counter(k.split("-")[0] for k in raw)))
    if args.print_raw:
        packed = base64.b64encode(gzip.compress(json.dumps(raw, ensure_ascii=False).encode(), 9)).decode()
        for i in range(0, len(packed), 4000):
            print("RAW " + packed[i:i + 4000])
        print("RAW-END")
    return 0


if __name__ == "__main__":
    sys.exit(main())
