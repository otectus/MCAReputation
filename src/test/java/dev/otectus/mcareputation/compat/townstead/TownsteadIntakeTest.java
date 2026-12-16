package dev.otectus.mcareputation.compat.townstead;

import dev.otectus.mcareputation.TestFixtures;
import dev.otectus.mcareputation.api.DeliveryOutcome;
import dev.otectus.mcareputation.api.ReceiptOutcome;
import dev.otectus.mcareputation.api.ReceiptView;
import dev.otectus.mcareputation.api.ReputationRequest;
import dev.otectus.mcareputation.api.ReputationResult;
import dev.otectus.mcareputation.api.ResolutionResult;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The intake tally behind {@code debug townstead}: every Townstead write is classified by its full
 * answer, nothing else is counted, the tally is bounded, and nothing in it changes an answer.
 */
class TownsteadIntakeTest {

    private static final ResourceLocation TOWNSTEAD = ResourceLocation.fromNamespaceAndPath("townstead", "deeds");
    private static final ResourceLocation RAISED = ResourceLocation.fromNamespaceAndPath("townstead", "building_raised");

    @AfterEach
    void clear() {
        TownsteadIntake.clear();
    }

    private static ReputationRequest request(ResourceLocation source) {
        return new ReputationRequest(null, TestFixtures.PLAYER_A, TestFixtures.OVERWORLD_3, RAISED, source,
                Optional.of("minecraft:overworld/3:12:bakery"), OptionalInt.empty(), Optional.empty(),
                java.util.List.of(), Set.of(), Map.of(), 100L);
    }

    private static ReputationResult applied(int delta) {
        return ReputationResult.applied(UUID.randomUUID(), TestFixtures.OVERWORLD_3, 0, delta, delta,
                "stranger", "stranger", false);
    }

    @Test
    void theAnswerIsHandedBackUnchanged() {
        ReputationResult result = applied(6);
        assertSame(result, TownsteadIntake.deed(request(TOWNSTEAD), result, false));
        DeliveryOutcome outcome = DeliveryOutcome.of(ReceiptOutcome.APPLIED, result);
        assertSame(outcome, TownsteadIntake.delivery(request(TOWNSTEAD), outcome, false));
    }

    @Test
    void otherNamespacesAreNotCounted() {
        TownsteadIntake.deed(request(ResourceLocation.fromNamespaceAndPath("mcaquests", "quests")), applied(4), false);
        TownsteadIntake.resolution(null, TestFixtures.SOURCE, TestFixtures.OVERWORLD_3,
                ResolutionResult.notApplied(ResolutionResult.Reason.NOT_FOUND), false);
        assertEquals(0, TownsteadIntake.snapshot().deedTotal());
        assertEquals(0, TownsteadIntake.snapshot().resolutionTotal());
    }

    @Test
    void plainResultsAreClassifiedByReasonAndTheSwitchWins() {
        assertEquals(TownsteadIntake.Outcome.APPLIED,
                TownsteadIntake.classify(ReputationResult.Reason.APPLIED, false));
        assertEquals(TownsteadIntake.Outcome.DUPLICATE,
                TownsteadIntake.classify(ReputationResult.Reason.DUPLICATE, false));
        assertEquals(TownsteadIntake.Outcome.ACCEPTED_NO_PUBLIC,
                TownsteadIntake.classify(ReputationResult.Reason.UNWITNESSED, false));
        assertEquals(TownsteadIntake.Outcome.DISABLED,
                TownsteadIntake.classify(ReputationResult.Reason.DISABLED, false));
        assertEquals(TownsteadIntake.Outcome.SUPPRESSED,
                TownsteadIntake.classify(ReputationResult.Reason.DISABLED, true),
                "a refusal by enableTownsteadIntegration is told apart from the mod being off");
        assertEquals(TownsteadIntake.Outcome.CAPACITY,
                TownsteadIntake.classify(ReputationResult.Reason.CAPACITY, false));
        assertEquals(TownsteadIntake.Outcome.INVALID,
                TownsteadIntake.classify(ReputationResult.Reason.UNKNOWN_INCIDENT, false));
        assertEquals(TownsteadIntake.Outcome.FAILED,
                TownsteadIntake.classify(ReputationResult.Reason.ERROR, false));
    }

    @Test
    void aContainedFailureIsNotMistakenForATerminalRejection() {
        DeliveryOutcome contained = DeliveryOutcome.of(ReceiptOutcome.REFUSED_INVALID,
                ReputationResult.rejected(ReputationResult.Reason.ERROR, TestFixtures.OVERWORLD_3));
        assertEquals(TownsteadIntake.Outcome.FAILED, TownsteadIntake.classify(contained, false),
                "REFUSED_INVALID + ERROR with no receipt stored is a failure, not a verdict");

        ReceiptView stored = new ReceiptView("townstead", TestFixtures.PLAYER_A, TestFixtures.OVERWORLD_3, "k",
                ReceiptOutcome.REFUSED_INVALID, Optional.empty(), 100L, 100L);
        DeliveryOutcome rejected = DeliveryOutcome.of(ReceiptOutcome.REFUSED_INVALID,
                ReputationResult.rejected(ReputationResult.Reason.INVALID, TestFixtures.OVERWORLD_3), stored);
        assertEquals(TownsteadIntake.Outcome.INVALID, TownsteadIntake.classify(rejected, false));

        assertEquals(TownsteadIntake.Outcome.CAPACITY, TownsteadIntake.classify(DeliveryOutcome.of(
                ReceiptOutcome.REFUSED_CAPACITY, ReputationResult.rejected(ReputationResult.Reason.CAPACITY,
                        TestFixtures.OVERWORLD_3)), false));
        assertEquals(TownsteadIntake.Outcome.DUPLICATE, TownsteadIntake.classify(DeliveryOutcome.of(
                ReceiptOutcome.DUPLICATE, ReputationResult.rejected(ReputationResult.Reason.DUPLICATE,
                        TestFixtures.OVERWORLD_3)), false));
    }

    @Test
    void resolutionsAreCountedApart() {
        TownsteadIntake.resolution(null, TOWNSTEAD, TestFixtures.OVERWORLD_3,
                ResolutionResult.notApplied(ResolutionResult.Reason.DISABLED), true);
        TownsteadIntake.resolution(null, TOWNSTEAD, TestFixtures.OVERWORLD_3,
                ResolutionResult.notApplied(ResolutionResult.Reason.NOT_STRONGER), false);

        TownsteadIntake.Snapshot snapshot = TownsteadIntake.snapshot();
        assertEquals(2, snapshot.resolutionTotal());
        assertEquals(0, snapshot.deedTotal());
        assertEquals(1L, snapshot.resolutions().get(TownsteadIntake.Outcome.SUPPRESSED));
        assertEquals(1L, snapshot.resolutions().get(TownsteadIntake.Outcome.DUPLICATE));
    }

    @Test
    void lastAcceptedAndLastRefusedAreKeptAndDuplicatesAreNeither() {
        TownsteadIntake.deed(request(TOWNSTEAD), applied(6), false);
        TownsteadIntake.deed(request(TOWNSTEAD),
                ReputationResult.rejected(ReputationResult.Reason.DISABLED, TestFixtures.OVERWORLD_3), true);
        TownsteadIntake.deed(request(TOWNSTEAD),
                ReputationResult.rejected(ReputationResult.Reason.DUPLICATE, TestFixtures.OVERWORLD_3), false);

        TownsteadIntake.Snapshot snapshot = TownsteadIntake.snapshot();
        assertEquals(3, snapshot.deedTotal());
        assertEquals(TownsteadIntake.Outcome.APPLIED, snapshot.lastAccepted().orElseThrow().outcome());
        assertEquals(6, snapshot.lastAccepted().orElseThrow().appliedDelta());
        assertEquals(TownsteadIntake.Outcome.SUPPRESSED, snapshot.lastRefused().orElseThrow().outcome());
        assertEquals(Optional.of(RAISED), snapshot.lastAccepted().orElseThrow().type());
    }

    @Test
    void theTallyIsBoundedAndClearedWithTheWorld() {
        for (int i = 0; i < TownsteadIntake.MAX_SAMPLES * 4; i++) {
            TownsteadIntake.deed(request(TOWNSTEAD), applied(1), false);
        }
        TownsteadIntake.Snapshot snapshot = TownsteadIntake.snapshot();
        assertEquals(TownsteadIntake.MAX_SAMPLES * 4L, snapshot.deedTotal());
        assertEquals(TownsteadIntake.MAX_SAMPLES, snapshot.recent().size(), "only the last few samples are held");

        TownsteadIntake.clear();
        TownsteadIntake.Snapshot cleared = TownsteadIntake.snapshot();
        assertEquals(0, cleared.deedTotal());
        assertTrue(cleared.lastAccepted().isEmpty());
        assertTrue(cleared.recent().isEmpty());
    }
}
