package uk.co.iceconchy.aerowarptics.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions;

/**
 * The button pedestals' break particles, spread over the pedestal's overall box as a plain block's are.
 *
 * <p>Minecraft scatters at least eight particles in every box of a block's shape, and the pedestals' hit boxes
 * are hundreds of thin slices following their tilted heads ({@link uk.co.iceconchy.aerowarptics.button.ModelPart}),
 * so breaking one threw out thousands. This is vanilla's own spread, run once over the box round what is stood on.
 */
@OnlyIn(Dist.CLIENT)
public final class PedestalBreakParticles implements IClientBlockExtensions {

    /** Vanilla's spacing between break particles, in blocks. */
    private static final double SPACING = 0.25D;

    @Override
    public boolean addDestroyEffects(BlockState state, Level level, BlockPos pos, ParticleEngine engine) {
        if (!(level instanceof ClientLevel client)) {
            return false;
        }
        VoxelShape shape = state.getCollisionShape(level, pos, CollisionContext.empty());
        if (shape.isEmpty()) {
            return false;
        }
        AABB box = shape.bounds();
        double sx = Math.min(1.0D, box.maxX - box.minX);
        double sy = Math.min(1.0D, box.maxY - box.minY);
        double sz = Math.min(1.0D, box.maxZ - box.minZ);
        int nx = Math.max(2, Mth.ceil(sx / SPACING));
        int ny = Math.max(2, Mth.ceil(sy / SPACING));
        int nz = Math.max(2, Mth.ceil(sz / SPACING));
        for (int i = 0; i < nx; i++) {
            for (int j = 0; j < ny; j++) {
                for (int k = 0; k < nz; k++) {
                    double fx = (i + 0.5D) / nx;
                    double fy = (j + 0.5D) / ny;
                    double fz = (k + 0.5D) / nz;
                    engine.add(new TerrainParticle(client,
                            pos.getX() + box.minX + fx * sx,
                            pos.getY() + box.minY + fy * sy,
                            pos.getZ() + box.minZ + fz * sz,
                            fx - 0.5D, fy - 0.5D, fz - 0.5D, state, pos).updateSprite(state, pos));
                }
            }
        }
        return true;
    }
}
