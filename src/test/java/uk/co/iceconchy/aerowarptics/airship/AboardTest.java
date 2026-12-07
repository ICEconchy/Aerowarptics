package uk.co.iceconchy.aerowarptics.airship;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Who is aboard a vessel of several sub-levels: everybody found on any of them, each once.
 */
class AboardTest {

    /** Stands in for an entity: compared by identity, like the server's own. */
    private static final class Body {
        private final String name;

        private Body(String name) {
            this.name = name;
        }

        @Override
        public boolean equals(Object other) {
            return true; // deliberately useless, as nothing promises a good one
        }

        @Override
        public int hashCode() {
            return 0;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    @Test
    void somebodyOnABondedSectionIsCrewToo() {
        Body pilot = new Body("pilot");
        Body deckhand = new Body("deckhand");
        List<Body> all = Aboard.once(List.of(List.of(pilot), List.of(deckhand)));
        assertEquals(2, all.size());
        assertSame(pilot, all.get(0));
        assertSame(deckhand, all.get(1));
    }

    @Test
    void somebodyFoundOnTwoSectionsIsCountedOnce() {
        Body astride = new Body("astride");
        Body other = new Body("other");
        List<Body> all = Aboard.once(List.of(List.of(astride), List.of(other, astride)));
        assertEquals(2, all.size());
        assertSame(astride, all.get(0));
        assertSame(other, all.get(1));
    }

    @Test
    void distinctPeopleAreNeverMergedByEquals() {
        // Two different entities that claim to be equal are still two people.
        List<Body> all = Aboard.once(List.of(List.of(new Body("a"), new Body("b"))));
        assertEquals(2, all.size());
    }

    @Test
    void anEmptyVesselHasNobodyAboard() {
        assertTrue(Aboard.once(List.<List<Body>>of(List.of(), List.of())).isEmpty());
    }
}
