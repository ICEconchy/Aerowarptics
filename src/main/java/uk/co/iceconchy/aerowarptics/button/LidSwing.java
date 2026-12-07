package uk.co.iceconchy.aerowarptics.button;

import net.minecraft.util.Mth;

/**
 * How far an Emergency Button's glass cover stands open, in degrees about its hinge, a given time after it was
 * lifted or let drop.
 *
 * <p>It flips up quickly and overshoots a little before settling, as a sprung cover does, and drops shut faster
 * still - gathering speed as it falls, so it lands with a clack rather than easing into place. Pure, so the
 * shape of the swing is tested rather than looked at.
 */
public final class LidSwing {

    /** How far the cover stands open at rest. Past upright, so it stays up on its own. */
    public static final float OPEN_ANGLE = 110.0F;
    /** Ticks the cover takes to flip up. */
    public static final float OPEN_TICKS = 6.0F;
    /** Ticks the cover takes to drop shut. */
    public static final float CLOSE_TICKS = 5.0F;
    /** How far past its rest the cover overshoots on the way up, as a share of the swing. */
    private static final float OVERSHOOT = 1.70158F;

    private LidSwing() {
    }

    /**
     * @param open  whether the cover is up
     * @param since ticks (partial included) since it was lifted or let drop; anything negative counts as none
     */
    public static float angle(boolean open, float since) {
        float t = Mth.clamp(since, 0.0F, Float.MAX_VALUE);
        if (open) {
            return OPEN_ANGLE * backOut(Math.min(1.0F, t / OPEN_TICKS));
        }
        float f = Math.min(1.0F, t / CLOSE_TICKS);
        return OPEN_ANGLE * (1.0F - f * f);
    }

    /** An ease that runs a little past its end and comes back to it. */
    static float backOut(float t) {
        float u = t - 1.0F;
        return 1.0F + (OVERSHOOT + 1.0F) * u * u * u + OVERSHOOT * u * u;
    }
}
