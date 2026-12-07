package uk.co.iceconchy.aerowarptics.button;

/**
 * Where an Emergency Button's glass cover and red button are, and which of them a click landed on.
 *
 * <p>The owner asked (2026-11-05) for the cover to have a hit box of its own, so it can be lifted and let drop
 * without the button being pressed by accident. Everything here is in pixels, in the artist's frame: the model as
 * drawn, its sloped face to the north. The boxes are worked out from the artist's own elements - the cover's
 * {@code glass} and {@code hinge} turned about their hinge, the {@code button} turned about the face's pivot - so
 * a re-drawn model is a matter of changing the numbers below, which {@code CoverGeometryTest} reads back out of
 * the model files.
 *
 * <p>The cover at rest stands over the button and hides it, so a closed button has nothing to press: every click
 * on the cover lifts it. Lifted, it stands up behind the button, well clear of it.
 *
 * <p>The lifted cover reaches six pixels above the block. Minecraft only asks a block about the part of a ray
 * that passes through its own space, so that part of the cover cannot be clicked from in front. While the cover
 * is up, the sloped face around the button lets it drop as well - the button is still the only thing that
 * presses.
 */
public final class CoverGeometry {

    /** The tilt of the whole head, cover and button included, about the x axis. The artist's. */
    public static final double TILT = -22.5D;

    /** The cover's hinge: the pivot the artist turned the cover about. */
    public static final double[] HINGE = {8.0D, 14.80237D, 10.54747D};
    /** The cover, glass and hinge together, untilted: {@code from} of the glass to {@code to} of the hinge. */
    public static final double[] COVER_FROM = {5.0D, 14.30237D, 3.54747D};
    public static final double[] COVER_TO = {11.0D, 17.30237D, 10.54747D};
    /** Where the glass ends and the hinge, lower and further back, begins. */
    public static final double GLASS_BACK = 9.54747D;
    public static final double HINGE_TOP = 15.30237D;

    /** The top of the rim round the face, untilted: the head ends here. */
    public static final double RIM_TOP = 14.0D;

    /** The face's pivot, about which the button is tilted. */
    public static final double[] FACE_PIVOT = {8.0D, 10.5D, 8.0D};
    public static final double[] BUTTON_FROM = {6.0D, 13.0D, 6.0D};
    public static final double[] BUTTON_TO = {10.0D, 15.0D, 10.0D};
    /** The sloped face's underside, untilted: the head starts here. */
    public static final double FACE_BOTTOM = 10.0D;

    /** A click this close outside a part still counts as on it - a hit lands on a box's surface, give or take. */
    private static final double SLACK = 0.5D;
    /** As much as a slice of {@link #buttonSteps} can stand off the leaning button, with a little to spare. */
    private static final double BUTTON_SLACK = 0.5D;

    /** What a click landed on. */
    public enum Part {
        /** The glass cover (and, while it is up, the face round the button): lifts or drops it. */
        COVER,
        /** The red button, only reachable with the cover up: presses it. */
        BUTTON,
        /** The pedestal itself: does nothing. */
        BODY
    }

    private CoverGeometry() {
    }

    /** The cover's box, at rest or lifted to {@link LidSwing#OPEN_ANGLE}: {minX, minY, minZ, maxX, maxY, maxZ}. */
    public static double[] coverBox(boolean open) {
        return turnedBox(COVER_FROM, COVER_TO, HINGE, TILT + (open ? LidSwing.OPEN_ANGLE : 0.0D));
    }

    /**
     * The cover's two pieces, the glass and the hinge behind it, swung {@code swing} degrees open about the hinge
     * ({@code 0} shut, {@link LidSwing#OPEN_ANGLE} up).
     */
    public static java.util.List<ModelPart> coverParts(double swing) {
        double angle = TILT + swing;
        return java.util.List.of(
                ModelPart.tilted(COVER_FROM, new double[]{COVER_TO[0], COVER_TO[1], GLASS_BACK}, HINGE, angle),
                ModelPart.tilted(new double[]{COVER_FROM[0], COVER_FROM[1], GLASS_BACK},
                        new double[]{COVER_TO[0], HINGE_TOP, COVER_TO[2]}, HINGE, angle));
    }

    /** The button as a model part, sunk into the face while it is pressed. */
    public static ModelPart buttonPart(boolean pressed) {
        double sink = pressed ? 1.0D : 0.0D;
        return ModelPart.tilted(new double[]{BUTTON_FROM[0], BUTTON_FROM[1] - sink, BUTTON_FROM[2]},
                new double[]{BUTTON_TO[0], BUTTON_TO[1] - sink, BUTTON_TO[2]}, FACE_PIVOT, TILT);
    }

    /** The upright box round the button as it stands on the sloped face. */
    public static double[] buttonBox() {
        return turnedBox(BUTTON_FROM, BUTTON_TO, FACE_PIVOT, TILT);
    }

    /** How many slices the button's hit box is built from, front to back. */
    public static final int BUTTON_STEPS = 8;

    /**
     * The button's hit box: thin upright slices from its front to its back, each only as tall as the leaning
     * button is across that slice. Not {@link #buttonBox}, whose corners are empty air - in front of the button's
     * top and over its low front edge - and are the first thing a ray from in front reaches: a click aimed at the
     * middle of the button landed on that air and dropped the cover instead (seen in game, 2026-11-05).
     *
     * @return each slice as {minX, minY, minZ, maxX, maxY, maxZ}
     */
    public static java.util.List<double[]> buttonSteps() {
        double[] box = buttonBox();
        double depth = (box[5] - box[2]) / BUTTON_STEPS;
        java.util.List<double[]> steps = new java.util.ArrayList<>();
        for (int i = 0; i < BUTTON_STEPS; i++) {
            double near = box[2] + depth * i;
            double far = near + depth;
            double low = Double.MAX_VALUE;
            double high = -Double.MAX_VALUE;
            // The button's own cross-section, sampled finely and turned: whatever of it falls in this slice.
            int grid = 64;
            for (int a = 0; a <= grid; a++) {
                for (int b = 0; b <= grid; b++) {
                    double y = BUTTON_FROM[1] + (BUTTON_TO[1] - BUTTON_FROM[1]) * a / grid;
                    double z = BUTTON_FROM[2] + (BUTTON_TO[2] - BUTTON_FROM[2]) * b / grid;
                    double[] p = turn(new double[]{BUTTON_FROM[0], y, z}, FACE_PIVOT, TILT);
                    if (p[2] >= near - 1.0e-9D && p[2] <= far + 1.0e-9D) {
                        low = Math.min(low, p[1]);
                        high = Math.max(high, p[1]);
                    }
                }
            }
            if (low <= high) {
                steps.add(new double[]{BUTTON_FROM[0], low, near, BUTTON_TO[0], high, far});
            }
        }
        return steps;
    }

    /**
     * Which part a point on the button is on.
     *
     * @param x,y,z where the click landed, in pixels, in the artist's frame (see {@link #toModel})
     * @param open  whether the cover is up
     */
    public static Part partAt(double x, double y, double z, boolean open) {
        if (!open) {
            // Down, the cover is over the button: whatever of the two was hit, it is the cover.
            return inside(coverBox(false), x, y, z) ? Part.COVER : Part.BODY;
        }
        if (onButton(x, y, z)) {
            return Part.BUTTON;
        }
        if (inside(coverBox(true), x, y, z) || onHead(y, z)) {
            return Part.COVER;
        }
        return Part.BODY;
    }

    /** Whether a point is on or in the tilted head - at or above the face's underside where it is. */
    static boolean onHead(double y, double z) {
        return y >= undersideAt(z) - SLACK;
    }

    /** The height of the head's sloped underside at a depth {@code z}, in the artist's frame. */
    static double undersideAt(double z) {
        return surfaceAt(FACE_BOTTOM, z);
    }

    /** The height at depth {@code z} of the head's plane that stood at {@code untilted} before the tilt. */
    public static double surfaceAt(double untilted, double z) {
        double a = Math.toRadians(TILT);
        double dy = untilted - FACE_PIVOT[1];
        // The untilted depth whose turned point lands at z, then the height that point is turned to.
        double dz = (z - FACE_PIVOT[2] - dy * Math.sin(a)) / Math.cos(a);
        return FACE_PIVOT[1] + dy * Math.cos(a) - dz * Math.sin(a);
    }

    /**
     * Turns a point on a block standing at {@code yaw} back into the artist's frame.
     *
     * @param yaw the blockstate's y turn: 0, 90, 180 or 270 for north, east, south and west
     * @return {x, z}, in pixels
     */
    public static double[] toModel(double x, double z, int yaw) {
        double mx = x;
        double mz = z;
        // The blockstate turns (x, z) to (16 - z, x) a quarter at a time; this undoes one quarter.
        for (int i = 0; i < Math.floorMod(yaw / 90, 4); i++) {
            double nx = mz;
            mz = 16.0D - mx;
            mx = nx;
        }
        return new double[]{mx, mz};
    }

    /**
     * Whether a point is on the button itself, tested in the button's own untilted frame. Not against
     * {@link #buttonBox}: that is the upright box round a tilted button, and its top runs back past the button
     * over the face, right in front of a lifted cover - a click meant to drop the cover landed there and pressed
     * the button (seen in game, 2026-11-05). Out there it is the face, and the face drops the cover.
     */
    static boolean onButton(double x, double y, double z) {
        double[] p = turn(new double[]{x, y, z}, FACE_PIVOT, -TILT);
        return p[0] >= BUTTON_FROM[0] - BUTTON_SLACK && p[0] <= BUTTON_TO[0] + BUTTON_SLACK
                && p[1] >= BUTTON_FROM[1] - BUTTON_SLACK && p[1] <= BUTTON_TO[1] + BUTTON_SLACK
                && p[2] >= BUTTON_FROM[2] - BUTTON_SLACK && p[2] <= BUTTON_TO[2] + BUTTON_SLACK;
    }

    private static boolean inside(double[] box, double x, double y, double z) {
        return x >= box[0] - SLACK && x <= box[3] + SLACK
                && y >= box[1] - SLACK && y <= box[4] + SLACK
                && z >= box[2] - SLACK && z <= box[5] + SLACK;
    }

    /** The axis-aligned box round a box turned {@code degrees} about the x axis through {@code pivot}. */
    static double[] turnedBox(double[] from, double[] to, double[] pivot, double degrees) {
        double[] box = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE,
                -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (double y : new double[]{from[1], to[1]}) {
            for (double z : new double[]{from[2], to[2]}) {
                double[] p = turn(new double[]{from[0], y, z}, pivot, degrees);
                box[1] = Math.min(box[1], p[1]);
                box[2] = Math.min(box[2], p[2]);
                box[4] = Math.max(box[4], p[1]);
                box[5] = Math.max(box[5], p[2]);
            }
        }
        box[0] = from[0];
        box[3] = to[0];
        return box;
    }

    /**
     * A point turned about the x axis through {@code pivot}, the way a block model turns an element: by the right
     * hand, so a negative tilt lowers whatever is north of the pivot.
     */
    static double[] turn(double[] point, double[] pivot, double degrees) {
        double a = Math.toRadians(degrees);
        double dy = point[1] - pivot[1];
        double dz = point[2] - pivot[2];
        return new double[]{point[0],
                pivot[1] + dy * Math.cos(a) - dz * Math.sin(a),
                pivot[2] + dy * Math.sin(a) + dz * Math.cos(a)};
    }
}
