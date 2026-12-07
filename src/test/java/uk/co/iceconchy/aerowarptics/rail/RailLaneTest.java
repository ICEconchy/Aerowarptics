package uk.co.iceconchy.aerowarptics.rail;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A railhead's record, its links, and the registry that finds one from its track or its cell.
 */
class RailLaneTest {

    private static final ResourceKey<Level> OVERWORLD =
            ResourceKey.create(Registries.DIMENSION, ResourceLocation.withDefaultNamespace("overworld"));
    private static final ResourceKey<Level> NETHER =
            ResourceKey.create(Registries.DIMENSION, ResourceLocation.withDefaultNamespace("the_nether"));
    private static final ResourceLocation TRACK = ResourceLocation.fromNamespaceAndPath("create", "track");

    private static RailLane lane(UUID gate, int slot) {
        return RailLane.laid(gate, OVERWORLD, new BlockPos(2, 64, -1 - slot), new BlockPos(2, 64, 0), Direction.SOUTH,
                slot, 160, TRACK);
    }

    /** A railhead into another gate, in the Nether. */
    private static RailLane other(UUID gate, int slot) {
        return RailLane.laid(gate, NETHER, new BlockPos(10, 40, 8), new BlockPos(10, 40, 7), Direction.NORTH, slot,
                160, TRACK);
    }

    @Test
    void aLinkedRailheadSavesAndLoadsWhole() {
        RailLane far = other(UUID.randomUUID(), 1);
        RailLane linked = lane(UUID.randomUUID(), 3).linkedWith(far);
        CompoundTag tag = linked.save();
        assertEquals(linked, RailLane.load(tag));
        assertEquals(RailLaneState.READY, RailLane.load(tag).state());
        assertTrue(RailLane.load(tag).ready());
        RailLane lent = far.borrowed(linked.id());
        assertEquals(lent, RailLane.load(lent.save()));
    }

    /** A link's far end is the linked railhead's own track, and a train comes out of it heading outwards. */
    @Test
    void aLinkComesOutOnTheOtherRailheadsOwnTrack() {
        RailLane far = other(UUID.randomUUID(), 1);
        RailLane linked = lane(UUID.randomUUID(), 0).linkedWith(far);
        assertEquals(far.gate(), linked.far());
        assertEquals(far.dimension(), linked.farDimension());
        assertEquals(far.cell(), linked.farCell());
        assertEquals(far.track(), linked.farStub());
        assertEquals(far.heading().getOpposite(), linked.farHeading(), "out of the gate, not into it");
        assertEquals(far.id(), linked.linkedTo());
        assertEquals(far.id(), linked.partner());
        assertTrue(linked.inLink());
    }

    @Test
    void unlinkingForgetsTheFarEndButNotTheRailhead() {
        RailLane linked = lane(UUID.randomUUID(), 0).linkedWith(other(UUID.randomUUID(), 1));
        RailLane alone = linked.unlinked();
        assertNull(alone.far());
        assertNull(alone.farStub());
        assertNull(alone.linkedTo());
        assertEquals(RailLaneState.NO_ROUTE, alone.state());
        assertFalse(alone.ready());
        assertFalse(alone.inLink());
        assertEquals(linked.track(), alone.track(), "the railhead and its corridor stay");
        assertEquals(linked.slot(), alone.slot());
    }

    @Test
    void aReadyRailheadWithNoLinkLoadsStandingAlone() {
        CompoundTag tag = lane(UUID.randomUUID(), 0).withState(RailLaneState.READY).save();
        RailLane loaded = RailLane.load(tag);
        assertNotNull(loaded);
        assertEquals(RailLaneState.NO_ROUTE, loaded.state());
        assertFalse(loaded.ready());
    }

    /** Saved before railheads, with a far stub laid: legacy, keeping the stub's place so it can be taken up once. */
    @Test
    void anOldLaneWithAFarStubLoadsAsLegacy() {
        CompoundTag tag = lane(UUID.randomUUID(), 0).linkedWith(other(UUID.randomUUID(), 1)).save();
        tag.remove("Railhead");
        tag.remove("LinkedTo");
        tag.putString("State", "ready");
        RailLane loaded = RailLane.load(tag);
        assertNotNull(loaded);
        assertEquals(RailLaneState.LEGACY, loaded.state());
        assertEquals(new BlockPos(10, 40, 8), loaded.farStub());
        assertNull(loaded.linkedTo());
        assertFalse(loaded.ready(), "no train is let into a lane still being migrated");
    }

    @Test
    void anOldLaneWithNoFarEndLoadsAsARailheadStandingAlone() {
        CompoundTag tag = lane(UUID.randomUUID(), 0).save();
        tag.remove("Railhead");
        tag.putString("State", "far_pending");
        RailLane loaded = RailLane.load(tag);
        assertNotNull(loaded);
        assertEquals(RailLaneState.NO_ROUTE, loaded.state());
    }

    @Test
    void aBrokenRecordIsSkippedNotThrown() {
        assertNull(RailLane.load(new CompoundTag()));
    }

    @Test
    void aLinkJoinsItsTwoGatesEitherWayRound() {
        UUID gate = UUID.randomUUID();
        UUID far = UUID.randomUUID();
        RailLane lane = lane(gate, 0).linkedWith(other(far, 1));
        assertTrue(lane.joins(gate, far));
        assertTrue(lane.joins(far, gate));
        assertFalse(lane.joins(gate, UUID.randomUUID()));
        assertFalse(lane.joins(gate, null));
    }

    @Test
    void theRegistryFindsARailheadFromItsTrack() {
        RailLaneRegistry registry = new RailLaneRegistry();
        UUID gate = UUID.randomUUID();
        RailLane laid = lane(gate, 0);
        registry.put(laid);
        assertEquals(laid, registry.atTrack(OVERWORLD, laid.track()));
        assertEquals(laid, registry.railheadAt(OVERWORLD, laid.track()));
        assertNull(registry.atTrack(NETHER, laid.track()), "the same block in another dimension is another place");
        assertEquals(List.of(laid), registry.ownedBy(gate));
        assertEquals(laid, registry.inSlot(0));
        assertEquals(Set.of(0), registry.usedSlots());
        assertEquals(Set.of(new BlockPos(2, 64, 0)), registry.laneCells(gate));

        registry.remove(laid.id());
        assertNull(registry.atTrack(OVERWORLD, laid.track()));
        assertTrue(registry.ownedBy(gate).isEmpty());
        assertTrue(registry.usedSlots().isEmpty(), "a freed slot is free");
    }

    /**
     * A railhead lent to a link leads into the borrowing railhead's corridor, at its east end - for its track and for
     * its cell - while the railhead itself is still found as its own.
     */
    @Test
    void aLentRailheadLeadsIntoTheCorridorThatBorrowedIt() {
        RailLaneRegistry registry = new RailLaneRegistry();
        UUID gate = UUID.randomUUID();
        UUID far = UUID.randomUUID();
        RailLane lent = other(far, 1);
        RailLane owner = lane(gate, 0).linkedWith(lent);
        registry.put(owner);
        registry.put(lent.borrowed(owner.id()));

        assertEquals(owner, registry.atTrack(NETHER, lent.track()));
        assertEquals(lent.id(), registry.railheadAt(NETHER, lent.track()).id());
        RailLaneRegistry.End end = registry.atCell(NETHER, lent.cell());
        assertNotNull(end);
        assertEquals(owner, end.lane());
        assertFalse(end.nearEnd(), "a train going in there comes into the corridor at its east end");
        RailLaneRegistry.End own = registry.atCell(OVERWORLD, owner.cell());
        assertNotNull(own);
        assertTrue(own.nearEnd());
        assertEquals(List.of(owner), registry.comingOutOf(far));
        assertEquals(Set.of(lent.cell()), registry.laneCells(far), "the far gate's cells are its own railhead's");
    }

    /** Only a legacy lane's stub is a track of that lane: a link's far track is the other railhead's own. */
    @Test
    void onlyALegacyStubIsIndexedAsAFarTrack() {
        RailLaneRegistry registry = new RailLaneRegistry();
        RailLane far = other(UUID.randomUUID(), 1);
        RailLane linked = lane(UUID.randomUUID(), 0).linkedWith(far);
        registry.put(linked);
        assertNull(registry.atTrack(NETHER, far.track()), "the linked railhead is not registered, so nothing is there");
        registry.put(linked.withState(RailLaneState.LEGACY));
        assertEquals(linked.id(), registry.atTrack(NETHER, far.track()).id());
        assertTrue(registry.laneCells(far.gate()).contains(far.cell()), "a legacy stub's cell is kept a lane cell");
    }

    @Test
    void theRegistrySavesAndLoadsItsLanesAndWhatItOwes() throws Exception {
        RailLaneRegistry registry = new RailLaneRegistry();
        RailLane one = lane(UUID.randomUUID(), 0);
        RailLane two = other(UUID.randomUUID(), 1);
        registry.put(one);
        registry.put(two);
        RailLaneRegistry.Cleanup owed = new RailLaneRegistry.Cleanup(NETHER, new BlockPos(1, 2, 3), new BlockPos(1, 2, 2));
        registry.owe(owed);
        registry.owe(owed);
        CompoundTag tag = registry.save(new CompoundTag(), null);

        Method load = RailLaneRegistry.class.getDeclaredMethod("load", CompoundTag.class,
                net.minecraft.core.HolderLookup.Provider.class);
        load.setAccessible(true);
        RailLaneRegistry loaded = (RailLaneRegistry) load.invoke(null, tag, null);
        assertEquals(2, loaded.all().size());
        assertEquals(one, loaded.atTrack(OVERWORLD, one.track()));
        assertEquals(List.of(owed), loaded.cleanups(), "owed once, however often it was owed");
        loaded.settled(owed);
        assertTrue(loaded.cleanups().isEmpty());
    }

    @Test
    void aRailSummaryCrossesTheWireAndCannotBeInflated() {
        RailSummary summary = new RailSummary(3, 2, 1, 4, 5, true);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        summary.encode(buf);
        assertEquals(summary, RailSummary.decode(buf));

        RailSummary wild = new RailSummary(-5, 1_000_000, 7, 8, 9, false);
        assertEquals(0, wild.lanes());
        assertEquals(0, wild.ready(), "never more lanes laid than there are");
        assertTrue(new RailSummary(1_000_000, 0, 0, 0, 0, false).lanes() < 1_000);
        assertFalse(RailSummary.NONE.any());
        assertTrue(new RailSummary(0, 0, 1, 0, 0, false).any());
    }
}
