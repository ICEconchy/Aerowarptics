package uk.co.iceconchy.aerowarptics.button;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Where the two frequency plates on the back of a Pedestal Button are, in block space.
 *
 * <p>The numbers are the artist's: the model stands with its sloped face to the north and its two plates
 * (`freq1` above, the lower `mid` plate below it) on the south face of the column, 4px square and proud of it
 * by half a pixel. Kept apart from {@link PedestalFrequencySlot} so a test can hold them to the model file
 * without loading Create - a slot a pixel off the plate still takes a click, just not one aimed at the plate.
 */
public final class PedestalPlates {

    /** How far south of the block's centre the plates' outer faces stand, in pixels (13.5 - 8). */
    public static final double PLATE_OUT = 5.5D;
    /** Height of the upper plate's centre, in pixels: slot one. */
    public static final double UPPER = 10.0D;
    /** Height of the lower plate's centre, in pixels: slot two. */
    public static final double LOWER = 5.0D;
    /** Lifts the value box clear of the plate's face, so the two are not drawn in the same plane. */
    private static final double PROUD = 0.01D;

    private PedestalPlates() {
    }

    /**
     * The centre of a plate's outer face, in block space (0..1), for a button turned to {@code facing}.
     *
     * <p>{@code facing} is the way the sloped face looks, toward whoever placed it; the plates are on the
     * opposite side.
     */
    public static Vec3 centre(Direction facing, boolean upper) {
        Direction back = facing.getOpposite();
        double out = (PLATE_OUT + PROUD) / 16.0D;
        return new Vec3(0.5D + back.getStepX() * out, (upper ? UPPER : LOWER) / 16.0D,
                0.5D + back.getStepZ() * out);
    }
}
