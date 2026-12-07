#!/usr/bin/env python3
"""
Paints every sprite the mod's screens are drawn from.

    python tools/gui_sprites.py

The screens are built from sprites in vanilla's GUI atlas (textures/gui/sprites/<family>/...), most of them
nine-sliced so one picture serves a window of any size: the corners are drawn once, the edges and the middle are
tiled. These are placeholders in the house palette, painted pixel by pixel; an artist can repaint any of them at
the same size and the same borders and every screen follows. Change a size or a border here and the .mcmeta
beside the picture changes with it - the code only ever names a sprite and the rectangle it fills.

Three families, one per look:

    panel/  a machine's readout: near-black glass in a brass rim, purple for the rift   (AWScreenStyle)
    relic/  the relics' rift-stone: verdigris frame, brick courses, brass plates          (AWRelicStyle)
    book/   the Navigator's Handbook: leather boards, parchment, ribbons                  (HandbookScreen)

A sprite named *_mask is white, shaded in grey, and is tinted by the code at draw time - bars, outlines, pills and
anything else whose colour is the reading rather than the furniture.

No imaging library: a PNG is a handful of chunks around a zlib stream.
"""

import json
import os
import struct
import zlib

SPRITES = os.path.join("src", "main", "resources", "assets", "aerowarptics", "textures", "gui", "sprites")


# --------------------------------------------------------------------------------------------- canvas

class Canvas:
    """A sheet of ARGB pixels, transparent until painted."""

    def __init__(self, width, height):
        self.width = width
        self.height = height
        self.pixels = [[0] * width for _ in range(height)]

    def set(self, x, y, argb):
        if 0 <= x < self.width and 0 <= y < self.height:
            self.pixels[y][x] = argb & 0xFFFFFFFF

    def get(self, x, y):
        return self.pixels[y][x]

    def fill(self, x0, y0, x1, y1, argb):
        """Right and bottom exclusive, as in Minecraft's own GUI."""
        for y in range(max(0, y0), min(self.height, y1)):
            for x in range(max(0, x0), min(self.width, x1)):
                self.pixels[y][x] = argb & 0xFFFFFFFF

    def hline(self, x, y, length, argb):
        self.fill(x, y, x + length, y + 1, argb)

    def vline(self, x, y, length, argb):
        self.fill(x, y, x + 1, y + length, argb)

    def outline(self, x, y, w, h, argb):
        self.hline(x, y, w, argb)
        self.hline(x, y + h - 1, w, argb)
        self.vline(x, y, h, argb)
        self.vline(x + w - 1, y, h, argb)

    def bevel(self, x, y, w, h, light, dark):
        """A one-pixel ring lit from the top left."""
        self.hline(x, y, w, light)
        self.vline(x, y, h, light)
        self.hline(x, y + h - 1, w, dark)
        self.vline(x + w - 1, y, h, dark)

    def save(self, path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        raw = bytearray()
        for row in self.pixels:
            raw.append(0)
            for argb in row:
                raw += bytes(((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, (argb >> 24) & 0xFF))

        def chunk(kind, data):
            body = kind + data
            return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

        header = struct.pack(">IIBBBBB", self.width, self.height, 8, 6, 0, 0, 0)
        with open(path, "wb") as out:
            out.write(b"\x89PNG\r\n\x1a\n")
            out.write(chunk(b"IHDR", header))
            out.write(chunk(b"IDAT", zlib.compress(bytes(raw), 9)))
            out.write(chunk(b"IEND", b""))


# --------------------------------------------------------------------------------------------- colour

def argb(a, rgb):
    return (a & 0xFF) << 24 | (rgb & 0xFFFFFF)


def blend(a, b, t):
    """Mixes two ARGB colours, channel by channel."""
    out = 0
    for shift in (24, 16, 8, 0):
        ca = (a >> shift) & 0xFF
        cb = (b >> shift) & 0xFF
        out |= int(round(ca + (cb - ca) * t)) << shift
    return out


def nudge(colour, amount):
    """Lightens (positive) or darkens (negative) a colour's RGB, keeping its alpha."""
    out = colour & 0xFF000000
    for shift in (16, 8, 0):
        c = (colour >> shift) & 0xFF
        out |= max(0, min(255, c + amount)) << shift
    return out


def grey(level, alpha=0xFF):
    return argb(alpha, level << 16 | level << 8 | level)


def noise(x, y, seed=0):
    """A fixed speck pattern: paper and stone redrawn sixty times a second must not shimmer."""
    h = (x * 73_856_093 ^ y * 19_349_663 ^ seed * 83_492_791) & 0xFFFFFFFF
    h = (h ^ (h >> 13)) * 1_274_126_177 & 0xFFFFFFFF
    return ((h >> 8) & 0xFF) / 255.0


WHITE = 0xFFFFFFFF


# --------------------------------------------------------------------------------------------- writing

def write(family, name, canvas, scaling=None):
    path = os.path.join(SPRITES, family, name + ".png")
    canvas.save(path)
    meta = path + ".mcmeta"
    if scaling is None:
        if os.path.exists(meta):
            os.remove(meta)
        return
    with open(meta, "w", newline="\n") as out:
        json.dump({"gui": {"scaling": scaling}}, out, indent=2)
        out.write("\n")


def nine(canvas, left, top=None, right=None, bottom=None):
    """
    Nine-slice metadata. Left and right must be equal: vanilla 1.21.1 draws the middle of the right-hand
    column with the left border's width, so a sprite with unequal sides comes out with its right edge too
    narrow (the rest showing through) or too wide (spilling past the box). ResourceIntegrityTest holds it.
    """
    if top is not None and left != right:
        raise ValueError(f"nine-slice left {left} and right {right} must match")
    if top is None:
        border = left
    else:
        border = {"left": left, "top": top, "right": right, "bottom": bottom}
    return {"type": "nine_slice", "width": canvas.width, "height": canvas.height, "border": border}


# ===================================================================================== panel: the machines

PANEL = 0xDD_16_12_1B
BORDER_TOP = 0xFF_5C_4A_36
BORDER_BOTTOM = 0xFF_2E_25_1B
INSET = 0xCC_0D_0B_12
INSET_BORDER = 0x66_3B_31_24
TITLE = 0xFF_D9_C3_92
LABEL = 0xFF_7C_6C_57
TRACK = 0xFF_1A_16_12
OK = 0xFF_49_D9_C4
BAD = 0xFF_D9_5C_4A
ACCENT = 0xFF_C8_6C_FF
OUTLINE = 0xFF_0B_09_10


def panel_window():
    """
    The window every machine screen sits in. Drawn over the same pixels Catnip's box used to cover: a ring of
    dark glass with its corners clipped, a brass rim, a groove, then the glass itself.
    """
    c = Canvas(48, 48)
    w, h = c.width, c.height
    c.fill(0, 0, w, h, PANEL)
    for x in range(4, w - 4):
        for y in range(4, h - 4):
            n = noise(x, y, 1)
            if n < 0.12:
                c.set(x, y, nudge(PANEL, 4))
            elif n > 0.93:
                c.set(x, y, nudge(PANEL, -3))
    c.outline(0, 0, w, h, argb(0xEE, OUTLINE))
    for x, y in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        c.set(x, y, 0)
    # The brass rim, two pixels: lit along the top and the left, in shadow under the bottom and the right.
    c.bevel(1, 1, w - 2, h - 2, nudge(BORDER_TOP, 30), BORDER_BOTTOM)
    c.bevel(2, 2, w - 4, h - 4, BORDER_TOP, nudge(BORDER_BOTTOM, 10))
    c.outline(3, 3, w - 6, h - 6, argb(0xEE, 0x0E0B12))
    c.hline(4, 4, w - 8, argb(0x22, 0xFFFFFF))
    # Rivets where the rim is joined.
    for x, y in ((2, 2), (w - 4, 2), (2, h - 4), (w - 4, h - 4)):
        c.fill(x, y, x + 2, y + 2, 0xFF_8A_70_4C)
        c.set(x, y, 0xFF_E0_C8_96)
        c.set(x + 1, y + 1, 0xFF_4A_3B_2A)
    write("panel", "window", c, nine(c, 8))


def panel_inset():
    """A recess in the window: a list, a chart, a block of readouts. Shadow inside its top and left."""
    c = Canvas(16, 16)
    w, h = c.width, c.height
    c.fill(0, 0, w, h, INSET)
    for x, y in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        c.set(x, y, 0)
    c.bevel(1, 1, w - 2, h - 2, argb(0xDD, 0x050408), argb(0x99, 0x5C4A36))
    c.hline(2, 2, w - 4, argb(0xCC, 0x08060B))
    c.vline(2, 2, h - 4, argb(0xCC, 0x08060B))
    write("panel", "inset", c, nine(c, 3))


def panel_rule():
    c = Canvas(16, 1)
    for x in range(16):
        edge = min(x, 15 - x)
        alpha = 0x33 if edge >= 4 else 0x0C + edge * 0x0A
        c.set(x, 0, argb(alpha, 0x7C6C57))
    write("panel", "rule", c, nine(c, 4, 0, 4, 0))


def panel_bars():
    track = Canvas(8, 6)
    track.fill(0, 0, 8, 6, TRACK)
    track.hline(0, 0, 8, 0xFF_0E_0B_09)
    track.hline(0, 5, 8, 0xFF_2A_23_1C)
    write("panel", "bar_track", track, nine(track, 2))

    fill = Canvas(8, 6)
    fill.fill(0, 0, 8, 6, WHITE)
    fill.hline(0, 5, 8, grey(0xC4))
    write("panel", "bar_fill_mask", fill, nine(fill, 1))

    shine = Canvas(8, 6)
    shine.hline(0, 0, 8, argb(0x59, 0xFFFFFF))
    shine.hline(0, 1, 8, argb(0x14, 0xFFFFFF))
    write("panel", "bar_shine", shine, nine(shine, 2, 2, 2, 2))

    glint = Canvas(16, 4)
    for x in range(16):
        t = 1.0 - abs(x - 7.5) / 8.0
        glint.fill(x, 0, x + 1, 4, argb(int(0x50 * t), 0xFFFFFF))
    write("panel", "bar_glint", glint)


def panel_markers():
    for name, colour, met in (("marker_met", OK, True), ("marker_unmet", BAD, False)):
        c = Canvas(6, 6)
        c.outline(0, 0, 6, 6, colour)
        c.set(0, 0, nudge(colour, -40))
        c.set(5, 5, nudge(colour, -40))
        if met:
            c.fill(2, 2, 4, 4, colour)
            c.set(2, 2, nudge(colour, 50))
        write("panel", name, c)

    for name, on in (("check_mask", False), ("check_on_mask", True)):
        c = Canvas(7, 7)
        c.outline(0, 0, 7, 7, WHITE)
        c.set(6, 6, grey(0xB0))
        if on:
            c.fill(2, 2, 5, 5, WHITE)
            c.set(4, 4, grey(0xC8))
        write("panel", name, c)


def panel_list_parts():
    selection = Canvas(2, 8)
    selection.fill(0, 0, 2, 8, WHITE)
    selection.set(1, 0, grey(0xFF, 0x80))
    selection.set(1, 7, grey(0xFF, 0x80))
    write("panel", "selection_mask", selection, nine(selection, 0, 1, 0, 1))

    track = Canvas(2, 8)
    track.fill(0, 0, 2, 8, argb(0x33, 0x000000))
    write("panel", "scroll_track", track, nine(track, 0, 1, 0, 1))

    thumb = Canvas(2, 8)
    thumb.fill(0, 0, 2, 8, argb(0x88, 0xD9C392))
    thumb.hline(0, 0, 2, argb(0xBB, 0xF0DDB0))
    thumb.vline(1, 1, 7, argb(0x88, 0xA89068))
    write("panel", "scroll_thumb", thumb, nine(thumb, 0, 1, 0, 1))

    row = Canvas(8, 8)
    for y in range(8):
        row.hline(0, y, 8, grey(0xFF, 0xFF - y * 8))
    row.vline(0, 0, 8, WHITE)
    write("panel", "row_mask", row, nine(row, 1))

    drop = Canvas(16, 16)
    drop.fill(0, 0, 16, 16, 0xFF_16_12_1B)
    drop.outline(0, 0, 16, 16, BORDER_TOP)
    drop.hline(1, 15, 14, BORDER_BOTTOM)
    drop.hline(1, 1, 14, 0xFF_22_1C_29)
    write("panel", "dropdown", drop, nine(drop, 2))


def panel_shapes():
    outline = Canvas(8, 8)
    outline.outline(0, 0, 8, 8, WHITE)
    write("panel", "outline_mask", outline, nine(outline, 1))

    for name, up in (("chevron_down_mask", False), ("chevron_up_mask", True)):
        c = Canvas(5, 3)
        for row in range(3):
            inset = 2 - row if up else row
            c.fill(inset, row, 5 - inset, row + 1, WHITE)
        write("panel", name, c)

    for name, right in (("arrow_left_mask", False), ("arrow_right_mask", True)):
        c = Canvas(3, 5)
        for column in range(3):
            inset = column if right else 2 - column
            c.fill(column, inset, column + 1, 5 - inset, WHITE)
        write("panel", name, c)

    pill = Canvas(12, 11)
    pill.fill(1, 0, 11, 11, argb(0x2E, 0xFFFFFF))
    pill.fill(0, 1, 12, 10, argb(0x2E, 0xFFFFFF))
    pill.hline(1, 0, 10, argb(0x50, 0xFFFFFF))
    pill.hline(1, 10, 10, argb(0x40, 0xFFFFFF))
    pill.vline(0, 1, 9, argb(0x48, 0xFFFFFF))
    pill.vline(11, 1, 9, argb(0x48, 0xFFFFFF))
    write("panel", "pill_mask", pill, nine(pill, 2))

    knob = Canvas(4, 8)
    knob.fill(0, 0, 4, 8, WHITE)
    knob.vline(3, 0, 8, grey(0x9A))
    knob.hline(0, 7, 4, grey(0x9A))
    knob.set(1, 1, grey(0xFF))
    knob.vline(0, 0, 8, grey(0xE8))
    write("panel", "knob_mask", knob, nine(knob, 1, 2, 1, 2))


def panel_widgets():
    """Buttons and text boxes in the house style. Vanilla's 200x20 shape, cut down; three pixels of border."""
    def button(name, rim_light, rim_dark, face_top, face_bottom, glow=None):
        c = Canvas(32, 20)
        w, h = c.width, c.height
        for y in range(h):
            c.hline(0, y, w, blend(face_top, face_bottom, y / (h - 1)))
        for x in range(2, w - 2):
            for y in range(2, h - 2):
                if noise(x, y, 7) < 0.07:
                    c.set(x, y, nudge(c.get(x, y), 5))
        c.outline(0, 0, w, h, OUTLINE)
        for x, y in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
            c.set(x, y, 0)
        c.bevel(1, 1, w - 2, h - 2, rim_light, rim_dark)
        if glow is not None:
            c.bevel(2, 2, w - 4, h - 4, glow, nudge(glow, -60))
        write("panel", name, c, nine(c, 3))

    button("button", 0xFF_8A_70_4C, 0xFF_3E_31_22, 0xFF_2C_24_33, 0xFF_1C_17_22)
    button("button_highlighted", 0xFF_E0_C8_96, 0xFF_7A_60_38, 0xFF_3E_2E_52, 0xFF_28_1E_36,
           glow=argb(0xAA, 0x9A55D0))
    button("button_disabled", 0xFF_3A_30_26, 0xFF_24_1E_17, 0xFF_17_13_1B, 0xFF_12_0F_16)

    for name, edge in (("text_field", 0xFF_4A_3B_2A), ("text_field_highlighted", 0xFF_B0_8D_57)):
        c = Canvas(32, 20)
        w, h = c.width, c.height
        c.fill(0, 0, w, h, 0xFF_0E_0B_12)
        c.outline(0, 0, w, h, edge)
        c.hline(1, 1, w - 2, 0xFF_07_05_0A)
        c.vline(1, 1, h - 2, 0xFF_07_05_0A)
        write("panel", name, c, nine(c, 2))


# ===================================================================================== relic: rift-stone

STONE = 0xFF_2A_23_36
STONE_LIGHT = 0xFF_3B_33_49
STONE_EDGE = 0xFF_50_46_5F
MORTAR = 0xFF_1B_15_24
WELL = 0xFF_0E_0A_14
PATINA_DARK = 0xFF_27_55_4B
PATINA = 0xFF_43_86_6F
PATINA_LIGHT = 0xFF_70_B6_98
PATINA_SHADOW = 0xFF_13_2A_25
BRONZE = 0xFF_7E_5C_34
BRONZE_LIGHT = 0xFF_B4_88_4F
BRASS_DARK = 0xFF_7A_60_38
BRASS = 0xFF_B0_8D_57
BRASS_LIGHT = 0xFF_D8_B0_68
BRASS_SHADOW = 0xFF_4A_38_20
GOOD = 0xFF_49_D9_C4
GLYPH = 0xFF_A0_60_F0


def stone_course(c, x0, y0, x1, y1, origin_x, origin_y, base=STONE):
    """Rift-stone laid in courses twelve high, joints every twenty-four, each course offset by half a block."""
    for y in range(y0, y1):
        for x in range(x0, x1):
            ly = y - origin_y
            lx = x - origin_x
            course = ly // 12
            if ly % 12 == 0:
                c.set(x, y, MORTAR)
                continue
            if (lx - (course % 2) * 12) % 24 == 0:
                c.set(x, y, MORTAR)
                continue
            block = (lx - (course % 2) * 12) // 24
            shade = int((noise(block, course, 3) - 0.5) * 8)
            colour = nudge(base, shade)
            n = noise(x, y, 4)
            if n < 0.08:
                colour = nudge(colour, 6)
            elif n > 0.95:
                colour = nudge(colour, -6)
            if ly % 12 == 1:
                colour = nudge(colour, 5)
            c.set(x, y, colour)


def brass_plate(c, x, y):
    c.fill(x, y, x + 12, y + 12, BRASS)
    c.hline(x, y, 12, BRASS_LIGHT)
    c.hline(x, y + 11, 12, BRASS_DARK)
    c.vline(x + 11, y + 1, 10, nudge(BRASS, -20))
    c.fill(x + 2, y + 2, x + 4, y + 4, BRASS_DARK)
    c.set(x + 2, y + 2, BRASS_SHADOW)
    c.fill(x + 8, y + 8, x + 10, y + 10, BRASS_DARK)
    c.set(x + 8, y + 8, BRASS_SHADOW)


def relic_slab():
    """The relics' slab: a bevelled verdigris frame, rift-stone within, brass plates over the corners."""
    c = Canvas(48, 48)
    w, h = c.width, c.height
    c.fill(0, 0, w, h, PATINA_DARK)
    for x in range(w):
        for y in range(h):
            if noise(x, y, 9) < 0.15:
                c.set(x, y, nudge(PATINA_DARK, 8))
    c.hline(0, 0, w, PATINA_LIGHT)
    c.vline(0, 0, h, PATINA_LIGHT)
    c.fill(1, 1, w - 1, 3, PATINA)
    c.hline(0, h - 1, w, PATINA_SHADOW)
    c.vline(w - 1, 0, h, PATINA_SHADOW)
    stone_course(c, 4, 4, w - 4, h - 4, 4, 4)
    for x, y in ((0, 0), (w - 12, 0), (0, h - 12), (w - 12, h - 12)):
        brass_plate(c, x, y)
    write("relic", "slab", c, nine(c, 12))

    glow = Canvas(48, 48)
    glow.fill(12, 6, w - 12, 7, WHITE)
    glow.fill(12, h - 7, w - 12, h - 6, WHITE)
    glow.fill(6, 12, 7, h - 12, WHITE)
    glow.fill(w - 7, 12, w - 6, h - 12, WHITE)
    write("relic", "slab_glow_mask", glow, nine(glow, 12))


def relic_sidebars():
    """The strip down the side of the screen the world stays bright beside."""
    for name, light, dark in (("sidebar_patina", PATINA_LIGHT, PATINA_DARK), ("sidebar_brass", BRASS_LIGHT, BRASS_DARK)):
        c = Canvas(24, 24)
        for y in range(24):
            for x in range(24):
                n = noise(x, y, 11)
                colour = STONE if n < 0.9 else nudge(STONE, 5)
                c.set(x, y, argb(0xE8, colour))
        c.vline(1, 0, 24, dark)
        c.vline(0, 0, 24, light)
        c.vline(2, 0, 24, argb(0xE8, nudge(STONE, -10)))
        # No zero borders: vanilla tiles every slice of a nine-slice drawn at a new size, and a slice
        # nought pixels wide throws. And the right border as wide as the left - see nine().
        write("relic", name, c, nine(c, 3, 1, 3, 1))

    seam = Canvas(1, 8)
    seam.fill(0, 0, 1, 8, WHITE)
    seam.set(0, 0, grey(0xFF, 0x60))
    seam.set(0, 7, grey(0xFF, 0x60))
    write("relic", "seam_mask", seam, nine(seam, 0, 1, 0, 1))


def relic_wells():
    well = Canvas(8, 8)
    well.fill(0, 0, 8, 8, WELL)
    well.outline(0, 0, 8, 8, BRONZE)
    well.hline(0, 0, 8, BRONZE_LIGHT)
    well.hline(1, 1, 6, nudge(WELL, -4))
    write("relic", "well", well, nine(well, 2))

    for name, rim in (("slot", BRASS_DARK), ("slot_lit", BRASS_LIGHT)):
        c = Canvas(18, 18)
        c.fill(0, 0, 18, 18, 0xFF_14_0F_1C)
        c.outline(0, 0, 18, 18, rim)
        c.hline(1, 1, 16, 0xFF_0A_07_0F)
        c.vline(1, 1, 16, 0xFF_0A_07_0F)
        c.hline(1, 16, 16, 0xFF_1E_17_28)
        write("relic", name, c, nine(c, 2))

    depot = Canvas(8, 8)
    depot.fill(0, 0, 8, 8, MORTAR)
    depot.hline(0, 0, 8, nudge(MORTAR, -8))
    depot.hline(0, 7, 8, nudge(MORTAR, 10))
    write("relic", "depot", depot, nine(depot, 1))

    progress = Canvas(8, 6)
    progress.fill(0, 0, 8, 6, 0xFF_14_0F_1C)
    progress.hline(0, 0, 8, BRONZE)
    write("relic", "progress_track", progress, nine(progress, 1))

    fill = Canvas(4, 4)
    fill.fill(0, 0, 4, 4, WHITE)
    fill.hline(0, 0, 4, grey(0xFF))
    fill.hline(0, 3, 4, grey(0xC8))
    write("relic", "fill_mask", fill, nine(fill, 1))


def relic_buttons():
    def plate(name, face, top, bottom, w=16, h=16, border=3, rivets=True):
        c = Canvas(w, h)
        for y in range(h):
            c.hline(0, y, w, nudge(face, int(6 - 12 * y / (h - 1))))
        for x in range(w):
            for y in range(h):
                if noise(x, y, 13) < 0.06:
                    c.set(x, y, nudge(c.get(x, y), -8))
        c.hline(0, 0, w, top)
        c.hline(0, h - 1, w, bottom)
        if rivets:
            for x, y in ((2, 2), (w - 3, 2), (2, h - 3), (w - 3, h - 3)):
                c.set(x, y, nudge(face, -45))
        write("relic", name, c, nine(c, border))

    plate("brass_button", BRASS, BRASS_LIGHT, BRASS_SHADOW)
    plate("brass_button_off", BRASS_DARK, BRASS, BRASS_SHADOW)
    plate("tab_on", BRASS, BRASS_LIGHT, BRASS_DARK, w=16, h=12, border=2, rivets=False)
    plate("tab_off", BRASS_DARK, BRASS, nudge(BRASS_DARK, -15), w=16, h=12, border=2, rivets=False)

    def start(name, face, top, bottom):
        c = Canvas(32, 24)
        w, h = c.width, c.height
        for y in range(h):
            c.hline(0, y, w, nudge(face, int(8 - 16 * y / (h - 1))))
        c.hline(0, 0, w, top)
        c.fill(0, h - 2, w, h, bottom)
        for x, y in ((3, 3), (w - 5, 3), (3, h - 6), (w - 5, h - 6)):
            c.fill(x, y, x + 2, y + 2, nudge(bottom, 10))
            c.set(x, y, nudge(top, -20))
        write("relic", name, c, nine(c, 6))

    start("start", BRASS, 0xFF_F4_DC_9C, BRASS_DARK)
    start("start_hover", BRASS_LIGHT, 0xFF_F4_DC_9C, BRASS_DARK)
    start("start_off", BRONZE, BRONZE_LIGHT, 0xFF_4A_34_20)


def relic_switches():
    def check(name, frame, inner):
        c = Canvas(10, 10)
        c.fill(0, 0, 10, 10, frame)
        c.hline(0, 0, 10, nudge(frame, 25))
        c.fill(1, 1, 9, 9, WELL)
        if inner is not None:
            c.fill(2, 2, 8, 8, inner)
            c.hline(2, 2, 6, nudge(inner, 40))
        write("relic", name, c, nine(c, 2))

    check("check", BRONZE, None)
    check("check_on", BRONZE, GOOD)
    check("check_dead", 0xFF_3A_2E_20, None)
    check("check_on_dead", 0xFF_3A_2E_20, 0xFF_2E_5A_52)

    for name, lit in (("lamp", False), ("lamp_on", True)):
        c = Canvas(10, 10)
        c.fill(0, 0, 10, 10, BRASS_DARK)
        c.hline(0, 0, 10, BRASS)
        inner = GLYPH if lit else 0xFF_16_12_1B
        c.fill(1, 1, 9, 9, inner)
        if lit:
            c.fill(2, 2, 5, 4, nudge(GLYPH, 60))
            c.set(2, 2, 0xFF_F0_E0_FF)
        else:
            c.set(2, 2, 0xFF_2A_23_36)
        write("relic", name, c)

    track = Canvas(8, 6)
    track.fill(0, 0, 8, 6, 0xFF_14_0F_1C)
    track.hline(0, 0, 8, 0xFF_0A_07_0F)
    write("relic", "slider_track", track, nine(track, 1))

    for name, edge, face in (("slider_knob", BRASS_LIGHT, BRASS), ("slider_knob_dead", BRASS_DARK, BRASS_SHADOW)):
        c = Canvas(4, 8)
        c.fill(0, 0, 4, 8, edge)
        c.fill(1, 1, 3, 7, face)
        c.set(3, 7, nudge(edge, -40))
        write("relic", name, c, nine(c, 1, 2, 1, 2))


def relic_cradle():
    """The cradle in elevation: crown, pillars, plinth. Its rings and arms are drawn live over it."""
    c = Canvas(68, 86)
    cx = 34
    top = 0  # the crown's top, four pixels under the altar box's top

    def f(x0, y0, x1, y1, colour):
        c.fill(cx + x0, y0 - 4 + top, cx + x1, y1 - 4 + top, colour)

    f(-26, 4, 26, 10, PATINA)
    f(-26, 4, 26, 5, PATINA_LIGHT)
    f(-26, 9, 26, 10, PATINA_DARK)
    f(-8, 5, 8, 9, BRONZE)
    f(-8, 5, 8, 6, BRONZE_LIGHT)
    for side in (-26, 21):
        f(side, 10, side + 5, 64, PATINA)
        f(side, 10, side + 1, 64, PATINA_LIGHT)
        f(side + 4, 10, side + 5, 64, PATINA_DARK)
        for band in (22, 44):
            f(side, band, side + 5, band + 1, BRASS)
    f(-30, 64, 30, 86, STONE_LIGHT)
    for y in range(64 - 4, 86 - 4):
        for x in range(cx - 30, cx + 30):
            if noise(x, y, 17) < 0.1:
                c.set(x, y, nudge(STONE_LIGHT, 7))
    f(-30, 75, 30, 76, nudge(STONE_LIGHT, -10))
    f(-30, 64, 30, 65, STONE_EDGE)
    f(-34, 86, 34, 90, STONE_EDGE)
    f(-34, 86, 34, 87, nudge(STONE_EDGE, 18))
    write("relic", "cradle_altar", c)

    mouth = Canvas(16, 4)
    mouth.fill(0, 0, 16, 4, 0xFF_05_03_0A)
    mouth.hline(0, 0, 16, 0xFF_2A_18_38)
    write("relic", "cradle_mouth_open", mouth)

    tray = Canvas(32, 6)
    tray.fill(0, 0, 32, 6, BRASS_DARK)
    tray.hline(0, 0, 32, BRASS)
    tray.hline(0, 5, 32, BRASS_SHADOW)
    write("relic", "cradle_tray", tray)


# ===================================================================================== book: the handbook

LEATHER = 0xFF_3A_2A_1E
LEATHER_DARK = 0xFF_20_16_0F
LEATHER_LIGHT = 0xFF_4E_3A_29
BOOK_BRASS = 0xFF_B0_8D_57
BOOK_BRASS_DARK = 0xFF_7A_60_38
PAPER = 0xFF_E9_DC_B8
PAPER_SHADE = 0xFF_C6_B3_88
PAPER_EDGE = 0xFF_A3_8F_66
RIFT_INK = 0xFF_6D_36_96
RULE = 0x55_8A_74_50


def book_cover():
    """The closed boards: grained leather, a brass rule inside the edge, brass only at the corners."""
    c = Canvas(32, 32)
    w, h = c.width, c.height
    for y in range(h):
        for x in range(w):
            n = noise(x, y, 21)
            colour = LEATHER
            if n < 0.18:
                colour = nudge(LEATHER, -6)
            elif n > 0.9:
                colour = nudge(LEATHER, 7)
            c.set(x, y, colour)
    c.bevel(0, 0, w, h, LEATHER_LIGHT, LEATHER_DARK)
    c.outline(3, 3, w - 6, h - 6, BOOK_BRASS_DARK)
    for corner in range(4):
        right = corner % 2 == 1
        bottom = corner > 1
        x = w - 11 if right else 3
        y = h - 11 if bottom else 3
        c.hline(x, y + 7 if bottom else y, 8, BOOK_BRASS)
        c.vline(x + 7 if right else x, y, 8, BOOK_BRASS)
    write("book", "cover", c, nine(c, 12))


def book_spine():
    """The gutter: leather in shadow from both pages, stitched every nine pixels."""
    c = Canvas(8, 19)
    w, h = c.width, c.height
    c.fill(0, 0, w, h, LEATHER_DARK)
    half = w // 2
    for x in range(half):
        shadow = argb(int(0x88 * (1 - x / max(1, half - 1))), 0)
        for y in range(h):
            c.set(x, y, blend(LEATHER_DARK, 0xFF000000, ((shadow >> 24) & 0xFF) / 255.0))
            c.set(w - 1 - x, y, blend(LEATHER_DARK, 0xFF000000, ((shadow >> 24) & 0xFF) / 255.0))
    stitch = blend(LEATHER_DARK, BOOK_BRASS, 0x66 / 255.0)
    c.hline(1, 6, w - 2, stitch)
    write("book", "spine", c, nine(c, 0, 6, 0, 4))


def book_pages():
    """One page each side of the spine, shaded into it: the only cue the spread is one sheet bent in two."""
    for name, spine_left in (("page_left", False), ("page_right", True)):
        c = Canvas(64, 64)
        w, h = c.width, c.height
        c.fill(0, 0, w, h, PAPER)
        shade = 28
        for column in range(shade):
            t = column / (shade - 1)
            if spine_left:
                c.vline(column, 0, h, blend(PAPER_SHADE, PAPER, t))
            else:
                c.vline(w - shade + column, 0, h, blend(PAPER, PAPER_SHADE, t))
        for y in range(0, h, 3):
            for x in range(0, w, 3):
                if noise(x, y, 23) < 0.09:
                    c.set(x, y, blend(c.get(x, y), 0xFF_5A_46_2A, 0x14 / 255.0))
        c.outline(0, 0, w, h, PAPER_EDGE)
        # The same width both sides, though only the spine side is shaded - see nine().
        write("book", name, c, nine(c, shade, 1, shade, 1))


def book_parts():
    for name, colour, edge in (("ribbon", 0xFF_5A_3F_2C, BOOK_BRASS_DARK), ("ribbon_open", RIFT_INK, 0xFF_C8_6C_FF)):
        c = Canvas(8, 16)
        w, h = c.width, c.height
        c.fill(0, 0, w, h, colour)
        for y in range(h):
            if y % 4 == 2:
                c.hline(1, y, w - 2, nudge(colour, -6))
        c.hline(0, 0, w, blend(colour, WHITE, 0.25))
        c.vline(0, 0, h, blend(colour, WHITE, 0.15))
        c.vline(w - 1, 0, h, LEATHER_DARK)
        c.hline(1, h - 1, w - 2, edge)
        write("book", name, c, nine(c, 1, 1, 1, 2))

    # A page-turn arrow, in the vanilla shape: a triangle and a tail. Tinted live, as it brightens under the mouse.
    # Nine across: the tail's four pixels, then the head's five. The tip is the outermost column.
    for name, forward in (("arrow_forward_mask", True), ("arrow_back_mask", False)):
        c = Canvas(9, 9)
        tip = 8 if forward else 0
        for step in range(5):
            x = tip - step if forward else tip + step
            c.fill(x, 4 - step, x + 1, 4 + step + 1, WHITE)
        if forward:
            c.fill(0, 3, 4, 5, WHITE)
        else:
            c.fill(5, 3, 9, 5, WHITE)
        write("book", name, c)

    diamond = Canvas(5, 5)
    for step in range(3):
        diamond.fill(2 - step, step, 3 + step, step + 1, BOOK_BRASS_DARK)
        diamond.fill(2 - step, 4 - step, 3 + step, 5 - step, BOOK_BRASS_DARK)
    diamond.set(2, 0, BOOK_BRASS)
    diamond.set(1, 1, BOOK_BRASS)
    write("book", "diamond", diamond)

    rule = Canvas(8, 1)
    rule.fill(0, 0, 8, 1, RULE)
    write("book", "rule", rule, {"type": "tile", "width": 8, "height": 1})


# ===================================================================================== everything

def main():
    panel_window()
    panel_inset()
    panel_rule()
    panel_bars()
    panel_markers()
    panel_list_parts()
    panel_shapes()
    panel_widgets()

    relic_slab()
    relic_sidebars()
    relic_wells()
    relic_buttons()
    relic_switches()
    relic_cradle()

    book_cover()
    book_spine()
    book_pages()
    book_parts()

    count = sum(1 for _, _, files in os.walk(SPRITES) for name in files if name.endswith(".png"))
    print(f"{count} sprites under {SPRITES}")


if __name__ == "__main__":
    main()
