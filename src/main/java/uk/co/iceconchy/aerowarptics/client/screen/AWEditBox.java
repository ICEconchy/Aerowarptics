package uk.co.iceconchy.aerowarptics.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * A vanilla text box in the machines' style.
 *
 * <p>Vanilla's box draws its own sprite and then its text, from one method, and the sprite it draws is a
 * constant. So this draws the house sprite first and then has vanilla draw everything else as an
 * unbordered box sat where a bordered one's text would be - four pixels in, centred on its height - which
 * is the same place, to the pixel, that vanilla puts it. Editing, clicking and scrolling never see the
 * difference: the box is put back as it was before the frame is over.
 */
@OnlyIn(Dist.CLIENT)
public class AWEditBox extends EditBox {

    private static final ResourceLocation FIELD = AWSprites.id("panel/text_field");
    private static final ResourceLocation FIELD_FOCUSED = AWSprites.id("panel/text_field_highlighted");

    public AWEditBox(Font font, int x, int y, int width, int height, Component message) {
        super(font, x, y, width, height, message);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!isVisible() || !isBordered()) {
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blitSprite(isFocused() ? FIELD_FOCUSED : FIELD, getX(), getY(), getWidth(), getHeight());
        RenderSystem.disableBlend();

        int x = getX();
        int y = getY();
        int width = getWidth();
        try {
            setBordered(false);
            setX(x + 4);
            setY(y + (getHeight() - 8) / 2);
            setWidth(width - 8);
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
        } finally {
            setWidth(width);
            setY(y);
            setX(x);
            setBordered(true);
        }
    }
}
