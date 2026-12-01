"""Draws the app's own animated gifts and saves them as PNG pictures.

Run from the repository root:  python3 tools/gift_art.py [contact_sheet.png]
Needs Python Playwright with Chromium. The pictures go to app/src/main/res/drawable-nodpi.
"""
import math
import pathlib
import sys

from playwright.sync_api import sync_playwright

OUT = pathlib.Path("app/src/main/res/drawable-nodpi")
SIZE = 256


class Art:
    def __init__(self):
        self.defs = []
        self.body = []

    def grad(self, top, bottom, x2=0, y2=1):
        name = f"g{len(self.defs)}"
        self.defs.append(
            f'<linearGradient id="{name}" x1="0" y1="0" x2="{x2}" y2="{y2}">'
            f'<stop offset="0" stop-color="{top}"/><stop offset="1" stop-color="{bottom}"/></linearGradient>')
        return f"url(#{name})"

    def ball(self, light, dark):
        name = f"g{len(self.defs)}"
        self.defs.append(
            f'<radialGradient id="{name}" cx="0.35" cy="0.3" r="0.8">'
            f'<stop offset="0" stop-color="{light}"/><stop offset="1" stop-color="{dark}"/></radialGradient>')
        return f"url(#{name})"

    def add(self, markup):
        self.body.append(markup)

    def path(self, d, fill="none", stroke="none", width=0, extra=""):
        self.add(f'<path d="{d}" fill="{fill}" stroke="{stroke}" stroke-width="{width}" '
                 f'stroke-linejoin="round" stroke-linecap="round" {extra}/>')

    def circle(self, x, y, r, fill, stroke="none", width=0, extra=""):
        self.add(f'<circle cx="{x}" cy="{y}" r="{r}" fill="{fill}" stroke="{stroke}" '
                 f'stroke-width="{width}" {extra}/>')

    def oval(self, x, y, rx, ry, fill, turn=0, stroke="none", width=0, extra=""):
        self.add(f'<ellipse cx="{x}" cy="{y}" rx="{rx}" ry="{ry}" fill="{fill}" stroke="{stroke}" '
                 f'stroke-width="{width}" transform="rotate({turn} {x} {y})" {extra}/>')

    def box(self, x, y, w, h, fill, round_=6, stroke="none", width=0, extra=""):
        self.add(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{round_}" fill="{fill}" '
                 f'stroke="{stroke}" stroke-width="{width}" {extra}/>')

    def shine(self, x, y, rx, ry, turn=-35, strength=0.55):
        self.oval(x, y, rx, ry, "#fff", turn, extra=f'opacity="{strength}"')

    def heart(self, x, y, s, fill, stroke="none", width=0, turn=0):
        d = (f"M {x} {y + s * .9} C {x - s * 1.5} {y - s * .1}, {x - s * .75} {y - s * 1.15}, {x} {y - s * .4} "
             f"C {x + s * .75} {y - s * 1.15}, {x + s * 1.5} {y - s * .1}, {x} {y + s * .9} Z")
        self.path(d, fill, stroke, width, f'transform="rotate({turn} {x} {y})"')

    def star(self, x, y, r, fill, points=5, inner=0.46, stroke="none", width=0, turn=0):
        corners = []
        for i in range(points * 2):
            a = math.radians(turn - 90) + i * math.pi / points
            radius = r if i % 2 == 0 else r * inner
            corners.append(f"{x + radius * math.cos(a):.1f},{y + radius * math.sin(a):.1f}")
        self.path("M " + " L ".join(corners) + " Z", fill, stroke, width)

    def eyes(self, x1, x2, y, r=5):
        for x in (x1, x2):
            self.circle(x, y, r, "#2b1a2f")
            self.circle(x - r * .3, y - r * .35, r * .36, "#fff")

    def svg(self):
        # A soft light edge keeps every gift easy to see on the dark pages
        return (
            f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200" width="{SIZE}" height="{SIZE}">'
            '<defs><filter id="edge" x="-20%" y="-20%" width="140%" height="140%">'
            '<feMorphology in="SourceAlpha" operator="dilate" radius="1.6" result="grow"/>'
            '<feGaussianBlur in="grow" stdDeviation="3" result="soft"/>'
            '<feFlood flood-color="#fff4d8" flood-opacity="0.75"/>'
            '<feComposite in2="soft" operator="in" result="light"/>'
            '<feMerge><feMergeNode in="light"/><feMergeNode in="SourceGraphic"/></feMerge></filter>'
            + "".join(self.defs) + '</defs><g filter="url(#edge)">' + "".join(self.body) + "</g></svg>")


def leaf(a, x, y, rx, ry, turn):
    a.oval(x, y, rx, ry, a.grad("#7be08a", "#1f8a4c"), turn)
    a.path(f"M {x - rx * .75} {y} L {x + rx * .75} {y}", stroke="#d8ffe0", width=1.5,
           extra=f'transform="rotate({turn} {x} {y})" opacity="0.7"')


def midnight_rose(a):
    a.path("M 100 95 C 108 125, 92 150, 98 185", stroke="#1f7a46", width=7)
    leaf(a, 72, 143, 28, 12, 28)
    leaf(a, 126, 125, 28, 12, -32)
    outer = a.grad("#7d8cff", "#2a1f8f")
    for turn in (0, 72, 144, 216, 288):
        x = 100 + 27 * math.cos(math.radians(turn - 90))
        y = 66 + 25 * math.sin(math.radians(turn - 90))
        a.oval(round(x, 1), round(y, 1), 30, 25, outer, turn, "#b9c2ff", 1.5)
    a.circle(100, 66, 31, a.ball("#a9a0ff", "#38249c"))
    a.path("M 77 62 C 82 90, 120 92, 124 62 C 118 76, 86 78, 77 62 Z", a.grad("#8f7bf0", "#3b249e"))
    for d in ("M 82 56 C 90 36, 117 38, 120 58", "M 90 62 C 92 48, 112 48, 111 64 C 108 72, 96 72, 96 62",
              "M 101 58 C 106 58, 106 66, 101 65"):
        a.path(d, stroke="#d7ceff", width=3.5)
    a.star(150, 38, 11, "#fff2a8", 4, .3)
    a.star(45, 78, 8, "#fff2a8", 4, .3)


def sunrise_tulips(a):
    for d in ("M 62 80 C 74 120, 92 140, 100 182", "M 100 62 L 100 182", "M 140 80 C 128 120, 108 140, 100 182"):
        a.path(d, stroke="#23874c", width=7)
    leaf(a, 66, 140, 34, 11, 52)
    leaf(a, 136, 140, 34, 11, -52)
    for x, y, top, bottom in ((60, 66, "#ffe36e", "#ff8a1f"), (140, 66, "#ff9ac1", "#e0337a"),
                              (100, 48, "#ff9d7a", "#e8322f")):
        a.path(f"M {x - 24} {y - 22} C {x - 30} {y + 14}, {x - 14} {y + 26}, {x} {y + 26} "
               f"C {x + 14} {y + 26}, {x + 30} {y + 14}, {x + 24} {y - 22} L {x + 11} {y - 6} "
               f"L {x} {y - 30} L {x - 11} {y - 6} Z", a.grad(top, bottom), "#fff1d0", 1.5)
        a.shine(x - 13, y + 2, 4, 11, 12)
    bow = a.grad("#5ee6e0", "#14899c")
    a.path("M 100 148 C 70 124, 62 164, 100 152 C 138 164, 130 124, 100 148 Z", bow)
    a.path("M 96 154 L 80 182 L 94 176 Z M 104 154 L 120 182 L 106 176 Z", bow)
    a.circle(100, 150, 8, bow)


def sky_hearts(a):
    knot = (102, 168)
    for x, y in ((58, 78), (100, 52), (146, 82)):
        a.path(f"M {x} {y + 30} C {x - 6} {y + 70}, {knot[0] + 8} {knot[1] - 34}, {knot[0]} {knot[1]}",
               stroke="#d9d4ee", width=2)
    for x, y, s, light, dark, turn in ((58, 76, 31, "#8ff4e6", "#0f8f9a", -14),
                                       (146, 80, 31, "#d9a8ff", "#6b24c4", 14),
                                       (101, 55, 37, "#ff9fb0", "#d4143c", 0)):
        a.heart(x, y, s, a.ball(light, dark), turn=turn)
        a.shine(x - s * .5, y - s * .35, s * .16, s * .28, 40)
    a.path("M 102 168 l -16 18 M 102 168 l 6 22 M 102 168 l 18 14", stroke="#ffd35c", width=4)
    a.circle(102, 168, 6, "#ffd35c")


def sealed_wish(a):
    a.box(28, 68, 144, 100, a.grad("#fff6df", "#f2d29b"), 12, "#c99a55", 2)
    a.path("M 30 164 L 86 116 M 170 164 L 114 116", stroke="#c99a55", width=2)
    a.path("M 31 72 L 100 132 L 169 72 Z", a.grad("#ffeabf", "#e9bd76"), "#c99a55", 2)
    a.circle(100, 126, 24, a.ball("#ff8f8f", "#a80f2a"))
    a.heart(100, 126, 12, "#ffd9dd")
    a.heart(66, 46, 13, "#ff5c8a", turn=-18)
    a.heart(112, 30, 17, "#ff7aa8", turn=10)
    a.heart(150, 50, 10, "#ff4f7d", turn=22)


def cuddle_buddy(a):
    fur = a.ball("#e7ad72", "#8a4f25")
    cream = "#ffe2bd"
    for x in (56, 144):
        a.circle(x, 44, 22, fur)
        a.circle(x, 45, 11, cream)
    a.oval(100, 145, 50, 42, fur)
    a.oval(100, 150, 29, 28, cream)
    for x, turn in ((54, 35), (146, -35)):
        a.oval(x, 132, 17, 30, fur, turn)
    for x in (62, 138):
        a.circle(x, 174, 21, fur)
        a.circle(x, 176, 11, cream)
    a.circle(100, 76, 47, fur)
    a.oval(100, 93, 23, 18, cream)
    a.eyes(80, 120, 70, 7)
    a.oval(100, 85, 8, 6, "#43210f")
    a.path("M 100 90 L 100 97 M 90 98 Q 95 104 100 97 Q 105 104 110 98", stroke="#43210f", width=3)
    for x in (68, 132):
        a.oval(x, 90, 8, 5, "#ff8f9c", extra='opacity="0.7"')
    bow = a.grad("#7cc8ff", "#1c5fd0")
    a.path("M 100 120 L 72 106 L 74 136 Z M 100 120 L 128 106 L 126 136 Z", bow, "#d6ecff", 1.5)
    a.circle(100, 121, 8, bow, "#d6ecff", 1.5)


def cherry_swirl(a):
    a.path("M 52 118 L 148 118 L 134 182 L 66 182 Z", a.grad("#7fe3f5", "#2582b8"))
    for x in (68, 84, 100, 116, 132):
        a.path(f"M {x} 120 L {100 + (x - 100) * .76} 180", stroke="#e5fbff", width=4)
    cream = a.grad("#ffd7ea", "#f268a8")
    a.path("M 40 118 C 34 96, 66 90, 74 96 L 128 96 C 150 88, 172 104, 158 120 C 140 134, 60 134, 40 118 Z", cream)
    a.path("M 58 98 C 48 76, 80 68, 90 74 L 118 72 C 142 68, 156 90, 140 100 C 118 110, 78 110, 58 98 Z", cream)
    a.path("M 76 76 C 72 54, 98 50, 104 42 C 110 56, 134 62, 124 78 C 110 86, 88 86, 76 76 Z", cream)
    for x, y, c, t in ((64, 112, "#ffe45c", 30), (92, 118, "#5cd6ff", -40), (126, 114, "#a6ff7d", 20),
                       (80, 90, "#fff", -20), (118, 90, "#b88cff", 45), (102, 64, "#ffe45c", -30)):
        a.box(x, y, 12, 4, c, 2, extra=f'transform="rotate({t} {x} {y})"')
    a.path("M 102 28 C 108 10, 122 10, 128 14", stroke="#2f8f45", width=4)
    a.circle(101, 38, 17, a.ball("#ff8d8d", "#a8081f"))
    a.shine(94, 32, 4, 7)


def party_tower(a):
    a.oval(100, 174, 82, 13, a.grad("#f4f7ff", "#9aa6cc"))
    a.box(36, 116, 128, 56, a.grad("#ffb1c8", "#e0517f"), 12)
    a.path("M 36 128 C 36 108, 164 108, 164 128 L 164 134 q -9 18 -18 0 q -9 8 -18 0 q -9 22 -19 0 "
           "q -9 9 -18 0 q -9 19 -19 0 q -9 8 -18 0 q -9 16 -18 0 Z", "#fff5e8")
    a.box(58, 70, 84, 50, a.grad("#b99cff", "#6d49d6"), 12)
    a.path("M 58 82 C 58 62, 142 62, 142 82 L 142 86 q -10 18 -21 0 q -10 8 -21 0 q -10 20 -21 0 "
           "q -10 9 -21 0 Z", "#fff5e8")
    for x, c in ((74, "#4fd5ff"), (100, "#ffd23f"), (126, "#5fe38a")):
        a.box(x - 4, 40, 8, 32, c, 3)
        a.path(f"M {x} 18 C {x + 10} 30, {x + 6} 40, {x} 40 C {x - 6} 40, {x - 10} 30, {x} 18 Z",
               a.grad("#fff27a", "#ff6a1f"))
    for x in (54, 78, 100, 122, 146):
        a.circle(x, 152, 6, a.ball("#fff", "#ffd23f"))


def cozy_cocoa(a):
    mug = a.grad("#43d9c4", "#0d6f80")
    a.path("M 142 94 C 188 88, 186 152, 134 150", stroke=mug, width=15)
    a.path("M 46 80 L 154 80 L 146 160 C 142 190, 58 190, 54 160 Z", mug)
    a.oval(100, 80, 54, 15, "#d9fff7")
    a.oval(100, 82, 46, 11, a.grad("#9a5b33", "#5a2d14"))
    for x, y, t in ((80, 74, -16), (104, 79, 12), (124, 73, -5)):
        a.box(x - 10, y - 8, 20, 16, "#fff3f6", 6, "#f2b8c6", 1.5, f'transform="rotate({t} {x} {y})"')
    a.heart(100, 134, 22, "#ffe08a")
    a.shine(63, 118, 6, 28, 6, .4)
    for d in ("M 76 56 C 60 40, 92 32, 76 14", "M 124 56 C 108 40, 140 32, 124 14"):
        a.path(d, stroke="#fff", width=6, extra='opacity="0.85"')
    a.heart(100, 34, 13, "#ff8fb1")


def choco_treats(a):
    a.box(26, 50, 148, 128, a.grad("#c0356a", "#6f1038"), 18, "#ffd76a", 4)
    a.box(38, 62, 124, 104, "#3d0a20", 10)
    kinds = (("#8a4b2a", "#40200f"), ("#fff1d2", "#d9b77d"), ("#c9824f", "#7c4523"))
    for row, y in enumerate((89, 139)):
        for col, x in enumerate((64, 100, 136)):
            light, dark = kinds[(row + col) % 3]
            a.circle(x, y + 3, 19, "#220512")
            if (row + col) % 2 == 0:
                a.circle(x, y, 17, a.ball(light, dark))
                a.path(f"M {x - 11} {y - 3} q 5 -9 11 0 t 11 0", stroke="#ffe9c4", width=3)
            else:
                a.heart(x, y, 15, a.ball(light, dark))
                a.circle(x, y - 1, 4, "#ff5c7a")
    a.path("M 100 50 C 70 20, 56 60, 100 52 C 144 60, 130 20, 100 50 Z", a.grad("#ffe58a", "#d99a14"))
    a.circle(100, 50, 8, "#ffd23f")


def mango_pop(a):
    a.add('<g transform="rotate(18 100 100)">')
    a.box(90, 140, 20, 52, a.grad("#f7d9a4", "#c58b47"), 9)
    a.path("M 58 66 C 58 2, 142 2, 142 66 L 142 140 C 142 152, 134 154, 124 154 L 76 154 "
           "C 66 154, 58 152, 58 140 Z", a.grad("#ffe14f", "#ff6a2b"))
    a.path("M 58 66 C 58 2, 142 2, 142 66 L 142 80 q -9 4 -12 -4 q -3 34 -17 22 q -6 -8 -4 -18 "
           "q -9 12 -18 2 q -2 26 -16 18 q -7 -6 -4 -18 q -6 4 -13 -2 Z", a.grad("#ff8fb8", "#e8387c"))
    for x, y in ((76, 42), (106, 28), (122, 56), (94, 58)):
        a.circle(x, y, 4, "#fff6a8")
    a.eyes(84, 116, 112, 6)
    a.path("M 90 124 Q 100 136 110 124", stroke="#7a2410", width=4)
    a.shine(71, 105, 5, 30, 0, .5)
    a.add("</g>")


def sapphire_tiara(a):
    silver = a.grad("#ffffff", "#8d9ec9")
    a.path("M 18 132 C 28 96, 36 92, 44 112 C 52 74, 66 68, 72 100 C 82 46, 94 26, 100 26 "
           "C 106 26, 118 46, 128 100 C 134 68, 148 74, 156 112 C 164 92, 172 96, 182 132 "
           "C 138 158, 62 158, 18 132 Z", silver, "#5f6f9e", 2.5)
    a.path("M 18 132 C 62 172, 138 172, 182 132 L 180 150 C 138 188, 62 188, 20 150 Z", silver, "#5f6f9e", 2.5)
    gem = a.ball("#9fe2ff", "#0f34b8")
    a.path("M 100 54 L 117 82 L 100 118 L 83 82 Z", gem, "#fff", 2)
    a.path("M 83 82 L 117 82 M 100 54 L 93 82 L 100 118", stroke="#d9f4ff", width=1.5)
    for x, y, r in ((55, 118, 11), (145, 118, 11), (30, 135, 6), (170, 135, 6)):
        a.circle(x, y, r, gem, "#fff", 2)
    for x, y in ((44, 108), (72, 93), (100, 24), (128, 93), (156, 108)):
        a.circle(x, y, 6, a.ball("#fff", "#c3b4ff"))
    for x, y in ((52, 164), (76, 172), (100, 175), (124, 172), (148, 164)):
        a.circle(x, y, 5, gem, "#fff", 1.5)


def frost_crystal(a):
    a.path("M 56 44 L 144 44 L 184 88 L 100 184 L 16 88 Z", a.grad("#d4fbff", "#1c8fd6"), "#effdff", 3)
    a.path("M 56 44 L 78 88 L 16 88 Z", "#fff", extra='opacity="0.45"')
    a.path("M 56 44 L 100 44 L 78 88 Z", "#59d3f2", extra='opacity="0.8"')
    a.path("M 100 44 L 122 88 L 78 88 Z", "#fff", extra='opacity="0.75"')
    a.path("M 144 44 L 184 88 L 122 88 Z", "#2f9fe0", extra='opacity="0.75"')
    a.path("M 16 88 L 78 88 L 100 184 Z", "#8be6f7", extra='opacity="0.65"')
    a.path("M 78 88 L 122 88 L 100 184 Z", "#e6fdff", extra='opacity="0.55"')
    a.path("M 122 88 L 184 88 L 100 184 Z", "#166fbd", extra='opacity="0.7"')
    a.path("M 16 88 L 184 88 M 56 44 L 78 88 L 100 184 L 122 88 L 144 44 M 78 88 L 100 44 L 122 88",
           stroke="#fff", width=1.8, extra='opacity="0.8"')
    a.star(58, 62, 16, "#fff", 4, .22)
    a.star(142, 118, 10, "#fff", 4, .22)


def treasure_chest(a):
    wood = a.grad("#b56a2f", "#63300f")
    gold = a.grad("#ffe88a", "#cf8c10")
    a.path("M 34 90 C 34 22, 166 22, 166 90 Z", wood, "#ffd35c", 5)
    a.path("M 48 90 C 48 44, 152 44, 152 90 Z", "#35170a")
    for x, y in ((56, 90), (74, 80), (92, 90), (110, 78), (128, 90), (146, 84), (66, 98), (100, 98), (134, 98)):
        a.circle(x, y, 15, gold, "#a86c06", 2)
        a.circle(x, y, 7, "none", "#fff3b8", 2)
    for x, y, light, dark in ((84, 72, "#ff9aa8", "#c30c32"), (122, 68, "#9dffc4", "#08925a"),
                              (104, 58, "#a9d4ff", "#1b49c9")):
        a.path(f"M {x} {y - 13} L {x + 13} {y} L {x} {y + 14} L {x - 13} {y} Z", a.ball(light, dark), "#fff", 1.5)
    a.box(28, 100, 144, 74, wood, 10, "#ffd35c", 5)
    for x in (52, 148):
        a.box(x - 7, 100, 14, 74, gold, 2)
    a.box(84, 108, 32, 34, gold, 8, "#8a5604", 2)
    a.circle(100, 121, 5, "#4a2606")
    a.box(98, 123, 4, 11, "#4a2606", 2)


def golden_cup(a):
    gold = a.grad("#fff09a", "#d08b0c", 1, 1)
    for d in ("M 54 50 C 8 44, 18 112, 76 112", "M 146 50 C 192 44, 182 112, 124 112"):
        a.path(d, stroke=gold, width=12)
    a.path("M 48 30 L 152 30 C 152 98, 128 128, 100 128 C 72 128, 48 98, 48 30 Z", gold, "#fff6c2", 2)
    a.box(88, 124, 24, 32, gold, 4)
    a.box(66, 150, 68, 16, gold, 7)
    a.box(52, 162, 96, 24, a.grad("#7b4dd8", "#3a1d7c"), 7, "#ffd35c", 3)
    a.box(40, 24, 120, 14, gold, 7)
    a.star(100, 74, 28, "#fff", stroke="#e0a31c", width=3)
    a.shine(64, 62, 5, 24, -8)


def wishing_star(a):
    for d, c in (("M 18 178 Q 50 138 84 120", "#ff8fd0"), ("M 40 188 Q 76 158 106 134", "#7fe6ff"),
                 ("M 14 148 Q 42 118 76 102", "#c9a4ff")):
        a.path(d, stroke=c, width=11, extra='opacity="0.9"')
    a.star(120, 84, 74, a.ball("#fff7a8", "#ffa514"), inner=.55, stroke="#fff1b0", width=6, turn=8)
    a.eyes(104, 136, 82, 8)
    a.path("M 105 102 Q 121 120 137 102", stroke="#8a3d08", width=5)
    for x in (91, 150):
        a.oval(x, 100, 9, 6, "#ff7f6e", extra='opacity="0.75"')
    a.star(38, 54, 13, "#fff", 4, .25)
    a.star(176, 160, 11, "#fff", 4, .25)


def moonlight_nap(a):
    a.path("M 124 22 C 46 22, 16 92, 42 138 C 68 188, 144 196, 178 142 C 130 160, 84 134, 84 92 "
           "C 84 62, 96 38, 124 22 Z", a.grad("#fff6b0", "#f2a93b", 1, 1), "#fff9d0", 2.5)
    a.path("M 48 98 q 9 9 18 0", stroke="#7a4a10", width=4.5)
    a.path("M 62 128 q 8 8 17 1", stroke="#7a4a10", width=3.5)
    a.oval(55, 118, 9, 6, "#ff8c78", extra='opacity="0.7"')
    a.path("M 84 36 C 112 2, 164 14, 168 62 L 154 66 C 140 44, 116 36, 96 44 Z", a.grad("#8f7bff", "#3c2aa8"))
    a.circle(163, 70, 11, "#fff")
    a.path("M 78 42 C 94 30, 112 30, 126 24", stroke="#fff", width=9)
    a.star(150, 108, 15, "#ffe66b")
    a.star(176, 88, 8, "#fff", 4, .3)
    a.star(122, 76, 7, "#fff", 4, .3)


def aurora_butterfly(a):
    upper = a.grad("#4ff0d0", "#7a3ee8", 1, 1)
    lower = a.grad("#ff8fcb", "#6c3fe0")
    for flip in ("", 'transform="translate(200 0) scale(-1 1)"'):
        a.add(f"<g {flip}>")
        a.path("M 96 92 C 70 22, 8 18, 14 66 C 18 108, 62 112, 96 104 Z", upper, "#27104f", 5)
        a.path("M 96 108 C 52 104, 22 130, 40 160 C 58 190, 92 160, 98 120 Z", lower, "#27104f", 5)
        a.circle(42, 60, 13, "#eafffb")
        a.circle(42, 60, 6, "#ff5fa8")
        a.circle(60, 144, 10, "#fff0a8")
        for x, y in ((24, 84), (64, 40), (46, 98), (46, 166), (76, 158)):
            a.circle(x, y, 3.5, "#fff")
        a.add("</g>")
    a.oval(100, 112, 8, 46, a.grad("#4a2c77", "#1c0b38"))
    a.circle(100, 62, 12, "#2f1757")
    a.eyes(95, 105, 61, 3.5)
    a.path("M 95 52 C 86 32, 76 28, 70 32 M 105 52 C 114 32, 124 28, 130 32", stroke="#e9d9ff", width=3)
    a.circle(70, 32, 4.5, "#ffd35c")
    a.circle(130, 32, 4.5, "#ffd35c")


def lucky_clover(a):
    a.path("M 102 106 C 100 142, 118 164, 140 178", stroke="#14783a", width=10)
    green = a.grad("#a6f56b", "#118a45")
    for turn in (-45, 45, 135, 225):
        a.add(f'<g transform="rotate({turn} 100 96)">')
        a.heart(100, 53, 39, green, "#e6ffc9", 2.5)
        a.path("M 100 92 L 100 38", stroke="#d9ffb8", width=2.5, extra='opacity="0.8"')
        a.add("</g>")
    a.circle(100, 96, 12, a.ball("#fff6b0", "#d99a10"))
    a.star(162, 36, 14, "#ffe66b", 4, .26)
    a.star(36, 158, 10, "#ffe66b", 4, .26)


def wish_lamp(a):
    smoke = a.grad("#ffb6f2", "#8052f0")
    a.path("M 38 100 C 4 76, 52 70, 40 48 C 30 28, 64 10, 92 24 C 70 28, 66 40, 78 50 C 94 66, 54 78, 58 96 Z",
           smoke, extra='opacity="0.92"')
    a.star(104, 36, 12, "#fff3a8", 4, .28)
    a.star(70, 68, 7, "#fff", 4, .28)
    gold = a.grad("#ffef9c", "#c47d08")
    a.path("M 156 114 C 198 88, 202 148, 144 146", stroke=gold, width=11)
    a.path("M 20 94 C 48 108, 58 112, 74 112 C 96 98, 146 98, 164 120 C 170 158, 130 164, 108 164 "
           "C 74 164, 60 146, 52 132 C 40 116, 26 108, 20 94 Z", gold, "#fff3b8", 2)
    a.path("M 78 112 C 88 84, 132 84, 142 108 Z", gold, "#fff3b8", 2)
    a.circle(110, 82, 10, a.ball("#ff9ab5", "#c4104a"))
    a.path("M 90 162 L 130 162 L 142 182 L 78 182 Z", gold, "#fff3b8", 2)
    a.circle(110, 134, 12, a.ball("#9fe2ff", "#1747c4"), "#fff", 2)
    a.shine(84, 122, 16, 5, -18)


def glow_lantern(a):
    a.circle(100, 100, 82, "#ffb43c", extra='opacity="0.22"')
    gold = a.grad("#ffea8f", "#c98a10")
    a.path("M 100 8 L 100 34", stroke="#ffd35c", width=4)
    a.oval(100, 94, 64, 56, a.ball("#ffd27a", "#d0141e"))
    for rx in (44, 22):
        a.oval(100, 94, rx, 56, "none", 0, "#ffcf70", 2.5)
    a.path("M 100 38 L 100 150", stroke="#ffcf70", width=2.5)
    a.box(70, 30, 60, 16, gold, 6)
    a.box(70, 142, 60, 16, gold, 6)
    a.heart(100, 94, 20, "#fff0b0", "#e08b10", 2.5)
    a.circle(100, 164, 7, "#ffd35c")
    for x in (88, 94, 100, 106, 112):
        a.path(f"M 100 168 Q {x} 178 {100 + (x - 100) * 1.7} 194", stroke="#ff4f4f", width=3.5)


def dream_rocket(a):
    a.add('<g transform="rotate(35 100 100)">')
    a.path("M 80 148 C 74 172, 94 180, 100 196 C 106 180, 126 172, 120 148 Z", a.grad("#fff48a", "#ff5a14"))
    a.path("M 90 150 C 88 164, 98 170, 100 178 C 102 170, 112 164, 110 150 Z", "#fffbe0")
    fin = a.grad("#ff7a7a", "#b80f35")
    a.path("M 72 98 C 42 112, 40 142, 46 162 L 76 140 Z M 128 98 C 158 112, 160 142, 154 162 L 124 140 Z", fin)
    a.path("M 100 8 C 140 42, 146 100, 126 148 L 74 148 C 54 100, 60 42, 100 8 Z",
           a.grad("#ffffff", "#a8b8e4", 1, 0), "#6b7bb0", 2)
    a.path("M 100 8 C 114 20, 124 32, 129 46 L 71 46 C 76 32, 86 20, 100 8 Z", fin)
    a.circle(100, 80, 22, "#ffd35c")
    a.circle(100, 80, 16, a.ball("#c4f4ff", "#1565c0"))
    a.shine(93, 73, 4, 8, 40)
    a.heart(100, 122, 11, "#ff4f7d")
    a.box(96, 126, 8, 28, fin, 4)
    a.add("</g>")
    a.star(34, 44, 12, "#fff3a8", 4, .28)
    a.star(172, 130, 9, "#fff", 4, .28)


def rainbow_smile(a):
    for i, c in enumerate(("#ff4f5e", "#ff9a2e", "#ffe23f", "#4fd96a", "#35b6ff", "#9a63ff")):
        r = 82 - i * 11
        a.path(f"M {100 - r} 134 A {r} {r} 0 0 1 {100 + r} 134", stroke=c, width=11.5, extra='style="stroke-linecap:butt"')
    cloud = a.grad("#ffffff", "#bcd3ff")
    for x in (46, 154):
        a.add(f'<g fill="{cloud}">'
              f'<circle cx="{x - 18}" cy="142" r="19"/><circle cx="{x + 2}" cy="130" r="25"/>'
              f'<circle cx="{x + 22}" cy="144" r="17"/><rect x="{x - 34}" y="140" width="68" height="23" rx="11"/></g>')
        a.eyes(x - 10, x + 12, 142, 4.5)
        a.path(f"M {x - 5} 150 Q {x + 1} 158 {x + 8} 150", stroke="#2b1a2f", width=3)
        a.oval(x - 19, 151, 6, 4, "#ff8fb1")
        a.oval(x + 22, 151, 6, 4, "#ff8fb1")
    a.heart(100, 126, 13, "#ff5c8a")


def snow_globe(a):
    a.circle(100, 86, 70, a.ball("#e8fbff", "#3d7fd0"), "#eefcff", 4)
    a.path("M 38 118 C 62 100, 92 128, 118 112 C 138 100, 154 110, 164 114 C 140 168, 62 168, 38 118 Z", "#fff")
    a.box(95, 114, 10, 16, "#7a431c", 2)
    green = a.grad("#4fd98a", "#0d6b46")
    for top, half, height in ((38, 20, 30), (56, 28, 34), (76, 36, 40)):
        a.path(f"M 100 {top} L {100 + half} {top + height} L {100 - half} {top + height} Z", green, "#d4ffe6", 1.5)
    a.star(100, 36, 11, "#ffe14f")
    for x, y, c in ((92, 62, "#ff5c7a"), (112, 84, "#ffe14f"), (84, 100, "#7fe6ff"), (118, 108, "#ff5c7a")):
        a.circle(x, y, 4.5, c)
    for x, y in ((56, 60), (70, 38), (142, 62), (150, 90), (52, 94), (126, 40), (66, 80), (136, 28 + 12)):
        a.circle(x, y, 3.5, "#fff")
    a.shine(60, 52, 9, 24, 36, .65)
    a.path("M 50 142 L 150 142 L 166 184 L 34 184 Z", a.grad("#c66f35", "#6a3010"), "#ffd35c", 3)
    a.box(78, 156, 44, 16, a.grad("#ffea8f", "#c98a10"), 5)


def surprise_box(a):
    paper = a.grad("#b97bff", "#5a1fb4")
    ribbon = a.grad("#ffe98a", "#d99410")
    a.box(46, 106, 108, 78, paper, 8)
    a.box(90, 106, 20, 78, ribbon, 0)
    for x, y in ((62, 126), (76, 158), (130, 130), (140, 164)):
        a.star(x, y, 7, "#ffe9ff", 4, .3)
    for x, y, s, c in ((62, 76, 11, "#ff5c8a"), (142, 72, 13, "#ff8fb1"), (104, 90, 9, "#ff4f6d")):
        a.heart(x, y, s, c)
    a.star(44, 98, 12, "#ffe14f")
    a.star(163, 100, 10, "#6fe6ff")
    a.add('<g transform="rotate(-13 100 50)">')
    a.box(38, 42, 124, 26, a.grad("#cf9cff", "#7433d0"), 7)
    a.box(90, 42, 20, 26, ribbon, 0)
    a.path("M 100 42 C 58 -4, 38 44, 100 44 C 162 44, 142 -4, 100 42 Z", ribbon, "#fff4c0", 2)
    a.circle(100, 40, 9, ribbon, "#fff4c0", 2)
    a.add("</g>")


GIFTS = [
    midnight_rose, sunrise_tulips, sky_hearts, sealed_wish, cuddle_buddy, cherry_swirl,
    party_tower, cozy_cocoa, choco_treats, mango_pop, sapphire_tiara, frost_crystal,
    treasure_chest, golden_cup, wishing_star, moonlight_nap, aurora_butterfly, lucky_clover,
    wish_lamp, glow_lantern, dream_rocket, rainbow_smile, snow_globe, surprise_box,
]


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    pictures = {}
    with sync_playwright() as p:
        browser = p.chromium.launch()
        page = browser.new_page(viewport={"width": SIZE, "height": SIZE})
        for draw in GIFTS:
            art = Art()
            draw(art)
            svg = art.svg()
            pictures[draw.__name__] = svg
            page.set_content(f'<body style="margin:0">{svg}</body>')
            page.screenshot(path=str(OUT / f"gift_{draw.__name__}.png"), omit_background=True)
        if len(sys.argv) > 1:
            cells = "".join(
                f'<figure><img src="data:image/png;base64,{encoded(name)}"><figcaption>{name.replace("_", " ").title()}</figcaption></figure>'
                for name in pictures)
            page.set_viewport_size({"width": 1200, "height": 900})
            page.set_content(
                '<style>body{margin:0;background:#151520;color:#fff;font:15px sans-serif;display:grid;'
                'grid-template-columns:repeat(6,200px)}figure{margin:0;text-align:center;padding:6px 0}'
                'img{width:190px}</style>' + cells)
            page.screenshot(path=sys.argv[1], full_page=True)
        browser.close()


def encoded(name):
    import base64
    return base64.b64encode((OUT / f"gift_{name}.png").read_bytes()).decode()


if __name__ == "__main__":
    main()
