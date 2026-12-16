#!/usr/bin/env python3
"""Collect pictures for VST Walls: asks the museums, checks every license, and adds to catalog/pool.json.

Runs rarely and by hand (see "Adding pictures" in RELEASING.md). The nightly job never asks the museums:
it publishes from the pool with build.py.

Every entry must pass a license check against the source's own record. Nothing is accepted on keywords alone.
Pictures that are already in the pool keep their place; new ones go at the end.

Usage:
    python catalog/collect.py --total 2624      fill the pool up to this many pictures (needs Pillow)
"""
from __future__ import annotations

import argparse
import csv
import io
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import Callable, Iterable, Iterator

import colors
from build import LAUNCH, POOL, Pool, read_blocklist, read_pool, validate, write_pool

USER_AGENT = "VST Walls catalog builder (https://github.com/VST007/vst-walls)"
MIN_LONG_SIDE = 1600          # pixels; smaller images are not worth offering as wallpapers
MAX_LONG_SIDE = 3000          # what we ask for where the museum's server can resize
MAX_BYTES = 30_000_000        # bigger files take too long on a phone
SHAPES = (0.4, 2.6)           # width / height; long scrolls and friezes don't make wallpapers
MAX_PER_CREATOR = 40

Fetch = Callable[[str, dict], dict]


# --------------------------------------------------------------------------- http

def http_get(url: str, headers: dict | None = None, retries: int = 3) -> bytes:
    hdrs = {"User-Agent": USER_AGENT}
    hdrs.update(headers or {})
    last: Exception | None = None
    for attempt in range(retries):
        try:
            req = urllib.request.Request(url, headers=hdrs)
            with urllib.request.urlopen(req, timeout=60) as r:
                return r.read()
        except urllib.error.HTTPError as e:
            if 400 <= e.code < 500 and e.code not in (403, 429):
                raise  # 404 etc. won't change on retry
            last = e  # The Met answers 403, not 429, when requests come too fast
            time.sleep((10 if e.code in (403, 429) else 2) * (attempt + 1))
        except Exception as e:  # network errors
            last = e
            time.sleep(2 * (attempt + 1))
    raise RuntimeError(f"GET failed after {retries} tries: {url}: {last}")


def http_get_json(url: str, headers: dict | None = None) -> dict:
    return json.loads(http_get(url, {"Accept": "application/json", **(headers or {})}))


def until(deadline: float, do: Callable) -> Callable:
    """The same function, but after the deadline it fails at once. Every source copes with failed requests,
    so a slow museum then simply ends with what it has."""
    def limited(*args):
        if time.monotonic() > deadline:
            raise TimeoutError("out of time")
        return do(*args)
    return limited


def qs(params: dict) -> str:
    return urllib.parse.urlencode({k: v for k, v in params.items() if v is not None})


# --------------------------------------------------------------------------- helpers

def make_entry(**kw) -> dict:
    """Normalised catalog entry. Keys match the plan doc's catalog format."""
    entry = {
        "id": kw["id"],
        "title": (kw.get("title") or "Untitled").strip(),
        "creator": (kw.get("creator") or "").strip(),
        "year": (kw.get("year") or "").strip(),
        "source": kw["source"],
        "sourceUrl": kw["source_url"],
        "license": kw["license"],
        "credit": kw["credit"],
        "image": kw["image"],
        "thumb": kw["thumb"],
        "width": int(kw.get("width") or 0),
        "height": int(kw.get("height") or 0),
        "focus": kw.get("focus") or [0.5, 0.5],
        "fit": kw.get("fit") or "crop",
        "collections": sorted(set(kw.get("collections") or [])),
        "tags": [str(t).strip() for t in (kw.get("tags") or []) if str(t).strip()][:12],
    }
    return entry


def big_enough(width: int, height: int) -> bool:
    return max(width or 0, height or 0) >= MIN_LONG_SIDE


def query_shares(cfg: dict, limit: int) -> Iterator[tuple[dict, int]]:
    """Each query with the total the source may hold once that query is done.
    Splits the limit evenly, so the first query can't use up every slot and leave later
    collections (Earth, Night...) empty. Slots a query can't fill pass to the next one."""
    queries = cfg["queries"]
    for i, query in enumerate(queries):
        yield query, -(-limit * (i + 1) // len(queries))


def search(get: Fetch, url: str, headers: dict, have: dict) -> dict:
    """A failed search loses only its own results, unless the source has given nothing so far."""
    try:
        return get(url, headers)
    except Exception as e:
        if not have:
            raise
        print(f"search failed, keeping {len(have)} earlier entries: {e}", file=sys.stderr)
        return {}


def tagged(collections: Iterable[str], kind: str | None) -> list[str]:
    """Correct "paintings" and "prints" using the source's own object type, because a keyword
    search for "flowers" also returns vases. Unknown type: keep the query's collections."""
    tags = set(collections)
    if kind:
        tags -= {"paintings", "prints"}
        if re.search(r"\bpaintings?\b", kind, re.I):
            tags.add("paintings")
        if re.search(r"\bprints?\b", kind, re.I):
            tags.add("prints")
    return sorted(tags)


FLAT_ART = re.compile(r"\b(paintings?|prints?|drawings?|watercolou?rs?|pastels?|photographs?|posters?)\b", re.I)


def is_flat_art(kind: str | None) -> bool:
    """False for teapots, textiles ("Textiles-Printed" too), jewelry, books: photos of objects
    don't make wallpapers. Unknown type: allowed."""
    return not kind or bool(FLAT_ART.search(kind))


# --------------------------------------------------------------------------- sources

def fetch_met(cfg: dict, get: Fetch, limit: int, sleep: Callable[[float], None] = time.sleep,
              get_bytes: Callable[..., bytes] = http_get) -> list[dict]:
    """The Met. v1 search retired on 1 Oct 2026, so search uses v1.1.
    isPublicDomain exists only on the object record, so each object is checked."""
    base = "https://collectionapi.metmuseum.org/public/collection"
    out: dict[str, dict] = {}
    kinds: dict[str, str] = {}
    for query, cap in query_shares(cfg, limit):
        if len(out) >= cap:
            continue
        res = search(get, f"{base}/v1.1/search?" + qs({"q": query["q"], "hasImages": "true", "limit": 200}), {}, out)
        for oid in (res.get("objectIDs") or [])[:200]:
            if len(out) >= cap:
                break
            key = f"met-{oid}"
            if key in out:
                out[key]["collections"] = tagged(out[key]["collections"] + query["collections"], kinds[key])
                continue
            sleep(0.25)  # faster runs get blocked with 403
            try:
                o = get(f"{base}/v1/objects/{oid}", {})
            except Exception:
                continue  # the search index can list ids whose record is gone (404)
            if o.get("isPublicDomain") is not True:
                continue
            img = o.get("primaryImage") or ""
            kind = f"{o.get('classification') or ''} {o.get('objectName') or ''}".strip()
            if not img or not is_flat_art(kind):
                continue
            # The Met does not publish pixel sizes; primaryImage is the full-resolution file.
            kinds[key] = kind
            out[key] = make_entry(
                id=key, title=o.get("title"), creator=o.get("artistDisplayName"), year=o.get("objectDate"),
                source="The Met", source_url=o.get("objectURL") or f"https://www.metmuseum.org/art/collection/search/{oid}",
                license="CC0-1.0", credit="The Metropolitan Museum of Art, CC0",
                image=img, thumb=o.get("primaryImageSmall") or img,
                width=0, height=0, collections=tagged(query["collections"], kinds[key]),
            )
    return list(out.values())


def fetch_aic(cfg: dict, get: Fetch, limit: int, sleep: Callable[[float], None] = time.sleep,
              get_bytes: Callable[..., bytes] = http_get) -> list[dict]:
    """Art Institute of Chicago. Public-domain filter in the query; 1686 px is the
    largest IIIF width they allow for public-domain images, so these start whole (fit "blur")."""
    headers = {"AIC-User-Agent": USER_AGENT}
    fields = "id,title,artist_display,date_display,image_id,is_public_domain,thumbnail,artwork_type_title"
    out: dict[str, dict] = {}
    kinds: dict[str, str] = {}
    for query, cap in query_shares(cfg, limit):
        if len(out) >= cap:
            continue
        params = {"q": query["q"], "query[term][is_public_domain]": "true", "fields": fields, "limit": 100}
        res = search(get, "https://api.artic.edu/api/v1/artworks/search?" + qs(params), headers, out)
        iiif = (res.get("config") or {}).get("iiif_url") or "https://www.artic.edu/iiif/2"
        for a in res.get("data") or []:
            if len(out) >= cap:
                break
            if a.get("is_public_domain") is not True or not a.get("image_id"):
                continue
            if not is_flat_art(a.get("artwork_type_title")):
                continue
            key = f"aic-{a['id']}"
            if key in out:
                out[key]["collections"] = tagged(out[key]["collections"] + query["collections"], kinds[key])
                continue
            th = a.get("thumbnail") or {}
            w, h = int(th.get("width") or 0), int(th.get("height") or 0)
            if not big_enough(w, h):
                continue
            served_w = min(1686, w)
            served_h = round(h * served_w / w) if w else 0
            kinds[key] = a.get("artwork_type_title") or ""
            out[key] = make_entry(
                id=key, title=a.get("title"), creator=(a.get("artist_display") or "").split("\n")[0],
                year=a.get("date_display"), source="Art Institute of Chicago",
                source_url=f"https://www.artic.edu/artworks/{a['id']}", license="CC0-1.0",
                credit="Art Institute of Chicago, CC0",
                image=f"{iiif}/{a['image_id']}/full/1686,/0/default.jpg",
                thumb=f"{iiif}/{a['image_id']}/full/400,/0/default.jpg",
                width=served_w, height=served_h, fit="blur", collections=tagged(query["collections"], kinds[key]),
            )
            if th.get("lqip"):
                out[key]["_preview"] = th["lqip"]  # a tiny inline image: no thumbnail download needed
        sleep(1.0)  # AIC asks scrapers for at most one request per second
    return list(out.values())


def fetch_cma(cfg: dict, get: Fetch, limit: int, sleep: Callable[[float], None] = time.sleep,
              get_bytes: Callable[..., bytes] = http_get) -> list[dict]:
    """Cleveland Museum of Art. cc0 flag in the query, share_license_status checked again."""
    out: dict[str, dict] = {}
    kinds: dict[str, str] = {}
    for query, cap in query_shares(cfg, limit):
        if len(out) >= cap:
            continue
        params = {"q": query["q"], "cc0": "", "has_image": 1, "type": query.get("type"), "limit": 200}
        res = search(get, "https://openaccess-api.clevelandart.org/api/artworks/?" + qs(params), {}, out)
        for a in res.get("data") or []:
            if len(out) >= cap:
                break
            if a.get("share_license_status") != "CC0" or not is_flat_art(a.get("type")):
                continue
            imgs = a.get("images") or {}
            pr, web = imgs.get("print") or {}, imgs.get("web") or {}
            if not pr.get("url"):
                continue
            w, h = int(pr.get("width") or 0), int(pr.get("height") or 0)
            if not big_enough(w, h):
                continue
            key = f"cma-{a['id']}"
            if key in out:
                out[key]["collections"] = tagged(out[key]["collections"] + query["collections"], kinds[key])
                continue
            creators = a.get("creators") or []
            kinds[key] = a.get("type") or ""
            out[key] = make_entry(
                id=key, title=a.get("title"), creator=(creators[0].get("description") if creators else ""),
                year=a.get("creation_date"), source="Cleveland Museum of Art",
                source_url=a.get("url") or "", license="CC0-1.0", credit="Cleveland Museum of Art, CC0",
                image=pr["url"], thumb=web.get("url") or pr["url"], width=w, height=h,
                collections=tagged(query["collections"], kinds[key]),
            )
    return list(out.values())


NGA_DATA = "https://raw.githubusercontent.com/NationalGalleryOfArt/opendata/main/data"
IN_COLOR = re.compile(r"watercolor|gouache|pastel|\boil\b|colou?r (woodcut|lithograph|aquatint|drypoint)|woodcut in .*colou?r", re.I)


def fetch_nga(cfg: dict, get: Fetch, limit: int, sleep: Callable[[float], None] = time.sleep,
              get_bytes: Callable[..., bytes] = http_get) -> list[dict]:
    """National Gallery of Art. No search API: it publishes its whole catalog as CSV files.
    openaccess is 1 on the image's own record when the museum offers that image under CC0."""
    csv.field_size_limit(10**9)

    def rows(name: str) -> Iterator[dict]:
        return csv.DictReader(io.StringIO(get_bytes(f"{NGA_DATA}/{name}.csv").decode("utf-8")))

    images = {}
    for r in rows("published_images"):
        if r["openaccess"] == "1" and r["viewtype"] == "primary" and big_enough(int(r["width"] or 0), int(r["height"] or 0)):
            images[r["depictstmsobjectid"]] = r
    objects = {r["objectid"]: r for r in rows("objects") if r["objectid"] in images}
    words = defaultdict(list)
    for r in rows("objects_terms"):
        if r["objectid"] in objects and r["termtype"] in ("Theme", "Keyword"):
            words[r["objectid"]].append(r["term"])

    out: dict[str, dict] = {}
    for query, cap in query_shares(cfg, limit):
        match = re.compile(rf"\b({query['words']})\b", re.I)
        kinds = query.get("kinds") or ["Painting", "Drawing", "Print"]
        found = [o for o in objects.values() if o["classification"] in kinds
                 and (o["classification"] == "Painting" or IN_COLOR.search(o["medium"]))
                 and match.search("; ".join([o["title"], *([] if query.get("title_only") else words[o["objectid"]])]))]
        # Paintings first; inside each kind, spread evenly over the collection instead of taking its oldest part.
        found.sort(key=lambda o: (kinds.index(o["classification"]), o["uuid"]))
        for o in found:
            key = f"nga-{o['objectid']}"
            if key in out:
                out[key]["collections"] = tagged(out[key]["collections"] + query["collections"], o["classification"])
                continue
            if len(out) >= cap:
                continue
            img = images[o["objectid"]]
            w, h = int(img["width"]), int(img["height"])
            url, sw, sh = iiif(img["iiifurl"], w, h, MAX_LONG_SIDE)
            out[key] = make_entry(
                id=key, title=o["title"], creator=o["attribution"], year=o["displaydate"],
                source="National Gallery of Art", source_url=f"https://www.nga.gov/collection/art-object-page.{o['objectid']}.html",
                license="CC0-1.0", credit="Courtesy National Gallery of Art, Washington",
                image=url, thumb=iiif(img["iiifurl"], w, h, 500)[0], width=sw, height=sh,
                collections=tagged(query["collections"], o["classification"]),
            )
    return list(out.values())


def iiif(base: str, w: int, h: int, long_side: int) -> tuple[str, int, int]:
    """An IIIF image address no larger than long_side, never enlarged, and the size it will have."""
    scale = min(1.0, long_side / max(w, h))
    sw = max(1, round(w * scale))
    return f"{base}/full/{sw},/0/default.jpg", sw, round(h * scale)


XML = {"dc": "{http://purl.org/dc/elements/1.1/}", "dcterms": "{http://purl.org/dc/terms/}",
       "edm": "{http://www.europeana.eu/schemas/edm/}", "ore": "{http://www.openarchives.org/ore/terms/}",
       "rdf": "{http://www.w3.org/1999/02/22-rdf-syntax-ns#}", "skos": "{http://www.w3.org/2004/02/skos/core#}"}
LANG = "{http://www.w3.org/XML/1998/namespace}lang"
RIJKS_LICENSES = {"creativecommons.org/publicdomain/mark/1.0": "PDM-1.0", "creativecommons.org/publicdomain/zero/1.0": "CC0-1.0"}


def rijks_record(xml: bytes) -> dict | None:
    """The fields we need from one EDM record, or None if its rights are not exactly one public-domain mark or CC0."""
    root = ET.fromstring(xml)
    resource, about = XML["rdf"] + "resource", XML["rdf"] + "about"

    def links(tag: str) -> list[str]:
        ns, name = tag.split(":")
        found = []
        for el in root.iter(XML[ns] + name):
            found += [el.get(resource)] if el.get(resource) else [c.get(about) for c in el if c.get(about)]
        return [f for f in found if f]

    rights = {re.sub(r"^https?://|/(deed\.\w+)?$", "", r) for r in links("edm:rights")}
    if len(rights) != 1 or not rights <= set(RIJKS_LICENSES):
        return None
    image = next((u for u in links("edm:isShownBy") if "/full/" in u), None)
    work = next(root.iter(XML["edm"] + "ProvidedCHO"), None)
    if image is None or work is None:
        return None

    def text(parent, tag: str) -> str:
        ns, name = tag.split(":")
        found = [el for el in parent.iter(XML[ns] + name) if (el.text or "").strip()]
        return next((el.text.strip() for el in found if el.get(LANG) == "en"), found[0].text.strip() if found else "")

    names = {el.get(about): text(el, "skos:prefLabel") for el in root.iter() if el.get(about)}
    people = [names.get(u, "") for u in links("dc:creator")]
    kinds = [names.get(el.get(resource), "") for el in work.iter(XML["dc"] + "type")]
    return {
        "license": RIJKS_LICENSES[rights.pop()], "iiif": image.split("/full/")[0],
        "title": text(work, "dc:title"), "creator": next((p for p in people if p), "") or text(work, "dc:creator"),
        "year": text(work, "dcterms:created"), "kind": " ".join(k for k in kinds if k),
        "page": next(iter(links("edm:isShownAt")), ""),
    }


def fetch_rijks(cfg: dict, get: Fetch, limit: int, sleep: Callable[[float], None] = time.sleep,
                get_bytes: Callable[..., bytes] = http_get) -> list[dict]:
    """Rijksmuseum. Search gives ids; the record of each one names its rights and its image."""
    out: dict[str, dict] = {}
    seen: set[str] = set()
    for query, cap in query_shares(cfg, limit):
        if len(out) >= cap:
            continue
        url, left = "https://data.rijksmuseum.nl/search/collection?" + qs({**query["find"], "imageAvailable": "true"}), 3
        while url and left and len(out) < cap:
            left -= 1
            page = search(get, url, {}, out)
            url = (page.get("next") or {}).get("id")
            for ref in page.get("orderedItems") or []:
                key = "rijks-" + ref["id"].rsplit("/", 1)[-1]
                if key in out:
                    out[key]["collections"] = sorted({*out[key]["collections"], *query["collections"]})
                if ref["id"] in seen or len(out) >= cap:
                    continue
                seen.add(ref["id"])
                sleep(0.15)
                try:
                    r = rijks_record(get_bytes("https://data.rijksmuseum.nl/oai?" + qs(
                        {"verb": "GetRecord", "metadataPrefix": "edm", "identifier": ref["id"]})))
                    if r is None or not is_flat_art(r["kind"]):
                        continue
                    info = get(r["iiif"] + "/info.json", {})
                    w, h = int(info["width"]), int(info["height"])
                except Exception as e:
                    print(f"[rijks] {ref['id']}: {str(e)[:120]}", file=sys.stderr)
                    continue
                if not big_enough(w, h):
                    continue
                image, sw, sh = iiif(r["iiif"], w, h, MAX_LONG_SIDE)
                out[key] = make_entry(
                    id=key, title=r["title"], creator=r["creator"], year=r["year"], source="Rijksmuseum",
                    source_url=(r["page"] or ref["id"]).replace("http://", "https://"), license=r["license"],
                    credit="Rijksmuseum, Amsterdam", image=image, thumb=iiif(r["iiif"], w, h, 500)[0],
                    width=sw, height=sh, collections=tagged(query["collections"], r["kind"]),
                )
    return list(out.values())


# NASA's records have no license field, so a picture is kept only if its credit names NASA and nobody else.
NASA_UNITS = re.compile(
    r"(nasa('s)?|jsc|gsfc|ksc|msfc|larc|grc|afrc|hq|headquarters|johnson|goddard|kennedy|marshall|langley|glenn|armstrong"
    r"|nasa earth observatory|earth observatory|sdo|solar dynamics observatory|landsat|modis|(modis )?(land )?rapid response( team)?|modis land|goddard modis rapid response( team)?"
    r"|rapid response|worldview|goes project|suomi npp|viirs|gsfc photo|scientific visualization studio|svs)"
    r"( (space|research|flight|space flight|flight research) center)?", re.I)
PERSON = re.compile(r"[A-Z][\w'\u2019-]+( [A-Z]\.)?( [A-Z][\w'\u2019-]+){1,2}")
OUTSIDERS = re.compile(
    r"\b(ESA|CSA|JAXA|ISRO|DLR|ASI|CNES|ESO|NOAO|NOAA|USGS|NSF|STScI|AURA|CXC|SAO|SSC|CfA|JPL|USAF|NRL|AP|SOHO|JHU\w*)\b"
    r"|\b[Cc]altech\b|(?i:universit|institut|observatories|european space|canadian space|space agency|roscosmos|japan aerospace"
    r"|air force|u\.?s\.? navy|geological survey|hubble heritage|hubble site|spacex|space exploration tech|boeing|lockheed|northrop"
    r"|grumman|rocketdyne|aerojet|orbital atk|united launch|ball aerospace|raytheon|blue origin|sierra n|getty|reuters"
    r"|copyright|\u00a9|\(c\)|all rights reserved|with permission|\binc\b\.?|\bllc\b|\bcorp)")
NOT_A_PHOTO = re.compile(r"artist|illustrat|render|concept|animation|simulat|infographic|logo|poster|insignia|\bpatch\b|diagram"
                         r"|graphic|visualiz|\bmap\b|chart|model of", re.I)
PEOPLE_AT_WORK = re.compile(r"training|portrait|\bteam\b|employee|visit|\btour\b|ceremony|award|speak|meeting|conference|briefing"
                            r"|hardware|mock-?up|technician|engineers?\b|students?|poses|smiles|interview|exhibit|lecture", re.I)


SKY_OR_EARTH = re.compile(
    r"nebula|galax|\bstars?\b|starry|supernova|comet|meteor|milky way|\bsun\b|sunrise|sunset|solar (flare|eclipse|storm|prominence)"
    r"|coronal|\bmoons?\b|moonrise|lunar eclipse|crescent|eclipse|aurora|\bearth('s)?\b|planet|jupiter|saturn|\bmars\b|venus|mercury"
    r"|neptune|uranus|pluto|hurricane|typhoon|cyclone|storm|cloud|island|river|lake|\bsea\b|ocean|coast|gulf|\bbay\b|delta|bloom"
    r"|desert|dunes?|sahara|glacier|\bice\b|iceberg|snow|volcano|mountain|himalaya|\bandes\b|\balps\b|canyon|reef|atoll|crater"
    r"|night sky|at night|city lights|horizon|limb", re.I)
EVENTS = re.compile(r"\b(technicians?|workers?|processing facility|payload|clean ?room|visitors?|guests?|crowds?|attend\w*|festival|student"
                    r"|glasses|watch(es|ed|ing)? the|viewing|lander|rover|module|aircraft|helicopter|launch pad|lifts? off|liftoff"
                    r"|moon tree|photobomb|for analysis|snoopy|bea\b|bill nelson|workshop|town ?hall|dart|damage|carpenter|mercury 7|countdown|hangar"
                    r"|rollout|offload|safety|p-3|flag|vab|vehicle assembly|rocket|launcher|restoration|webs)", re.I)


def nasa_credits(d: dict) -> list[str]:
    """Every credit in a record: its two credit fields, and "Credit: ..." or "Courtesy of ..." in the text."""
    text = re.sub(r"<[^>]+>", "\n", str(d.get("description") or ""))
    said = re.findall(r"\b(?:credits?|photo by|courtesy(?: of)?)\s*:?\s*(.{2,160}?)(?:[.;]?\s*(?:\n|$)|\.\s|\s{2,}|\s(?=NASA image use|To read|For more|More info|Read more|Follow us|<))",
                      text, re.I)
    return [c.strip(" .:()\"") for c in [d.get("photographer") or "", d.get("secondary_creator") or "", *said] if c.strip(" .:()\"")]


def is_nasa_only(credit: str) -> bool:
    """True for "NASA/JSC", "NASA/Goddard/SDO", "NASA/Bill Ingalls" and "James Blair - NASA - JSC"."""
    parts = [p.strip(" .") for p in re.split(r"/|,|;|&| - |\band\b", credit) if p.strip(" .")]
    units = [p for p in parts if NASA_UNITS.fullmatch(p)]
    others = [p for p in parts if not NASA_UNITS.fullmatch(p)]
    if not any("nasa" in p.lower() for p in units):
        return False
    # One name next to NASA is its own photographer. Lists of names are outside scientists.
    return not others or (len(others) == 1 and "," not in credit and " and " not in credit and bool(PERSON.fullmatch(others[0])))


def nasa_is_free(d: dict) -> bool:
    credits = nasa_credits(d)
    text = " ".join(str(d.get(k) or "") for k in ("title", "description", "secondary_creator", "photographer"))
    return bool(credits) and all(map(is_nasa_only, credits)) and not OUTSIDERS.search(text)


def fetch_nasa(cfg: dict, get: Fetch, limit: int, sleep: Callable[[float], None] = time.sleep,
               get_bytes: Callable[..., bytes] = http_get) -> list[dict]:
    """NASA Image and Video Library: photos by NASA itself, see nasa_is_free. Skips JPL, which has its own terms."""
    exclude = {c.upper() for c in cfg.get("exclude_centers", [])}
    out: dict[str, dict] = {}
    seen, refused = Counter(), Counter()
    for query, cap in query_shares(cfg, limit):
        for page in range(1, query.get("pages", 3) + 1):
            if len(out) >= cap:
                break
            res = search(get, "https://images-api.nasa.gov/search?" + qs(
                {"q": query["q"], "media_type": "image", "page_size": 100, "page": page}), {}, out)
            items = (res.get("collection") or {}).get("items") or []
            for item in items:
                if len(out) >= cap:
                    break
                d = (item.get("data") or [{}])[0]
                nid = d.get("nasa_id")
                if not nid or (d.get("center") or "").upper() in exclude:
                    continue
                key = f"nasa-{nid}"
                if key in out:
                    out[key]["collections"] = sorted(set(out[key]["collections"]) | set(query["collections"]))
                    continue
                seen["read"] += 1
                if not nasa_is_free(d):
                    seen["credit not clearly NASA alone"] += 1
                    refused.update(nasa_credits(d) or ["(none)"])
                    continue
                title = re.sub(r"by (the )?(expedition \d+ )?crew", "", str(d.get("title") or ""), flags=re.I)
                about = title + " " + str(d.get("description") or "")[:400]
                if not SKY_OR_EARTH.search(title) or NOT_A_PHOTO.search(about) or PEOPLE_AT_WORK.search(title) or EVENTS.search(about):
                    seen["not a picture of space or Earth"] += 1
                    continue
                try:
                    assets = get(f"https://images-api.nasa.gov/asset/{urllib.parse.quote(nid)}", {})
                except Exception:
                    continue
                hrefs = [i.get("href", "") for i in (assets.get("collection") or {}).get("items") or []]
                orig = next((u for u in hrefs if "~orig." in u and u.lower().endswith((".jpg", ".jpeg", ".png"))), None)
                if not orig:
                    continue
                thumb = next((u for u in hrefs if "~thumb." in u), None) or next(
                    (u for u in hrefs if "~small." in u or "~medium." in u), orig)
                out[key] = make_entry(
                    id=key, title=d.get("title"), creator=d.get("secondary_creator") or d.get("photographer") or "NASA",
                    year=(d.get("date_created") or "")[:4], source="NASA",
                    source_url=f"https://images.nasa.gov/details/{urllib.parse.quote(nid)}", license="PD-NASA",
                    credit="NASA", image=orig.replace("http://", "https://"), thumb=thumb.replace("http://", "https://"),
                    width=0, height=0, collections=query["collections"], tags=d.get("keywords"),
                )
            if len(items) < 100:
                break
    print(f"[nasa] {dict(seen)}; refused credits: {[(c[:60], n) for c, n in refused.most_common(25)]}")
    return list(out.values())


FETCHERS = {"met": fetch_met, "aic": fetch_aic, "cma": fetch_cma, "nga": fetch_nga, "rijks": fetch_rijks, "nasa": fetch_nasa}


# --------------------------------------------------------------------------- quality

# Titles that don't make a calm wallpaper or only matched a search by accident: paperwork, portraits, religious scenes,
# cruel or intimate ones.
UNSUITABLE = re.compile(
    r"\b(title page|frontispiece|verso|bookplate|trade card|advertisement|ground plan|floor plan|plan of|plate \d+ from the plan|diagram"
    r"|fragment|sheet of|studies|sketchbook|page from|letter to|design for (a |an )?(jewel|plate|vases?|title)|ontwerp(en)?"
    r"|bandontwerp(en)?|studieblad|portrait|self-portrait|crucifi\w+|christ|virgin|madonna|holy family|saints?|piet\u00e0|penitent"
    r"|iconoclasm|martyr\w*|massacre|execution|explosion|battle|fighting|behead\w*|lamentation|entombment|slaughter\w*|sacrific\w+"
    r"|dead|death|corpse|carcass|pig's head|skulls?|vanitas|suicide|rape|nudes?|naked|brothel|courtesans?|slaves?|slavery|negro\w*"
    r"|savages?|hanged|torture|flagellation|autopsy|anatom\w+|night mare|kills?|khujasta|tuti-?nama|abduction|smallpox|burning of|dandy)\b", re.I)
JAPANESE = re.compile(r"japan|utagawa|hiroshige|hokusai|koson|kunisada|kuniyoshi|toyokuni|harunobu|utamaro|kiyonaga|sharaku|torii|suzuki"
                      r"|kitagawa|katsushika|katsukawa|yoshitoshi|yoshida|kawase|hasui|shinsui|yashima|kubo shunman|keisai|eisen|kikukawa"
                      r"|hosoda|isoda|okumura|ishikawa toyo|nishikawa|shoun|kawanabe|kobayashi|shibata|totoya|hokkei", re.I)


def tidy(entry: dict) -> dict:
    """"Japanese prints" must be just that: a search for Hiroshige also finds painters he inspired."""
    tags = set(entry["collections"])
    if "japanese prints" in tags and not ("prints" in tags and JAPANESE.search(entry["creator"])):
        tags.discard("japanese prints")
    return {**entry, "collections": sorted(tags)}


def is_pale_sheet(entry: dict) -> bool:
    """Black lines on paper: fine engravings and sketches, but too empty for a wallpaper."""
    return (entry["source"] != "NASA" and not {"paintings", "japanese prints"} & set(entry["collections"])
            and not set(entry["colors"]) - {"light"})


def image_size(url: str) -> tuple[int, int, int]:
    """Width, height and file size of an image, from its first part only."""
    from PIL import Image, ImageFile
    Image.MAX_IMAGE_PIXELS = None  # only the header is read here
    last: Exception | None = None
    for attempt in range(3):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT, "Range": "bytes=0-1048575"})
            with urllib.request.urlopen(req, timeout=20) as r:
                total = int((r.headers.get("Content-Range") or "/0").split("/")[-1].replace("*", "0")
                            or 0) or int(r.headers.get("Content-Length") or 0)
                parser = ImageFile.Parser()
                for _ in range(16):
                    parser.feed(r.read(65536))
                    if parser.image:
                        return (*parser.image.size, total)
            raise ValueError("no image size in the first megabyte")
        except urllib.error.HTTPError as e:
            last = e
            if e.code == 404:
                break
            time.sleep(3 * (attempt + 1))
        except Exception as e:
            last = e
            time.sleep(attempt + 1)
    raise RuntimeError(f"{url}: {last}")


def check_images(entries: list[dict], size_of=image_size, log=print) -> list[dict]:
    """Keeps entries whose image opens, is large enough and not too heavy; fills in sizes the source doesn't give.
    Resized (IIIF) addresses are skipped: the museum already told us their size."""
    def check(e: dict) -> str | None:
        if "/full/" in e["image"]:
            return None
        try:
            w, h, size = size_of(e["image"])
        except Exception as x:
            return str(x)[:160]
        if not big_enough(w, h):
            return "too small"
        if size > MAX_BYTES:
            return "file too large"
        e["width"], e["height"] = w, h
        return None

    with ThreadPoolExecutor(6) as pool:
        problems = list(pool.map(check, entries))
    count = Counter("did not open" if p and p.startswith("http") else p for p in problems if p)
    if count:
        log(f"[images] left out: {dict(count)}; for example {next(p for p in problems if p)}")
    return [e for e, p in zip(entries, problems) if not p]


def theme(entry: dict) -> str:
    """The one subject a picture counts for when themes are mixed."""
    return next((c for c in entry["collections"] if c not in ("paintings", "prints", "impressionism")), "other")


def without_repeats(entries: list[dict], had: Iterable[dict] = ()) -> list[dict]:
    """Museums own many prints of the same work, and NASA has rows of photos with one title."""
    titles, people, out = Counter(), Counter(), []

    def count(e: dict) -> bool:
        work = (e["source"] == "NASA", e["title"].lower(), re.split(r"[(,]", e["creator"].lower())[0].strip())
        person = (e["source"], work[2])
        if titles[work] >= (4 if work[0] else 1) or (not work[0] and work[2] and people[person] >= MAX_PER_CREATOR):
            return False
        titles[work] += 1
        people[person] += 1
        return True

    for e in had:
        count(e)
    for e in entries:
        if count(e):
            out.append(e)
    return out


# --------------------------------------------------------------------------- choosing and mixing

def turns(entries: list[dict], key: Callable[[dict], str]) -> list[dict]:
    """One from each group in turn, keeping the order inside each group."""
    groups: dict[str, list[dict]] = defaultdict(list)
    for e in entries:
        groups[key(e)].append(e)
    longest = max(map(len, groups.values()), default=0)
    return [g[i] for i in range(longest) for g in groups.values() if i < len(g)]


def evenly(groups: dict[str, list[dict]]) -> list[dict]:
    """All groups spread over the whole list, so any stretch of it has about the same blend."""
    placed = [((i + 0.5) / len(g), name, e) for name, g in groups.items() for i, e in enumerate(g)]
    return [e for _, _, e in sorted(placed, key=lambda p: p[:2])]


def by_theme(entries: list[dict]) -> dict[str, list[dict]]:
    groups: dict[str, list[dict]] = defaultdict(list)
    for e in entries:
        groups[theme(e)].append(e)
    return groups


def choose(by_source: dict[str, list[dict]], shares: dict[str, float], wanted: int) -> list[dict]:
    """Up to `wanted` pictures. Each source gets its share; what one can't fill goes to the others.
    Small themes are taken first, then sources and themes are both spread evenly, from the launch to the last week."""
    take = dict.fromkeys(by_source, 0)
    while sum(take.values()) < wanted:
        open_ = [s for s in by_source if take[s] < len(by_source[s])]
        if not open_:
            break
        s = min(open_, key=lambda s: (take[s] + 1) / shares[s])
        take[s] += 1
    return evenly({s: evenly(by_theme(turns(by_source[s], theme)[:n])) for s, n in take.items() if n})


# --------------------------------------------------------------------------- main

def collect(config: dict, have: list[dict], wanted: int, get: Fetch, get_bytes: Callable[..., bytes] = http_get,
            thumbs: colors.GetBytes | None = None, size_of=image_size, blocked: Iterable[str] = (),
            sleep: Callable[[float], None] = time.sleep, log=print, minutes: float = 25) -> list[dict]:
    """New pictures to add after the ones we have."""
    skip = set(blocked) | {e["id"] for e in have}

    def one(name: str) -> list[dict]:
        cfg, began = config[name], time.monotonic()
        end = began + minutes * 60
        try:
            got = FETCHERS[name](cfg, until(end, get), cfg["max_items"],
                                 lambda s: sleep(s) if time.monotonic() < end else None, until(end, get_bytes))
        except Exception as e:  # one broken source must not stop the others
            log(f"[{name}] FAILED: {e!r}")
            return []
        log(f"[{name}] {len(got)} with a clear license after {(time.monotonic() - began) / 60:.0f} min")
        good = [tidy(e) for e in got if not validate(e) and e["id"] not in skip and not UNSUITABLE.search(e["title"])]
        opened = check_images(good, until(time.monotonic() + minutes * 40, size_of), log) if thumbs else good
        failed = colors.enrich(opened, thumbs and until(time.monotonic() + minutes * 30, thumbs), log)
        shaped = [e for e in opened if e["id"] not in failed and not (thumbs and is_pale_sheet(e)) and (not e["aspect"] or SHAPES[0] <= e["aspect"] <= SHAPES[1])]
        log(f"[{name}] {len(good)} suitable, {len(opened)} images open, {len(shaped)} usable after {(time.monotonic() - began) / 60:.0f} min")
        return shaped

    names = [n for n in FETCHERS if (config.get(n) or {}).get("enabled")]
    with ThreadPoolExecutor(len(names) or 1) as pool:  # each source is its own server, so they can run side by side
        results = dict(zip(names, pool.map(one, names)))
    unique = without_repeats([e for n in names for e in results[n]], have)
    ids = {e["id"] for e in unique}
    by_source = {n: [e for e in results[n] if e["id"] in ids] for n in names}
    log("after removing repeats: " + ", ".join(f"{n} {len(v)}" for n, v in by_source.items()))
    return choose({n: v for n, v in by_source.items() if v}, {n: config[n].get("share", 1) for n in names}, wanted)


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--total", type=int, required=True, help="how many pictures the pool should hold")
    ap.add_argument("--pool", type=Path, default=POOL)
    ap.add_argument("--config", type=Path, default=Path(__file__).with_name("sources.json"))
    ap.add_argument("--blocklist", type=Path, default=Path(__file__).with_name("blocklist.txt"))
    args = ap.parse_args(argv)

    pool = read_pool(args.pool) if args.pool.exists() else Pool(LAUNCH, [])
    new = collect(json.loads(args.config.read_text(encoding="utf-8")), pool.items, args.total - len(pool.items),
                  http_get_json, thumbs=lambda url: colors.http_get_bytes(url, USER_AGENT), blocked=read_blocklist(args.blocklist))
    pool.items.extend(new)
    write_pool(args.pool, pool)
    for part, items in (("launch", pool.items[:pool.launch]), ("reserve", pool.items[pool.launch:])):
        print(f"{part}: {len(items)} {dict(Counter(e['source'] for e in items).most_common())}")
        print(f"  collections {dict(Counter(c for e in items for c in e['collections']).most_common())}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
