package uk.co.iceconchy.aerowarptics.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;
import uk.co.iceconchy.aerowarptics.util.AWLang;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where a gate's own opening puts somebody who steps through it, and the clock they are given.
 *
 * <p>A corridor is sealed - no way in but on a train - which is right until a train stops in one, when the only
 * person who could drive it out is the only person who cannot reach it. The door is the answer, and both halves of
 * it are arithmetic worth holding: the end they arrive at, and the countdown they read.
 */
class CorridorDoorTest {

    private static final ResourceKey<Level> OVERWORLD =
            ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                    ResourceLocation.withDefaultNamespace("overworld"));

    private static RailLane lane(int slot, int length) {
        return RailLane.laid(UUID.randomUUID(), OVERWORLD, new BlockPos(-1, 64, 0), new BlockPos(0, 64, 0),
                Direction.EAST, slot, length, ResourceLocation.parse("create:track"));
    }

    /** In at the gate a train goes in at, out beside the track at that same end of the corridor. */
    @Test
    void steppingInAtAGateLandsAtThatGatesOwnEndOfTheCorridor() {
        RailLane lane = lane(0, 160);
        assertEquals(RailWorks.westTrack(0), CorridorDoor.landing(lane, true));
        assertEquals(RailWorks.eastTrack(0, 160), CorridorDoor.landing(lane, false));
    }

    /** The two ends are the two ends: a corridor nobody could tell the ends of would be a door to nowhere. */
    @Test
    void theTwoEndsAreNotTheSamePlace() {
        RailLane lane = lane(3, 160);
        BlockPos near = CorridorDoor.landing(lane, true);
        BlockPos far = CorridorDoor.landing(lane, false);
        assertNotEquals(near, far);
        assertEquals(near.getY(), far.getY(), "both stand on the corridor's own track level");
        assertEquals(CorridorSlots.z(3), near.getZ(), "and on its own slot's line");
        assertEquals(CorridorSlots.z(3), far.getZ());
        assertTrue(near.getX() < far.getX(), "west end first, as a corridor is laid");
    }

    /** Each lane's door opens on its own corridor, never into somebody else's. */
    @Test
    void everyLanesDoorOpensOnItsOwnCorridor() {
        for (int slot = 0; slot < 8; slot++) {
            BlockPos landing = CorridorDoor.landing(lane(slot, 160), true);
            assertEquals(slot, CorridorSlots.slotAt(landing.getZ() + 0.5D));
        }
    }

    // ------------------------------------------------------------ the way out

    private static final ResourceKey<Level> NETHER =
            ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                    ResourceLocation.withDefaultNamespace("the_nether"));

    /**
     * A railhead in from the west to a gate at x 0, linked to a railhead into a gate in the Nether - one a train goes
     * into heading north, so out of heading south.
     */
    private static RailLane laidBothEnds() {
        RailLane far = RailLane.laid(UUID.randomUUID(), NETHER, new BlockPos(100, 70, 51), new BlockPos(100, 70, 50),
                Direction.NORTH, 5, 160, ResourceLocation.parse("create:track"));
        return lane(2, 160).linkedWith(far);
    }

    /** The near mouth puts you out at the near gate, on its track, a step back from the opening and facing away. */
    @Test
    void theNearMouthPutsYouOutAtTheGateTheTrainGoesInAt() {
        CorridorDoor.Exit exit = CorridorDoor.exit(laidBothEnds(), true);
        assertEquals(OVERWORLD, exit.dimension());
        assertEquals(new BlockPos(-2, 64, 0), exit.stand(), "on the track, one further out than the one touching it");
        assertEquals(Direction.WEST, exit.facing(), "facing away from the gate it runs into");
    }

    /**
     * The far mouth puts you out at the far gate - the owner's report was that it led back to the gate you came in
     * by - on its apron, a step out from the opening and facing the way a train leaves it.
     */
    @Test
    void theFarMouthPutsYouOutAtTheGateTheTrainComesOutOf() {
        CorridorDoor.Exit exit = CorridorDoor.exit(laidBothEnds(), false);
        assertEquals(NETHER, exit.dimension(), "the far gate's own dimension, not the one you came from");
        assertEquals(new BlockPos(100, 70, 52), exit.stand(), "past the stub, on the apron");
        assertEquals(Direction.SOUTH, exit.facing());
    }

    /** The two ends mirror each other: both two blocks out from their opening, both facing further away. */
    @Test
    void bothEndsPutYouOutTheSameWayRound() {
        RailLane lane = laidBothEnds();
        for (boolean near : new boolean[] {true, false}) {
            CorridorDoor.Exit exit = CorridorDoor.exit(lane, near);
            BlockPos cell = near ? lane.cell() : lane.farCell();
            assertEquals(2, exit.stand().distManhattan(cell), "out of reach of the pane, so not straight back in");
            assertTrue(exit.stand().relative(exit.facing()).distManhattan(cell) > exit.stand().distManhattan(cell),
                    "facing away from the gate, not into it");
        }
    }

    /** A lane with no far end yet has nowhere at that end to put anybody. */
    @Test
    void aLaneWithNoFarEndHasNoFarExit() {
        assertEquals(null, CorridorDoor.exit(lane(0, 160), false));
    }

    /** Each mouth is told apart by its end of the corridor, whatever the corridor's length. */
    @Test
    void eachMouthIsItsOwnEnd() {
        for (int length : new int[] {16, 160, 400}) {
            assertTrue(CorridorDoor.nearMouth(CorridorSlots.westMouth(), length), "the west mouth is the near end's");
            assertFalse(CorridorDoor.nearMouth(CorridorSlots.eastMouth(length), length),
                    "the east mouth is the far end's, at length " + length);
        }
    }

    /** The key is the common wrench tag, which Create's own wrench is in. */
    @Test
    void aWrenchIsTheKey() {
        assertEquals(ResourceLocation.fromNamespaceAndPath("c", "tools/wrench"), CorridorDoor.KEYS.location());
    }

    /** The clock rounds up, so it never reads zero while there is still time to use. */
    @Test
    void theClockRoundsUpAndPadsItsSeconds() {
        assertEquals("3:00", AWLang.clock(3_600));
        assertEquals("1:00", AWLang.clock(1_200));
        assertEquals("0:59", AWLang.clock(1_180));
        assertEquals("0:10", AWLang.clock(200));
        assertEquals("0:01", AWLang.clock(1), "a single tick left is still a second shown");
        assertEquals("0:00", AWLang.clock(0));
        assertEquals("0:00", AWLang.clock(-40), "nothing goes backwards");
    }

    /** Minutes keep counting past an hour rather than growing a third field nobody can read at a glance. */
    @Test
    void theClockStaysInMinutes() {
        assertEquals("60:00", AWLang.clock(72_000));
        assertEquals("75:00", AWLang.clock(90_000));
    }
}
