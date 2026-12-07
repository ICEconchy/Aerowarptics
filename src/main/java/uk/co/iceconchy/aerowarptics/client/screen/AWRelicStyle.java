package uk.co.iceconchy.aerowarptics.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * The relics' look: rift-stone laid in courses, a verdigris frame, brass plates and brass buttons.
 *
 * <p>{@link AWScreenStyle} is a machine's readout. The Rift Plotter, the Collapse Cradle, the Rift Ward
 * and the Berth are older and heavier than that, and their screens share this family instead - the
 * {@code relic/} sprites, painted by {@code tools/gui_sprites.py}. Before these were sprites the four
 * screens each carried their own copy of the same brass button and the same tab, a pixel apart in places;
 * one copy here is the point.
 */
@OnlyIn(Dist.CLIENT)
public final class AWRelicStyle {

    /** Dark text, for a lit brass face. */
    public static final int INK = 0xFF_2A_1C_0C;
    /** Pale text, for an unlit brass face. */
    public static final int INK_PALE = 0xFF_E8_D8_B0;
    /** Text on a brass button that cannot be pressed. */
    public static final int INK_DEAD = 0xFF_6A_5A_40;
    /** The carving and seams at rest, before the rift lights them. */
    public static final int UNLIT = 0xFF_2A_18_38;

    private static final ResourceLocation SLAB = AWSprites.id("relic/slab");
    private static final ResourceLocation SLAB_GLOW = AWSprites.id("relic/slab_glow_mask");
    private static final ResourceLocation WELL = AWSprites.id("relic/well");
    private static final ResourceLocation SIDEBAR_PATINA = AWSprites.id("relic/sidebar_patina");
    private static final ResourceLocation SIDEBAR_BRASS = AWSprites.id("relic/sidebar_brass");
    private static final ResourceLocation SEAM = AWSprites.id("relic/seam_mask");
    private static final ResourceLocation BUTTON = AWSprites.id("relic/brass_button");
    private static final ResourceLocation BUTTON_OFF = AWSprites.id("relic/brass_button_off");
    private static final ResourceLocation TAB_ON = AWSprites.id("relic/tab_on");
    private static final ResourceLocation TAB_OFF = AWSprites.id("relic/tab_off");
    private static final ResourceLocation CHECK = AWSprites.id("relic/check");
    private static final ResourceLocation CHECK_ON = AWSprites.id("relic/check_on");
    private static final ResourceLocation CHECK_DEAD = AWSprites.id("relic/check_dead");
    private static final ResourceLocation CHECK_ON_DEAD = AWSprites.id("relic/check_on_dead");
    private static final ResourceLocation LAMP = AWSprites.id("relic/lamp");
    private static final ResourceLocation LAMP_ON = AWSprites.id("relic/lamp_on");
    private static final ResourceLocation SLIDER_TRACK = AWSprites.id("relic/slider_track");
    private static final ResourceLocation SLIDER_KNOB = AWSprites.id("relic/slider_knob");
    private static final ResourceLocation SLIDER_KNOB_DEAD = AWSprites.id("relic/slider_knob_dead");
    private static final ResourceLocation FILL = AWSprites.id("relic/fill_mask");

    private AWRelicStyle() {
    }

    /**
     * The slab a relic's panel is cut from, and the carving round its edge in the colour given - the
     * carving is how the machine says it is working, so its colour is the caller's.
     */
    public static void slab(GuiGraphics graphics, int x, int y, int width, int height, int carving) {
        AWSprites.draw(graphics, SLAB, x, y, width, height);
        AWSprites.tinted(graphics, SLAB_GLOW, x, y, width, height, 0xFF_00_00_00 | carving);
    }

    /** A bronze-rimmed recess round a rectangle: one pixel of rim outside it, the well within. */
    public static void well(GuiGraphics graphics, int x, int y, int width, int height) {
        AWSprites.draw(graphics, WELL, x - 1, y - 1, width + 2, height + 2);
    }

    /**
     * The strip a relic's sidebar stands in, the full height of the screen, with its seam lit the colour given.
     *
     * @param patina verdigris along the edge for the relics of the rift, brass for the Berth
     */
    public static void sidebar(GuiGraphics graphics, int x, int width, int height, boolean patina, int seam) {
        AWSprites.draw(graphics, patina ? SIDEBAR_PATINA : SIDEBAR_BRASS, x, 0, width, height);
        AWSprites.tinted(graphics, SEAM, x + 4, 4, 1, height - 8, 0xFF_00_00_00 | seam);
    }

    /** A brass button, its label centred and cut to fit. */
    public static void button(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                              Component label, boolean active) {
        AWSprites.draw(graphics, active ? BUTTON : BUTTON_OFF, x, y, width, height);
        String shown = AWScreenStyle.trim(font, label.getString(), width - 4);
        graphics.drawString(font, shown, x + (width - font.width(shown)) / 2, y + (height - 8) / 2,
                active ? INK : INK_DEAD, false);
    }

    /** A tab: lit brass for the one open, dull brass for the rest. One pixel short, to leave a gap to the next. */
    public static void tab(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                           Component label, boolean on) {
        AWSprites.draw(graphics, on ? TAB_ON : TAB_OFF, x, y, width - 1, height);
        graphics.drawString(font, label, x + (width - font.width(label)) / 2, y + 3, on ? INK : INK_PALE, false);
    }

    /** A bronze tick box: teal when ticked, dulled when it cannot be changed. Nine-sliced, so any size from 9. */
    public static void check(GuiGraphics graphics, int x, int y, int size, boolean on, boolean live) {
        ResourceLocation sprite = live ? on ? CHECK_ON : CHECK : on ? CHECK_ON_DEAD : CHECK_DEAD;
        AWSprites.draw(graphics, sprite, x, y, size, size);
    }

    /** A ten-pixel lamp, lit purple or dark. */
    public static void lamp(GuiGraphics graphics, int x, int y, boolean on) {
        AWSprites.draw(graphics, on ? LAMP_ON : LAMP, x, y, 10, 10);
    }

    /**
     * A slider in the plotter's manner: a dark track, filled in verdigris as far as the value, and a brass knob
     * standing two pixels proud of it.
     */
    public static void slider(GuiGraphics graphics, int x, int y, int width, int height, float fraction,
                              int fill, boolean live) {
        AWSprites.draw(graphics, SLIDER_TRACK, x, y, width, height);
        int filled = Math.round(width * AWAnim.clamp(fraction));
        AWSprites.tinted(graphics, FILL, x, y + 1, filled, height - 2, fill);
        int knob = x + filled;
        AWSprites.draw(graphics, live ? SLIDER_KNOB : SLIDER_KNOB_DEAD, knob - 2, y - 2, 4, height + 4);
    }

    /** A plain fill in the relic manner - a gauge's level, a bar's charge - in the colour given. */
    public static void fill(GuiGraphics graphics, int left, int top, int right, int bottom, int argb) {
        AWSprites.span(graphics, FILL, left, top, right, bottom, argb);
    }
}
