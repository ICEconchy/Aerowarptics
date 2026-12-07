package uk.co.iceconchy.aerowarptics.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * The look the mod's screens share.
 *
 * <p>Two screens showing the same machine from different angles should not have to agree on brass by
 * copying hex codes at each other, so the palette and every shape they draw live here. The rule for
 * adding to it: if a screen needs a thing twice, or two screens need it once, it belongs in this file.
 *
 * <p>Every shape is a sprite from the {@code panel/} family ({@link AWSprites}), painted by
 * {@code tools/gui_sprites.py}: the window, the recesses, the bars, the markers. The ones whose colour is
 * a reading - a bar's fill, a pill, an outline - are white masks tinted at draw time; the rest are
 * painted. The colours below are for text and for those tints.
 *
 * <p>Colour is doing real work here rather than decoration. Purple is the rift and everything that
 * belongs to it; brass is the machine; teal means yes and red means no. A reader should be able to
 * tell whether a screen is happy without reading a word of it.
 */
@OnlyIn(Dist.CLIENT)
public final class AWScreenStyle {

    // ---------------------------------------------------------------- palette

    public static final int TITLE = 0xFF_D9_C3_92;
    public static final int LABEL = 0xFF_7C_6C_57;
    public static final int VALUE = 0xFF_E6_E1_D6;
    public static final int OK = 0xFF_49_D9_C4;
    public static final int BAD = 0xFF_D9_5C_4A;
    public static final int WARN = 0xFF_E0_B0_4A;

    /** The rift's own colour. Anything that is about folded space is drawn in it. */
    public static final int ACCENT = 0xFF_C8_6C_FF;
    public static final int ACCENT_DIM = 0xFF_6B_3A_8C;

    /** The empty part of a bar or a slider. */
    public static final int TRACK = 0xFF_1A_16_12;

    /** A hairline between two blocks of content inside one panel. */
    public static final int RULE = 0x33_7C_6C_57;

    // ---------------------------------------------------------------- sprites

    private static final ResourceLocation WINDOW = AWSprites.id("panel/window");
    private static final ResourceLocation INSET = AWSprites.id("panel/inset");
    private static final ResourceLocation RULE_SPRITE = AWSprites.id("panel/rule");
    private static final ResourceLocation BAR_TRACK = AWSprites.id("panel/bar_track");
    private static final ResourceLocation BAR_FILL = AWSprites.id("panel/bar_fill_mask");
    private static final ResourceLocation BAR_SHINE = AWSprites.id("panel/bar_shine");
    private static final ResourceLocation BAR_GLINT = AWSprites.id("panel/bar_glint");
    private static final ResourceLocation MARKER_MET = AWSprites.id("panel/marker_met");
    private static final ResourceLocation MARKER_UNMET = AWSprites.id("panel/marker_unmet");
    private static final ResourceLocation CHECK = AWSprites.id("panel/check_mask");
    private static final ResourceLocation CHECK_ON = AWSprites.id("panel/check_on_mask");
    private static final ResourceLocation SELECTION = AWSprites.id("panel/selection_mask");
    private static final ResourceLocation SCROLL_TRACK = AWSprites.id("panel/scroll_track");
    private static final ResourceLocation SCROLL_THUMB = AWSprites.id("panel/scroll_thumb");
    private static final ResourceLocation ROW = AWSprites.id("panel/row_mask");
    private static final ResourceLocation DROPDOWN = AWSprites.id("panel/dropdown");
    private static final ResourceLocation OUTLINE = AWSprites.id("panel/outline_mask");
    private static final ResourceLocation CHEVRON_DOWN = AWSprites.id("panel/chevron_down_mask");
    private static final ResourceLocation CHEVRON_UP = AWSprites.id("panel/chevron_up_mask");
    private static final ResourceLocation ARROW_LEFT = AWSprites.id("panel/arrow_left_mask");
    private static final ResourceLocation ARROW_RIGHT = AWSprites.id("panel/arrow_right_mask");
    private static final ResourceLocation PILL = AWSprites.id("panel/pill_mask");
    private static final ResourceLocation KNOB = AWSprites.id("panel/knob_mask");
    private static final ResourceLocation FIELD = AWSprites.id("panel/text_field");
    private static final ResourceLocation FIELD_LIT = AWSprites.id("panel/text_field_highlighted");

    private AWScreenStyle() {
    }

    // ----------------------------------------------------------------- panels

    /**
     * The outer window every screen sits in.
     *
     * <p>The sprite covers the pixels Catnip's box used to: {@link AWLayout#FRAME} split evenly round the
     * declared size, so a window {@code width} across is drawn from four pixels left of its origin and is
     * {@code width} wide. The layouts were all written to that, and none of them had to move.
     */
    public static void window(GuiGraphics graphics, int left, int top, int width, int height) {
        int half = AWLayout.FRAME / 2;
        AWSprites.draw(graphics, WINDOW, left - half, top - half, width, height);
    }

    /** The same window, filling exactly the rectangle given: for a screen that lays out its own box. */
    public static void windowAt(GuiGraphics graphics, int left, int top, int width, int height) {
        AWSprites.draw(graphics, WINDOW, left, top, width, height);
    }

    /**
     * A recessed area inside the window: a list, a readout block, a chart.
     *
     * <p>Four pixels out from the rectangle given, as Catnip's box drew it, so content laid out against
     * the old recess still sits where it did inside this one.
     */
    public static void inset(GuiGraphics graphics, int left, int top, int width, int height) {
        int half = AWLayout.FRAME / 2;
        AWSprites.draw(graphics, INSET, left - half, top - half, width + AWLayout.FRAME, height + AWLayout.FRAME);
    }

    /**
     * A recessed panel behind a laid-out rectangle.
     *
     * <p>The rectangle is the content area; the frame is drawn around it, which is why every screen
     * that did this by hand had a {@code - 2} in it somewhere.
     */
    public static void panel(GuiGraphics graphics, int originX, int originY, AWLayout.Rect rect) {
        inset(graphics,
                originX + rect.x() - AWLayout.INSET,
                originY + rect.y() - AWLayout.INSET,
                rect.width(),
                rect.height());
    }

    /** The box a drop-down list opens in, over whatever is under it. */
    public static void dropdown(GuiGraphics graphics, int left, int top, int width, int height) {
        AWSprites.draw(graphics, DROPDOWN, left, top, width, height);
    }

    /** A box that holds a value to pick or type: the text box's own sprite, brighter while it has the eye. */
    public static void field(GuiGraphics graphics, int left, int top, int width, int height, boolean lit) {
        AWSprites.draw(graphics, lit ? FIELD_LIT : FIELD, left, top, width, height);
    }

    /** A hairline across a panel, for separating a title from what it titles. */
    public static void rule(GuiGraphics graphics, int left, int top, int width) {
        AWSprites.draw(graphics, RULE_SPRITE, left, top, width, 1);
    }

    /**
     * A highlight behind a row of a list - the one under the mouse, or the one chosen. Corners as
     * {@code GuiGraphics.fill} takes them; the colour, alpha and all, is the tint.
     */
    public static void row(GuiGraphics graphics, int left, int top, int right, int bottom, int argb) {
        AWSprites.span(graphics, ROW, left, top, right, bottom, argb);
    }

    // ------------------------------------------------------------------ text

    /**
     * The title block: what this screen is, and what it is looking at.
     *
     * <p>Four corners of information - name and subtitle on the left, subject and status on the right
     * - which is the shape every screen in this mod wanted anyway.
     */
    public static void header(GuiGraphics graphics, Font font, int originX, int originY,
                              AWLayout.Rect rect, Component title, String subtitle,
                              String subject, Component status, int statusColour, int subtitleColour) {
        int left = originX + rect.x();
        int top = originY + rect.y();
        int right = originX + rect.right();
        // A flat "half the header" was the old room given to whichever line has to share space with
        // something right-aligned on it - which starved the subtitle even when the status sharing its
        // row was five letters long, and fed it exactly as much rope when the status was not. Measure
        // what is actually sitting on the other end of each line instead.
        int gap = 6;

        graphics.drawString(font, title, left, top, TITLE, false);
        if (!subject.isEmpty()) {
            int room = Math.max(20, rect.width() - font.width(title) - gap);
            String trimmed = trim(font, subject, room);
            graphics.drawString(font, trimmed, right - font.width(trimmed), top, LABEL, false);
        }
        String statusText = status == null ? "" : status.getString();
        if (!subtitle.isEmpty()) {
            int room = statusText.isEmpty() ? rect.width()
                    : Math.max(20, rect.width() - font.width(statusText) - gap);
            graphics.drawString(font, trim(font, subtitle, room), left, top + 11, subtitleColour, false);
        }
        if (status != null) {
            graphics.drawString(font, statusText, right - font.width(statusText), top + 11,
                    statusColour, false);
        }
        rule(graphics, left, top + 24, rect.width());
    }

    /** A label on the left, a value on the right, of one line inside a panel. */
    public static int readout(GuiGraphics graphics, Font font, int left, int y, int width,
                              Component label, String value, int colour) {
        graphics.drawString(font, label, left, y, LABEL, false);
        int room = width - font.width(label.getString()) - 8;
        String trimmed = trim(font, value, Math.max(8, room));
        graphics.drawString(font, trimmed, left + width - font.width(trimmed) - 2, y, colour, false);
        return y + AWLayout.LINE;
    }

    /** Cuts a string to fit, with an ellipsis, rather than letting it run into its neighbour. */
    public static String trim(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        String cut = font.plainSubstrByWidth(text, Math.max(0, width - font.width("...")));
        return cut + "...";
    }

    // ------------------------------------------------------------------ bars

    /**
     * A filled bar.
     *
     * <p>A sheen along the top of the fill, which is the whole difference between a bar that looks
     * drawn and a bar that looks like a rectangle.
     */
    public static void bar(GuiGraphics graphics, int x, int y, int width, int height,
                           float fraction, int colour) {
        AWSprites.draw(graphics, BAR_TRACK, x, y, width, height);
        int filled = Math.round(width * AWAnim.clamp(fraction));
        if (filled <= 0) {
            return;
        }
        AWSprites.tinted(graphics, BAR_FILL, x, y, filled, height, colour);
        AWSprites.draw(graphics, BAR_SHINE, x, y, filled, height);
    }

    /**
     * A bar with a highlight travelling along it.
     *
     * <p>For something that is working rather than merely part-full: the travelling band says the
     * number is going somewhere, which an unmoving bar at forty percent does not.
     */
    public static void workingBar(GuiGraphics graphics, int x, int y, int width, int height,
                                  float fraction, int colour, float ticks) {
        bar(graphics, x, y, width, height, fraction, colour);
        int filled = Math.round(width * AWAnim.clamp(fraction));
        if (filled <= 2) {
            return;
        }
        int band = Math.max(6, width / 8);
        int head = Math.round(AWAnim.sweep(ticks, 50.0F) * (filled + band)) - band;
        int from = Math.max(x, x + head);
        int to = Math.min(x + filled, x + head + band);
        if (to > from) {
            AWSprites.draw(graphics, BAR_GLINT, from, y, to - from, height);
        }
    }

    /**
     * A slider's knob: four pixels wide, standing over its track from {@code top} to {@code bottom}.
     *
     * @param centre the x the value is at; the knob straddles it
     */
    public static void knob(GuiGraphics graphics, int centre, int top, int bottom, int colour) {
        AWSprites.span(graphics, KNOB, centre - 2, top, centre + 2, bottom, colour);
    }

    // --------------------------------------------------------------- markers

    /**
     * A requirement marker: filled when met, hollow when not.
     *
     * <p>Drawn rather than written, because a tick character is not something every font Minecraft
     * might be running has, and a requirement list that renders as boxes is worse than useless.
     */
    public static void marker(GuiGraphics graphics, int x, int y, boolean met) {
        AWSprites.draw(graphics, met ? MARKER_MET : MARKER_UNMET, x, y, 6, 6);
    }

    /** A seven-pixel tick box, in whatever colour says what ticking it means. */
    public static void check(GuiGraphics graphics, int x, int y, boolean on, int colour) {
        AWSprites.tinted(graphics, on ? CHECK_ON : CHECK, x, y, 7, 7, colour);
    }

    /** A short coloured strip, for marking the selected row of a list. */
    public static void selectionBar(GuiGraphics graphics, int x, int y, int height, int colour) {
        AWSprites.tinted(graphics, SELECTION, x, y, 2, height, colour);
    }

    /** The scrollbar down the right of a list, drawn only when there is more than fits. */
    public static void scrollbar(GuiGraphics graphics, int right, int top, int height,
                                 int total, int visible, float scroll) {
        if (total <= visible) {
            return;
        }
        int barHeight = Math.max(8, height * visible / total);
        int travel = height - barHeight;
        int y = top + Math.round(travel * AWAnim.clamp(scroll / Math.max(1.0F, total - visible)));
        AWSprites.draw(graphics, SCROLL_TRACK, right - 2, top, 2, height);
        AWSprites.draw(graphics, SCROLL_THUMB, right - 2, y, 2, barHeight);
    }

    /** A one-pixel outline, for a box that is a control rather than a recess. */
    public static void frame(GuiGraphics graphics, int x, int y, int width, int height, int colour) {
        AWSprites.tinted(graphics, OUTLINE, x, y, width, height, colour);
    }

    /**
     * The mark on a box that opens into a list: five pixels across, pointing down, or up while it is open.
     *
     * <p>Drawn rather than written, for the reason {@link #marker} is - a triangle glyph is not something
     * every font has, and a box ending in a hollow square reads as broken rather than as a list.
     */
    public static void chevron(GuiGraphics graphics, int x, int y, boolean up, int colour) {
        AWSprites.tinted(graphics, up ? CHEVRON_UP : CHEVRON_DOWN, x, y, 5, 3, colour);
    }

    /** A three-pixel arrowhead, five tall, pointing left or right. */
    public static void arrow(GuiGraphics graphics, int x, int y, boolean right, int colour) {
        AWSprites.tinted(graphics, right ? ARROW_RIGHT : ARROW_LEFT, x, y, 3, 5, colour);
    }

    /** A rounded-looking status chip. Used where a word needs to read as a state, not a sentence. */
    public static void pill(GuiGraphics graphics, Font font, int x, int y, String text, int colour) {
        int width = font.width(text) + 8;
        AWSprites.tinted(graphics, PILL, x, y, width, 11, 0xFF_00_00_00 | colour);
        graphics.drawString(font, text, x + 4, y + 2, colour, false);
    }

    public static int pillWidth(Font font, String text) {
        return font.width(text) + 8;
    }
}
