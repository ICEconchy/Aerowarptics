package uk.co.iceconchy.aerowarptics.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * The Navigator's Handbook as a book: leather boards, parchment, the spine, the chapter ribbons.
 *
 * <p>The {@code book/} sprites, painted by {@code tools/gui_sprites.py} in {@link AWBookStyle}'s palette.
 * A page is sized by the layout, so the paper is nine-sliced: its shading into the spine is the slice on
 * the spine side, drawn once at its painted width however wide the page, and the grain in the middle is
 * tiled. Ink, diagrams and the turning leaf's shadows are still drawn live over them.
 */
@OnlyIn(Dist.CLIENT)
public final class AWBookSprites {

    private static final ResourceLocation COVER = AWSprites.id("book/cover");
    private static final ResourceLocation SPINE = AWSprites.id("book/spine");
    private static final ResourceLocation PAGE_LEFT = AWSprites.id("book/page_left");
    private static final ResourceLocation PAGE_RIGHT = AWSprites.id("book/page_right");
    private static final ResourceLocation RIBBON = AWSprites.id("book/ribbon");
    private static final ResourceLocation RIBBON_OPEN = AWSprites.id("book/ribbon_open");
    private static final ResourceLocation ARROW_FORWARD = AWSprites.id("book/arrow_forward_mask");
    private static final ResourceLocation ARROW_BACK = AWSprites.id("book/arrow_back_mask");
    private static final ResourceLocation DIAMOND = AWSprites.id("book/diamond");
    private static final ResourceLocation RULE = AWSprites.id("book/rule");

    private AWBookSprites() {
    }

    /** The closed boards the pages sit on. */
    public static void cover(GuiGraphics graphics, int left, int top, int width, int height) {
        AWSprites.draw(graphics, COVER, left, top, width, height);
    }

    /** The gutter between the two pages, in the shadow of both. */
    public static void spine(GuiGraphics graphics, int left, int top, int width, int height) {
        AWSprites.draw(graphics, SPINE, left, top, width, height);
    }

    /**
     * One page of paper, shaded into the spine.
     *
     * @param towardsSpine true for the right-hand page, whose spine is on its left
     */
    public static void page(GuiGraphics graphics, int left, int top, int width, int height, boolean towardsSpine) {
        AWSprites.draw(graphics, towardsSpine ? PAGE_RIGHT : PAGE_LEFT, left, top, width, height);
    }

    /**
     * A chapter ribbon on the top board.
     *
     * @param out how far the ribbon is pulled down, in pixels - the open chapter sits proud, and a hovered one
     *            is on its way there
     */
    public static void ribbon(GuiGraphics graphics, int x, int y, int width, int height, int out, boolean open) {
        AWSprites.draw(graphics, open ? RIBBON_OPEN : RIBBON, x, y, width, height + out);
    }

    /** A page-turn arrow, brightening and leaning forward as the mouse comes over it. */
    public static void turnArrow(GuiGraphics graphics, int centreX, int centreY,
                                 boolean forward, float emphasis, boolean available) {
        int colour = available
                ? AWAnim.blend(AWBookStyle.BRASS_DARK, AWBookStyle.BRASS, emphasis)
                : 0x55_7A_60_38;
        int nudge = Math.round(emphasis * 2.0F) * (forward ? 1 : -1);
        int tip = centreX + nudge + (forward ? 4 : -4);
        int x = forward ? tip - 8 : tip;
        AWSprites.tinted(graphics, forward ? ARROW_FORWARD : ARROW_BACK, x, centreY - 4, 9, 9, colour);
    }

    /** The rule under a page's heading, with a diamond in the middle of it. */
    public static void ornament(GuiGraphics graphics, int left, int y, int width) {
        int centre = left + width / 2;
        AWSprites.draw(graphics, RULE, left, y, width / 2 - 5, 1);
        AWSprites.draw(graphics, RULE, centre + 5, y, width / 2 - 5, 1);
        AWSprites.draw(graphics, DIAMOND, centre - 2, y - 2, 5, 5);
    }
}
