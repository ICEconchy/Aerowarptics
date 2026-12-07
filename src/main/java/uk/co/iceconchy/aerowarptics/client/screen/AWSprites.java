package uk.co.iceconchy.aerowarptics.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.GuiSpriteManager;
import net.minecraft.client.resources.metadata.gui.GuiSpriteScaling;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import uk.co.iceconchy.aerowarptics.AeroWarptics;

/**
 * How a screen puts one of the mod's GUI sprites on the screen.
 *
 * <p>Every panel, rim, bar and button the screens draw is a sprite in vanilla's GUI atlas, under
 * {@code textures/gui/sprites/<family>/}, painted by {@code tools/gui_sprites.py}. Most are nine-sliced:
 * the picture's {@code .mcmeta} says how wide its corners are, and {@link GuiGraphics#blitSprite} draws
 * the corners once and tiles the rest to any size. So the code names a sprite and the rectangle it fills,
 * and never knows how it is drawn - which is what lets an artist repaint a family without touching a screen.
 *
 * <p>A sprite whose name ends in {@code _mask} is white and is coloured here with {@link #tinted}: a bar's
 * colour is the reading, not the furniture, so it cannot be painted in.
 *
 * <p>{@code blitSprite} draws through a shader that does not switch blending on by itself, which is why
 * every draw goes through here: half of these sprites are glass or shadow, and drawn opaque they would be
 * black boxes.
 */
@OnlyIn(Dist.CLIENT)
public final class AWSprites {

    private AWSprites() {
    }

    /** A sprite of this mod's, by its path under {@code textures/gui/sprites}. */
    public static ResourceLocation id(String path) {
        return AeroWarptics.id(path);
    }

    /** Draws a sprite as painted, filling the rectangle. Nothing is drawn for an empty rectangle. */
    public static void draw(GuiGraphics graphics, ResourceLocation sprite, int x, int y, int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        GuiSpriteManager sprites = Minecraft.getInstance().getGuiSprites();
        if (sprites.getSpriteScaling(sprites.getSprite(sprite)) instanceof GuiSpriteScaling.NineSlice nine
                && !sliceable(nine, width, height)) {
            // Asking for a sprite's whole region by its own size draws it stretched, never sliced.
            graphics.blitSprite(sprite, nine.width(), nine.height(), 0, 0, x, y, width, height);
        } else {
            graphics.blitSprite(sprite, x, y, width, height);
        }
        RenderSystem.disableBlend();
    }

    /**
     * Whether vanilla can nine-slice this sprite at this size without throwing.
     *
     * <p>Vanilla cuts each border down to half the size drawn, then tiles every edge with a tile as wide as
     * its border. A border that comes out at nought - a sprite drawn one pixel wide, or one painted with a
     * border of nought - is a tile nought pixels wide, and that throws and takes the game down: a bar
     * filled by a single pixel did exactly that. Drawn at its own size on an axis, a sprite is cut only on
     * the other one, which is always safe. Anything else is stretched instead, which at one or two pixels
     * across looks the same.
     */
    static boolean sliceable(GuiSpriteScaling.NineSlice nine, int width, int height) {
        if (width == nine.width() || height == nine.height()) {
            return true;
        }
        GuiSpriteScaling.NineSlice.Border border = nine.border();
        return Math.min(border.left(), width / 2) > 0 && Math.min(border.right(), width / 2) > 0
                && Math.min(border.top(), height / 2) > 0 && Math.min(border.bottom(), height / 2) > 0;
    }

    /**
     * Draws a sprite multiplied by a colour, alpha included.
     *
     * <p>For the white {@code _mask} sprites, this paints them the colour given; for a painted sprite it
     * darkens or fades it. The shader colour is put back to white before returning, so nothing drawn after
     * inherits it.
     */
    public static void tinted(GuiGraphics graphics, ResourceLocation sprite, int x, int y, int width, int height,
                              int argb) {
        if (width <= 0 || height <= 0 || (argb >>> 24) == 0) {
            return;
        }
        graphics.setColor(((argb >> 16) & 0xFF) / 255.0F, ((argb >> 8) & 0xFF) / 255.0F, (argb & 0xFF) / 255.0F,
                ((argb >>> 24) & 0xFF) / 255.0F);
        draw(graphics, sprite, x, y, width, height);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Draws a sprite between two corners, right and bottom exclusive, as {@code GuiGraphics.fill} takes them. */
    public static void span(GuiGraphics graphics, ResourceLocation sprite, int left, int top, int right, int bottom,
                            int argb) {
        tinted(graphics, sprite, Math.min(left, right), Math.min(top, bottom), Math.abs(right - left),
                Math.abs(bottom - top), argb);
    }
}
