package uk.co.iceconchy.aerowarptics.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import uk.co.iceconchy.aerowarptics.AWConfig;
import uk.co.iceconchy.aerowarptics.gate.GateTraversal;
import uk.co.iceconchy.aerowarptics.network.AWNetwork;
import uk.co.iceconchy.aerowarptics.network.ClientboundCorridorVisitPacket;
import uk.co.iceconchy.aerowarptics.trace.Trace;
import uk.co.iceconchy.aerowarptics.util.AWLang;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The way in and out of a corridor on foot.
 *
 * <p>A corridor is otherwise sealed: no way in but on a train, nothing anybody may build in it, and the
 * {@link CorridorWarden} puts anyone standing in one back where they came from. That is right until a train stops
 * in there, at which point the one person who could drive it out is the one person who cannot get to it. So an open
 * gate with track run into it is also a door: right-click the pane in the lane's cell <em>with a wrench</em> and you
 * step into the corridor at that gate's own end, where the train would have gone.
 *
 * <p>The owner's rules (2026-11-02):
 * <ul>
 *   <li>A wrench, in any game mode - anything in {@link #KEYS}, which is Create's wrench and any other mod's tagged
 *   the same way. An empty hand, or anything else, does nothing to the pane.</li>
 *   <li>The pane only. A shut gate has no door: its socket has no shape at all, so it shows nothing and catches
 *   nothing. To get at a train behind a shut gate, dial the gate.</li>
 *   <li>Each mouth is its own gate's: right-click the mouth at either end and you come out on that end's gate's own
 *   track, a step out from the opening and facing away from it - at the gate you went in by, or at the other one,
 *   whichever end you are at. Leaving needs no wrench.</li>
 * </ul>
 *
 * <p>A visit lasts {@link AWConfig#RAIL_VISIT_TICKS}, counted down on the player's own view, and standing on a
 * train does not spend it: the warden stops counting for anybody riding. When it runs out they are put out at the
 * end they came in by, by the same rule as a mouth. A creative operator, whom the warden leaves alone, gets no clock
 * at all - they may stay as long as they like, and leave by a mouth. Nothing here is saved, so a server that
 * restarts with somebody inside has forgotten which end they came in by - the warden then puts them out at the near
 * end's railhead, as it does anybody a train left behind.
 */
public final class CorridorDoor {

    /** What opens the door: a wrench, by the common tag Create's own wrench is in. */
    public static final TagKey<Item> KEYS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/wrench"));

    /** Which corridor somebody went into, and at which end, so a clock that runs out can put them out there. */
    private record Entry(int slot, boolean nearEnd) {
    }

    /**
     * Where one end of a lane puts somebody out of its corridor: its gate's dimension, the track block to stand on,
     * and the way to face.
     */
    record Exit(ResourceKey<Level> dimension, BlockPos stand, Direction facing) {
    }

    private static final Map<UUID, Entry> ENTRIES = new HashMap<>();

    private CorridorDoor() {
    }

    /** Whether this is something that opens the door. */
    public static boolean isKey(ItemStack stack) {
        return stack.is(KEYS);
    }

    /** Whether this player walked in through a gate, and so is a visitor rather than somebody left behind. */
    public static boolean visiting(UUID player) {
        return ENTRIES.containsKey(player);
    }

    /**
     * The corridor track somebody stepping in at one end of a lane arrives beside - where the train would have
     * gone in, or come out. Pure arithmetic.
     *
     * @param nearEnd whether they clicked the gate a train goes <em>in</em> at, rather than the one it comes out of
     */
    static BlockPos landing(RailLane lane, boolean nearEnd) {
        return nearEnd
                ? RailWorks.westTrack(lane.slot())
                : RailWorks.eastTrack(lane.slot(), lane.length());
    }

    /**
     * Where an end of the lane puts somebody out: on that end's gate's own track, one block further from the
     * opening than the track touching it, and facing away - so walking on does not take them straight back in, and
     * the two ends mirror each other. Pure arithmetic.
     *
     * <p>The near end's track runs into the opening along {@code heading}, so out is back the other way. The far
     * end's stub runs out of its opening along {@code farHeading}, onto the apron, so out is further along it.
     *
     * @return {@code null} for the far end of a lane that has none yet
     */
    @Nullable
    static Exit exit(RailLane lane, boolean nearEnd) {
        if (nearEnd) {
            Direction away = lane.heading().getOpposite();
            return new Exit(lane.dimension(), lane.track().relative(away), away);
        }
        if (lane.farDimension() == null || lane.farStub() == null || lane.farHeading() == null) {
            return null;
        }
        return new Exit(lane.farDimension(), lane.farStub().relative(lane.farHeading()), lane.farHeading());
    }

    /**
     * Whether a mouth at this x is the near end's - the west one, where a train goes in - rather than the far
     * end's. Pure arithmetic: whichever end it is nearer.
     */
    static boolean nearMouth(int mouthX, int length) {
        return Math.abs(mouthX - CorridorSlots.westMouth()) <= Math.abs(mouthX - CorridorSlots.eastMouth(length));
    }

    /** How long a visit lasts, in ticks. A player who was left behind by a train gets the short grace instead. */
    public static int visitTicks() {
        return AWConfig.RAIL_VISIT_TICKS.get();
    }

    static void forget(UUID player) {
        ENTRIES.remove(player);
    }

    /**
     * Forgets which end anybody came in by, once they are out of the corridor already.
     *
     * <p>Only for players who are online and somewhere else: one who logged out inside keeps it, so that a clock
     * running out after they log in again still puts them out at the end they came in by.
     */
    static void prune(MinecraftServer server, ServerLevel corridor) {
        ENTRIES.keySet().removeIf(id -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            return player != null && player.level() != corridor;
        });
    }

    static void clear() {
        ENTRIES.clear();
    }

    /**
     * Steps into the corridor through a gate's opening. The caller has already checked for a wrench.
     *
     * @param cell the cell of the opening that was clicked, which must be one a lane runs through
     */
    public static InteractionResult enter(ServerLevel level, BlockPos cell, ServerPlayer player) {
        MinecraftServer server = level.getServer();
        RailLaneRegistry.End end = RailLaneRegistry.get(server).atCell(level.dimension(), cell);
        if (end == null) {
            return InteractionResult.PASS; // not a lane's cell: an ordinary gate opening, to be walked through
        }
        ServerLevel corridor = RailCorridor.level(server);
        if (corridor == null) {
            return InteractionResult.PASS;
        }
        RailLane lane = end.lane();
        BlockPos track = landing(lane, end.nearEnd());
        // Beside the track rather than on it, and facing down the corridor: a visitor is there to look at a train,
        // not to be the thing it runs into.
        Direction along = end.nearEnd() ? Direction.EAST : Direction.WEST;
        Vec3 stand = new Vec3(track.getX() + 0.5D, track.getY(), track.getZ() + 1.5D);
        float yaw = GateTraversal.yawOfDirection(Vec3.atLowerCornerOf(along.getNormal()));

        RailWorks.holdCorridor(corridor, lane.slot(), lane.length());
        ENTRIES.put(player.getUUID(), new Entry(lane.slot(), end.nearEnd()));
        player.teleportTo(corridor, stand.x, stand.y, stand.z, yaw, 0.0F);
        player.fallDistance = 0.0F;
        // No clock for a creative operator: the warden never puts one out, so a clock would count down to nothing.
        if (!CorridorWarden.exempt(player)) {
            AWNetwork.sendTo(player, ClientboundCorridorVisitPacket.left(visitTicks()));
        }
        Trace.log(Trace.RAIL, "{} stepped into corridor {} at its {} end", Trace.who(player), lane.slot(),
                end.nearEnd() ? "near" : "far");
        return InteractionResult.SUCCESS;
    }

    /**
     * Steps out of the corridor by a mouth, onto that mouth's own gate's track. Anybody may, wrench or no, visitor
     * or a rider a train left behind.
     */
    public static InteractionResult leave(ServerLevel corridor, BlockPos mouth, ServerPlayer player) {
        if (!RailCorridor.isCorridor(corridor)) {
            return InteractionResult.PASS;
        }
        int slot = CorridorSlots.slotAt(mouth.getZ());
        RailLane lane = slot < 0 ? null : RailLaneRegistry.get(corridor.getServer()).inSlot(slot);
        if (lane == null) {
            return InteractionResult.PASS;
        }
        return putOut(corridor.getServer(), player, lane, nearMouth(mouth.getX(), lane.length()),
                "gate.rail.stepped_back")
                ? InteractionResult.SUCCESS
                : InteractionResult.PASS;
    }

    /**
     * Puts a visitor whose clock has run out at the end they came in by, if this is one who stepped in.
     *
     * @return whether they were a visitor of a lane still standing, and were put out
     */
    static boolean sendBack(MinecraftServer server, ServerPlayer player) {
        Entry entry = ENTRIES.get(player.getUUID());
        RailLane lane = entry == null ? null : RailLaneRegistry.get(server).inSlot(entry.slot());
        return lane != null && putOut(server, player, lane, entry.nearEnd(), "gate.rail.rescued");
    }

    /**
     * Puts a player out of the corridor at one end of a lane: off anything they are riding, onto that end's gate's
     * track, clock taken down, forgotten as a visitor.
     *
     * @param message the line said on their view as they arrive
     * @return whether that end exists to be put out at
     */
    static boolean putOut(MinecraftServer server, ServerPlayer player, RailLane lane, boolean nearEnd,
                          String message) {
        Exit exit = exit(lane, nearEnd);
        ServerLevel to = exit == null ? null : server.getLevel(exit.dimension());
        if (exit == null || to == null) {
            return false;
        }
        if (player.isPassenger()) {
            player.stopRiding();
        }
        float yaw = GateTraversal.yawOfDirection(Vec3.atLowerCornerOf(exit.facing().getNormal()));
        BlockPos stand = exit.stand();
        player.teleportTo(to, stand.getX() + 0.5D, stand.getY() + 0.1D, stand.getZ() + 0.5D, yaw, 0.0F);
        player.fallDistance = 0.0F;
        AWNetwork.sendTo(player, ClientboundCorridorVisitPacket.gone());
        player.displayClientMessage(AWLang.translate(message).component(), true);
        forget(player.getUUID());
        Trace.log(Trace.RAIL, "{} put out of corridor {} at its {} end, {} in {}", Trace.who(player), lane.slot(),
                nearEnd ? "near" : "far", Trace.pos(stand), exit.dimension().location());
        return true;
    }

    /** Tells one visitor what is left of their visit, for the clock on their view. */
    static void tell(ServerPlayer player, int ticksLeft) {
        AWNetwork.sendTo(player, ClientboundCorridorVisitPacket.left(ticksLeft));
    }

    /** Takes the clock off a visitor the corridor will never put out, who has no visit to count down. */
    static void hideClock(ServerPlayer player) {
        AWNetwork.sendTo(player, ClientboundCorridorVisitPacket.gone());
    }
}
