package uk.co.iceconchy.aerowarptics.airship;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Puts together who is aboard each sub-level of a vessel.
 *
 * <p>Each sub-level's own search is over its own box, and two sections of one vessel touch: somebody
 * standing where they meet, or sitting in a seat on one while Sable tracks them on the other, can turn up
 * in both. A warp that counted them twice would book them twice and put them back twice. Kept apart from
 * {@link Airship} so the rule can be tested without a world.
 */
public final class Aboard {

    private Aboard() {
    }

    /**
     * Every entry of every list, in order of first appearance, each once.
     *
     * <p>By identity: the server holds one object per entity, and nothing promises a useful
     * {@code equals} on what is passed in.
     */
    public static <T> List<T> once(List<? extends List<? extends T>> each) {
        Set<T> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<T> all = new ArrayList<>();
        for (List<? extends T> list : each) {
            for (T entry : list) {
                if (seen.add(entry)) {
                    all.add(entry);
                }
            }
        }
        return all;
    }
}
