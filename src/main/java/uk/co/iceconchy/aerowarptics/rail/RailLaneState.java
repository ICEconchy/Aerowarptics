package uk.co.iceconchy.aerowarptics.rail;

import net.minecraft.util.StringRepresentable;

/**
 * Whether a railhead is linked.
 *
 * <p>A railhead not {@link #READY} has no way out at the far end of its corridor, so no train is let into it. That is
 * not a fault: a railhead stands alone until a train's schedule needs it linked somewhere ({@link RailRouting}).
 */
public enum RailLaneState implements StringRepresentable {

    /** Its corridor comes out at another railhead's track. */
    READY("ready"),
    /** Standing alone: no link. */
    NO_ROUTE("no_route"),
    /** Saved before railheads: a stub this mod laid out of a far gate is still to be taken up, once. */
    LEGACY("legacy");

    private final String name;

    RailLaneState(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public String translationKey() {
        return "gate.rail.lane." + name;
    }

    /** The state saved under a name; anything unknown, including the old far-end states, is standing alone. */
    public static RailLaneState byName(String name) {
        for (RailLaneState value : values()) {
            if (value.name.equals(name)) {
                return value;
            }
        }
        return NO_ROUTE;
    }
}
