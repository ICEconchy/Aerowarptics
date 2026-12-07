package uk.co.iceconchy.aerowarptics.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * One railhead: a track a player ran into a gate, and the corridor it owns.
 *
 * <p>A railhead is a gate's way in <em>and</em> its way out. Its track is bound to the west end of its own corridor
 * while it stands alone. A <b>link</b> joins two railheads: this railhead's corridor's east end is bound to the other
 * one's track, so a train goes in here, through the corridor, and comes out of the other gate on that gate's own
 * track, heading out along the player's line. Links are made when a train's schedule needs one - see
 * {@link RailRouting} - and stand until one of the two railheads is wanted elsewhere.
 *
 * <p>While linked, the far fields describe the other end of this railhead's corridor: the linked railhead's gate,
 * dimension, cell and track, and the way a train comes out of it. That is the shape every reader of a lane already
 * understood as "the far end", which is why they are kept. A railhead whose own track is bound into somebody else's
 * corridor records that corridor's railhead as {@link #borrowedBy}; its own corridor's west end is then left unbound.
 *
 * <p>A lane saved before railheads existed loads as {@link RailLaneState#LEGACY}: its far fields then name a stub this
 * mod laid out of a far gate, which is taken up once and the lane left a railhead standing alone.
 *
 * @param id         the railhead's own id
 * @param gate       the gate its track runs into
 * @param dimension  that gate's dimension
 * @param track      the player's track, made into a portal track by Create
 * @param cell       the cell of the gate's opening the track points into
 * @param heading    which way a train going in through this railhead is travelling
 * @param slot       its corridor, in {@link CorridorSlots}
 * @param length     the corridor's length, as laid
 * @param material   the track block Create laid in the corridor
 * @param far        while linked, the gate a train comes out of at the corridor's east end
 * @param farDimension that gate's dimension
 * @param farCell    the cell of that gate the train comes out of
 * @param farStub    the track there: the linked railhead's own track (or, for a legacy lane, the old stub)
 * @param farHeading which way a train comes out
 * @param state      whether it is linked
 * @param linkedTo   the railhead its corridor's east end is bound to, or {@code null}
 * @param borrowedBy the railhead whose corridor this railhead's track is bound into, or {@code null}
 */
public record RailLane(UUID id,
                       UUID gate,
                       ResourceKey<Level> dimension,
                       BlockPos track,
                       BlockPos cell,
                       Direction heading,
                       int slot,
                       int length,
                       ResourceLocation material,
                       @Nullable UUID far,
                       @Nullable ResourceKey<Level> farDimension,
                       @Nullable BlockPos farCell,
                       @Nullable BlockPos farStub,
                       @Nullable Direction farHeading,
                       RailLaneState state,
                       @Nullable UUID linkedTo,
                       @Nullable UUID borrowedBy) {

    public RailLane {
        track = track.immutable();
        cell = cell.immutable();
        farCell = farCell == null ? null : farCell.immutable();
        farStub = farStub == null ? null : farStub.immutable();
    }

    /** A railhead just run into a gate, standing alone. */
    public static RailLane laid(UUID gate, ResourceKey<Level> dimension, BlockPos track, BlockPos cell,
                                Direction heading, int slot, int length, ResourceLocation material) {
        return new RailLane(UUID.randomUUID(), gate, dimension, track, cell, heading, slot, length, material, null,
                null, null, null, null, RailLaneState.NO_ROUTE, null, null);
    }

    /** This railhead with its corridor coming out at {@code other}'s track. */
    public RailLane linkedWith(RailLane other) {
        return new RailLane(id, gate, dimension, track, cell, heading, slot, length, material, other.gate(),
                other.dimension(), other.cell(), other.track(), other.heading().getOpposite(), RailLaneState.READY,
                other.id(), borrowedBy);
    }

    /** This railhead with its corridor coming out nowhere. Any old stub is forgotten too. */
    public RailLane unlinked() {
        return new RailLane(id, gate, dimension, track, cell, heading, slot, length, material, null, null, null,
                null, null, RailLaneState.NO_ROUTE, null, borrowedBy);
    }

    /** This railhead with its track bound into {@code by}'s corridor, or back in its own for {@code null}. */
    public RailLane borrowed(@Nullable UUID by) {
        return new RailLane(id, gate, dimension, track, cell, heading, slot, length, material, far, farDimension,
                farCell, farStub, farHeading, state, linkedTo, by);
    }

    public RailLane withState(RailLaneState next) {
        return new RailLane(id, gate, dimension, track, cell, heading, slot, length, material, far, farDimension,
                farCell, farStub, farHeading, next, linkedTo, borrowedBy);
    }

    /** Whether a train can go through this railhead's corridor: it is linked, and both ends are known. */
    public boolean ready() {
        return state == RailLaneState.READY && linkedTo != null && far != null && farDimension != null
                && farStub != null;
    }

    /** Whether this railhead is in a link either way round: its corridor used, or its track lent. */
    public boolean inLink() {
        return linkedTo != null || borrowedBy != null;
    }

    /** The railhead at the other end of whichever link this one is in, or {@code null}. */
    @Nullable
    public UUID partner() {
        return linkedTo != null ? linkedTo : borrowedBy;
    }

    /** Whether the lane runs between these two gates, either way round. */
    public boolean joins(UUID one, @Nullable UUID other) {
        return other != null && (gate.equals(one) && other.equals(far) || gate.equals(other) && one.equals(far));
    }

    // ------------------------------------------------------------------ nbt

    /** Marks a saved lane as a railhead, so one saved before railheads existed is known for what it is. */
    private static final String RAILHEAD = "Railhead";

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(RAILHEAD, true);
        tag.putUUID("Id", id);
        tag.putUUID("Gate", gate);
        tag.putString("Dimension", dimension.location().toString());
        tag.putLong("Track", track.asLong());
        tag.putLong("Cell", cell.asLong());
        tag.putString("Heading", heading.getSerializedName());
        tag.putInt("Slot", slot);
        tag.putInt("Length", length);
        tag.putString("Material", material.toString());
        if (far != null) {
            tag.putUUID("Far", far);
        }
        if (farDimension != null && farCell != null && farStub != null && farHeading != null) {
            tag.putString("FarDimension", farDimension.location().toString());
            tag.putLong("FarCell", farCell.asLong());
            tag.putLong("FarStub", farStub.asLong());
            tag.putString("FarHeading", farHeading.getSerializedName());
        }
        tag.putString("State", state.getSerializedName());
        if (linkedTo != null) {
            tag.putUUID("LinkedTo", linkedTo);
        }
        if (borrowedBy != null) {
            tag.putUUID("BorrowedBy", borrowedBy);
        }
        return tag;
    }

    @Nullable
    public static RailLane load(CompoundTag tag) {
        ResourceKey<Level> dimension = dimension(tag.getString("Dimension"));
        Direction heading = Direction.byName(tag.getString("Heading"));
        ResourceLocation material = ResourceLocation.tryParse(tag.getString("Material"));
        if (!tag.hasUUID("Id") || !tag.hasUUID("Gate") || dimension == null || heading == null || material == null) {
            return null;
        }
        ResourceKey<Level> farDimension = tag.contains("FarDimension") ? dimension(tag.getString("FarDimension")) : null;
        Direction farHeading = tag.contains("FarHeading") ? Direction.byName(tag.getString("FarHeading")) : null;
        boolean farLaid = farDimension != null && farHeading != null;
        UUID linkedTo = tag.hasUUID("LinkedTo") ? tag.getUUID("LinkedTo") : null;
        UUID borrowedBy = tag.hasUUID("BorrowedBy") ? tag.getUUID("BorrowedBy") : null;
        RailLaneState state;
        if (!tag.getBoolean(RAILHEAD)) {
            // Saved before railheads: a laid far stub is the old kind, owed taking up once; without one there is
            // nothing to take up and the lane is a railhead standing alone already.
            state = farLaid ? RailLaneState.LEGACY : RailLaneState.NO_ROUTE;
            linkedTo = null;
            borrowedBy = null;
        } else {
            state = RailLaneState.byName(tag.getString("State"));
            if (state == RailLaneState.READY && (!farLaid || linkedTo == null)) {
                state = RailLaneState.NO_ROUTE;
            }
        }
        boolean keepFar = farLaid && (state == RailLaneState.LEGACY || linkedTo != null);
        return new RailLane(tag.getUUID("Id"), tag.getUUID("Gate"), dimension, BlockPos.of(tag.getLong("Track")),
                BlockPos.of(tag.getLong("Cell")), heading, tag.getInt("Slot"), tag.getInt("Length"), material,
                keepFar && tag.hasUUID("Far") ? tag.getUUID("Far") : null,
                keepFar ? farDimension : null,
                keepFar ? BlockPos.of(tag.getLong("FarCell")) : null,
                keepFar ? BlockPos.of(tag.getLong("FarStub")) : null,
                keepFar ? farHeading : null,
                state, keepFar ? linkedTo : null, borrowedBy);
    }

    @Nullable
    private static ResourceKey<Level> dimension(String name) {
        ResourceLocation location = ResourceLocation.tryParse(name);
        return location == null ? null : ResourceKey.create(Registries.DIMENSION, location);
    }
}
