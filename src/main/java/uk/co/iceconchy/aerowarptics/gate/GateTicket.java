package uk.co.iceconchy.aerowarptics.gate;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import uk.co.iceconchy.aerowarptics.airship.Airship;
import uk.co.iceconchy.aerowarptics.hold.HoldPurpose;
import uk.co.iceconchy.aerowarptics.hold.Holds;

import java.util.Comparator;
import java.util.UUID;

/**
 * Keeps the far end of an open gate loaded.
 *
 * <p>A gate is dialled from one end and arrived at from the other, and the far end is usually in
 * chunks nobody is standing in. Without this, a vehicle driving through would be relocated into
 * unloaded world - which either stalls the tick thread loading it at the worst moment or, worse, puts
 * a sub-level somewhere the physics system cannot see the ground.
 *
 * <p>The ticket expires on its own and is re-issued while the connection holds. That is deliberate:
 * an explicit release can be missed - a chunk unload, a crash, a gate broken by someone else - and a
 * forced chunk that outlives its reason is a permanent, invisible drain. Something that has to be
 * renewed cannot leak, it can only stop.
 */
public final class GateTicket {

    /** Long enough to outlast any hiccup, short enough that a forgotten gate lets go within a minute. */
    private static final int LIFESPAN_TICKS = 400;

    /** How often an open gate renews its claim. Comfortably inside the lifespan. */
    public static final int RENEW_INTERVAL = 200;

    /**
     * How often an open gate reaches again for a far end whose ship is not there. Much sooner than a renewal: somebody
     * may be standing at the near end waiting to go through.
     */
    public static final int REACH_INTERVAL = 20;

    private static final TicketType<ChunkPos> GATE_OPEN =
            TicketType.create("aerowarptics:gate_open", Comparator.comparingLong(ChunkPos::toLong),
                    LIFESPAN_TICKS);

    private GateTicket() {
    }

    /**
     * Claims the ground around a gate - or, for a gate aboard a ship, the ship.
     *
     * @param opening how wide the gate is, so a large doorway claims enough for what fits through it
     * @param owner   the gate doing the holding, whose id a ship hold is filed under
     */
    public static void hold(ServerLevel level, Vec3 centre, double opening, UUID owner) {
        BlockPos at = BlockPos.containing(centre);
        if (Holds.inPlot(level, at)) {
            // A gate aboard a ship. A ticket at its plot coordinates is refused - and before Holds existed,
            // Sable cancelled it silently, which is why a gate on a hull that had sailed off out of sight
            // was a dead far end. The ship itself is what has to be held.
            Airship ship = Airship.containing(level, at);
            if (ship != null && ship.isActive()) {
                // Held with Sable's own ticket, which goes wherever the ship goes. Ground held under where it was
                // seen does not: a crewless hull brought back by a reach drifted five blocks past it and was put
                // away again a second and a half later, and the next traveller through the ground end was sent
                // to the plot coordinates of a ship that was not there (2026-11-21).
                for (Airship member : ship.vessel()) {
                    Holds.holdShip(member, HoldPurpose.GATE_FAR_END, owner, LIFESPAN_TICKS, false);
                }
                return;
            }
            Holds.reachShipAt(level, at, "gate end at " + at.toShortString(), true);
            return;
        }
        ChunkPos chunk = new ChunkPos(Mth.floor(centre.x) >> 4, Mth.floor(centre.z) >> 4);
        int radius = Mth.clamp((int) Math.ceil(opening / 16.0D) + 1, 2, 6);
        Holds.ground(level, GATE_OPEN, chunk, radius);
    }
}
