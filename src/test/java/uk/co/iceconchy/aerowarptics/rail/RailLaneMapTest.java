package uk.co.iceconchy.aerowarptics.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import uk.co.iceconchy.aerowarptics.gate.RiftGateShape;

import java.util.BitSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where a lane meets each of its two gates.
 *
 * <p>The near end is laid by Create and the far end by this mod, so the two must agree on the arithmetic a person
 * walking through already uses - a fraction of each opening and a turn of everything else. Get the handedness wrong
 * and the track out of a gate at right angles comes out of the wrong side of the opening: it looks right on a
 * square gate and is a mirror image on every other.
 */
class RailLaneMapTest {

    /** A gate lying along X, so a train passes through it along Z. */
    private static RiftGateShape acrossX(int x, int y, int z, int width, int height) {
        return new RiftGateShape(Direction.Axis.X, x, y, z, x + width - 1, y + height - 1, z);
    }

    /** A gate lying along Z, so a train passes through it along X. */
    private static RiftGateShape acrossZ(int x, int y, int z, int width, int height) {
        return new RiftGateShape(Direction.Axis.Z, x, y, z, x, y + height - 1, z + width - 1);
    }

    private static RailLaneMap.Near near(RiftGateShape shape, BlockPos track, Direction inward) {
        RailLaneMap.NearResult result = RailLaneMap.near(shape, track, inward);
        assertNull(result.refusal(), "refused " + track + " heading " + inward + ": " + result.refusal());
        return result.near();
    }

    // ----------------------------------------------------------------- near

    @Test
    void aTrackIntoTheBottomOfTheOpeningIsALane() {
        RiftGateShape gate = acrossX(0, 64, 0, 5, 5);
        RailLaneMap.Near lane = near(gate, new BlockPos(2, 64, -1), Direction.SOUTH);
        assertEquals(new BlockPos(2, 64, 0), lane.cell());
        assertEquals(2, lane.across());
        assertEquals(Direction.SOUTH, lane.heading());
    }

    @Test
    void aTrackAlongTheGateIsNot() {
        RiftGateShape gate = acrossX(0, 64, 0, 5, 5);
        assertEquals(RailLaneMap.Refusal.WRONG_AXIS,
                RailLaneMap.near(gate, new BlockPos(-1, 64, 0), Direction.EAST).refusal());
    }

    @Test
    void aTrackHalfWayUpTheOpeningIsNot() {
        RiftGateShape gate = acrossX(0, 64, 0, 5, 5);
        assertEquals(RailLaneMap.Refusal.NOT_BOTTOM_ROW,
                RailLaneMap.near(gate, new BlockPos(2, 65, -1), Direction.SOUTH).refusal());
    }

    @Test
    void aTrackIntoTheFrameIsNot() {
        RiftGateShape gate = acrossX(0, 64, 0, 5, 5);
        assertEquals(RailLaneMap.Refusal.NOT_IN_OPENING,
                RailLaneMap.near(gate, new BlockPos(7, 64, -1), Direction.SOUTH).refusal());
        assertEquals(RailLaneMap.Refusal.NOT_IN_OPENING,
                RailLaneMap.near(gate, new BlockPos(2, 63, -1), Direction.SOUTH).refusal());
    }

    /** A notch at the bottom of a flood-filled ring: the bottom of that column is the cell above the notch. */
    @Test
    void theBottomOfAColumnIsItsLowestOpenCell() {
        BitSet open = new BitSet();
        // 3 wide, 3 high; column 1 is closed at the bottom
        for (int up = 0; up < 3; up++) {
            for (int across = 0; across < 3; across++) {
                if (!(across == 1 && up == 0)) {
                    open.set(up * 3 + across);
                }
            }
        }
        RiftGateShape gate = new RiftGateShape(Direction.Axis.X, 0, 64, 0, 2, 66, 0, open);
        RailLaneMap.Near lane = near(gate, new BlockPos(1, 65, -1), Direction.SOUTH);
        assertEquals(new BlockPos(1, 65, 0), lane.cell());
    }

    @Test
    void aCellIsNamedTheSameWayItIsRead() {
        for (RiftGateShape shape : List.of(acrossX(5, 64, -3, 4, 3), acrossZ(5, 64, -3, 4, 3))) {
            for (int across = 0; across < shape.width(); across++) {
                BlockPos cell = RailLaneMap.cellAt(shape, across, 0);
                assertEquals(across, RailLaneMap.acrossOf(shape, cell));
                assertTrue(shape.cells().contains(cell));
            }
        }
    }

}
