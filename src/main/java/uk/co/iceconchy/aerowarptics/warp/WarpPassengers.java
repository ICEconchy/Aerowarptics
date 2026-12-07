package uk.co.iceconchy.aerowarptics.warp;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import uk.co.iceconchy.aerowarptics.airship.Airship;
import uk.co.iceconchy.aerowarptics.airship.BorrowedMotion;
import uk.co.iceconchy.aerowarptics.network.AWNetwork;
import uk.co.iceconchy.aerowarptics.network.ClientboundSettlePacket;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Keeps the crew on the deck while the hull is being flown through a rift.
 *
 * <p>A warp commands the hull's velocity outright, and inside the corridor that velocity is enormous -
 * nine blocks a tick, a hundred and eighty a second. Sable carries whatever is standing on a sub-level
 * along with it, and normally that is the end of the matter. But an entity can come off: a player who
 * jumps at the wrong moment, or one the collision solver loses for a tick while the deck is moving
 * faster than the deck is thick. When that happens the ship's motion has already been imparted to them,
 * and a person carrying a hundred and eighty blocks a second is not dropped, they are fired.
 *
 * <p>Two things are done about it, and which one depends on where the ship is:
 *
 * <ul>
 *   <li><b>Always</b>, the borrowed momentum is taken back. Whatever else happens to someone who comes
 *       off a warping ship, being thrown half a kilometre is not it.</li>
 *   <li><b>Once the bow is through the aperture</b>, and until the hull has settled, they are also put
 *       back where they were standing. Not as a courtesy: there is no ground inside an aperture, no
 *       air, and nowhere to walk to, and on the run out the hull is still being flown at speed towards
 *       somewhere the passenger never chose. Only on the approach, with the world still real and the
 *       ship still where they boarded it, is stepping off a thing they are allowed to do.</li>
 * </ul>
 *
 * <p>Seats are remembered in ship space, which is what makes putting somebody back meaningful at all:
 * the deck they fell off has since moved, and on the far side of the corridor it has moved to another
 * part of the world entirely. Their seat has not.
 *
 * <h2>Coming off is not the only way to be lost</h2>
 * The obvious failure is a passenger who is no longer on the sub-level, and that is the one this
 * class was first written for. The crossing produces a subtler one. A client briefly loses the hull
 * around the teleport, and a client with nothing under it falls - while the server, seeing them still
 * inside the hull's bounds on the way down, goes on answering "yes, aboard" until they are through the
 * keel. So a passenger who is <em>still aboard</em> but sinking through their own deck is recovered
 * too, on the evidence of the sinking rather than on Sable's answer.
 *
 * <p>And the manifest counts riders. A player sitting in a seat is a passenger of that seat, which
 * {@code Airship.passengers()} deliberately skips - correct for moving the ship, wrong for this, and
 * the reason sitting down used to make no difference at all.
 */
public final class WarpPassengers {

    /** Where each remembered passenger was last standing, in the airship's own frame. */
    private final Map<UUID, Vec3> seats = new HashMap<>();

    /**
     * Whether somebody who has come off the hull at this point can be put back on it.
     *
     * <p>True exactly while the hull is inside an aperture. Outside one, coming off a ship is a thing
     * players are allowed to do and being teleported back would be a trap; inside one, there is
     * nothing to come off onto.
     */
    public static boolean insideTheFold(WarpFlight.Stage stage) {
        return stage == WarpFlight.Stage.TRANSIT
                || stage == WarpFlight.Stage.CORRIDOR
                || stage == WarpFlight.Stage.BREACH;
    }

    /**
     * Whether a passenger who has come adrift at this point should be put back.
     *
     * <p>Wider than {@link #insideTheFold}, and deliberately so. Coming out of the exit aperture is
     * not inside a hole in space any more, but the hull is still being flown by the drive at speed
     * towards a resting place the passenger never chose - so somebody who comes off during the run
     * out is no more responsible for it than somebody who came off in the corridor, and is just as
     * far from anywhere they meant to be.
     *
     * <p>Leaving the run out uncovered was a real hole: strays were <em>forgotten</em> during it
     * rather than recovered, so {@link #settle} could not put them back either, and the last stage of
     * every journey quietly wrote off anyone who had not made it aboard yet.
     */
    public static boolean recoverable(WarpFlight.Stage stage) {
        return insideTheFold(stage) || stage == WarpFlight.Stage.EMERGE;
    }

    /**
     * How far below their seat a passenger may sink before they are put back on it.
     *
     * <p>This is what catches the failure the fold crossing actually produces. A client briefly loses
     * the sub-level around the teleport - Sable logs {@code "Received a sub-level movement packet for
     * a non-existent sub-level"} while it catches up - and a client with no ship under it starts
     * falling. The server still believes that player is aboard, because they are still inside the
     * hull's bounds on the way down, so asking Sable "are they on the ship" answers yes right up
     * until they are through the keel and it is too late.
     *
     * <p>Two blocks is below anything a floor can be stepped off inside a hull and well above the
     * noise of standing on a deck that is moving.
     */
    private static final double SLIP = 2.0D;

    /**
     * Notes who is aboard, and deals with anybody who is not any more.
     *
     * <p>Called once per tick of the flight, before the hull is moved, so the seats recorded are the
     * ones the passengers were actually in when the tick began.
     *
     * @return how many passengers had to be put back this tick
     */
    public int hold(Airship airship, WarpFlight.Stage stage) {
        return hold(airship, airship.vessel(), stage);
    }

    /**
     * {@link #hold(Airship, WarpFlight.Stage)} for a vessel the caller has already worked out this tick.
     *
     * <p>Seats are kept in the <em>hull's</em> frame even for somebody standing on one of its parts. Every
     * part is flown and jumped with the hull as one rigid body, so the hull's frame is as good a place to
     * remember them as their own section's - and it is the one frame a crossing shifts as a whole, see
     * {@link #rebase}.
     */
    public int hold(Airship airship, List<Airship> vessel, WarpFlight.Stage stage) {
        boolean recovering = recoverable(stage);
        int recovered = 0;
        Set<UUID> present = new HashSet<>();
        // What the deck is doing now, which is all of its motion anyone who has come off it may keep.
        Vector3d hull = airship.velocity();

        for (Entity entity : manifest(vessel)) {
            UUID id = entity.getUUID();
            if (!present.add(id)) {
                continue;
            }
            Vec3 here = airship.toShip(entity.position());
            Vec3 seat = seats.get(id);

            // Only a supported passenger's position is worth remembering. Somebody in mid-air is
            // either jumping or falling, and in both cases the seat worth putting them back in is the
            // last one they were actually standing in.
            if (seat == null || supported(entity)) {
                seats.put(id, here);
                continue;
            }
            if (recovering && seat.y - here.y > SLIP) {
                // Sinking through their own deck: the client has lost the hull and is falling on its
                // own account, while the server still counts them aboard.
                reseat(airship, entity, seat, hull);
                recovered++;
            }
        }

        List<UUID> lost = new ArrayList<>();
        for (Map.Entry<UUID, Vec3> seat : seats.entrySet()) {
            if (present.contains(seat.getKey())) {
                continue;
            }
            Entity stray = find(airship, seat.getKey());
            if (stray == null || stray.isRemoved()) {
                lost.add(seat.getKey());
                continue;
            }
            calm(stray, hull);
            if (!recovering) {
                // They are off the ship somewhere real, and that is allowed. Stop remembering them,
                // or the next stage would haul them back aboard from wherever they landed.
                lost.add(seat.getKey());
                continue;
            }
            reseat(airship, stray, seat.getValue(), hull);
            recovered++;
        }
        lost.forEach(seats::remove);
        return recovered;
    }

    /**
     * Everyone the hull is carrying, riders included.
     *
     * <p>{@code Airship.passengers()} skips anything that is riding something else, because for
     * <em>moving</em> the hull that is right - a rider is carried by its vehicle and must not be
     * shoved about independently of it. For <em>recovering</em> one it is exactly wrong: a player in a
     * seat who gets dismounted mid-warp was never on the manifest, so nothing noticed they had gone
     * and nothing put them back. That is why sitting down did not help.
     *
     * <p>{@code crew()} already resolves a player through whatever they are riding, so the union of
     * the two is every entity aboard plus every player aboard something aboard.
     *
     * <p>Across the whole vessel, not the hull alone: somebody standing on a Rift Bond section or a docked
     * ship is going where the warp goes just as much, and was the one passenger nothing recovered.
     */
    private static List<Entity> manifest(List<Airship> vessel) {
        List<Entity> aboard = new ArrayList<>(Airship.passengersOf(vessel));
        aboard.addAll(Airship.crewOf(vessel));
        return aboard;
    }

    /**
     * Whether something is being held up rather than falling.
     *
     * <p>A rider counts: whatever it is sitting in is responsible for it, and its own
     * {@code onGround} is meaningless.
     */
    private static boolean supported(Entity entity) {
        return entity.onGround() || entity.isPassenger();
    }

    /**
     * Ends the manifest, however the journey ended.
     *
     * <p>Anybody still remembered but not aboard is put back one last time, unconditionally. By this
     * point the hull is wherever it is finally going to be - the destination on a warp that worked,
     * its mooring on one that was called off - so this is the moment a passenger who came off inside
     * the fold gets to arrive with the ship rather than at the coordinates of a hole in space.
     *
     * <p>Everyone who is aboard has their fall reset and their borrowed momentum taken back. The drive
     * commanded the hull's velocity for the whole journey and Sable carried the crew along at it, so
     * none of that motion is theirs to keep - and left on them it is not harmless. The hull's own
     * velocity is zeroed as the sequence ends, but a passenger standing on the deck holds the speed it
     * was doing independently, and the instant the ship stops under them that becomes a shove out across
     * the destination they never asked for. {@link #calm} zeroes it and resets the fall in one go, which
     * is why it stands in for the bare fall reset this used to do.
     */
    public void settle(Airship airship) {
        Set<UUID> aboard = new HashSet<>();
        Vector3d hull = airship.velocity();
        for (Entity entity : manifest(airship.vessel())) {
            aboard.add(entity.getUUID());
            calm(entity, hull);
        }
        for (Map.Entry<UUID, Vec3> seat : seats.entrySet()) {
            if (aboard.contains(seat.getKey())) {
                continue;
            }
            Entity stray = find(airship, seat.getKey());
            if (stray != null && !stray.isRemoved()) {
                reseat(airship, stray, seat.getValue(), hull);
            }
        }
        seats.clear();
    }

    /**
     * Moves every remembered seat by {@code shift}.
     *
     * <p>Seats are in ship space, and ship space is the hull's plot. A crossing into another dimension can
     * put the plot in another slot of the grid, which moves every block aboard - and so every seat - by
     * the same whole number of plots.
     */
    public void rebase(Vec3 shift) {
        seats.replaceAll((id, seat) -> seat.add(shift));
    }

    /**
     * A remembered passenger, wherever they are.
     *
     * <p>The hull's own level first. A player is then looked up across the whole server, because after a
     * crossing the one who came off is in the dimension the ship left, not the one it is in.
     */
    @org.jetbrains.annotations.Nullable
    private static Entity find(Airship airship, UUID id) {
        Entity here = airship.level().getEntity(id);
        if (here != null) {
            return here;
        }
        return airship.level().getServer().getPlayerList().getPlayer(id);
    }

    /**
     * Takes back momentum the passenger never asked for.
     *
     * <p>Two kinds of it. The entity's own motion, which is what this used to zero - and Sable's
     * borrowed motion, which it never touched and which was the one doing the throwing: the distance
     * the deck carried them last tick, which Sable keeps adding on while they are off it (see
     * {@link BorrowedMotion}). Somebody in the air when the hull stopped in the corridor kept the
     * passage speed it had been doing, and was "calmed" every tick without it making any difference.
     *
     * <p>What they keep is what the hull is doing now: nothing once it has stopped, and its own flight
     * while it is still moving, so somebody put back on a moving deck is not left behind by it.
     *
     * <p>A player's own client is the authority on their motion, so zeroing the fields on the server
     * is not enough on its own; the game's own motion packet cannot reach Sable's vector, which is why
     * this has a packet of its own. Everything else is told the ordinary way.
     */
    public static void calm(Entity entity, Vector3dc hullVelocity) {
        BorrowedMotion.settle(entity, hullVelocity);
        entity.hurtMarked = true;
        if (entity instanceof ServerPlayer player) {
            AWNetwork.sendTo(player, ClientboundSettlePacket.of(hullVelocity));
        }
    }

    /** Puts a passenger back in the seat they were in, wherever that seat has since got to. */
    private static void reseat(Airship airship, Entity entity, Vec3 seat, Vector3dc hullVelocity) {
        Vec3 world = airship.toWorld(seat);
        if (entity.level() != airship.level()) {
            // Left behind in the dimension a crossing took the hull out of. Only the dimension-changing
            // teleport can bring them over; it tells a player's client as well.
            if (entity instanceof ServerPlayer player) {
                player.teleportTo(airship.level(), world.x, world.y, world.z, player.getYRot(), player.getXRot());
            } else {
                entity.teleportTo(airship.level(), world.x, world.y, world.z, java.util.Set.of(),
                        entity.getYRot(), entity.getXRot());
            }
            calm(entity, hullVelocity);
            return;
        }
        if (entity instanceof ServerPlayer player) {
            // Not teleportTo: a player has to be told, and told in a way that resets what their own
            // client thinks it is doing, or it will carry on flying and be corrected back next tick.
            player.connection.teleport(world.x, world.y, world.z, player.getYRot(), player.getXRot());
        } else {
            entity.teleportTo(world.x, world.y, world.z);
        }
        // After the teleport, so the client is already on the deck when it is told to stop.
        calm(entity, hullVelocity);
    }

    // ------------------------------------------------------------------ nbt

    /**
     * Saves remembered seats so they survive a reload.
     *
     * <p>A warp that is interrupted by a server restart leaves passengers who had come off the hull
     * in mid-air with no drive tick to notice them. Persisting the seats lets the recovery path in
     * {@code RiftDriveBlockEntity.recoverFromInterruption} put them back rather than writing them off.
     */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Vec3> seat : seats.entrySet()) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Most", seat.getKey().getMostSignificantBits());
            entry.putLong("Least", seat.getKey().getLeastSignificantBits());
            entry.putDouble("X", seat.getValue().x);
            entry.putDouble("Y", seat.getValue().y);
            entry.putDouble("Z", seat.getValue().z);
            list.add(entry);
        }
        tag.put("Seats", list);
        return tag;
    }

    /**
     * Restores remembered seats from a tag saved before a reload.
     *
     * <p>Only useful during interrupted-warp recovery, when the hull is wherever the crossing left it
     * and the passengers need to be put back. Once {@link #settle} runs, the map is cleared.
     */
    public void load(CompoundTag tag) {
        seats.clear();
        if (tag == null || !tag.contains("Seats")) {
            return;
        }
        ListTag list = tag.getList("Seats", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            UUID id = new UUID(entry.getLong("Most"), entry.getLong("Least"));
            seats.put(id, new Vec3(entry.getDouble("X"), entry.getDouble("Y"), entry.getDouble("Z")));
        }
    }

    /** How many seats are currently remembered. Shared with the test. */
    public int seatCount() {
        return seats.size();
    }
}
