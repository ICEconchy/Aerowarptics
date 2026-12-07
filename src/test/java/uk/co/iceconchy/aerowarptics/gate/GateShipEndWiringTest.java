package uk.co.iceconchy.aerowarptics.gate;

import org.junit.jupiter.api.Test;
import uk.co.iceconchy.aerowarptics.hold.HoldPurpose;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A gate whose far end is aboard a ship never sends anybody to that ship while it is not loaded, and keeps it
 * loaded while the gate is open.
 *
 * <p>Both failures are silent and need a server to see. A far gate aboard an unloaded ship has a plot position and
 * no ship to turn it into the world through, and the arrival was worked out anyway: the traveller was put at the
 * plot coordinates themselves, (20481027, 130, 20507659), with no sub-level there (found in game 2026-11-21). And
 * the far ship came back on a reach of the ground it was last seen over, drifted a few blocks past that ground and
 * was put away again within two seconds. So this reads the sources for the lines that stop both.
 */
class GateShipEndWiringTest {

    private static final Path SOURCES = Path.of("src/main/java/uk/co/iceconchy/aerowarptics");

    private static String source(String path) {
        try {
            return Files.readString(SOURCES.resolve(path), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("could not read " + path, e);
        }
    }

    private static String method(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue(start >= 0, "could not find " + signature);
        Matcher end = Pattern.compile("\\R    }\\R").matcher(source);
        assertTrue(end.find(start), "could not find the end of " + signature);
        return source.substring(start, end.end());
    }

    private static boolean before(String body, String first, String second) {
        int one = body.indexOf(first);
        int two = body.indexOf(second);
        return one >= 0 && two >= 0 && one < two;
    }

    @Test
    void nothingCrossesToAFarEndWhoseShipIsNotLoaded() {
        String traversal = method(source("gate/RiftGateBlockEntity.java"), "private void tickTraversal(");
        assertTrue(before(traversal, "farUnloaded(", "moveVehicles("),
                "tickTraversal carries vehicles before asking whether the far end's ship is there");
        assertTrue(before(traversal, "farUnloaded(", "moveEntities("),
                "tickTraversal carries travellers before asking whether the far end's ship is there");
        String guard = traversal.substring(traversal.indexOf("farUnloaded("));
        guard = guard.substring(0, guard.indexOf("return;"));
        assertTrue(guard.contains("GateFailure.DESTINATION_LOADING"),
                "a traveller turned back from an unloaded far end is not told why");
    }

    @Test
    void theUnloadedCheckLooksForAPlotAndAMissingShip() {
        String check = method(source("gate/RiftGateBlockEntity.java"), "private static boolean farUnloaded(");
        assertTrue(check.contains("Holds.inPlot("), "farUnloaded does not ask whether the far gate is in plot space");
        assertTrue(check.contains("farAirship == null"), "farUnloaded does not ask whether the far ship is there");
    }

    @Test
    void aGateEndAboardALoadedShipHoldsTheShipItself() {
        String hold = method(source("gate/GateTicket.java"), "public static void hold(");
        assertTrue(before(hold, "Holds.holdShip(", "Holds.reachShipAt("),
                "a gate end aboard a loaded ship is held by the ground under it, which a drifting hull leaves");
        assertTrue(hold.contains("HoldPurpose.GATE_FAR_END"), "a gate's ship hold is not filed as a gate's");
        assertTrue(HoldPurpose.GATE_FAR_END.holdsShip(), "GATE_FAR_END is not counted as a purpose that holds a ship");
    }

    @Test
    void aConnectionHoldsBothEndsOnItsFirstOpenTickAndLetsGoOnHangingUp() {
        String gate = source("gate/RiftGateBlockEntity.java");
        assertTrue(method(gate, "private void connect(").contains("ticketTimer = 0;"),
                "a new connection waits out the last one's renewal timer before holding either end");
        String hangUp = method(gate, "public void hangUp(");
        assertTrue(hangUp.contains("Holds.releaseShip(") && hangUp.contains("HoldPurpose.GATE_FAR_END"),
                "hanging up leaves the ships either end held until their leases lapse");
    }
}
