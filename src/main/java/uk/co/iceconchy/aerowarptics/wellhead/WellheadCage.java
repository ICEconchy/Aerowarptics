package uk.co.iceconchy.aerowarptics.wellhead;

import uk.co.iceconchy.aerowarptics.collapse.CradleRing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The cage round a Rift Wellhead seen from outside it: where a player should set Spatial Stabilisers down, and the
 * pull that shows the ones it counts.
 *
 * <p>The collar counts every switched-on stabiliser in a cube of {@code wellheadStabiliserReach} round the fissure
 * ({@link CradleRing#steadies}), up to its tier's need, and docks what they give by how far their mean stands off
 * the fissure ({@code CollapseInstability.imbalance}). Nothing in the world says either. So a player holding a
 * stabiliser is shown {@link #suggest places} that fill the cage <em>and</em> balance it - around whatever already
 * stands there - and every counted one draws motes into the frame while the well turns.
 *
 * <h2>Where the places are</h2>
 * On the fissure's own level, because that is the only height a ring can stand at and be balanced: a ring on the
 * ground under a tier III frame stands three blocks low, and that alone takes more than a quarter off the cage.
 * {@link #CLEARANCE} blocks beyond the frame's faces, on the square ring at that distance, and never on the line
 * through the middle of a face - that is where the collar's shaft, the taps' pipes and the hatch's feed go.
 * Corners first, so an empty cage of two, four or eight comes out as the same tidy pattern every time.
 *
 * <p>Everything is an offset from the fissure, {x, y, z} in blocks. Free of Minecraft, for {@code WellheadCageTest}.
 */
public final class WellheadCage {

    /** Blocks between the frame's face and the ring the places stand on: room to walk and to run a shaft. */
    public static final int CLEARANCE = 3;

    /** Where a stabiliser's pull begins, above the middle of its block: the top of its cap. */
    public static final double STABILISER_TOP = 0.5D;
    /** How far out from the frame's faces the pull ends, so a mote is taken just short of the glass. */
    public static final double RIM = 0.08D;

    /** Whether a cell, as an offset from the fissure, could take a stabiliser - asked of whoever is looking. */
    @FunctionalInterface
    public interface Sight {
        boolean sees(int dx, int dy, int dz);
    }

    private WellheadCage() {
    }

    // ------------------------------------------------------------------ the places

    /** How far out the ring of places stands: beyond the frame, within reach, or nowhere if the reach is too short. */
    public static int ringDistance(int radius, int reach) {
        int distance = Math.min(radius + CLEARANCE, reach);
        return distance > radius ? distance : 0;
    }

    /**
     * Every place on the ring, the order a player would fill it in: corners first, then nearest a corner, and
     * never on a face's middle line.
     */
    public static List<int[]> ring(int radius, int reach) {
        int d = ringDistance(radius, reach);
        List<int[]> ring = new ArrayList<>();
        if (d <= 0) {
            return ring;
        }
        for (int dx = -d; dx <= d; dx++) {
            for (int dz = -d; dz <= d; dz++) {
                if (dx != 0 && dz != 0 && Math.max(Math.abs(dx), Math.abs(dz)) == d) {
                    ring.add(new int[]{dx, 0, dz});
                }
            }
        }
        ring.sort(Comparator.<int[]>comparingInt(offset -> -Math.min(Math.abs(offset[0]), Math.abs(offset[2])))
                .thenComparingInt(offset -> offset[0])
                .thenComparingInt(offset -> offset[2]));
        return ring;
    }

    /**
     * Where the stabilisers still wanted should go: as many as the cage is short of its need, each taken so the
     * cage ends as near balanced as the ring allows - looking a place ahead, so a pair goes down opposite each
     * other rather than the first wherever it pleases. A cage already full asks for nothing, however it stands.
     *
     * @param present the switched-on stabilisers the collar already counts
     * @param free    whether a place could take a stabiliser - not inside a wall, not where one already stands
     */
    public static List<int[]> suggest(int radius, int reach, int needed, List<int[]> present, Sight free) {
        int wanted = needed - present.size();
        List<int[]> chosen = new ArrayList<>();
        if (wanted <= 0) {
            return chosen;
        }
        List<int[]> open = new ArrayList<>();
        for (int[] place : ring(radius, reach)) {
            if (!CradleRing.holds(present, place) && free.sees(place[0], place[1], place[2])) {
                open.add(place);
            }
        }
        long[] sum = new long[3];
        for (int[] offset : present) {
            add(sum, offset, 1);
        }
        boolean[] taken = new boolean[open.size()];
        for (int pick = 0; pick < wanted; pick++) {
            boolean pair = wanted - pick >= 2;
            int best = -1;
            long bestScore = Long.MAX_VALUE;
            for (int i = 0; i < open.size(); i++) {
                if (taken[i]) {
                    continue;
                }
                add(sum, open.get(i), 1);
                long score = pair ? bestPartner(sum, open, taken, i) : length2(sum);
                add(sum, open.get(i), -1);
                if (score < bestScore) {
                    bestScore = score;
                    best = i;
                }
            }
            if (best < 0) {
                break;
            }
            taken[best] = true;
            chosen.add(open.get(best));
            add(sum, open.get(best), 1);
        }
        return chosen;
    }

    /** How lopsided a cage would be with what is there and what is asked for together. */
    public static double imbalanceWith(List<int[]> present, List<int[]> suggested, int reach) {
        List<double[]> all = new ArrayList<>();
        for (int[] offset : present) {
            all.add(new double[]{offset[0], offset[1], offset[2]});
        }
        for (int[] offset : suggested) {
            all.add(new double[]{offset[0], offset[1], offset[2]});
        }
        return uk.co.iceconchy.aerowarptics.collapse.CollapseInstability.imbalance(all, reach);
    }

    private static long bestPartner(long[] sum, List<int[]> open, boolean[] taken, int self) {
        long best = Long.MAX_VALUE;
        for (int j = 0; j < open.size(); j++) {
            if (j == self || taken[j]) {
                continue;
            }
            add(sum, open.get(j), 1);
            best = Math.min(best, length2(sum));
            add(sum, open.get(j), -1);
        }
        // No partner left: the place is judged on its own.
        return best == Long.MAX_VALUE ? length2(sum) : best;
    }

    private static void add(long[] sum, int[] offset, int sign) {
        sum[0] += (long) sign * offset[0];
        sum[1] += (long) sign * offset[1];
        sum[2] += (long) sign * offset[2];
    }

    private static long length2(long[] sum) {
        return sum[0] * sum[0] + sum[1] * sum[1] + sum[2] * sum[2];
    }

    // ------------------------------------------------------------------ the pull

    /** Where a stabiliser's pull begins, from the middle of the fissure's block. */
    public static double[] stabiliserEnd(int[] offset) {
        return new double[]{offset[0], offset[1] + STABILISER_TOP, offset[2]};
    }

    /**
     * Where the line from a point to the fissure meets the frame: on its outside, so a mote is taken by the glass
     * rather than drawn through casing to the tear.
     */
    public static double[] hold(double[] from, int radius) {
        double half = radius + 0.5D + RIM;
        double most = Math.max(Math.abs(from[0]), Math.max(Math.abs(from[1]), Math.abs(from[2])));
        if (most <= half) {
            return from.clone();
        }
        double scale = half / most;
        return new double[]{from[0] * scale, from[1] * scale, from[2] * scale};
    }

    /** How long the line from a point to the frame is, straight, in blocks. */
    public static double length(double[] from, int radius) {
        double[] to = hold(from, radius);
        double x = to[0] - from[0];
        double y = to[1] - from[1];
        double z = to[2] - from[2];
        return Math.sqrt(x * x + y * y + z * z);
    }
}
