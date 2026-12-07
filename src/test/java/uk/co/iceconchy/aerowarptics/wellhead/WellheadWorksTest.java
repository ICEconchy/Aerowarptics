package uk.co.iceconchy.aerowarptics.wellhead;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A running Rift Wellhead's look as arithmetic: the agitator stays inside the glass, turns smoothly whatever the
 * shaft does, the pool fills as the tank does, a fed block falls from the hatch into the tear, and every tell of
 * strain moves without a jump.
 */
class WellheadWorksTest {

    private static final int SAMPLES = 2_000;

    @Test
    void theAgitatorNeverReachesTheGlass() {
        for (int radius = 1; radius <= WellheadStructure.MAX_RADIUS; radius++) {
            WellheadWorks.Ring[] rings = WellheadWorks.rings(radius);
            assertEquals(radius, rings.length, "a ring a tier");
            double room = WellheadWorks.chamber(radius) - WellheadWorks.CLEARANCE;
            double inside = Double.MAX_VALUE;
            for (WellheadWorks.Ring ring : rings) {
                assertTrue(ring.sweep() <= room, "tier radius " + radius + ": a ring sweeps " + ring.sweep()
                        + " in a chamber of " + room);
                assertTrue(ring.radius() + ring.half() < inside, "rings are not nested, outermost first");
                inside = ring.radius() - ring.half();
            }
        }
    }

    @Test
    void aWellsTearShowsRoundItsPortsAndStaysInsideItsGlass() {
        for (int radius = 2; radius <= WellheadStructure.MAX_RADIUS; radius++) {
            double resting = WellheadWorks.FULL_TEAR * 0.4D * WellheadWorks.tearSize(radius);
            double full = WellheadWorks.FULL_TEAR * WellheadWorks.tearSize(radius);
            assertTrue(full <= WellheadWorks.chamber(radius), "a tear at full gape reaches the glass at radius " + radius);
            assertTrue(WellheadWorks.tearSize(radius) >= WellheadWorks.tearSize(radius - 1), "a larger frame, a smaller tear");
            if (radius == WellheadStructure.MAX_RADIUS) {
                assertTrue(resting > 0.5D, "a resting tier III tear hides behind a one-block port");
            }
        }
        assertEquals(1.0D, WellheadWorks.tearSize(1), "a tier I has no chamber to grow into");
        for (int radius = 2; radius <= WellheadStructure.MAX_RADIUS; radius++) {
            // The worst a tremble at the brink and a full breath can swell it.
            double swell = (1.0D + WellheadWorks.BREATH) * (1.0D + WellheadWorks.tremble(1.0D));
            assertTrue(WellheadWorks.FULL_TEAR * WellheadWorks.tearScale(radius, swell) <= WellheadWorks.chamber(radius),
                    "a trembling tear at full gape reaches the glass at radius " + radius);
        }
    }

    @Test
    void theAgitatorTurnsWithTheShaftAndStandsStillWithoutOne() {
        assertEquals(0.0D, WellheadWorks.turnPerTick(0.0D));
        assertTrue(WellheadWorks.turnPerTick(32.0D) > 0.0D);
        assertTrue(WellheadWorks.turnPerTick(-32.0D) < 0.0D, "a shaft turned the other way turns it the other way");
        assertTrue(WellheadWorks.turnPerTick(64.0D) > WellheadWorks.turnPerTick(16.0D));
        assertTrue(Math.abs(WellheadWorks.turnPerTick(256.0D)) <= 14.0D, "fast enough to strobe");
    }

    @Test
    void aChangeOfSpeedNeverSnapsTheRings() {
        double angle = 0.0D;
        double rpm = 8.0D;
        for (int tick = 0; tick < SAMPLES; tick++) {
            if (tick % 97 == 0) {
                rpm = (tick * 37 % 512) - 256;
            }
            double next = WellheadWorks.step(angle, rpm);
            double moved = Math.abs(next - angle);
            moved = Math.min(moved, 360.0D - moved);
            assertTrue(moved <= 14.0D + 1.0e-9, "a ring jumped " + moved + " degrees in a tick");
            assertTrue(next >= 0.0D && next < 360.0D);
            angle = next;
        }
    }

    @Test
    void thePoolFillsWithTheTankAndStaysOnTheFloor() {
        for (int radius = 1; radius <= WellheadStructure.MAX_RADIUS; radius++) {
            assertEquals(0.0D, WellheadWorks.depth(radius, 0.0D), "an empty tank leaves no pool");
            assertTrue(WellheadWorks.depth(radius, 0.001D) > 0.0D, "the first drop shows");
            double last = 0.0D;
            for (int step = 0; step <= 100; step++) {
                double depth = WellheadWorks.depth(radius, step / 100.0D);
                assertTrue(depth >= last, "a fuller tank made a shallower pool");
                assertTrue(depth <= WellheadWorks.deepest(radius) + 1.0e-9);
                last = depth;
            }
            assertEquals(WellheadWorks.deepest(radius), WellheadWorks.depth(radius, 2.0D), 1.0e-9, "clamped");
            assertTrue(WellheadWorks.floor(radius) + WellheadWorks.deepest(radius) < 0.0D,
                    "a full pool rises over the tear's middle");
        }
    }

    @Test
    void aFedBlockFallsFromTheHatchIntoTheTear() {
        for (int radius = 1; radius <= WellheadStructure.MAX_RADIUS; radius++) {
            double room = WellheadWorks.chamber(radius);
            double[] start = WellheadWorks.fall(radius, 0.0D, 1.0D);
            assertEquals(0.0D, Math.hypot(start[0], start[2]), 1.0e-9, "starts under the hatch");
            assertEquals(room - 0.25D, start[1], 1.0e-9);
            double[] end = WellheadWorks.fall(radius, 1.0D, 1.0D);
            assertEquals(0.0D, Math.abs(end[0]) + Math.abs(end[1]) + Math.abs(end[2]), 1.0e-9, "ends in the tear");
            assertEquals(0.0D, end[3], 1.0e-9, "and is gone");
            double[] last = start;
            for (int step = 1; step <= SAMPLES; step++) {
                double[] at = WellheadWorks.fall(radius, step / (double) SAMPLES, 1.0D);
                double moved = Math.sqrt(Math.pow(at[0] - last[0], 2) + Math.pow(at[1] - last[1], 2)
                        + Math.pow(at[2] - last[2], 2));
                assertTrue(moved < 0.05D, "a fed block jumped " + moved);
                for (int axis = 0; axis < 3; axis++) {
                    assertTrue(Math.abs(at[axis]) <= room, "a fed block left the chamber");
                }
                last = at;
            }
        }
    }

    @Test
    void aFedBlockSinksIntoTheHatchFromAbove() {
        for (int radius = 1; radius <= WellheadStructure.MAX_RADIUS; radius++) {
            double top = radius + 0.5D;
            assertTrue(WellheadWorks.enter(radius, 0.0D)[1] > top + 0.5D, "starts clear above the hatch");
            assertTrue(WellheadWorks.enter(radius, 1.0D)[1] < top, "ends inside the hatch block, out of sight");
            double last = Double.MAX_VALUE;
            for (int step = 0; step <= 100; step++) {
                double[] at = WellheadWorks.enter(radius, step / 100.0D);
                assertTrue(at[1] <= last, "rose on its way in");
                assertEquals(0.0D, Math.abs(at[0]) + Math.abs(at[2]), 1.0e-9, "off the hatch's middle");
                last = at[1];
            }
        }
    }

    @Test
    void thePortsThrobWithTheShaftAndBreatheWithoutIt() {
        for (int degrees = 0; degrees < 720; degrees++) {
            double turning = WellheadWorks.portPulse(degrees, true, 0.0D);
            assertTrue(turning >= 0.5D - 1.0e-9 && turning <= 1.0D + 1.0e-9, "a throbbing port looks switched off");
            assertTrue(Math.abs(turning - WellheadWorks.portPulse(degrees + 1, true, 0.0D)) < 0.02D);
        }
        for (int tick = 0; tick < 200; tick++) {
            double idle = WellheadWorks.portPulse(0.0D, false, tick);
            assertTrue(idle >= 0.5D - 1.0e-9 && idle <= 1.0D + 1.0e-9);
        }
    }

    @Test
    void everyTellOfStrainMovesWithoutAJump() {
        double[] last = tells(0.0D);
        for (int step = 1; step <= SAMPLES; step++) {
            double strain = step / (double) SAMPLES;
            double[] now = tells(strain);
            for (int i = 0; i < now.length; i++) {
                assertTrue(Math.abs(now[i] - last[i]) < 0.03D, "tell " + i + " jumped at strain " + strain);
            }
            last = now;
        }
    }

    @Test
    void eachBandShowsItsOwnTell() {
        assertEquals(0.0D, WellheadWorks.arcsPerSecond(0.1D), "a calm well throws no arcs");
        assertEquals(0.0D, WellheadWorks.tremble(0.1D));
        assertTrue(WellheadWorks.arcsPerSecond(0.5D) > 0.0D, "a straining one does");
        assertEquals(0.0D, WellheadWorks.alarm(WellheadReactor.TEARING), "no alarm short of critical");
        assertEquals(1.0D, WellheadWorks.alarm(WellheadReactor.CRITICAL), 1.0e-9);
        assertEquals(WellheadWorks.CALM_GLOW, WellheadWorks.glowColour(0.1D));
        assertEquals(WellheadWorks.CRITICAL_GLOW, WellheadWorks.glowColour(0.95D));
        assertTrue(WellheadWorks.glow(0.0D, true) > WellheadWorks.glow(0.0D, false), "a turning well glows steadier");
        assertTrue(WellheadWorks.glow(0.8D, true) > WellheadWorks.glow(0.2D, true));
    }

    @Test
    void anIdleTearBreathesGently() {
        for (int tick = 0; tick < 400; tick++) {
            double breath = WellheadWorks.breath(tick);
            assertTrue(Math.abs(breath - 1.0D) <= WellheadWorks.BREATH + 1.0e-9);
            assertTrue(Math.abs(breath - WellheadWorks.breath(tick + 1)) < 0.01D);
        }
    }

    private static double[] tells(double strain) {
        int colour = WellheadWorks.glowColour(strain);
        return new double[]{WellheadWorks.tremble(strain), WellheadWorks.arcsPerSecond(strain) / 8.0D,
                WellheadWorks.arcWeight(strain), WellheadWorks.glow(strain, true), WellheadWorks.alarm(strain),
                ((colour >> 16) & 0xFF) / 255.0D, ((colour >> 8) & 0xFF) / 255.0D, (colour & 0xFF) / 255.0D};
    }
}
