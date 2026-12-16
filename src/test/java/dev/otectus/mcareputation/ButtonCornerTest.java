package dev.otectus.mcareputation;

import dev.otectus.mcareputation.McaReputationConfig.ButtonCorner;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/** The Standing button's corner on MCA's interaction screen (0.6.3: bottom-left by default). */
class ButtonCornerTest {

    @Test
    void eachCornerKeepsTheMarginFromItsEdges() {
        assertArrayEquals(new int[] {4, 4}, ButtonCorner.TOP_LEFT.place(480, 270, 70, 18, 4));
        assertArrayEquals(new int[] {406, 4}, ButtonCorner.TOP_RIGHT.place(480, 270, 70, 18, 4));
        assertArrayEquals(new int[] {4, 248}, ButtonCorner.BOTTOM_LEFT.place(480, 270, 70, 18, 4));
        assertArrayEquals(new int[] {406, 248}, ButtonCorner.BOTTOM_RIGHT.place(480, 270, 70, 18, 4));
    }

    @Test
    void aScreenTooSmallNeverPushesTheButtonOffTheTopOrLeft() {
        assertArrayEquals(new int[] {0, 0}, ButtonCorner.BOTTOM_RIGHT.place(40, 10, 70, 18, 4));
    }
}
