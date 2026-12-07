package uk.co.iceconchy.aerowarptics.button;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Emergency Button's cover: up with a little overshoot, down with a clack, and still at either end. */
class LidSwingTest {

    @Test
    void aCoverNobodyHasTouchedIsShut() {
        assertEquals(0.0F, LidSwing.angle(false, Float.MAX_VALUE), 1.0e-4F);
    }

    @Test
    void itRestsOpenAtItsAngle() {
        assertEquals(LidSwing.OPEN_ANGLE, LidSwing.angle(true, LidSwing.OPEN_TICKS), 1.0e-3F);
        assertEquals(LidSwing.OPEN_ANGLE, LidSwing.angle(true, 1000.0F), 1.0e-3F);
        assertEquals(0.0F, LidSwing.angle(true, 0.0F), 1.0e-3F);
    }

    @Test
    void itOvershootsALittleOnTheWayUpAndNeverMuch() {
        float most = 0.0F;
        for (float t = 0.0F; t <= LidSwing.OPEN_TICKS; t += 0.05F) {
            most = Math.max(most, LidSwing.angle(true, t));
        }
        assertTrue(most > LidSwing.OPEN_ANGLE, "a sprung cover overshoots");
        assertTrue(most < LidSwing.OPEN_ANGLE + 15.0F, "and does not swing round into the pedestal");
    }

    @Test
    void itDropsShutGatheringSpeedAndLandsAtNothing() {
        float last = LidSwing.angle(false, 0.0F);
        assertEquals(LidSwing.OPEN_ANGLE, last, 1.0e-3F);
        float lastStep = 0.0F;
        for (float t = 0.5F; t <= LidSwing.CLOSE_TICKS; t += 0.5F) {
            float angle = LidSwing.angle(false, t);
            float step = last - angle;
            assertTrue(step > lastStep - 1.0e-4F, "the cover slowed as it fell at " + t);
            assertTrue(angle >= 0.0F, "the cover went through the face at " + t);
            lastStep = step;
            last = angle;
        }
        assertEquals(0.0F, LidSwing.angle(false, LidSwing.CLOSE_TICKS), 1.0e-4F);
    }
}
