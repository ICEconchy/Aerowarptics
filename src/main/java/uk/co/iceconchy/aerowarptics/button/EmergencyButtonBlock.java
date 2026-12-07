package uk.co.iceconchy.aerowarptics.button;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.foundation.block.IBE;
import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import uk.co.iceconchy.aerowarptics.registry.AWBlockEntities;

import java.util.List;

/**
 * The Emergency Button: a red button under a hinged glass cover, bound to one Rift Drive, that stops its warp.
 *
 * <p>No redstone in or out, by the owner's choice: it is pressed by hand and by nothing else. The cover has a hit
 * box of its own (the owner's, 2026-11-05): clicking the cover lifts it or lets it drop, and only a click on the
 * button itself, which the cover hides until it is lifted, presses - see {@link CoverGeometry}. What a press does
 * is the block entity's business ({@link EmergencyButtonBlockEntity}) and, past that, the drive's
 * ({@link uk.co.iceconchy.aerowarptics.drive.EmergencyStop}).
 *
 * <p>{@link #OPEN} is in the block state only so the hit box can follow the cover; the block entity decides when
 * it moves, and the renderer swings it. {@link #PRESSED} is only how the button looks.
 */
public class EmergencyButtonBlock extends PedestalBlock implements IBE<EmergencyButtonBlockEntity> {

    public static final MapCodec<EmergencyButtonBlock> CODEC = simpleCodec(EmergencyButtonBlock::new);

    public static final BooleanProperty PRESSED = BooleanProperty.create("pressed");
    public static final BooleanProperty OPEN = BooleanProperty.create("open");

    /** The pedestal's hit box, following its tilted head; the cover's is added to it, never cut to the block. */
    private static final VoxelShape BODY_SHAPE =
            ModelPart.shapeOf(PedestalModels.EMERGENCY_BODY, PedestalModels.HIT_SLICE, true);
    private static final VoxelShaper SHUT = VoxelShaper.forHorizontal(Shapes.or(BODY_SHAPE, cover(0.0D)),
            Direction.NORTH);
    private static final VoxelShaper LIFTED = VoxelShaper.forHorizontal(
            Shapes.or(BODY_SHAPE, buttonShape(), cover(LidSwing.OPEN_ANGLE)), Direction.NORTH);

    private static final List<ModelPart> OUTLINE_UP = PedestalModels.emergencyButton(false);
    private static final List<ModelPart> OUTLINE_DOWN = PedestalModels.emergencyButton(true);

    public EmergencyButtonBlock(Properties properties) {
        super(properties, PedestalModels.EMERGENCY_BODY);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)
                .setValue(PRESSED, false).setValue(OPEN, false));
    }

    /** The pedestal and the button; the cover is added where it is drawn, part way through a swing or not. */
    @Override
    public List<ModelPart> outline(BlockState state) {
        return state.getValue(PRESSED) ? OUTLINE_DOWN : OUTLINE_UP;
    }

    private static VoxelShape cover(double swing) {
        return ModelPart.shapeOf(CoverGeometry.coverParts(swing), PedestalModels.HIT_SLICE, false);
    }

    /** The button, as the slices that follow its lean - see {@link CoverGeometry#buttonSteps}. */
    private static VoxelShape buttonShape() {
        VoxelShape button = Shapes.empty();
        for (double[] step : CoverGeometry.buttonSteps()) {
            button = Shapes.or(button, box(step));
        }
        return button;
    }

    private static VoxelShape box(double[] b) {
        return Block.box(b[0], b[1], b[2], b[3], b[4], b[5]);
    }

    @Override
    protected MapCodec<EmergencyButtonBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PRESSED, OPEN);
    }

    /**
     * Never the cover in what is stood on (that is {@link PedestalBlock}'s, from its model's body): something that
     * sticks out of the block's space is not something to stand on.
     *
     * <p>The pedestal and the cover where it stands - which, lifted, is partly above the block: Minecraft takes a click
     * there only when the ray also passes through this block, so it is the face round
     * the button that reliably drops a lifted cover (see {@link CoverGeometry}).
     */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (state.getValue(OPEN) ? LIFTED : SHUT).get(state.getValue(FACING));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        CoverGeometry.Part part = partHit(state, pos, hit.getLocation());
        if (part == CoverGeometry.Part.BODY) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && player instanceof ServerPlayer presser) {
            withBlockEntityDo(level, pos, button -> button.use(presser, part));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Which part of the button a click at {@code where} landed on, worked out in the artist's frame. */
    static CoverGeometry.Part partHit(BlockState state, BlockPos pos, Vec3 where) {
        double x = (where.x - pos.getX()) * 16.0D;
        double y = (where.y - pos.getY()) * 16.0D;
        double z = (where.z - pos.getZ()) * 16.0D;
        double[] model = CoverGeometry.toModel(x, z, modelYaw(state.getValue(FACING)));
        return CoverGeometry.partAt(model[0], y, model[1], state.getValue(OPEN));
    }

    /** The blockstate's y turn for a facing, the model being drawn sloping to the north. */
    public static int modelYaw(Direction facing) {
        return switch (facing) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        IBE.onRemove(state, level, pos, newState);
    }

    @Override
    public Class<EmergencyButtonBlockEntity> getBlockEntityClass() {
        return EmergencyButtonBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends EmergencyButtonBlockEntity> getBlockEntityType() {
        return AWBlockEntities.EMERGENCY_BUTTON.get();
    }
}
