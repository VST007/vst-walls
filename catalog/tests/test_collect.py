"""Offline tests for catalog/collect.py. Run: python -m pytest catalog/tests -q"""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import build  # noqa: E402
import collect  # noqa: E402

CONFIG = {
    "met": {"enabled": True, "max_items": 10, "queries": [{"q": "landscape", "collections": ["paintings"]}]},
    "aic": {"enabled": True, "max_items": 10, "queries": [{"q": "landscape", "collections": ["paintings"]}]},
    "cma": {"enabled": True, "max_items": 10, "queries": [{"q": "sea", "type": "Painting", "collections": ["paintings"]}]},
    "nasa": {"enabled": True, "max_items": 10, "exclude_centers": ["JPL"], "queries": [{"q": "nebula", "collections": ["space"]}]},
}

MET_OBJECTS = {
    1: {"objectID": 1, "isPublicDomain": True, "primaryImage": "https://images.metmuseum.org/a.jpg",
        "primaryImageSmall": "https://images.metmuseum.org/a_s.jpg", "title": "Hills", "artistDisplayName": "A. Painter",
        "objectDate": "1880", "objectURL": "https://www.metmuseum.org/art/collection/search/1"},
    2: {"objectID": 2, "isPublicDomain": False, "primaryImage": "https://images.metmuseum.org/b.jpg", "title": "Modern"},
    3: {"objectID": 3, "isPublicDomain": True, "primaryImage": "", "title": "No image"},
}

AIC_SEARCH = {
    "config": {"iiif_url": "https://www.artic.edu/iiif/2"},
    "data": [
        {"id": 10, "title": "Field", "artist_display": "B. Artist\nFrench, 1840-1926", "date_display": "1890",
         "image_id": "abc", "is_public_domain": True, "thumbnail": {"width": 4000, "height": 3000}},
        {"id": 11, "title": "Copyrighted", "image_id": "def", "is_public_domain": False,
         "thumbnail": {"width": 4000, "height": 3000}},
        {"id": 12, "title": "Tiny", "image_id": "ghi", "is_public_domain": True, "thumbnail": {"width": 800, "height": 600}},
    ],
}

CMA_SEARCH = {
    "data": [
        {"id": 20, "title": "Sea", "creation_date": "1870", "share_license_status": "CC0", "url": "https://clevelandart.org/art/20",
         "creators": [{"description": "C. Marine (Dutch, 1820-1890)"}],
         "images": {"web": {"url": "https://openaccess-cdn.clevelandart.org/20_web.jpg", "width": "900", "height": "600"},
                    "print": {"url": "https://openaccess-cdn.clevelandart.org/20_print.jpg", "width": "3400", "height": "2267"}}},
        {"id": 21, "title": "Not CC0", "share_license_status": "Copyrighted",
         "images": {"print": {"url": "https://x/21.jpg", "width": "3400", "height": "2000"}}},
    ]
}

NASA_SEARCH = {"collection": {"items": [
    {"data": [{"nasa_id": "N1", "title": "Carina Nebula", "center": "GSFC", "date_created": "2009-04-01T00:00:00Z", "description": "A nebula. Credit: NASA/Goddard"}]},
    {"data": [{"nasa_id": "N2", "title": "Rover", "center": "JPL", "description": "From JPL."}]},
    {"data": [{"nasa_id": "N3", "title": "Partner image", "center": "HQ", "description": "Image copyright Someone."}]},
]}}
NASA_ASSETS = {"N1": {"collection": {"items": [
    {"href": "http://images-assets.nasa.gov/image/N1/N1~orig.jpg"},
    {"href": "http://images-assets.nasa.gov/image/N1/N1~thumb.jpg"},
    {"href": "http://images-assets.nasa.gov/image/N1/metadata.json"},
]}}}


class FakeGet:
    def __init__(self):
        self.calls = []

    def __call__(self, url, headers):
        self.calls.append((url, headers))
        if "metmuseum.org" in url and "/v1.1/search" in url:
            return {"total": 3, "objectIDs": [1, 2, 3, 1]}
        if "metmuseum.org" in url and "/objects/" in url:
            return MET_OBJECTS[int(url.rsplit("/", 1)[1])]
        if "api.artic.edu" in url:
            return AIC_SEARCH
        if "clevelandart.org" in url:
            return CMA_SEARCH
        if "images-api.nasa.gov/search" in url:
            return NASA_SEARCH
        if "images-api.nasa.gov/asset/" in url:
            return NASA_ASSETS[url.rsplit("/", 1)[1]]
        raise AssertionError(f"unexpected url {url}")


def gather(config=CONFIG, get=None, wanted=100, **kw):
    return collect.collect(config, kw.pop("have", []), wanted, get or FakeGet(), sleep=lambda s: None, log=lambda *a: None, **kw)


def run():
    get = FakeGet()
    return sorted(gather(get=get), key=lambda e: e["id"]), get


def test_only_licensed_items_are_kept():
    items, _ = run()
    assert [e["id"] for e in items] == ["aic-10", "cma-20", "met-1", "nasa-N1"]
    assert {e["license"] for e in items} <= set(build.LICENSES)


def test_met_uses_v11_search_and_checks_each_object():
    _, get = run()
    urls = [u for u, _ in get.calls if "metmuseum" in u]
    assert any("/v1.1/search?" in u for u in urls)
    assert not any("/v1/search" in u for u in urls)          # retired endpoint
    assert sum("/objects/1" in u for u in urls) == 1          # duplicate id fetched once


def test_aic_uses_public_domain_filter_header_and_1686_width():
    items, get = run()
    url, headers = next((u, h) for u, h in get.calls if "artic.edu" in u)
    assert "query%5Bterm%5D%5Bis_public_domain%5D=true" in url
    assert "AIC-User-Agent" in headers
    e = next(e for e in items if e["id"] == "aic-10")
    assert e["image"].endswith("/abc/full/1686,/0/default.jpg")
    assert e["fit"] == "blur" and e["width"] == 1686 and e["height"] == 1264
    assert e["creator"] == "B. Artist"


def test_cma_uses_print_image_and_int_sizes():
    items, _ = run()
    e = next(e for e in items if e["id"] == "cma-20")
    assert e["image"].endswith("20_print.jpg") and e["thumb"].endswith("20_web.jpg")
    assert (e["width"], e["height"]) == (3400, 2267)


def test_nasa_skips_jpl_and_copyright_and_uses_https():
    items, get = run()
    ids = [e["id"] for e in items if e["source"] == "NASA"]
    assert ids == ["nasa-N1"]
    e = items[-1]
    assert e["image"] == "https://images-assets.nasa.gov/image/N1/N1~orig.jpg"
    assert e["year"] == "2009"
    assert not any("/asset/N2" in u or "/asset/N3" in u for u, _ in get.calls)


def test_http_get_does_not_retry_404(monkeypatch):
    import urllib.error
    calls = []

    def fake_urlopen(req, timeout):
        calls.append(req.full_url)
        raise urllib.error.HTTPError(req.full_url, 404, "Not Found", {}, None)

    monkeypatch.setattr(collect.urllib.request, "urlopen", fake_urlopen)
    monkeypatch.setattr(collect.time, "sleep", lambda s: None)
    try:
        collect.http_get_json("https://example.org/x")
    except urllib.error.HTTPError:
        pass
    assert len(calls) == 1


def test_query_shares_split_the_limit_and_pass_on_unused_slots():
    caps = [c for _, c in collect.query_shares({"queries": [1, 2, 3, 4]}, 60)]
    assert caps == [15, 30, 45, 60]
    assert [c for _, c in collect.query_shares({"queries": [1, 2, 3]}, 10)][-1] == 10


def test_first_query_does_not_starve_later_collections():
    cfg = {"enabled": True, "max_items": 4, "queries": [
        {"q": "nebula", "collections": ["space"]}, {"q": "earth from space", "collections": ["earth"]}]}

    def get(url, headers):
        if "/asset/" in url:
            nid = url.rsplit("/", 1)[1]
            return {"collection": {"items": [{"href": f"http://images-assets.nasa.gov/image/{nid}/{nid}~orig.jpg"}]}}
        prefix = "S" if "nebula" in url else "E"
        return {"collection": {"items": [{"data": [{"nasa_id": f"{prefix}{i}", "title": f"Moon {i}", "keywords": ["Hubble"], "secondary_creator": "NASA/GSFC"}]}
                                         for i in range(50)]}}
    got = collect.fetch_nasa(cfg, get, 4)
    assert [e["collections"] for e in got] == [["space"], ["space"], ["earth"], ["earth"]]
    assert got[0]["tags"] == ["Hubble"]


def test_tagged_uses_the_sources_own_object_type():
    assert collect.tagged(["paintings", "nature"], "Ceramics") == ["nature"]
    assert collect.tagged(["paintings", "landscapes"], "Prints") == ["landscapes", "prints"]
    assert collect.tagged(["paintings"], "") == ["paintings"]


def test_catalog_has_no_private_keys_and_always_has_colors():
    items, _ = run()
    for e in items:
        assert not [k for k in e if k.startswith("_")]
        assert e["colors"] == [] and e["aspect"] == 0  # no get_bytes given, so nothing was sampled


def test_http_get_waits_and_retries_403(monkeypatch):
    import urllib.error
    waits = []

    def fake_urlopen(req, timeout):
        raise urllib.error.HTTPError(req.full_url, 403, "Forbidden", {}, None)

    monkeypatch.setattr(collect.urllib.request, "urlopen", fake_urlopen)
    monkeypatch.setattr(collect.time, "sleep", waits.append)
    try:
        collect.http_get_json("https://example.org/x")
    except RuntimeError:
        pass
    assert waits == [10, 20, 30]


def test_only_flat_art_is_kept():
    for kind in ("Paintings", "Drawing and Watercolor", "Photographs", "Prints Print", ""):
        assert collect.is_flat_art(kind), kind
    for kind in ("Textiles-Printed", "Ceramics-Porcelain", "Silver Teakettle", "Jewelry"):
        assert not collect.is_flat_art(kind), kind
    assert collect.tagged(["prints"], "Textiles-Printed") == []


def test_a_broken_source_or_search_loses_only_its_own_pictures():
    def down(url, headers):
        if "nasa" in url:
            raise RuntimeError("down")
        return FakeGet()(url, headers)
    assert {e["source"] for e in gather(get=down)} == {"The Met", "Art Institute of Chicago", "Cleveland Museum of Art"}

    def second_fails(url, headers):
        if "q=two" in url:
            raise RuntimeError("HTTP Error 403: Forbidden")
        return FakeGet()(url, headers)
    cfg = {"met": {**CONFIG["met"], "queries": [{"q": "one", "collections": []}, {"q": "two", "collections": []}]}}
    assert [e["id"] for e in gather(cfg, second_fails)] == ["met-1"]


def test_a_source_that_runs_out_of_time_keeps_what_it_has():
    clock = [0.0]

    def get(url, headers):
        clock[0] += 60
        return FakeGet()(url, headers)
    real = collect.time.monotonic
    collect.time.monotonic = lambda: clock[0]
    try:
        assert [e["id"] for e in gather({"met": CONFIG["met"]}, get, minutes=1.5)] == ["met-1"]
        assert gather({"met": CONFIG["met"]}, get, minutes=0.5) == []
    finally:
        collect.time.monotonic = real


def test_met_skips_object_that_404s():
    def get(url, headers):
        if "/v1.1/search" in url:
            return {"total": 2, "objectIDs": [999, 1]}
        if url.endswith("/objects/999"):
            raise RuntimeError("HTTP Error 404: Not Found")
        return FakeGet()(url, headers)
    assert [e["id"] for e in gather({"met": CONFIG["met"]}, get)] == ["met-1"]


def test_blocked_and_already_collected_pictures_are_not_added_again():
    assert {e["id"] for e in gather(blocked={"met-1"}, have=[e for e in run()[0] if e["id"] == "cma-20"])} == {"aic-10", "nasa-N1"}


# ---------------------------------------------------------------- National Gallery of Art

NGA = {
    "published_images": "uuid,iiifurl,viewtype,width,height,openaccess,depictstmsobjectid\n"
                        "a,https://api.nga.gov/iiif/a,primary,6000,4000,1,1\n"
                        "b,https://api.nga.gov/iiif/b,primary,6000,4000,0,2\n"      # not open access
                        "c,https://api.nga.gov/iiif/c,alternate,6000,4000,1,3\n"    # the back of it
                        "d,https://api.nga.gov/iiif/d,primary,900,700,1,4\n"        # too small
                        "e,https://api.nga.gov/iiif/e,primary,2000,3000,1,5\n"
                        "f,https://api.nga.gov/iiif/f,primary,2000,3000,1,6\n",
    "objects": "objectid,uuid,title,attribution,displaydate,medium,classification\n"
               "1,a1,Landscape at Dawn,A. Painter,1880,oil on canvas,Painting\n2,b1,Landscape B,B,1950,oil on canvas,Painting\n"
               "3,c1,Landscape C,C,1880,oil on canvas,Painting\n4,d1,Landscape D,D,1880,oil on canvas,Painting\n"
               "5,e1,Hills,E,1790,watercolor,Drawing\n6,f1,Landscape F,F,1790,etching,Print\n",
    "objects_terms": "termid,objectid,termtype,term\n9,5,Theme,Landscape\n",
}


def test_nga_uses_only_open_access_images_in_color():
    cfg = {"queries": [{"words": "landscape", "collections": ["paintings", "landscapes"]}]}
    got = collect.fetch_nga(cfg, None, 10, get_bytes=lambda url: NGA[url.rsplit("/", 1)[1][:-4]].encode())
    assert [e["id"] for e in got] == ["nga-1", "nga-5"]
    assert got[0]["image"] == "https://api.nga.gov/iiif/a/full/3000,/0/default.jpg"
    assert (got[0]["width"], got[0]["height"]) == (3000, 2000)
    assert got[1]["image"].endswith("/full/2000,/0/default.jpg")      # never enlarged
    assert got[1]["collections"] == ["landscapes"]                    # a drawing is not a painting


# ---------------------------------------------------------------- Rijksmuseum

PDM, CC0 = "http://creativecommons.org/publicdomain/mark/1.0/", "https://creativecommons.org/publicdomain/zero/1.0/"


def edm(*rights):
    marks = "".join(f'<edm:rights rdf:resource="{r}"/>' for r in rights)
    return f"""<OAI-PMH xmlns="http://www.openarchives.org/OAI/2.0/"><GetRecord><record><metadata>
    <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns:ore="http://www.openarchives.org/ore/terms/"
      xmlns:edm="http://www.europeana.eu/schemas/edm/" xmlns:dc="http://purl.org/dc/elements/1.1/"
      xmlns:dcterms="http://purl.org/dc/terms/" xmlns:skos="http://www.w3.org/2004/02/skos/core#">
    <ore:Aggregation rdf:about="x"><edm:aggregatedCHO><edm:ProvidedCHO rdf:about="https://id.rijksmuseum.nl/1">
      <dc:creator rdf:resource="https://id.rijksmuseum.nl/7"/><dc:title xml:lang="nl">De molen</dc:title>
      <dc:title xml:lang="en">The Mill</dc:title><dc:type rdf:resource="https://id.rijksmuseum.nl/8"/>
      <dcterms:created xml:lang="en">c. 1668</dcterms:created></edm:ProvidedCHO></edm:aggregatedCHO>{marks}
    <edm:isShownAt><edm:WebResource rdf:about="https://www.rijksmuseum.nl/nl/collectie/SK-1"/></edm:isShownAt>
    <edm:isShownBy rdf:resource="https://iiif.micr.io/AbC/full/max/0/default.jpg"/></ore:Aggregation>
    <edm:Agent rdf:about="https://id.rijksmuseum.nl/7"><skos:prefLabel xml:lang="en">Jacob van Ruisdael</skos:prefLabel></edm:Agent>
    <skos:Concept rdf:about="https://id.rijksmuseum.nl/8"><skos:prefLabel xml:lang="nl">schilderij</skos:prefLabel>
      <skos:prefLabel xml:lang="en">painting</skos:prefLabel></skos:Concept>
    </rdf:RDF></metadata></record></GetRecord></OAI-PMH>""".encode()


def test_rijks_needs_exactly_one_public_domain_mark():
    assert collect.rijks_record(edm(PDM))["license"] == "PDM-1.0"
    assert collect.rijks_record(edm(CC0))["license"] == "CC0-1.0"
    for rights in ([], ["http://rightsstatements.org/vocab/InC/1.0/"], [PDM, "http://rightsstatements.org/vocab/InC/1.0/"],
                   ["https://creativecommons.org/licenses/by/4.0/"]):
        assert collect.rijks_record(edm(*rights)) is None, rights


def test_rijks_reads_the_english_names_and_a_resized_image():
    def get(url, headers):
        if url.endswith("/info.json"):
            assert url == "https://iiif.micr.io/AbC/info.json"
            return {"width": 8000, "height": 6000}
        return {"orderedItems": [{"id": "https://id.rijksmuseum.nl/1"}, {"id": "https://id.rijksmuseum.nl/1"}]}
    cfg = {"queries": [{"find": {"type": "painting"}, "collections": ["paintings", "landscapes"]}]}
    got = collect.fetch_rijks(cfg, get, 10, lambda s: None, lambda url: edm(PDM))
    assert len(got) == 1
    e = got[0]
    assert (e["id"], e["title"], e["creator"], e["year"]) == ("rijks-1", "The Mill", "Jacob van Ruisdael", "c. 1668")
    assert e["image"] == "https://iiif.micr.io/AbC/full/3000,/0/default.jpg" and e["height"] == 2250
    assert e["sourceUrl"] == "https://www.rijksmuseum.nl/nl/collectie/SK-1"


# ---------------------------------------------------------------- NASA: only NASA's own photos

def test_nasa_credit_must_name_nasa_and_nobody_else():
    yes = [{"photographer": "NASA/JSC"}, {"secondary_creator": "NASA/Goddard/SDO"}, {"photographer": "James Blair - NASA - JSC"},
           {"description": "A view. Credit: NASA/Bill Ingalls"}, {"description": "Sun. Credit: NASA/GSFC/SDO NASA image use policy. x"},
           {"description": "Photo credit: NASA"}]
    no = [{}, {"description": "No credit at all."}, {"photographer": "Chris Hadfield"}, {"description": "Credit: NASA, ESA"},
          {"secondary_creator": "NASA/JPL-Caltech"}, {"secondary_creator": "NASA, N. Walborn and J. Smith"},
          {"description": "Credit: NASA/Hubble Heritage Team"}, {"description": "Credit: NASA/SpaceX"},
          {"photographer": "NASA/JSC", "description": "Courtesy of Getty Images"}, {"photographer": "NASA/Goddard/Arizona State University"},
          {"photographer": "NASA", "description": "Processed at the University of Arizona."}, {"photographer": "NASA/Jane Doe, Boeing"},
          {"photographer": "NASA", "description": "ESA (European Space Agency) astronaut on board."},
          {"photographer": "NASA", "description": "Image copyright Someone."}, {"photographer": "NASA ESA CSA STScI"}]
    assert [d for d in yes if not collect.nasa_is_free(d)] == []
    assert [d for d in no if collect.nasa_is_free(d)] == []


# ---------------------------------------------------------------- quality, choosing, mixing

def entry(i, source="A", title=None, theme="nature", creator=""):
    return collect.make_entry(id=f"{source}-{i}", title=title or f"Title {i}", creator=creator, source=source, source_url="https://x",
                              license="CC0-1.0", credit="", image="https://x/i.jpg", thumb="https://x/t.jpg", collections=[theme])


def test_small_heavy_and_broken_images_are_left_out():
    sizes = {"https://x/1": (3000, 2000, 5), "https://x/2": (900, 800, 5), "https://x/3": (9000, 8000, 90_000_000)}

    def size_of(url):
        if url not in sizes:
            raise RuntimeError("404")
        return sizes[url]
    entries = [{**entry(i), "image": f"https://x/{i}"} for i in (1, 2, 3, 4)]
    kept = collect.check_images(entries, size_of, log=lambda *a: None)
    assert [(e["id"], e["width"], e["height"]) for e in kept] == [("A-1", 3000, 2000)]


def test_repeats_are_left_out():
    waves = [entry(i, s, "The Great Wave", creator="Hokusai (Japanese)") for s in "AB" for i in range(3)]
    assert [e["id"] for e in collect.without_repeats(waves)] == ["A-0"]
    assert collect.without_repeats(waves, had=[waves[0]]) == []
    assert len(collect.without_repeats([entry(i, "NASA", "Earth Observation") for i in range(9)])) == 4
    assert len(collect.without_repeats([entry(i, creator="Busy Painter") for i in range(60)])) == collect.MAX_PER_CREATOR


def test_unsuitable_titles():
    for title in ("Title Page", "The Crucifixion", "Female Nude", "Sheet of Studies", "Portrait of a Man", "Ontwerp voor een ornament"):
        assert collect.UNSUITABLE.search(title), title
    for title in ("Still Life with Flowers", "Deadham Vale by Night", "Study of Clouds"):
        assert not collect.UNSUITABLE.search(title), title


def test_japanese_prints_are_prints_from_japan():
    def tags(creator, *collections):
        return collect.tidy({**entry(1, creator=creator), "collections": list(collections)})["collections"]
    assert tags("Utagawa Hiroshige", "prints", "japanese prints") == ["japanese prints", "prints"]
    assert tags("George Inness", "paintings", "japanese prints") == ["paintings"]


def test_pale_sheets_are_left_out_but_paintings_stay():
    pale = {**entry(1), "colors": ["light"]}
    assert collect.is_pale_sheet(pale)
    assert not collect.is_pale_sheet({**pale, "colors": ["light", "blue"]})
    assert not collect.is_pale_sheet({**pale, "collections": ["paintings"]})


def test_nasa_pictures_show_the_sky_or_earth():
    def titles(*names):
        items = [{"data": [{"nasa_id": f"N{i}", "title": t, "photographer": "NASA/JSC", "description": d}]} for i, (t, d) in enumerate(names)]
        def get(url, headers):
            if "/asset/" in url:
                return {"collection": {"items": [{"href": "https://images-assets.nasa.gov/image/x~orig.jpg"}]}}
            return {"collection": {"items": items}}
        return [e["title"] for e in collect.fetch_nasa({"queries": [{"q": "x", "collections": ["space"]}]}, get, 99)]
    assert titles(("Harvest Moon", ""), ("KSC-2009-1039", "Technicians"), ("Total Solar Eclipse", "Visitors watch the eclipse."),
                  ("Earth Observation taken by the Expedition 43 crew", "Clouds."), ("Apollo 14 Moon Tree", "")) == [
        "Harvest Moon", "Earth Observation taken by the Expedition 43 crew"]


def test_choose_fills_gaps_and_mixes_sources_and_themes():
    groups = {"a": [entry(i, "a", theme=t) for t in ("nature", "night", "animals") for i in range(100)],
              "b": [entry(i, "b") for i in range(200)], "c": [entry(i, "c") for i in range(10)]}
    got = collect.choose(groups, {"a": 1, "b": 1, "c": 1}, 250)
    assert len(got) == 250
    assert sum(e["source"] == "c" for e in got) == 10 and sum(e["source"] == "a" for e in got) == 120
    for i in range(0, 240, 12):
        week = got[i:i + 12]
        assert {"a", "b"} <= {e["source"] for e in week} and len({e["collections"][0] for e in week}) == 3


def test_collected_pictures_pass_the_publishing_check():
    assert all(build.validate(e) == [] for e in run()[0])
