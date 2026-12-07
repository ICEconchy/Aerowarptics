package uk.co.iceconchy.aerowarptics.rail;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rail gates are hooked up, and hooked up the safe way.
 *
 * <p>None of this can be run without a server and Create's trains, and every way it can come loose is silent. A
 * provider never registered and track simply lays as track. A lane cell left empty when the gate shuts and Create
 * quietly eats the end of the track and the corridor with it. A gate that "notices" a carriage crossing tears it off
 * its own rails. A corridor offered to a probe sends a ship into a void nobody may build in. So this reads the
 * sources for the lines those depend on.
 */
class RailWiringTest {

    private static final Path SOURCES = Path.of("src/main/java/uk/co/iceconchy/aerowarptics");
    private static final Path RESOURCES = Path.of("src/main/resources");

    private static String source(String path) {
        try {
            return Files.readString(SOURCES.resolve(path), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("could not read " + path, e);
        }
    }

    private static JsonObject json(String path) {
        try {
            return JsonParser.parseString(Files.readString(RESOURCES.resolve(path), StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (IOException e) {
            throw new AssertionError("could not read " + path, e);
        }
    }

    private static String method(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue(start >= 0, "could not find " + signature);
        Matcher end = Pattern.compile("\\R    }\\R").matcher(source);
        assertTrue(end.find(start), "could not find the end of " + signature);
        return source.substring(start, end.end());
    }

    private static boolean before(String body, String first, String second) {
        int one = body.indexOf(first);
        int two = body.indexOf(second);
        return one >= 0 && two >= 0 && one < two;
    }

    // ------------------------------------------------------------- providers

    @Test
    void thePaneTheSocketAndTheMouthAreAllPortalsToCreate() {
        String tracks = source("rail/RiftPortalTracks.java");
        String setup = method(tracks, "public static void onCommonSetup(");
        assertTrue(setup.contains("enqueueWork"), "registered off the main thread is registered into a race");
        for (String block : List.of("RIFT_PORTAL", "RIFT_SOCKET", "CORRIDOR_MOUTH")) {
            assertTrue(setup.contains("PortalTrackProvider.REGISTRY.register(AWBlocks." + block),
                    block + " is not a portal Create knows about, so track run up to one is eaten");
        }
        assertTrue(source("AeroWarptics.java").contains("RiftPortalTracks::onCommonSetup"),
                "the providers are never registered");
        assertTrue(source("AeroWarptics.java").contains("RailWake::onRegisterControllers"),
                "the wake's ticket controller is never registered, and forcing a chunk with it throws");
    }

    /** Create drops a refused track and says "Target portal not generated yet". Every refusal has to say why. */
    @Test
    void everyRefusalSaysWhyAndTracesIt() {
        String tracks = source("rail/RiftPortalTracks.java");
        String refuse = method(tracks, "private static PortalTrackProvider.Exit refuse(");
        assertTrue(refuse.contains("Trace.log("));
        assertTrue(refuse.contains("displayClientMessage("));
        String fromGate = method(tracks, "static PortalTrackProvider.Exit fromGate(");
        Matcher nulls = Pattern.compile("return null;").matcher(fromGate);
        int bare = 0;
        while (nulls.find()) {
            bare++;
        }
        assertEquals(1, bare, "one bare null only - the corridor itself, where nobody stands to be told");
    }

    // ---------------------------------------------------------------- the gate

    @Test
    void aLaneCellIsNeverLeftEmpty() {
        String gate = source("gate/RiftGateBlockEntity.java");
        String aperture = method(gate, "private void setAperture(");
        assertTrue(aperture.contains("lane ? socket : Blocks.AIR"),
                "a shut gate must leave a socket in a lane's cell, not air");
        assertTrue(aperture.contains("there.is(socket.getBlock())"), "an opening gate must take its sockets back");
        String open = method(gate, "private boolean isOpen(");
        assertTrue(open.contains("RiftSocketBlock.isLaneCell"), "a ring that does not count its sockets unforms");
        String pane = source("gate/RiftPortalBlock.java");
        assertTrue(method(pane, "private static boolean reachesFrame(").contains("RIFT_SOCKET"),
                "a pane beside a socket reads as unringed and takes itself away");
    }

    /**
     * A socket stands in one cell of an otherwise empty opening, so the pane's ring walk - out through the pane to
     * the frame - stops at the air beside it. Asked that way, every socket took itself away within a couple of
     * minutes of its gate shutting, and Create took the lane with it.
     */
    @Test
    void aSocketAsksTheLanesNotTheRing() {
        String socket = method(source("gate/RiftSocketBlock.java"), "protected void randomTick(");
        assertTrue(socket.contains("isLaneCell("), "a socket must ask the lane registry whether it is still needed");
        assertFalse(socket.contains("stillRinged"), "the ring walk cannot see past the air beside a socket");
    }

    /** Emptied first, then taken up - or Create's next tick finds the portal still there and asks again. */
    @Test
    void aBrokenRingEmptiesItsCellsBeforeItTakesItsLanesUp() {
        String gate = source("gate/RiftGateBlockEntity.java");
        String unform = method(gate, "public void unform(");
        assertTrue(before(unform, "laneCells = Set.of();", "setAperture(shape, false);"));
        assertTrue(before(unform, "setAperture(shape, false);", "takeUpLanes("));
        assertTrue(before(source("rail/RailWorks.java"), "unbind(level, lane.track());",
                "setValue(TrackBlock.HAS_BE, false)"), "a bound track taken up destroys its partner");
    }

    /** The socket put down for newly noticed track is not a lane's yet; tidied after it is laid, it is lost. */
    @Test
    void newTrackIsNoticedAfterTheSocketsAreTidied() {
        String gate = source("gate/RiftGateBlockEntity.java");
        String revalidate = method(gate, "private void revalidate(");
        assertTrue(before(revalidate, "setAperture(shape, false);", "noticeTracks("));
    }

    @Test
    void aGateLeavesTrainsToCreate() {
        String gate = source("gate/RiftGateBlockEntity.java");
        String entities = method(gate, "private void moveEntities(");
        assertTrue(before(entities, "CarriageContraptionEntity", "stepped(entity.getUUID()"),
                "a carriage posed through the pane is seen to cross and torn off its track");
        String traversal = method(gate, "private void tickTraversal(");
        assertTrue(before(traversal, "!far.isInSameDimension(serverLevel)", "moveVehicles("),
                "nothing but a train may follow a route into another dimension");
    }

    @Test
    void aPlayersHangUpWaitsForTrainsInTransit() {
        String packet = source("network/ServerboundGatePacket.java");
        assertTrue(packet.contains("case HANG_UP -> gate.playerHangUp();"));
        String hangUp = method(source("gate/RiftGateBlockEntity.java"), "public GateFailure playerHangUp(");
        assertTrue(hangUp.contains("RailTransit.inTransitBetween"));
    }

    /**
     * A train sent on out of a corridor is sent on in the one way that sticks.
     *
     * <p>{@code Train.tickPassiveSlowdown} takes the speed straight back off a train with no driver and no
     * schedule, unless {@code manualTick} is set - the flag Create's own controls set, and the flag that same tick
     * clears again. Set the speed without it and the push is undone before the train has moved a block: a silent
     * failure that leaves exactly the stranded train this is here to rescue.
     */
    @Test
    void aTrainIsSentOnOutOfACorridorAsADriverWould() {
        String warden = source("rail/CorridorWarden.java");
        String push = method(warden, "private static double push(");
        assertTrue(push.contains("train.manualTick = true;"),
                "without manualTick, Create undoes the speed on the train's next tick");
        assertTrue(before(push, "train.manualTick = true;", "train.speed ="),
                "the flag goes on before the speed, so no tick can land between them");
        assertTrue(push.contains("RailGateLogic.onward("), "the direction is the pure rule's to decide");

        String trains = method(warden, "static void tickTrains(");
        assertTrue(before(trains, "SENDING.contains(id)", "RailGateLogic.stranded("),
                "a train already being sent on is pushed again, not judged afresh as a moving train and left");
        assertTrue(source("rail/RailTransit.java").contains("CorridorWarden.tickTrains("),
                "nothing ever looks for a stranded train");
    }

    // ------------------------------------------------------- the corridor's door

    /**
     * A corridor's ground is held for as long as anything is standing in it.
     *
     * <p>The reason trains were still stuck after they were being pushed: nothing held a corridor's chunks once
     * its gate stopped working. The ticket that laid it lasts 300 ticks, so a quarter of a minute later the chunks
     * went out, the carriage stopped ticking, and no push could move a train that was not being ticked - while the
     * rescue read it as "waiting for chunks" and waited for chunks nobody was going to ask for (2026-10-31).
     */
    @Test
    void aCorridorsGroundIsHeldWhileATrainIsInIt() {
        String warden = source("rail/CorridorWarden.java");
        String trains = method(warden, "static void tickTrains(");
        assertTrue(trains.contains("RailWorks.holdCorridor("),
                "unheld, a corridor's chunks go out and the train in it can no longer be ticked at all");
        assertTrue(source("rail/RailTransit.java").contains("CorridorWarden.tickTrains(server, now,"),
                "the warden needs the occupancy and the tick to know which corridors to hold, and how often");
    }

    /**
     * Nothing takes a carriage out of a corridor by hand.
     *
     * <p>The stray sweep puts out everything loose in a corridor, and a train is the one thing that is not loose:
     * lifting one carriage of it out is how a train comes apart. It goes out whole, driven, or not at all.
     */
    @Test
    void theStraySweepNeverTouchesATrain() {
        String strays = method(source("rail/CorridorWarden.java"), "private static void evictStrays(");
        assertTrue(strays.contains("AbstractContraptionEntity"), "a carriage is a contraption entity");
        assertTrue(strays.contains("isPassenger()"), "and so is anybody riding one");
        assertTrue(before(strays, "AbstractContraptionEntity", "changeDimension"),
                "the guard has to come before anything is moved");
    }

    /**
     * The door is an open gate's pane, opened with a wrench, and the mouth is the way out with anything in hand.
     *
     * <p>The owner's rules of 2026-11-02: a wrench in any game mode, never an empty hand; the pane only, so a shut
     * gate's socket stays the shapeless thing it was - an outline hanging in a shut gate is what they saw and did
     * not want; and leaving needs no wrench, so nobody is shut in without one.
     */
    @Test
    void theDoorIsTheOpenPaneWithAWrenchAndTheMouthIsOpenToAll() {
        String pane = source("gate/RiftPortalBlock.java");
        String use = method(pane, "protected ItemInteractionResult useItemOn(");
        assertTrue(before(use, "CorridorDoor.isKey(stack)", "CorridorDoor.enter("),
                "the pane lets somebody in without asking for a wrench first");
        assertFalse(pane.contains("useWithoutItem("), "an empty hand on the pane is a door again");
        assertFalse(use.contains("isCreative") || use.contains("isSpectator"),
                "the wrench is the rule in every game mode");
        String socket = source("gate/RiftSocketBlock.java");
        assertFalse(socket.contains("CorridorDoor"), "a shut gate's socket is a door again");
        assertTrue(method(socket, "protected VoxelShape getShape(").contains("Shapes.empty()"),
                "a shut gate's socket shows an outline and catches clicks");
        assertTrue(method(source("rail/CorridorMouthBlock.java"), "protected InteractionResult useWithoutItem(")
                .contains("CorridorDoor.leave("), "and the mouth is the way back out");
        assertTrue(source("rail/CorridorDoor.java")
                        .contains("ResourceLocation.fromNamespaceAndPath(\"c\", \"tools/wrench\")"),
                "the key is the common wrench tag, which Create's own wrench is in");
    }

    /**
     * A visitor's clock is the server's, is said on the view, and stops while they ride.
     *
     * <p>Stops because riding a stopped train out is the whole reason for going in, and is said rather than
     * counted on the client because a client cannot know the clock has stopped.
     */
    @Test
    void theVisitClockIsToldNotShouted() {
        String warden = source("rail/CorridorWarden.java");
        String tick = method(warden, "static void tick(");
        assertTrue(tick.contains("CorridorDoor.visitTicks()"), "a visitor gets the visit, not the short grace");
        assertTrue(tick.contains("CorridorDoor.tell(player,"), "and is told what is left of it");
        assertTrue(before(tick, "player.isPassenger()", "STRANDED.remove(player.getUUID())"),
                "riding stops the clock");
        assertTrue(method(source("rail/CorridorDoor.java"), "static void tell(")
                        .contains("ClientboundCorridorVisitPacket"),
                "told by packet, for the clock on their view - never by a line of chat a second");
        assertTrue(source("network/AWNetwork.java").contains("ClientboundCorridorVisitPacket.TYPE"),
                "an unregistered payload is a crash the first time anybody steps in");
        assertTrue(source("client/AWClientSetup.java").contains("CorridorVisitOverlay::render"),
                "and an unregistered layer is a clock nobody ever sees");
    }

    /**
     * Each mouth is its own gate's, and every way out of a corridor goes through the one rule.
     *
     * <p>Until 2026-11-02 either mouth sent a visitor back to the gate they came in by, so the far mouth led home
     * rather than on - the owner's report. Now the mouth at an end puts anybody out at that end's gate, a visit that
     * runs out puts them out at the end they came in by, and the left-behind rescue is the near end of the same rule.
     */
    @Test
    void eachMouthLeadsToItsOwnGate() {
        String door = source("rail/CorridorDoor.java");
        String leave = method(door, "public static InteractionResult leave(");
        assertTrue(leave.contains("nearMouth(mouth.getX()"), "a mouth must be told apart from the other end's");
        assertTrue(leave.contains("putOut("), "and put the player out at its own end");
        assertFalse(leave.contains("sendBack("), "a mouth that sends visitors home leads both ends to one gate");
        assertTrue(method(door, "static boolean sendBack(").contains("entry.nearEnd()"),
                "a visit that runs out puts them out at the end they came in by");
        assertTrue(method(source("rail/CorridorWarden.java"), "private static void rescue(")
                        .contains("CorridorDoor.sendBack("),
                "even when it is the corridor putting them out rather than them leaving");
        assertTrue(method(source("rail/CorridorWarden.java"), "static boolean putBackAtRailhead(")
                        .contains("CorridorDoor.putOut(server, player, lane, true,"),
                "the left-behind rescue is the near mouth's rule, not a second copy of it");
        assertTrue(method(door, "static void prune(").contains("player.level() != corridor"),
                "forgotten only once they are somewhere else - one who logged out inside keeps their end");
    }

    // -------------------------------------------------------------- edge points

    /**
     * Every site that changes track owns up to it, so the points knocked off the graph are put back.
     *
     * <p>Create tears a graph down before it builds it again and takes every station, signal and observer on it
     * off as it goes - invalidating each against whichever level it happened to be propagating, which for half of
     * a lane's graph is the wrong world and a silent no-op. Nothing shows until a schedule cannot find a station
     * standing in front of the train (2026-10-25: one graph, 37 nodes, and not one station on it).
     */
    @Test
    void everySiteThatChangesTrackSaysSoSoThePointsGoBack() {
        String works = source("rail/RailWorks.java");
        assertTrue(method(works, "private static void joinGraph(").contains("RailPoints.disturbed();"),
                "a join is a teardown, and takes every point on the graph off with it");
        for (String site : List.of("public static void clearCorridor(", "public static void takeUpFar(",
                "public static void takeUpNear(", "private static void settle(")) {
            assertTrue(method(works, site).contains("RailPoints.disturbed();"),
                    site + " takes track up, which tears the graph down just as laying it does");
        }
        String tracks = source("rail/RiftPortalTracks.java");
        assertTrue(method(tracks, "static PortalTrackProvider.Exit fromGate(").contains("RailPoints.disturbed();"),
                "Create lays and binds the near pair itself once this returns");
        assertTrue(method(tracks, "private static PortalTrackProvider.Exit relay(")
                .contains("RailPoints.disturbed();"));
        assertTrue(method(source("gate/RiftGateBlockEntity.java"), "private void noticeTracks(")
                .contains("RailPoints.disturbed();"), "the tick scheduled there is Create's own propagation");
    }

    /**
     * A point is put back using the level it was found in.
     *
     * <p>This is the one thing Create gets wrong and the whole reason {@code RailPoints} exists, so it is also the
     * one line most worth holding: invalidated against any other level, the call finds no block entity, returns
     * quietly, and the station is lost for the life of the chunk.
     */
    @Test
    void aPointIsPutBackUsingItsOwnLevel() {
        String points = source("rail/RailPoints.java");
        String reattach = method(points, "private static boolean reattach(");
        assertTrue(reattach.contains("point.invalidate(level)"),
                "invalidated against any level but the one it was found in, this does nothing at all");
        assertTrue(before(reattach, "if (on == point)", "point.invalidate(level)"),
                "an attached point is left alone - invalidate does not take the old registration off, so putting"
                        + " back one that is already on would leave two of it");
        assertTrue(method(points, "private static Map<ResourceKey<Level>, Set<BlockPos>> everyGraph(")
                        .contains("node.getDimension()"),
                "a lane's graph has nodes in two worlds, and filing them all under one would send the sweep hunting"
                        + " for stations in the wrong one");
    }

    /** The sweep is ticked every tick, not on the works interval, or its settle counts the wrong ticks. */
    @Test
    void theSweepIsTickedAboveTheWorksInterval() {
        String tick = method(source("rail/RailWorks.java"), "public static void onServerTick(");
        assertTrue(before(tick, "RailPoints.tick(server, now)", "now % WORK_INTERVAL"),
                "below the interval guard it would run only every twentieth tick");
    }

    /** A station a player builds on the apron has to find the apron in the graph to attach itself to. */
    /**
     * A link is changed by binding alone, and Create splits a graph only when track is taken up - so every binding
     * changed is joined again and the graphs around it split, or a graph keeps a half no train can reach and a
     * schedule finds a station it cannot path to.
     */
    @Test
    void everyBindingALinkChangesIsJoinedAndSplit() {
        String reconcile = method(source("rail/RailWorks.java"), "static void reconcile(");
        int rebinds = reconcile.split("rebind\\(", -1).length - 1;
        assertTrue(rebinds >= 3, "the railhead's track, its corridor's west end and its east end");
        int splits = reconcile.split("splitNear\\(", -1).length - 1;
        assertEquals(rebinds + 1, splits, "each rebind is followed by a split, and so is the west end let go of");
        String split = method(source("rail/RailWorks.java"), "private static void splitNear(");
        assertTrue(split.contains("updateSplitGraph(") && split.contains("RailPoints.disturbed();"));
    }

    /** A railhead taken up lets go of its link first, so the other railhead keeps its own track. */
    @Test
    void aRailheadTakenUpLetsGoOfItsLinkFirst() {
        String works = source("rail/RailWorks.java");
        assertTrue(before(method(works, "public static void tearDown("), "unlink(server, lane);", "takeUpFar(server, lane);"));
        assertTrue(method(works, "public static void takeUpFar(").contains("lane.state() != RailLaneState.LEGACY"),
                "a linked railhead's far track is another railhead's own, and is never taken up as a stub");
    }

    /**
     * The hook runs inside Create's train tick, so it only asks for links; they are made at the end of the server
     * tick. A link joins and splits graphs, which must not happen while Create is moving every train along them.
     */
    @Test
    void linksAreMadeAfterCreatesTickNotInIt() {
        String routing = source("rail/RailRouting.java");
        assertFalse(method(routing, "static boolean request(").contains("RailWorks.link("));
        assertTrue(method(routing, "static void tick(").contains("RailWorks.link("));
        assertTrue(method(source("rail/RailTransit.java"), "public static void onServerTick(")
                .contains("RailRouting.tick(server, now);"));
    }

    /**
     * Found in game: a train held because another stood on its exit side locked the link it waited at, while the
     * other needed that railhead to leave - each waited for good. A train held for its exit locks nothing.
     */
    @Test
    void aTrainHeldForItsExitLocksNothing() {
        String locks = method(source("rail/RailRouting.java"), "private static Set<UUID> lockedRailheads(");
        assertTrue(locks.split("RailTransit\\.heldForExit\\(", -1).length - 1 >= 2,
                "neither its ticket nor its journey may lock a link");
    }

    /** Dialling ahead also loads the link, so a train is not stopped at the pane while its corridor loads. */
    @Test
    void dialingAheadLoadsTheLinkToo() {
        assertTrue(method(source("rail/RailTransit.java"), "static void askAhead(")
                .contains("RailWorks.linkBound(server, lane);"));
    }

    /**
     * Found in game: a link came out on the far side of a one-way station, Create found the station and no path, and
     * nothing ever tried another link. The "no path" step is wrapped too, and retries without the links just made.
     */
    @Test
    void aRouteThatFindsNoPathIsTriedAgainWithoutItsLinks() {
        String mixin = source("mixin/rail/DestinationInstructionMixin.java");
        assertTrue(mixin.contains("TrainStatus;failedNavigation()V") && mixin.contains("RailGates.retryThroughGates("));
        assertTrue(method(source("rail/RailRouting.java"), "static boolean retry(").contains("REJECTED.put("));
    }

    /** A link the rules no longer allow is taken down, so its stations leave trains' graphs. */
    @Test
    void forbiddenLinksAreTakenDown() {
        assertTrue(method(source("rail/RailWorks.java"), "public static void onServerTick(")
                .contains("RailRouting.dropForbidden(server);"));
    }

    /** A train is let into a corridor only once its link is bound in the world, not just in the records. */
    @Test
    void admissionChecksTheLinkIsReallyBound() {
        assertTrue(method(source("rail/RailTransit.java"), "static boolean holds(")
                .contains("RailWorks.linkBound(server, lane)"));
        assertTrue(method(source("rail/RailTransit.java"), "static boolean holds(")
                .contains("RailRouting.rerouteHeld(server, train, now);"),
                "a train held at a railhead whose link has gone asks for its route again; Create never will");
    }

    /** Create's "no station" step asks the gates first, and a failure there leaves the train to Create. */
    @Test
    void aScheduleWithNoStationOnItsGraphAsksTheGatesFirst() {
        String mixin = source("mixin/rail/DestinationInstructionMixin.java");
        assertTrue(mixin.contains("failedNavigationNoTarget(") && mixin.contains("RailGates.routeThroughGates("));
        assertTrue(json("aerowarptics.mixins.json").getAsJsonArray("mixins").toString()
                .contains("rail.DestinationInstructionMixin"), "registered, or it never runs");
        String gates = method(source("rail/RailGates.java"), "public static boolean routeThroughGates(");
        assertTrue(gates.contains("catch (RuntimeException") && gates.contains("return false;"),
                "a routing failure must fail open, to Create's own message");
    }

    @Test
    void anArrivalIsHeardByTheDetectors() {
        String transit = source("rail/RailTransit.java");
        assertTrue(method(transit, "private static void arrived(").contains("SpatialWaveDetectorBlockEntity.announce"));
    }

    /** Every refusal a train can be held for has a translation - the owner is told it by key. */
    @Test
    void theTrainsOwnerIsToldByKey() {
        JsonObject lang = json("assets/aerowarptics/lang/en_us.json");
        for (String key : List.of("gate.rail.held", "gate.rail.opening", "gate.rail.rescued",
                "gate.rail.sent_on")) {
            assertTrue(lang.has("aerowarptics." + key), key);
        }
    }

    // ------------------------------------------------------------ the warden

    private static final String WARDEN_TICK = "static void tick(MinecraftServer server, long now)";

    /**
     * The warden walks copies of what it empties.
     *
     * <p>Putting a player back, or a stray out, takes them out of the very level being walked. Walked live, the list
     * shrinks under the loop and the next step throws - with one player in a corridor, every time, on the server
     * thread. That was a crashed server the first time a survival visit ran out in game (2026-11-02), and the
     * left-behind rescue had carried the same loop since rail gates were built without anybody reaching it. Nothing
     * short of a running server can turn the loop, so the copies are read off the source.
     */
    @Test
    void theWardenWalksCopiesOfWhatItEmpties() {
        String warden = source("rail/CorridorWarden.java");
        String tick = method(warden, WARDEN_TICK);
        assertTrue(tick.contains("for (ServerPlayer player : List.copyOf(corridor.players()))"),
                "the warden walks the corridor's live player list while putting players out of it");
        assertFalse(tick.contains(": corridor.players())"), "a second loop over the live player list");
        String strays = method(warden, "private static void evictStrays(");
        assertFalse(strays.contains(": corridor.getAllEntities())"),
                "strays are put out of the corridor while its live entity list is walked");
        assertTrue(before(strays, "getAllEntities().forEach(", "changeDimension("),
                "the strays are not gathered before any of them is moved");
    }

    /**
     * Nobody the warden leaves alone is shown a clock. A creative operator is never put out, so a clock on their
     * view counts down to nothing and then sits at 0:00 - which is how it looked in game on 2026-11-02.
     */
    @Test
    void nobodyTheWardenLeavesAloneIsShownAClock() {
        String enter = method(source("rail/CorridorDoor.java"), "public static InteractionResult enter(");
        assertTrue(before(enter, "if (!CorridorWarden.exempt(player))", "ClientboundCorridorVisitPacket.left("),
                "the door hands a creative operator a clock the warden will never keep");
        String tick = method(source("rail/CorridorWarden.java"), WARDEN_TICK);
        int exempt = tick.indexOf("exempt(player)");
        int hide = tick.indexOf("CorridorDoor.hideClock(player)");
        int skip = tick.indexOf("continue;", Math.max(exempt, 0));
        assertTrue(exempt >= 0 && hide > exempt && hide < skip,
                "a visitor who turns creative half way keeps a clock nobody updates");
    }

    // ---------------------------------------------------------- the corridor

    @Test
    void theCorridorIsKeptOutOfEverythingElse() {
        assertTrue(method(source("probe/ProbeDimensions.java"), "public static List<ResourceKey<Level>> offered(")
                .contains("RailCorridor.isCorridor(level)"), "a probe would offer to scan the corridor");
        assertTrue(method(source("warp/CrossDimensionWarp.java"), "public static boolean joined(")
                .contains("RailCorridor.isCorridor(destination)"), "a ship could be sent into the corridor");
        JsonObject type = json("data/aerowarptics/dimension_type/rift_corridor.json");
        assertFalse(type.get("has_skylight").getAsBoolean(), "a sky would bring Rift Storms into the corridor");
        assertFalse(type.get("bed_works").getAsBoolean());
        assertFalse(type.get("has_raids").getAsBoolean());
    }

    @Test
    void theDimensionAndItsSkyAreNamedAlike() {
        JsonObject dimension = json("data/aerowarptics/dimension/rift_corridor.json");
        JsonObject type = json("data/aerowarptics/dimension_type/rift_corridor.json");
        assertEquals("aerowarptics:rift_corridor", dimension.get("type").getAsString());
        assertEquals("aerowarptics:rift_corridor", type.get("effects").getAsString());
        assertTrue(source("client/fx/CorridorView.java").contains("AeroWarptics.id(\"rift_corridor\")"),
                "the sky the dimension asks for is never registered, and it draws the Overworld's");
        assertTrue(source("rail/RailCorridor.java").contains("AeroWarptics.id(\"rift_corridor\")"));
        JsonObject generator = dimension.getAsJsonObject("generator").getAsJsonObject("settings");
        assertEquals(0, generator.getAsJsonArray("layers").size(), "the corridor is void");
        int height = type.get("height").getAsInt();
        int min = type.get("min_y").getAsInt();
        assertTrue(CorridorSlots.TRACK_Y - 1 > min && CorridorSlots.TRACK_Y + 4 < min + height,
                "the corridor's track and mouths must fit inside its dimension");
    }

    /** Placed by gates and lanes and by nothing else: no item, no recipe, nothing to drop. */
    @Test
    void theSocketAndTheMouthArePlacedAndNotMade() {
        List<String> problems = new ArrayList<>();
        for (String block : List.of("rift_socket", "corridor_mouth")) {
            if (!Files.exists(RESOURCES.resolve("assets/aerowarptics/blockstates/" + block + ".json"))) {
                problems.add("no blockstate for " + block);
            }
            for (String made : List.of("assets/aerowarptics/models/item/" + block + ".json",
                    "data/aerowarptics/recipe/" + block + ".json",
                    "data/aerowarptics/loot_table/blocks/" + block + ".json")) {
                if (Files.exists(RESOURCES.resolve(made))) {
                    problems.add(block + " has " + made);
                }
            }
        }
        String blocks = source("registry/AWBlocks.java");
        for (String block : List.of("RIFT_SOCKET", "CORRIDOR_MOUTH")) {
            int at = blocks.indexOf("DeferredBlock<");
            assertTrue(at >= 0);
            String declaration = blocks.substring(blocks.indexOf(block + " = BLOCKS.register("));
            declaration = declaration.substring(0, declaration.indexOf(";"));
            if (!declaration.contains(".noLootTable()") || !declaration.contains(".strength(-1.0F")) {
                problems.add(block + " must be unbreakable and drop nothing");
            }
        }
        assertTrue(source("registry/AWItems.java").indexOf("rift_socket") < 0, "the socket has an item");
        assertTrue(source("registry/AWItems.java").indexOf("corridor_mouth") < 0, "the mouth has an item");
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    /** Nothing in the corridor may be built or broken by a player who is not a creative operator. */
    @Test
    void nobodyBuildsInTheCorridor() {
        String warden = source("rail/CorridorWarden.java");
        assertTrue(warden.contains("BlockEvent.BreakEvent") && warden.contains("BlockEvent.EntityPlaceEvent"));
        assertTrue(warden.contains("setCanceled(true)"));
    }

    // ----------------------------------------------------------------- mixins

    /** Create hands {@code invalidate} one level for a graph of two worlds; this is what puts that right. */
    @Test
    void theGraphMixinInvalidatesPointsInTheirOwnWorld() {
        String mixin = source("mixin/rail/TrackGraphMixin.java");
        assertTrue(mixin.contains("@Mixin(TrackGraph.class)"));
        assertTrue(mixin.contains("method = \"removeNode\""), "it must wrap the call inside removeNode");
        assertTrue(mixin.contains("TrackEdgePoint;invalidate("), "it must wrap the invalidate call");
        assertTrue(mixin.contains("RailPoints.levelFor("), "the mixin holds nothing but the call");
        var mixins = json("aerowarptics.mixins.json");
        assertTrue(mixins.getAsJsonArray("mixins").toString().contains("\"rail.TrackGraphMixin\""),
                "registered as a common mixin, not a client-only one");
    }

    @Test
    void theMixinsHoldNothingButTheCall() {
        for (String mixin : List.of("mixin/rail/CarriageMixin.java", "mixin/rail/TrainMixin.java")) {
            assertTrue(source(mixin).contains("RailGates."), mixin + " does not go through RailGates");
        }
        String gates = source("rail/RailGates.java");
        assertTrue(method(gates, "private static boolean holds(").contains("catch (RuntimeException"),
                "a bug in a gate must not stop every train on the server");
    }
}
