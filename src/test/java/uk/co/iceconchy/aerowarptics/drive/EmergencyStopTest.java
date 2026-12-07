package uk.co.iceconchy.aerowarptics.drive;

import org.junit.jupiter.api.Test;
import uk.co.iceconchy.aerowarptics.warp.WarpFlight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static uk.co.iceconchy.aerowarptics.drive.EmergencyStop.Action.ALREADY_STOPPING;
import static uk.co.iceconchy.aerowarptics.drive.EmergencyStop.Action.BRAKE;
import static uk.co.iceconchy.aerowarptics.drive.EmergencyStop.Action.HALT;
import static uk.co.iceconchy.aerowarptics.drive.EmergencyStop.Action.NOTHING_TO_STOP;
import static uk.co.iceconchy.aerowarptics.drive.EmergencyStop.Action.THROW_BACK;

/**
 * What an Emergency Button does at every point of a drive's sequence - the owner's table (2026-11-05).
 *
 * <p>The failure this guards is quiet in both directions: a stage that falls through to "nothing to stop"
 * leaves the button doing nothing at the one moment it was pressed for, and a parked drive that answers
 * anything but "nothing" is a drive any passer-by can drain.
 */
class EmergencyStopTest {

    @Test
    void aDriveThatIsNotWarpingIsLeftAlone() {
        for (RiftDriveState state : new RiftDriveState[]{RiftDriveState.IDLE, RiftDriveState.CHARGING,
                RiftDriveState.CHARGED, RiftDriveState.COOLDOWN, RiftDriveState.ERROR}) {
            assertEquals(NOTHING_TO_STOP, EmergencyStop.decide(state, null, false, false), state.name());
            assertFalse(EmergencyStop.decide(state, null, false, false).stops());
        }
    }

    @Test
    void aSequenceStillSpinningUpIsStoodDownWhereItIs() {
        assertEquals(HALT, EmergencyStop.decide(RiftDriveState.DESTINATION_SELECTED, null, false, false));
        assertEquals(HALT, EmergencyStop.decide(RiftDriveState.STABILIZING, null, false, false));
        // Warping with no flight and no cruise in the air yet: nothing has been thrown.
        assertEquals(HALT, EmergencyStop.decide(RiftDriveState.WARPING, null, false, false));
    }

    @Test
    void theRunAtTheRiftAndThePassageHaltWhereTheHullIs() {
        assertEquals(HALT, EmergencyStop.decide(RiftDriveState.WARPING, WarpFlight.Stage.APPROACH, false, false));
        assertEquals(HALT, EmergencyStop.decide(RiftDriveState.WARPING, WarpFlight.Stage.TRANSIT, false, false));
    }

    @Test
    void insideTheFoldTheHullIsThrownBackOutWhereItWentIn() {
        assertEquals(THROW_BACK, EmergencyStop.decide(RiftDriveState.WARPING, WarpFlight.Stage.CORRIDOR, false, false));
    }

    @Test
    void comingOutOfTheFarRiftTheHullIsBrakedWhereItIs() {
        for (RiftDriveState state : new RiftDriveState[]{RiftDriveState.WARPING, RiftDriveState.ARRIVING}) {
            assertEquals(BRAKE, EmergencyStop.decide(state, WarpFlight.Stage.BREACH, false, false), state.name());
            assertEquals(BRAKE, EmergencyStop.decide(state, WarpFlight.Stage.EMERGE, false, false), state.name());
        }
    }

    @Test
    void aCruiseInFlightBrakesRatherThanStoppingDead() {
        assertEquals(BRAKE, EmergencyStop.decide(RiftDriveState.WARPING, null, true, false));
    }

    @Test
    void aDriveThatHasHandedItsShipOverHasNothingToStop() {
        assertEquals(NOTHING_TO_STOP, EmergencyStop.decide(RiftDriveState.ARRIVING, null, false, false));
    }

    @Test
    void aSecondPressWhileBrakingChangesNothing() {
        for (RiftDriveState state : RiftDriveState.values()) {
            assertEquals(ALREADY_STOPPING, EmergencyStop.decide(state, WarpFlight.Stage.EMERGE, false, true));
        }
    }

    @Test
    void everyWarpingStageStopsSomething() {
        for (WarpFlight.Stage stage : WarpFlight.Stage.values()) {
            assertTrue(EmergencyStop.decide(RiftDriveState.WARPING, stage, false, false).stops(), stage.name());
        }
    }

    @Test
    void aHaltBleedsTheSpeedAwayEvenlyToNothing() {
        int total = 10;
        assertEquals(1.0D, WarpFlight.haltSpeed(total, total), 1.0e-9);
        assertEquals(0.0D, WarpFlight.haltSpeed(0, total), 1.0e-9);
        double last = 1.0D;
        for (int left = total - 1; left >= 0; left--) {
            double speed = WarpFlight.haltSpeed(left, total);
            assertTrue(speed < last, "the halt sped up at " + left);
            assertEquals(0.1D, last - speed, 1.0e-9, "an uneven step is a jolt on the deck");
            last = speed;
        }
    }
}
