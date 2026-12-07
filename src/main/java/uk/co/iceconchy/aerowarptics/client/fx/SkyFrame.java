package uk.co.iceconchy.aerowarptics.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

/**
 * Where a Rift Storm hangs the things it draws at infinity: the aurora, the tears, the vortex and the streaks.
 *
 * <p>Each is drawn at a fixed distance from the camera in the sky's own frame - turned with the view, never
 * moved with the player - which is what puts it at infinity: walk a thousand blocks and it has not come any
 * closer, exactly like the stars. The distance is a share of the way to the far plane, past every block the
 * world draws and still inside the plane, so a depth test lets it through only where the sky shows. Each
 * effect takes a slightly different share, so where two cross the nearer one is always the same one.
 *
 * <p>Pulled out of {@link RiftStormAurora}, which was the only one of them until the storm's sky grew more.
 */
@OnlyIn(Dist.CLIENT)
final class SkyFrame {

    private SkyFrame() {
    }

    /**
     * Draws {@code draw} with the GPU's model-view set to the view's turn alone - never its position - which is what
     * keeps these at infinity rather than at a place, exactly as vanilla draws the sky dome. Their vertices are then
     * written in the sky's own frame, untouched by any matrix ({@link #view}).
     *
     * <p>The turn is the event's model-view, the matrix the level renderer was handed, with its translation dropped:
     * the camera's rotation, and under a shader pack also the walking bob, which Iris moves out of the projection and
     * into this matrix ({@code MixinModelViewBobbing}). The camera's bare rotation was used for a day and the storm
     * stopped swaying with the world under a pack (2026-11-17). What is never trusted is where a stage keeps the turn
     * on the stack or in the pose: that changes with what is installed, and each guess failed once in game - turned
     * twice at the sky stage inside an Iris frame (2026-11-06), and glued to the view under Distant Horizons with no
     * pack when the turn was baked into the vertices (2026-11-17). Setting the stack outright and keeping the
     * vertices plain is the same on every path.
     */
    static void turned(RenderLevelStageEvent event, Runnable draw) {
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(event.getModelViewMatrix()).setTranslation(0.0F, 0.0F, 0.0F);
        RenderSystem.applyModelViewMatrix();
        try {
            draw.run();
        } finally {
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /**
     * The matrix their vertices are written with: none, since {@link #turned} has the turn on the stack. Kept as a
     * method so the four effects read the same way and a future frame has one place to change.
     */
    static Matrix4f view(RenderLevelStageEvent event) {
        return new Matrix4f();
    }

    /** How far out something hangs that takes this share of the distance to the far plane. */
    static float radius(float reach) {
        return Minecraft.getInstance().gameRenderer.getDepthFar() * reach;
    }

    /** Vanilla does not draw the sky at all from inside lava or powder snow; neither does the storm. */
    static boolean hidden(RenderLevelStageEvent event) {
        FogType inside = event.getCamera().getFluidInCamera();
        return inside == FogType.LAVA || inside == FogType.POWDER_SNOW;
    }

    /** A point on the sky at a bearing and an elevation, both in radians, {@code radius} from the eye. */
    static void point(float[] out, float bearing, float elevation, float radius) {
        float flat = Mth.cos(elevation) * radius;
        out[0] = Mth.cos(bearing) * flat;
        out[1] = Mth.sin(elevation) * radius;
        out[2] = Mth.sin(bearing) * flat;
    }

    /** An 8-bit alpha and a colour, packed the way the vertex writers take it. */
    static int argb(int rgb, float alpha) {
        return (Mth.clamp(Math.round(alpha * 255.0F), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }
}
