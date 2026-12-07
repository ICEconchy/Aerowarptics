package uk.co.iceconchy.aerowarptics.rail;

import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.station.GlobalStation;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import uk.co.iceconchy.aerowarptics.AWConfig;
import uk.co.iceconchy.aerowarptics.gate.RiftGate;
import uk.co.iceconchy.aerowarptics.gate.RiftGateBlockEntity;
import uk.co.iceconchy.aerowarptics.gate.RiftGateRegistry;
import uk.co.iceconchy.aerowarptics.trace.Trace;
import uk.co.iceconchy.aerowarptics.util.AWLang;
import uk.co.iceconchy.aerowarptics.warpnet.NetworkAccess;
import uk.co.iceconchy.aerowarptics.warpnet.WarpNetworkRegistry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.PatternSyntaxException;

/**
 * Routes trains' schedules through Rift Gates: reads Create's graphs into the plain values {@link RailRoutes} plans
 * over, and makes the links it asks for.
 *
 * <h2>When</h2>
 * Only when Create's "travel to station" step finds no station of that name on the train's own graph - the moment it
 * would say "No station on graph matches" and wait a little before trying again. If a chain of links would put such
 * a station on the train's graph, they are made, and Create's own retry then finds the station and paths to it
 * itself. Nothing here steers a train: once the graphs are joined, the route is Create's.
 *
 * <h2>Locks</h2>
 * A link is never changed under a train that needs it: one in its corridor or let into it, one waiting at its pane,
 * one whose route this asked for in the last minute and has not set off on, or one already heading for a station on
 * the far side of it - a train that planned its route over a link that was already standing has never asked for it,
 * and only its destination says it needs it.
 */
public final class RailRouting {

    /** How long a link asked for on a train's behalf is kept for it before it sets off. */
    private static final int TICKET_TICKS = 1_200;

    /** How long after a train's owner was told it is being routed before they are told again. */
    private static final int TELL_AGAIN_TICKS = 600;

    /** How near a node a railhead's track or a station counts as standing on it, squared. */
    private static final double ON_NODE_SQR = 2.25D;

    /** The railheads a train's route was asked for on, and when. Server thread only. */
    private record Ticket(Set<UUID> railheads, long at, String regex, List<RailRoutes.Hop> hops) {
    }

    /**
     * Links found no good for a train's destination: linked for it, and then Create still found no path - the
     * station faces the other way from where the link comes out, say. Keyed by train; forgotten with a new
     * destination or after a while.
     */
    private record Rejected(String regex, Set<String> pairs, long at) {
    }

    private static final Map<UUID, Rejected> REJECTED = new HashMap<>();

    /** How long a link found no good for a train's destination stays ruled out for it. */
    private static final int REJECTED_TICKS = 2_400;

    private static String pair(UUID one, UUID other) {
        return one.compareTo(other) < 0 ? one + "|" + other : other + "|" + one;
    }

    private static boolean rejected(UUID train, String regex, UUID one, UUID other, long now) {
        Rejected gone = REJECTED.get(train);
        return gone != null && gone.regex().equals(regex) && now - gone.at() <= REJECTED_TICKS
                && gone.pairs().contains(pair(one, other));
    }

    /**
     * Create found the station on the train's graph and still no path to it, just after links were made for it:
     * those links come out facing the wrong way for the station, or onto a part of the railway that does not reach
     * it. They are ruled out for this destination and the route is planned again; when nothing is left, Create's own
     * message stands. Called through {@link RailGates#retryThroughGates}.
     *
     * @return whether another route was asked for
     */
    static boolean retry(MinecraftServer server, Train train, String regex) {
        long now = server.overworld().getGameTime();
        Ticket ticket = TICKETS.get(train.id);
        boolean fresh = ticket != null && regex.equals(ticket.regex()) && now - ticket.at() <= TICKET_TICKS
                && !ticket.hops().isEmpty();
        Rejected before = REJECTED.get(train.id);
        boolean ruledOut = before != null && before.regex().equals(regex) && now - before.at() <= REJECTED_TICKS;
        Set<String> standing = fresh || ruledOut ? Set.of() : standingLinksOnTrainsSide(server, train, now);
        if (!fresh && !ruledOut && standing.isEmpty()) {
            return false; // no link of ours on its railway: Create's own message stands
        }
        Set<String> pairs = new HashSet<>(standing);
        if (!standing.isEmpty()) {
            // No record of asking - a link from before a restart, or one Set Route made - and still no path: the
            // links standing on its railway come out the wrong way for the station, so none of them is the way.
            Trace.log(Trace.RAIL, "train {} finds no path for '{}' over the links already standing on its railway;"
                    + " ruling them out and trying others", train.name.getString(), regex);
        }
        if (ruledOut) {
            pairs.addAll(before.pairs());
        }
        if (fresh) {
            for (RailRoutes.Hop hop : ticket.hops()) {
                pairs.add(pair(hop.from(), hop.to()));
            }
            TICKETS.remove(train.id);
            Trace.log(Trace.RAIL, "train {} found no path for '{}' after its links were made; ruling out {} and"
                    + " trying again", train.name.getString(), regex, ticket.hops());
        }
        // Kept, not renewed, when nothing new was ruled out: a link given up on is tried again in a while.
        REJECTED.put(train.id, new Rejected(regex, pairs, fresh || !ruledOut ? now : before.at()));
        // A link already ruled out may still be standing, keeping the station on the graph and Create saying "no
        // path"; planning again without it is the only way another gate gets a chance.
        return request(server, train, regex);
    }

    private static final Map<UUID, Ticket> TICKETS = new HashMap<>();
    /** Links asked for during Create's train tick, made at the end of the server tick. */
    private static final List<RailRoutes.Hop> PENDING = new ArrayList<>();
    private static Sides cachedSides;
    private static long cachedAt = Long.MIN_VALUE;
    private static final Map<UUID, Long> TOLD = new HashMap<>();

    private RailRouting() {
    }

    // ------------------------------------------------------------- the hook

    /**
     * Asks for the links that would put a station matching {@code regex} on a train's graph. Called from Create's
     * "travel to station" step, through {@link RailGates#routeThroughGates}, when it found none.
     *
     * @return whether links were asked for - Create's "no station" message is then not given, because its retry is
     *         about to find one
     */
    static boolean request(MinecraftServer server, Train train, String regex) {
        if (!AWConfig.RAIL_GATES.get() || train == null || train.carriages.isEmpty()) {
            return false;
        }
        long now = server.overworld().getGameTime();
        Sides sides = sides(now);
        Integer from = sides.ofTrain(train);
        if (from == null) {
            return false;
        }
        Set<Integer> targets;
        try {
            targets = sides.ofStationsMatching(regex);
        } catch (PatternSyntaxException e) {
            return false;
        }
        if (targets.isEmpty()) {
            return false; // no such station anywhere: Create's own message is the right one
        }
        RailLaneRegistry lanes = RailLaneRegistry.get(server);
        List<RailRoutes.Head> heads = heads(server, sides, lanes, train.id, now);
        RailRoutes.MayLink may = (one, other) -> mayLink(server, train.owner, one.gate(), other.gate())
                && !rejected(train.id, regex, one.id(), other.id(), now);
        Optional<List<RailRoutes.Hop>> plan = RailRoutes.plan(from, targets, heads, may);
        if (plan.isPresent() && plan.get().isEmpty()) {
            return false;
        }
        if (plan.isEmpty()) {
            // No way while other trains hold the links it would need - but there is one once they let go. Said so,
            // rather than leaving Create to say there is no such station, which reads like a misspelt name.
            List<RailRoutes.Head> free = new ArrayList<>();
            for (RailRoutes.Head head : heads) {
                free.add(new RailRoutes.Head(head.id(), head.gate(), head.side(), head.partner(), false));
            }
            Optional<List<RailRoutes.Hop>> later = RailRoutes.plan(from, targets, free, may);
            if (later.isEmpty() || later.get().isEmpty()) {
                return false;
            }
            tellWaiting(server, train, busyGate(server, lanes, heads, later.get()), now);
            return true;
        }
        Set<UUID> ticket = new LinkedHashSet<>();
        List<String> through = new ArrayList<>();
        RiftGateRegistry gates = RiftGateRegistry.get(server);
        for (RailRoutes.Hop hop : plan.get()) {
            ticket.add(hop.from());
            ticket.add(hop.to());
            RailLane one = lanes.get(hop.from());
            RailLane other = lanes.get(hop.to());
            if (one == null || other == null) {
                return false;
            }
            RiftGate gate = gates.byId(one.gate());
            through.add(gate == null ? "?" : gate.displayName());
            if (!hop.existing()) {
                // Made after Create's train tick, not inside it: a link joins and splits graphs, and that must not
                // happen in the middle of Create moving every train along them.
                PENDING.add(hop);
            }
        }
        TICKETS.put(train.id, new Ticket(ticket, now, regex, List.copyOf(plan.get())));
        Trace.log(Trace.RAIL, "train {} routed through {} for '{}'", train.name.getString(), through, regex);
        tell(server, train, String.join(", ", through), now);
        return true;
    }

    /** Ticks between asks for a train held at a railhead that has lost its link. */
    private static final int REROUTE_TICKS = 40;

    private static final Map<UUID, Long> REROUTED = new HashMap<>();

    /**
     * Asks again for the route of a train held at a railhead that is no longer linked. It planned its way over a link
     * that has since gone, and Create, which keeps a held train's route, will never ask for one itself. Its
     * destination station is still known, so the route to that station by its name is asked for.
     */
    static void rerouteHeld(MinecraftServer server, Train train, long now) {
        if (train.navigation == null || train.navigation.destination == null
                || train.navigation.destination.name == null) {
            return;
        }
        Long last = REROUTED.get(train.id);
        if (last != null && now - last < REROUTE_TICKS) {
            return;
        }
        REROUTED.put(train.id, now);
        String regex = java.util.regex.Pattern.quote(train.navigation.destination.name);
        boolean asked = request(server, train, regex);
        Trace.changed("rail-reroute:" + train.id, Trace.RAIL, "train {} held at an unlinked railhead for '{}': {}",
                train.name.getString(), train.navigation.destination.name, asked ? "route asked for" : "no route");
    }

    /** Every standing link with a railhead on the train's side, as ruled-out pairs. */
    private static Set<String> standingLinksOnTrainsSide(MinecraftServer server, Train train, long now) {
        Sides sides = sides(now);
        Integer side = sides.ofTrain(train);
        if (side == null) {
            return Set.of();
        }
        RailLaneRegistry lanes = RailLaneRegistry.get(server);
        Set<String> pairs = new HashSet<>();
        for (RailLane lane : lanes.all()) {
            RailLane partner = lanes.get(lane.linkedTo());
            if (partner == null) {
                continue;
            }
            if (side.equals(sides.ofTrack(lane.dimension(), lane.track()))
                    || side.equals(sides.ofTrack(partner.dimension(), partner.track()))) {
                pairs.add(pair(lane.id(), partner.id()));
            }
        }
        return pairs;
    }

    /** The gate of the first link on a route that another train is holding, by name. */
    private static String busyGate(MinecraftServer server, RailLaneRegistry lanes, List<RailRoutes.Head> heads,
                                   List<RailRoutes.Hop> route) {
        Set<UUID> locked = new HashSet<>();
        for (RailRoutes.Head head : heads) {
            if (head.locked()) {
                locked.add(head.id());
            }
        }
        RiftGateRegistry gates = RiftGateRegistry.get(server);
        for (RailRoutes.Hop hop : route) {
            UUID held = locked.contains(hop.from()) ? hop.from() : locked.contains(hop.to()) ? hop.to() : null;
            RailLane lane = held == null ? null : lanes.get(held);
            RiftGate gate = lane == null ? null : gates.byId(lane.gate());
            if (gate != null) {
                return gate.displayName();
            }
        }
        return "?";
    }

    private static void tellWaiting(MinecraftServer server, Train train, String gate, long now) {
        Long last = TOLD.get(train.id);
        if (last != null && now - last < TELL_AGAIN_TICKS || train.owner == null) {
            return;
        }
        TOLD.put(train.id, now);
        ServerPlayer owner = server.getPlayerList().getPlayer(train.owner);
        if (owner != null) {
            owner.displayClientMessage(AWLang.translate("gate.rail.route_waiting", train.name, gate).component(),
                    false);
        }
    }

    /** Every node's side, read once a tick at most: the read walks every graph on the server. */
    private static Sides sides(long now) {
        if (cachedSides == null || cachedAt != now) {
            cachedSides = Sides.read();
            cachedAt = now;
        }
        return cachedSides;
    }

    private static void tell(MinecraftServer server, Train train, String through, long now) {
        Long last = TOLD.get(train.id);
        if (last != null && now - last < TELL_AGAIN_TICKS || train.owner == null) {
            return;
        }
        TOLD.put(train.id, now);
        ServerPlayer owner = server.getPlayerList().getPlayer(train.owner);
        if (owner != null) {
            owner.displayClientMessage(AWLang.translate("gate.rail.routing", train.name, through).component(), false);
        }
    }

    // ---------------------------------------------------------------- heads

    private static List<RailRoutes.Head> heads(MinecraftServer server, Sides sides, RailLaneRegistry lanes,
                                               @Nullable UUID asking, long now) {
        List<RailLane> all = new ArrayList<>(lanes.all());
        Set<UUID> locked = lockedRailheads(server, sides, lanes, all, asking, now);
        List<RailRoutes.Head> heads = new ArrayList<>();
        for (RailLane lane : all) {
            if (lane.state() == RailLaneState.LEGACY) {
                continue;
            }
            Integer side = sides.ofTrack(lane.dimension(), lane.track());
            if (side == null) {
                continue; // its track is in no graph - not loaded since the server started, or broken
            }
            heads.add(new RailRoutes.Head(lane.id(), lane.gate(), side, lane.partner(), locked.contains(lane.id())));
        }
        return heads;
    }

    /**
     * Both railheads of every link some other train needs - except a train held because another stands where it
     * would come out ({@link RailTransit#heldForExit}): it cannot use its link until that train has gone, and that
     * train may need the same railhead to go.
     */
    private static Set<UUID> lockedRailheads(MinecraftServer server, Sides sides, RailLaneRegistry lanes,
                                             List<RailLane> all, @Nullable UUID asking, long now) {
        Set<UUID> locked = new HashSet<>();
        for (Map.Entry<UUID, Ticket> entry : TICKETS.entrySet()) {
            if (!entry.getKey().equals(asking) && now - entry.getValue().at() <= TICKET_TICKS
                    && !RailTransit.heldForExit(entry.getKey(), now)) {
                locked.addAll(entry.getValue().railheads());
            }
        }
        List<RailRoutes.Join> joins = new ArrayList<>();
        Map<RailRoutes.Join, RailLane> owners = new HashMap<>();
        for (RailLane lane : all) {
            RailLane partner = lanes.get(lane.linkedTo());
            if (!lane.ready() || partner == null) {
                continue;
            }
            if (RailTransit.inTransit(lane) || RailTransit.waitedOn(lane)) {
                locked.add(lane.id());
                locked.add(partner.id());
            }
            Integer one = sides.ofTrack(lane.dimension(), lane.track());
            Integer other = sides.ofTrack(partner.dimension(), partner.track());
            if (one != null && other != null) {
                RailRoutes.Join join = new RailRoutes.Join(one, other);
                joins.add(join);
                owners.put(join, lane);
            }
        }
        List<RailRoutes.Journey> journeys = new ArrayList<>();
        for (Train train : Create.RAILWAYS.trains.values()) {
            if (train.id.equals(asking) || train.navigation == null || train.navigation.destination == null
                    || RailTransit.heldForExit(train.id, now)) {
                // A train held because one stands where it would come out holds nothing: the one in its way may need
                // the very railhead it is waiting at to leave by (found in game: two trains each waiting for good).
                continue;
            }
            Integer from = sides.ofTrain(train);
            Integer to = sides.ofStation(train.navigation.destination);
            if (from != null && to != null) {
                journeys.add(new RailRoutes.Journey(from, to));
            }
        }
        for (RailRoutes.Join join : joins) {
            RailLane lane = owners.get(join);
            if (lane != null && !locked.contains(lane.id()) && RailRoutes.needed(joins, join, journeys)) {
                locked.add(lane.id());
                locked.add(lane.linkedTo());
            }
        }
        return locked;
    }

    /**
     * Whether a train may be sent through a new link between two gates: both are there and enabled, the dimension
     * rule allows it, and the train's owner may use both - the same rule a player's dial keeps, read by id, because
     * the owner need not be online.
     */
    static boolean mayLink(MinecraftServer server, @Nullable UUID owner, UUID one, UUID other) {
        if (one.equals(other)) {
            return false;
        }
        RiftGateRegistry gates = RiftGateRegistry.get(server);
        RiftGate a = gates.byId(one);
        RiftGate b = gates.byId(other);
        if (a == null || b == null || !a.enabled() || !b.enabled()) {
            return false;
        }
        if (!a.dimension().equals(b.dimension()) && !AWConfig.RAIL_CROSS_DIMENSION.get()) {
            return false;
        }
        WarpNetworkRegistry networks = WarpNetworkRegistry.get(server);
        return usable(a, owner, networks) && usable(b, owner, networks);
    }

    private static boolean usable(RiftGate gate, @Nullable UUID owner, WarpNetworkRegistry networks) {
        boolean isOwner = owner != null && gate.isOwnedBy(owner);
        boolean member = owner != null && networks.isMember(gate.network(), owner);
        boolean operator = false;
        return NetworkAccess.permits(gate.access(), gate.access().permitted(), isOwner, operator, member);
    }

    // ------------------------------------------------------------ forbidden

    /**
     * Takes down links the rules no longer allow - across dimensions after {@code crossDimension} was switched off,
     * or to a gate since disabled or gone - unless a train is part of the way through. A link left standing would keep
     * the far railway's stations on trains' graphs, and a gate would refuse to dial for them for good.
     */
    static void dropForbidden(MinecraftServer server) {
        RailLaneRegistry lanes = RailLaneRegistry.get(server);
        RiftGateRegistry gates = RiftGateRegistry.get(server);
        for (RailLane lane : lanes.all()) {
            RailLane now = lanes.get(lane.id());
            RailLane partner = now == null ? null : lanes.get(now.linkedTo());
            if (now == null || partner == null || RailTransit.inTransit(now)) {
                continue;
            }
            RiftGate a = gates.byId(now.gate());
            RiftGate b = gates.byId(partner.gate());
            boolean allowed = a != null && b != null && a.enabled() && b.enabled()
                    && (a.dimension().equals(b.dimension()) || AWConfig.RAIL_CROSS_DIMENSION.get());
            if (!allowed) {
                Trace.log(Trace.RAIL, "link from railhead {} to {} is no longer allowed; taken down", now.id(),
                        partner.id());
                RailWorks.unlink(server, now);
            }
        }
    }

    // ------------------------------------------------------------ fallback

    /**
     * Links each railhead standing alone to its gate's Set Route, if that gate has a railhead standing alone too.
     * So a train driven by hand still finds a gate leading where its route says; a schedule that wants the railhead
     * elsewhere takes it, since nothing locks a link made here.
     */
    static void idleFallback(MinecraftServer server) {
        if (!AWConfig.RAIL_GATES.get()) {
            return;
        }
        RailLaneRegistry lanes = RailLaneRegistry.get(server);
        for (RailLane lane : lanes.all()) {
            RailLane now = lanes.get(lane.id());
            if (now == null || now.inLink() || now.state() == RailLaneState.LEGACY) {
                continue;
            }
            UUID route = routeOf(server, now.gate());
            if (route == null || !mayLink(server, null, now.gate(), route) && !mayLinkForOwner(server, now, route)) {
                continue;
            }
            for (RailLane other : lanes.ownedBy(route)) {
                if (!other.inLink() && other.state() != RailLaneState.LEGACY && !other.id().equals(now.id())) {
                    RailWorks.link(server, now, other);
                    break;
                }
            }
        }
    }

    /** Whether the gate's own owner could use a link to its route - the gate's owner set the route, after all. */
    private static boolean mayLinkForOwner(MinecraftServer server, RailLane lane, UUID route) {
        RiftGate gate = RiftGateRegistry.get(server).byId(lane.gate());
        return gate != null && mayLink(server, gate.owner(), lane.gate(), route);
    }

    /** A gate's Set Route, if its controller is loaded to say. */
    @Nullable
    private static UUID routeOf(MinecraftServer server, UUID gateId) {
        RiftGate record = RiftGateRegistry.get(server).byId(gateId);
        if (record == null) {
            return null;
        }
        ServerLevel level = server.getLevel(record.dimension());
        if (level == null || !level.isLoaded(record.controller())) {
            return null;
        }
        return level.getBlockEntity(record.controller()) instanceof RiftGateBlockEntity gate ? gate.destination()
                : null;
    }

    // ---------------------------------------------------------------- tick

    /** Forgets tickets for trains that have set off, gone, or waited too long. Called from {@link RailTransit}. */
    static void tick(MinecraftServer server, long now) {
        if (!PENDING.isEmpty()) {
            RailLaneRegistry lanes = RailLaneRegistry.get(server);
            for (RailRoutes.Hop hop : List.copyOf(PENDING)) {
                RailLane one = lanes.get(hop.from());
                RailLane other = lanes.get(hop.to());
                if (one != null && other != null) {
                    RailWorks.link(server, one, other);
                }
            }
            PENDING.clear();
            cachedSides = null; // the graphs are about to change under it
        }
        REJECTED.values().removeIf(gone -> now - gone.at() > REJECTED_TICKS);
        TICKETS.entrySet().removeIf(entry -> {
            Train train = Create.RAILWAYS.trains.get(entry.getKey());
            return train == null || now - entry.getValue().at() > TICKET_TICKS
                    || train.navigation != null && train.navigation.destination != null
                    && now - entry.getValue().at() > 20;
        });
        TOLD.entrySet().removeIf(entry -> now - entry.getValue() > TELL_AGAIN_TICKS * 4L);
        REROUTED.entrySet().removeIf(entry -> now - entry.getValue() > REROUTE_TICKS * 4L);
    }

    static void clear() {
        REJECTED.clear();
        REROUTED.clear();
        TICKETS.clear();
        TOLD.clear();
        PENDING.clear();
        cachedSides = null;
        cachedAt = Long.MIN_VALUE;
    }

    // ----------------------------------------------------- for the exit check

    /** The side a track stands on, from this tick's reading of the graphs, or {@code null}. */
    @Nullable
    static Integer sideOfTrack(long now, ResourceKey<Level> dimension, BlockPos track) {
        return sides(now).ofTrack(dimension, track);
    }

    /** The side a graph node is on, from this tick's reading of the graphs, or {@code null}. */
    @Nullable
    static Integer sideOfNode(long now, TrackNodeLocation node) {
        return sides(now).side.get(node);
    }

    /**
     * The signal block the track out of a railhead is in: the group of the edge from the railhead's own node that
     * stays on its side of the gate. {@code null} when it cannot be read, or when the edge has no group of its own
     * yet ({@code EdgeData.passiveGroup}), which the caller takes as the whole side.
     */
    @Nullable
    static UUID exitSignalBlock(ResourceKey<Level> dimension, BlockPos track) {
        Vec3 at = Vec3.atBottomCenterOf(track);
        for (TrackGraph graph : Create.RAILWAYS.trackNetworks.values()) {
            for (TrackNodeLocation location : graph.getNodes()) {
                if (!location.getDimension().equals(dimension)
                        || location.getLocation().distanceToSqr(at) > ON_NODE_SQR) {
                    continue;
                }
                TrackNode node = graph.locateNode(location);
                Map<TrackNode, com.simibubi.create.content.trains.graph.TrackEdge> out =
                        node == null ? null : graph.getConnectionsFrom(node);
                if (out == null) {
                    continue;
                }
                for (Map.Entry<TrackNode, com.simibubi.create.content.trains.graph.TrackEdge> edge : out.entrySet()) {
                    if (edge.getValue().isInterDimensional()
                            || RailCorridor.isCorridor(edge.getKey().getLocation().getDimension())) {
                        continue;
                    }
                    com.simibubi.create.content.trains.graph.EdgeData data = edge.getValue().getEdgeData();
                    UUID group = data.hasSignalBoundaries() ? data.getGroupAtPosition(graph, 0.5D)
                            : data.getEffectiveEdgeGroupId(graph);
                    return group == null || group.equals(com.simibubi.create.content.trains.graph.EdgeData.passiveGroup)
                            ? null : group;
                }
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- sides

    /** Every graph node's side, read off Create's graphs as they are now. */
    private static final class Sides {

        private final Map<TrackNodeLocation, Integer> side;

        private Sides(Map<TrackNodeLocation, Integer> side) {
            this.side = side;
        }

        static Sides read() {
            List<TrackNodeLocation> nodes = new ArrayList<>();
            Map<TrackNodeLocation, Collection<TrackNodeLocation>> around = new HashMap<>();
            for (TrackGraph graph : Create.RAILWAYS.trackNetworks.values()) {
                for (TrackNodeLocation location : graph.getNodes()) {
                    nodes.add(location);
                    TrackNode node = graph.locateNode(location);
                    List<TrackNodeLocation> next = new ArrayList<>();
                    if (node != null && graph.getConnectionsFrom(node) != null) {
                        for (TrackNode other : graph.getConnectionsFrom(node).keySet()) {
                            next.add(other.getLocation());
                        }
                    }
                    around.put(location, next);
                }
            }
            return new Sides(RailRoutes.sides(nodes, around::get,
                    (one, other) -> RailCorridor.isCorridor(one.getDimension())
                            != RailCorridor.isCorridor(other.getDimension())));
        }

        /** The side a track stands on: that of the graph node at it, in its own dimension. */
        @Nullable
        Integer ofTrack(ResourceKey<Level> dimension, BlockPos track) {
            return near(dimension, Vec3.atBottomCenterOf(track));
        }

        @Nullable
        Integer ofStation(GlobalStation station) {
            if (station == null || station.edgeLocation == null) {
                return null;
            }
            TrackNodeLocation first = station.edgeLocation.getFirst();
            Integer found = first == null ? null : side.get(first);
            if (found == null && station.edgeLocation.getSecond() != null) {
                found = side.get(station.edgeLocation.getSecond());
            }
            return found != null && first != null && !RailCorridor.isCorridor(first.getDimension()) ? found : null;
        }

        /** The sides of every station whose name matches, outside the corridor. */
        Set<Integer> ofStationsMatching(String regex) {
            Set<Integer> found = new HashSet<>();
            for (TrackGraph graph : Create.RAILWAYS.trackNetworks.values()) {
                for (GlobalStation station : graph.getPoints(EdgePointType.STATION)) {
                    if (station.name != null && station.name.matches(regex)) {
                        Integer at = ofStation(station);
                        if (at != null) {
                            found.add(at);
                        }
                    }
                }
            }
            return found;
        }

        /** The side a train's leading bogey is on, unless it is in the corridor. */
        @Nullable
        Integer ofTrain(Train train) {
            if (train.carriages.isEmpty()) {
                return null;
            }
            Carriage first = train.carriages.get(0);
            TravellingPoint point = first.getLeadingPoint();
            if (point == null || point.node1 == null) {
                return null;
            }
            TrackNodeLocation location = point.node1.getLocation();
            if (RailCorridor.isCorridor(location.getDimension())) {
                return null;
            }
            return side.get(location);
        }

        @Nullable
        private Integer near(ResourceKey<Level> dimension, Vec3 at) {
            Integer best = null;
            double bestDistance = ON_NODE_SQR;
            for (Map.Entry<TrackNodeLocation, Integer> entry : side.entrySet()) {
                TrackNodeLocation node = entry.getKey();
                if (!node.getDimension().equals(dimension)) {
                    continue;
                }
                double distance = node.getLocation().distanceToSqr(at);
                if (distance <= bestDistance) {
                    bestDistance = distance;
                    best = entry.getValue();
                }
            }
            return best;
        }
    }
}
