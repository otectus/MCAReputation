package dev.otectus.mcareputation.client;

import dev.otectus.mcareputation.McaReputationConfig.ButtonCorner;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies Standing button placement on MCA's interaction screen avoids colliding with existing
 * buttons (XM-010) and client interaction hint handling across EntityInteractSpecific /
 * EntityInteract (XM-002).
 */
class StandingButtonLayoutTest {

    @AfterEach
    void tearDown() {
        ReputationClient.clearInteractionHint();
    }

    private static boolean overlaps(int[] a, int w, int h, int[] rect) {
        return a[0] < rect[0] + rect[2] && a[0] + w > rect[0]
                && a[1] < rect[1] + rect[3] && a[1] + h > rect[1];
    }

    @Test
    void movesUpAlongBottomLeftEdgeWhenCornerIsOccupied() {
        List<int[]> occupied = List.of(new int[] {4, 248, 70, 18});
        int[] placed = ReputationClient.resolveButtonPosition(ButtonCorner.BOTTOM_LEFT,
                480, 270, 70, 18, 4, occupied);
        assertArrayEquals(new int[] {4, 228}, placed);
    }

    @Test
    void stacksAboveCrimePrisonButtonAndShiftsHorizontallyWhenColumnReachesHalfHeight() {
        List<int[]> prisonOnly = List.of(new int[] {4, 248, 108, 18});
        int[] abovePrison = ReputationClient.resolveButtonPosition(ButtonCorner.BOTTOM_LEFT,
                480, 270, 70, 18, 4, prisonOnly);
        assertArrayEquals(new int[] {4, 228}, abovePrison);
        assertFalse(overlaps(abovePrison, 70, 18, prisonOnly.get(0)));

        List<int[]> fullColumn = List.of(
                new int[] {4, 248, 70, 18},
                new int[] {4, 228, 70, 18},
                new int[] {4, 208, 70, 18},
                new int[] {4, 188, 70, 18},
                new int[] {4, 168, 70, 18},
                new int[] {4, 148, 70, 18},
                new int[] {4, 128, 70, 18});
        int[] shifted = ReputationClient.resolveButtonPosition(ButtonCorner.BOTTOM_LEFT,
                480, 270, 70, 18, 4, fullColumn);
        assertArrayEquals(new int[] {78, 248}, shifted);
        for (int[] rect : fullColumn) {
            assertFalse(overlaps(shifted, 70, 18, rect));
        }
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

    @Test
    void buttonLayoutStateOnlyRequestsRelayoutWhenFingerprintChanges() {
        ReputationClient.ButtonLayoutState state = new ReputationClient.ButtonLayoutState(
                null, 5, 480, 270, ButtonCorner.BOTTOM_LEFT);
        assertFalse(state.needsRelayout(true, 5, 480, 270, ButtonCorner.BOTTOM_LEFT));
        assertTrue(state.needsRelayout(false, 5, 480, 270, ButtonCorner.BOTTOM_LEFT));
        assertTrue(state.needsRelayout(true, 6, 480, 270, ButtonCorner.BOTTOM_LEFT));
        assertTrue(state.needsRelayout(true, 5, 640, 270, ButtonCorner.BOTTOM_LEFT));
        assertTrue(state.needsRelayout(true, 5, 480, 360, ButtonCorner.BOTTOM_LEFT));
        assertTrue(state.needsRelayout(true, 5, 480, 270, ButtonCorner.BOTTOM_RIGHT));

        state.markUpdated(6, 480, 270, ButtonCorner.BOTTOM_LEFT);
        assertFalse(state.needsRelayout(true, 6, 480, 270, ButtonCorner.BOTTOM_LEFT));
    }

    /** XM-002: NeoForge ReputationClient must listen to EntityInteractSpecific and dedupe within 1 tick. */
    @Test
    void entityInteractSpecificSubscriberExistsAndDeduplicatesWithinOneTick() throws Exception {
        Method specific = ReputationClient.class.getMethod("onEntityInteractSpecific",
                PlayerInteractEvent.EntityInteractSpecific.class);
        assertNotNull(specific);

        UUID player = UUID.randomUUID();
        assertTrue(ReputationClient.recordInteractionHint(player, 42, InteractionHand.MAIN_HAND, 100L));
        assertEquals(42, ReputationClient.contextEntityIdForTest(100L));

        assertFalse(ReputationClient.recordInteractionHint(player, 42, InteractionHand.MAIN_HAND, 100L));
        assertFalse(ReputationClient.recordInteractionHint(player, 42, InteractionHand.MAIN_HAND, 101L));

        assertTrue(ReputationClient.recordInteractionHint(player, 99, InteractionHand.MAIN_HAND, 101L));
        assertEquals(99, ReputationClient.contextEntityIdForTest(101L));
        assertTrue(ReputationClient.recordInteractionHint(player, 99, InteractionHand.MAIN_HAND, 103L));

        ReputationClient.clearInteractionHint();
        assertEquals(0, ReputationClient.contextEntityIdForTest(103L));
    }
}
