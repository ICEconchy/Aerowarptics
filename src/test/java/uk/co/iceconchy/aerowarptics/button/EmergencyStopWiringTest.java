package uk.co.iceconchy.aerowarptics.button;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Emergency Button is wired to the drive the way the owner asked, read off the sources - none of this can be
 * loaded without a game, and every way it comes unhooked still compiles and still looks like it works.
 */
class EmergencyStopWiringTest {

    private static final Path SOURCES = Path.of("src/main/java/uk/co/iceconchy/aerowarptics");
    private static final Path DATA = Path.of("src/main/resources/data/aerowarptics");

    private static String read(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("could not read " + path, e);
        }
    }

    private static String source(String path) {
        return read(SOURCES.resolve(path));
    }

    /** The body of a method, from its signature to the next line that closes a member at class depth. */
    private static String method(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue(start >= 0, "could not find " + signature);
        Matcher end = Pattern.compile("\\R    }\\R").matcher(source);
        assertTrue(end.find(start), "could not find the end of " + signature);
        return source.substring(start, end.end());
    }

    @Test
    void anEmergencyStopsCooldownIsTheTiersWholeFigure() {
        String drive = source("drive/RiftDriveBlockEntity.java");
        for (String signature : new String[]{"public EmergencyStop.Action emergencyStop(",
                "private int emergencyCooldown()", "private void takeEmergencyEnding("}) {
            String body = method(drive, signature);
            assertFalse(body.contains("cool("), signature + " cools an emergency's cooldown");
            assertFalse(body.contains("RiftStorm"), signature + " lets a storm shorten an emergency's cooldown");
        }
        assertTrue(method(drive, "private int emergencyCooldown()").contains("tier.cooldownTicks()"),
                "an emergency's cooldown is no longer the tier's");
        String ending = method(drive, "private void takeEmergencyEnding(");
        assertTrue(ending.contains("charge = 0.0F;"), "an emergency stop no longer drains the drive");
        assertTrue(ending.contains("cooldownTicks = cooldown;") && ending.contains("cooldownTotal = cooldown;"),
                "an emergency stop's countdown or its bar is not the figure it was given");
        assertTrue(method(drive, "private void completeWarp()").contains("emergency ? emergencyCooldown() :"),
                "a ship braked by an emergency stop ends its warp with an ordinary, cooled cooldown");
    }

    @Test
    void abortAndEmergencyStopUndoASequenceTheSameWay() {
        String drive = source("drive/RiftDriveBlockEntity.java");
        assertTrue(method(drive, "public void abort(WarpFailure reason)").contains("standDown("),
                "abort no longer stands the drive down");
        assertTrue(method(drive, "public EmergencyStop.Action emergencyStop(").contains("standDown("),
                "an emergency stop undoes a sequence its own way, and the next fix to abort will miss it");
        String standDown = method(drive, "private void standDown(");
        assertTrue(standDown.contains("restoreOrigin(airship)"),
                "a hull stopped inside the fold is no longer put back where it went in");
    }

    @Test
    void aBrakedArrivalAndACruiseAreLeftToComeToRest() {
        String stop = method(source("drive/RiftDriveBlockEntity.java"), "public EmergencyStop.Action emergencyStop(");
        assertTrue(stop.contains("current.halt("), "a hull coming out of the far rift is not braked");
        assertTrue(stop.contains("cruiseDisengage = true"), "a cruise is not let go of");
        assertTrue(stop.contains("emergencyPending = true"),
                "a braked ship would end with an ordinary cooldown and its charge");
    }

    @Test
    void whatGoesOverTheWireByOrdinalIsAppended() {
        // The constant the semicolon follows is the last; the one the enum's brace follows is too.
        assertTrue(source("warp/WarpFailure.java").contains("EMERGENCY_STOP(\"emergency_stop\");"),
                "EMERGENCY_STOP is not the last WarpFailure - every client's reasons would shift by one");
        assertTrue(Pattern.compile("RIFT_SLAM\\R\\s*}").matcher(source("network/ClientboundWarpEffectPacket.java")).find(),
                "RIFT_SLAM is not the last effect stage");
    }

    @Test
    void aButtonNeverLoadsTheShipItStops() {
        String button = source("button/EmergencyButtonBlockEntity.java");
        assertTrue(button.contains("isLoaded(binding.drivePos())"),
                "a press may load the chunk a ship was last in - a button must never drag one in");
    }

    @Test
    void aBrokenButtonKeepsItsBinding() {
        String loot = read(DATA.resolve("loot_table/blocks/emergency_button.json"));
        assertTrue(loot.contains("minecraft:copy_components") && loot.contains("aerowarptics:emergency_binding"),
                "a broken Emergency Button drops unbound");
    }
}
