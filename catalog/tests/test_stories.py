"""Offline tests for catalog/stories.py. Run: python -m pytest catalog/tests -q"""
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import build  # noqa: E402
import stories  # noqa: E402

LONG = " It was painted outside, in one morning, while the fog was still hanging over the river and the boats."


def test_whole_sentences_without_html_and_never_more_than_three():
    text = f"<p>St. John visited J. M. W. Turner c. 1840 in <em>London</em>.</p>\n<p>He stayed &amp; worked.{LONG} A fourth one.</p>"
    assert stories.story(text, "cma") == (f"St. John visited J. M. W. Turner c. 1840 in London. He stayed & worked.{LONG}", True)
    assert stories.story(f"One of two.{LONG}", "cma") == (f"One of two.{LONG}", False)


def test_one_sentence_or_a_cut_off_one_is_no_story():
    assert stories.story(LONG, "cma") is None
    assert stories.story(LONG + " And then it", "cma") is None


def test_it_stops_before_captions_credits_and_gallery_talk():
    assert stories.story(f"Jan Both (1610 - 1652). River view, c. 1650. He went to Rome.{LONG}", "rijks")[0].startswith("He went")
    assert stories.story(f"He went to Rome.{LONG} The other one is on view next to it.", "rijks")[0].endswith("the boats.")
    nasa = stories.story(f"art002e004438 (April 3, 2026) - A view of the Moon.{LONG} Photo Credit: (NASA/Bill Ingalls)", "nasa")
    assert nasa == (f"A view of the Moon.{LONG}", True)


def test_a_story_is_added_once_and_names_its_license():
    items = [{"id": "aic-1"}, {"id": "met-2"}, {"id": "cma-3", "story": "Old. Text."}]
    raw = {"aic-1": f"One of two.{LONG}", "cma-3": f"New one.{LONG}"}
    assert stories.fill(items, raw) == 1
    assert items[0] == {"id": "aic-1", "story": f"One of two.{LONG}", "storyLicense": "CC-BY-4.0"}
    assert items[2]["story"] == "Old. Text."


def test_texts_are_asked_only_where_they_are_free():
    cma = {"data": {"share_license_status": "Copyrighted", "description": "Text."}}
    assert stories.cma_text("1", get=lambda *_: cma) == ""
    outside = {"collection": {"items": [{"data": [{"nasa_id": "x", "description": "Sky. Credit: ESA/Someone"}]}]}}
    assert stories.nasa_text("x", get=lambda *_: outside) == ""


def test_the_stories_in_the_pool():
    pool = build.read_pool(build.POOL)
    told = [e for e in pool.items if e.get("story")]
    assert sum(e.get("story") is not None for e in pool.items[:pool.launch]) > 700
    for e in told:
        assert e["storyLicense"] == stories.LICENSE[e["id"].split("-")[0]]  # so none from the Met or the National Gallery
        assert stories.LEAST <= len(e["story"]) <= stories.MOST and not re.search(r"<\w|&\w+;|https?:", e["story"])
    assert "CC-BY-4.0" not in build.LICENSES
    assert json.dumps(build.build(pool, build.dt.date(2027, 1, 1))[0]["licenses"]).count("creativecommons.org/licenses/by/4.0") == 1
