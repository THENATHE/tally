"""Draws Tally's icon: a copper golem bringing a block to a chest with a sign.

Usage: python3 art/draw_icon.py

Needs Pillow. The picture is drawn on a 32 by 32 grid and written four times as large to
src/main/resources/assets/tally/icon.png.
"""
from pathlib import Path

from PIL import Image, ImageDraw

GRID = 32
SCALE = 4
TARGET = Path(__file__).resolve().parent.parent / "src/main/resources/assets/tally/icon.png"

FRAME = "#1d2b33"
WALL = ["#3f7f86", "#3a767e", "#356d76", "#30646e"]
FLOOR_LIGHT, FLOOR, FLOOR_DARK = "#8d99a0", "#74818a", "#5b6770"
COPPER_LIGHT, COPPER, COPPER_DARK, COPPER_DEEP = "#f6a878", "#dd7b4c", "#b4573a", "#7c3626"
EYE, GLINT = "#17343a", "#8ff0d0"
WOOD_LIGHT, WOOD, WOOD_DARK, WOOD_EDGE = "#c98d3f", "#a86c2a", "#7f4d1c", "#3f260f"
LATCH, LATCH_DARK = "#e4e8ea", "#8a949a"
SIGN, SIGN_DARK, INK = "#f1dca6", "#c9a765", "#0b7a24"
CARGO_LIGHT, CARGO, CARGO_DARK = "#ffe27a", "#f2bd2e", "#b57a12"

icon = Image.new("RGBA", (GRID, GRID))
draw = ImageDraw.Draw(icon)


def box(left, top, right, bottom, color):
    """Fills a rectangle, both corners included."""
    draw.rectangle((left, top, right, bottom), fill=color)


def background():
    box(0, 0, 31, 31, FRAME)
    for band, color in enumerate(WALL):
        box(1, 1 + band * 7, 30, 7 + band * 7, color)
    box(1, 27, 30, 30, FLOOR)
    box(1, 27, 30, 27, FLOOR_LIGHT)
    for x in (6, 14, 22, 29):
        box(x, 28, x, 30, FLOOR_DARK)
    for corner in ((0, 0), (31, 0), (0, 31), (31, 31)):
        icon.putpixel(corner, (0, 0, 0, 0))


def golem():
    # The rod on its head.
    box(5, 2, 8, 4, COPPER)
    box(5, 2, 7, 2, COPPER_LIGHT)
    box(6, 5, 7, 7, COPPER_DARK)
    # Head, looking at the chest.
    box(2, 8, 12, 15, COPPER)
    box(2, 8, 12, 8, COPPER_LIGHT)
    box(2, 9, 2, 15, COPPER_DARK)
    box(2, 15, 12, 15, COPPER_DARK)
    box(5, 10, 6, 12, EYE)
    box(10, 10, 11, 12, EYE)
    box(6, 10, 6, 10, GLINT)
    box(11, 10, 11, 10, GLINT)
    box(8, 12, 9, 14, COPPER_LIGHT)
    # Body and legs.
    box(4, 16, 10, 22, COPPER_DARK)
    box(5, 16, 10, 21, COPPER)
    box(4, 23, 6, 26, COPPER_DEEP)
    box(8, 23, 10, 26, COPPER_DARK)


def cargo():
    box(12, 15, 17, 20, CARGO)
    box(12, 15, 17, 15, CARGO_LIGHT)
    box(12, 16, 12, 19, CARGO_LIGHT)
    box(17, 16, 17, 20, CARGO_DARK)
    box(12, 20, 17, 20, CARGO_DARK)
    # The arm that holds it, over the body.
    box(7, 18, 11, 19, COPPER_LIGHT)
    box(7, 20, 15, 21, COPPER_DARK)
    box(12, 21, 15, 21, COPPER_DEEP)


def chest():
    box(19, 13, 29, 26, WOOD_EDGE)
    box(20, 14, 28, 17, WOOD)
    box(20, 14, 28, 14, WOOD_LIGHT)
    box(20, 19, 28, 25, WOOD)
    box(20, 25, 28, 25, WOOD_DARK)
    box(24, 16, 24, 18, LATCH)
    box(24, 18, 24, 18, LATCH_DARK)
    # The sign, with lines in the green of a working rule.
    box(21, 20, 27, 24, SIGN)
    box(21, 24, 27, 24, SIGN_DARK)
    box(22, 21, 26, 21, INK)
    box(22, 23, 24, 23, INK)


background()
golem()
cargo()
chest()
TARGET.parent.mkdir(parents=True, exist_ok=True)
icon.resize((GRID * SCALE, GRID * SCALE), Image.Resampling.NEAREST).save(TARGET, optimize=True)
