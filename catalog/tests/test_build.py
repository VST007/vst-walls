"""Offline tests for catalog/build.py, with simulated dates. Run: python -m pytest catalog/tests -q"""
import datetime as dt
import json
import sys
import urllib.error
from collections import Counter
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import build  # noqa: E402

START = dt.date(2027, 1, 4)


def entry(i, **kw):
    return {"id": f"p{i}", "source": "The Met", "license": "CC0-1.0", "image": "https://x/i", "thumb": "https://x/t",
            "sourceUrl": "https://x", "fit": "crop", "collections": [], "colors": [], **kw}


def pool(launch=20, reserve=60):
    return build.Pool(launch, [entry(i) for i in range(launch + reserve)])


def ids(today, p=None, start=START, blocked=()):
    return [e["id"] for e in build.build(p or pool(), today, start, blocked)[0]["items"]]


def day(n):
    return START + dt.timedelta(n)


def test_no_start_date_means_only_the_launch_set():
    assert len(ids(day(500), start=None)) == 20


def test_twelve_new_pictures_every_seven_days():
    counts = {n: len(ids(day(n))) - 20 for n in (-30, -1, 0, 6, 7, 13, 14, 27, 28, 34, 35, 400)}
    assert counts == {-30: 0, -1: 0, 0: 12, 6: 12, 7: 24, 13: 24, 14: 36, 27: 48, 28: 60, 34: 60, 35: 60, 400: 60}


def test_weekly_pictures_carry_their_release_date():
    items = build.build(pool(), day(8), START)[0]["items"]
    assert Counter(e.get("released") for e in items) == {None: 20, "2027-01-04": 12, "2027-01-11": 12}
    assert all("released" not in e for e in pool().items)


def test_a_whole_year_never_removes_or_moves_a_picture():
    p, before = pool(2000, 624), []
    for n in range(0, 52 * 7):
        now = [e["id"] for e in build.released(p, START, day(n))]
        assert now[:len(before)] == before
        before = now
    assert len(before) == 2624


def test_a_missed_month_catches_up():
    assert ids(day(30)) == [f"p{i}" for i in range(20 + 60)]


def test_a_blocked_picture_leaves_and_the_others_stay_in_their_week():
    with_, without = build.build(pool(), day(8), START)[0]["items"], build.build(pool(), day(8), START, {"p3", "p22"})[0]["items"]
    assert [e for e in with_ if e["id"] not in ("p3", "p22")] == without
    assert build.lost_or_moved([e["id"] for e in with_], [e["id"] for e in without], {"p3", "p22"}) is None


def test_the_safety_check_stops_lost_and_moved_pictures():
    live = ids(day(8))
    assert build.lost_or_moved([], live) is None
    assert build.lost_or_moved(live, ids(day(15))) is None
    assert "disappear" in build.lost_or_moved(live, ids(day(8), start=None))                       # the start date was deleted
    assert "disappear" in build.lost_or_moved(live, ids(day(8), start=START + dt.timedelta(30)))   # or changed
    assert "move" in build.lost_or_moved(live, [live[1], live[0], *live[2:]])


def test_the_first_publish_has_no_live_catalog_but_an_outage_stops_the_run(monkeypatch):
    def answer(code):
        def fake(req, timeout):
            raise urllib.error.HTTPError(req.full_url, code, "", {}, None)
        return fake
    monkeypatch.setattr(build.urllib.request, "urlopen", answer(404))
    assert build.live_ids("https://example.org/catalog.json") == []
    monkeypatch.setattr(build.urllib.request, "urlopen", answer(503))
    with pytest.raises(urllib.error.HTTPError):
        build.live_ids("https://example.org/catalog.json")


def test_daily_is_30_days_stable_and_prefers_crop_images():
    p = build.Pool(6, [entry(i, fit="blur" if i % 2 else "crop") for i in range(6)])
    _, daily = build.build(p, START)
    assert len(daily["days"]) == 30 and daily["days"][0]["date"] == "2027-01-04"
    assert {d["id"] for d in daily["days"]} <= {"p0", "p2", "p4"}
    assert build.build(p, START)[1] == daily


def test_daily_pick_known_value():
    # Same value is asserted in the Android unit test DailyPickTest.kt
    assert build.daily_pick(dt.date(2026, 12, 15), ["a", "b", "c"]) == "a"


def test_blocklist(tmp_path):
    f = tmp_path / "blocklist.txt"
    f.write_text("# reported\n\nmet-1  # issue 12\ncma-20\n")
    assert build.read_blocklist(f) == {"met-1", "cma-20"}
    assert build.read_blocklist(tmp_path / "missing.txt") == set()


def test_command_line(tmp_path, capsys):
    f = tmp_path / "pool.json"
    build.write_pool(f, pool())
    assert build.read_pool(f) == pool()
    common = ["--pool", str(f), "--out", str(tmp_path / "o")]
    assert build.main([*common, "--weekly-start", "2027-01-04", "--today", "2027-01-12"]) == 0
    assert json.loads((tmp_path / "o" / "catalog.json").read_text())["count"] == 44
    assert "3 weeks left" in capsys.readouterr().out
    assert build.main([*common, "--weekly-start", ""]) == 0         # the GitHub variable isn't set
    with pytest.raises(SystemExit):
        build.main([*common, "--weekly-start", "4 January"])
    build.write_pool(f, build.Pool(0, []))
    assert build.main([*common]) == 1


def test_an_unknown_license_stops_the_build():
    with pytest.raises(ValueError):
        build.build(build.Pool(1, [entry(1, license="CC-BY-4.0")]), START)


# ---------------------------------------------------------------- the real pool

@pytest.fixture(scope="module")
def real():
    if not build.POOL.exists():
        pytest.skip("not collected yet")
    return build.read_pool(build.POOL)


def test_every_picture_in_the_pool_is_allowed_and_complete(real):
    assert [e["id"] for e in real.items if build.validate(e)] == []
    assert max(Counter(e["id"] for e in real.items).values()) == 1
    by_license = {("NASA", "PD-NASA")} | {(s, "CC0-1.0") for s in (
        "The Met", "Art Institute of Chicago", "Cleveland Museum of Art", "National Gallery of Art", "Rijksmuseum")}
    by_license |= {("Rijksmuseum", "PDM-1.0")}
    assert {(e["source"], e["license"]) for e in real.items} <= by_license
    assert all(e["title"] and e["aspect"] > 0 for e in real.items)


def test_the_launch_shows_exactly_2000_pictures(real):
    """Without the blocklist, so blocking a reported picture later doesn't stop the nightly job."""
    start = dt.date(2026, 12, 21)
    assert "rijks-20020971" not in {e["id"] for e in real.items}  # blocked before the first publish, and replaced
    assert [build.build(real, start + dt.timedelta(n), start)[0]["count"] for n in (-1, 0)] == [2000, 2012]


def test_the_reserve_lasts_a_year_and_every_week_is_mixed(real):
    reserve = real.items[real.launch:]
    assert real.launch == build.LAUNCH and len(reserve) >= 52 * build.PER_WEEK - 1  # its last picture went into the launch set
    for i in range(0, len(reserve), build.PER_WEEK):
        week = reserve[i:i + build.PER_WEEK]
        assert len({e["source"] for e in week}) >= 4, i
        assert len({c for e in week for c in e["collections"]} - {"paintings", "prints"}) >= 4, i


# ---------------------------------------------------------------- the nature photos

def photo(i, **kw):
    return entry(i, license="PD-NPS", collections=["nature photos"], **kw)


def test_nature_photos_have_their_own_list_and_the_blocklist_works():
    nature = build.build_nature([photo(1), photo(2)], {"p1"})
    assert [e["id"] for e in nature["items"]] == ["p2"] and nature["count"] == 1
    assert set(nature["licenses"]) == {"PD-NPS"}
    with pytest.raises(ValueError):
        build.build_nature([entry(1)])                      # museum art doesn't belong there
    with pytest.raises(ValueError):
        build.build(build.Pool(1, [photo(1)]), START)       # and the photos never belong in catalog.json


def test_the_real_nature_photos(real, tmp_path):
    items = json.loads(build.NATURE.read_text(encoding="utf-8"))["items"]
    assert len(items) == 50 == len({e["id"] for e in items}) == len({e["sourceUrl"] for e in items})
    for e in items:
        assert e["source"] == "National Park Service" and e["license"] == "PD-NPS" and e["collections"] == ["nature photos"]
        assert e["creator"] in {"Neal Herbert", "Jim Peaco", "Jacob W. Frank", "Sean Tevebaugh"} and e["creator"] in e["credit"]
        assert e["sourceUrl"].startswith("https://npgallery.nps.gov/AssetDetail/") and "(" not in e["title"]
        assert all(e[k].startswith("https://vst007.github.io/vst-walls-photos/") for k in ("image", "thumb"))  # never the parks' server
        assert "released" not in e and e["aspect"] > 0 and min(e["width"], e["height"]) >= 2000
    # On a day with everything out, they are in nature.json and nowhere else.
    assert build.main(["--out", str(tmp_path), "--weekly-start", "2026-12-21", "--today", "2028-01-01"]) == 0
    out = {n: json.loads((tmp_path / f"{n}.json").read_text(encoding="utf-8")) for n in ("catalog", "daily", "nature")}
    ids = {e["id"] for e in out["nature"]["items"]}
    assert len(ids) == 50
    assert not ids & {e["id"] for e in out["catalog"]["items"]} and not ids & {d["id"] for d in out["daily"]["days"]}


def release(tag="v1.1.0", **asset):
    apk = {"name": "vst-walls.apk", "browser_download_url": "https://github.com/x.apk", "digest": "sha256:" + "a" * 64, **asset}
    return {"tag_name": tag, "html_url": "https://github.com/r", "body": "- **New:** yes\r\n", "assets": [apk, {"name": "x.apk.sha256"}]}


def publish(tmp_path, what, *more):
    (tmp_path / "release.json").write_text(json.dumps(what))
    out = tmp_path / "site"
    assert build.main(["--out", str(out), "--release", str(tmp_path / "release.json"), *more]) == 0
    return out, json.loads((out / "catalog.json").read_text()), json.loads((out / "daily.json").read_text())


def test_a_new_version_reaches_both_the_app_and_1_0_0(tmp_path):
    out, catalog, daily = publish(tmp_path, release())
    app = json.loads((out / "app.json").read_text())
    assert (app["versionCode"], app["versionName"], app["sha256"]) == (10100, "1.1.0", "a" * 64)
    assert app["notes"] == "- **New:** yes\n"
    card = catalog["items"][0]
    assert card["id"] == build.UPDATE_CARD and card["title"] == "Version 1.1.0 is here"
    assert set(card) >= {"id", "title", "source", "sourceUrl", "license", "credit", "image", "thumb"}
    assert all((out / card[k].rsplit("/", 1)[1]).exists() for k in ("image", "thumb"))
    # It must never become anybody's wallpaper by itself.
    assert card["fit"] == "blur" and card["id"] not in {d["id"] for d in daily["days"]}
    assert sum(e["id"] == build.UPDATE_CARD for e in catalog["items"]) == 1


def test_the_card_never_trips_the_safety_check(tmp_path):
    out, with_card, _ = publish(tmp_path, release())
    live = (out / "catalog.json").as_uri()
    assert build.UPDATE_CARD not in build.live_ids(live)
    _, without, _ = publish(tmp_path, release("v1.0.0"), "--live", live)
    assert without["items"] == with_card["items"][1:]


def test_an_odd_release_still_publishes_the_pictures(tmp_path, capsys):
    for odd in (release(digest=None), release("beta"), {"message": "Not Found"}):
        out, catalog, _ = publish(tmp_path, odd)
        assert not (out / "app.json").exists() and catalog["items"][0]["id"] != build.UPDATE_CARD
        assert "::warning::" in capsys.readouterr().out
