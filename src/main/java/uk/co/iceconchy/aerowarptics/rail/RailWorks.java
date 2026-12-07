package uk.co.iceconchy.aerowarptics.rail;

import com.simibubi.create.Create;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import com.simibubi.create.foundation.block.ProperWaterloggedBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import uk.co.iceconchy.aerowarptics.AWConfig;
import uk.co.iceconchy.aerowarptics.AeroWarptics;
import uk.co.iceconchy.aerowarptics.gate.GateFailure;
import uk.co.iceconchy.aerowarptics.gate.RiftGate;
import uk.co.iceconchy.aerowarptics.gate.RiftGateBlockEntity;
import uk.co.iceconchy.aerowarptics.gate.RiftGateRegistry;
import uk.co.iceconchy.aerowarptics.gate.RiftSocketBlock;
import uk.co.iceconchy.aerowarptics.hold.Holds;
import uk.co.iceconchy.aerowarptics.registry.AWBlocks;
import uk.co.iceconchy.aerowarptics.trace.Trace;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Lays and takes up the parts of a railhead that this mod puts down itself - its corridor - and makes and lets go of
 * links between railheads.
 *
 * <h2>How track is bound</h2>
 * Exactly as Create binds the two ends of a Nether portal's track, because Create is what will read them: each end
 * is a track block in its portal shape for the way it points, with a block entity, and each block entity names the
 * other's dimension and position. Create lays the first pair itself - it asks {@link RiftPortalTracks} where the
 * far side of the "portal" is, and puts the corridor's west track there. A link binds a corridor's east end to
 * another railhead's own track the same way ({@link #link}, {@link #reconcile}).
 *
 * <h2>Taking a bound track up</h2>
 * A Create portal track destroys the track it is bound to when it is removed - loading that track's chunk to do so
 * if it has to. That is right for a Nether portal and wrong here, where a link is changed by binding one end
 * elsewhere and keeping the other. So every bound track this takes up or binds anew has its binding cleared first
 * ({@link #unbind}), and its partner is dealt with deliberately. A railhead lent to a link leaves its own corridor's
 * west end unbound for the same reason.
 *
 * <h2>Loading</h2>
 * Nothing here loads a chunk itself. The corridor is in a dimension of void, and its chunks are held through
 * {@link Holds#ground} before anything is put in them. A railhead's own track is only rebound while its chunk is
 * loaded: {@link #reconcile} runs for every railhead each work interval, so a link changed while it was away lands
 * when it is next loaded.
 */
@EventBusSubscriber(modid = AeroWarptics.MODID)
public final class RailWorks {

    /** How long a hold on ground being worked on lasts. Renewed while the work is waiting. */
    private static final int WORKS_LIFESPAN = 300;

    private static final TicketType<ChunkPos> RAIL_WORKS =
            TicketType.create("aerowarptics:rail_works", Comparator.comparingLong(ChunkPos::toLong), WORKS_LIFESPAN);

    /**
     * Chunks round a far stub held while it is laid: block-ticking out to two chunks either way, which takes in a
     * station built just beyond the apron.
     */
    private static final int FAR_HOLD_RADIUS = 3;

    /** Ticks between looks at lanes waiting for a far end, and stubs waiting to be taken up. */
    private static final int WORK_INTERVAL = 20;

    /** How high a mouth's sheet of shimmer stands, from the track up. */
    private static final int MOUTH_HEIGHT = 4;

    private RailWorks() {
    }

    // ------------------------------------------------------------- corridor

    /**
     * Lays a corridor: a barrier floor, a mouth at each end, and straight track between them - all but the two
     * tracks at the ends, which are bound to the gates and laid as they are bound.
     *
     * @param material the track block to lay, the one the player ran into the gate
     */
    public static void layCorridor(ServerLevel corridor, int slot, int length, Block material) {
        holdCorridor(corridor, slot, length);
        int z = CorridorSlots.z(slot);
        int y = CorridorSlots.TRACK_Y;
        int flags = Block.UPDATE_CLIENTS;
        for (int x = -1; x <= length + 1; x++) {
            for (int dz = -1; dz <= 1; dz++) {
                corridor.setBlock(new BlockPos(x, y - 1, z + dz), Blocks.BARRIER.defaultBlockState(), flags);
            }
        }
        for (int mouth : new int[] {CorridorSlots.westMouth(), CorridorSlots.eastMouth(length)}) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy < MOUTH_HEIGHT; dy++) {
                    corridor.setBlock(new BlockPos(mouth, y + dy, z + dz),
                            AWBlocks.CORRIDOR_MOUTH.get().defaultBlockState(), flags);
                }
            }
        }
        BlockState straight = straight(material, Direction.Axis.X);
        for (int x = CorridorSlots.westTrack() + 1; x < CorridorSlots.eastTrack(length); x++) {
            // A full update, so Create's track ticks and joins the run into one stretch of its graph.
            corridor.setBlock(new BlockPos(x, y, z), straight, Block.UPDATE_ALL);
        }
        joinGraph(corridor, new BlockPos(CorridorSlots.westTrack() + 1, y, z));
        Trace.log(Trace.RAIL, "laid corridor {} ({} blocks of {})", slot, length,
                BuiltInRegistries.BLOCK.getKey(material));
    }

    /** Takes a corridor up entirely, leaving the void it was laid in. */
    public static void clearCorridor(ServerLevel corridor, int slot, int length) {
        holdCorridor(corridor, slot, length);
        int z = CorridorSlots.z(slot);
        int y = CorridorSlots.TRACK_Y;
        // The bound ends first, unbound, so neither reaches out to destroy what it is bound to.
        unbind(corridor, new BlockPos(CorridorSlots.westTrack(), y, z));
        unbind(corridor, new BlockPos(CorridorSlots.eastTrack(length), y, z));
        for (int x = CorridorSlots.westTrack(); x <= CorridorSlots.eastTrack(length); x++) {
            corridor.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (int x = -1; x <= length + 1; x++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = -1; dy < MOUTH_HEIGHT; dy++) {
                    BlockPos pos = new BlockPos(x, y + dy, z + dz);
                    if (!corridor.getBlockState(pos).isAir()) {
                        corridor.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
        RailPoints.disturbed();
        Trace.log(Trace.RAIL, "took up corridor {}", slot);
    }

    public static BlockPos westTrack(int slot) {
        return new BlockPos(CorridorSlots.westTrack(), CorridorSlots.TRACK_Y, CorridorSlots.z(slot));
    }

    public static BlockPos eastTrack(int slot, int length) {
        return new BlockPos(CorridorSlots.eastTrack(length), CorridorSlots.TRACK_Y, CorridorSlots.z(slot));
    }

    /**
     * Holds every chunk of a corridor at block-ticking level while it is worked on.
     *
     * <p>Every chunk, each the centre of its own ticket: a region ticket of radius one is block-ticking only at its
     * centre, and its ring is not. Create joins a track into its graph from a scheduled tick on the block, and a
     * scheduled tick in a chunk that does not block-tick never runs - so held every other chunk, as this once was,
     * half the corridor's track was never part of any graph and no train could find a path through it.
     */
    static void holdCorridor(ServerLevel corridor, int slot, int length) {
        int chunkZ = CorridorSlots.z(slot) >> 4;
        for (int chunkX = (CorridorSlots.westMouth() - 1) >> 4; chunkX <= (length + 1) >> 4; chunkX++) {
            Holds.ground(corridor, RAIL_WORKS, new ChunkPos(chunkX, chunkZ), 1);
        }
    }

    /**
     * Joins track just laid into Create's graph now, rather than waiting for its scheduled tick.
     *
     * <p>A belt and braces: the tick still comes, and asks again, which Create takes in its stride. But a lane that
     * waited for it was only as good as the chunks' ticket levels at the moment, and a train's path search sees the
     * graph, not the blocks.
     *
     * <p>Every join is also a disturbance: Create tears the graph down before it builds it again, and takes every
     * station, signal and observer on it off as it goes. {@link RailPoints} puts them back.
     */
    private static void joinGraph(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof TrackBlock) {
            TrackPropagator.onRailAdded(level, pos, state);
            RailPoints.disturbed();
        }
    }

    // ----------------------------------------------------------------- links

    /**
     * Links two railheads: {@code from}'s corridor comes out at {@code to}'s track. Whatever either was linked to
     * before is let go first.
     *
     * <p>The records change at once; the blocks follow in {@link #reconcile}, now for whatever is loaded and later
     * for whatever is not. Until both ends are bound Create sees no way through, so no train paths into the corridor
     * early - and a train's schedule retries on its own.
     */
    public static void link(MinecraftServer server, RailLane from, RailLane to) {
        RailLaneRegistry lanes = RailLaneRegistry.get(server);
        RailLane fresh = lanes.get(from.id());
        RailLane other = lanes.get(to.id());
        if (fresh == null || other == null || fresh.id().equals(other.id())) {
            return;
        }
        if (other.id().equals(fresh.linkedTo())) {
            return; // already so
        }
        unlink(server, fresh);
        unlink(server, lanes.get(other.id()));
        fresh = lanes.get(from.id());
        other = lanes.get(to.id());
        if (fresh == null || other == null) {
            return;
        }
        lanes.put(fresh.linkedWith(other));
        lanes.put(other.borrowed(fresh.id()));
        unsettle(fresh.id());
        unsettle(other.id());
        Trace.log(Trace.RAIL, "railhead {} into {} linked to railhead {} into {}", fresh.id(), fresh.gate(),
                other.id(), other.gate());
        reconcile(server, lanes.get(other.id()));
        reconcile(server, lanes.get(fresh.id()));
    }

    /** Lets go of whichever link a railhead is in, either way round. */
    public static void unlink(MinecraftServer server, @Nullable RailLane lane) {
        if (lane == null || !lane.inLink()) {
            return;
        }
        RailLaneRegistry lanes = RailLaneRegistry.get(server);
        RailLane owner = lane.linkedTo() != null ? lane : lanes.get(lane.borrowedBy());
        RailLane lent = lane.linkedTo() != null ? lanes.get(lane.linkedTo()) : lane;
        if (owner != null) {
            lanes.put(owner.unlinked());
            unsettle(owner.id());
        }
        if (lent != null && lent.borrowedBy() != null) {
            lanes.put(lent.borrowed(null));
            unsettle(lent.id());
        }
        Trace.log(Trace.RAIL, "railhead {} unlinked from railhead {}", owner == null ? "?" : owner.id(),
                lent == null ? "?" : lent.id());
        if (owner != null) {
            reconcile(server, lanes.get(owner.id()));
        }
        if (lent != null) {
            reconcile(server, lanes.get(lent.id()));
        }
    }

    /**
     * Railheads whose blocks may not match their records yet. Only these have their ground held loaded while
     * {@link #reconcile} sees to them - every other railhead is reconciled only as far as it happens to be loaded, so
     * a server's corridors are not held loaded round the clock. Server thread only, and not saved: after a restart a
     * mismatch is found again when a train waits on it ({@link #linkBound}) or its chunks load.
     */
    private static final Set<UUID> UNSETTLED = new HashSet<>();

    /** Says a railhead's blocks may not match its records, so its ground is held until they do. */
    static void unsettle(@Nullable UUID railhead) {
        if (railhead != null) {
            UNSETTLED.add(railhead);
        }
    }

    /**
     * Whether a railhead's link is bound both ways in the world, not just in the records - its corridor's east end to
     * the linked railhead's track, and that track back. Reads only what is loaded, and says no for anything that is
     * not, asking for it to be loaded: a train is let into a corridor only when it can come out.
     */
    static boolean linkBound(MinecraftServer server, RailLane lane) {
        RailLane partner = RailLaneRegistry.get(server).get(lane.linkedTo());
        ServerLevel corridor = RailCorridor.level(server);
        ServerLevel partnerLevel = partner == null ? null : server.getLevel(partner.dimension());
        if (!lane.ready() || partner == null || corridor == null || partnerLevel == null) {
            return false;
        }
        BlockPos east = eastTrack(lane.slot(), lane.length());
        boolean bound = corridor.isLoaded(east) && partnerLevel.isLoaded(partner.track())
                && boundTo(corridor, east, partnerLevel, partner.track())
                && boundTo(partnerLevel, partner.track(), corridor, east);
        if (!bound) {
            unsettle(lane.id());
            unsettle(partner.id());
        }
        return bound;
    }

    /**
     * Makes the blocks match the records for one railhead: its track bound to its own corridor's west end, or into
     * the corridor that borrowed it; that west end bound to the track only while it is not lent; and its corridor's
     * east end either a portal track bound to the linked railhead's track, or nothing.
     *
     * <p>Run every work interval for every railhead. Nothing is bound to a place that is not loaded, because Create
     * reads the far side of a binding as it joins the graph and would load it on the spot; an {@link #unsettle}d
     * railhead has the ground it needs held instead, and is seen to once it is there. Every binding changed is joined
     * into Create's graph again, and the graphs around it are split where they have come apart.
     */
    static void reconcile(MinecraftServer server, @Nullable RailLane lane) {
        if (lane == null || lane.state() == RailLaneState.LEGACY) {
            if (lane != null) {
                UNSETTLED.remove(lane.id());
            }
            return;
        }
        ServerLevel corridor = RailCorridor.level(server);
        ServerLevel level = server.getLevel(lane.dimension());
        if (corridor == null || level == null) {
            return;
        }
        boolean wanted = UNSETTLED.contains(lane.id());
        RailLaneRegistry lanes = RailLaneRegistry.get(server);
        RailLane borrower = lanes.get(lane.borrowedBy());
        RailLane partner = lanes.get(lane.linkedTo());
        ServerLevel partnerLevel = partner == null ? null : server.getLevel(partner.dimension());
        BlockPos west = westTrack(lane.slot());
        BlockPos east = eastTrack(lane.slot(), lane.length());
        BlockPos into = borrower != null ? eastTrack(borrower.slot(), borrower.length()) : west;
        boolean corridorHere = corridor.isLoaded(west) && corridor.isLoaded(east);
        boolean intoHere = corridor.isLoaded(into);
        boolean trackHere = level.isLoaded(lane.track());
        boolean partnerHere = partner == null || partnerLevel == null || partnerLevel.isLoaded(partner.track());
        if (wanted) {
            if (!corridorHere) {
                holdCorridor(corridor, lane.slot(), lane.length());
            }
            if (!intoHere && borrower != null) {
                holdCorridor(corridor, borrower.slot(), borrower.length());
            }
            if (!trackHere) {
                holdGround(level, lane.track());
            }
            if (!partnerHere) {
                holdGround(partnerLevel, partner.track());
            }
        }
        boolean settled = corridorHere && intoHere && trackHere && partnerHere;

        // The railhead's own track: into its own corridor, or into the one that borrowed it.
        if (trackHere && intoHere && RiftPortalTracks.isPortalTrack(level, lane.track())
                && !boundTo(level, lane.track(), corridor, into)) {
            rebind(level, lane.track(), corridor.dimension(), into);
            joinGraph(level, lane.track());
            splitNear(level, lane.track());
        }
        if (corridorHere) {
            // Its corridor's west end: bound to the track only while the track is its own.
            if (corridor.getBlockState(west).getBlock() instanceof TrackBlock) {
                if (borrower == null && trackHere && !boundTo(corridor, west, level, lane.track())) {
                    rebind(corridor, west, lane.dimension(), lane.track());
                    joinGraph(corridor, west);
                    splitNear(corridor, west);
                } else if (borrower != null && isBound(corridor, west)) {
                    unbind(corridor, west);
                    joinGraph(corridor, west);
                    splitNear(corridor, west);
                }
            }
            // Its corridor's east end: a portal to the linked railhead's track, or nothing.
            BlockState there = corridor.getBlockState(east);
            if (partner != null && partnerLevel != null && lane.ready()) {
                if (partnerHere) {
                    if (!(there.getBlock() instanceof TrackBlock)) {
                        Block material = BuiltInRegistries.BLOCK.getOptional(lane.material())
                                .filter(block -> block instanceof TrackBlock)
                                .orElse(com.simibubi.create.AllBlocks.TRACK.get());
                        corridor.setBlock(east, portal(material, Direction.EAST), Block.UPDATE_ALL);
                    }
                    if (!boundTo(corridor, east, partnerLevel, partner.track())) {
                        rebind(corridor, east, partner.dimension(), partner.track());
                        joinGraph(corridor, east);
                        splitNear(corridor, east);
                    }
                }
            } else if (there.getBlock() instanceof TrackBlock) {
                unbind(corridor, east);
                corridor.setBlock(east, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                RailPoints.disturbed();
            }
        }
        if (settled) {
            UNSETTLED.remove(lane.id());
        }
    }

    /** Binds a portal track to somewhere new, letting go of where it was bound before without destroying that. */
    private static void rebind(ServerLevel level, BlockPos pos, ResourceKey<Level> otherDimension, BlockPos other) {
        unbind(level, pos);
        bind(level, pos, otherDimension, other);
    }

    private static boolean isBound(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TrackBlockEntity track && track.boundLocation != null;
    }

    /**
     * Splits every graph with a node near here that has come apart.
     *
     * <p>Create splits a graph only when track is taken up. A link changed by binding alone would leave the graph it
     * changed whole, with a half no train can reach any more - and a schedule naming a station on that half would
     * find it and then fail to path, rather than asking for the link back.
     */
    private static void splitNear(ServerLevel level, BlockPos pos) {
        Vec3 at = Vec3.atBottomCenterOf(pos);
        for (TrackGraph graph : java.util.List.copyOf(Create.RAILWAYS.trackNetworks.values())) {
            for (TrackNodeLocation node : graph.getNodes()) {
                if (node.getDimension().equals(level.dimension()) && node.getLocation().distanceToSqr(at) <= 9.0D) {
                    Create.RAILWAYS.updateSplitGraph(level, graph);
                    break;
                }
            }
        }
        RailPoints.disturbed();
    }

    /**
     * A lane saved before railheads: its old stub out of the far gate and its corridor's east track are taken up
     * once, and it is left a railhead standing alone.
     */
    static void migrate(MinecraftServer server, RailLane lane) {
        if (lane.state() != RailLaneState.LEGACY) {
            return;
        }
        takeUpFar(server, lane);
        RailLaneRegistry.get(server).put(lane.unlinked());
        Trace.log(Trace.RAIL, "lane {} into {} is a railhead now; its old far stub is taken up", lane.id(),
                lane.gate());
    }

    /**
     * Takes up a corridor's east track, and for a legacy lane the stub it was bound to out of the far gate.
     *
     * <p>A stub in chunks that are not loaded is left where it is and owed a tidy-up, rather than loaded now to be
     * taken away - see {@link RailLaneRegistry.Cleanup}.
     */
    public static void takeUpFar(MinecraftServer server, RailLane lane) {
        ServerLevel corridor = RailCorridor.level(server);
        if (corridor != null) {
            holdCorridor(corridor, lane.slot(), lane.length());
            BlockPos east = eastTrack(lane.slot(), lane.length());
            unbind(corridor, east);
            corridor.setBlock(east, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            RailPoints.disturbed();
        }
        if (lane.state() != RailLaneState.LEGACY || lane.farDimension() == null || lane.farStub() == null
                || lane.farCell() == null) {
            return; // a linked railhead's far track is the other railhead's own, never ours to take up
        }
        RailLaneRegistry.Cleanup owed = new RailLaneRegistry.Cleanup(lane.farDimension(), lane.farStub(),
                lane.farCell());
        ServerLevel farLevel = server.getLevel(lane.farDimension());
        if (farLevel == null || !farLevel.isLoaded(lane.farStub())) {
            RailLaneRegistry.get(server).owe(owed);
            Trace.log(Trace.RAIL, "lane {}'s old far stub at {} is not loaded; it is taken up when it next is",
                    lane.id(), Trace.pos(lane.farStub()));
            return;
        }
        settle(server, farLevel, owed, lane.id());
    }

    /**
     * Takes a lane's near end up, leaving the player's own track as ordinary straight track.
     *
     * <p>Only once the cell it pointed into is no longer a portal - the gate has emptied it - or Create's first tick
     * on the track would find the portal still there and ask for the lane all over again.
     */
    public static void takeUpNear(MinecraftServer server, RailLane lane) {
        ServerLevel level = server.getLevel(lane.dimension());
        if (level == null || !level.isLoaded(lane.track())) {
            return;
        }
        unbind(level, lane.track());
        BlockState there = level.getBlockState(lane.track());
        if (there.getBlock() instanceof TrackBlock && there.getValue(TrackBlock.SHAPE).isPortal()) {
            level.setBlock(lane.track(), there.setValue(TrackBlock.SHAPE,
                    lane.heading().getAxis() == Direction.Axis.X ? TrackShape.XO : TrackShape.ZO)
                    .setValue(TrackBlock.HAS_BE, false), Block.UPDATE_ALL);
            RailPoints.disturbed();
        }
    }

    /**
     * Takes up one owed stub, now that it is loaded: the stub, and the socket beside it if no lane still runs
     * through that cell and the gate is shut.
     *
     * @param except a lane whose own cells do not count as still in use, because it is the one being taken up
     */
    private static void settle(MinecraftServer server, ServerLevel level, RailLaneRegistry.Cleanup owed,
                               @Nullable UUID except) {
        RailLaneRegistry lanes = RailLaneRegistry.get(server);
        RailLane now = lanes.atTrack(owed.dimension(), owed.stub());
        if (now != null && !now.id().equals(except)) {
            // Laid again since - a lane came back out of the same place. Not ours to take up any more.
            lanes.settled(owed);
            return;
        }
        unbind(level, owed.stub());
        BlockState stub = level.getBlockState(owed.stub());
        if (stub.getBlock() instanceof TrackBlock && stub.getValue(TrackBlock.SHAPE).isPortal()) {
            level.setBlock(owed.stub(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        if (level.getBlockState(owed.cell()).is(AWBlocks.RIFT_SOCKET.get()) && !cellInUse(lanes, owed, except)) {
            level.setBlock(owed.cell(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        lanes.settled(owed);
        RailPoints.disturbed();
        Trace.log(Trace.RAIL, "took up an old far stub at {} in {}", Trace.pos(owed.stub()),
                owed.dimension().location());
    }

    private static boolean cellInUse(RailLaneRegistry lanes, RailLaneRegistry.Cleanup owed, @Nullable UUID except) {
        for (RailLane lane : lanes.all()) {
            if (lane.id().equals(except)) {
                continue;
            }
            if (lane.dimension().equals(owed.dimension()) && lane.cell().equals(owed.cell())
                    || owed.dimension().equals(lane.farDimension()) && owed.cell().equals(lane.farCell())) {
                return true;
            }
        }
        return false;
    }

    // -------------------------------------------------------------- binding

    /** A track block in its portal shape, pointing into the portal the way given, with its block entity. */
    static BlockState portal(Block material, Direction towardPortal) {
        return material.defaultBlockState()
                .setValue(TrackBlock.SHAPE, TrackShape.asPortal(towardPortal))
                .setValue(TrackBlock.HAS_BE, true);
    }

    static BlockState straight(Block material, Direction.Axis axis) {
        return material.defaultBlockState()
                .setValue(TrackBlock.SHAPE, axis == Direction.Axis.X ? TrackShape.XO : TrackShape.ZO);
    }

    private static void bind(ServerLevel level, BlockPos pos, ResourceKey<Level> otherDimension, BlockPos other) {
        if (level.getBlockEntity(pos) instanceof TrackBlockEntity track) {
            track.bind(otherDimension, other);
        }
    }

    /**
     * Forgets what a portal track is bound to, so that removing it does not reach out and destroy its partner.
     */
    static void unbind(ServerLevel level, BlockPos pos) {
        if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof TrackBlockEntity track
                && track.boundLocation != null) {
            track.boundLocation = null;
            track.setChanged();
        }
    }

    private static boolean boundTo(ServerLevel level, BlockPos pos, ServerLevel other, BlockPos otherPos) {
        return level.getBlockEntity(pos) instanceof TrackBlockEntity track && track.boundLocation != null
                && other.dimension().equals(track.boundLocation.getFirst())
                && otherPos.equals(track.boundLocation.getSecond());
    }

    private static void holdGround(ServerLevel level, BlockPos pos) {
        holdGround(level, pos, 1);
    }

    private static void holdGround(ServerLevel level, BlockPos pos, int radius) {
        Holds.ground(level, RAIL_WORKS, new ChunkPos(pos), radius);
    }

    private static RailLane settle(RailLaneRegistry lanes, RailLane lane, RailLaneState state) {
        if (lane.state() == state) {
            return lane;
        }
        RailLane next = lane.withState(state);
        lanes.put(next);
        return next;
    }

    /** Takes a railhead up entirely - its link, its track's portal shape and its corridor - and forgets it. */
    public static void tearDown(MinecraftServer server, RailLane lane, String why) {
        // Out of its link first, so the railhead at the other end gets its own track back and nothing of it is
        // taken up with this one.
        unlink(server, lane);
        RailLane now = RailLaneRegistry.get(server).get(lane.id());
        lane = now != null ? now : lane;
        takeUpFar(server, lane);
        takeUpNear(server, lane);
        ServerLevel corridor = RailCorridor.level(server);
        if (corridor != null) {
            clearCorridor(corridor, lane.slot(), lane.length());
        }
        RailLaneRegistry.get(server).remove(lane.id());
        Trace.log(Trace.RAIL, "lane {} into {} taken up: {}", lane.id(), lane.gate(), why);
    }

    // ------------------------------------------------------------------ tick

    /**
     * Corridor ends Create is about to lay - a provider hands Create the place and Create lays the track there once
     * the provider has returned - to be joined into the graph on the next tick, when they are there.
     */
    private static final java.util.Set<BlockPos> TO_JOIN = new java.util.HashSet<>();

    /** Asks for a corridor end Create is laying now to be joined into the graph next tick. */
    static void joinSoon(BlockPos corridorTrack) {
        TO_JOIN.add(corridorTrack.immutable());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!TO_JOIN.isEmpty()) {
            ServerLevel corridor = RailCorridor.level(server);
            if (corridor != null) {
                for (BlockPos pos : TO_JOIN) {
                    if (corridor.isLoaded(pos)) {
                        joinGraph(corridor, pos);
                    }
                }
            }
            TO_JOIN.clear();
        }
        long now = server.overworld().getGameTime();
        // Every tick, and above the works interval below: the drain just above may have joined a graph, and the
        // points it knocked off are put back a tick or two later rather than on the next twentieth.
        RailPoints.tick(server, now);
        if (now % WORK_INTERVAL != 0L) {
            return;
        }
        RailLaneRegistry lanes = RailLaneRegistry.get(server);
        for (RailLane lane : lanes.all()) {
            RailLane current = lanes.get(lane.id());
            if (current == null) {
                continue;
            }
            if (current.state() == RailLaneState.LEGACY) {
                migrate(server, current);
            } else {
                reconcile(server, current);
            }
        }
        RailRouting.dropForbidden(server);
        RailRouting.idleFallback(server);
        for (RailLaneRegistry.Cleanup owed : lanes.cleanups()) {
            ServerLevel level = server.getLevel(owed.dimension());
            if (level == null) {
                lanes.settled(owed);
                continue;
            }
            holdGround(level, owed.stub());
            if (level.isLoaded(owed.stub())) {
                settle(server, level, owed, null);
            }
        }
    }
}
