"""Offline tests for catalog/moods.py and the choices in moods.json. Run: python -m pytest catalog/tests -q"""
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import build  # noqa: E402
import moods  # noqa: E402


def test_the_pool_holds_exactly_the_approved_choices():
    """Fails when moods.json was changed without `python catalog/moods.py apply`."""
    pool = build.read_pool(build.POOL)
    assert {e["id"]: e["moods"] for e in pool.items if "moods" in e} == moods.read_choices()


def test_every_mood_has_enough_pictures_from_day_one():
    pool = build.read_pool(build.POOL)
    for mood in moods.MOODS:
        assert sum(mood in e.get("moods", ()) for e in pool.items[:pool.launch]) >= 30, mood


def test_applying_adds_changes_and_removes_moods_but_moves_nothing():
    pool = build.Pool(2, [{"id": "a"}, {"id": "b", "moods": ["calm"]}, {"id": "c", "moods": ["dark"]}])
    moods.apply(pool, {"a": ["cozy", "dark"], "b": ["stormy"]})
    assert pool.items == [{"id": "a", "moods": ["dark", "cozy"]}, {"id": "b", "moods": ["stormy"]}, {"id": "c"}]


def test_a_mistake_in_the_choices_stops_everything():
    pool = build.Pool(1, [{"id": "a"}])
    for wrong in ({"gone": ["calm"]}, {"a": ["happy"]}):
        with pytest.raises(ValueError):
            moods.apply(pool, wrong)
    assert pool.items == [{"id": "a"}]
