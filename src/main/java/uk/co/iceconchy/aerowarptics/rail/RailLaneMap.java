package uk.co.iceconchy.aerowarptics.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;
import uk.co.iceconchy.aerowarptics.gate.RiftGateShape;


/**
 * Where a railhead's track meets its gate: which cell of the opening a straight track run up to the gate points into,
 * or why it may not be a railhead at all.
 *
 * <p>Pure: shapes and block positions in, cells and refusals out, no level. A railhead runs into the bottom row of the
 * opening, straight through it rather than along it.
 */
public final class RailLaneMap {

    private RailLaneMap() {
    }

    /** Why a track cannot be a lane. */
    public enum Refusal {
        /** It does not run through the gate - it runs along it. */
        WRONG_AXIS,
        /** The cell it points into is not part of the opening. */
        NOT_IN_OPENING,
        /** There is opening below the cell it points into: a lane has to run along the bottom. */
        NOT_BOTTOM_ROW
    }

    /**
     * The near end of a lane: where a track meets an opening.
     *
     * @param cell    the cell of the opening the track points into
     * @param across  that cell's column, counted along the gate's span from its low end
     * @param heading which way a train on the track is going as it enters
     */
    public record Near(BlockPos cell, int across, Direction heading) {
    }

    /** A lane's near end, or why it cannot have one. Exactly one of the two is set. */
    public record NearResult(@Nullable Near near, @Nullable Refusal refusal) {
    }

    /**
     * Works out a lane from a track Create has found pointing into an opening.
     *
     * @param track        where the track stands, outside the opening
     * @param towardPortal the way from the track into the opening, which is the way a train on it enters
     */
    public static NearResult near(RiftGateShape shape, BlockPos track, Direction towardPortal) {
        if (towardPortal.getAxis() != shape.normal()) {
            return new NearResult(null, Refusal.WRONG_AXIS);
        }
        BlockPos cell = track.relative(towardPortal);
        int across = acrossOf(shape, cell);
        int up = cell.getY() - shape.minY();
        if (!onPlane(shape, cell) || !shape.openAt(across, up)) {
            return new NearResult(null, Refusal.NOT_IN_OPENING);
        }
        if (shape.openAt(across, up - 1)) {
            return new NearResult(null, Refusal.NOT_BOTTOM_ROW);
        }
        return new NearResult(new Near(cell.immutable(), across, towardPortal), null);
    }

    /** The cell of an opening a column and a height name. */
    public static BlockPos cellAt(RiftGateShape shape, int across, int up) {
        return shape.span() == Direction.Axis.X
                ? new BlockPos(shape.minX() + across, shape.minY() + up, shape.minZ())
                : new BlockPos(shape.minX(), shape.minY() + up, shape.minZ() + across);
    }

    /** Which column of the opening a block is in. */
    public static int acrossOf(RiftGateShape shape, BlockPos pos) {
        return shape.span() == Direction.Axis.X ? pos.getX() - shape.minX() : pos.getZ() - shape.minZ();
    }

    /** Whether a block is in the plane of the opening at all - the thin axis, not the mask. */
    private static boolean onPlane(RiftGateShape shape, BlockPos pos) {
        return shape.span() == Direction.Axis.X ? pos.getZ() == shape.minZ() : pos.getX() == shape.minX();
    }

    /** The lowest open cell of a column, or {@code -1} if it has none. */
    public static int lowestOpen(RiftGateShape shape, int across) {
        for (int up = 0; up < shape.height(); up++) {
            if (shape.openAt(across, up)) {
                return up;
            }
        }
        return -1;
    }

    /**
     * The column nearest to the one wanted that has any opening in it, preferring the lower side on a tie.
     *
     * <p>A flood-filled ring is often not a rectangle, so the column a lane maps onto can be solid frame all the
     * way up - a notch. The nearest open column is where a person crossing at that point would have been put.
     */
    public static int nearestColumnWithOpening(RiftGateShape shape, int wanted) {
        for (int distance = 0; distance < shape.width(); distance++) {
            for (int candidate : new int[] {wanted - distance, wanted + distance}) {
                if (candidate >= 0 && candidate < shape.width() && lowestOpen(shape, candidate) >= 0) {
                    return candidate;
                }
            }
        }
        return -1;
    }
}
