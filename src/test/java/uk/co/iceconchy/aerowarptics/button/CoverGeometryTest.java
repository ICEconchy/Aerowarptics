package uk.co.iceconchy.aerowarptics.button;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static uk.co.iceconchy.aerowarptics.button.CoverGeometry.Part.BODY;
import static uk.co.iceconchy.aerowarptics.button.CoverGeometry.Part.BUTTON;
import static uk.co.iceconchy.aerowarptics.button.CoverGeometry.Part.COVER;

/**
 * The Emergency Button's cover can be lifted and let drop without the button being pressed, and the button pressed
 * only once the cover is up - with the hit boxes read against the artist's model, so a re-drawn cover that the
 * numbers have not caught up with fails here rather than taking clicks a pixel from where it is drawn.
 */
class CoverGeometryTest {

    private static final Path MODELS = Path.of("src/main/resources/assets/aerowarptics/models/block");
    private static final double EPSILON = 1.0e-4D;

    private static JsonObject element(String model, String name) {
        try {
            JsonObject root = JsonParser.parseString(Files.readString(MODELS.resolve(model), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            for (JsonElement element : root.getAsJsonArray("elements")) {
                if (element.getAsJsonObject().get("name").getAsString().equals(name)) {
                    return element.getAsJsonObject();
                }
            }
        } catch (IOException e) {
            throw new AssertionError("could not read " + model, e);
        }
        throw new AssertionError(model + " has no element " + name);
    }

    private static double[] vec(JsonObject element, String key) {
        JsonArray array = key.equals("origin") ? element.getAsJsonObject("rotation").getAsJsonArray("origin")
                : element.getAsJsonArray(key);
        return new double[]{array.get(0).getAsDouble(), array.get(1).getAsDouble(), array.get(2).getAsDouble()};
    }

    private static double angle(JsonObject element) {
        return element.getAsJsonObject("rotation").get("angle").getAsDouble();
    }

    /** The centre of a box. */
    private static double[] centre(double[] box) {
        return new double[]{(box[0] + box[3]) / 2.0D, (box[1] + box[4]) / 2.0D, (box[2] + box[5]) / 2.0D};
    }

    @Test
    void theNumbersAreTheArtists() {
        JsonObject glass = element("emergency_button_lid.json", "glass");
        JsonObject hinge = element("emergency_button_lid.json", "hinge");
        JsonObject button = element("emergency_button.json", "button");
        assertArrayEquals(vec(glass, "from"), CoverGeometry.COVER_FROM, EPSILON, "the cover's near corner");
        // The cover's far corner: as wide as both, as tall as the glass, as deep as the hinge.
        assertArrayEquals(new double[]{vec(hinge, "to")[0], vec(glass, "to")[1], vec(hinge, "to")[2]},
                CoverGeometry.COVER_TO, EPSILON, "the cover's far corner");
        assertEquals(vec(glass, "to")[0], vec(hinge, "to")[0], EPSILON, "the glass and hinge are no longer as wide");
        assertArrayEquals(vec(glass, "origin"), CoverGeometry.HINGE, EPSILON, "the glass's pivot");
        assertArrayEquals(vec(hinge, "origin"), CoverGeometry.HINGE, EPSILON, "the hinge's pivot");
        assertEquals(angle(glass), CoverGeometry.TILT, EPSILON);
        assertArrayEquals(vec(button, "from"), CoverGeometry.BUTTON_FROM, EPSILON, "the button's near corner");
        assertArrayEquals(vec(button, "to"), CoverGeometry.BUTTON_TO, EPSILON, "the button's far corner");
        assertArrayEquals(vec(button, "origin"), CoverGeometry.FACE_PIVOT, EPSILON, "the face's pivot");
        assertEquals(angle(button), CoverGeometry.TILT, EPSILON);
        JsonObject face = element("emergency_button.json", "face");
        assertEquals(vec(face, "from")[1], CoverGeometry.FACE_BOTTOM, EPSILON, "the face's underside");
    }

    @Test
    void theShutCoverHidesTheWholeButton() {
        double[] cover = CoverGeometry.coverBox(false);
        double[] button = CoverGeometry.buttonBox();
        for (int axis = 0; axis < 3; axis++) {
            assertTrue(cover[axis] <= button[axis] && cover[axis + 3] >= button[axis + 3],
                    "part of the button sticks out from under the shut cover along axis " + axis);
        }
    }

    @Test
    void theLiftedCoverIsClearOfTheButton() {
        double[] cover = CoverGeometry.coverBox(true);
        double[] button = CoverGeometry.buttonBox();
        // Clear by more than the slack either side, or a click on the one could be taken for the other.
        assertTrue(cover[2] - button[5] > 0.0D, "the lifted cover still hangs over the button");
        assertTrue(cover[4] > 16.0D, "the lifted cover stands up out of the block, as it is drawn");
    }

    @Test
    void aShutCoverOnlyEverLifts() {
        double[] button = centre(CoverGeometry.buttonBox());
        assertEquals(COVER, CoverGeometry.partAt(button[0], button[1], button[2], false),
                "clicking where the button is, under a shut cover, pressed it");
        double[] cover = centre(CoverGeometry.coverBox(false));
        assertEquals(COVER, CoverGeometry.partAt(cover[0], cover[1], cover[2], false));
        assertEquals(BODY, CoverGeometry.partAt(8.0D, 1.0D, 8.0D, false), "the foot lifted the cover");
    }

    @Test
    void aLiftedCoverDropsAndOnlyTheButtonPresses() {
        double[] button = centre(CoverGeometry.buttonBox());
        assertEquals(BUTTON, CoverGeometry.partAt(button[0], button[1], button[2], true));
        double[] top = CoverGeometry.turn(new double[]{8.0D, CoverGeometry.BUTTON_TO[1], 8.0D},
                CoverGeometry.FACE_PIVOT, CoverGeometry.TILT);
        assertEquals(BUTTON, CoverGeometry.partAt(top[0], top[1], top[2], true), "the top of the button");
        double[] cover = centre(CoverGeometry.coverBox(true));
        assertEquals(COVER, CoverGeometry.partAt(cover[0], cover[1], cover[2], true));
        // The face beside the button, which is how a lifted cover is let drop from in front of it.
        double rim = CoverGeometry.surfaceAt(CoverGeometry.RIM_TOP, 3.0D);
        assertEquals(COVER, CoverGeometry.partAt(2.0D, rim, 3.0D, true));
        assertEquals(BODY, CoverGeometry.partAt(8.0D, 1.0D, 8.0D, true), "the foot dropped the cover");
    }

    /**
     * The button's hit box is the upright box round a tilted button. The button leans back, so the top of that box
     * over its low front edge is empty air - the first thing a ray from in front reaches on its way to a lifted
     * cover. A click there, aimed at the cover, pressed the button in game; it is the cover's.
     */
    @Test
    void theEmptyTopOfTheButtonsBoxIsTheCovers() {
        double[] box = CoverGeometry.buttonBox();
        assertEquals(COVER, CoverGeometry.partAt(8.0D, box[4], box[2], true),
                "a click over the button's low front edge presses the button");
        double[] corner = CoverGeometry.turn(new double[]{8.0D, CoverGeometry.BUTTON_TO[1], CoverGeometry.BUTTON_TO[2]},
                CoverGeometry.FACE_PIVOT, CoverGeometry.TILT);
        assertEquals(box[4], corner[1], 1.0e-6D, "the button's highest point is no longer its back top edge");
        assertEquals(BUTTON, CoverGeometry.partAt(corner[0], corner[1], corner[2], true),
                "the button's own top edge no longer presses it");
    }

    /**
     * A click lands on the surface of whatever box the ray reaches first, so every face of every slice of the
     * button's hit box a player can see - its top, its front, its sides - has to count as the button. A centre of
     * the button's upright box, landing on empty air in front of it, was taken for the cover in game.
     */
    @Test
    void everyFaceOfTheButtonsHitBoxPresses() {
        for (double[] step : CoverGeometry.buttonSteps()) {
            double midX = (step[0] + step[3]) / 2.0D;
            double midY = (step[1] + step[4]) / 2.0D;
            double midZ = (step[2] + step[5]) / 2.0D;
            double[][] faces = {
                    {midX, step[4], midZ},   // top
                    {midX, midY, step[2]},   // front
                    {midX, step[4], step[2]}, // front top edge
                    {step[0], midY, midZ},   // side
                    {step[3], step[4], midZ}};
            for (double[] face : faces) {
                assertEquals(BUTTON, CoverGeometry.partAt(face[0], face[1], face[2], true),
                        String.format("a click at (%.2f, %.2f, %.2f) on the button's hit box does not press it",
                                face[0], face[1], face[2]));
            }
        }
    }
}
