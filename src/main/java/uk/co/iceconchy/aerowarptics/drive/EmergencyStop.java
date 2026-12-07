package uk.co.iceconchy.aerowarptics.drive;

import org.jetbrains.annotations.Nullable;
import uk.co.iceconchy.aerowarptics.warp.WarpFlight;

/**
 * What pressing an Emergency Button does to a drive, decided from where the drive is in its sequence.
 *
 * <p>The owner's rules (2026-11-05): it stops a warp at <em>any</em> stage. Before the hull has been moved it
 * simply stands the drive down where the ship is. Inside the fold - where the hull is not anywhere in particular,
 * only parked out of sight inside the entry rift - the ship is thrown back out where it went in, as an abort has
 * always put it. Coming out of the far rift it is braked to a stop where it is, which the arrival search has
 * already proved clear. A cruise brakes too, rather than being stopped dead at ninety blocks a second. And a drive
 * that is not warping at all is left alone: a button anybody may press must not be a way to drain a parked ship.
 *
 * <p>No Minecraft in here, so the table is tested as a table ({@code EmergencyStopTest}).
 */
public final class EmergencyStop {

    /** What a press does. */
    public enum Action {
        /** The drive is not warping: nothing is stopped, drained or cooled. */
        NOTHING_TO_STOP,
        /** A stop is already under way: the hull is still braking from the first press. */
        ALREADY_STOPPING,
        /** Stand the drive down where the ship is: nothing has been moved yet. */
        HALT,
        /** The hull is inside the fold: put it back where it went in, then stand down. */
        THROW_BACK,
        /** The hull is moving under the drive in the world: brake it to a stop, then stand down. */
        BRAKE;

        /** Whether this press stops anything at all. */
        public boolean stops() {
            return this == HALT || this == THROW_BACK || this == BRAKE;
        }
    }

    private EmergencyStop() {
    }

    /**
     * @param state    the drive's state
     * @param stage    the flight's stage, or {@code null} when there is no flight (a cruise, or a sequence still
     *                 spinning up)
     * @param cruising whether a free cruise is in flight - flying under the throttle or already dropping out;
     *                 one still spinning up is not
     * @param pending  whether an earlier press is still bringing the ship to a stop
     */
    public static Action decide(RiftDriveState state, @Nullable WarpFlight.Stage stage, boolean cruising,
                                boolean pending) {
        if (pending) {
            return Action.ALREADY_STOPPING;
        }
        return switch (state) {
            case IDLE, CHARGING, CHARGED, COOLDOWN, ERROR -> Action.NOTHING_TO_STOP;
            case DESTINATION_SELECTED, STABILIZING -> Action.HALT;
            case WARPING, ARRIVING -> {
                if (cruising) {
                    yield Action.BRAKE;
                }
                if (stage == null) {
                    // Warping with no flight is a cruise not yet thrown; arriving with none is a drive that has
                    // handed its ship over in a crossing and has nothing left to stop.
                    yield state == RiftDriveState.WARPING ? Action.HALT : Action.NOTHING_TO_STOP;
                }
                yield switch (stage) {
                    case APPROACH, TRANSIT -> Action.HALT;
                    case CORRIDOR -> Action.THROW_BACK;
                    case BREACH, EMERGE -> Action.BRAKE;
                };
            }
        };
    }
}
