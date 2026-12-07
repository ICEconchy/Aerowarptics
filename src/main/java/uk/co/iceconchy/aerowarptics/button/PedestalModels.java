package uk.co.iceconchy.aerowarptics.button;

import java.util.ArrayList;
import java.util.List;

/**
 * The two button pedestals' models as {@link ModelPart}s, read off the artist's files and drawn sloping to the
 * north: what each block's hit box is cut from and its outline drawn along. {@code PedestalShapeTest} holds these
 * to the model files, so a re-drawn model the numbers have not caught up with fails there.
 */
public final class PedestalModels {

    /**
     * How deep each upright slice of a tilted head is in the hit box, in pixels: thin enough that the box is
     * never a quarter of a pixel proud of the model.
     */
    public static final double HIT_SLICE = 0.5D;
    /** The same for what is stood on and bumped into, where nobody sees the steps. */
    public static final double STAND_SLICE = 2.0D;

    // --- Pedestal Button -------------------------------------------------------------------------------------

    /** The angle and pivot the artist tilted the Pedestal Button's head about. */
    static final double PEDESTAL_TILT = -22.5D;
    static final double[] PEDESTAL_PIVOT = {8.0D, 11.5D, 8.0D};

    /** The head: the sloped face and the rim round it, as one tilted box. */
    static final ModelPart PEDESTAL_HEAD = ModelPart.tilted(new double[]{1, 10, 1}, new double[]{15, 13, 15},
            PEDESTAL_PIVOT, PEDESTAL_TILT);

    /** Everything but the button: foot, column, the two frequency plates on the back, the head and its aerial. */
    static final List<ModelPart> PEDESTAL_BODY = List.of(
            ModelPart.upright(1, 0, 1, 15, 3, 15),
            ModelPart.upright(4, 3, 3, 12, 10, 13),
            ModelPart.upright(6, 3, 12.5, 10, 7, 13.5),
            ModelPart.upright(6, 8, 12.5, 10, 12, 13.5),
            ModelPart.upright(4, 10, 8, 12, 12.25, 13),
            PEDESTAL_HEAD,
            ModelPart.tilted(new double[]{3, 11, 15}, new double[]{4, 12, 17}, PEDESTAL_PIVOT, PEDESTAL_TILT));

    /** The whole Pedestal Button, its button sunk a pixel while it is pressed. */
    static List<ModelPart> pedestalButton(boolean pressed) {
        double low = pressed ? 10.75D : 11.75D;
        return with(PEDESTAL_BODY, ModelPart.tilted(new double[]{6, low, 6}, new double[]{10, low + 2.0D, 10},
                PEDESTAL_PIVOT, PEDESTAL_TILT));
    }

    // --- Emergency Button ------------------------------------------------------------------------------------

    /** The head's sloped face and the rim round it, as one tilted box. */
    static final ModelPart EMERGENCY_HEAD = ModelPart.tilted(new double[]{1, CoverGeometry.FACE_BOTTOM, 1},
            new double[]{15, CoverGeometry.RIM_TOP, 15}, CoverGeometry.FACE_PIVOT, CoverGeometry.TILT);

    /** The pedestal with no cover and no button: what is stood on. */
    static final List<ModelPart> EMERGENCY_BODY = List.of(
            ModelPart.upright(1, 0, 1, 15, 2, 15),
            ModelPart.upright(3, 2, 3, 13, 4, 13),
            ModelPart.upright(4, 4, 4, 12, 11.75, 12),
            EMERGENCY_HEAD);

    /** The Emergency Button without its cover, which swings and is placed by whoever draws it. */
    static List<ModelPart> emergencyButton(boolean pressed) {
        return with(EMERGENCY_BODY, CoverGeometry.buttonPart(pressed));
    }

    private static List<ModelPart> with(List<ModelPart> body, ModelPart part) {
        List<ModelPart> parts = new ArrayList<>(body);
        parts.add(part);
        return List.copyOf(parts);
    }

    private PedestalModels() {
    }
}
