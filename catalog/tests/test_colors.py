"""Offline tests for catalog/colors.py, with images made in memory."""
import base64
import io
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import colors  # noqa: E402

Image = pytest.importorskip("PIL.Image")


def picture(*stripes, size=(120, 80)):
    """Vertical stripes of equal width."""
    img = Image.new("RGB", size)
    w = size[0] // len(stripes)
    for i, c in enumerate(stripes):
        img.paste(c, (i * w, 0, (i + 1) * w, size[1]))
    return img


def data(img, fmt="PNG"):
    buf = io.BytesIO()
    img.save(buf, fmt)
    return buf.getvalue()


@pytest.mark.parametrize("hex_color,expected", [
    # the swatches on the Explore screen must land in their own bucket
    ("#2F5D8A", "blue"), ("#4F7A4A", "green"), ("#D79A3D", "amber"),
    ("#A8453A", "red"), ("#15171C", "dark"), ("#E6DFCF", "light"),
])
def test_each_swatch_lands_in_its_own_bucket(hex_color, expected):
    assert colors.classify(picture(hex_color)) == [expected]


def test_mixed_picture_gets_several_colors_and_grey_gets_none():
    assert set(colors.classify(picture("#2F5D8A", "#A8453A"))) == {"blue", "red"}
    assert colors.classify(picture("#808080")) == []


def test_enrich_downloads_thumb_uses_inline_preview_and_survives_failures():
    inline = "data:image/gif;base64," + base64.b64encode(data(picture("#4F7A4A", size=(8, 5)), "GIF")).decode()
    entries = [
        {"id": "a", "thumb": "https://x/a", "width": 0, "height": 0},
        {"id": "b", "thumb": "https://x/never", "width": 1686, "height": 1124, "_preview": inline},
        {"id": "c", "thumb": "https://x/broken", "width": 0, "height": 0},
        {"id": "d", "thumb": "https://x/blank", "width": 0, "height": 0},
    ]

    def get_bytes(url):
        assert url != "https://x/never"
        if url.endswith("broken"):
            raise OSError("404")
        return data(picture("#FFFFFF") if url.endswith("blank") else picture("#2F5D8A", "#2F5D8A", "#15171C"))

    assert colors.enrich(entries, get_bytes, log=lambda *a: None) == {"c", "d"}
    assert (entries[0]["colors"], entries[0]["aspect"]) == (["blue"], 1.5)
    assert (entries[1]["colors"], entries[1]["aspect"]) == (["green"], 1.5)
    assert (entries[2]["colors"], entries[2]["aspect"]) == ([], 0)
    assert "_preview" not in entries[1]
