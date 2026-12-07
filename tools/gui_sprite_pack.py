#!/usr/bin/env python3
"""
Packs the GUI sprites for the artist: the files, a brief, and pictures of them in use.

    python tools/gui_sprite_pack.py [--screenshots DIR]

Writes aerowarptics-gui-sprites-for-artist.zip at the repository root (git-excluded, like the texture pack
before it). Inside:

    README.md            the brief - the rules a repaint must keep, and every sprite: size, slicing, use
    contact_sheet.png    every sprite enlarged, its nine-slice cuts marked, and drawn at a size it is used at
    sprites/<family>/    the PNGs and their .mcmeta, laid out exactly as the mod ships them
    screenshots/         (with --screenshots) the screens in game, so the art can be judged where it lives

The sprites themselves are painted by tools/gui_sprites.py; this only reads them. Needs Pillow for the
contact sheet's lettering (pip install pillow).
"""

import argparse
import io
import json
import os
import struct
import zipfile

from PIL import Image, ImageDraw, ImageFont

SPRITES = os.path.join("src", "main", "resources", "assets", "aerowarptics", "textures", "gui", "sprites")
OUT = "aerowarptics-gui-sprites-for-artist.zip"
FAMILIES = ("panel", "relic", "book")

# What each sprite is for. "mask" sprites are white and tinted by the game; the rest are drawn as painted.
# The second field is a size the game draws it at, for the contact sheet's stretched example.
USES = {
    "panel/window": ("The window every machine screen sits in: rim, rivets, and the glass behind the text. The "
                     "glass is translucent on purpose - the world shows faintly behind it.", (220, 120)),
    "panel/inset": ("A recess inside a window: lists, readout blocks, charts.", (120, 60)),
    "panel/rule": ("The hairline under a screen's title. Always drawn 1 pixel tall.", (120, 1)),
    "panel/bar_track": ("The empty part of a bar (charge, essence, sliders).", (100, 6)),
    "panel/bar_fill_mask": ("MASK. The filled part of a bar, tinted the bar's colour (purple, teal, amber...).",
                            (60, 6)),
    "panel/bar_shine": ("Drawn over a bar's fill, untinted: the sheen along its top.", (60, 6)),
    "panel/bar_glint": ("A highlight that travels along a bar while a machine works. Stretched, not sliced.",
                        (14, 6)),
    "panel/button": ("Every button, at rest. Label drawn in pale text over it, with a shadow.", (100, 20)),
    "panel/button_highlighted": ("A button under the mouse or keyboard focus.", (100, 20)),
    "panel/button_disabled": ("A button that cannot be pressed. Label drawn in dim brown.", (100, 20)),
    "panel/text_field": ("A text box, and the box of a drop-down picker.", (100, 16)),
    "panel/text_field_highlighted": ("A text box being typed in.", (100, 16)),
    "panel/dropdown": ("The list a drop-down opens, drawn over whatever is beneath it.", (100, 40)),
    "panel/row_mask": ("MASK. The highlight behind a list row (hovered, chosen, a live connection). Tinted, "
                       "usually very faint.", (120, 13)),
    "panel/selection_mask": ("MASK. The 2-pixel strip at the left of the chosen list row. Always 2 wide.",
                             (2, 13)),
    "panel/scroll_track": ("A list's scrollbar groove. Always 2 wide.", (2, 60)),
    "panel/scroll_thumb": ("A list's scrollbar handle. Always 2 wide.", (2, 20)),
    "panel/outline_mask": ("MASK. A 1-pixel frame round a control or a colour swatch.", (20, 20)),
    "panel/pill_mask": ("MASK. The chip behind a one-word status (Ready, No link...). Tinted the status colour; "
                        "keep it faint, the word is drawn on it.", (60, 11)),
    "panel/knob_mask": ("MASK. A slider's knob, 4 wide, tinted purple.", (4, 10)),
    "panel/marker_met": ("A requirement that is met (Rift Drive console). Teal.", None),
    "panel/marker_unmet": ("A requirement that is not met. Red.", None),
    "panel/check_mask": ("MASK. A tick box, unticked (Astrolabe 'Hold altitude').", None),
    "panel/check_on_mask": ("MASK. The same tick box, ticked.", None),
    "panel/chevron_down_mask": ("MASK. The arrow on a closed drop-down.", None),
    "panel/chevron_up_mask": ("MASK. The arrow on an open drop-down.", None),
    "panel/arrow_left_mask": ("MASK. The left arrow on the network filter strip.", None),
    "panel/arrow_right_mask": ("MASK. The right arrow on the network filter strip.", None),

    "relic/slab": ("The Rift Plotter's and Collapse Cradle's whole panel: verdigris frame, rift-stone courses, "
                   "brass plates at the corners. Opaque.", (240, 150)),
    "relic/slab_glow_mask": ("MASK. The carved channel round the slab, 6 pixels in from its edge. Tinted live: "
                             "dull purple at rest, bright as the machine works, flickering red as a collapse "
                             "fails. Its corners are left empty because the brass plates cover them.", (240, 150)),
    "relic/sidebar_patina": ("The strip down the right of the screen in the Plotter's entry editor and the Rift "
                             "Ward. Full screen height. Translucent stone, verdigris edge on its left.", (100, 160)),
    "relic/sidebar_brass": ("The same strip for the Berth, with a brass edge.", (100, 160)),
    "relic/seam_mask": ("MASK. The lit seam 4 pixels in from a sidebar's edge. Always 1 wide.", (1, 60)),
    "relic/well": ("A bronze-rimmed recess: the Plotter's 3D view, the Cradle's dial and gauges, the Ward's "
                   "list.", (80, 50)),
    "relic/brass_button": ("A relic's button that can be pressed. Label in dark ink.", (60, 16)),
    "relic/brass_button_off": ("A relic's button that cannot be pressed. Label in dim brown - currently hard "
                               "to read, see the notes.", (60, 16)),
    "relic/tab_on": ("The open tab (Target / Exit / Entry, Field / Who...). Label in dark ink.", (50, 12)),
    "relic/tab_off": ("A closed tab. Label in pale text.", (50, 12)),
    "relic/check": ("A Plotter tick box, unticked.", (10, 10)),
    "relic/check_on": ("A Plotter tick box, ticked (teal).", (10, 10)),
    "relic/check_dead": ("A tick box that cannot be changed.", (10, 10)),
    "relic/check_on_dead": ("A ticked tick box that cannot be changed.", (10, 10)),
    "relic/lamp": ("A Ward / Berth switch, off.", None),
    "relic/lamp_on": ("A Ward / Berth switch, on (purple).", None),
    "relic/slider_track": ("The Plotter's slider groove.", (100, 6)),
    "relic/slider_knob": ("The Plotter's slider knob.", (4, 10)),
    "relic/slider_knob_dead": ("A slider knob that cannot be moved.", (4, 10)),
    "relic/fill_mask": ("MASK. A plain relic fill: a slider's verdigris, a gauge's level, the essence bar, "
                        "the marks across gauges. Tinted.", (40, 4)),
    "relic/progress_track": ("The Collapse Cradle's progress bar groove.", (100, 6)),
    "relic/slot": ("An item slot on the Collapse Cradle (its three machine slots and the player's inventory).",
                   (18, 18)),
    "relic/slot_lit": ("The Cradle's arms slot when the machine is ready.", (18, 18)),
    "relic/depot": ("A depot round the Cradle's altar, where an offering sits.", (18, 18)),
    "relic/start": ("The Cradle's Begin plate, ready.", (130, 24)),
    "relic/start_hover": ("The Begin plate under the mouse.", (130, 24)),
    "relic/start_off": ("The Begin plate when nothing can begin. Label in pale brown.", (130, 24)),
    "relic/cradle_altar": ("The Cradle in elevation: crown, pillars, plinth. The rings, the arms and the three "
                           "slots are drawn over it, so leave them out. Drawn at exactly this size.", None),
    "relic/cradle_mouth_open": ("Laid over the crown's mouth while a collapse is open.", None),
    "relic/cradle_tray": ("The tray under the Cradle's output slot.", None),

    "book/cover": ("The Navigator's Handbook's boards, behind everything. Brass only at the corners.",
                   (240, 160)),
    "book/page_left": ("The left-hand page, shaded into the spine on its RIGHT. Both side borders are 28 wide "
                       "(see the rules) - the outer one is plain paper.", (142, 160)),
    "book/page_right": ("The right-hand page, shaded into the spine on its LEFT.", (142, 160)),
    "book/spine": ("The gutter between the pages, stitched every 9 pixels. Always 8 wide.", (8, 120)),
    "book/ribbon": ("A chapter ribbon along the top board. Stretches down as it is pulled out.", (13, 22)),
    "book/ribbon_open": ("The open chapter's ribbon.", (13, 22)),
    "book/arrow_back_mask": ("MASK. The turn-back arrow at the foot of the book. Tinted brass, brighter when "
                             "hovered.", None),
    "book/arrow_forward_mask": ("MASK. The turn-forward arrow.", None),
    "book/diamond": ("The diamond in the rule under a page's heading.", None),
    "book/rule": ("The rule either side of the diamond. Tiled, 1 pixel tall.", (60, 1)),
}


def sprites():
    for family in FAMILIES:
        folder = os.path.join(SPRITES, family)
        for name in sorted(os.listdir(folder)):
            if name.endswith(".png"):
                yield family, name[:-4]


def size_of(path):
    with open(path, "rb") as f:
        header = f.read(24)
    return struct.unpack(">II", header[16:24])


def scaling_of(family, name):
    meta = os.path.join(SPRITES, family, name + ".png.mcmeta")
    if not os.path.exists(meta):
        return {"type": "stretch"}
    with open(meta) as f:
        return json.load(f)["gui"]["scaling"]


def borders(scaling):
    border = scaling["border"]
    if isinstance(border, int):
        return border, border, border, border
    return border["left"], border["top"], border["right"], border["bottom"]


def describe_scaling(scaling):
    kind = scaling["type"]
    if kind == "nine_slice":
        left, top, right, bottom = borders(scaling)
        if left == top == right == bottom:
            return f"nine-slice, {left} all round"
        return f"nine-slice, L{left} T{top} R{right} B{bottom}"
    if kind == "tile":
        return "tiled"
    return "drawn at its own size"


# ------------------------------------------------------------------------------------------- the pictures

def nine_slice(image, scaling, width, height):
    """Draws a sprite at a size the way the game does (corners once, the rest tiled)."""
    out = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    if scaling["type"] != "nine_slice":
        return image.resize((width, height), Image.NEAREST)
    w, h = image.size
    left, top, right, bottom = borders(scaling)
    left, right = min(left, width // 2), min(right, width // 2)
    top, bottom = min(top, height // 2), min(bottom, height // 2)
    columns = [(0, left, 0, left), (left, w - right, left, width - left - right), (w - right, w, width - right, right)]
    rows = [(0, top, 0, top), (top, h - bottom, top, height - top - bottom), (h - bottom, h, height - bottom, bottom)]
    for sx0, sx1, dx, dw in columns:
        for sy0, sy1, dy, dh in rows:
            if dw <= 0 or dh <= 0 or sx1 <= sx0 or sy1 <= sy0:
                continue
            piece = image.crop((sx0, sy0, sx1, sy1))
            for yy in range(0, dh, piece.height):
                for xx in range(0, dw, piece.width):
                    part = piece.crop((0, 0, min(piece.width, dw - xx), min(piece.height, dh - yy)))
                    out.alpha_composite(part, (dx + xx, dy + yy))
    return out


def tint_for(name):
    if not name.endswith("_mask"):
        return None
    return {"bar_fill": (107, 58, 140), "pill": (73, 217, 196), "knob": (200, 108, 255),
            "row": (73, 217, 196), "selection": (73, 217, 196), "slab_glow": (160, 96, 240),
            "seam": (160, 96, 240), "fill": (67, 134, 111), "arrow_back": (176, 141, 87),
            "arrow_forward": (176, 141, 87)}.get(name[:-5].split("/")[-1], (220, 220, 220))


def tinted(image, rgb):
    if rgb is None:
        return image
    out = image.copy()
    pixels = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = pixels[x, y]
            pixels[x, y] = (r * rgb[0] // 255, g * rgb[1] // 255, b * rgb[2] // 255, a)
    return out


def checker(width, height, cell=8):
    board = Image.new("RGBA", (width, height), (70, 70, 78, 255))
    draw = ImageDraw.Draw(board)
    for y in range(0, height, cell):
        for x in range(0, width, cell):
            if (x // cell + y // cell) % 2:
                draw.rectangle((x, y, x + cell - 1, y + cell - 1), fill=(92, 92, 100, 255))
    return board


def font(size):
    for name in ("consola.ttf", "DejaVuSansMono.ttf", "Menlo.ttc", "arial.ttf"):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            continue
    return ImageFont.load_default()


def contact_sheet():
    """One row per sprite: the file enlarged with its cuts marked, then drawn at a size the game uses."""
    title = font(15)
    small = font(13)
    rows = []
    for family, name in sprites():
        key = f"{family}/{name}"
        image = Image.open(os.path.join(SPRITES, family, name + ".png")).convert("RGBA")
        scaling = scaling_of(family, name)
        zoom = max(2, min(12, 192 // max(image.size)))
        big = image.resize((image.width * zoom, image.height * zoom), Image.NEAREST)
        panel = checker(big.width, big.height)
        panel.alpha_composite(big)
        draw = ImageDraw.Draw(panel)
        if scaling["type"] == "nine_slice":
            left, top, right, bottom = borders(scaling)
            cut = (0, 230, 255, 255)
            for x in (left, image.width - right):
                draw.line((x * zoom, 0, x * zoom, panel.height), fill=cut, width=1)
            for y in (top, image.height - bottom):
                draw.line((0, y * zoom, panel.width, y * zoom), fill=cut, width=1)
        example_size = USES.get(key, ("", None))[1]
        example = None
        if example_size is not None:
            drawn = tinted(nine_slice(image, scaling, *example_size), tint_for(key))
            ez = 3 if max(example_size) <= 130 else 2
            example = checker(drawn.width * ez, drawn.height * ez)
            example.alpha_composite(drawn.resize((drawn.width * ez, drawn.height * ez), Image.NEAREST))
        rows.append((key, image.size, scaling, panel, example, example_size))

    # Two columns, each sprite a block: its name and slicing, a caption line, then the pictures.
    column = 1000
    pad = 14
    heights = [max(r[3].height, r[4].height if r[4] else 0) + 64 for r in rows]
    half = sum(heights) / 2
    split = 0
    running = 0
    for index, h in enumerate(heights):
        if running >= half:
            break
        running += h
        split = index + 1
    columns = [list(zip(rows[:split], heights[:split])), list(zip(rows[split:], heights[split:]))]
    tallest = max(sum(h for _, h in c) for c in columns)
    sheet = Image.new("RGBA", (column * 2 + pad * 3, tallest + pad * 2), (32, 30, 36, 255))
    draw = ImageDraw.Draw(sheet)
    for number, entries in enumerate(columns):
        left = pad + number * (column + pad)
        y = pad
        for (key, size, scaling, panel, example, example_size), h in entries:
            draw.text((left, y), f"{key}.png   {size[0]}x{size[1]}   {describe_scaling(scaling)}",
                      font=title, fill=(232, 220, 190, 255))
            draw.text((left, y + 20), "enlarged" + (", cyan = cuts" if scaling["type"] == "nine_slice" else ""),
                      font=small, fill=(150, 140, 120, 255))
            sheet.alpha_composite(panel, (left, y + 40))
            if example is not None:
                x = left + max(240, panel.width + 30)
                draw.text((x, y + 20), f"drawn by the game at {example_size[0]}x{example_size[1]}"
                          + (", tinted" if key.endswith("_mask") else ""), font=small, fill=(150, 140, 120, 255))
                sheet.alpha_composite(
                    example.crop((0, 0, min(example.width, left + column - x), example.height)), (x, y + 40))
            y += h
            draw.line((left, y - 10, left + column, y - 10), fill=(60, 56, 66, 255))
    buffer = io.BytesIO()
    sheet.convert("RGB").save(buffer, "PNG")
    return buffer.getvalue()


# ------------------------------------------------------------------------------------------- the brief

RULES = """\
## The rules a repaint must keep

These come from how Minecraft 1.21.1 draws GUI sprites. Two of them were learned the hard way: breaking them
crashed the game or broke a screen the first time we looked.

1. **Keep every file's size.** The `.mcmeta` beside each PNG names its width and height, and the game cuts
   the picture by those numbers, not by the file. If you need a different size or different border widths,
   say so and we will change the numbers with you (they live in `tools/gui_sprites.py`).
2. **Nine-slice sprites stretch to any size.** For a sprite with a `nine_slice` `.mcmeta`, the four corners
   (inside the border widths) are drawn once, at their painted size. The edges between them and the middle
   are **tiled** (repeated), not stretched. So:
   - put anything that must not repeat (rivets, plates, brackets, corner ornaments) inside the corners;
   - make the edges and the middle seamless when repeated across *and* down;
   - shading across the whole width (a gradient from one side to the other) cannot work in the middle; put
     it in a border instead, as the handbook pages do with their 28-pixel spine shading.
   The cyan lines on the contact sheet show where each sprite is cut.
3. **The left and right borders must stay equal.** Minecraft 1.21.1 has a bug: it draws the right-hand edge
   column with the *left* border's width. With unequal sides the right edge comes out too narrow (what is
   behind shows through) or spills outside the box. Top and bottom may differ.
4. **No border may be 0** except on the sprites already listed as 0, which are only ever drawn at their own
   thickness on that axis (the 1-pixel rule, the 2-pixel scrollbar and selection strip, the 1-pixel seam, the
   8-pixel spine). A slice 0 pixels wide crashes the game.
5. **`_mask` sprites are white.** The game multiplies them by a colour when it draws them (the bar's charge
   colour, a status colour, the carving's glow). Paint them white and grey: grey shades the tint darker,
   transparency fades it. Any colour you add will be multiplied too, and usually turns muddy.
6. **Translucency is allowed and sometimes wanted.** The machine window and the relic sidebars are partly
   see-through on purpose: the world is meant to show behind them.
7. **Text is drawn on top by the game**, in Minecraft's font, in fixed colours: pale cream on the machine
   panels, dark ink on lit brass, pale gold on the stone. Keep the areas under text quiet and keep those
   colours readable.
8. **Pixel scale.** One sprite pixel is one GUI pixel, the same size as a pixel of the font. Do not paint at
   2x or 4x.

## The three families

- **panel/** - the machines (Warp Anchor, Rift Drive, Astrolabe, Chute, Gate, Probe, Modulator, Coupler,
  Wellhead, network members). Near-black glass in a brass rim; purple is the rift, teal means yes, red no.
- **relic/** - the old machines (Rift Plotter, Collapse Cradle, Rift Ward, Berth): rift-stone laid in courses,
  a verdigris (patina) frame, brass plates and brass buttons. They should feel ancient and heavy.
- **book/** - the Navigator's Handbook: leather boards, parchment pages, brass corners, ribbons.

What is NOT a sprite, and stays drawn by the game: charts and maps, compasses, the 3D holograms, the
formation grid, colour swatches, the Cradle's rings, arms, dial and cracks, and the handbook's diagrams.

## Handing it back

Send the `sprites/` folder back with the same names and layout. Each file is checked automatically (size
against its `.mcmeta`, borders, names). Anything that breaks a rule above is caught before it reaches the
game, and we will tell you which file and why.
"""


def readme(screenshots):
    lines = [
        "# AeroWarptics - GUI sprites for redrawing",
        "",
        "Every screen in the mod is now drawn from these sprites. They are **placeholders**, painted by a script",
        "in the mod's colours so the screens work. Please redraw any or all of them. The screens pick up a new",
        "picture with no code changes, as long as it keeps the rules below.",
        "",
        "In this package:",
        "",
        "- `sprites/` - the 68 PNGs and their `.mcmeta` slicing files, laid out exactly as the mod ships them.",
        "- `contact_sheet.png` - every sprite enlarged, with its nine-slice cuts marked in cyan, next to how it",
        "  looks when the game draws it at a typical size.",
    ]
    if screenshots:
        lines.append("- `screenshots/` - each screen in game, so you can judge the art where it lives.")
    lines += ["", RULES, "## Every sprite", ""]
    for family in FAMILIES:
        lines += [f"### {family}/", "", "| Sprite | Size | Slicing | Where it is used |", "|---|---|---|---|"]
        for fam, name in sprites():
            if fam != family:
                continue
            key = f"{fam}/{name}"
            width, height = size_of(os.path.join(SPRITES, fam, name + ".png"))
            use = USES.get(key, ("(not yet described)", None))[0]
            lines.append(f"| `{name}.png` | {width}x{height} | {describe_scaling(scaling_of(fam, name))} | {use} |")
        lines.append("")
    lines += [
        "## Known look issues, if you want to take them on",
        "",
        "- `relic/brass_button_off`: the dim brown label on the dull brass is hard to read (the Plotter's greyed",
        "  Survey and Engage buttons). A lighter face, or a darker one so the label can be paler, would help.",
        "- `panel/pill_mask` is as wide as its word, so a long status (the Astrolabe's \"Drive is not aboard an",
        "  airship\") runs past its panel. That one is ours to fix in the layout, not yours.",
        "",
    ]
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--screenshots", help="a folder of in-game screenshots to include")
    args = parser.parse_args()

    missing = [f"{f}/{n}" for f, n in sprites() if f"{f}/{n}" not in USES]
    if missing:
        raise SystemExit("describe these in USES first: " + ", ".join(missing))

    shots = []
    if args.screenshots:
        shots = sorted(n for n in os.listdir(args.screenshots) if n.lower().endswith(".png"))

    with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED) as pack:
        pack.writestr("README.md", readme(bool(shots)))
        pack.writestr("contact_sheet.png", contact_sheet())
        for family, name in sprites():
            for suffix in (".png", ".png.mcmeta"):
                path = os.path.join(SPRITES, family, name + suffix)
                if os.path.exists(path):
                    pack.write(path, f"sprites/{family}/{name}{suffix}")
        for shot in shots:
            pack.write(os.path.join(args.screenshots, shot), f"screenshots/{shot}")
    print(f"{OUT}: {sum(1 for _ in sprites())} sprites, {len(shots)} screenshots")


if __name__ == "__main__":
    main()
