package uk.co.iceconchy.aerowarptics.client.screen;

import net.minecraft.client.resources.metadata.gui.GuiSpriteScaling;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * When a nine-sliced sprite can be handed to vanilla's slicer, and when it has to be stretched instead.
 *
 * <p>Vanilla 1.21.1 throws, and the game crashes, on any edge tile nought pixels across. The first in-game
 * pass hit it opening the Rift Plotter's sidebar; a one-pixel bar fill or progress tick would have done
 * the same.
 */
class AWSpritesTest {

    private static GuiSpriteScaling.NineSlice nine(int width, int height, int left, int top, int right, int bottom) {
        return new GuiSpriteScaling.NineSlice(width, height,
                new GuiSpriteScaling.NineSlice.Border(left, top, right, bottom));
    }

    @Test
    void anOrdinarySizeIsSliced() {
        GuiSpriteScaling.NineSlice window = nine(48, 48, 8, 8, 8, 8);
        assertTrue(AWSprites.sliceable(window, 300, 200));
        assertTrue(AWSprites.sliceable(window, 3, 3));
    }

    @Test
    void aSliverIsStretched() {
        GuiSpriteScaling.NineSlice fill = nine(8, 6, 1, 1, 1, 1);
        assertFalse(AWSprites.sliceable(fill, 1, 4), "one pixel across halves its borders to nought");
        assertFalse(AWSprites.sliceable(fill, 40, 1), "one pixel down halves its borders to nought");
        assertTrue(AWSprites.sliceable(fill, 1, 6), "at its own height it is cut only across, which is safe");
    }

    @Test
    void aBorderOfNoughtIsStretchedUnlessDrawnAtItsOwnSize() {
        GuiSpriteScaling.NineSlice strip = nine(24, 24, 3, 0, 0, 0);
        assertFalse(AWSprites.sliceable(strip, 100, 300));
        assertTrue(AWSprites.sliceable(strip, 24, 300));
    }
}
