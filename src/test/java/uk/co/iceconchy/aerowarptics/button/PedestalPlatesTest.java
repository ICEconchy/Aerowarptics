package uk.co.iceconchy.aerowarptics.button;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The Pedestal Button's frequency slots sit on the artist's two plates, whichever way the button faces.
 *
 * <p>A slot a few pixels off its plate still works - it simply takes clicks aimed at something else, and draws
 * its items floating in the air beside the plate - so this reads the plates out of the model and the turn for
 * each facing out of the blockstate, and holds {@link PedestalPlates} to both.
 */
class PedestalPlatesTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/aerowarptics");
    private static final double TOLERANCE = 0.05D;

    private static JsonObject read(String path) {
        try {
            return JsonParser.parseString(Files.readString(ASSETS.resolve(path), StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (IOException e) {
            throw new AssertionError("could not read " + path, e);
        }
    }

    /** The centre of a plate's outer (south) face, in pixels, as the artist drew it facing north. */
    private static double[] plate(boolean upper) {
        for (JsonElement element : read("models/block/pedestal_button.json").getAsJsonArray("elements")) {
            JsonObject box = element.getAsJsonObject();
            JsonArray from = box.getAsJsonArray("from");
            JsonArray to = box.getAsJsonArray("to");
            String name = box.get("name").getAsString();
            // The upper plate is `freq1`; the lower is the thin `mid` on the column's back, not the column.
            boolean wanted = upper ? name.equals("freq1")
                    : name.equals("mid") && from.get(2).getAsDouble() == 12.5D;
            if (wanted) {
                return new double[]{
                        (from.get(0).getAsDouble() + to.get(0).getAsDouble()) / 2.0D,
                        (from.get(1).getAsDouble() + to.get(1).getAsDouble()) / 2.0D,
                        to.get(2).getAsDouble()};
            }
        }
        throw new AssertionError("the model has no " + (upper ? "upper" : "lower") + " plate");
    }

    /** The blockstate's y turn for a facing. */
    private static int yaw(Direction facing) {
        JsonObject variant = read("blockstates/pedestal_button.json").getAsJsonObject("variants")
                .getAsJsonObject("facing=" + facing.getSerializedName() + ",powered=false");
        assertNotNull(variant, "no variant for " + facing);
        return variant.has("y") ? variant.get("y").getAsInt() : 0;
    }

    /** A point turned as a blockstate's y turns it: clockwise from above, a quarter at a time. */
    private static double[] turn(double[] point, int degrees) {
        double x = point[0];
        double z = point[2];
        for (int i = 0; i < (degrees / 90) % 4; i++) {
            double nx = 16.0D - z;
            z = x;
            x = nx;
        }
        return new double[]{x, point[1], z};
    }

    @Test
    void eachSlotIsOnItsPlateWhicheverWayTheButtonFaces() {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (boolean upper : new boolean[]{true, false}) {
                double[] expected = turn(plate(upper), yaw(facing));
                Vec3 slot = PedestalPlates.centre(facing, upper).scale(16.0D);
                String which = (upper ? "upper" : "lower") + " slot facing " + facing;
                assertEquals(expected[0], slot.x, TOLERANCE, which + ", x");
                assertEquals(expected[1], slot.y, TOLERANCE, which + ", y");
                assertEquals(expected[2], slot.z, TOLERANCE, which + ", z");
            }
        }
    }
}
