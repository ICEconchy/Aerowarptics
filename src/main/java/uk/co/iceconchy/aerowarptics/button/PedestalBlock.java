package uk.co.iceconchy.aerowarptics.button;

import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What the two button pedestals have in common: they stand on a floor, face whoever placed them, and come
 * off if the floor goes.
 *
 * <p>Floor only, because both are pedestals - a column on a foot - and neither model has anything to hang
 * from a wall by. They face the placer because the face they slope toward is the one that is used.
 */
public abstract class PedestalBlock extends HorizontalDirectionalBlock {

    private final List<ModelPart> parts;
    private final VoxelShaper shape;
    private final VoxelShaper collision;

    /**
     * @param parts the model as the artist drew it, sloping toward the north: the hit box follows it, and the
     *              outline is drawn along it (see {@link #outline})
     */
    protected PedestalBlock(Properties properties, List<ModelPart> parts) {
        super(properties);
        this.parts = List.copyOf(parts);
        this.shape = VoxelShaper.forHorizontal(ModelPart.shapeOf(parts, PedestalModels.HIT_SLICE, true),
                Direction.NORTH);
        this.collision = VoxelShaper.forHorizontal(ModelPart.shapeOf(parts, PedestalModels.STAND_SLICE, true),
                Direction.NORTH);
    }

    /**
     * The parts whose edges the client draws as this block's outline, in the artist's frame. A block's own shape
     * can only be upright boxes, and a tilted head built of them draws as a staircase of lines round the model;
     * this is the model's own edges instead.
     */
    public List<ModelPart> outline(BlockState state) {
        return parts;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape.get(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
                                           CollisionContext context) {
        return collision.get(state.getValue(FACING));
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP, SupportType.CENTER);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour,
                                     LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (direction == Direction.DOWN && !state.canSurvive(level, pos)) {
            return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighbour, level, pos, neighbourPos);
    }
}
