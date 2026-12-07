package uk.co.iceconchy.aerowarptics.button;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import net.createmod.catnip.math.AngleHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * One of the Pedestal Button's two frequency slots, on the plates on its back.
 *
 * <p>Not Create's {@code RedstoneLinkFrequencySlot}: that one reads the six-way facing of Create's own link
 * block, which this block does not have, and would throw on the first hover. The box is turned the way Create
 * turns a box on a side ({@code ValueBoxTransform.Sided}), so the items in it read the right way round.
 */
public class PedestalFrequencySlot extends ValueBoxTransform.Dual {

    public PedestalFrequencySlot(boolean first) {
        super(first);
    }

    @Override
    public Vec3 getLocalOffset(LevelAccessor level, BlockPos pos, BlockState state) {
        return PedestalPlates.centre(state.getValue(PedestalButtonBlock.FACING), isFirst());
    }

    @Override
    public void rotate(LevelAccessor level, BlockPos pos, BlockState state, PoseStack ms) {
        Direction back = state.getValue(PedestalButtonBlock.FACING).getOpposite();
        ms.mulPose(Axis.YP.rotationDegrees(AngleHelper.horizontalAngle(back) + 180.0F));
    }

    /** The plates are 4px square, smaller than a Redstone Link's, so the boxes are too. */
    @Override
    public float getScale() {
        return 0.4F;
    }
}
