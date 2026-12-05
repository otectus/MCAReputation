package dev.otectus.mcareputation.client;

import dev.otectus.mcareputation.McaReputationConfig.ButtonCorner;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Verifies Standing button placement on MCA's interaction screen avoids colliding with existing buttons.
 */
class StandingButtonLayoutTest {

    private static boolean overlaps(int[] a, int w, int h, int[] rect) {
        return a[0] < rect[0] + rect[2] && a[0] + w > rect[0]
                && a[1] < rect[1] + rect[3] && a[1] + h > rect[1];
    }

    @Test
    void movesUpAlongBottomLeftEdgeWhenCornerIsOccupied() {
        List<int[]> occupied = List.of(new int[] {4, 248, 70, 18});
        int[] placed = ReputationClient.resolveButtonPosition(ButtonCorner.BOTTOM_LEFT,
                480, 270, 70, 18, 4, occupied);
        assertArrayEquals(new int[] {4, 226}, placed);
    }

    @Test
    void fallsBackToFreeCornerWhenPreferredEdgeIsCrowded() {
        List<int[]> occupied = List.of(
                new int[] {4, 248, 70, 18},
                new int[] {4, 226, 70, 18},
                new int[] {4, 204, 70, 18},
                new int[] {4, 182, 70, 18},
                new int[] {4, 160, 70, 18},
                new int[] {78, 248, 70, 18},
                new int[] {152, 248, 70, 18});
        int[] placed = ReputationClient.resolveButtonPosition(ButtonCorner.BOTTOM_LEFT,
                480, 270, 70, 18, 4, occupied);
        for (int[] rect : occupied) {
            assertFalse(overlaps(placed, 70, 18, rect));
        }
        assertArrayEquals(new int[] {4, 4}, placed);
    }
}
