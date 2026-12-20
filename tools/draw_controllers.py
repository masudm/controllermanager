#!/usr/bin/env python3
"""
Draws PadPilot's controller illustrations. They are original vector drawings, proportioned by
eye from photos of the real controllers, without brand logos.

Usage (run from the repository root, no dependencies):
    python3 tools/draw_controllers.py

Each `draw_*` function below is one controller on an 800 x 500 canvas. From it this writes:
    art/controllers/<profile id>.svg                  for previewing or editing elsewhere
    app/src/main/res/drawable/controller_<id>.xml     what the app shows (VectorDrawable)
    .../ui/tester/ControllerDrawings.kt               where each button sits, for highlights
"""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SVG_DIR = ROOT / "art/controllers"
DRAWABLE_DIR = ROOT / "app/src/main/res/drawable"
KOTLIN_FILE = ROOT / "app/src/main/java/com/padpilot/ui/tester/ControllerDrawings.kt"

WIDTH, HEIGHT = 800, 500
CENTER = WIDTH / 2

GLYPH_WHITE = "#F4F6F9"
GLYPH_DARK = "#4A505A"
RIM_ON_DARK = "#7C8593"
RIM_ON_LIGHT = "#8F97A3"
BUTTON_BLACK = ("#3B4048", "#17191D")
BUTTON_WHITE = ("#FFFFFF", "#D3D8DF")
BUTTON_CLEAR = ("#F7F9FB", "#C6CCD5")

XBOX_GREEN, XBOX_RED, XBOX_BLUE, XBOX_YELLOW = "#6CC24A", "#F0524F", "#4C9BE8", "#F5C33B"
SHAPE_GREEN, SHAPE_RED, SHAPE_BLUE, SHAPE_PINK = "#4FD0AE", "#F0686C", "#86AEEA", "#DF97C9"

# Stroke outlines on a -1..1 box.
GLYPHS = {
    "A": "M-.6,.8 L0,-.8 L.6,.8 M-.36,.25 L.36,.25",
    "B": "M-.48,-.8 L-.48,.8 L.12,.8 C.72,.8 .72,-.05 .12,-.05 L-.48,-.05 M.06,-.05 C.58,-.05 .58,-.8 .06,-.8 L-.48,-.8",
    "X": "M-.55,-.8 L.55,.8 M.55,-.8 L-.55,.8",
    "Y": "M-.58,-.8 L0,.02 L.58,-.8 M0,.02 L0,.8",
    "cross": "M-.7,-.7 L.7,.7 M.7,-.7 L-.7,.7",
    "circle": "M-.8,0 C-.8,-1.07 .8,-1.07 .8,0 C.8,1.07 -.8,1.07 -.8,0 Z",
    "square": "M-.68,-.68 L.68,-.68 L.68,.68 L-.68,.68 Z",
    "triangle": "M0,-.85 L.82,.55 L-.82,.55 Z",
    "plus": "M-.8,0 L.8,0 M0,-.8 L0,.8",
    "minus": "M-.8,0 L.8,0",
    "M": "M-.6,.8 L-.6,-.8 L0,.2 L.6,-.8 L.6,.8",
    "menu": "M-.8,-.55 L.8,-.55 M-.8,0 L.8,0 M-.8,.55 L.8,.55",
    "view": "M-.8,-.75 L.3,-.75 L.3,.25 L-.8,.25 Z M-.3,.25 L-.3,.75 L.8,.75 L.8,-.25 L.3,-.25",
    "share": "M-.8,0 L-.8,.7 L.8,.7 L.8,0 M0,.3 L0,-.8 M-.4,-.4 L0,-.8 L.4,-.4",
    "house": "M-.8,0 L0,-.75 L.8,0 M-.5,-.1 L-.5,.75 L.5,.75 L.5,-.1",
    "left": "M.4,-.6 L-.5,0 L.4,.6 Z",
    "right": "M-.4,-.6 L.5,0 L-.4,.6 Z",
    "up": "M-.6,.4 L0,-.5 L.6,.4 Z",
    "down": "M-.6,-.4 L0,.5 L.6,-.4 Z",
}


def number(value):
    return f"{value:.1f}".rstrip("0").rstrip(".").replace("-0.0", "0")


def vertical(top, bottom, *stops):
    """Linear gradient from y=top to y=bottom with evenly spaced colours."""
    return ("linear", 0, top, 0, bottom, spread(stops))


def radial(x, y, radius, *stops):
    return ("radial", x, y, radius, spread(stops))


def spread(stops):
    return [(index / (len(stops) - 1), color) for index, color in enumerate(stops)]


def circle_path(x, y, radius, radius_y=None):
    radius_y = radius_y or radius
    return (f"M{number(x - radius)},{number(y)} a{number(radius)},{number(radius_y)} 0 1,0 {number(2 * radius)},0 "
            f"a{number(radius)},{number(radius_y)} 0 1,0 {number(-2 * radius)},0 Z")


def rounded_path(x, y, width, height, radius):
    radius = min(radius, width / 2, height / 2)
    r, inner_w, inner_h = number(radius), number(width - 2 * radius), number(height - 2 * radius)
    back_w, back_h = number(2 * radius - width), number(2 * radius - height)
    return (f"M{number(x + radius)},{number(y)} h{inner_w} a{r},{r} 0 0,1 {r},{r} v{inner_h} a{r},{r} 0 0,1 -{r},{r} "
            f"h{back_w} a{r},{r} 0 0,1 -{r},-{r} v{back_h} a{r},{r} 0 0,1 {r},-{r} Z")


def curve(points, closed=True):
    """Smooth path through points (Catmull-Rom). A third element marks a point as a sharp corner."""
    count = len(points)

    def tangent(index):
        if len(points[index]) > 2 or (not closed and index in (0, count - 1)):
            return 0, 0
        before, here, after = points[index - 1], points[index], points[(index + 1) % count]
        into = ((here[0] - before[0]) ** 2 + (here[1] - before[1]) ** 2) ** 0.5
        out = ((after[0] - here[0]) ** 2 + (after[1] - here[1]) ** 2) ** 0.5
        total = (into + out) or 1
        return (after[0] - before[0]) / total, (after[1] - before[1]) / total

    path = f"M{number(points[0][0])},{number(points[0][1])}"
    for index in range(count if closed else count - 1):
        start, end = points[index], points[(index + 1) % count]
        reach = ((end[0] - start[0]) ** 2 + (end[1] - start[1]) ** 2) ** 0.5 / 3
        start_tangent, end_tangent = tangent(index), tangent((index + 1) % count)
        path += (f" C{number(start[0] + start_tangent[0] * reach)},{number(start[1] + start_tangent[1] * reach)}"
                 f" {number(end[0] - end_tangent[0] * reach)},{number(end[1] - end_tangent[1] * reach)}"
                 f" {number(end[0])},{number(end[1])}")
    return path + (" Z" if closed else "")


def flip(points):
    return [(WIDTH - point[0], *point[1:]) for point in points]


def symmetric(left_half):
    """Closed outline from its left half, listed from the top centre down to the bottom centre."""
    inner = [point for point in left_half if point[0] != CENTER]
    return curve(left_half + flip(inner)[::-1])


class Drawing:
    def __init__(self, profile_id):
        self.profile_id = profile_id
        self.paths = []
        self.anchors = []

    # --- basics ---
    def path(self, data, fill=None, stroke=None, width=0, alpha=1):
        self.paths.append((data, fill, stroke, width, alpha))

    def both_sides(self, points, closed=True, **style):
        self.path(curve(points, closed), **style)
        self.path(curve(flip(points), closed), **style)

    def anchor(self, control, x, y, radius):
        self.anchors.append((control, x, y, radius))

    def glyph(self, name, x, y, size, color, width):
        def place(match):
            return f"{number(x + float(match[1]) * size)},{number(y + float(match[2]) * size)}"
        self.path(re.sub(r"(-?[\d.]+),(-?[\d.]+)", place, GLYPHS[name]), stroke=color, width=width)

    # --- controller parts ---
    def body(self, left_half, fill, rim):
        self.path(symmetric(left_half), fill=fill, stroke=rim, width=2.5)

    def shoulders(self, bumper, trigger, colors, rim, bumper_anchor, trigger_anchor):
        """Trigger and bumper that peek out behind the body; anchors are for the left side."""
        for points, control, at in ((trigger, "2", trigger_anchor), (bumper, "1", bumper_anchor)):
            top = min(point[1] for point in points)
            bottom = max(point[1] for point in points)
            self.both_sides(points, fill=vertical(top, bottom, *colors), stroke=rim, width=2)
            self.anchor("L" + control, *at, 30)
            self.anchor("R" + control, WIDTH - at[0], at[1], 30)

    def stick(self, control, x, y, radius, ring="#2B2F36", cap=("#565D68", "#22252A"), well="#101215"):
        self.path(circle_path(x, y, radius * 1.24), fill=well, stroke=ring, width=radius * 0.09)
        self.path(circle_path(x, y + radius * 0.1, radius), fill="#000000", alpha=0.45)
        self.path(circle_path(x, y, radius), fill=vertical(y - radius, y + radius, *cap), stroke="#0B0C0E", width=1.5)
        self.path(circle_path(x, y, radius * 0.72), fill=vertical(y - radius, y + radius, cap[1], cap[0]))
        self.path(circle_path(x, y, radius * 0.72), stroke="#FFFFFF", width=1.2, alpha=0.18)
        self.anchor(control, x, y, radius * 1.45)

    def cross_pad(self, x, y, reach, arm, colors=BUTTON_BLACK, rim="#0B0C0E", arrows=None):
        half = arm / 2
        outline = [(-half, -reach), (half, -reach), (half, -half), (reach, -half), (reach, half), (half, half),
                   (half, reach), (-half, reach), (-half, half), (-reach, half), (-reach, -half), (-half, -half)]
        data = "M" + " L".join(f"{number(x + dx)},{number(y + dy)}" for dx, dy in outline) + " Z"
        self.path(data, fill=vertical(y - reach, y + reach, *colors), stroke=rim, width=5)
        self.path(data, fill=vertical(y - reach, y + reach, *colors))
        self.path(circle_path(x, y, half * 0.72), fill="#000000", alpha=0.18)
        if arrows:
            self.arrows(x, y, reach * 0.74, half * 0.42, arrows)
        self.anchor("DPAD", x, y, reach * 1.3)

    def arrows(self, x, y, distance, size, color):
        for name, dx, dy in (("up", 0, -1), ("down", 0, 1), ("left", -1, 0), ("right", 1, 0)):
            self.glyph(name, x + dx * distance, y + dy * distance, size, color, 2)

    def petal_pad(self, x, y, reach, colors, rim, arrow):
        """PlayStation style d-pad: four separate home-plate shaped buttons."""
        half, tip = reach * 0.31, reach * 0.14
        petal = [(-half, -reach), (half, -reach), (half, -reach * 0.46), (0, -tip), (-half, -reach * 0.46)]
        turns = (lambda a, b: (a, b), lambda a, b: (-b, a), lambda a, b: (-a, -b), lambda a, b: (b, -a))
        for turn in turns:
            corners = [turn(*corner) for corner in petal]
            data = "M" + " L".join(f"{number(x + dx)},{number(y + dy)}" for dx, dy in corners) + " Z"
            self.path(data, fill=vertical(y - reach, y + reach, *colors), stroke=rim, width=4)
            self.path(data, fill=vertical(y - reach, y + reach, *colors))
        self.arrows(x, y, reach * 0.76, reach * 0.12, arrow)
        self.anchor("DPAD", x, y, reach * 1.3)

    def button(self, control, x, y, radius, glyph=None, color=GLYPH_WHITE, colors=BUTTON_BLACK, rim="#0B0C0E",
               glyph_size=0.46, glyph_width=3.2):
        self.path(circle_path(x, y, radius), fill=vertical(y - radius, y + radius, *colors), stroke=rim, width=1.8)
        if glyph:
            self.glyph(glyph, x, y, radius * glyph_size, color, glyph_width)
        if control:
            self.anchor(control, x, y, radius * 1.5)

    def face_buttons(self, x, y, spread_x, spread_y, radius, glyphs, glyph_colors, **style):
        """Glyphs and colours in the order bottom, right, left, top."""
        offsets = ((0, spread_y), (spread_x, 0), (-spread_x, 0), (0, -spread_y))
        for control, (dx, dy), glyph, color in zip("ABXY", offsets, glyphs, glyph_colors):
            self.button(control, x + dx, y + dy, radius, glyph, color, **style)

    def pill(self, control, x, y, width, height, colors=BUTTON_BLACK, rim="#0B0C0E"):
        self.path(rounded_path(x - width / 2, y - height / 2, width, height, min(width, height) / 2),
                  fill=vertical(y - height / 2, y + height / 2, *colors), stroke=rim, width=1.5)
        if control:
            self.anchor(control, x, y, max(width, height) * 0.5 + 10)

    def speaker(self, x, y, gap, rows, color):
        for row, columns in enumerate(rows):
            for column in range(columns):
                self.path(circle_path(x + (column - (columns - 1) / 2) * gap, y + row * gap * 0.85, gap * 0.22), fill=color)

    def pair_button(self, x, y):
        self.path(circle_path(x, y, 6), fill="#0E1013", stroke="#AEB6C1", width=2)
        self.anchor("PAIR", x, y, 20)

    # --- output ---
    def svg(self):
        definitions, shapes = [], []

        def paint(value, index):
            if not isinstance(value, tuple):
                return value or "none"
            name = f"g{index}"
            stops = "".join(f'<stop offset="{number_2(offset)}" stop-color="{color}"/>' for offset, color in value[-1])
            if value[0] == "linear":
                box = 'x1="{}" y1="{}" x2="{}" y2="{}"'.format(*map(number, value[1:5]))
                definitions.append(f'<linearGradient id="{name}" gradientUnits="userSpaceOnUse" {box}>{stops}</linearGradient>')
            else:
                box = 'cx="{}" cy="{}" r="{}"'.format(*map(number, value[1:4]))
                definitions.append(f'<radialGradient id="{name}" gradientUnits="userSpaceOnUse" {box}>{stops}</radialGradient>')
            return f"url(#{name})"

        for index, (data, fill, stroke, width, alpha) in enumerate(self.paths):
            line = f' stroke="{stroke}" stroke-width="{number(width)}"' if stroke else ""
            opacity = f' opacity="{alpha}"' if alpha != 1 else ""
            shapes.append(f'  <path d="{data}" fill="{paint(fill, index)}"{line}{opacity}/>')
        return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {WIDTH} {HEIGHT}" stroke-linecap="round" stroke-linejoin="round">\n'
                f'  <defs>{"".join(definitions)}</defs>\n' + "\n".join(shapes) + "\n</svg>\n")

    def vector_drawable(self):
        shapes = []
        for data, fill, stroke, width, alpha in self.paths:
            attributes = [f'android:pathData="{data}"']
            if isinstance(fill, str):
                attributes.append(f'android:fillColor="{fill}"')
                if alpha != 1:
                    attributes.append(f'android:fillAlpha="{alpha}"')
            if stroke:
                attributes += [f'android:strokeColor="{stroke}"', f'android:strokeWidth="{number(width)}"',
                               'android:strokeLineCap="round"', 'android:strokeLineJoin="round"']
                if alpha != 1:
                    attributes.append(f'android:strokeAlpha="{alpha}"')
            opening = "    <path " + " ".join(attributes)
            if isinstance(fill, tuple):
                shapes.append(opening + ">\n" + gradient_xml(fill) + "    </path>")
            else:
                shapes.append(opening + "/>")
        return ('<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by tools/draw_controllers.py. Edit that instead. -->\n'
                '<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"\n'
                f'    android:width="320dp" android:height="200dp" android:viewportWidth="{WIDTH}" android:viewportHeight="{HEIGHT}">\n'
                + "\n".join(shapes) + "\n</vector>\n")


def number_2(value):
    return f"{value:.2f}"


def gradient_xml(fill):
    names = ("startX", "startY", "endX", "endY") if fill[0] == "linear" else ("centerX", "centerY", "gradientRadius")
    box = " ".join(f'android:{name}="{number(value)}"' for name, value in zip(names, fill[1:]))
    items = "".join(f'<item android:offset="{number_2(offset)}" android:color="{color}"/>' for offset, color in fill[-1])
    return f'        <aapt:attr name="android:fillColor"><gradient android:type="{fill[0]}" {box}>{items}</gradient></aapt:attr>\n'


# ---------------------------------------------------------------- controllers

def draw_dualsense():
    d = Drawing("dualsense")
    white, rim = ("#FFFFFF", "#EEF1F5", "#C3CAD4"), RIM_ON_LIGHT
    d.shoulders([(158, 74), (180, 44), (226, 33), (262, 42), (262, 80)], [(168, 60), (186, 22), (226, 14), (252, 30), (254, 70)],
                ("#4A4F58", "#1D2025"), "#0E1013", (210, 45), (214, 26))
    d.body([(400, 46), (285, 46), (232, 46), (180, 54), (136, 88), (112, 160), (92, 270), (82, 365), (86, 425), (108, 462),
            (148, 484), (170, 480), (184, 462), (212, 402), (244, 342), (282, 314), (400, 310)], vertical(40, 484, *white), rim)
    # black middle section running down the inside of the grips
    d.path(symmetric([(400, 150), (306, 150), (282, 130), (272, 176), (256, 226), (218, 290), (186, 384), (152, 480), (170, 480), (184, 462),
                      (212, 402), (244, 342), (282, 314), (400, 310)]), fill=vertical(130, 480, "#3A3F47", "#1B1D21", "#101215"))
    touchpad = [(277, 46, 1), (523, 46, 1), (508, 138), (488, 158), (312, 158), (292, 138)]
    d.path(curve(touchpad), fill=vertical(46, 158, "#FFFFFF", "#E1E6EC"), stroke=rim, width=2)
    d.both_sides([(274, 52), (282, 100), (290, 138), (308, 160)], closed=False, stroke="#4C8DFF", width=4)
    d.anchor("TOUCHPAD", 400, 102, 68)
    d.petal_pad(206, 140, 44, BUTTON_CLEAR, "#AEB6C1", "#7B838F")
    d.face_buttons(594, 140, 43, 42, 19, ("cross", "circle", "square", "triangle"), ("#7B838F",) * 4,
                   colors=BUTTON_CLEAR, rim="#AEB6C1", glyph_width=2.8)
    d.pill("CAPTURE", 262, 80, 12, 28, BUTTON_CLEAR, "#98A0AB")
    d.pill("START", 538, 80, 12, 28, BUTTON_CLEAR, "#98A0AB")
    d.anchor("SELECT", 262, 80, 24)
    d.stick("L3", 314, 212, 36)
    d.stick("R3", 486, 212, 36)
    d.speaker(400, 178, 11, (6, 5), "#0A0B0D")
    d.button("HOME", 400, 222, 14, "house", "#8D96A3", glyph_width=2)
    d.pill(None, 400, 256, 26, 7, ("#8D96A3", "#6C7480"))
    return d


def draw_dualshock4():
    d = Drawing("dualshock4")
    d.shoulders([(150, 74), (164, 44), (208, 36), (248, 44), (254, 74)], [(164, 54), (176, 20), (208, 12), (238, 22), (244, 52)],
                ("#4C525C", "#1E2126"), "#101215", (206, 48), (206, 24))
    d.body([(400, 62), (284, 62), (252, 58), (206, 50), (162, 58), (138, 86), (112, 150), (82, 245), (60, 345), (50, 420), (64, 466),
            (98, 486), (138, 480), (166, 452), (190, 396), (212, 344), (236, 322), (290, 318), (400, 316)],
           vertical(50, 486, "#565C67", "#33373E", "#1D1F23"), RIM_ON_DARK)
    d.both_sides([(56, 372), (90, 400), (134, 404), (182, 392)], closed=False, stroke="#121417", width=2)
    d.path(rounded_path(284, 62, 232, 128, 12), fill=vertical(62, 190, "#24272C", "#15171A"), stroke="#0B0C0E", width=2)
    d.path(rounded_path(300, 68, 200, 5, 2), fill="#4C8DFF")
    d.anchor("TOUCHPAD", 400, 126, 70)
    for x in (184, 616):
        d.path(circle_path(x, 160, 70), fill=vertical(90, 230, "#3D424A", "#292C32"), stroke="#1A1C20", width=1.5)
    d.petal_pad(184, 160, 48, BUTTON_BLACK, "#0B0C0E", "#A5AEBB")
    d.face_buttons(616, 160, 46, 46, 20, ("cross", "circle", "square", "triangle"), (SHAPE_BLUE, SHAPE_RED, SHAPE_PINK, SHAPE_GREEN))
    d.pill("CAPTURE", 264, 96, 14, 32)
    d.pill("START", 536, 96, 14, 32)
    d.anchor("SELECT", 264, 96, 26)
    d.stick("L3", 290, 258, 42)
    d.stick("R3", 510, 258, 42)
    d.speaker(400, 212, 12, (5, 4, 5), "#0A0B0D")
    d.button("HOME", 400, 264, 15, "house", "#A5AEBB", glyph_width=2)
    return d


def draw_dualshock3():
    d = Drawing("dualshock3")
    d.shoulders([(126, 110), (138, 56), (160, 44), (218, 44), (240, 58), (252, 110)], [(148, 60), (158, 24), (188, 14), (218, 24), (230, 60)],
                ("#454A53", "#1B1D21"), RIM_ON_DARK, (188, 64), (188, 28))
    d.body([(400, 96), (262, 94), (226, 84), (188, 80), (138, 90), (96, 124), (76, 180), (68, 260), (56, 350), (50, 420), (64, 466),
            (100, 484), (142, 470), (170, 420), (200, 356), (228, 324), (300, 320), (400, 316)],
           vertical(80, 484, "#4B5059", "#292C31", "#15171A"), RIM_ON_DARK)
    for x in (188, 612):
        d.path(circle_path(x, 174, 90), fill=vertical(84, 264, "#41464E", "#24272C"), stroke="#14161A", width=1.5)
    d.petal_pad(188, 170, 54, ("#555B65", "#25282D"), "#0B0C0E", "#8D96A3")
    d.face_buttons(612, 170, 52, 50, 23, ("cross", "circle", "square", "triangle"), (SHAPE_BLUE, SHAPE_RED, SHAPE_PINK, SHAPE_GREEN),
                   colors=("#4A505A", "#24272C"))
    for x in (296, 504):
        d.path(circle_path(x, 278, 66), fill=vertical(212, 344, "#383D45", "#1D2024"), stroke="#5C636E", width=2)
    d.stick("L3", 296, 276, 46)
    d.stick("R3", 504, 276, 46)
    d.path(rounded_path(324, 164, 34, 18, 4), fill="#5C636E", stroke="#0B0C0E", width=1.5)
    d.glyph("right", 460, 173, 17, "#7C8593", 4)
    d.anchor("SELECT", 341, 173, 28)
    d.anchor("START", 460, 173, 28)
    d.button("HOME", 400, 212, 20, "house", GLYPH_WHITE, ("#6E7683", "#33373E"), glyph_width=2.4)
    for index in range(4):
        d.path(rounded_path(349 + index * 28, 108, 14, 5, 2), fill="#F0524F" if index == 0 else "#111316")
    return d


XBOX_OUTLINE = [(400, 56), (330, 54), (290, 48), (236, 48), (186, 66), (154, 106), (128, 180), (104, 280), (88, 376), (90, 440), (110, 474),
                (144, 480), (176, 456), (212, 408), (250, 376), (310, 366), (400, 366)]
XBOX_BUMPER = [(172, 96), (186, 56), (240, 36), (300, 36), (322, 64)]
XBOX_TRIGGER = [(184, 60), (200, 24), (232, 14), (262, 22), (270, 54)]


def draw_offset_pad(profile_id, body_colors, rim, face_colors, button_colors, button_rim, stick_ring, accent, disc=False):
    """Xbox shaped controller: left stick above the d-pad, home button at the top."""
    d = Drawing(profile_id)
    d.shoulders(XBOX_BUMPER, XBOX_TRIGGER, ("#4C525C", "#1C1E22"), "#0E1013", (242, 48), (226, 26))
    d.body(XBOX_OUTLINE, vertical(48, 480, *body_colors), rim)
    d.stick("L3", 226, 158, 40, ring=stick_ring)
    d.stick("R3", 494, 272, 40, ring=stick_ring)
    if disc:
        d.path(circle_path(310, 272, 54), fill=vertical(218, 326, "#14161A", "#33373E"), stroke="#0B0C0E", width=2)
        d.cross_pad(310, 272, 46, 32, ("#535A65", "#2A2D33"))
    else:
        d.cross_pad(310, 272, 46, 30)
    d.face_buttons(584, 158, 45, 44, 22, "ABXY", face_colors)
    d.button("SELECT", 352, 158, 13, "view", GLYPH_DARK if button_colors == BUTTON_WHITE else GLYPH_WHITE, button_colors, button_rim, glyph_width=1.8)
    d.button("START", 448, 158, 13, "menu", GLYPH_DARK if button_colors == BUTTON_WHITE else GLYPH_WHITE, button_colors, button_rim, glyph_width=1.8)
    d.path(circle_path(400, 96, 31), fill="#000000", alpha=0.2)
    d.button("HOME", 400, 96, 25, None, colors=accent, rim=button_rim)
    return d


def draw_xbox():
    d = draw_offset_pad("xbox", ("#59606B", "#363A42", "#1F2226"), RIM_ON_DARK, (XBOX_GREEN, XBOX_RED, XBOX_BLUE, XBOX_YELLOW),
                        BUTTON_BLACK, "#0B0C0E", "#3C424B", ("#FFFFFF", "#CBD3DD"), disc=True)
    d.glyph("cross", 400, 96, 17, "#6B7480", 4)
    d.path(rounded_path(384, 188, 32, 19, 9), fill=vertical(188, 207, *BUTTON_BLACK), stroke="#0B0C0E", width=1.5)
    d.glyph("share", 400, 197, 5.5, GLYPH_WHITE, 1.6)
    d.anchor("CAPTURE", 400, 197, 26)
    d.pair_button(334, 55)
    return d


GAMESIR_ORANGE = "#F05A1A"
GAMESIR_LIGHT_RING = "#F0412A"
GAMESIR_GREY = ("#E6E9ED", "#C3C9D1")
GAMESIR_RIM = "#9AA2AD"


def draw_gamesir():
    """Nova Lite 2: white shell, lit rings round the sticks, round d-pad disc, orange letters."""
    d = Drawing("gamesir")
    d.shoulders(XBOX_BUMPER, XBOX_TRIGGER, GAMESIR_GREY, GAMESIR_RIM, (242, 48), (226, 26))
    d.body(XBOX_OUTLINE, vertical(48, 480, "#FFFFFF", "#F1F3F6", "#CDD3DB"), RIM_ON_LIGHT)
    for x, y in ((228, 153), (494, 244)):
        d.path(circle_path(x, y, 50), fill="#F4F5F7", stroke=GAMESIR_LIGHT_RING, width=7)
    d.stick("L3", 228, 153, 38, ring=GAMESIR_LIGHT_RING, cap=("#D9DDE3", "#A9B0BA"), well="#F4F5F7")
    d.stick("R3", 494, 244, 38, ring=GAMESIR_LIGHT_RING, cap=("#D9DDE3", "#A9B0BA"), well="#F4F5F7")
    d.path(circle_path(317, 244, 55), fill=vertical(189, 299, *GAMESIR_GREY), stroke=GAMESIR_RIM, width=2)
    d.cross_pad(317, 244, 44, 30, ("#C9CED5", "#A3AAB4"), rim="#8F97A3")
    d.face_buttons(578, 155, 42, 42, 23, "ABXY", (GAMESIR_ORANGE,) * 4, colors=BUTTON_WHITE, rim="#AEB6C1")
    d.pill("SELECT", 340, 103, 18, 34, GAMESIR_GREY, GAMESIR_RIM)
    d.glyph("view", 340, 103, 5.5, GLYPH_DARK, 1.4)
    d.pill("START", 460, 103, 18, 34, GAMESIR_GREY, GAMESIR_RIM)
    d.glyph("menu", 460, 103, 5.5, GLYPH_DARK, 1.4)
    d.path(circle_path(400, 83, 26), stroke="#C77DFF", width=4)
    d.button("HOME", 400, 83, 21, "circle", GLYPH_DARK, ("#F4F5F7", "#CDD3DB"), GAMESIR_RIM, glyph_size=0.55, glyph_width=2)
    d.pill("CAPTURE", 400, 132, 40, 18, GAMESIR_GREY, GAMESIR_RIM)
    d.pill(None, 400, 290, 42, 20, GAMESIR_GREY, GAMESIR_RIM)
    d.glyph("M", 400, 290, 5, GLYPH_DARK, 1.5)
    d.pair_button(466, 55)
    return d


def draw_generic():
    d = draw_offset_pad("generic", ("#7089A8", "#465A75", "#2B394C"), "#8FA6C2", (GLYPH_WHITE,) * 4,
                        BUTTON_BLACK, "#0B0C0E", "#5E7592", ("#A9E4F2", "#58C4DD"))
    d.path("M391,87 L410,105 L400,114 L400,78 L410,87 L391,105", stroke="#17414D", width=3)
    d.pair_button(466, 55)
    return d


def draw_usb():
    d = Drawing("usb")
    d.path("M400,60 C400,34 430,38 430,0", stroke="#0E1013", width=14)
    d.path("M400,60 C400,34 430,38 430,0", stroke="#5C636E", width=9)
    d.path(rounded_path(384, 30, 32, 30, 6), fill="#33373E", stroke="#7C8593", width=2)
    pad = draw_offset_pad("usb", ("#8B93A0", "#5C636E", "#383D45"), "#A5AEBB", (GLYPH_WHITE,) * 4,
                          BUTTON_BLACK, "#0B0C0E", "#6E7683", ("#F4F6F9", "#C6CCD5"))
    d.paths += pad.paths
    d.anchors = pad.anchors
    return d


SWITCH_PRO_OUTLINE = [(400, 58), (312, 52), (226, 54), (170, 74), (134, 120), (120, 190), (108, 280), (94, 370), (94, 436), (116, 476),
                      (152, 480), (184, 450), (208, 390), (238, 336), (292, 314), (400, 312)]


def draw_switch_body(profile_id, body_colors, grip_colors, stick_ring):
    d = Drawing(profile_id)
    d.shoulders([(144, 100), (164, 62), (220, 40), (296, 40), (316, 66)], [(170, 66), (186, 28), (222, 16), (262, 22), (276, 54)],
                ("#4C525C", "#1C1E22"), "#0E1013", (228, 50), (222, 28))
    d.body(SWITCH_PRO_OUTLINE, vertical(52, 480, *body_colors), RIM_ON_DARK)
    d.both_sides([(119, 196, 1), (108, 280), (94, 370), (94, 436), (116, 476), (152, 480), (184, 450), (208, 390), (238, 336), (266, 320, 1),
                  (190, 280)], fill=vertical(190, 480, *grip_colors), stroke="#14161A", width=2)
    d.stick("L3", 214, 144, 40, ring=stick_ring)
    d.stick("R3", 490, 236, 40, ring=stick_ring)
    d.cross_pad(304, 236, 46, 29, ("#4A505A", "#24272C"), arrows="#A5AEBB")
    d.face_buttons(580, 144, 47, 43, 24, "BAYX", (GLYPH_WHITE,) * 4, colors=("#4A505A", "#24272C"))
    d.button("SELECT", 312, 100, 13, "minus", glyph_width=2.4)
    d.button("START", 488, 100, 13, "plus", glyph_width=2.4)
    d.path(rounded_path(338, 136, 24, 24, 4), fill=vertical(136, 160, *BUTTON_BLACK), stroke="#0B0C0E", width=1.5)
    d.path(circle_path(350, 148, 5.5), stroke=GLYPH_WHITE, width=1.8)
    d.anchor("CAPTURE", 350, 148, 24)
    d.button("HOME", 450, 148, 15, "house", glyph_width=2)
    d.pair_button(364, 58)
    return d


def draw_switch_pro():
    return draw_switch_body("switch-pro", ("#555C67", "#3A3F47", "#2A2D33"), ("#3A3F47", "#16181B"), "#4A505A")


def draw_switch2():
    d = draw_switch_body("switch2", ("#3F444D", "#2B2E34", "#202327"), ("#33373E", "#1A1C20"), "#DDE2E9")
    d.path(rounded_path(388, 272, 24, 24, 5), fill=vertical(272, 296, *BUTTON_BLACK), stroke="#5C636E", width=1.5)
    d.path("M405,279.5 C396,274 392,294 405,288.5", stroke=GLYPH_WHITE, width=2)
    return d


def draw_joycon():
    d = Drawing("joycon")
    sides = ((228, ("#3FD0EE", "#14B4DA", "#0C8FB0"), "#0A7590", 1), (572, ("#FF7F77", "#F9564E", "#CC3D36"), "#A32F29", -1))
    for x, colors, rim, side in sides:
        def across(offset):
            return x + offset * side
        trigger = [(across(-72), 70, 1), (across(-58), 30), (across(0), 10), (across(58), 12, 1), (across(58), 70, 1)]
        d.path(curve(trigger), fill=vertical(10, 70, "#4C525C", "#1C1E22"), stroke="#0E1013", width=2)
        rail = across(80) if side == 1 else across(80) - 20
        d.path(rounded_path(rail, 46, 20, 412, 5), fill=vertical(46, 458, "#4A505A", "#24272C"), stroke="#0B0C0E", width=1.5)
        shell = [(across(80), 24, 1), (across(0), 24), (across(-62), 52), (across(-84), 118), (across(-84), 370), (across(-62), 442),
                 (across(0), 474), (across(80), 474, 1)]
        d.path(curve(shell), fill=vertical(24, 474, *colors), stroke=rim, width=2.5)
        d.anchor("PAIR", rail + 10, 252, 22)
        d.path(circle_path(rail + 10, 252, 6), fill="#0E1013", stroke="#E6E9EE", width=2)
        for y in (170, 334):
            d.path(rounded_path(rail + 5, y - 20, 10, 40, 4), fill="#8D96A3")
    d.stick("L3", 224, 140, 38, ring="#24272C")
    for name, dx, dy in (("up", 0, -1), ("down", 0, 1), ("left", -1, 0), ("right", 1, 0)):
        d.button(None, 224 + dx * 36, 266 + dy * 36, 17, name, glyph_width=2)
    d.anchor("DPAD", 224, 266, 66)
    d.face_buttons(576, 140, 36, 36, 17, "BAYX", (GLYPH_WHITE,) * 4, glyph_width=2.6)
    d.stick("R3", 576, 266, 38, ring="#24272C")
    d.glyph("minus", 270, 66, 12, "#17191D", 6)
    d.glyph("plus", 530, 66, 12, "#17191D", 6)
    d.path(rounded_path(250, 356, 24, 24, 4), fill="#17191D")
    d.path(circle_path(262, 368, 6), stroke="#8D96A3", width=2)
    d.button("HOME", 540, 368, 15, "house", glyph_width=2)
    for control, x, y, radius in (("SELECT", 270, 66, 24), ("START", 530, 66, 24), ("CAPTURE", 262, 368, 24),
                                  ("L1", 178, 44, 30), ("R1", 622, 44, 30), ("L2", 238, 20, 30), ("R2", 562, 20, 30)):
        d.anchor(control, x, y, radius)
    return d


def draw_stadia():
    d = Drawing("stadia")
    d.shoulders([(166, 92), (182, 56), (232, 42), (290, 48), (306, 74)], [(184, 58), (198, 28), (232, 18), (266, 28), (274, 54)],
                ("#FFFFFF", "#BEC6D0"), RIM_ON_LIGHT, (238, 52), (232, 32))
    d.body([(400, 64), (310, 60), (240, 56), (190, 70), (158, 108), (134, 180), (108, 280), (84, 380), (86, 444), (116, 480), (160, 476),
            (192, 440), (216, 386), (246, 342), (292, 320), (400, 316)], vertical(56, 480, "#FFFFFF", "#F1F3F6", "#BFC7D1"), RIM_ON_LIGHT)
    d.cross_pad(230, 148, 44, 29)
    d.face_buttons(570, 148, 42, 41, 21, "ABXY", (GLYPH_WHITE,) * 4)
    d.pill("SELECT", 332, 106, 30, 16)
    d.pill("START", 468, 106, 30, 16)
    for dx in (-7, 0, 7):
        d.path(circle_path(332 + dx, 106, 2), fill=GLYPH_WHITE)
    d.glyph("menu", 468, 106, 6, GLYPH_WHITE, 1.8)
    d.button(None, 348, 148, 12)
    for dx, dy in ((-4, -3), (4, -3), (-4, 4), (4, 4)):
        d.path(circle_path(348 + dx, 148 + dy, 2), fill=GLYPH_WHITE)
    d.button("CAPTURE", 452, 148, 12, "square", glyph_width=1.8)
    orange = "#FF5B2E"
    d.stick("L3", 312, 238, 38, well=orange, ring="#D8431A")
    d.stick("R3", 488, 238, 38, well=orange, ring="#D8431A")
    d.button("HOME", 400, 252, 19, "house", "#FF5B2E", BUTTON_WHITE, "#98A0AB", glyph_width=2.6)
    return d


def draw_8bitdo():
    d = Drawing("8bitdo")
    d.shoulders([(120, 128), (150, 88), (220, 74), (290, 76), (312, 104)], [(158, 92), (176, 60), (220, 50), (262, 58), (274, 88)],
                ("#A7ADB8", "#6E7683"), "#4A505A", (214, 84), (218, 64))
    d.body([(400, 98), (300, 96), (200, 96), (124, 112), (72, 164), (52, 240), (66, 320), (116, 378), (186, 402), (242, 404), (282, 418),
            (330, 412), (362, 396), (400, 394)], vertical(96, 418, "#F3F1EC", "#E2DFD8", "#B8B4AB"), "#8C8982")
    d.path(circle_path(182, 226, 80), fill="#D6D2CA", stroke="#B8B4AB", width=2)
    d.path(circle_path(616, 226, 102), fill=vertical(124, 328, "#8F8CA0", "#6F6C80"), stroke="#5C596B", width=2)
    d.cross_pad(182, 226, 54, 35)
    light, deep = ("#C3B9EC", "#9788D2"), ("#7560C4", "#4B389A")
    for control, dx, dy, glyph, colors in (("A", 0, 54, "B", deep), ("B", 58, 0, "A", deep), ("X", -58, 0, "Y", light), ("Y", 0, -54, "X", light)):
        d.button(control, 616 + dx, 226 + dy, 27, glyph, GLYPH_WHITE, colors, "#3D3954", glyph_size=0.4)
    d.stick("L3", 302, 330, 44)
    d.stick("R3", 498, 330, 44)
    d.pill("SELECT", 362, 204, 42, 18)
    d.pill("START", 438, 204, 42, 18)
    d.button(None, 124, 330, 12, "circle", "#6E7683", ("#F3F1EC", "#C9C5BC"), "#8C8982", glyph_width=2)
    d.button("HOME", 594, 366, 14, "house", "#4A505A", ("#F3F1EC", "#C9C5BC"), "#8C8982", glyph_width=2)
    for index in range(4):
        d.path(circle_path(376 + index * 16, 372, 3.5), fill="#7BD88F" if index == 0 else "#8C8982")
    d.pair_button(452, 98)
    return d


def draw_shield():
    d = Drawing("shield")
    d.shoulders([(150, 106), (172, 64), (232, 48), (290, 54), (306, 80)], [(178, 66), (194, 30), (230, 20), (264, 30), (274, 58)],
                ("#4C525C", "#1C1E22"), "#0E1013", (234, 58), (228, 36))
    outline = [(400, 62), (296, 60), (226, 62), (172, 86), (136, 146), (108, 250), (90, 360), (96, 440), (126, 480), (164, 470), (198, 416),
               (238, 362), (296, 342), (400, 340)]
    d.body(outline, vertical(60, 480, "#4B5059", "#2B2E34", "#191B1F"), RIM_ON_DARK)
    # faceted grips
    facets = ((((108, 250), (160, 232), (150, 320)), "#4A505A"), (((108, 250), (150, 320), (91, 352)), "#33373E"),
              (((160, 232), (206, 300), (150, 320)), "#383D45"), (((91, 352), (150, 320), (146, 404)), "#41464E"),
              (((150, 320), (206, 300), (204, 398)), "#2A2D33"), (((150, 320), (204, 398), (146, 404)), "#1F2226"),
              (((91, 352), (146, 404), (97, 438)), "#2A2D33"), (((146, 404), (200, 404), (164, 466)), "#33373E"),
              (((146, 404), (164, 466), (126, 476), (97, 438)), "#1C1E22"))
    for corners, color in facets:
        for side in (corners, flip(corners)):
            d.path("M" + " L".join(f"{number(x)},{number(y)}" for x, y in side) + " Z", fill=color, stroke="#16181B", width=1)
    d.path("M304,61 L496,61 L440,206 L360,206 Z", fill=vertical(61, 206, "#F4F6F9", "#9AA3B0"), stroke="#5C636E", width=2)
    d.path("M366,92 L434,92 L400,146 Z", fill=vertical(92, 146, "#1D2025", "#2B2E34"), stroke="#76B900", width=3.5)
    d.cross_pad(222, 158, 42, 28)
    d.face_buttons(578, 158, 42, 41, 21, "ABXY", (XBOX_GREEN, XBOX_RED, XBOX_BLUE, XBOX_YELLOW))
    d.stick("L3", 304, 262, 42)
    d.stick("R3", 496, 262, 42)
    for control, x, glyph in (("SELECT", 372, "left"), ("HOME", 400, "circle"), ("START", 428, "menu")):
        d.glyph(glyph, x, 232, 7.5, "#DDE2E9", 2.2)
        d.anchor(control, x, 232, 16)
    d.path(rounded_path(366, 290, 68, 8, 4), fill="#76B900", alpha=0.85)
    return d


def draw_steam():
    d = Drawing("steam")
    d.shoulders([(150, 100), (176, 58), (240, 38), (300, 36), (320, 62)], [(180, 64), (196, 28), (236, 16), (276, 24), (284, 50)],
                ("#4C525C", "#1C1E22"), "#0E1013", (246, 48), (236, 28))
    d.body([(400, 48), (300, 50), (222, 64), (164, 98), (130, 150), (98, 230), (66, 320), (46, 400), (54, 450), (88, 476), (136, 462),
            (186, 414), (232, 360), (290, 332), (400, 330)], vertical(48, 476, "#4B5059", "#26292E", "#121417"), RIM_ON_DARK)
    d.path(symmetric([(400, 76), (300, 78), (256, 110), (262, 190), (270, 246), (306, 288), (340, 300), (400, 300)]),
           fill=vertical(76, 300, "#6B717B", "#454A53"), stroke="#1D2025", width=2)
    for x, control in ((228, "DPAD"), (572, "TOUCHPAD")):
        d.path(circle_path(x, 146, 78), fill=vertical(68, 224, "#33373E", "#1D2024"), stroke="#7C8593", width=2.5)
        d.path(circle_path(x, 146, 62), stroke="#FFFFFF", width=1.2, alpha=0.12)
        d.anchor(control, x, 146, 82)
    d.path("M214,94 h28 v38 h38 v28 h-38 v38 h-28 v-38 h-38 v-28 h38 Z", fill="#24272C", stroke="#555B65", width=2)
    d.stick("L3", 322, 232, 38)
    d.face_buttons(482, 238, 37, 33, 17, "ABXY", (XBOX_GREEN, XBOX_RED, XBOX_BLUE, XBOX_YELLOW), glyph_width=2.8)
    d.button("SELECT", 346, 134, 13, "left", glyph_width=2)
    d.button("START", 454, 134, 13, "right", glyph_width=2)
    d.button("HOME", 400, 126, 24, "circle", "#8D96A3", glyph_width=2.6)
    d.path(circle_path(400, 126, 4), fill="#8D96A3")
    return d



# --- variants: keyed "<profile id>/<variant id>"; a variant without its own drawing uses the profile's ---

def draw_xbox_original():
    """2013 Xbox One pad: glossy black top band around the home button, plus-shaped d-pad, no Share."""
    d = draw_offset_pad("xbox/original", ("#3A3E45", "#24272C", "#16181B"), RIM_ON_DARK, (XBOX_GREEN, XBOX_RED, XBOX_BLUE, XBOX_YELLOW),
                        BUTTON_BLACK, "#0B0C0E", "#2B2F36", ("#FFFFFF", "#CBD3DD"))
    d.path(curve([(300, 60), (400, 54), (500, 60), (486, 122), (400, 130), (314, 122)]), fill=vertical(54, 130, "#2E3238", "#0E1013"),
           stroke="#0B0C0E", width=1.5)
    d.path(circle_path(400, 96, 25), fill=vertical(71, 121, "#F4F6F9", "#C9D0DA"), stroke="#0B0C0E", width=1.8)
    d.glyph("cross", 400, 96, 13, "#4A505A", 3.5)
    d.pair_button(334, 55)
    return d


def draw_xbox_one_s():
    """One S / One X pad: white matte shell, plus-shaped d-pad, no Share button."""
    d = draw_offset_pad("xbox/one-s", ("#FFFFFF", "#ECEFF3", "#C3CAD4"), RIM_ON_LIGHT, (XBOX_GREEN, XBOX_RED, XBOX_BLUE, XBOX_YELLOW),
                        BUTTON_WHITE, "#98A0AB", "#B9C1CC", ("#F4F6F9", "#C9D0DA"))
    d.glyph("cross", 400, 96, 15, "#4A505A", 3.8)
    d.pair_button(334, 55)
    return d


def draw_xbox_elite2():
    """Elite Series 2: dark shell, grey letters, faceted metal d-pad, silver stick rings, profile button."""
    d = draw_offset_pad("xbox/elite2", ("#4A4F57", "#2B2F35", "#16181B"), RIM_ON_DARK, ("#AEB6C1",) * 4,
                        BUTTON_BLACK, "#0B0C0E", "#C3C9D1", ("#D5DAE1", "#8A929E"), disc=True)
    d.path(circle_path(310, 272, 54), fill=vertical(218, 326, "#9AA2AD", "#4A505A"), stroke="#2B2F36", width=2)
    d.cross_pad(310, 272, 46, 32, ("#7C8593", "#3B4048"), rim="#2B2F36")
    d.glyph("cross", 400, 96, 17, "#4A505A", 4)
    d.pill(None, 400, 197, 26, 12)
    for index in range(3):
        d.path(circle_path(372, 258 + index * 13, 3), fill="#FFFFFF" if index == 0 else "#5C636E")
    d.pair_button(334, 55)
    return d


PRO2_GREY = ("#CDCFDB", "#B3B6C5", "#9396A8")


def draw_8bitdo_pro2():
    """Pro 2: lavender-grey SNES-style body with long grips, dark d-pad, black buttons with coloured letters."""
    d = Drawing("8bitdo/pro2")
    d.shoulders([(120, 128), (150, 88), (220, 74), (290, 76), (312, 104)], [(158, 92), (176, 60), (220, 50), (262, 58), (274, 88)],
                ("#B3B6C5", "#8C8FA0"), "#6E7183", (214, 84), (218, 64))
    d.body([(400, 98), (300, 96), (200, 96), (124, 112), (72, 164), (50, 250), (60, 350), (90, 440), (140, 476), (196, 470), (238, 430),
            (276, 404), (330, 400), (400, 398)], vertical(96, 476, *PRO2_GREY), "#7A7E90")
    d.cross_pad(188, 191, 52, 34, ("#4A505A", "#17191D"), arrows="#8F97A3")
    lettering = (("A", 0, 50, "B", "#E5484D"), ("B", 54, 0, "A", "#3FBF6F"), ("X", -54, 0, "Y", "#4C9BE8"), ("Y", 0, -50, "X", "#E040A0"))
    for control, dx, dy, glyph, color in lettering:
        d.button(control, 608 + dx, 191 + dy, 25, glyph, color, ("#3B4048", "#111316"), "#0B0C0E", glyph_size=0.42, glyph_width=3)
    d.path(rounded_path(325, 170, 150, 40, 20), fill="#A7AABA", stroke="#8C8FA0", width=1.5)
    d.pill("SELECT", 369, 190, 40, 15, ("#5C606E", "#2B2E36"))
    d.pill("START", 431, 190, 40, 15, ("#5C606E", "#2B2E36"))
    d.stick("L3", 293, 290, 42)
    d.stick("R3", 507, 290, 42)
    d.button(None, 188, 290, 13, None, colors=PRO2_GREY[:2], rim="#7A7E90")
    d.button("HOME", 612, 290, 13, "circle", "#7A7E90", PRO2_GREY[:2], "#7A7E90", glyph_width=1.8)
    for index in range(3):
        d.path(circle_path(388 + index * 12, 254, 2.8), fill="#4A505A")
    d.pill(None, 400, 280, 22, 11, PRO2_GREY[:2], "#7A7E90")
    d.pair_button(470, 98)
    return d


def draw_8bitdo_ultimate():
    """Ultimate (Bluetooth): white, offset sticks, black buttons with Nintendo letters, lit home button."""
    d = Drawing("8bitdo/ultimate")
    d.shoulders(XBOX_BUMPER, XBOX_TRIGGER, ("#FFFFFF", "#BEC6D0"), RIM_ON_LIGHT, (242, 48), (226, 26))
    d.body(XBOX_OUTLINE, vertical(48, 480, "#FFFFFF", "#F1F3F6", "#C3CAD4"), RIM_ON_LIGHT)
    d.stick("L3", 192, 149, 40)
    d.stick("R3", 495, 268, 40)
    d.cross_pad(296, 268, 46, 30, ("#4A505A", "#17191D"))
    nintendo = (("A", 0, 43, "B"), ("B", 44, 0, "A"), ("X", -44, 0, "Y"), ("Y", 0, -43, "X"))
    for control, dx, dy, glyph in nintendo:
        d.button(control, 599 + dx, 175 + dy, 21, glyph, GLYPH_WHITE)
    d.path(circle_path(400, 107, 24), stroke="#8FD3F5", width=3)
    d.button("HOME", 400, 107, 19, None, colors=BUTTON_WHITE, rim="#AEB6C1")
    d.button("SELECT", 352, 166, 11, "minus", GLYPH_DARK, BUTTON_WHITE, "#AEB6C1", glyph_width=1.8)
    d.button(None, 400, 166, 11, None, colors=BUTTON_WHITE, rim="#AEB6C1")
    d.button("START", 448, 166, 11, "plus", GLYPH_DARK, BUTTON_WHITE, "#AEB6C1", glyph_width=1.8)
    d.pill(None, 400, 212, 24, 12, BUTTON_WHITE, "#AEB6C1")
    for index in range(3):
        d.path(circle_path(400, 252 + index * 14, 3), fill="#4A505A")
    d.pair_button(466, 55)
    return d


def draw_gamesir_t4pro():
    """T4 Pro: smoky see-through shell, lit face buttons, blue ring round the right stick."""
    d = draw_offset_pad("gamesir/t4pro", ("#4C5560", "#2B3138", "#15181C"), "#8F97A3", (XBOX_GREEN, XBOX_RED, XBOX_BLUE, XBOX_YELLOW),
                        BUTTON_BLACK, "#0B0C0E", "#2B2F36", ("#FFFFFF", "#CBD3DD"))
    d.path(circle_path(494, 272, 53), stroke="#3D8BFF", width=6)
    for index in range(4):
        d.path(rounded_path(436, 244 + index * 15, 8, 9, 2), fill="#3D8BFF", alpha=0.85)
    d.button(None, 360, 206, 10, None)
    d.button("CAPTURE", 440, 206, 10, "circle", GLYPH_WHITE, glyph_width=1.4)
    for points in ([(150, 200), (200, 260), (210, 340)], [(160, 120), (250, 96), (320, 110)]):
        d.both_sides(points, closed=False, stroke="#7C8593", width=1.5, alpha=0.5)
    d.pair_button(466, 55)
    return d


def draw_gamesir_g7pro():
    """G7 Pro: black shell whose faceplate fades from red at the top, round d-pad, black buttons, Share and M."""
    d = draw_offset_pad("gamesir/g7pro", ("#A3252D", "#2B2F35", "#141619"), RIM_ON_DARK, ("#8F97A3",) * 4,
                        BUTTON_BLACK, "#0B0C0E", "#2B2F36", ("#FFFFFF", "#CBD3DD"), disc=True)
    d.glyph("cross", 400, 96, 17, "#4A505A", 4)
    d.pill("CAPTURE", 400, 197, 28, 14)
    d.pill(None, 400, 330, 28, 14)
    d.glyph("M", 400, 330, 4, GLYPH_WHITE, 1.3)
    d.pair_button(466, 55)
    return d


X2S_BLUE = ("#5CC2F2", "#2D8BC0")


def draw_gamesir_x2s():
    """X2s: two dark grey handles either side of a phone, blue shoulders and d-pad."""
    d = Drawing("gamesir/x2s")
    d.path(rounded_path(180, 128, 440, 244, 22), fill=vertical(128, 372, "#F4F6F9", "#D5DAE1"), stroke="#8F97A3", width=2)
    for left, right in ((20, 190), (610, 780)):
        d.path(rounded_path(left, 114, right - left, 272, 44), fill=vertical(114, 386, "#4A505A", "#2B2F36", "#1C1E22"), stroke="#0B0C0E", width=2)
    d.path(rounded_path(26, 100, 60, 22, 10), fill=vertical(100, 122, *X2S_BLUE), stroke="#1E5F85", width=1.5)
    d.path(rounded_path(714, 100, 60, 22, 10), fill=vertical(100, 122, *X2S_BLUE), stroke="#1E5F85", width=1.5)
    d.anchor("L1", 56, 110, 30)
    d.anchor("R1", 744, 110, 30)
    d.stick("L3", 92, 200, 34, cap=("#C3C9D1", "#8F97A3"))
    d.cross_pad(92, 290, 34, 22, X2S_BLUE, rim="#1E5F85")
    d.face_buttons(712, 196, 28, 27, 13, "ABXY", (GLYPH_WHITE,) * 4, colors=X2S_BLUE, rim="#1E5F85", glyph_width=2)
    d.stick("R3", 712, 290, 34, cap=("#C3C9D1", "#8F97A3"))
    d.button("SELECT", 46, 148, 8)
    d.button("START", 754, 148, 8)
    d.button("HOME", 150, 336, 9, "circle", GLYPH_WHITE, glyph_width=1.2)
    d.button("PAIR", 650, 336, 9, "circle", GLYPH_WHITE, glyph_width=1.2)
    return d

ALL = (draw_dualsense, draw_dualshock4, draw_dualshock3, draw_xbox, draw_switch_pro, draw_joycon, draw_switch2, draw_stadia, draw_8bitdo,
       draw_gamesir, draw_shield, draw_steam, draw_generic, draw_usb,
       draw_xbox_original, draw_xbox_one_s, draw_xbox_elite2, draw_8bitdo_pro2, draw_8bitdo_ultimate, draw_gamesir_t4pro,
       draw_gamesir_g7pro, draw_gamesir_x2s)


def kotlin(drawings):
    entries = ""
    for d in drawings:
        grouped = {}
        for control, x, y, radius in dict.fromkeys(d.anchors):
            grouped.setdefault(control, []).append(f"Anchor({x / WIDTH:.4f}f, {y / HEIGHT:.4f}f, {radius / WIDTH:.4f}f)")
        lines = "".join(f"                Control.{control} to listOf({', '.join(spots)}),\n" for control, spots in grouped.items())
        entries += (f'        "{d.profile_id}" to ControllerDrawing(\n            image = R.drawable.{resource_name(d)},\n'
                    f"            anchors = mapOf(\n{lines}            ),\n        ),\n")
    return f"""// Generated by tools/draw_controllers.py. Edit that instead.
package com.padpilot.ui.tester

import androidx.annotation.DrawableRes
import com.padpilot.R
import com.padpilot.guide.Control

/** A spot on a drawing: x and radius as a fraction of its width, y as a fraction of its height. */
data class Anchor(val x: Float, val y: Float, val radius: Float)

class ControllerDrawing(@DrawableRes val image: Int, val anchors: Map<Control, List<Anchor>>)

object ControllerDrawings {{
    const val ASPECT_RATIO = {WIDTH / HEIGHT}f

    /** Keyed by profile id, or "profile id/variant id" for a variant with its own drawing. */
    val byId: Map<String, ControllerDrawing> = mapOf(
{entries}    )

    /** The variant's drawing when it has one, otherwise the profile's. */
    fun forController(profileId: String, variantId: String?): ControllerDrawing =
        byId["$profileId/$variantId"] ?: byId.getValue(profileId)
}}
"""


def file_stem(drawing):
    return drawing.profile_id.replace("/", "-")


def resource_name(drawing):
    return "controller_" + file_stem(drawing).replace("-", "_")


def write(path, text):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8", newline="\n")


if __name__ == "__main__":
    drawn = [draw() for draw in ALL]
    for drawing in drawn:
        write(SVG_DIR / f"{file_stem(drawing)}.svg", drawing.svg())
        write(DRAWABLE_DIR / f"{resource_name(drawing)}.xml", drawing.vector_drawable())
    write(KOTLIN_FILE, kotlin(drawn))
    print(f"Wrote {len(drawn)} controllers")
