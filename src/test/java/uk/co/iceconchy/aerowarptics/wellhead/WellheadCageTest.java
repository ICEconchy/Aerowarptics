package uk.co.iceconchy.aerowarptics.wellhead;

import org.junit.jupiter.api.Test;
import uk.co.iceconchy.aerowarptics.collapse.CradleRing;
import uk.co.iceconchy.aerowarptics.stabiliser.StabiliserStatus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where a Rift Wellhead's guide asks for stabilisers, what the pull draws to, and that a stabiliser in a cage says so.
 */
class WellheadCageTest {

    private static final int REACH = 8;
    private static final WellheadCage.Sight ANYWHERE = (dx, dy, dz) -> true;

    // ------------------------------------------------------------------ the ring

    @Test
    void theRingStandsClearOfTheFrameAndOffEveryFacesMiddleLine() {
        for (int radius = 1; radius <= WellheadStructure.MAX_RADIUS; radius++) {
            List<int[]> ring = WellheadCage.ring(radius, REACH);
            assertFalse(ring.isEmpty());
            for (int[] place : ring) {
                assertEquals(0, place[1], "a place off the fissure's level cannot balance a ring");
                assertTrue(place[0] != 0 && place[2] != 0, "a place on a face's middle line, where shafts and pipes go");
                int out = Math.max(Math.abs(place[0]), Math.abs(place[2]));
                assertEquals(radius + WellheadCage.CLEARANCE, out);
                assertTrue(CradleRing.steadies(place[0], place[1], place[2], REACH), "a place the collar does not count");
            }
            int[] first = ring.get(0);
            assertEquals(Math.abs(first[0]), Math.abs(first[2]), "corners are not offered first");
        }
    }

    @Test
    void aShortReachPullsTheRingInButNeverIntoTheFrame() {
        assertEquals(4, WellheadCage.ringDistance(3, 4));
        assertEquals(0, WellheadCage.ringDistance(3, 3));
        assertTrue(WellheadCage.ring(3, 3).isEmpty());
    }

    // ------------------------------------------------------------------ suggestions

    @Test
    void anEmptyCageOfEachTierIsFilledExactlyAndBalanced() {
        int[][] tiers = {{1, 2}, {2, 4}, {3, 8}};
        for (int[] tier : tiers) {
            List<int[]> places = WellheadCage.suggest(tier[0], REACH, tier[1], List.of(), ANYWHERE);
            assertEquals(tier[1], places.size(), "tier of radius " + tier[0]);
            assertEquals(0.0D, WellheadCage.imbalanceWith(List.of(), places, REACH), 1.0e-9D,
                    "an empty cage of radius " + tier[0] + " is not suggested balanced");
            for (int i = 0; i < places.size(); i++) {
                for (int j = i + 1; j < places.size(); j++) {
                    assertFalse(same(places.get(i), places.get(j)), "one place offered twice");
                }
            }
        }
    }

    @Test
    void theRestOfACageIsPlacedToBalanceWhatIsAlreadyThere() {
        List<int[]> present = List.of(new int[]{4, 0, 4});
        List<int[]> places = WellheadCage.suggest(1, REACH, 2, present, ANYWHERE);
        assertEquals(1, places.size());
        assertTrue(same(new int[]{-4, 0, -4}, places.get(0)), "the second of a pair does not go opposite the first");

        List<int[]> lopsided = List.of(new int[]{4, 0, 4}, new int[]{4, 0, -4});
        List<int[]> more = WellheadCage.suggest(1, REACH, 4, lopsided, ANYWHERE);
        assertEquals(2, more.size());
        assertEquals(0.0D, WellheadCage.imbalanceWith(lopsided, more, REACH), 1.0e-9D);
    }

    @Test
    void aStabiliserStandingOffTheRingIsStillBalancedAgainst() {
        List<int[]> present = List.of(new int[]{2, 3, 1});
        List<int[]> places = WellheadCage.suggest(1, REACH, 2, present, ANYWHERE);
        double before = WellheadCage.imbalanceWith(present, List.of(), REACH);
        assertTrue(WellheadCage.imbalanceWith(present, places, REACH) < before);
    }

    @Test
    void aPlaceThatCannotTakeABlockIsNeverOffered() {
        WellheadCage.Sight walled = (dx, dy, dz) -> !(dx == -4 && dz == -4);
        List<int[]> places = WellheadCage.suggest(1, REACH, 2, List.of(new int[]{4, 0, 4}), walled);
        assertEquals(1, places.size());
        assertFalse(same(new int[]{-4, 0, -4}, places.get(0)));

        assertTrue(WellheadCage.suggest(1, REACH, 2, List.of(), (dx, dy, dz) -> false).isEmpty());
    }

    @Test
    void aFullCageAsksForNothingAndAnOddNeedIsMet() {
        List<int[]> full = new ArrayList<>(WellheadCage.suggest(2, REACH, 4, List.of(), ANYWHERE));
        assertTrue(WellheadCage.suggest(2, REACH, 4, full, ANYWHERE).isEmpty());
        assertTrue(WellheadCage.suggest(2, REACH, 0, List.of(), ANYWHERE).isEmpty());
        assertEquals(3, WellheadCage.suggest(2, REACH, 3, List.of(), ANYWHERE).size());
    }

    // ------------------------------------------------------------------ the pull

    @Test
    void thePullEndsJustOutsideTheFrame() {
        for (int radius = 1; radius <= WellheadStructure.MAX_RADIUS; radius++) {
            double[] from = WellheadCage.stabiliserEnd(new int[]{radius + 3, 0, -(radius + 3)});
            double[] to = WellheadCage.hold(from, radius);
            double most = Math.max(Math.abs(to[0]), Math.max(Math.abs(to[1]), Math.abs(to[2])));
            assertEquals(radius + 0.5D + WellheadCage.RIM, most, 1.0e-9D);
            assertTrue(WellheadCage.length(from, radius) > 1.0D);
            // On the way in, not off to one side.
            assertTrue(Math.signum(to[0]) == Math.signum(from[0]) && Math.signum(to[2]) == Math.signum(from[2]));
            double[] end = CradleRing.mote(from, to, 1.0D, 0.0D, 0.3D);
            assertEquals(to[0], end[0], 1.0e-9D);
            assertEquals(to[2], end[2], 1.0e-9D);
        }
    }

    // ------------------------------------------------------------------ the stabiliser's side

    @Test
    void aStabiliserInACageSaysItIsAtWork() {
        for (StabiliserStatus status : new StabiliserStatus[]{StabiliserStatus.WELL_ATTENDING, StabiliserStatus.WELL_STEADYING}) {
            assertTrue(status.isWorking(), status + " is not drawn as a machine at work");
            assertFalse(status.isFault(), status + " is drawn as a fault");
        }
        // Sent by ordinal: the cradle's two keep their places.
        assertEquals(6, StabiliserStatus.ATTENDING.ordinal());
        assertEquals(7, StabiliserStatus.STEADYING.ordinal());
    }

    @Test
    void aStabiliserLooksForAWellByTheRuleTheCollarCountsBy() throws IOException {
        String stabiliser = read("stabiliser/SpatialStabiliserBlockEntity.java");
        String look = method(stabiliser, "private StabiliserStatus atACradle(");
        assertTrue(look.contains("RiftCollarBlockEntity.steadiedFrom(level, worldPosition)"),
                "a stabiliser never asks whether a wellhead counts it");

        String collar = read("wellhead/RiftCollarBlockEntity.java");
        String steadied = method(collar, "public static RiftCollarBlockEntity steadiedFrom(");
        assertTrue(steadied.contains("CradleRing.steadies("), "linked by a rule the collar does not count by");
        assertTrue(steadied.contains("AWConfig.WELLHEAD_STABILISER_REACH.get()"), "linked by a reach the collar does not use");
        assertTrue(steadied.contains("collar.centre()"), "measured from the collar, not the fissure the collar counts from");
        assertTrue(steadied.contains(".getChunkNow(") && !steadied.contains("getBlockState("),
                "looking for a wellhead may load a chunk, or reads the whole cube for it");

        String work = method(collar, "private void work(");
        assertTrue(work.contains("CradleRing.stabilisers(reach"), "the collar no longer counts its cage by the ring's walk");
        assertTrue(work.contains("sendData()"), "a cage that changes on an idle well is never sent");
    }

    private static boolean same(int[] a, int[] b) {
        return a[0] == b[0] && a[1] == b[1] && a[2] == b[2];
    }

    private static String read(String file) throws IOException {
        return Files.readString(Path.of("src/main/java/uk/co/iceconchy/aerowarptics").resolve(file)).replace("\r\n", "\n");
    }

    private static String method(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue(start >= 0, "no " + signature);
        return source.substring(start, source.indexOf("\n    }", start));
    }
}
