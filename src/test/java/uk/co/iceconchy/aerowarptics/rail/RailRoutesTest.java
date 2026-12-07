package uk.co.iceconchy.aerowarptics.rail;

import org.junit.jupiter.api.Test;
import uk.co.iceconchy.aerowarptics.rail.RailRoutes.Head;
import uk.co.iceconchy.aerowarptics.rail.RailRoutes.Hop;
import uk.co.iceconchy.aerowarptics.rail.RailRoutes.Join;
import uk.co.iceconchy.aerowarptics.rail.RailRoutes.Journey;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The route planner: sides cut only at the corridor, the shortest chain of links, links already standing
 * preferred, locked railheads left alone, and a link kept while some train's journey needs it.
 */
class RailRoutesTest {

    private static final RailRoutes.MayLink ANY = (from, to) -> true;

    private static final UUID GATE_A = UUID.randomUUID();
    private static final UUID GATE_B = UUID.randomUUID();
    private static final UUID GATE_C = UUID.randomUUID();
    private static final UUID GATE_D = UUID.randomUUID();

    private static Head head(UUID gate, int side) {
        return new Head(UUID.randomUUID(), gate, side, null, false);
    }

    private static Head linked(Head head, Head partner) {
        return new Head(head.id(), head.gate(), head.side(), partner.id(), head.locked());
    }

    private static Head locked(Head head) {
        return new Head(head.id(), head.gate(), head.side(), head.partner(), true);
    }

    // ------------------------------------------------------------------ sides

    /** A world node and a corridor node: the edge between them is the only kind cut. */
    private record N(String name, boolean corridor) {
    }

    @Test
    void sidesAreCutAtTheCorridorAndNowhereElse() {
        N a1 = new N("a1", false);
        N a2 = new N("a2", false);
        N nether = new N("nether", false); // through a player's own Nether portal: not cut
        N c1 = new N("c1", true);
        N c2 = new N("c2", true);
        N b1 = new N("b1", false);
        Map<N, List<N>> edges = Map.of(
                a1, List.of(a2), a2, List.of(a1, nether, c1), nether, List.of(a2),
                c1, List.of(a2, c2), c2, List.of(c1, b1), b1, List.of(c2));
        Map<N, Integer> side = RailRoutes.sides(List.of(a1, a2, nether, c1, c2, b1), edges::get,
                (one, other) -> one.corridor() != other.corridor());
        assertEquals(side.get(a1), side.get(nether));
        assertEquals(side.get(c1), side.get(c2));
        assertNotEquals(side.get(a1), side.get(c1));
        assertNotEquals(side.get(a1), side.get(b1));
        assertEquals(3, Set.copyOf(side.values()).size());
    }

    // --------------------------------------------------------------- planning

    @Test
    void aTrainAlreadyThereNeedsNothing() {
        assertEquals(Optional.of(List.of()), RailRoutes.plan(0, Set.of(0), List.of(), ANY));
    }

    @Test
    void oneGateAwayIsOneNewLink() {
        Head a = head(GATE_A, 0);
        Head b = head(GATE_B, 1);
        List<Hop> hops = RailRoutes.plan(0, Set.of(1), List.of(a, b), ANY).orElseThrow();
        assertEquals(List.of(new Hop(a.id(), b.id(), false)), hops);
    }

    @Test
    void aLinkAlreadyStandingIsUsedAsItIs() {
        Head a = head(GATE_A, 0);
        Head b = head(GATE_B, 1);
        a = linked(a, b);
        b = linked(b, a);
        List<Hop> hops = RailRoutes.plan(0, Set.of(1), List.of(a, b), ANY).orElseThrow();
        assertEquals(List.of(new Hop(a.id(), b.id(), true)), hops);
    }

    /** A over to B, and on through another gate on B's side to C: two links, made together. */
    @Test
    void twoGatesAwayIsTwoLinksInOrder() {
        Head a = head(GATE_A, 0);
        Head b = head(GATE_B, 1);
        Head d = head(GATE_D, 1);
        Head c = head(GATE_C, 2);
        // Only the links that make sense geographically are allowed, so the route must go A-B then D-C.
        RailRoutes.MayLink only = (from, to) -> from.id().equals(a.id()) && to.id().equals(b.id())
                || from.id().equals(d.id()) && to.id().equals(c.id());
        List<Hop> hops = RailRoutes.plan(0, Set.of(2), List.of(a, b, d, c), only).orElseThrow();
        assertEquals(List.of(new Hop(a.id(), b.id(), false), new Hop(d.id(), c.id(), false)), hops);
    }

    /** The railhead a train came in by is not the one it leaves by: it serves the link the train arrived on. */
    @Test
    void theRailheadEnteredByIsNotLeftBy() {
        Head a = head(GATE_A, 0);
        Head b = head(GATE_B, 1);
        Head c = head(GATE_C, 2);
        RailRoutes.MayLink notAtoC = (from, to) -> !(from.side() == 0 && to.side() == 2);
        List<Hop> hops = RailRoutes.plan(0, Set.of(2), List.of(a, b, c), notAtoC).orElse(List.of());
        // B's only railhead is the one the train entered by, so it cannot also be the way on to C.
        assertTrue(hops.isEmpty());
        assertFalse(RailRoutes.plan(0, Set.of(2), List.of(a, b, c), notAtoC).isPresent());
    }

    @Test
    void aLockedRailheadIsNeverRelinked() {
        Head a = locked(head(GATE_A, 0));
        Head b = head(GATE_B, 1);
        assertFalse(RailRoutes.plan(0, Set.of(1), List.of(a, b), ANY).isPresent());
        Head a2 = head(GATE_A, 0);
        Head b2 = locked(head(GATE_B, 1));
        assertFalse(RailRoutes.plan(0, Set.of(1), List.of(a2, b2), ANY).isPresent());
    }

    /** A locked link may still be ridden: locking stops it being changed, not used. */
    @Test
    void aLockedLinkCanStillBeUsed() {
        Head a = head(GATE_A, 0);
        Head b = head(GATE_B, 1);
        a = locked(linked(a, b));
        b = locked(linked(b, a));
        assertEquals(List.of(new Hop(a.id(), b.id(), true)),
                RailRoutes.plan(0, Set.of(1), List.of(a, b), ANY).orElseThrow());
    }

    @Test
    void aGateNeverLinksToItself() {
        Head a1 = head(GATE_A, 0);
        Head a2 = head(GATE_A, 1);
        assertFalse(RailRoutes.plan(0, Set.of(1), List.of(a1, a2), ANY).isPresent());
    }

    @Test
    void aLinkTheTrainMayNotUseIsNotPlanned() {
        Head a = head(GATE_A, 0);
        Head b = head(GATE_B, 1);
        assertFalse(RailRoutes.plan(0, Set.of(1), List.of(a, b), (from, to) -> false).isPresent());
    }

    /** With a standing link and a new one both reaching the target, the standing one wins: nothing need change. */
    @Test
    void aStandingLinkBeatsANewOne() {
        Head a1 = head(GATE_A, 0);
        Head a2 = head(GATE_C, 0);
        Head b1 = head(GATE_B, 1);
        Head b2 = head(GATE_D, 1);
        a2 = linked(a2, b2);
        b2 = linked(b2, a2);
        List<Hop> hops = RailRoutes.plan(0, Set.of(1), List.of(a1, a2, b1, b2), ANY).orElseThrow();
        assertEquals(1, hops.size());
        assertTrue(hops.get(0).existing());
    }

    /**
     * Found in game: a railhead that could link to another gate's railhead first in the list took that detour - two
     * links - when a direct link to the station's own side was there. Every link a railhead could make is a branch.
     */
    @Test
    void theDirectLinkBeatsADetourListedFirst() {
        Head a = head(GATE_A, 0);
        Head detour = head(GATE_B, 1);
        Head onward = head(GATE_D, 1);
        Head target = head(GATE_C, 2);
        List<Hop> hops = RailRoutes.plan(0, Set.of(2), List.of(a, detour, onward, target), ANY).orElseThrow();
        assertEquals(List.of(new Hop(a.id(), target.id(), false)), hops);
    }

    /** A standing link the train may not use is not planned over: its gate would refuse to dial. */
    @Test
    void aStandingLinkTheTrainMayNotUseIsNoRoute() {
        Head a = head(GATE_A, 0);
        Head b = head(GATE_B, 1);
        a = linked(a, b);
        b = linked(b, a);
        assertFalse(RailRoutes.plan(0, Set.of(1), List.of(a, b), (from, to) -> false).isPresent());
    }

    // ----------------------------------------------------------------- locks

    @Test
    void aLinkIsNeededWhileATrainsJourneyCrossesIt() {
        Join ab = new Join(0, 1);
        assertTrue(RailRoutes.needed(List.of(ab), ab, List.of(new Journey(0, 1))));
        assertTrue(RailRoutes.needed(List.of(ab), ab, List.of(new Journey(1, 0))));
        assertFalse(RailRoutes.needed(List.of(ab), ab, List.of(new Journey(0, 0))));
        assertFalse(RailRoutes.needed(List.of(ab), ab, List.of()));
    }

    /** Two hops: the far link is needed by a train two sides away, and a link on another line is not. */
    @Test
    void aLinkIsNeededByATrainTwoHopsAway() {
        Join ab = new Join(0, 1);
        Join bc = new Join(1, 2);
        Join de = new Join(3, 4);
        List<Join> joins = List.of(ab, bc, de);
        List<Journey> journeys = List.of(new Journey(0, 2));
        assertTrue(RailRoutes.needed(joins, bc, journeys));
        assertTrue(RailRoutes.needed(joins, ab, journeys));
        assertFalse(RailRoutes.needed(joins, de, journeys));
    }

    /** A journey with another way round does not hold either way. */
    @Test
    void aLinkWithAnotherWayRoundIsNotNeeded() {
        Join ab = new Join(0, 1);
        Join ac = new Join(0, 2);
        Join cb = new Join(2, 1);
        assertFalse(RailRoutes.needed(List.of(ab, ac, cb), ab, List.of(new Journey(0, 1))));
    }
}
