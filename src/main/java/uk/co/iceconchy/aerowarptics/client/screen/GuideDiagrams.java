package uk.co.iceconchy.aerowarptics.client.screen;

import uk.co.iceconchy.aerowarptics.guide.GuideDiagram;

/**
 * The pictures in the handbook: the navigator's own sketches, and the fact that they move.
 *
 * <p>The book is an old navigator's diary, so its pictures are what such a person would have drawn in
 * the margin of one - iron-gall ink, shaded by hatching rather than filled, the ground drawn as a line
 * with a few strokes under it, maps as contours, and a thin violet wash wherever a rift is. Nothing
 * glows and nothing is a flat block of colour: that is what made the old pictures read as a machine's
 * panel pasted onto parchment.
 *
 * <p>They still move, because the interesting half of most of these machines is a thing that happens
 * over time - a shaft turning, a needle settling on the bow, a traveller going in one gate and out of
 * another the right way round. A still picture of a Rift Gate is a rectangle; a moving one is a
 * doorway. Every diagram animates off a single clock (the ticks the book has been open, plus the
 * partial tick). None of them animates its own appearance: the page already wipes each one in from
 * the top as it settles, which reads as the sketch being drawn, and a picture that also started from
 * nothing would draw almost nothing at the start of every cycle.
 *
 * <p>Everything is built from rectangles through {@link AWDraw}, which keeps it sharp at every GUI
 * scale, keeps this class free of Minecraft so {@code GuidebookTest} can walk every frame of every
 * drawing and prove it stays inside its box, and means adding one is a method rather than a texture.
 *
 * <p>Nothing here reads game state. These are illustrations, not readouts.
 */
public final class GuideDiagrams {

    private static final int INK = AWBookStyle.SEPIA;
    private static final int FADED = AWBookStyle.SEPIA_FADED;
    private static final int GHOST = AWBookStyle.SEPIA_GHOST;
    private static final int WASH = AWBookStyle.RIFT_WASH;
    private static final int VIOLET = AWBookStyle.RIFT_INK;
    private static final int VIOLET_FADED = AWAnim.fade(AWBookStyle.RIFT_INK, 0.55F);
    private static final int RED = AWBookStyle.RED_INK;

    private GuideDiagrams() {
    }

    /**
     * Draws a diagram into the space the page has set aside for it.
     *
     * <p>The area is the full text width of the page; each drawing centres itself in it and is free to
     * use less.
     */
    public static void draw(AWDraw draw, GuideDiagram diagram,
                            int left, int top, int width, int height, float ticks) {
        int x = left + width / 2;
        int y = top + height / 2;
        switch (diagram) {
            case NONE -> {
            }
            case FRONTISPIECE -> frontispiece(draw, x, y, ticks);
            case DRIVE -> drive(draw, x, y, ticks);
            case BOW -> bow(draw, x, y, ticks);
            case EXTENDER -> extender(draw, x, y, ticks);
            case BOND -> bond(draw, x, y, ticks);
            case ANCHOR -> anchor(draw, x, y, ticks);
            case CHART -> chart(draw, x, y, ticks);
            case NETWORK -> network(draw, x, y, ticks);
            case ARRIVAL -> arrival(draw, x, y, ticks);
            case REDSTONE -> redstone(draw, x, y, ticks);
            case CORRIDOR -> corridor(draw, x, y, ticks);
            case CRUISE -> cruise(draw, x, y, ticks);
            case BEACON -> beacon(draw, x, y, ticks);
            case STABILISER -> stabiliser(draw, x, y, ticks);
            case VENT -> vent(draw, x, y, ticks);
            case BUTTON -> button(draw, x, y, ticks);
            case DETECTOR -> detector(draw, x, y, ticks);
            case PROBE -> probe(draw, x, y, ticks);
            case FIX -> fix(draw, x, y, ticks);
            case GATE -> gate(draw, x, y, ticks);
            case GATE_PAIR -> gatePair(draw, x, y, ticks);
            case PASSAGE -> passage(draw, x, y, ticks);
            case TRAIN -> train(draw, x, y, ticks);
            case PLOTTER -> plotter(draw, x, y, ticks);
            case WARD -> ward(draw, x, y, ticks);
            case BERTH -> berth(draw, x, y, ticks);
            case SIPHON -> siphon(draw, x, y, ticks);
            case CHUTE -> chute(draw, x, y, ticks);
            case MODULATOR -> modulator(draw, x, y, ticks);
            case FLOTILLA -> flotilla(draw, x, y, ticks);
            case GOGGLES -> goggles(draw, x, y, ticks);
            case FISSURE -> fissure(draw, x, y, ticks);
            case WELLHEAD -> wellhead(draw, x, y, ticks);
            case SUNDERER -> sunderer(draw, x, y, ticks);
            case FAN -> fan(draw, x, y, ticks);
            case PEARL -> pearl(draw, x, y, ticks);
            case SCAR_MAP -> scarMap(draw, x, y, ticks);
            case CRADLE -> cradle(draw, x, y, ticks);
            case STORMGLASS -> stormglass(draw, x, y, ticks);
            case CHECKLIST -> checklist(draw, x, y, ticks);
        }
    }

    // ==================================================================== the pen

    /**
     * A pen stroke.
     *
     * <p>A longer stroke is gone over a second time, lightly and a pixel off, along its middle - the
     * way a hand going back over a line never quite lands on it. Deterministic, so it does not crawl.
     */
    private static void pen(AWDraw draw, int x0, int y0, int x1, int y1, int colour) {
        draw.line(x0, y0, x1, y1, colour);
        int dx = x1 - x0;
        int dy = y1 - y0;
        if (Math.abs(dx) + Math.abs(dy) < 12) {
            return;
        }
        int ox = Math.abs(dx) >= Math.abs(dy) ? 0 : 1;
        int oy = 1 - ox;
        draw.line(x0 + dx / 4 + ox, y0 + dy / 4 + oy, x0 + dx * 3 / 4 + ox, y0 + dy * 3 / 4 + oy,
                AWAnim.fade(colour, 0.35F));
    }

    /** A dashed stroke; {@code offset} slides the dashes along it, so a dashed line can march. */
    private static void dashed(AWDraw draw, int x0, int y0, int x1, int y1, int dash, int gap,
                               float offset, int colour) {
        double length = Math.hypot(x1 - x0, y1 - y0);
        if (length < 1.0D) {
            return;
        }
        int period = dash + gap;
        double start = -(offset % period);
        for (double at = start; at < length; at += period) {
            double from = Math.max(0.0D, at);
            double to = Math.min(length, at + dash);
            if (to <= from) {
                continue;
            }
            draw.line((int) Math.round(x0 + (x1 - x0) * from / length),
                    (int) Math.round(y0 + (y1 - y0) * from / length),
                    (int) Math.round(x0 + (x1 - x0) * to / length),
                    (int) Math.round(y0 + (y1 - y0) * to / length), colour);
        }
    }

    /** One row of hatching: every {@code spacing}th pixel on a diagonal, so rows add up to strokes. */
    private static void hatchSpan(AWDraw draw, int y, int x0, int x1, int spacing, int colour) {
        for (int x = x0; x < x1; x++) {
            if (Math.floorMod(x + y, spacing) == 0) {
                draw.fill(x, y, x + 1, y + 1, colour);
            }
        }
    }

    /** A rectangle shaded the way a pen shades one: diagonal strokes, not a fill. */
    private static void hatch(AWDraw draw, int x, int y, int width, int height, int spacing, int colour) {
        for (int row = 0; row < height; row++) {
            hatchSpan(draw, y + row, x, x + width, spacing, colour);
        }
    }

    /** A disc shaded with hatching. */
    private static void hatchDisc(AWDraw draw, int centreX, int centreY, int radius, int spacing,
                                  int colour) {
        for (int dy = -radius; dy <= radius; dy++) {
            int half = (int) Math.round(Math.sqrt(Math.max(0, radius * radius - dy * dy)));
            hatchSpan(draw, centreY + dy, centreX - half, centreX + half + 1, spacing, colour);
        }
    }

    /**
     * A machine, as a quick hand draws a box: the outline, with the top and left edges run a pixel
     * past the corner, and the right-hand third shaded.
     */
    private static void sketchBox(AWDraw draw, int x, int y, int width, int height) {
        draw.hLine(x - 1, y, width + 1, INK);
        draw.vLine(x, y - 1, height + 1, INK);
        draw.hLine(x, y + height - 1, width, INK);
        draw.vLine(x + width - 1, y, height, INK);
        hatch(draw, x + width * 2 / 3, y + 1, width / 3 - 1, height - 2, 3, GHOST);
    }

    /** An ellipse's edge, sampled by angle. */
    private static void ellipse(AWDraw draw, int centreX, int centreY, int radiusX, int radiusY,
                                int colour) {
        ellipseArc(draw, centreX, centreY, radiusX, radiusY, 0.0F, 1.0F, colour);
    }

    /** Part of an ellipse's edge, in turns clockwise from twelve o'clock. */
    private static void ellipseArc(AWDraw draw, int centreX, int centreY, int radiusX, int radiusY,
                                   float from, float to, int colour) {
        int steps = Math.max(12, (Math.abs(radiusX) + Math.abs(radiusY)) * 5);
        int lastX = Integer.MIN_VALUE;
        int lastY = Integer.MIN_VALUE;
        for (int step = 0; step <= steps; step++) {
            double angle = (from + (to - from) * step / (double) steps) * Math.PI * 2.0D;
            int x = centreX + (int) Math.round(Math.sin(angle) * radiusX);
            int y = centreY - (int) Math.round(Math.cos(angle) * radiusY);
            if (x != lastX || y != lastY) {
                draw.fill(x, y, x + 1, y + 1, colour);
                lastX = x;
                lastY = y;
            }
        }
    }

    /** The ground, as a section drawing shows it: a line, and short strokes under it. */
    private static void ground(AWDraw draw, int left, int y, int width) {
        pen(draw, left, y, left + width - 1, y, INK);
        for (int x = 1; x < width - 3; x += 4) {
            draw.line(left + x, y + 2, left + x + 1, y + 1, GHOST);
        }
    }

    /**
     * An airship from the side: an envelope over a gondola hull, slung on two lines.
     *
     * @param deckY where the hull's deck is
     */
    private static void airship(AWDraw draw, int centreX, int deckY, int width) {
        int radiusX = width / 2;
        int radiusY = Math.max(4, width / 4);
        int envelopeY = deckY - radiusY - 5;
        ellipse(draw, centreX, envelopeY, radiusX, radiusY, INK);
        // The underside of the envelope, shaded, and its seams running fore and aft.
        for (int dy = 1; dy < radiusY; dy++) {
            int half = (int) Math.round(radiusX * Math.sqrt(1.0D - dy * dy / (double) (radiusY * radiusY)));
            hatchSpan(draw, envelopeY + dy, centreX - half + 1, centreX + half, 3, GHOST);
        }
        ellipseArc(draw, centreX, envelopeY, radiusX - 2, radiusY / 2, 0.25F, 0.75F, GHOST);
        // Fins at the tail, which is what makes it a ship and not a cloud.
        int tail = centreX - radiusX;
        draw.line(tail + 2, envelopeY - 1, tail - 3, envelopeY - radiusY, INK);
        draw.line(tail - 3, envelopeY - radiusY, tail - 2, envelopeY - 1, INK);
        draw.line(tail + 2, envelopeY + 1, tail - 3, envelopeY + radiusY, INK);
        draw.line(tail - 3, envelopeY + radiusY, tail - 2, envelopeY + 1, INK);
        int hullWidth = Math.max(10, width / 2);
        draw.line(centreX - hullWidth / 3, envelopeY + radiusY, centreX - hullWidth / 2 + 1, deckY, FADED);
        draw.line(centreX + hullWidth / 3, envelopeY + radiusY, centreX + hullWidth / 2 - 1, deckY, FADED);
        hull(draw, centreX - hullWidth / 2, deckY, hullWidth);
    }

    /** A hull from the side: a deck line, and the curve of the bottom under it, shaded. */
    private static void hull(AWDraw draw, int left, int deckY, int width) {
        int depth = Math.max(3, Math.min(6, width / 6));
        pen(draw, left, deckY, left + width - 1, deckY, INK);
        int lastInset = 0;
        for (int step = 1; step <= depth; step++) {
            int inset = step * step / 3 + 1;
            int y = deckY + step;
            draw.fill(left + inset - 1, y, left + inset, y + 1, INK);
            draw.fill(left + width - inset, y, left + width - inset + 1, y + 1, INK);
            if (inset - lastInset > 1) {
                draw.hLine(left + lastInset, y, inset - lastInset - 1, INK);
                draw.hLine(left + width - inset + 1, y, inset - lastInset - 1, INK);
            }
            hatchSpan(draw, y, left + inset, left + width - inset, 3, GHOST);
            lastInset = inset;
        }
        int bottom = deckY + depth;
        draw.hLine(left + lastInset, bottom, width - lastInset * 2, INK);
    }

    /**
     * A hull seen from above: a long hull pointed at the bow (to the right), its deck shaded.
     */
    private static void hullFromAbove(AWDraw draw, int centreX, int centreY, int length, int beam) {
        int half = length / 2;
        for (int dx = -half; dx <= half; dx++) {
            float along = (dx + half) / (float) length;
            float bow = along > 0.7F ? (1.0F - along) / 0.3F : 1.0F;
            int width = Math.max(0, Math.round(beam / 2.0F * (float) Math.sqrt(Math.max(0.0F, bow))));
            if (width == 0) {
                draw.fill(centreX + dx, centreY, centreX + dx + 1, centreY + 1, INK);
                continue;
            }
            draw.fill(centreX + dx, centreY - width, centreX + dx + 1, centreY - width + 1, INK);
            draw.fill(centreX + dx, centreY + width, centreX + dx + 1, centreY + width + 1, INK);
            for (int dy = -width + 1; dy < width; dy++) {
                if (Math.floorMod(centreX + dx + centreY + dy, 3) == 0) {
                    draw.fill(centreX + dx, centreY + dy, centreX + dx + 1, centreY + dy + 1, GHOST);
                }
            }
        }
        draw.vLine(centreX - half, centreY - beam / 2, beam + 1, INK);
    }

    /**
     * The rift's own edge, painted: a violet wash, inked round, with the heart of it hatched.
     *
     * <p>Deliberately not an ellipse. The rift in this mod arrives like a stone through a window, and a
     * smooth oval is the one shape that would say the opposite - so the profile carries a fixed wobble,
     * a function of the row rather than of a random, so it stays put frame to frame.
     */
    private static void tear(AWDraw draw, int centreX, int centreY, int halfHeight, float scale) {
        tear(draw, centreX, centreY, halfHeight, scale, WASH, VIOLET);
    }

    private static void tear(AWDraw draw, int centreX, int centreY, int halfHeight, float scale,
                             int wash, int edge) {
        if (halfHeight <= 0 || scale <= 0.0F) {
            return;
        }
        for (int dy = -halfHeight; dy <= halfHeight; dy++) {
            float profile = (float) Math.cos(dy / (double) halfHeight * Math.PI / 2.0D);
            int wobble = Math.abs(dy) > 2 ? ((dy * 37) % 5 + 5) % 5 - 2 : 0;
            int half = Math.round(profile * profile * halfHeight * 0.55F * scale) + (int) (wobble * scale);
            if (half <= 0) {
                continue;
            }
            int y = centreY + dy;
            if (half == 1) {
                draw.fill(centreX, y, centreX + 1, y + 1, edge);
                continue;
            }
            draw.fill(centreX - half, y, centreX + half + 1, y + 1, wash);
            draw.fill(centreX - half, y, centreX - half + 1, y + 1, edge);
            draw.fill(centreX + half, y, centreX + half + 1, y + 1, edge);
            if (half > 2) {
                hatchSpan(draw, y, centreX - half / 2, centreX + half / 2 + 1, 2,
                        AWAnim.fade(edge, 0.45F));
            }
        }
    }

    /** A cog, its teeth turned by the clock. */
    private static void cog(AWDraw draw, int centreX, int centreY, int radius, float turn) {
        draw.circle(centreX, centreY, radius, INK);
        draw.circle(centreX, centreY, 2, INK);
        hatchDisc(draw, centreX, centreY, radius - 2, 3, GHOST);
        int teeth = Math.max(6, radius);
        for (int tooth = 0; tooth < teeth; tooth++) {
            double angle = (tooth / (double) teeth + turn) * Math.PI * 2.0D;
            int x = centreX + (int) Math.round(Math.sin(angle) * (radius + 1));
            int y = centreY - (int) Math.round(Math.cos(angle) * (radius + 1));
            draw.fill(x, y, x + 2, y + 2, INK);
        }
    }

    /** A little figure, legs scissoring as it walks. Twelve pixels tall, feet on {@code feetY}. */
    private static void figure(AWDraw draw, int x, int feetY, float stride, int colour) {
        draw.fill(x - 1, feetY - 12, x + 2, feetY - 9, colour);
        draw.vLine(x, feetY - 9, 5, colour);
        int swing = Math.round((float) Math.sin(stride * Math.PI * 2.0D) * 2.0F);
        int spread = Math.max(1, Math.abs(swing));
        draw.line(x, feetY - 4, x - spread, feetY - 1, colour);
        draw.line(x, feetY - 4, x + spread, feetY - 1, colour);
        draw.line(x, feetY - 8, x - 2 - swing / 2, feetY - 5, colour);
        draw.line(x, feetY - 8, x + 2 + swing / 2, feetY - 5, colour);
    }

    /** A small cross, the navigator's mark for "here". */
    private static void cross(AWDraw draw, int x, int y, int reach, int colour) {
        draw.line(x - reach, y - reach, x + reach, y + reach, colour);
        draw.line(x - reach, y + reach, x + reach, y - reach, colour);
    }

    /** A dotted leader from a thing to a small cross, as a sketch is annotated. */
    private static void leader(AWDraw draw, int x0, int y0, int x1, int y1) {
        dashed(draw, x0, y0, x1, y1, 1, 2, 0.0F, FADED);
        cross(draw, x1, y1, 1, INK);
    }

    /** A compass rose, the flourish a navigator puts in the corner of a chart. */
    private static void compassRose(AWDraw draw, int centreX, int centreY, int radius) {
        pen(draw, centreX, centreY - radius, centreX, centreY + radius, INK);
        pen(draw, centreX - radius, centreY, centreX + radius, centreY, INK);
        int diagonal = radius * 2 / 3;
        draw.line(centreX - diagonal, centreY - diagonal, centreX + diagonal, centreY + diagonal, GHOST);
        draw.line(centreX - diagonal, centreY + diagonal, centreX + diagonal, centreY - diagonal, GHOST);
        draw.circle(centreX, centreY, radius / 2, FADED);
        draw.fill(centreX - 1, centreY - radius, centreX + 2, centreY - radius + 2, RED);
    }

    /**
     * Ground seen from above, as a surveyor draws it: contour lines, closer where it is steep.
     *
     * <p>A contour is wherever a smooth height field crosses a level, found by comparing each pixel
     * with its neighbours. {@code rows} stops the drawing part-way down, for a survey still arriving.
     */
    private static void contours(AWDraw draw, int x, int y, int width, int height, float seed, int rows) {
        for (int row = 0; row < Math.min(rows, height); row++) {
            for (int column = 0; column < width; column++) {
                int here = level(column, row, seed);
                if (column + 1 < width && level(column + 1, row, seed) != here
                        || row + 1 < height && level(column, row + 1, seed) != here) {
                    draw.fill(x + column, y + row, x + column + 1, y + row + 1, here < 0 ? FADED : INK);
                }
            }
        }
    }

    private static int level(int x, int y, float seed) {
        double height = Math.sin(x * 0.12D + seed) + Math.cos(y * 0.10D - seed * 0.7D)
                + 0.7D * Math.sin((x + y) * 0.07D + seed * 1.3D);
        return (int) Math.floor(height * 1.7D);
    }

    /** A sheet of paper laid on the page: an outline, and a corner turned over. */
    private static void sheet(AWDraw draw, int x, int y, int width, int height) {
        draw.hLine(x, y, width - 5, INK);
        draw.vLine(x, y, height, INK);
        draw.hLine(x, y + height - 1, width, INK);
        draw.vLine(x + width - 1, y + 5, height - 5, INK);
        draw.line(x + width - 5, y, x + width - 1, y + 4, INK);
        draw.line(x + width - 5, y, x + width - 5, y + 4, FADED);
        draw.hLine(x + width - 5, y + 4, 4, FADED);
    }

    /** A jar standing on the deck: what the siphon and the wellhead's tank are both drawn as. */
    private static void jar(AWDraw draw, int x, int y, int width, int height, float level) {
        int fill = Math.round((height - 4) * AWAnim.clamp(level));
        for (int row = 0; row < fill; row++) {
            int rowY = y + height - 2 - row;
            draw.fill(x + 1, rowY, x + width - 1, rowY + 1, WASH);
            hatchSpan(draw, rowY, x + 1, x + width - 1, 3, VIOLET_FADED);
        }
        if (fill > 0) {
            draw.hLine(x + 1, y + height - 2 - fill, width - 2, VIOLET);
        }
        draw.vLine(x, y + 2, height - 2, INK);
        draw.vLine(x + width - 1, y + 2, height - 2, INK);
        draw.hLine(x, y + height - 1, width, INK);
        draw.hLine(x + 2, y, width - 4, INK);
        draw.fill(x + 1, y + 1, x + 2, y + 2, INK);
        draw.fill(x + width - 2, y + 1, x + width - 1, y + 2, INK);
    }

    /** A block of gate frame, drawn small: an outline with the face hatched. */
    private static void frameBlock(AWDraw draw, int x, int y, int size) {
        draw.outline(x, y, size, size, INK);
        if (size > 3) {
            hatch(draw, x + 1, y + 1, size - 2, size - 2, 2, GHOST);
        }
    }

    /** A gate's ring of frame, laid as blocks that meet square at the corners. */
    private static void ring(AWDraw draw, int centreX, int centreY, int halfWidth, int halfHeight,
                             int block) {
        int across = Math.max(2, halfWidth * 2 / block);
        int down = Math.max(2, halfHeight * 2 / block);
        int left = centreX - across * block / 2;
        int top = centreY - down * block / 2;
        for (int column = 0; column < across; column++) {
            frameBlock(draw, left + column * block, top, block);
            frameBlock(draw, left + column * block, top + (down - 1) * block, block);
        }
        for (int row = 1; row < down - 1; row++) {
            frameBlock(draw, left, top + row * block, block);
            frameBlock(draw, left + (across - 1) * block, top + row * block, block);
        }
    }

    /** What stands in a gate's opening: a violet wash, with ripples running down it. */
    private static void aperture(AWDraw draw, int centreX, int centreY, int halfWidth, int halfHeight,
                                 float ticks, float strength) {
        draw.fill(centreX - halfWidth, centreY - halfHeight, centreX + halfWidth,
                centreY + halfHeight, AWAnim.fade(WASH, strength));
        int period = 6;
        int shift = Math.round(AWAnim.sweep(ticks, 40.0F) * period);
        for (int y = -halfHeight + Math.floorMod(shift, period); y < halfHeight; y += period) {
            for (int x = -halfWidth + 1; x < halfWidth - 1; x += 2) {
                int wave = (int) Math.round(Math.sin((x + ticks * 0.15D) * 0.5D));
                int rowY = centreY + y + wave;
                if (rowY >= centreY - halfHeight && rowY < centreY + halfHeight) {
                    draw.fill(centreX + x, rowY, centreX + x + 1, rowY + 1,
                            AWAnim.fade(VIOLET, 0.6F * strength));
                }
            }
        }
    }

    /** Wraps a drawing surface so nothing lands left of {@code minX} or right of {@code maxX}. */
    private static AWDraw clipX(AWDraw draw, int minX, int maxX) {
        return (left, top, right, bottom, argb) -> {
            int l = Math.max(left, minX);
            int r = Math.min(right, maxX);
            if (r > l) {
                draw.fill(l, top, r, bottom, argb);
            }
        };
    }

    private static int xOn(int centreX, double angle, int radius) {
        return centreX + (int) Math.round(Math.sin(angle) * radius);
    }

    private static int yOn(int centreY, double angle, int radius) {
        return centreY - (int) Math.round(Math.cos(angle) * radius);
    }

    // ================================================================ the sketches

    /** The frontispiece: an airship under a tear in the sky, with the clouds going by. */
    private static void frontispiece(AWDraw draw, int cx, int cy, float ticks) {
        float breath = AWAnim.pulse(ticks, 90.0F);

        // Cloud, drifting through from the left and round again.
        for (int cloud = 0; cloud < 3; cloud++) {
            float along = AWAnim.sweep(ticks + cloud * 140.0F, 420.0F);
            int x = cx - 52 + Math.round(along * 104.0F);
            int y = cy - 20 + cloud * 17;
            for (int puff = 0; puff < 3; puff++) {
                int radius = 3 + (puff == 1 ? 2 : 0);
                ellipseArc(draw, x + (puff - 1) * 6, y, radius, radius, 0.75F, 1.25F, GHOST);
            }
            draw.hLine(x - 9, y + 1, 18, GHOST);
        }

        // The tear, with the cracks it made in the sky round it.
        int tearY = cy - 13;
        for (int spoke = 0; spoke < 8; spoke++) {
            double angle = spoke * Math.PI / 4.0D + 0.3D;
            int reach = 9 + (spoke % 3) * 2 + Math.round(breath * 2.0F);
            double kink = angle + (spoke % 2 == 0 ? 0.25D : -0.25D);
            int midX = xOn(cx, kink, reach / 2 + 3);
            int midY = yOn(tearY, kink, reach / 2);
            draw.line(cx, tearY, midX, midY, FADED);
            draw.line(midX, midY, xOn(cx, angle, reach + 4), yOn(tearY, angle, reach), FADED);
        }
        tear(draw, cx, tearY, 10, 0.95F + 0.25F * breath);

        // The ship, riding up into it.
        int bob = Math.round((float) Math.sin(ticks / 25.0D) * 1.5F);
        airship(draw, cx + 4, cy + 21 + bob, 36);

        compassRose(draw, cx - 56, cy + 19, 6);
        compassRose(draw, cx + 56, cy - 19, 5);
    }

    /** A drive aboard a hull, with the shaft and cog that spin it. */
    private static void drive(AWDraw draw, int cx, int cy, float ticks) {
        int deck = cy + 9;
        hull(draw, cx - 50, deck, 100);

        sketchBox(draw, cx + 2, deck - 20, 20, 20);
        float charge = AWAnim.sweep(ticks, 160.0F);
        tear(draw, cx + 11, deck - 10, 6, 0.4F + 0.6F * charge);

        // Shaft and cog: the cog is what says "rotational force" without a word.
        pen(draw, cx - 13, deck - 11, cx + 2, deck - 11, INK);
        pen(draw, cx - 13, deck - 9, cx + 2, deck - 9, INK);
        cog(draw, cx - 21, deck - 10, 7, ticks / 60.0F);

        leader(draw, cx + 23, deck - 17, cx + 42, deck - 26);
    }

    /** The bow needle, swinging round the four settings and settling on each. */
    private static void bow(AWDraw draw, int cx, int cy, float ticks) {
        int dialX = cx - 14;
        int radius = 18;
        draw.circle(dialX, cy, radius, INK);
        draw.circle(dialX, cy, radius - 3, FADED);
        for (int mark = 0; mark < 16; mark++) {
            double angle = mark * Math.PI / 8.0D;
            int inner = mark % 4 == 0 ? radius - 6 : radius - 4;
            draw.line(xOn(dialX, angle, inner), yOn(cy, angle, inner),
                    xOn(dialX, angle, radius - 3), yOn(cy, angle, radius - 3), mark % 4 == 0 ? INK : GHOST);
        }

        // A quarter turn every four seconds, eased so it swings and settles rather than snapping -
        // which is exactly what the needle on the machine does.
        float phase = AWAnim.sweep(ticks, 320.0F) * 4.0F;
        int from = (int) phase;
        float within = AWAnim.easeOut(Math.min(1.0F, (phase - from) * 2.5F));
        double angle = (from + within) * Math.PI / 2.0D;
        int tipX = xOn(dialX, angle, radius - 6);
        int tipY = yOn(cy, angle, radius - 6);
        int tailX = xOn(dialX, angle + Math.PI, radius - 9);
        int tailY = yOn(cy, angle + Math.PI, radius - 9);
        draw.line(dialX, cy, tailX, tailY, INK);
        draw.line(dialX, cy, tipX, tipY, RED);
        draw.fill(tipX - 1, tipY - 1, tipX + 1, tipY + 1, RED);
        draw.disc(dialX, cy, 1, INK);

        // The nose the needle is being lined up with, and a note to say so.
        hull(draw, cx + 10, cy - 3, 44);
        leader(draw, cx + 53, cy - 4, cx + 60, cy - 15);
    }

    /** A cube of extenders closing round a drive, edge by edge, and turning once it is whole. */
    private static void extender(AWDraw draw, int cx, int cy, float ticks) {
        float cycle = AWAnim.sweep(ticks, 260.0F);
        int size = 26;
        int depth = 8;
        int frontX = cx - size / 2 - depth / 2 - 6;
        int frontY = cy - size / 2 + depth / 2;
        int backX = frontX + depth;
        int backY = frontY - depth;

        // The drive at the heart of it, always there.
        sketchBox(draw, cx - 9, cy - 4, 9, 9);
        tear(draw, cx - 5, cy, 3, 0.8F);

        // Twelve edges, laid one after another, then held whole.
        int[][] edges = {
                {frontX, frontY, frontX + size, frontY}, {frontX, frontY, frontX, frontY + size},
                {frontX, frontY + size, frontX + size, frontY + size}, {frontX + size, frontY, frontX + size, frontY + size},
                {frontX, frontY, backX, backY}, {frontX + size, frontY, backX + size, backY},
                {frontX + size, frontY + size, backX + size, backY + size}, {backX, backY, backX + size, backY},
                {backX + size, backY, backX + size, backY + size}, {backX, backY, backX, backY + size},
                {backX, backY + size, backX + size, backY + size}, {frontX, frontY + size, backX, backY + size}};
        int laid = Math.min(edges.length, (int) (cycle * 1.6F * edges.length));
        for (int edge = 0; edge < edges.length; edge++) {
            int[] e = edges[edge];
            pen(draw, e[0], e[1], e[2], e[3], edge < laid ? (edge >= 9 ? FADED : INK) : GHOST);
        }
        boolean whole = laid == edges.length;
        if (whole) {
            // The right-hand face, shaded, and a shaft into it that now turns the lot.
            for (int row = 1; row < size; row++) {
                hatchSpan(draw, frontY + row, frontX + size + 1, frontX + size + Math.max(1, depth - row / 4), 3, GHOST);
            }
            pen(draw, frontX + size + 4, cy + 2, cx + 38, cy + 2, INK);
            pen(draw, frontX + size + 4, cy + 4, cx + 38, cy + 4, INK);
            cog(draw, cx + 45, cy + 3, 7, ticks / 60.0F);
        } else {
            draw.circle(cx + 45, cy + 3, 7, GHOST);
        }
    }

    /** Two loose sections, each with its bond, tied by a dashed line only while a rift is open. */
    private static void bond(AWDraw draw, int cx, int cy, float ticks) {
        float cycle = AWAnim.sweep(ticks, 240.0F);
        boolean open = cycle > 0.35F && cycle < 0.9F;
        float tearSize = cycle < 0.35F ? 0.0F : cycle < 0.5F ? (cycle - 0.35F) / 0.15F
                : cycle < 0.75F ? 1.0F : cycle < 0.9F ? 1.0F - (cycle - 0.75F) / 0.15F : 0.0F;

        // Loose, each section rides its own swell; bonded, they ride one.
        int bobMain = Math.round((float) Math.sin(ticks / 22.0D) * 1.5F);
        int bobTender = open ? bobMain : Math.round((float) Math.sin(ticks / 15.0D + 1.7D) * 2.0F);
        int mainDeck = cy + 6 + bobMain;
        int tenderDeck = cy + 8 + bobTender;
        hull(draw, cx - 58, mainDeck, 62);
        hull(draw, cx + 12, tenderDeck, 42);

        // The two bonds, tuned alike: the same mark on each.
        int[] bondsX = {cx - 30, cx + 32};
        int[] bondsY = {mainDeck - 4, tenderDeck - 4};
        for (int index = 0; index < 2; index++) {
            int x = bondsX[index];
            int y = bondsY[index];
            draw.outline(x - 2, y - 1, 5, 4, INK);
            draw.fill(x, y - 3, x + 1, y - 1, open ? VIOLET : INK);
        }
        if (open) {
            dashed(draw, bondsX[0], bondsY[0] - 4, bondsX[1], bondsY[1] - 4, 2, 2, ticks * 0.3F, VIOLET);
        }
        if (tearSize > 0.0F) {
            tear(draw, cx + 2, cy - 13, 8, tearSize);
        }
    }

    /** An anchor standing on the ground, marking itself. */
    private static void anchor(AWDraw draw, int cx, int cy, float ticks) {
        int base = cy + 16;
        ground(draw, cx - 44, base, 88);
        sketchBox(draw, cx - 6, base - 14, 12, 14);
        // The lantern on top, beating.
        float beat = AWAnim.pulse(ticks, 50.0F);
        draw.outline(cx - 3, base - 20, 6, 6, INK);
        hatch(draw, cx - 2, base - 19, 4, 4, 2, AWAnim.fade(VIOLET, 0.3F + 0.6F * beat));
        draw.hLine(cx - 4, base - 21, 8, INK);

        // The marker over it: three rings, staggered, each fading as it widens. The largest must
        // finish inside the box or it is drawn over the first line of the words.
        for (int ring = 0; ring < 3; ring++) {
            float phase = AWAnim.sweep(ticks + ring * 30.0F, 90.0F);
            int radius = 3 + Math.round(phase * 9.0F);
            ellipse(draw, cx, base - 28, radius + 2, Math.max(1, radius / 2),
                    AWAnim.fade(VIOLET, 0.9F * (1.0F - phase)));
        }
        leader(draw, cx + 8, base - 8, cx + 30, base - 14);
    }

    /** A table laid out panel by panel, and the survey it draws once whole. */
    private static void chart(AWDraw draw, int cx, int cy, float ticks) {
        float cycle = AWAnim.sweep(ticks, 220.0F);
        float assembled = AWAnim.easeOut(Math.min(1.0F, cycle * 2.0F));
        int cell = 8;
        int originX = cx - 52;
        int originY = cy - 12;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                int scatterX = ((row * 3 + column) * 13 % 17) - 8;
                int scatterY = ((row * 3 + column) * 7 % 11) - 5;
                int x = originX + column * cell + Math.round(scatterX * (1.0F - assembled));
                int y = originY + row * cell + Math.round(scatterY * (1.0F - assembled));
                draw.outline(x, y, cell - 1, cell - 1, INK);
                hatch(draw, x + 1, y + 1, cell - 3, cell - 3, 3, GHOST);
            }
        }

        // The chart the finished table gives: contours arriving, an anchor on it, the course to it.
        int mapX = cx + 2;
        int mapY = cy - 18;
        int size = 36;
        sheet(draw, mapX - 2, mapY - 2, size + 4, size + 4);
        int rows = assembled < 1.0F ? 0 : Math.round(Math.min(1.0F, (cycle - 0.5F) * 4.0F) * size);
        contours(draw, mapX, mapY, size, size, 1.3F, rows);
        if (rows >= size) {
            int ax = mapX + 26;
            int ay = mapY + 10;
            draw.circle(ax, ay, 2, RED);
            dashed(draw, mapX + 4, mapY + size - 5, ax - 2, ay + 2, 2, 2, ticks * 0.2F, RED);
        }
        pen(draw, originX + 27, cy, mapX - 4, cy, GHOST);
    }

    /** Three anchors, and the ink that joins each to one seal. */
    private static void network(AWDraw draw, int cx, int cy, float ticks) {
        int sealX = cx;
        int sealY = cy + 3;
        int[][] anchors = {{cx - 46, cy + 8}, {cx + 46, cy + 8}, {cx, cy - 14}};
        float cycle = AWAnim.sweep(ticks, 300.0F);
        for (int index = 0; index < anchors.length; index++) {
            int x = anchors[index][0];
            int y = anchors[index][1];
            sketchBox(draw, x - 4, y - 5, 8, 10);
            draw.hLine(x - 5, y - 6, 10, INK);
            float reach = AWAnim.clamp(cycle * 4.0F - index);
            int toX = Math.round(AWAnim.lerp(x, sealX, reach));
            int toY = Math.round(AWAnim.lerp(index == 2 ? y + 5 : y, sealY, reach));
            if (reach > 0.0F) {
                pen(draw, x, index == 2 ? y + 5 : y, toX, toY, reach < 1.0F ? FADED : INK);
            }
        }
        // The seal: red wax, with a ribbon under it.
        draw.line(sealX - 3, sealY + 4, sealX - 6, sealY + 11, RED);
        draw.line(sealX + 3, sealY + 4, sealX + 6, sealY + 11, RED);
        draw.disc(sealX, sealY, 5, AWAnim.fade(RED, 0.35F));
        draw.circle(sealX, sealY, 5, RED);
        draw.circle(sealX, sealY, 2, RED);
    }

    /** A hull settling over the ground, with the arrival height measured off beside it. */
    private static void arrival(AWDraw draw, int cx, int cy, float ticks) {
        int groundY = cy + 19;
        ground(draw, cx - 60, groundY, 120);
        float cycle = AWAnim.sweep(ticks, 200.0F);
        float settle = AWAnim.easeOut(Math.min(1.0F, cycle * 1.6F));
        int deck = Math.round(AWAnim.lerp(cy - 14, cy + 1, settle));
        if (cycle < 0.25F) {
            tear(draw, cx - 6, deck - 1, 6, 1.0F - cycle * 4.0F);
        }
        hull(draw, cx - 34, deck, 56);

        // The measure: from the keel to the ground, ticked in blocks.
        int keel = deck + 6;
        int x = cx + 36;
        draw.vLine(x, keel, groundY - keel, INK);
        draw.hLine(x - 2, keel, 5, INK);
        draw.hLine(x - 2, groundY - 1, 5, INK);
        int span = groundY - keel;
        for (int block = 1; block < 6; block++) {
            int tickY = keel + span * block / 6;
            draw.hLine(x + 1, tickY, 2, FADED);
        }
        dashed(draw, cx + 24, keel, x - 3, keel, 1, 2, 0.0F, GHOST);
        // A tree under the landing, which is why it would come in higher, never lower.
        int treeX = cx - 48;
        draw.vLine(treeX, groundY - 4, 4, INK);
        draw.line(treeX - 5, groundY - 4, treeX, groundY - 15, FADED);
        draw.line(treeX + 5, groundY - 4, treeX, groundY - 15, FADED);
        draw.hLine(treeX - 5, groundY - 4, 11, FADED);
        draw.line(treeX - 3, groundY - 9, treeX + 3, groundY - 9, GHOST);
    }

    /** A lever, a wire, and the edge that travels down it into the drive. */
    private static void redstone(AWDraw draw, int cx, int cy, float ticks) {
        int y = cy + 6;
        int leverX = cx - 44;
        int driveX = cx + 22;
        ground(draw, cx - 56, y + 11, 112);

        float cycle = AWAnim.sweep(ticks, 110.0F);
        boolean thrown = cycle > 0.05F && cycle < 0.85F;
        sketchBox(draw, leverX - 6, y + 2, 12, 8);
        pen(draw, leverX, y + 2, leverX + (thrown ? 5 : -5), y - 7, INK);
        draw.disc(leverX + (thrown ? 5 : -5), y - 7, 1, thrown ? RED : INK);

        // The wire, in red ink, and the one pulse on it: an edge, not a level.
        dashed(draw, leverX + 7, y + 6, driveX - 1, y + 6, 3, 2, 0.0F, AWAnim.fade(RED, 0.5F));
        float run = AWAnim.clamp(cycle * 2.0F);
        if (cycle < 0.5F) {
            int head = Math.round(AWAnim.lerp(leverX + 7, driveX - 3, run));
            draw.fill(head - 2, y + 5, head + 2, y + 8, RED);
        }

        sketchBox(draw, driveX, y - 10, 20, 20);
        float awake = cycle > 0.5F ? 0.5F + 0.5F * AWAnim.pulse(ticks, 20.0F) : 0.2F;
        tear(draw, driveX + 9, y, 6, awake);
    }

    /** The throat: rings going by, and the far opening, with the ship holding station in it. */
    private static void corridor(AWDraw draw, int cx, int cy, float ticks) {
        int vanishX = cx + 48;
        tear(draw, vanishX, cy, 8, 0.8F + 0.2F * AWAnim.pulse(ticks, 40.0F));

        // Rings in perspective, coming towards the reader and wrapping round.
        for (int ring = 0; ring < 5; ring++) {
            float phase = AWAnim.sweep(ticks + ring * 36.0F, 180.0F);
            float scale = 0.15F + phase * phase * 0.85F;
            int radiusY = Math.max(2, Math.round(22 * scale));
            int radiusX = Math.max(1, radiusY / 3);
            int x = Math.round(AWAnim.lerp(vanishX, cx - 54, phase));
            ellipse(draw, x, cy, radiusX, radiusY,
                    AWAnim.fade(INK, Math.min(1.0F, phase * 3.0F) * (1.0F - phase * 0.5F)));
        }
        // The walls of the throat, converging on the far end.
        draw.line(cx - 60, cy - 22, vanishX - 6, cy - 5, GHOST);
        draw.line(cx - 60, cy + 22, vanishX - 6, cy + 5, GHOST);

        int bob = Math.round((float) Math.sin(ticks / 30.0D) * 1.5F);
        airship(draw, cx - 10, cy + 9 + bob, 30);
    }

    /** The ship under way, following the heading the needle gives it, its wake behind it. */
    private static void cruise(AWDraw draw, int cx, int cy, float ticks) {
        // The land going by underneath, so the ship can hold the middle of the picture.
        int groundY = cy + 17;
        int scroll = Math.round(ticks * 0.6F);
        for (int x = 0; x < 120; x++) {
            int worldX = x + scroll;
            int height = (int) Math.round(Math.sin(worldX * 0.08D) * 2.0D + Math.sin(worldX * 0.031D) * 2.0D);
            draw.fill(cx - 60 + x, groundY - height, cx - 59 + x, groundY - height + 1, FADED);
        }

        // The ship climbs and dips with the heading; its wake is where it was.
        int shipX = cx + 18;
        for (int trail = 6; trail >= 1; trail--) {
            float then = ticks - trail * 10.0F;
            int y = cy - 2 + Math.round((float) Math.sin(then / 40.0D) * 6.0F);
            int x = shipX - 16 - trail * 7;
            draw.fill(x, y, x + 2, y + 1, AWAnim.fade(INK, 0.15F + 0.1F * (6 - trail)));
        }
        int y = cy - 2 + Math.round((float) Math.sin(ticks / 40.0D) * 6.0F);
        hull(draw, shipX - 15, y, 30);
        draw.triangle(shipX + 22, y + 2, 3, true, INK);

        // The heading, as the bow needle gives it.
        int dialX = cx - 52;
        int dialY = cy - 12;
        draw.circle(dialX, dialY, 8, INK);
        double heading = Math.PI / 2.0D - Math.cos(ticks / 40.0D) * 0.6D;
        draw.line(dialX, dialY, xOn(dialX, heading, 6), yOn(dialY, heading, 6), RED);
        draw.disc(dialX, dialY, 1, INK);
    }

    /** A beacon held up, the line it is sighted along, and the ship arriving where it points. */
    private static void beacon(AWDraw draw, int cx, int cy, float ticks) {
        int groundY = cy + 19;
        ground(draw, cx - 60, groundY, 120);
        float cycle = AWAnim.sweep(ticks, 220.0F);

        // The beacon, in the hand that holds it.
        int bx = cx - 50;
        int by = cy + 2;
        draw.outline(bx - 3, by - 6, 7, 8, INK);
        hatch(draw, bx - 2, by - 5, 5, 6, 2, VIOLET_FADED);
        draw.vLine(bx, by + 2, 8, INK);
        draw.vLine(bx + 1, by + 2, 8, FADED);
        figure(draw, bx - 6, groundY - 1, 0.0F, FADED);

        int targetX = cx + 38;
        int targetY = groundY - 4;
        float sight = AWAnim.clamp(cycle / 0.35F);
        if (cycle < 0.85F) {
            dashed(draw, bx + 4, by - 3, Math.round(AWAnim.lerp(bx + 4, targetX, sight)),
                    Math.round(AWAnim.lerp(by - 3, targetY, sight)), 2, 2, 0.0F, FADED);
        }
        cross(draw, targetX, targetY + 2, 2, RED);

        if (cycle > 0.35F) {
            float open = cycle < 0.5F ? (cycle - 0.35F) / 0.15F : cycle < 0.7F ? 1.0F : 1.0F - (cycle - 0.7F) / 0.2F;
            tear(draw, targetX, cy - 6, 12, Math.max(0.0F, open));
        }
        if (cycle > 0.5F) {
            hull(draw, targetX - 14, cy - 4, 28);
        }
    }

    /** A jagged climb, and the eased one a stabiliser makes of it. */
    private static void stabiliser(AWDraw draw, int cx, int cy, float ticks) {
        int left = cx - 56;
        int bottom = cy + 18;
        int width = 92;
        int height = 34;
        draw.vLine(left, bottom - height, height, INK);
        draw.hLine(left, bottom, width, INK);
        for (int tick = 1; tick < 6; tick++) {
            draw.hLine(left - 2, bottom - tick * height / 6, 2, FADED);
        }

        // What the burners would have done: lurches.
        int lastX = left;
        int lastY = bottom;
        for (int step = 1; step <= 8; step++) {
            int x = left + step * width / 8;
            int y = bottom - Math.round(height * Math.min(1.0F, step / 6.0F)) + (step % 2 == 0 ? 4 : -3);
            draw.line(lastX, lastY, x, Math.max(bottom - height, Math.min(bottom, y)), GHOST);
            lastX = x;
            lastY = Math.max(bottom - height, Math.min(bottom, y));
        }

        // What it does with a stabiliser: the same climb, eased, drawn as the ship flies it.
        float drawn = AWAnim.sweep(ticks, 160.0F);
        int prevY = bottom;
        int headX = left;
        int headY = bottom;
        for (int x = 0; x <= Math.round(width * drawn); x++) {
            float t = x / (float) width;
            float eased = t * t * (3.0F - 2.0F * t);
            int y = bottom - Math.round(height * 0.9F * eased);
            draw.line(left + Math.max(0, x - 1), prevY, left + x, y, INK);
            prevY = y;
            headX = left + x;
            headY = y;
        }
        hull(draw, headX - 7, headY - 7, 14);

        // The stabiliser itself, off to the side, lit by its signal.
        sketchBox(draw, cx + 44, cy - 6, 12, 12);
        draw.disc(cx + 50, cy, 2, AWAnim.fade(RED, 0.4F + 0.5F * AWAnim.pulse(ticks, 30.0F)));
    }

    /** A vent's louvres against a drive, breathing out the heat in puffs. */
    private static void vent(AWDraw draw, int cx, int cy, float ticks) {
        int driveX = cx - 44;
        sketchBox(draw, driveX, cy - 10, 20, 20);
        tear(draw, driveX + 9, cy, 5, 0.6F);

        // The vent against it, louvres slanting out.
        int ventX = driveX + 20;
        draw.outline(ventX, cy - 8, 14, 16, INK);
        for (int louvre = 0; louvre < 4; louvre++) {
            int y = cy - 6 + louvre * 4;
            draw.line(ventX + 2, y + 2, ventX + 11, y, INK);
        }

        // The cooldown going: an arc unwinding twice as fast as it would.
        float left = 1.0F - AWAnim.sweep(ticks, 120.0F);
        draw.circle(driveX + 10, cy - 17, 4, GHOST);
        draw.arc(driveX + 10, cy - 17, 4, 0.0F, left, INK);

        // Steam: puffs leaving the louvres, widening and fading.
        for (int puff = 0; puff < 5; puff++) {
            float life = AWAnim.sweep(ticks + puff * 24.0F, 120.0F);
            int x = ventX + 18 + Math.round(life * 36.0F);
            int y = cy - Math.round(life * 12.0F) + (puff % 2) * 3;
            int radius = 2 + Math.round(life * 4.0F);
            draw.circle(x, y, radius, AWAnim.fade(INK, 0.6F * (1.0F - life)));
        }
    }

    /** A covered button: the glass lifted on its hinge, the press, and the drive it stops. */
    private static void button(AWDraw draw, int cx, int cy, float ticks) {
        float cycle = AWAnim.sweep(ticks, 200.0F);
        int baseX = cx - 36;
        int baseY = cy + 8;
        sketchBox(draw, baseX - 14, baseY, 28, 10);

        // The cover lifts over the first stretch, the button goes down, the cover comes back.
        float lift = cycle < 0.25F ? AWAnim.easeOut(cycle / 0.25F)
                : cycle < 0.7F ? 1.0F : 1.0F - AWAnim.easeOut(Math.min(1.0F, (cycle - 0.7F) / 0.2F));
        boolean pressed = cycle > 0.35F && cycle < 0.5F;
        int dome = pressed ? 2 : 0;
        draw.disc(baseX, baseY - 2 + dome, 5, AWAnim.fade(RED, 0.35F));
        ellipseArc(draw, baseX, baseY - 2 + dome, 5, 4, 0.75F, 1.25F, RED);
        draw.hLine(baseX - 5, baseY - 1, 11, RED);

        double angle = -lift * Math.PI * 0.6D;
        int hingeX = baseX - 12;
        int hingeY = baseY - 1;
        int length = 24;
        int tipX = hingeX + (int) Math.round(Math.cos(angle) * length);
        int tipY = hingeY + (int) Math.round(Math.sin(angle) * length);
        draw.line(hingeX, hingeY, tipX, tipY, INK);
        int lipX = tipX + (int) Math.round(Math.sin(angle) * 5);
        int lipY = tipY - (int) Math.round(Math.cos(angle) * 5);
        draw.line(tipX, tipY, lipX, lipY, INK);
        draw.line(hingeX + (int) Math.round(Math.cos(angle) * 3), hingeY + (int) Math.round(Math.sin(angle) * 3),
                lipX - (int) Math.round(Math.cos(angle) * 3), lipY - (int) Math.round(Math.sin(angle) * 3), GHOST);
        draw.disc(hingeX, hingeY, 1, INK);

        // The drive it is bound to: warping until the press, then empty.
        int driveX = cx + 22;
        sketchBox(draw, driveX, cy - 10, 20, 20);
        if (cycle < 0.4F) {
            tear(draw, driveX + 9, cy, 6, 0.8F + 0.2F * AWAnim.pulse(ticks, 15.0F));
        } else {
            cross(draw, driveX + 9, cy, 3, RED);
        }
        dashed(draw, baseX + 15, baseY + 4, driveX - 2, cy + 4, 2, 3, 0.0F, GHOST);
    }

    /** Rings spreading from an arrival, and the signal ladder they light - higher the nearer. */
    private static void detector(AWDraw draw, int cx, int cy, float ticks) {
        int boxX = cx - 42;
        sketchBox(draw, boxX, cy - 6, 14, 14);
        draw.disc(boxX + 6, cy + 1, 2, FADED);

        float cycle = AWAnim.sweep(ticks, 270.0F);
        int arrival = (int) (cycle * 3.0F);
        float within = cycle * 3.0F - arrival;
        int[] distances = {16, 52, 34};
        int arrivalX = boxX + 14 + distances[arrival];
        int arrivalY = cy - 2;
        if (within < 0.3F) {
            tear(draw, arrivalX, arrivalY, 6, 1.0F - within / 0.3F);
        }
        for (int ripple = 0; ripple < 2; ripple++) {
            float spread = AWAnim.clamp(within * 1.6F - ripple * 0.25F);
            if (spread > 0.0F && spread < 1.0F) {
                draw.circle(arrivalX, arrivalY, 2 + Math.round(spread * 12.0F),
                        AWAnim.fade(VIOLET, 1.0F - spread));
            }
        }

        // The ladder: fifteen at the box, one at the edge of its reach.
        int rungs = 8;
        int lit = within > 0.2F && within < 0.85F ? Math.max(1, rungs - distances[arrival] * rungs / 60) : 0;
        int ladderX = cx - 60;
        for (int rung = 0; rung < rungs; rung++) {
            int y = cy + 18 - rung * 4;
            draw.hLine(ladderX, y, 6, rung < lit ? RED : GHOST);
        }
        draw.vLine(ladderX - 1, cy - 11, 30, FADED);
        draw.vLine(ladderX + 6, cy - 11, 30, FADED);
    }

    /** The probe's dial, sweeping a bearing, and the survey coming back as contours. */
    private static void probe(AWDraw draw, int cx, int cy, float ticks) {
        int dialX = cx - 28;
        int radius = 18;
        draw.circle(dialX, cy, radius, INK);
        for (int bearing = 0; bearing < 8; bearing++) {
            double angle = bearing * Math.PI / 4.0D;
            draw.line(xOn(dialX, angle, radius - 4), yOn(cy, angle, radius - 4),
                    xOn(dialX, angle, radius - 1), yOn(cy, angle, radius - 1), INK);
        }
        float cycle = AWAnim.sweep(ticks, 160.0F);
        double sweep = cycle * Math.PI * 2.0D;
        draw.arc(dialX, cy, radius - 6, 0.0F, cycle, FADED);
        draw.line(dialX, cy, xOn(dialX, sweep, radius - 3), yOn(cy, sweep, radius - 3), RED);
        draw.disc(dialX, cy, 1, INK);

        int mapX = cx + 8;
        int mapY = cy - 18;
        int size = 36;
        sheet(draw, mapX - 2, mapY - 2, size + 4, size + 4);
        int arrived = Math.round(cycle * size);
        contours(draw, mapX, mapY, size, size, 2.4F, arrived);
        if (arrived < size) {
            dashed(draw, mapX, mapY + arrived, mapX + size - 1, mapY + arrived, 2, 2, ticks * 0.5F, VIOLET);
        }
        dashed(draw, dialX + radius + 2, cy, mapX - 4, cy, 2, 2, ticks * 0.3F, GHOST);
    }

    /** A fix: a place known by its survey rather than by a block somebody carried there. */
    private static void fix(AWDraw draw, int cx, int cy, float ticks) {
        int size = 40;
        int mapX = cx - size / 2 + 4;
        int mapY = cy - size / 2;
        sheet(draw, mapX - 2, mapY - 1, size + 4, size + 2);
        contours(draw, mapX, mapY + 1, size, size - 2, 3.7F, size);

        int markX = mapX + size * 2 / 3;
        int markY = mapY + size / 3;
        float beat = AWAnim.pulse(ticks, 45.0F);
        cross(draw, markX, markY, 2 + Math.round(beat), RED);
        draw.circle(markX, markY, 5, AWAnim.fade(RED, 0.5F + 0.4F * beat));

        // No anchor at the far end: the dashed run out to it is the only thing joining them.
        dashed(draw, cx - 56, markY + 12, markX - 4, markY + 4, 2, 3, ticks * 0.25F, INK);
        draw.circle(cx - 57, markY + 12, 2, INK);
        compassRose(draw, cx + 50, cy - 10, 8);
    }

    /** A ring of frame with an aperture standing in it. */
    private static void gate(AWDraw draw, int cx, int cy, float ticks) {
        ground(draw, cx - 40, cy + 19, 80);
        ring(draw, cx, cy - 1, 20, 20, 4);
        aperture(draw, cx, cy - 1, 16, 16, ticks, 1.0F);
        leader(draw, cx + 22, cy - 12, cx + 44, cy - 20);
        leader(draw, cx - 22, cy + 10, cx - 44, cy + 4);
    }

    /** Two gates of different sizes, and a traveller walking in one and out of the other. */
    private static void gatePair(AWDraw draw, int cx, int cy, float ticks) {
        int leftX = cx - 30;
        int rightX = cx + 36;
        int groundY = cy + 19;
        ground(draw, cx - 62, groundY, 124);
        ring(draw, leftX, cy + 1, 15, 18, 3);
        aperture(draw, leftX, cy + 1, 12, 15, ticks, 1.0F);
        ring(draw, rightX, cy + 7, 10, 12, 3);
        aperture(draw, rightX, cy + 7, 7, 9, ticks, 1.0F);

        float cycle = AWAnim.sweep(ticks, 140.0F);
        if (cycle < 0.45F) {
            float run = cycle / 0.45F;
            int x = Math.round(AWAnim.lerp(leftX - 34, leftX - 2, run));
            figure(clipX(draw, Integer.MIN_VALUE, leftX), x, groundY - 1, run * 4.0F, INK);
        } else if (cycle > 0.55F) {
            float run = (cycle - 0.55F) / 0.45F;
            int x = Math.round(AWAnim.lerp(rightX - 2, rightX + 22, run));
            figure(clipX(draw, rightX, Integer.MAX_VALUE), x, groundY - 1, run * 3.0F, INK);
        }
    }

    /** A traveller held in the veil for the passage, and let go at the far gate. */
    private static void passage(AWDraw draw, int cx, int cy, float ticks) {
        int groundY = cy + 19;
        ground(draw, cx - 62, groundY, 124);
        int nearX = cx - 40;
        int farX = cx + 40;
        ring(draw, nearX, cy + 3, 11, 15, 3);
        aperture(draw, nearX, cy + 3, 8, 12, ticks, 0.8F);
        ring(draw, farX, cy + 3, 11, 15, 3);
        aperture(draw, farX, cy + 3, 8, 12, ticks, 0.8F);

        float cycle = AWAnim.sweep(ticks, 220.0F);
        if (cycle < 0.25F) {
            float run = cycle / 0.25F;
            int x = Math.round(AWAnim.lerp(nearX - 22, nearX - 1, run));
            figure(clipX(draw, Integer.MIN_VALUE, nearX), x, groundY - 1, run * 3.0F, INK);
        } else if (cycle < 0.75F) {
            // Held at the far gate inside the veil, which turns while the sand runs.
            float held = (cycle - 0.25F) / 0.5F;
            figure(draw, farX - 1, groundY - 1, 0.0F, FADED);
            for (int band = 0; band < 3; band++) {
                double turn = ticks / 18.0D + band * 2.1D;
                int radiusX = 7 + band * 2;
                int radiusY = 10 + band;
                ellipseArc(draw, farX, cy + 3, radiusX, radiusY,
                        (float) (turn / (Math.PI * 2.0D)), (float) (turn / (Math.PI * 2.0D)) + 0.4F, VIOLET);
            }
            hourglass(draw, cx, cy - 6, held);
        } else {
            float run = (cycle - 0.75F) / 0.25F;
            int x = Math.round(AWAnim.lerp(farX + 1, farX + 20, run));
            figure(clipX(draw, farX, Integer.MAX_VALUE), x, groundY - 1, run * 3.0F, INK);
            hourglass(draw, cx, cy - 6, 1.0F);
        }
    }

    private static void hourglass(AWDraw draw, int x, int y, float run) {
        draw.hLine(x - 5, y - 9, 11, INK);
        draw.hLine(x - 5, y + 9, 11, INK);
        draw.line(x - 4, y - 8, x, y, INK);
        draw.line(x + 4, y - 8, x, y, INK);
        draw.line(x - 4, y + 8, x, y, INK);
        draw.line(x + 4, y + 8, x, y, INK);
        int top = Math.round(6 * (1.0F - run));
        for (int row = 0; row < top; row++) {
            int half = Math.max(0, (row + 1) / 2);
            draw.hLine(x - half, y - 1 - row, half * 2 + 1, FADED);
        }
        int bottom = Math.round(6 * run);
        for (int row = 0; row < bottom; row++) {
            int half = 3 - row / 2;
            draw.hLine(x - half, y + 7 - row, half * 2 + 1, FADED);
        }
    }

    /** A carriage running into one gate on its track and out of another. */
    private static void train(AWDraw draw, int cx, int cy, float ticks) {
        int railY = cy + 16;
        for (int x = cx - 62; x < cx + 62; x += 4) {
            draw.vLine(x, railY - 1, 4, GHOST);
        }
        pen(draw, cx - 62, railY, cx + 61, railY, INK);
        pen(draw, cx - 62, railY + 2, cx + 61, railY + 2, FADED);

        int nearX = cx - 16;
        int farX = cx + 26;
        ring(draw, nearX, cy + 2, 8, 17, 3);
        aperture(draw, nearX, cy + 2, 5, 14, ticks, 0.8F);
        ring(draw, farX, cy + 2, 8, 17, 3);
        aperture(draw, farX, cy + 2, 5, 14, ticks, 0.8F);

        // One carriage: into the near ring from the left, out of the far one to the right.
        float cycle = AWAnim.sweep(ticks, 200.0F);
        int length = 22;
        if (cycle < 0.5F) {
            int front = Math.round(AWAnim.lerp(cx - 60, nearX + length, cycle / 0.5F));
            carriage(clipX(draw, cx - 62, nearX - 4), front - length, railY, length, ticks);
        } else {
            int back = Math.round(AWAnim.lerp(farX - length, cx + 62 - length, (cycle - 0.5F) / 0.5F));
            carriage(clipX(draw, farX + 4, cx + 62), back, railY, length, ticks);
        }
    }

    private static void carriage(AWDraw draw, int x, int railY, int length, float ticks) {
        draw.outline(x, railY - 14, length, 10, INK);
        hatch(draw, x + 1, railY - 13, length - 2, 8, 3, GHOST);
        draw.outline(x + 3, railY - 12, 5, 4, INK);
        draw.outline(x + length - 8, railY - 12, 5, 4, INK);
        for (int wheel = 0; wheel < 2; wheel++) {
            int wx = x + 5 + wheel * (length - 10);
            draw.circle(wx, railY - 3, 2, INK);
            double spoke = ticks / 4.0D;
            draw.fill(xOn(wx, spoke, 1), yOn(railY - 3, spoke, 1), xOn(wx, spoke, 1) + 1, yOn(railY - 3, spoke, 1) + 1, INK);
        }
    }

    /** The plotter's dish, its near tear, the arc to the far one, and the far one opening late. */
    private static void plotter(AWDraw draw, int cx, int cy, float ticks) {
        int groundY = cy + 19;
        ground(draw, cx - 62, groundY, 124);

        // The dish on its turntable, its ball spinning at the focus.
        int dishX = cx - 50;
        int dishY = cy + 4;
        ellipseArc(draw, dishX, dishY, 6, 12, 0.5F, 1.0F, INK);
        draw.line(dishX, dishY + 1, dishX, groundY - 2, INK);
        draw.hLine(dishX - 5, groundY - 2, 11, INK);
        hatch(draw, dishX - 4, groundY - 1 - 1, 9, 1, 2, FADED);
        int ballX = dishX + 6;
        draw.circle(ballX, dishY, 2, INK);
        double spin = ticks / 8.0D;
        draw.fill(xOn(ballX, spin, 2), yOn(dishY, spin, 2), xOn(ballX, spin, 2) + 1, yOn(dishY, spin, 2) + 1, RED);

        int nearX = cx - 28;
        int farX = cx + 46;
        tear(draw, nearX, dishY, 10, 0.9F);

        // The way between them, and whatever is going along it.
        float cycle = AWAnim.sweep(ticks, 180.0F);
        int apexY = cy - 19;
        int steps = 40;
        for (int step = 0; step < steps; step += 2) {
            float t = step / (float) steps;
            int x = Math.round(AWAnim.lerp(nearX, farX, t));
            int y = Math.round(AWAnim.lerp(dishY, groundY - 8, t) - (float) Math.sin(t * Math.PI) * (dishY - apexY));
            draw.fill(x, y, x + 1, y + 1, GHOST);
        }
        float t = cycle;
        int x = Math.round(AWAnim.lerp(nearX, farX, t));
        int y = Math.round(AWAnim.lerp(dishY, groundY - 8, t) - (float) Math.sin(t * Math.PI) * (dishY - apexY));
        hull(draw, x - 5, y - 2, 10);

        // The far end opens only as something is about to come through.
        float near = AWAnim.clamp((cycle - 0.65F) / 0.25F);
        if (near > 0.0F) {
            tear(draw, farX, groundY - 8, 9, near);
        } else {
            cross(draw, farX, groundY - 8, 2, FADED);
        }
    }

    /** A ward's field over the ground, turning an incoming rift aside to its rim. */
    private static void ward(AWDraw draw, int cx, int cy, float ticks) {
        int groundY = cy + 19;
        ground(draw, cx - 62, groundY, 124);

        // The totem: three stones stacked, hanging apart while the field stands.
        float hum = AWAnim.pulse(ticks, 60.0F);
        for (int stone = 0; stone < 3; stone++) {
            int width = 10 - stone * 2;
            int y = groundY - 6 - stone * 6 - Math.round(stone * hum);
            draw.outline(cx - width / 2, y, width, 5, INK);
            hatch(draw, cx - width / 2 + 1, y + 1, width - 2, 3, 2, GHOST);
        }

        // The field: a dashed dome.
        int radiusX = 50;
        int radiusY = 34;
        int steps = 60;
        for (int step = 0; step < steps; step++) {
            if ((step + Math.round(ticks / 6.0F)) % 3 == 0) {
                continue;
            }
            double angle = -Math.PI / 2.0D + step / (double) steps * Math.PI;
            int x = cx + (int) Math.round(Math.sin(angle) * radiusX);
            int y = groundY - 1 - (int) Math.round(Math.cos(angle) * radiusY);
            draw.fill(x, y, x + 1, y + 1, VIOLET_FADED);
        }

        // An arrival aimed at the middle, meeting the dome, and slid down it to the rim.
        float cycle = AWAnim.sweep(ticks, 200.0F);
        double contact = -Math.PI / 4.0D;
        int contactX = cx + (int) Math.round(Math.sin(contact) * radiusX);
        int contactY = groundY - 1 - (int) Math.round(Math.cos(contact) * radiusY);
        int startX = cx - 62;
        int startY = cy - 21;
        int headX;
        int headY;
        if (cycle < 0.4F) {
            float run = cycle / 0.4F;
            headX = Math.round(AWAnim.lerp(startX, contactX, run));
            headY = Math.round(AWAnim.lerp(startY, contactY, run));
            dashed(draw, startX, startY, headX, headY, 2, 2, 0.0F, RED);
            dashed(draw, headX, headY, cx, groundY - 10, 1, 3, 0.0F, GHOST);
        } else {
            float slide = AWAnim.easeOut(AWAnim.clamp((cycle - 0.4F) / 0.3F));
            double angle = AWAnim.lerp((float) contact, (float) (-Math.PI / 2.0D), slide);
            headX = cx + (int) Math.round(Math.sin(angle) * radiusX);
            headY = groundY - 1 - (int) Math.round(Math.cos(angle) * radiusY);
            dashed(draw, startX, startY, contactX, contactY, 2, 2, 0.0F, AWAnim.fade(RED, 0.4F));
        }
        if (cycle > 0.7F) {
            tear(draw, cx - radiusX - 2, groundY - 8, 6, 1.0F - (cycle - 0.7F) / 0.3F);
            hull(draw, cx - radiusX - 10, groundY - 10, 14);
        } else {
            draw.disc(headX, headY, 2, RED);
        }
    }

    /** A slip marked out from above by its bollard, and a hull easing into it. */
    private static void berth(AWDraw draw, int cx, int cy, float ticks) {
        int slipX = cx - 6;
        int slipY = cy - 15;
        int slipW = 56;
        int slipH = 30;
        dashed(draw, slipX, slipY, slipX + slipW, slipY, 3, 2, 0.0F, INK);
        dashed(draw, slipX, slipY + slipH, slipX + slipW, slipY + slipH, 3, 2, 0.0F, INK);
        dashed(draw, slipX + slipW, slipY, slipX + slipW, slipY + slipH, 3, 2, 0.0F, INK);
        draw.outline(slipX + 3, slipY + 3, slipW - 5, slipH - 5, GHOST);

        // The bollard at its corner.
        draw.disc(slipX - 2, slipY - 2, 3, AWAnim.fade(INK, 0.3F));
        draw.circle(slipX - 2, slipY - 2, 3, INK);
        draw.disc(slipX - 2, slipY - 2, 1, INK);

        // The lane in, and the ship drawn in along it.
        dashed(draw, cx - 62, cy, slipX - 2, cy, 1, 3, ticks * 0.2F, GHOST);
        float cycle = AWAnim.sweep(ticks, 220.0F);
        float inbound = AWAnim.easeInOut(AWAnim.clamp(cycle / 0.7F));
        int shipX = Math.round(AWAnim.lerp(cx - 40, slipX + slipW / 2, inbound));
        hullFromAbove(draw, shipX, cy, 40, 14);
        if (inbound >= 1.0F) {
            // Held: the lines out to the bollard.
            draw.line(shipX - 20, cy - 4, slipX - 1, slipY - 1, FADED);
        }
    }

    /** The siphon filling a step at a time, each time the ship comes out of a rift. */
    private static void siphon(AWDraw draw, int cx, int cy, float ticks) {
        int deck = cy + 14;
        hull(draw, cx - 42, deck, 84);
        float cycle = AWAnim.sweep(ticks, 240.0F);
        int catches = (int) (cycle * 5.0F);
        jar(draw, cx + 4, deck - 28, 18, 28, catches / 5.0F + 0.05F);
        for (int bubble = 0; bubble < 3; bubble++) {
            float rise = AWAnim.sweep(ticks + bubble * 40.0F, 100.0F);
            int level = Math.round((28 - 4) * (catches / 5.0F + 0.05F));
            if (level > 4) {
                draw.circle(cx + 8 + bubble * 5, deck - 3 - Math.round(rise * (level - 2)), 1,
                        AWAnim.fade(INK, 0.6F * (1.0F - rise)));
            }
        }
        // The arrival that just paid it: a rift closing over behind the ship.
        float arrival = (cycle * 5.0F) % 1.0F;
        if (arrival < 0.45F) {
            tear(draw, cx - 34, cy - 6, 12, 1.0F - arrival / 0.45F);
        }
        leader(draw, cx + 23, deck - 20, cx + 44, deck - 26);
    }

    /** Two chutes, and an item making the jump between them by going into one and out of the other. */
    private static void chute(AWDraw draw, int cx, int cy, float ticks) {
        int leftX = cx - 46;
        int rightX = cx + 24;
        int bob = Math.round((float) Math.sin(ticks / 25.0D) * 1.5F);
        ground(draw, cx - 62, cy + 19, 50);
        hopper(draw, leftX, cy + 2);
        hull(draw, rightX - 14, cy + 12 + bob, 42);
        hopper(draw, rightX, cy - 2 + bob);

        float cycle = AWAnim.sweep(ticks, 100.0F);
        boolean sending = cycle < 0.5F;
        float run = (sending ? cycle : cycle - 0.5F) * 2.0F;
        tear(draw, leftX + 18, cy + 2, 5, sending ? 0.9F : 0.4F);
        tear(draw, rightX - 4, cy - 2 + bob, 5, sending ? 0.4F : 0.9F);

        int x = sending
                ? Math.round(AWAnim.lerp(leftX + 3, leftX + 16, run))
                : Math.round(AWAnim.lerp(rightX - 4, rightX + 12, run));
        int y = sending ? cy - 6 : cy - 13 + bob;
        draw.outline(x, y, 4, 4, INK);
        hatch(draw, x + 1, y + 1, 2, 2, 2, FADED);
    }

    private static void hopper(AWDraw draw, int x, int y) {
        draw.outline(x, y - 4, 14, 14, INK);
        draw.line(x - 2, y - 8, x, y - 4, INK);
        draw.line(x + 15, y - 8, x + 13, y - 4, INK);
        draw.hLine(x - 2, y - 8, 18, INK);
        hatch(draw, x + 9, y - 3, 4, 12, 3, GHOST);
    }

    /** Swatches of colour, a choice going round them, and the tear taking the one picked. */
    private static void modulator(AWDraw draw, int cx, int cy, float ticks) {
        int[] swatches = {
                0xFF_8E_2E_20, 0xFF_B0_6A_28, 0xFF_B8_9A_3A, 0xFF_5E_7A_2E,
                0xFF_2E_6A_5A, 0xFF_2E_5A_8A, 0xFF_3A_3A_8A, 0xFF_6D_36_96,
                0xFF_8A_3A_7A, 0xFF_9A_5A_5A, 0xFF_6A_4A_2A, 0xFF_4A_4A_4A,
                0xFF_7A_7A_6A, 0xFF_4A_6A_7A, 0xFF_7A_5A_8A, 0xFF_2A_2A_2A};
        int gridX = cx - 54;
        int gridY = cy - 14;
        int cell = 7;
        int picked = ((int) (ticks / 50.0F)) % swatches.length;
        for (int index = 0; index < swatches.length; index++) {
            int x = gridX + (index % 4) * cell;
            int y = gridY + (index / 4) * cell;
            draw.fill(x + 1, y + 1, x + cell - 1, y + cell - 1, AWAnim.fade(swatches[index], 0.4F));
            draw.outline(x, y, cell, cell, index == picked ? INK : GHOST);
        }
        int px = gridX + (picked % 4) * cell;
        int py = gridY + (picked / 4) * cell;
        draw.outline(px - 1, py - 1, cell + 2, cell + 2, INK);

        // The drive with the modulator bolted to it, and the rift it opens, in the colour chosen.
        sketchBox(draw, cx - 8, cy + 2, 14, 14);
        draw.outline(cx - 8, cy - 7, 14, 8, INK);
        hatch(draw, cx - 7, cy - 6, 12, 6, 2, AWAnim.fade(swatches[picked], 0.6F));
        dashed(draw, gridX + cell * 4 + 2, py + cell / 2, cx - 10, cy - 3, 1, 2, 0.0F, GHOST);

        int colour = swatches[picked];
        tear(draw, cx + 36, cy, 18, 0.9F + 0.1F * AWAnim.pulse(ticks, 60.0F),
                AWAnim.fade(colour, 0.35F), colour);
    }

    /** Escorts sliding into their slots behind a flagship, and humming in tune once there. */
    private static void flotilla(AWDraw draw, int cx, int cy, float ticks) {
        int flagX = cx + 32;
        int flagY = cy - 4;
        hull(draw, flagX - 14, flagY, 28);
        draw.vLine(flagX, flagY - 7, 7, INK);
        draw.fill(flagX + 1, flagY - 7, flagX + 5, flagY - 4, RED);

        float cycle = AWAnim.sweep(ticks, 240.0F);
        int[][] slots = {{cx - 6, cy - 14}, {cx - 6, cy + 9}, {cx - 38, cy - 3}};
        int[][] starts = {{cx - 50, cy - 18}, {cx - 58, cy + 12}, {cx - 64, cy - 8}};
        for (int index = 0; index < slots.length; index++) {
            int sx = slots[index][0];
            int sy = slots[index][1];
            dashed(draw, sx - 11, sy - 2, sx + 11, sy - 2, 2, 2, 0.0F, GHOST);
            dashed(draw, sx - 11, sy + 6, sx + 11, sy + 6, 2, 2, 0.0F, GHOST);
            float arrive = AWAnim.easeOut(AWAnim.clamp(cycle * 2.0F - index * 0.3F));
            int x = Math.round(AWAnim.lerp(starts[index][0] + 11, sx, arrive));
            int y = Math.round(AWAnim.lerp(starts[index][1], sy, arrive));
            hull(clipX(draw, cx - 66, cx + 66), x - 10, y, 20);
            if (arrive >= 1.0F && cycle > 0.65F) {
                // In tune: a wavering line to the flagship.
                for (int step = 0; step < 6; step++) {
                    int hx = x + 12 + step * (flagX - 16 - x - 12) / 6;
                    int hy = y + 2 + (int) Math.round(Math.sin(step + ticks / 6.0D)) + (flagY - y) * step / 6;
                    draw.fill(hx, hy, hx + 2, hy + 1, VIOLET_FADED);
                }
            }
        }
    }

    /**
     * The goggles, and what is on the other side of them.
     *
     * <p>The tear is drawn inside the lenses and nowhere else, which is the whole idea stated as a
     * picture: without them there is nothing there to see.
     */
    private static void goggles(AWDraw draw, int cx, int cy, float ticks) {
        int lens = 12;
        int span = 16;
        draw.line(cx - 62, cy + 3, cx - span - lens, cy - 1, INK);
        draw.line(cx - 62, cy + 6, cx - span - lens, cy + 2, FADED);
        draw.line(cx + span + lens, cy - 1, cx + 61, cy + 3, INK);
        draw.line(cx + span + lens, cy + 2, cx + 61, cy + 6, FADED);
        ellipseArc(draw, cx, cy - 1, span - lens + 2, 3, 0.75F, 1.25F, INK);

        for (int side = -1; side <= 1; side += 2) {
            int eye = cx + side * span;
            tear(draw, eye, cy, 7, 0.55F + 0.15F * AWAnim.pulse(ticks + side * 20.0F, 70.0F));
            float spark = AWAnim.sweep(ticks + side * 40.0F, 120.0F);
            int sparkX = eye + Math.round((spark - 0.5F) * 12.0F);
            draw.fill(sparkX, cy - 6, sparkX + 1, cy - 5, AWAnim.fade(VIOLET, 1.0F - spark));
            draw.circle(eye, cy, lens, INK);
            draw.circle(eye, cy, lens - 2, FADED);
            ellipseArc(draw, eye, cy, lens - 4, lens - 4, 0.80F, 0.95F, GHOST);
        }
        // Outside the lenses, nothing: the same ground with no tear on it.
        draw.hLine(cx - 60, cy + 16, 30, GHOST);
        draw.hLine(cx + 30, cy + 16, 30, GHOST);
    }

    /** A fissure in the wreck of a ring, emptying into a siphon standing beside it. */
    private static void fissure(AWDraw draw, int cx, int cy, float ticks) {
        float cycle = AWAnim.sweep(ticks, 240.0F);
        float left = cycle < 0.2F ? 1.0F : cycle > 0.9F ? 0.0F : 1.0F - (cycle - 0.2F) / 0.7F;
        int tearX = cx - 24;
        ground(draw, cx - 56, cy + 20, 112);

        for (int step = 0; step < 22; step++) {
            float turn = step / 22.0F;
            if (turn > 0.30F && turn < 0.50F) {
                continue;
            }
            double angle = turn * Math.PI * 2.0D;
            frameBlock(draw, tearX + (int) Math.round(Math.sin(angle) * 16) - 1,
                    cy + (int) Math.round(Math.cos(angle) * 16) - 1, 3);
        }
        // Broken pieces of it, lying where they fell.
        frameBlock(draw, tearX + 20, cy + 17, 3);
        frameBlock(draw, tearX + 25, cy + 16, 3);

        if (left > 0.0F) {
            tear(draw, tearX, cy, Math.max(2, Math.round(12 * left)), 0.6F + 0.5F * left);
        } else {
            // Sealed: what is left is the heart.
            draw.disc(tearX, cy, 2, VIOLET);
            draw.circle(tearX, cy, 4, VIOLET_FADED);
        }

        jar(draw, cx + 24, cy - 2, 16, 22, 1.0F - left);
        if (left > 0.0F && left < 1.0F) {
            for (int dash = 0; dash < 4; dash++) {
                float along = AWAnim.sweep(ticks + dash * 15.0F, 60.0F);
                int x = Math.round(AWAnim.lerp(tearX + 10, cx + 22, along));
                draw.fill(x, cy + 2, x + 3, cy + 3, AWAnim.fade(VIOLET, 1.0F - Math.abs(along - 0.5F)));
            }
        }
    }

    /** A wellhead's frame round a held fissure, fed from the top and piped off at the side. */
    private static void wellhead(AWDraw draw, int cx, int cy, float ticks) {
        int size = 26;
        int depth = 8;
        int fx = cx - 36;
        int fy = cy - 8;
        int bx = fx + depth;
        int by = fy - depth;

        // The glass faces: a glint or two, and the fissure seen through them.
        tear(draw, fx + size / 2 + depth / 2, fy + size / 2 - depth / 2, 9,
                0.8F + 0.2F * AWAnim.pulse(ticks, 50.0F));
        draw.line(fx + 4, fy + 8, fx + 9, fy + 3, GHOST);
        draw.line(fx + 6, fy + 10, fx + 11, fy + 5, GHOST);

        // The casing edges, drawn heavy.
        int[][] edges = {
                {fx, fy, fx + size, fy}, {fx, fy, fx, fy + size}, {fx, fy + size, fx + size, fy + size},
                {fx + size, fy, fx + size, fy + size}, {fx, fy, bx, by}, {fx + size, fy, bx + size, by},
                {fx + size, fy + size, bx + size, by + size}, {bx, by, bx + size, by},
                {bx + size, by, bx + size, by + size}};
        for (int[] e : edges) {
            pen(draw, e[0], e[1], e[2], e[3], INK);
            pen(draw, e[0] + 1, e[1] + 1, e[2] + 1, e[3] + 1, FADED);
        }
        dashed(draw, bx, by, bx, by + size, 2, 2, 0.0F, GHOST);
        dashed(draw, bx, by + size, bx + size, by + size, 2, 2, 0.0F, GHOST);
        dashed(draw, fx, fy + size, bx, by + size, 2, 2, 0.0F, GHOST);

        // The collar on the front face, with its crystal.
        int collarX = fx + size / 2;
        int collarY = fy + size / 2 + 4;
        draw.outline(collarX - 4, collarY - 3, 8, 7, INK);
        draw.line(collarX, collarY - 2, collarX - 2, collarY, VIOLET);
        draw.line(collarX, collarY - 2, collarX + 2, collarY, VIOLET);
        draw.line(collarX - 2, collarY, collarX, collarY + 2, VIOLET);
        draw.line(collarX + 2, collarY, collarX, collarY + 2, VIOLET);

        // A block fed in through the top.
        float drop = AWAnim.sweep(ticks, 80.0F);
        int blockY = by - 5 + Math.round(drop * 7.0F);
        if (drop < 0.8F) {
            draw.outline(bx + size / 2 - 5, blockY, 5, 5, INK);
        }

        // Essence piped off the side into a tank.
        int pipeY = fy + size / 2;
        pen(draw, fx + size + 2, pipeY, cx + 32, pipeY, INK);
        pen(draw, fx + size + 2, pipeY + 3, cx + 32, pipeY + 3, INK);
        for (int bead = 0; bead < 4; bead++) {
            float along = AWAnim.sweep(ticks + bead * 12.0F, 48.0F);
            int x = Math.round(AWAnim.lerp(fx + size + 3, cx + 30, along));
            draw.fill(x, pipeY + 1, x + 2, pipeY + 3, VIOLET);
        }
        jar(draw, cx + 34, cy - 10, 18, 28, 0.35F + 0.5F * AWAnim.sweep(ticks, 400.0F));
    }

    /** A gate ring coming apart round a black seed, and the fissure the seed leaves behind. */
    private static void sunderer(AWDraw draw, int cx, int cy, float ticks) {
        float cycle = AWAnim.sweep(ticks, 300.0F);
        int ringX = cx - 8;
        int radius = 17;
        int blocks = 18;
        float seedGrow = AWAnim.clamp((cycle - 0.1F) / 0.25F);
        float swallow = AWAnim.clamp((cycle - 0.35F) / 0.35F);
        boolean imploded = cycle > 0.72F;

        for (int block = 0; block < blocks; block++) {
            double angle = block / (double) blocks * Math.PI * 2.0D;
            boolean lifts = block >= 6 && block < 12;
            if (lifts && !imploded) {
                // A third of the frame lifts out and spirals in.
                double spiral = angle + swallow * Math.PI * 2.5D;
                int r = Math.round(radius * (1.0F - swallow));
                if (r > 2) {
                    frameBlock(draw, xOn(ringX, spiral, r) - 1, yOn(cy, spiral, r) - 1, 3);
                }
            } else if (!lifts) {
                frameBlock(draw, xOn(ringX, angle, radius) - 1, yOn(cy, angle, radius) - 1, 3);
            }
        }
        // The Sunderer itself, in the ring where a controller would sit.
        draw.outline(ringX - 2, cy + radius - 2, 5, 5, INK);
        draw.fill(ringX - 1, cy + radius - 1, ringX + 2, cy + radius + 2, AWAnim.fade(RED, imploded ? 0.0F : 0.7F));

        if (!imploded) {
            int seed = Math.max(1, Math.round(1 + seedGrow * 3.0F));
            draw.disc(ringX, cy, seed, INK);
            // The world bending round it.
            for (int ripple = 1; ripple <= 2; ripple++) {
                draw.circle(ringX, cy, seed + ripple * 3 + Math.round(AWAnim.pulse(ticks, 20.0F) * 2.0F),
                        AWAnim.fade(INK, seedGrow * 0.3F / ripple));
            }
        } else {
            float flash = AWAnim.clamp((cycle - 0.72F) / 0.08F);
            if (flash < 1.0F) {
                draw.circle(ringX, cy, 4 + Math.round(flash * 10.0F), AWAnim.fade(VIOLET, 1.0F - flash));
            }
            tear(draw, ringX, cy, 10, 0.8F);
        }

        // A note in the margin: stand clear.
        leader(draw, ringX + radius + 3, cy - 8, cx + 40, cy - 16);
        figure(draw, cx + 50, cy + 18, 0.0F, FADED);
    }

    /** An encased fan blowing a lens through a tear, and the opened lens coming out the far side. */
    private static void fan(AWDraw draw, int cx, int cy, float ticks) {
        int groundY = cy + 19;
        ground(draw, cx - 62, groundY, 124);
        int fanX = cx - 58;
        sketchBox(draw, fanX, cy - 9, 16, 16);
        double spin = ticks / 3.0D;
        for (int blade = 0; blade < 2; blade++) {
            double angle = spin + blade * Math.PI / 2.0D;
            draw.line(xOn(fanX + 7, angle, 6), yOn(cy - 1, angle, 6),
                    xOn(fanX + 7, angle + Math.PI, 6), yOn(cy - 1, angle + Math.PI, 6), INK);
        }

        // The stream of air, dashes going with it.
        for (int lane = -1; lane <= 1; lane++) {
            dashed(draw, fanX + 18, cy - 1 + lane * 5, cx + 52, cy - 1 + lane * 5, 3, 5, -ticks * 0.8F, GHOST);
        }
        int tearX = cx - 4;
        tear(draw, tearX, cy - 1, 15, 0.9F + 0.1F * AWAnim.pulse(ticks, 50.0F));

        float cycle = AWAnim.sweep(ticks, 120.0F);
        if (cycle < 0.5F) {
            int x = Math.round(AWAnim.lerp(fanX + 18, tearX - 2, cycle / 0.5F));
            draw.circle(x, cy - 1, 3, INK);
            draw.line(x - 1, cy - 2, x + 1, cy - 2, FADED);
        } else {
            float run = (cycle - 0.5F) / 0.5F;
            int x = Math.round(AWAnim.lerp(tearX + 2, cx + 48, run));
            int y = cy - 1 + Math.round(run * run * (groundY - 4 - (cy - 1)));
            draw.circle(x, y, 3, VIOLET);
            draw.fill(x - 1, y - 1, x + 2, y + 2, VIOLET_FADED);
        }
    }

    /** A pearl's arc, and the short hop of whatever it hit. */
    private static void pearl(AWDraw draw, int cx, int cy, float ticks) {
        int groundY = cy + 19;
        ground(draw, cx - 62, groundY, 124);
        float cycle = AWAnim.sweep(ticks, 180.0F);
        int fromX = cx - 54;
        int fromY = cy + 4;
        int hitX = cx;
        int standX = cx + 4;
        int landX = cx + 40;
        figure(draw, fromX - 4, groundY - 1, 0.0F, FADED);

        if (cycle < 0.45F) {
            float t = cycle / 0.45F;
            int x = Math.round(AWAnim.lerp(fromX, hitX, t));
            int y = Math.round(AWAnim.lerp(fromY, groundY - 7, t) - (float) Math.sin(t * Math.PI) * 18.0F);
            draw.disc(x, y, 2, AWAnim.fade(VIOLET, 0.5F));
            draw.circle(x, y, 2, INK);
            figure(draw, standX, groundY - 1, 0.0F, INK);
        } else if (cycle < 0.55F) {
            float puff = (cycle - 0.45F) / 0.1F;
            draw.circle(standX + 1, groundY - 6, 2 + Math.round(puff * 6.0F), AWAnim.fade(VIOLET, 1.0F - puff));
            for (int dot = 0; dot < 8; dot++) {
                float t = dot / 8.0F;
                int x = Math.round(AWAnim.lerp(standX, landX, t));
                int y = groundY - 6 - Math.round((float) Math.sin(t * Math.PI) * 14.0F);
                draw.fill(x, y, x + 1, y + 1, GHOST);
            }
        } else {
            figure(draw, landX, groundY - 1, 0.0F, INK);
            float fade = 1.0F - (cycle - 0.55F) / 0.45F;
            draw.circle(landX + 1, groundY - 6, 6, AWAnim.fade(VIOLET, 0.6F * fade));
            for (int dot = 0; dot < 8; dot++) {
                float t = dot / 8.0F;
                int x = Math.round(AWAnim.lerp(standX, landX, t));
                int y = groundY - 6 - Math.round((float) Math.sin(t * Math.PI) * 14.0F);
                draw.fill(x, y, x + 1, y + 1, AWAnim.fade(GHOST, fade));
            }
        }
    }

    /** A scar chart: a coast, a route dashed across it, and the cross at the end. */
    private static void scarMap(AWDraw draw, int cx, int cy, float ticks) {
        int mapX = cx - 40;
        int mapY = cy - 20;
        int width = 80;
        int height = 40;
        sheet(draw, mapX, mapY, width, height);
        // The coast: a wandering line, sea hatched off it.
        int lastY = mapY + 30;
        for (int x = 2; x < 30; x++) {
            int y = mapY + 30 - (int) Math.round(Math.sin(x * 0.3D) * 3.0D + x * 0.6D);
            draw.line(mapX + x - 1, lastY, mapX + x, y, INK);
            hatchSpan(draw, y + 2, mapX + 1, mapX + x, 3, GHOST);
            lastY = y;
        }
        contours(draw, mapX + 40, mapY + 4, 30, 20, 5.1F, 20);

        // The route, laid down a dash at a time as the reader watches.
        int startX = mapX + 10;
        int startY = mapY + 12;
        int endX = mapX + 60;
        int endY = mapY + 28;
        draw.circle(startX, startY, 2, INK);
        float laid = AWAnim.clamp(AWAnim.sweep(ticks, 200.0F) * 1.4F);
        int tipX = Math.round(AWAnim.lerp(startX, endX, laid));
        int tipY = Math.round(AWAnim.lerp(startY, endY, laid) - (float) Math.sin(laid * Math.PI) * 6.0F);
        int steps = Math.round(laid * 20.0F);
        int prevX = startX;
        int prevY = startY;
        for (int step = 1; step <= steps; step++) {
            float t = step / 20.0F;
            int x = Math.round(AWAnim.lerp(startX, endX, t));
            int y = Math.round(AWAnim.lerp(startY, endY, t) - (float) Math.sin(t * Math.PI) * 6.0F);
            if (step % 2 == 1) {
                draw.line(prevX, prevY, x, y, RED);
            }
            prevX = x;
            prevY = y;
        }
        if (laid >= 1.0F) {
            cross(draw, endX, endY, 3, RED);
            draw.circle(endX, endY, 5, FADED);
        } else {
            draw.fill(tipX, tipY, tipX + 1, tipY + 1, RED);
        }
        compassRose(draw, mapX + width + 8, cy + 10, 6);
        compassRose(draw, mapX - 10, cy - 10, 6);
    }

    /** The cradle's three rings turning about the core, and offerings drawn in to it. */
    private static void cradle(AWDraw draw, int cx, int cy, float ticks) {
        int coreY = cy - 2;
        // The frame it stands in.
        draw.line(cx - 22, cy + 20, cx - 14, cy + 12, INK);
        draw.line(cx + 22, cy + 20, cx + 14, cy + 12, INK);
        draw.hLine(cx - 24, cy + 20, 49, INK);

        double a = ticks / 30.0D;
        ellipse(draw, cx, coreY, Math.max(1, (int) Math.round(Math.abs(Math.cos(a)) * 19)), 19, INK);
        ellipse(draw, cx, coreY, 14, Math.max(1, (int) Math.round(Math.abs(Math.cos(a * 1.3D + 1.0D)) * 14)), INK);
        ellipse(draw, cx, coreY, Math.max(1, (int) Math.round(Math.abs(Math.sin(a * 0.8D)) * 9)), 9, FADED);

        draw.disc(cx, coreY, 3, WASH);
        draw.circle(cx, coreY, 3, VIOLET);

        // Depots either side, their offerings drawn in as motes.
        for (int side = -1; side <= 1; side += 2) {
            int depotX = cx + side * 50;
            draw.outline(depotX - 6, cy + 14, 13, 6, INK);
            draw.line(depotX - 2, cy + 13, depotX, cy + 10, VIOLET);
            draw.line(depotX + 2, cy + 13, depotX, cy + 10, VIOLET);
            for (int mote = 0; mote < 3; mote++) {
                float along = AWAnim.sweep(ticks + mote * 30.0F + (side + 1) * 15.0F, 90.0F);
                int x = Math.round(AWAnim.lerp(depotX, cx + side * 4, along));
                int y = Math.round(AWAnim.lerp(cy + 10, coreY, along) - (float) Math.sin(along * Math.PI) * 6.0F);
                draw.fill(x, y, x + 1, y + 1, AWAnim.fade(VIOLET, 0.3F + 0.6F * along));
            }
        }
    }

    /** A stormglass in slanting violet rain, its crystals growing as it sets. */
    private static void stormglass(AWDraw draw, int cx, int cy, float ticks) {
        // Rain across the whole picture, slanting, in the violet of a rift storm.
        for (int drop = 0; drop < 22; drop++) {
            int lane = (drop * 37) % 120;
            float fall = AWAnim.sweep(ticks + drop * 13.0F, 40.0F);
            int x = cx - 60 + lane - Math.round(fall * 8.0F);
            int y = cy - 21 + Math.round(fall * 36.0F);
            if (x > cx - 63 && x < cx + 60 && (x < cx - 12 || x > cx + 12)) {
                draw.line(x + 2, y, x, y + 4, VIOLET_FADED);
            }
        }

        // The bottle.
        int left = cx - 8;
        int top = cy - 9;
        int width = 16;
        int height = 26;
        draw.vLine(left, top, height - 2, INK);
        draw.vLine(left + width - 1, top, height - 2, INK);
        draw.hLine(left + 2, top + height - 1, width - 4, INK);
        draw.fill(left + 1, top + height - 2, left + 2, top + height - 1, INK);
        draw.fill(left + width - 2, top + height - 2, left + width - 1, top + height - 1, INK);
        draw.line(left, top, left + 4, top - 4, INK);
        draw.line(left + width - 1, top, left + width - 5, top - 4, INK);
        draw.vLine(left + 4, top - 9, 5, INK);
        draw.vLine(left + width - 5, top - 9, 5, INK);
        draw.outline(left + 3, top - 12, width - 6, 4, INK);
        hatch(draw, left + 4, top - 11, width - 8, 2, 2, FADED);

        // The essence in it, and the crystals growing up out of it like frost ferns.
        int liquid = top + 8;
        for (int row = liquid; row < top + height - 1; row++) {
            hatchSpan(draw, row, left + 1, left + width - 1, 3, VIOLET_FADED);
        }
        draw.hLine(left + 1, liquid, width - 2, VIOLET);
        float grow = AWAnim.sweep(ticks, 260.0F);
        for (int fern = 0; fern < 3; fern++) {
            int baseX = left + 4 + fern * 4;
            int length = Math.round(grow * (10 + fern * 3));
            int baseY = top + height - 2;
            draw.vLine(baseX, baseY - length, length, INK);
            for (int leaf = 2; leaf < length; leaf += 3) {
                draw.fill(baseX - 1, baseY - leaf, baseX, baseY - leaf + 1, FADED);
                draw.fill(baseX + 1, baseY - leaf - 1, baseX + 2, baseY - leaf, FADED);
            }
        }
        leader(draw, left + width + 2, top + 4, cx + 36, cy - 14);
    }

    /** The console's checklist, ticking itself off and stopping at the line that fails. */
    private static void checklist(AWDraw draw, int cx, int cy, float ticks) {
        int left = cx - 42;
        int top = cy - 21;
        int rows = 5;
        sheet(draw, left - 6, top - 3, 96, rows * 8 + 4);

        float cycle = AWAnim.sweep(ticks, 220.0F);
        int ticked = Math.min(rows - 1, (int) (cycle * (rows + 1)));
        for (int row = 0; row < rows; row++) {
            int y = top + row * 8;
            boolean met = row < ticked;
            boolean failing = row == rows - 1 && ticked >= rows - 1;
            draw.outline(left, y, 6, 6, INK);
            if (met) {
                draw.line(left + 1, y + 3, left + 2, y + 5, INK);
                draw.line(left + 2, y + 5, left + 6, y - 1, INK);
            } else if (failing) {
                cross(draw, left + 3, y + 3, 2, AWAnim.blend(FADED, RED, AWAnim.pulse(ticks, 30.0F)));
            }
            // The words of each line, as a hand's scribble rather than as words: five more strings
            // to translate would only say what the console already says better.
            int length = 46 + (row * 13) % 22;
            for (int x = 0; x < length; x++) {
                int wiggle = (int) Math.round(Math.sin((x + row * 7) * 0.9D) * 1.2D);
                if ((x + row * 3) % 9 != 8) {
                    draw.fill(left + 10 + x, y + 3 + wiggle, left + 11 + x, y + 4 + wiggle,
                            met ? FADED : failing ? AWAnim.fade(RED, 0.7F) : GHOST);
                }
            }
        }
    }
}
