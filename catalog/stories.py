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


# --------------------------------------------------------------------------- choosing the sentences

ENOUGH = 3        # sentences
GOOD = 420        # characters; a third sentence must fit in this
MOST = 560        # and the first two in this
LEAST = 90

LICENSE = {"aic": "CC-BY-4.0", "cma": "CC0-1.0", "rijks": "CC0-1.0", "nasa": "PD-NASA"}

ABBREVIATIONS = re.compile(
    r"(?:\b(?:[A-Z]|Mr|Mrs|Ms|Dr|St|Ste|Sts|Jr|Sr|Mt|Ft|No|Nos|vs|ca?|cat|fig|figs|fl|b|d|r|p|pp|vol|ed|etc|approx|Prof|Rev|Gen|Col|Capt|Lt|Gov"
    r"|Jan|Feb|Mar|Apr|Jun|Jul|Aug|Sept?|Oct|Nov|Dec|inv|\w+sz|i\.e|e\.g|a\.m|p\.m|U\.S|U\.K|D\.C|B\.C|A\.D)|\s[a-z])\.$")
# The text is about where the work hangs, another picture, or how to use the site: no use on a phone, so the story ends before it.
LEAVE_OUT = re.compile(
    r"on view|on display|next to it|in this (gallery|room|case)|nearby|displayed here|hang(s|ing) (here|next)|to the (left|right) of this (painting|work)"
    r"|\bbequest|\bon loan\b|^purchased (in|with)|^(gift|donat\w+) |credits?:|\bphoto by|courtesy of|image use policy|https?:|www\.|to read more|for more (info|about)|read more|click|download|follow us|like us|find us"
    r"|\bCMA \d{4}\.|above image|folder lists|time-lapse|\bmovie|\bis expected to|\bwill (sweep|be visible|pass)|image above|below image|image below|animation|this video|\(?see (fig|also|image)|panels? ?#|\bcat\. no|art institute\u2019s collection",
    re.I)
NASA_LABEL = re.compile(r"^(?:\(?[\w-]*\d{4,}[\w-]*\)?\s*)?(?:\([^)]{6,60}\)\s*)?(?:-{1,3}|\u2013|\u2014)\s*(?=[A-Z])"
                        r"|^caption:\s*|^\([^)]{6,}\)\s+(?=[A-Z])|^(?:nasa |image )+(?:released|acquired|taken|captured):?\s+[A-Z][a-z]+ \d{1,2}, \d{4}\s+(?=[A-Z])", re.I)
# "Roelant Saverij (1578 - 1639). Elijah fed by the ravens, 1634." A caption in front of the text, not a sentence.
CAPTION = re.compile(r"(\d{4}\)?|centur(y|ies)\)?|[cC]\. ?\d{3,4}.*|\d{4} ?[-\u2013] ?\d{2,4}\)?)\.$")
VERB = re.compile(r"\b(is|are|was|were|has|have|had|be|been|can|could|\w{3,}(ed|es)|shows?|made|became|began|stands?|took|went|came|wrote|saw|built|lies|sits|seems?)\b")


def plain(text: str) -> str:
    """Without HTML. Nothing else about the words changes."""
    text = re.sub(r"</?(p|br|div|li|h\d)\b[^>]*>|[\r\n]+", " ", text, flags=re.I)
    text = html.unescape(html.unescape(re.sub(r"<[^>]+>", "", text)))
    text = re.sub(r"\s+", " ", text.replace("\u200b", "").replace("\u00ad", "")).strip()
    return re.sub(r" ([.,;:])(?= |$)", r"\1", text)


def sentences(text: str) -> list[str]:
    out, start = [], 0
    for m in re.finditer(r"[.!?]+[\"\u201d\u2019')\]]*\s+(?=[\"\u201c\u2018'(\[]?[A-Z0-9\u00c0-\u00de])", text):
        piece = text[start:m.end()].strip()
        if ABBREVIATIONS.search(piece) or piece.count("(") > piece.count(")"):
            continue
        out.append(piece)
        start = m.end()
    return out + ([text[start:].strip()] if text[start:].strip() else [])


def story(text: str, source: str) -> tuple[str, bool] | None:
    """The first 2 or 3 sentences and whether the text goes on after them. None when there are no 2 good ones."""
    text = plain(text)
    if source == "nasa":
        text = NASA_LABEL.sub("", text)
    all_of_it = sentences(text)
    captions = [i for i, s in enumerate(all_of_it[:3]) if len(s) < 130 and CAPTION.search(s) and not VERB.search(s)]
    if captions:
        all_of_it = all_of_it[captions[-1] + 1:]
    kept: list[str] = []
    for s in all_of_it[:ENOUGH]:
        if LEAVE_OUT.search(s) or not re.search(r"[.!?][\"\u201d\u2019')\]]*$", s):
            break
        if s in kept:  # some NASA captions say everything twice
            break
        if len(" ".join([*kept, s])) > (MOST if len(kept) < 2 else GOOD):
            break
        kept.append(s)
    found = " ".join(kept)
    return (found, len(kept) < len(all_of_it)) if len(kept) >= 2 and len(found) >= LEAST else None


def fill(items: list[dict], raw: dict[str, str]) -> int:
    """Adds the stories. A picture that already has one keeps it, so a story never changes by itself."""
    added = 0
    for e in items:
        source = e["id"].split("-", 1)[0]
        found = None if e.get("story") or e["id"] not in raw else story(raw[e["id"]], source)
        if found:
            e["story"], e["storyLicense"] = found[0], LICENSE[source]
            if found[1]:
                e["storyShortened"] = True
            added += 1
    return added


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
    added = fill(pool.items, raw)
    write_pool(args.pool, pool)
    for part, items in (("launch", pool.items[:pool.launch]), ("reserve", pool.items[pool.launch:])):
        print(f"{part}: {dict(Counter(e['source'] for e in items if e.get('story')))} of {len(items)}")
    print(f"{added} stories added")
    if args.print_raw:
        packed = base64.b64encode(gzip.compress(json.dumps(raw, ensure_ascii=False).encode(), 9)).decode()
        for i in range(0, len(packed), 4000):
            print("RAW " + packed[i:i + 4000])
        print("RAW-END")
    return 0


if __name__ == "__main__":
    sys.exit(main())
