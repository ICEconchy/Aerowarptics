package uk.co.iceconchy.aerowarptics.button;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import uk.co.iceconchy.aerowarptics.registry.AWBlockEntities;

import java.util.List;

/**
 * The Pedestal Button: a stone button on a column, with a Redstone Link built into its back.
 *
 * <p>A press is a stone button's pulse - {@link #PRESS_TICKS}, then it springs back - and it goes two ways at
 * once: into the blocks touching it, strongly into the one it stands on, as any button's does, and out over
 * the link to every receiver on the frequency set in the two slots on the back. Clicking a slot sets its
 * frequency rather than pressing the button; Create's link handler takes those clicks before the block does.
 */
public class PedestalButtonBlock extends PedestalBlock implements IBE<PedestalButtonBlockEntity> {

    public static final MapCodec<PedestalButtonBlock> CODEC = simpleCodec(PedestalButtonBlock::new);

    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    /** A stone button's. */
    public static final int PRESS_TICKS = 20;

    private static final List<ModelPart> OUTLINE_UP = PedestalModels.pedestalButton(false);
    private static final List<ModelPart> OUTLINE_DOWN = PedestalModels.pedestalButton(true);

    public PedestalButtonBlock(Properties properties) {
        super(properties, OUTLINE_UP);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(POWERED, false));
    }

    @Override
    public List<ModelPart> outline(BlockState state) {
        return state.getValue(POWERED) ? OUTLINE_DOWN : OUTLINE_UP;
    }

    @Override
    protected MapCodec<PedestalButtonBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(POWERED);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (state.getValue(POWERED)) {
            return InteractionResult.CONSUME;
        }
        if (!level.isClientSide) {
            setPowered(level, pos, state.setValue(POWERED, true));
            level.scheduleTick(pos, this, PRESS_TICKS);
            level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.6F, 0.6F);
            level.gameEvent(player, GameEvent.BLOCK_ACTIVATE, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(POWERED)) {
            return;
        }
        setPowered(level, pos, state.setValue(POWERED, false));
        level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.6F, 0.5F);
        level.gameEvent(null, GameEvent.BLOCK_DEACTIVATE, pos);
    }

    /** Changes the state, then tells the wiring and the link - the link reads the state it is handed back. */
    private void setPowered(Level level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_ALL);
        updateNeighbours(level, pos);
        withBlockEntityDo(level, pos, PedestalButtonBlockEntity::signalChanged);
    }

    private void updateNeighbours(Level level, BlockPos pos) {
        level.updateNeighborsAt(pos, this);
        level.updateNeighborsAt(pos.below(), this);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!moved && !state.is(newState.getBlock()) && state.getValue(POWERED)) {
            updateNeighbours(level, pos);
        }
        IBE.onRemove(state, level, pos, newState);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWERED) ? 15 : 0;
    }

    /** Strongly into the floor it stands on, as a button on a floor does. */
    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWERED) && direction == Direction.UP ? 15 : 0;
    }

    @Override
    public Class<PedestalButtonBlockEntity> getBlockEntityClass() {
        return PedestalButtonBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends PedestalButtonBlockEntity> getBlockEntityType() {
        return AWBlockEntities.PEDESTAL_BUTTON.get();
    }
}
