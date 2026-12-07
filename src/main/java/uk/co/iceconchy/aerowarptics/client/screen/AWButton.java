package uk.co.iceconchy.aerowarptics.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * A vanilla button in the machines' brass and glass.
 *
 * <p>Everything a {@link Button} does - focus, narration, the press - is vanilla's; only the picture is
 * this mod's, from the {@code panel/button*} sprites. Built exactly as vanilla's is, through
 * {@link #builder}, so a screen swaps {@code Button.builder} for {@code AWButton.builder} and nothing else.
 */
@OnlyIn(Dist.CLIENT)
public class AWButton extends Button {

    static final WidgetSprites SPRITES = new WidgetSprites(
            AWSprites.id("panel/button"),
            AWSprites.id("panel/button_disabled"),
            AWSprites.id("panel/button_highlighted"));

    protected AWButton(Button.Builder builder) {
        super(builder);
    }

    /** As {@link Button#builder}, building one of these. */
    public static Builder builder(Component message, Button.OnPress onPress) {
        return new Builder(message, onPress);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.setColor(1.0F, 1.0F, 1.0F, alpha);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        graphics.blitSprite(SPRITES.get(active, isHoveredOrFocused()), getX(), getY(), getWidth(), getHeight());
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        int colour = !active ? AWScreenStyle.LABEL
                : isHoveredOrFocused() ? 0xFF_FF_F4_DC : AWScreenStyle.VALUE;
        renderString(graphics, Minecraft.getInstance().font, (colour & 0xFFFFFF) | Mth.ceil(alpha * 255.0F) << 24);
    }

    /** Vanilla's builder, ending in this button rather than a grey one. */
    public static final class Builder extends Button.Builder {

        Builder(Component message, Button.OnPress onPress) {
            super(message, onPress);
        }

        @Override
        public Button build() {
            return build(AWButton::new);
        }
    }
}
