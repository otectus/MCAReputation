package dev.otectus.mcareputation.event;

import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies post-mitigation assault detection (MR-001) and vanilla zombie-villager cure qualification
 * (MR-009) without a live game server.
 */
class DamageHookTest {

    @BeforeEach
    void reset() {
        AssaultTracker.clear();
    }

    /** MR-001: Forge assault hook must listen to post-mitigation LivingDamageEvent, not LivingHurtEvent. */
    @Test
    void assaultHookListensToPostMitigationLivingDamageEvent() throws Exception {
        Method hook = ReputationGameplayEvents.class.getMethod("onLivingHurt", LivingDamageEvent.class);
        assertEquals(LivingDamageEvent.class, hook.getParameterTypes()[0]);
        for (Method method : ReputationGameplayEvents.class.getDeclaredMethods()) {
            for (Class<?> param : method.getParameterTypes()) {
                assertNotEquals(LivingHurtEvent.class, param,
                        "ReputationGameplayEvents must not subscribe to pre-mitigation LivingHurtEvent");
            }
        }
    }

    /** A swing that cost no health is never a deed, whatever the threshold is set to. */
    @Test
    void zeroDamageIsNeverRecordable() {
        assertFalse(ReputationGameplayEvents.isRecordableAssault(0.0F, 1.0D));
        assertFalse(ReputationGameplayEvents.isRecordableAssault(0.0F, 0.0D));
        assertFalse(ReputationGameplayEvents.isEffectiveHit(0.0F));
    }

    /** Chip damage under {@code minimumIncidentDamage} is ignored for assault, but opens self-defence. */
    @Test
    void subThresholdDamageIsRejected() {
        assertFalse(ReputationGameplayEvents.isRecordableAssault(0.5F, 1.0D));
        assertFalse(ReputationGameplayEvents.isRecordableAssault(0.99F, 1.0D));
        assertTrue(ReputationGameplayEvents.isEffectiveHit(0.5F));
    }

    /** The threshold is inclusive, and anything above it qualifies. */
    @Test
    void thresholdAndAboveAreRecordable() {
        assertTrue(ReputationGameplayEvents.isRecordableAssault(1.0F, 1.0D));
        assertTrue(ReputationGameplayEvents.isRecordableAssault(4.0F, 1.0D));
        assertTrue(ReputationGameplayEvents.isRecordableAssault(0.25F, 0.25D));
    }

    /** Self-defence window bounds the remembered hit. */
    @Test
    void selfDefenceWindowBoundsTheRememberedHit() {
        UUID villager = UUID.randomUUID();
        UUID player = UUID.randomUUID();

        AssaultTracker.recordVillagerHitPlayer(villager, player, 1_000L);

        assertTrue(AssaultTracker.villagerStruckFirst(villager, player, 1_000L, 100));
        assertTrue(AssaultTracker.villagerStruckFirst(villager, player, 1_100L, 100));
        assertFalse(AssaultTracker.villagerStruckFirst(villager, player, 1_101L, 100));
        assertFalse(AssaultTracker.villagerStruckFirst(villager, player, 900L, 100));
        assertFalse(AssaultTracker.villagerStruckFirst(villager, player, 1_000L, 0));
        assertFalse(AssaultTracker.villagerStruckFirst(UUID.randomUUID(), player, 1_000L, 100));
    }

    /** Stale pairs are dropped by sweep. */
    @Test
    void sweepDropsEntriesOutsideTheWindow() {
        UUID villager = UUID.randomUUID();
        UUID player = UUID.randomUUID();

        AssaultTracker.recordVillagerHitPlayer(villager, player, 1_000L);
        assertEquals(1, AssaultTracker.size());

        AssaultTracker.sweep(1_050L, 100);
        assertEquals(1, AssaultTracker.size());

        AssaultTracker.sweep(2_000L, 100);
        assertEquals(0, AssaultTracker.size());
    }

    /** MR-009: Vanilla Villager outcome qualifies when MCA is available and entity is not hostile. */
    @Test
    void qualifyingCureOutcomeHandlesVanillaVillagerAndExcludesHostiles() {
        assertTrue(ReputationDeedEvents.isQualifyingCureOutcome(true, false, false, true));
        assertTrue(ReputationDeedEvents.isQualifyingCureOutcome(false, false, true, true));
        assertFalse(ReputationDeedEvents.isQualifyingCureOutcome(false, false, true, false),
                "without MCA available, a vanilla villager cure cannot belong to an MCA village");
        assertFalse(ReputationDeedEvents.isQualifyingCureOutcome(true, true, false, true),
                "hostile mobcompat entities must never grant villager cure reputation");
        assertFalse(ReputationDeedEvents.isQualifyingCureOutcome(false, true, true, true));
        assertFalse(ReputationDeedEvents.isQualifyingCureOutcome(false, false, false, true));
    }
}
