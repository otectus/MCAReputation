package dev.otectus.mcareputation.community;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies MR-002 cross-dimension home village resolution precedence when MCA 7.8.5's
 * {@code Residency#getHomeVillage()} returns empty outside the villager's home dimension.
 */
class CrossDimensionCommunityTest {

    private static final ResourceLocation OVERWORLD =
            ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");
    private static final ResourceLocation NETHER =
            ResourceLocation.fromNamespaceAndPath("minecraft", "the_nether");
    private static final CommunityKey OVERWORLD_HOME = new CommunityKey(OVERWORLD, 7);
    private static final CommunityKey OVERWORLD_BED = new CommunityKey(OVERWORLD, 9);
    private static final CommunityKey NETHER_NEAREST = new CommunityKey(NETHER, 2);

    @Test
    void persistedCrossDimensionHomeWinsOverBedAndNearestFallbacks() {
        Optional<CommunityKey> resolved = CommunityResolver.resolveCrossDimensionKey(
                NETHER, OVERWORLD, 7, true, OVERWORLD_BED, NETHER_NEAREST);
        assertEquals(Optional.of(OVERWORLD_HOME), resolved);
    }

    @Test
    void bedInOtherDimensionWinsWhenPersistedHomeVillageNoLongerExists() {
        Optional<CommunityKey> resolved = CommunityResolver.resolveCrossDimensionKey(
                NETHER, OVERWORLD, 7, false, OVERWORLD_BED, NETHER_NEAREST);
        assertEquals(Optional.of(OVERWORLD_BED), resolved);
    }

    @Test
    void sameDimensionBedFallbackDoesNotOverrideNearestFallback() {
        CommunityKey sameDimBed = new CommunityKey(NETHER, 5);
        Optional<CommunityKey> resolved = CommunityResolver.resolveCrossDimensionKey(
                NETHER, OVERWORLD, -1, false, sameDimBed, NETHER_NEAREST);
        assertEquals(Optional.of(NETHER_NEAREST), resolved);
    }

    @Test
    void returnsEmptyWhenNoCrossDimHomeOrFallbackExists() {
        Optional<CommunityKey> resolved = CommunityResolver.resolveCrossDimensionKey(
                NETHER, null, -1, false, null, null);
        assertTrue(resolved.isEmpty());
    }
}
