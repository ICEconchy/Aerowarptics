package uk.co.iceconchy.aerowarptics.wellhead;

/**
 * How a running Rift Wellhead looks at work, as arithmetic: the agitator turning round the tear, the essence pooling
 * on the chamber floor, a fed block's fall into the tear, and how each band of strain shows on the frame.
 *
 * <p>Pure, so it is tested without a game and read by the collar's renderer and {@code WellheadWorksView} alike.
 * Every curve here is continuous in strain and in time: a well walking from one band to the next brightens and
 * hurries, it never jumps. Offsets are from the middle of the fissure's block.
 *
 * <h2>The chamber</h2>
 * The air inside the frame reaches {@link #chamber} from the middle of the tear: half a block for a tier I, which
 * has no chamber but the tear's own cell, a block and a half for a tier II, two and a half for a tier III. Nothing
 * drawn here leaves it, whatever angle the agitator stands at.
 */
public final class WellheadWorks {

    /** Room left between the agitator's outermost sweep and the glass. */
    public static final double CLEARANCE = 0.05D;

    /** Ticks a fed block takes from the hatch to the tear. */
    public static final int FALL_TICKS = 30;

    /** How much of a Create shaft's turn the agitator takes, and the most it turns in a tick, in degrees. */
    private static final double GEARING = 0.25D;
    private static final double MOST_PER_TICK = 14.0D;

    /** Each ring's speed against the outermost: a gyroscope's rings never turn together. */
    private static final double[] RATIOS = {1.0D, -1.7D, 2.6D};

    /** The idle tear's slow breath: how far it swells and how long one breath takes, in ticks. */
    public static final double BREATH = 0.06D;
    public static final double BREATH_TICKS = 80.0D;

    /** The violet a calm well glows, the amber of a tearing one, the red of a critical one. */
    public static final int CALM_GLOW = 0x9A5CF0;
    public static final int TEARING_GLOW = 0xFFA040;
    public static final int CRITICAL_GLOW = 0xFF2A2A;

    private WellheadWorks() {
    }

    // ------------------------------------------------------------------ the chamber

    /** How far the chamber reaches from the middle of the tear in a frame of this radius. */
    public static double chamber(int radius) {
        return Math.max(0.5D, radius - 0.5D);
    }

    /** Half the width of a fissure's tear at full gape, in blocks - {@code ClientRuntime}'s size for every fissure. */
    public static final double FULL_TEAR = 1.15D;

    /**
     * How much larger than a loose fissure a well draws its tear. The middle of every face is a port, a solid block
     * standing straight in front of the tear from wherever a face is looked at square on, so a tear the size of a
     * loose one was hidden behind it; a larger frame's tear is drawn large enough to show round the port and fill
     * its chamber, and never so large at full gape that it reaches the glass.
     */
    public static double tearSize(int radius) {
        return switch (Math.max(1, Math.min(WellheadStructure.MAX_RADIUS, radius))) {
            case 1 -> 1.0D;
            case 2 -> 1.25D;
            default -> 1.9D;
        };
    }

    /**
     * The whole of a well's tear scale: its size times however the moment swells it (breath, tremble), held so a
     * tear at full gape never reaches the glass. A tier I's tear is larger than its one cell by design and is let be.
     */
    public static double tearScale(int radius, double swell) {
        double scale = tearSize(radius) * swell;
        if (radius < 2) {
            return scale;
        }
        return Math.min(scale, chamber(radius) / FULL_TEAR);
    }

    // ------------------------------------------------------------------ the agitator

    /** One ring of the agitator: its radius to the middle of its band, and the band's half thickness. */
    public record Ring(double radius, double half) {

        /** The furthest any part of it sweeps from the tear, whatever way it is turned. */
        public double sweep() {
            return radius + half * Math.sqrt(2.0D);
        }
    }

    /**
     * The rings of a frame of this radius, outermost first: one thin ring inside a tier I's single cell, two in a
     * tier II, three in a tier III.
     */
    public static Ring[] rings(int radius) {
        return switch (Math.max(1, Math.min(WellheadStructure.MAX_RADIUS, radius))) {
            case 1 -> new Ring[]{new Ring(0.36D, 0.045D)};
            case 2 -> new Ring[]{new Ring(1.26D, 0.09D), new Ring(0.92D, 0.07D)};
            default -> new Ring[]{new Ring(2.2D, 0.12D), new Ring(1.74D, 0.1D), new Ring(1.3D, 0.08D)};
        };
    }

    /** How much faster than the outermost this ring turns, and which way. */
    public static double ratio(int ring) {
        return RATIOS[Math.floorMod(ring, RATIOS.length)];
    }

    /**
     * Degrees the outermost ring turns in one tick at this shaft speed, in Create's rpm and either sign. Stepped
     * into an angle a tick at a time by the caller, never worked out as speed times time - a shaft that speeds
     * up would otherwise snap every ring to a new place.
     */
    public static double turnPerTick(double rpm) {
        double degrees = rpm * 360.0D / 60.0D / 20.0D * GEARING;
        return Math.max(-MOST_PER_TICK, Math.min(MOST_PER_TICK, degrees));
    }

    /** The next angle of the outermost ring, kept within a turn. */
    public static double step(double angle, double rpm) {
        double next = angle + turnPerTick(rpm);
        return next - 360.0D * Math.floor(next / 360.0D);
    }

    // ------------------------------------------------------------------ the pool

    /** How deep the pool can stand: two fifths of the chamber's height. */
    public static double deepest(int radius) {
        return 2.0D * chamber(radius) * 0.4D;
    }

    /**
     * How deep the essence stands on the chamber floor with the tank this full, 0 to 1. Any essence at all shows,
     * as a film, so a well that has made its first drop says so.
     */
    public static double depth(int radius, double full) {
        double share = Math.max(0.0D, Math.min(1.0D, full));
        if (share <= 0.0D) {
            return 0.0D;
        }
        return 0.02D + (deepest(radius) - 0.02D) * share;
    }

    /** The height of the floor the pool stands on, from the middle of the tear. */
    public static double floor(int radius) {
        return -chamber(radius);
    }

    // ------------------------------------------------------------------ a fed block

    /**
     * Where a fed block is {@code t} of the way through its fall (0 to 1): {x, y, z, scale}. It drops in under
     * the hatch, swings out in a widening spiral, and is pulled into the tear as it shrinks to nothing.
     *
     * @param phase where round the spiral this block starts, in radians, so several fed together part
     */
    public static double[] fall(int radius, double t, double phase) {
        double at = Math.max(0.0D, Math.min(1.0D, t));
        double top = chamber(radius) - 0.25D;
        double eased = at * at * (3.0D - 2.0D * at);
        double y = top * (1.0D - eased);
        double swing = Math.sin(Math.PI * at) * chamber(radius) * 0.6D;
        double turn = phase + at * Math.PI * 4.0D;
        double scale = 0.5D * (1.0D - at * at);
        return new double[]{Math.cos(turn) * swing, y, Math.sin(turn) * swing, scale};
    }

    /** Ticks a fed block takes to sink into the hatch from above, before its fall inside begins. */
    public static final int ENTER_TICKS = 10;

    /**
     * Where a fed block is {@code s} of the way into the hatch (0 to 1): {x, y, z, scale}. It drops onto the hatch's
     * top and sinks through it, so the feeding is seen from outside a frame with no glass; it ends where
     * {@link #fall} begins only in its scale, and the hatch block hides the step between.
     */
    public static double[] enter(int radius, double s) {
        double at = Math.max(0.0D, Math.min(1.0D, s));
        double top = radius + 0.5D;
        double y = top + 0.9D - 1.2D * at * at;
        return new double[]{0.0D, y, 0.0D, 0.5D};
    }

    /**
     * How bright the ports' cores are, 0 to 1, from the outermost ring's angle and the moment: they throb twice a
     * turn while the shaft turns, so a faster shaft throbs faster, and breathe slowly when it stands still.
     */
    public static double portPulse(double ringDegrees, boolean turning, double time) {
        if (turning) {
            // Never below half: at its trough a port should look lit and dimming, not switched off.
            return 0.75D + 0.25D * Math.sin(Math.toRadians(ringDegrees) * 2.0D);
        }
        return 0.75D + 0.25D * Math.sin(time * Math.PI * 2.0D / BREATH_TICKS);
    }

    // ------------------------------------------------------------------ strain

    private static double ramp(double value, double from, double to) {
        double t = Math.max(0.0D, Math.min(1.0D, (value - from) / (to - from)));
        return t * t * (3.0D - 2.0D * t);
    }

    /** How far the idle tear has swelled at this moment: 1 plus or minus {@link #BREATH}. */
    public static double breath(double time) {
        return 1.0D + BREATH * Math.sin(time * Math.PI * 2.0D / BREATH_TICKS);
    }

    /** How hard the tear trembles: nothing while calm, a flicker once straining, a stutter at critical. */
    public static double tremble(double strain) {
        return 0.25D * ramp(strain, WellheadReactor.STRAINING - 0.05D, WellheadReactor.MELTDOWN);
    }

    /** Arcs a second from the tear to the frame: none while calm, eight at the brink. */
    public static double arcsPerSecond(double strain) {
        return 8.0D * ramp(strain, WellheadReactor.STRAINING - 0.05D, WellheadReactor.MELTDOWN);
    }

    /** How thick an arc is drawn, as a share of its thickest: thin while straining, heavy while tearing. */
    public static double arcWeight(double strain) {
        return 0.5D + 0.5D * ramp(strain, WellheadReactor.STRAINING, WellheadReactor.CRITICAL);
    }

    /**
     * How strongly the inside of the glass glows, 0 to 1: a faint breath when idle, steady when turning, and
     * hotter with strain.
     */
    public static double glow(double strain, boolean turning) {
        double base = turning ? 0.3D : 0.18D;
        return Math.min(1.0D, base + 0.7D * ramp(strain, 0.0D, WellheadReactor.CRITICAL));
    }

    /** The colour the glass glows: violet while calm, amber by tearing, red at critical. */
    public static int glowColour(double strain) {
        int toAmber = mix(CALM_GLOW, TEARING_GLOW, ramp(strain, WellheadReactor.STRAINING, WellheadReactor.TEARING));
        return mix(toAmber, CRITICAL_GLOW, ramp(strain, WellheadReactor.TEARING + 0.1D, WellheadReactor.CRITICAL));
    }

    /** How hard the alarm pulse runs round the casing edges, 0 to 1: nothing short of critical. */
    public static double alarm(double strain) {
        return ramp(strain, WellheadReactor.CRITICAL - 0.05D, WellheadReactor.CRITICAL);
    }

    /** Where round the frame's edges the alarm's pulse is, 0 to 1, a lap a second with the server's two notes. */
    public static double alarmLap(double time) {
        double lap = time / 20.0D;
        return lap - Math.floor(lap);
    }

    /** Blends two colours, 0 being all {@code from}. */
    public static int mix(int from, int to, double t) {
        double at = Math.max(0.0D, Math.min(1.0D, t));
        int red = (int) Math.round(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * at);
        int green = (int) Math.round(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * at);
        int blue = (int) Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * at);
        return (red << 16) | (green << 8) | blue;
    }
}
