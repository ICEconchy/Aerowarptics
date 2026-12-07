package uk.co.iceconchy.aerowarptics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import uk.co.iceconchy.aerowarptics.AeroWarptics;
import uk.co.iceconchy.aerowarptics.button.CoverGeometry;
import uk.co.iceconchy.aerowarptics.button.EmergencyButtonBlock;
import uk.co.iceconchy.aerowarptics.button.EmergencyButtonBlockEntity;
import uk.co.iceconchy.aerowarptics.button.LidSwing;
import uk.co.iceconchy.aerowarptics.button.ModelPart;
import uk.co.iceconchy.aerowarptics.button.PedestalBlock;

import java.util.ArrayList;
import java.util.List;

/**
 * The button pedestals' outlines, drawn along the model's own edges.
 *
 * <p>Both heads are tilted, and a block's shape can only be upright boxes: drawn by Minecraft, the slices that
 * make up the hit box came out as a staircase of lines standing off the model. This draws each part of the model
 * as the box it is, tilted as it is - and an Emergency Button's cover where it is drawn, part way through a swing.
 *
 * <p>On a ship, Sable has already turned the pose stack into the ship's frame and handed the event a camera in
 * that frame, so the block's own position less the camera's is all the placing it needs.
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = AeroWarptics.MODID, value = Dist.CLIENT)
public final class PedestalOutline {

    /** Vanilla's outline colour. */
    private static final float ALPHA = 0.4F;
    /** Each pair of corners of a box joined by an edge: those that differ in one bit. */
    private static final int[][] EDGES = {
            {0, 1}, {2, 3}, {4, 5}, {6, 7},
            {0, 2}, {1, 3}, {4, 6}, {5, 7},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}};

    private PedestalOutline() {
    }

    @SubscribeEvent
    public static void onHighlight(RenderHighlightEvent.Block event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        BlockPos pos = event.getTarget().getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof PedestalBlock pedestal)) {
            return;
        }
        List<ModelPart> parts = new ArrayList<>(pedestal.outline(state));
        if (state.getBlock() instanceof EmergencyButtonBlock
                && level.getBlockEntity(pos) instanceof EmergencyButtonBlockEntity button) {
            float partialTick = event.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            float since = button.lidChangedAt() < 0L ? Float.MAX_VALUE
                    : (level.getGameTime() - button.lidChangedAt()) + partialTick;
            parts.addAll(CoverGeometry.coverParts(LidSwing.angle(button.lidOpen(), since)));
        }

        Vec3 eye = event.getCamera().getPosition();
        double ox = pos.getX() - eye.x;
        double oy = pos.getY() - eye.y;
        double oz = pos.getZ() - eye.z;
        int yaw = EmergencyButtonBlock.modelYaw(state.getValue(PedestalBlock.FACING));
        PoseStack.Pose pose = event.getPoseStack().last();
        VertexConsumer lines = event.getMultiBufferSource().getBuffer(RenderType.lines());
        for (ModelPart part : parts) {
            double[][] corners = part.corners();
            float[][] world = new float[8][];
            for (int i = 0; i < 8; i++) {
                double[] c = toWorld(corners[i], yaw);
                world[i] = new float[]{(float) (ox + c[0] / 16.0D), (float) (oy + c[1] / 16.0D),
                        (float) (oz + c[2] / 16.0D)};
            }
            for (int[] edge : EDGES) {
                line(lines, pose, world[edge[0]], world[edge[1]]);
            }
        }
        event.setCanceled(true);
    }

    /** A point in the artist's frame, turned as the blockstate turns the model: (x, z) to (16 - z, x) per quarter. */
    static double[] toWorld(double[] point, int yaw) {
        double x = point[0];
        double z = point[2];
        for (int i = 0; i < Math.floorMod(yaw / 90, 4); i++) {
            double nx = 16.0D - z;
            z = x;
            x = nx;
        }
        return new double[]{x, point[1], z};
    }

    private static void line(VertexConsumer lines, PoseStack.Pose pose, float[] a, float[] b) {
        float dx = b[0] - a[0];
        float dy = b[1] - a[1];
        float dz = b[2] - a[2];
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1.0e-6F) {
            return;
        }
        dx /= length;
        dy /= length;
        dz /= length;
        lines.addVertex(pose, a[0], a[1], a[2]).setColor(0.0F, 0.0F, 0.0F, ALPHA).setNormal(pose, dx, dy, dz);
        lines.addVertex(pose, b[0], b[1], b[2]).setColor(0.0F, 0.0F, 0.0F, ALPHA).setNormal(pose, dx, dy, dz);
    }
}
