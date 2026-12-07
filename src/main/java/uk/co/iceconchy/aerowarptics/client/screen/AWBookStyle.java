package uk.co.iceconchy.aerowarptics.client.screen;

/**
 * What a book looks like: the handbook's palette.
 *
 * <p>{@code AWScreenStyle} is the look of a machine's panel: dark, brass-edged, purple where the rift
 * is. A handbook is not a machine, and dressing it as one would make it read as a fifth readout
 * screen rather than as something you sat down with. So this is the other palette - leather boards,
 * brass corners, parchment - and it lives in its own file for the same reason the panel palette does:
 * the screen and the diagrams on its pages both need it, and two files agreeing on hex codes by
 * copying them at each other is how a mod ends up with three slightly different browns.
 *
 * <p>The book itself - boards, pages, spine, ribbons - is drawn from the {@code book/} sprites
 * ({@code AWBookSprites}), painted in these colours by {@code tools/gui_sprites.py}; change a colour
 * here and re-run the script. This class stays free of Minecraft so the diagrams can be tested.
 */
public final class AWBookStyle {

    // ---------------------------------------------------------------- palette

    /** The cover boards. */
    public static final int LEATHER = 0xFF_3A_2A_1E;
    public static final int LEATHER_DARK = 0xFF_20_16_0F;
    public static final int LEATHER_LIGHT = 0xFF_4E_3A_29;

    /** Brass, the same family the machines are built from. */
    public static final int BRASS = 0xFF_B0_8D_57;
    public static final int BRASS_DARK = 0xFF_7A_60_38;

    /** Paper, lit from the outer edge and shaded into the spine. */
    public static final int PAPER = 0xFF_E9_DC_B8;
    public static final int PAPER_SHADE = 0xFF_C6_B3_88;
    public static final int PAPER_EDGE = 0xFF_A3_8F_66;

    /** Ink, in three weights: a heading, a sentence, and an aside. */
    public static final int INK_TITLE = 0xFF_40_2A_18;
    public static final int INK = 0xFF_35_2C_20;
    public static final int INK_SOFT = 0xFF_6E_5D_45;

    /**
     * The rift's colour, mixed for paper.
     *
     * <p>{@code AWScreenStyle.ACCENT} is tuned to glow on a near-black panel and is close to
     * illegible on parchment. This is the same hue taken down until it reads as ink.
     */
    public static final int RIFT_INK = 0xFF_6D_36_96;

    /** The rift itself, in a diagram, where it is meant to glow rather than be read. */
    public static final int RIFT_GLOW = 0xFF_C8_6C_FF;

    /** A hairline across a page. */
    public static final int RULE = 0x55_8A_74_50;

    // ---------------------------------------------------------------- the sketches

    // The diagrams are the navigator's own drawings: iron-gall ink on the page, shaded by hatching
    // rather than filled, with a wash of violet where a rift is. Nothing in them glows - a sketch in a
    // diary is drawn, not lit - and nothing is a flat block of colour, which is what made the old
    // pictures read as a machine's panel pasted onto parchment.

    /** Iron-gall ink, as it dried: the line a sketch is drawn in. */
    public static final int SEPIA = 0xFF_4A_33_1F;

    /** The same ink, put down lightly: construction lines, the far side of a thing, shading. */
    public static final int SEPIA_FADED = 0x99_4A_33_1F;

    /** Barely there: hatching under a hatching, guide lines, the ground in the distance. */
    public static final int SEPIA_GHOST = 0x44_4A_33_1F;

    /** A rift as the navigator painted it: violet watercolour, laid thin, its edge inked over. */
    public static final int RIFT_WASH = 0x55_6D_36_96;

    /** Red ink, for the one thing in a drawing that is a warning or a signal. */
    public static final int RED_INK = 0xFF_8E_2E_20;

    private AWBookStyle() {
    }
}
