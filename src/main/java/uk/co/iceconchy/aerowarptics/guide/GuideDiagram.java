package uk.co.iceconchy.aerowarptics.guide;

/**
 * The picture at the top of a page, named rather than drawn.
 *
 * <p>{@link GuideBook} says which diagram a page carries; {@code GuideDiagrams} on the client says
 * what that looks like and how it moves. Splitting them is what keeps the book's contents free of
 * Minecraft and therefore testable - and it means a page can be written before anybody has decided
 * how to illustrate it.
 *
 * <p>They are the navigator's sketches - ink and a violet wash on the page - and every one of them is
 * animated. A still picture of a machine is something the item's own model
 * already shows better; what a diagram here is for is the part that moves - a shaft turning, a needle
 * settling, an item crossing between two apertures - which is precisely the part a screenshot in a
 * wiki cannot carry.
 */
public enum GuideDiagram {

    /** No picture. The page is all prose, and gets the room back. */
    NONE(0),

    /** The frontispiece: an airship under a tear in the sky, sails of cloud going past. */
    FRONTISPIECE(56),

    /** A hull with a drive aboard it, and the cog and shaft that spin it. */
    DRIVE(44),

    /** The bow needle swinging round and settling on the nose. */
    BOW(44),

    /** A cube of extenders closing round a drive, edge by edge. */
    EXTENDER(44),

    /** Two loose sections, each with its bond, tied by a dashed line while the rift is open. */
    BOND(44),

    /** An anchor standing on the ground with its marker beating above it. */
    ANCHOR(44),

    /** A chart table laid out, and the survey drawn on it as contours. */
    CHART(44),

    /** Three anchors inked to one seal: a network. */
    NETWORK(44),

    /** A hull settling over the ground, with the arrival height measured off beside it. */
    ARRIVAL(44),

    /** A lever, a wire, and the pulse travelling down it into the drive. */
    REDSTONE(44),

    /** The ship in the throat: rings going by, and the far opening. */
    CORRIDOR(48),

    /** The ship under way, following the heading the needle gives it. */
    CRUISE(44),

    /** A beacon held up, a line of sight, and the ship arriving where it points. */
    BEACON(44),

    /** A jagged climb beside the eased one a stabiliser makes of it. */
    STABILISER(44),

    /** A vent's louvres against a drive, breathing steam. */
    VENT(44),

    /** The glass cover lifting off a button, and the press. */
    BUTTON(44),

    /** Rings spreading from an arrival, and the signal ladder they light. */
    DETECTOR(44),

    /** The probe's dial sweeping a bearing, and the survey coming back. */
    PROBE(48),

    /** A survey square with a cross on it: a place known by evidence rather than by a block. */
    FIX(44),

    /** A ring of frame with an aperture standing in it. */
    GATE(48),

    /** Two gates of different sizes, and something crossing from one to the other. */
    GATE_PAIR(44),

    /** A traveller held in the veil between gates, and let go at the far one. */
    PASSAGE(44),

    /** A train running through a ring on its track. */
    TRAIN(44),

    /** The plotter's dish, its near tear, and the arc to the far one. */
    PLOTTER(44),

    /** A ward's field turning an incoming rift aside to its rim. */
    WARD(44),

    /** A slip marked out by its bollard, and a hull easing into it. */
    BERTH(44),

    /** The siphon filling a step at a time as the ship comes out of rifts. */
    SIPHON(44),

    /** Two chutes and an item hopping the gap between them. */
    CHUTE(44),

    /** Swatches of colour, and the tear taking the one picked. */
    MODULATOR(44),

    /** Three ships sliding into their slots behind a flagship. */
    FLOTILLA(40),

    /** The goggles, and the tear that is only there while you are looking through them. */
    GOGGLES(44),

    /** A fissure in a broken ring, emptying into a siphon beside it. */
    FISSURE(48),

    /** A wellhead's frame, the fissure held in the middle of it, and the essence piped off. */
    WELLHEAD(44),

    /** A gate ring coming apart round a black seed. */
    SUNDERER(44),

    /** An encased fan blowing items through a tear, and what comes out. */
    FAN(44),

    /** A pearl's arc, and the hop of what it hit. */
    PEARL(44),

    /** A scar chart: a coast, a dashed route, and the cross at the end of it. */
    SCAR_MAP(44),

    /** The cradle's three rings turning about the core. */
    CRADLE(44),

    /** A stormglass in slanting rain, its crystals growing. */
    STORMGLASS(44),

    /** A checklist ticking itself off, one line at a time, and stopping at the one that fails. */
    CHECKLIST(48);

    private final int height;

    GuideDiagram(int height) {
        this.height = height;
    }

    /**
     * Vertical room the drawing needs, in pixels.
     *
     * <p>Stated here rather than measured on the client, because the page's text has to be laid out
     * around it and the layout is worked out where there is no {@code GuiGraphics} to ask.
     */
    public int height() {
        return height;
    }
}
