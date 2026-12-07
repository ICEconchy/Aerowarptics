package uk.co.iceconchy.aerowarptics.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import uk.co.iceconchy.aerowarptics.AeroWarptics;
import uk.co.iceconchy.aerowarptics.button.EmergencyButtonBlock;
import uk.co.iceconchy.aerowarptics.button.EmergencyButtonBlockEntity;
import uk.co.iceconchy.aerowarptics.button.LidSwing;

/**
 * Draws an Emergency Button's glass cover, swung about its hinge by {@link LidSwing}.
 *
 * <p>Everything else on the button is its block model. The cover is the artist's own two elements (`glass` and
 * `hinge`), cut out of the model into {@code emergency_button_lid} and baked as a standalone model, then turned
 * here about the hinge's own axis: the x axis through the artist's pivot, which is the one the cover is already
 * tilted about to lie on the sloped face. Turning further about the same axis is all opening it takes.
 */
public class EmergencyButtonRenderer implements BlockEntityRenderer<EmergencyButtonBlockEntity> {

    /** The cover, registered in {@code AWClientSetup}. */
    public static final ModelResourceLocation LID =
            ModelResourceLocation.standalone(AeroWarptics.id("block/emergency_button_lid"));

    /** The artist's pivot for the cover, in pixels. */
    private static final float HINGE_X = 8.0F;
    private static final float HINGE_Y = 14.80237F;
    private static final float HINGE_Z = 10.54747F;

    @Override
    public void render(EmergencyButtonBlockEntity button, float partialTick, PoseStack ms, MultiBufferSource buffers,
                       int light, int overlay) {
        if (button.getLevel() == null) {
            return;
        }
        BlockState state = button.getBlockState();
        if (!state.hasProperty(EmergencyButtonBlock.FACING)) {
            return;
        }
        BakedModel lid = Minecraft.getInstance().getModelManager().getModel(LID);
        float since = button.lidChangedAt() < 0L ? Float.MAX_VALUE
                : (button.getLevel().getGameTime() - button.lidChangedAt()) + partialTick;
        float angle = LidSwing.angle(button.lidOpen(), since);

        ms.pushPose();
        // As the blockstate turns the rest of the model: y = 0, 90, 180, 270 for north, east, south, west.
        ms.translate(0.5F, 0.0F, 0.5F);
        ms.mulPose(Axis.YP.rotationDegrees(-EmergencyButtonBlock.modelYaw(state.getValue(EmergencyButtonBlock.FACING))));
        ms.translate(-0.5F, 0.0F, -0.5F);
        if (angle != 0.0F) {
            ms.translate(HINGE_X / 16.0F, HINGE_Y / 16.0F, HINGE_Z / 16.0F);
            ms.mulPose(Axis.XP.rotationDegrees(angle));
            ms.translate(-HINGE_X / 16.0F, -HINGE_Y / 16.0F, -HINGE_Z / 16.0F);
        }
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(ms.last(),
                buffers.getBuffer(RenderType.cutout()), state, lid, 1.0F, 1.0F, 1.0F, light, overlay,
                ModelData.EMPTY, RenderType.cutout());
        ms.popPose();
    }
}
