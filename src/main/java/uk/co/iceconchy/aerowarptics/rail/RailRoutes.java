package uk.co.iceconchy.aerowarptics.rail;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * Works out which gates a train's schedule has to go through, and whether a link between two railheads is still
 * wanted. Pure: everything here takes plain values, so it is tested without Create - {@link RailRouting} reads them
 * off Create's graphs and acts on the answers.
 *
 * <h2>Sides</h2>
 * Create's graph of a railway joined through a gate is one graph, but for planning it is cut into <em>sides</em>:
 * stretches of track connected without crossing into the Rift Corridor. A railhead stands on a side; a link between
 * two railheads joins their sides through a corridor. Only edges into the corridor are cut, so a player's own Nether
 * portal line stays one side.
 *
 * <h2>Planning</h2>
 * A breadth-first search over sides, from the train's to any side with a station the schedule names. One step is a
 * link: one that is already there costs nothing to use, and a new one may be made between any two railheads of
 * different gates that the train may use, as long as neither is locked by another train's journey. The answer is
 * the chain of links, all of which are then made together.
 */
public final class RailRoutes {

    private RailRoutes() {
    }

    // ------------------------------------------------------------------ sides

    /**
     * Numbers the sides of a set of graph nodes.
     *
     * @param nodes      every node
     * @param neighbours the nodes each one has an edge to
     * @param cut        whether an edge does not count, which for a railway is one into or out of the corridor
     * @return each node's side, numbered from nought in the order the nodes are given
     */
    public static <N> Map<N, Integer> sides(Collection<N> nodes, Function<N, Collection<N>> neighbours,
                                            BiPredicate<N, N> cut) {
        Map<N, Integer> side = new LinkedHashMap<>();
        int next = 0;
        Deque<N> frontier = new ArrayDeque<>();
        for (N start : nodes) {
            if (side.containsKey(start)) {
                continue;
            }
            int id = next++;
            side.put(start, id);
            frontier.add(start);
            while (!frontier.isEmpty()) {
                N at = frontier.poll();
                Collection<N> around = neighbours.apply(at);
                if (around == null) {
                    continue;
                }
                for (N other : around) {
                    if (other == null || side.containsKey(other) || cut.test(at, other)) {
                        continue;
                    }
                    side.put(other, id);
                    frontier.add(other);
                }
            }
        }
        return side;
    }

    // --------------------------------------------------------------- planning

    /**
     * A railhead as the planner sees it.
     *
     * @param id      the railhead
     * @param gate    the gate it runs into
     * @param side    the side its track stands on
     * @param partner the railhead it is linked to, either way round, or {@code null}
     * @param locked  whether its link is wanted by another train and so must not be changed
     */
    public record Head(UUID id, UUID gate, int side, @Nullable UUID partner, boolean locked) {
    }

    /**
     * One link of a route: {@code from}'s corridor, coming out at {@code to}.
     *
     * @param existing whether the link is already there, and so nothing need be done for it
     */
    public record Hop(UUID from, UUID to, boolean existing) {
    }

    /** Whether a train may be sent through a new link between two railheads. */
    @FunctionalInterface
    public interface MayLink {
        boolean test(Head from, Head to);
    }

    /**
     * The chain of links that takes a train from its side to a side with one of its stations.
     *
     * @param from    the train's side
     * @param targets the sides a station the schedule names stands on
     * @param heads   every railhead
     * @param mayLink whether the train may use a new link between two railheads
     * @return the links in order, or empty if there is no way; an empty list when the train is already on a
     *         target side, which needs nothing
     */
    public static Optional<List<Hop>> plan(int from, Set<Integer> targets, Collection<Head> heads, MayLink mayLink) {
        if (targets.contains(from)) {
            return Optional.of(List.of());
        }
        Map<UUID, Head> byId = new HashMap<>();
        Map<Integer, List<Head>> onSide = new HashMap<>();
        for (Head head : heads) {
            byId.put(head.id(), head);
            onSide.computeIfAbsent(head.side(), key -> new ArrayList<>()).add(head);
        }
        Map<Integer, Reached> reached = new HashMap<>();
        reached.put(from, new Reached(null, null, null));
        Deque<Integer> frontier = new ArrayDeque<>();
        frontier.add(from);
        while (!frontier.isEmpty()) {
            int side = frontier.poll();
            UUID enteredBy = reached.get(side).enteredBy();
            List<Head> here = onSide.getOrDefault(side, List.of());
            // Links already standing first, so a route that needs nothing changed wins a tie.
            for (Head head : here) {
                if (head.id().equals(enteredBy) || head.partner() == null) {
                    continue;
                }
                Head partner = byId.get(head.partner());
                if (partner == null || reached.containsKey(partner.side()) || !mayLink.test(head, partner)) {
                    // A standing link the train may not use - made before the dimension rule was switched off, or
                    // into a gate since closed to it - is no route either: the gate would refuse to dial.
                    continue;
                }
                reached.put(partner.side(), new Reached(side, new Hop(head.id(), partner.id(), true), partner.id()));
                if (targets.contains(partner.side())) {
                    return Optional.of(path(reached, partner.side()));
                }
                frontier.add(partner.side());
            }
            for (Head head : here) {
                if (head.id().equals(enteredBy) || head.locked()) {
                    continue;
                }
                for (Head other : heads) {
                    if (other.side() == side || other.locked() || other.gate().equals(head.gate())
                            || other.id().equals(head.partner())
                            || reached.containsKey(other.side()) || !mayLink.test(head, other)) {
                        continue;
                    }
                    reached.put(other.side(), new Reached(side, new Hop(head.id(), other.id(), false), other.id()));
                    if (targets.contains(other.side())) {
                        return Optional.of(path(reached, other.side()));
                    }
                    // No break: every railhead it could link to is a branch of the search. A route uses this railhead
                    // once whichever branch wins, and stopping at the first would miss a nearer side behind the
                    // second (found in game 2026-11-20: a two-gate detour taken past a direct link).
                    frontier.add(other.side());
                }
            }
        }
        return Optional.empty();
    }

    /** How the search reached a side: from which side, by which link, entering by which railhead. */
    private record Reached(@Nullable Integer previous, @Nullable Hop hop, @Nullable UUID enteredBy) {
    }

    private static List<Hop> path(Map<Integer, Reached> reached, int end) {
        List<Hop> hops = new ArrayList<>();
        Reached step = reached.get(end);
        while (step != null && step.hop() != null) {
            hops.add(step.hop());
            step = step.previous() == null ? null : reached.get(step.previous());
        }
        Collections.reverse(hops);
        return hops;
    }

    // ----------------------------------------------------------------- locks

    /** Two sides joined by a standing link. */
    public record Join(int one, int other) {
    }

    /** A train's journey as far as sides go: where it is and where its destination is. */
    public record Journey(int from, int to) {
    }

    /**
     * Whether taking a link away would cut some train off from its destination - and so whether the link is
     * wanted, though no train has asked for it. A train can plan its route over a link that was already standing,
     * and then nobody has said it needs it.
     *
     * @param joins    every standing link
     * @param link     the one that would go
     * @param journeys every train with a destination
     */
    public static boolean needed(Collection<Join> joins, Join link, Collection<Journey> journeys) {
        for (Journey journey : journeys) {
            if (journey.from() == journey.to()) {
                continue;
            }
            if (connected(joins, null, journey) && !connected(joins, link, journey)) {
                return true;
            }
        }
        return false;
    }

    private static boolean connected(Collection<Join> joins, @Nullable Join without, Journey journey) {
        Map<Integer, List<Integer>> around = new HashMap<>();
        boolean skipped = false;
        for (Join join : joins) {
            if (!skipped && join.equals(without)) {
                skipped = true;
                continue;
            }
            around.computeIfAbsent(join.one(), key -> new ArrayList<>()).add(join.other());
            around.computeIfAbsent(join.other(), key -> new ArrayList<>()).add(join.one());
        }
        Set<Integer> seen = new HashSet<>();
        Deque<Integer> frontier = new ArrayDeque<>();
        frontier.add(journey.from());
        seen.add(journey.from());
        while (!frontier.isEmpty()) {
            int side = frontier.poll();
            if (side == journey.to()) {
                return true;
            }
            for (int next : around.getOrDefault(side, List.of())) {
                if (seen.add(next)) {
                    frontier.add(next);
                }
            }
        }
        return false;
    }
}
