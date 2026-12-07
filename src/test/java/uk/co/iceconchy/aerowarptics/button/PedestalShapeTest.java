package uk.co.iceconchy.aerowarptics.button;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The button pedestals' hit boxes and outlines are the artist's model: every element of each model is inside a
 * part the block knows of, and the slices that stand in for a tilted part hug it rather than standing off it -
 * the staircase of boxes round the old heads, a pixel or more proud of them, was what looked wrong (2026-11-06).
 */
class PedestalShapeTest {

    private static final Path MODELS = Path.of("src/main/resources/assets/aerowarptics/models/block");
    private static final double EPSILON = 1.0e-3D;

    private record Element(String name, double[] from, double[] to, double[] pivot, double angle) {
    }

    private static List<Element> elements(String model) {
        try {
            JsonObject root = JsonParser.parseString(Files.readString(MODELS.resolve(model), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            List<Element> elements = new ArrayList<>();
            for (JsonElement json : root.getAsJsonArray("elements")) {
                JsonObject e = json.getAsJsonObject();
                double[] pivot = {8, 8, 8};
                double angle = 0.0D;
                if (e.has("rotation")) {
                    JsonObject rotation = e.getAsJsonObject("rotation");
                    assertTrue(rotation.get("axis").getAsString().equals("x")
                            || rotation.get("angle").getAsDouble() == 0, model + " turns an element about y or z");
                    pivot = vec(rotation.getAsJsonArray("origin"));
                    angle = rotation.get("angle").getAsDouble();
                }
                elements.add(new Element(e.get("name").getAsString(), vec(e.getAsJsonArray("from")),
                        vec(e.getAsJsonArray("to")), pivot, angle));
            }
            return elements;
        } catch (IOException e) {
            throw new AssertionError("could not read " + model, e);
        }
    }

    private static double[] vec(JsonArray array) {
        return new double[]{array.get(0).getAsDouble(), array.get(1).getAsDouble(), array.get(2).getAsDouble()};
    }

    /** Whether an element lies within a part: turned the same way, and inside its box before the turn. */
    private static boolean within(Element element, ModelPart part) {
        if (Math.abs(element.angle() - part.angle()) > EPSILON) {
            return false;
        }
        if (element.angle() != 0.0D) {
            for (int axis = 0; axis < 3; axis++) {
                if (Math.abs(element.pivot()[axis] - part.pivot()[axis]) > EPSILON) {
                    return false;
                }
            }
        }
        for (int axis = 0; axis < 3; axis++) {
            if (element.from()[axis] < part.from()[axis] - EPSILON || element.to()[axis] > part.to()[axis] + EPSILON) {
                return false;
            }
        }
        return true;
    }

    private static void everyElementIsAPart(String model, List<ModelPart> parts) {
        for (Element element : elements(model)) {
            assertTrue(parts.stream().anyMatch(part -> within(element, part)),
                    model + "'s element '" + element.name() + "' is outside every part of the hit box and outline");
        }
    }

    @Test
    void thePedestalButtonIsItsModel() {
        everyElementIsAPart("pedestal_button.json", PedestalModels.pedestalButton(false));
        everyElementIsAPart("pedestal_button_pressed.json", PedestalModels.pedestalButton(true));
    }

    @Test
    void theEmergencyButtonIsItsModel() {
        everyElementIsAPart("emergency_button.json", PedestalModels.emergencyButton(false));
        everyElementIsAPart("emergency_button_pressed.json", PedestalModels.emergencyButton(true));
        everyElementIsAPart("emergency_button_lid.json", CoverGeometry.coverParts(0.0D));
    }

    /** Each slice of a tilted head covers the head where it is, and is no taller than the head is across it. */
    @Test
    void theSlicesHugATiltedHead() {
        for (ModelPart head : List.of(PedestalModels.PEDESTAL_HEAD, PedestalModels.EMERGENCY_HEAD)) {
            VoxelShape shape = head.slices(PedestalModels.HIT_SLICE, false);
            for (double[] corner : head.corners()) {
                assertTrue(shape.bounds().inflate(EPSILON).contains(corner[0] / 16.0D, corner[1] / 16.0D,
                        corner[2] / 16.0D), "a corner of the head is outside its hit box");
            }
            for (AABB slice : shape.toAabbs()) {
                double z0 = slice.minZ * 16.0D;
                double z1 = slice.maxZ * 16.0D;
                assertTrue(z1 - z0 <= PedestalModels.HIT_SLICE + EPSILON, "a slice is deeper than it should be");
                double[] exact = span(head, z0, z1);
                // To within the sampling's own grain: a twentieth of a pixel.
                assertTrue(slice.minY * 16.0D >= exact[0] - 0.05D && slice.maxY * 16.0D <= exact[1] + 0.05D,
                        "a slice is taller than the head across it");
            }
        }
    }

    /** The head's height range across depths z0 to z1, sampled finely through the turned box. */
    private static double[] span(ModelPart part, double z0, double z1) {
        double low = Double.MAX_VALUE;
        double high = -Double.MAX_VALUE;
        int grid = 400;
        for (int a = 0; a <= grid; a++) {
            for (int b = 0; b <= grid; b++) {
                double y = part.from()[1] + (part.to()[1] - part.from()[1]) * a / grid;
                double z = part.from()[2] + (part.to()[2] - part.from()[2]) * b / grid;
                double[] p = CoverGeometry.turn(new double[]{part.from()[0], y, z}, part.pivot(), part.angle());
                if (p[2] >= z0 - 0.02D && p[2] <= z1 + 0.02D) {
                    low = Math.min(low, p[1]);
                    high = Math.max(high, p[1]);
                }
            }
        }
        return new double[]{low, high};
    }
}
