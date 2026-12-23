package dev.otectus.mcareputation.reputation;

import dev.otectus.mcareputation.McaReputationConfig;
import dev.otectus.mcareputation.TestFixtures;
import dev.otectus.mcareputation.api.ReputationRequest;
import dev.otectus.mcareputation.api.ReputationResult;
import dev.otectus.mcareputation.community.CommunityKey;
import dev.otectus.mcareputation.credit.CreditDecision;
import dev.otectus.mcareputation.credit.CreditPolicy;
import dev.otectus.mcareputation.incident.DecayPolicy;
import dev.otectus.mcareputation.incident.IncidentRecord;
import dev.otectus.mcareputation.incident.IncidentRegistry;
import dev.otectus.mcareputation.incident.IncidentSubject;
import dev.otectus.mcareputation.incident.IncidentVisibility;
import dev.otectus.mcareputation.profile.ProfileRegistryBundle;
import dev.otectus.mcareputation.state.CreditWindowTrackers;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies 0.6.5 repeat-credit subject resolution, first-deed allowance on brand-new records,
 * role-family synonyms, and {@code PLAYER_GLOBAL} scope accounting across multiple communities.
 */
class RepeatCreditSubjectResolutionTest {

    private final TestServiceContext ctx = new TestServiceContext();

    @AfterEach
    void tearDown() {
        IncidentRegistry.replaceAll(Map.of());
        ProfileRegistryBundle.clear();
        McaReputationConfig.TestOverrides.reset();
    }

    private ReputationResult recordDeed(CommunityKey community, String dedupeKey,
                                        List<IncidentSubject> subjects, long tick) {
        ctx.gameTime = Math.max(ctx.gameTime, tick);
        ReputationRequest request = new ReputationRequest(null, TestFixtures.PLAYER_A, community,
                TestFixtures.ASSAULT, TestFixtures.SOURCE, Optional.of(dedupeKey), OptionalInt.empty(),
                Optional.empty(), subjects, Set.of(), Map.of(), tick);
        return ReputationService.recordWith(ctx, request);
    }

    private CreditDecision decisionOf(CommunityKey community, int index) {
        return ctx.data.player(TestFixtures.PLAYER_A).orElseThrow()
                .community(community).orElseThrow()
                .incidentsNewestFirst().get(index)
                .profileEvidence().orElseThrow()
                .credit();
    }

    @Test
    void firstEverDeedUnderSubjectLimitGetsFullCreditWithoutSubjectMissing() {
        IncidentRegistry.replaceAll(Map.of(TestFixtures.ASSAULT,
                TestFixtures.definition(10, IncidentVisibility.VILLAGE, DecayPolicy.NONE, TestFixtures.PROFILE)));
        TestFixtures.publishProfile(TestFixtures.profile(TestFixtures.CREDIT_POLICY),
                TestFixtures.creditPolicyWithSubject(), Map.of(TestFixtures.FACET, TestFixtures.facet()));

        ReputationResult result = recordDeed(TestFixtures.OVERWORLD_3, "first:beneficiary",
                List.of(IncidentSubject.villager(TestFixtures.VILLAGER_1, "Anna", "beneficiary")), 10L);
        assertTrue(result.applied());
        CreditDecision decision = decisionOf(TestFixtures.OVERWORLD_3, 0);
        assertEquals(CreditDecision.Reason.FULL_CREDIT, decision.reason());
        assertEquals(10_000, decision.effectiveBp());
        assertEquals(0, decision.subjectOrdinal());
    }

    @Test
    void roleSynonymsResolveAgainstBeneficiaryAndClientSubjectLimits() {
        IncidentRegistry.replaceAll(Map.of(TestFixtures.ASSAULT,
                TestFixtures.definition(10, IncidentVisibility.VILLAGE, DecayPolicy.NONE, TestFixtures.PROFILE)));
        TestFixtures.publishProfile(TestFixtures.profile(TestFixtures.CREDIT_POLICY),
                TestFixtures.creditPolicyWithSubject(), Map.of(TestFixtures.FACET, TestFixtures.facet()));

        // "rescued" synonym maps to "beneficiary" on first deed (100%) and second deed on same villager (50%)
        assertTrue(recordDeed(TestFixtures.OVERWORLD_3, "syn:1",
                List.of(IncidentSubject.villager(TestFixtures.VILLAGER_1, "Anna", "rescued")), 10L).applied());
        assertEquals(10_000, decisionOf(TestFixtures.OVERWORLD_3, 0).effectiveBp());

        assertTrue(recordDeed(TestFixtures.OVERWORLD_3, "syn:2",
                List.of(IncidentSubject.villager(TestFixtures.VILLAGER_1, "Anna", "subject")), 20L).applied());
        CreditDecision second = decisionOf(TestFixtures.OVERWORLD_3, 0);
        assertEquals(5_000, second.effectiveBp());
        assertEquals(CreditDecision.Reason.SUBJECT_CEILING, second.reason());

        // Missing UUID still falls back to SUBJECT_MISSING
        assertTrue(recordDeed(TestFixtures.OVERWORLD_3, "syn:missing",
                List.of(IncidentSubject.villager(null, "Nameless", "beneficiary")), 30L).applied());
        CreditDecision missing = decisionOf(TestFixtures.OVERWORLD_3, 0);
        assertEquals(0, missing.effectiveBp());
        assertEquals(CreditDecision.Reason.SUBJECT_MISSING, missing.reason());

        // Switch policy role to "client" and verify "giver" maps into it cleanly
        CreditPolicy clientPolicy = new CreditPolicy(TestFixtures.CREDIT_GROUP, 14 * TestFixtures.DAY,
                List.of(10_000, 10_000, 5_000, 0), 0, CreditPolicy.Scope.PLAYER_COMMUNITY,
                Optional.of(new CreditPolicy.SubjectLimit("client", List.of(10_000, 5_000, 0), 0)));
        TestFixtures.publishProfile(TestFixtures.profile(TestFixtures.CREDIT_POLICY),
                clientPolicy, Map.of(TestFixtures.FACET, TestFixtures.facet()));

        UUID clientId = UUID.fromString("00000000-0000-0000-0000-000000000099");
        assertTrue(recordDeed(TestFixtures.NETHER_3, "client:1",
                List.of(IncidentSubject.villager(clientId, "Mayor", "giver")), 40L).applied());
        assertEquals(10_000, decisionOf(TestFixtures.NETHER_3, 0).effectiveBp());
        assertTrue(recordDeed(TestFixtures.NETHER_3, "client:2",
                List.of(IncidentSubject.villager(clientId, "Mayor", "client")), 50L).applied());
        assertEquals(5_000, decisionOf(TestFixtures.NETHER_3, 0).effectiveBp());
    }

    @Test
    void playerGlobalScopeCountsAcrossCommunitiesWithoutStagingMismatch() {
        IncidentRegistry.replaceAll(Map.of(TestFixtures.ASSAULT,
                TestFixtures.definition(10, IncidentVisibility.VILLAGE, DecayPolicy.NONE, TestFixtures.PROFILE)));
        CreditPolicy globalPolicy = new CreditPolicy(
                new ResourceLocation("mcareputation", "global_test"),
                14 * TestFixtures.DAY,
                List.of(10_000, 5_000, 2_500, 0), 0,
                CreditPolicy.Scope.PLAYER_GLOBAL,
                Optional.of(new CreditPolicy.SubjectLimit("beneficiary", List.of(10_000, 5_000, 0), 0)));
        TestFixtures.publishProfile(TestFixtures.profile(TestFixtures.CREDIT_POLICY),
                globalPolicy, Map.of(TestFixtures.FACET, TestFixtures.facet()));

        assertTrue(recordDeed(TestFixtures.OVERWORLD_3, "global:1",
                List.of(IncidentSubject.villager(TestFixtures.VILLAGER_1, "Anna", "beneficiary")), 10L).applied());
        CreditDecision first = decisionOf(TestFixtures.OVERWORLD_3, 0);
        assertEquals(10_000, first.effectiveBp());
        assertEquals(0, first.groupOrdinal());

        // Second deed in a brand-new second community must see groupOrdinal == 1 from community 1
        assertTrue(recordDeed(TestFixtures.NETHER_3, "global:2",
                List.of(IncidentSubject.villager(TestFixtures.VILLAGER_2, "Bram", "beneficiary")), 20L).applied());
        CreditDecision second = decisionOf(TestFixtures.NETHER_3, 0);
        assertEquals(5_000, second.effectiveBp());
        assertEquals(1, second.groupOrdinal());
        assertEquals(CreditDecision.Reason.GROUP_SCHEDULE, second.reason());
    }

    /** MR-008: peek() and consume() must agree on overflow after all saturated windows expire. */
    @Test
    void peekAndConsumeAgreeAfterOverflowOnceWindowsExpire() {
        CreditWindowTrackers trackers = ctx.data.getOrCreatePlayer(TestFixtures.PLAYER_B)
                .getOrCreate(TestFixtures.OVERWORLD_7).creditTrackers();
        long window = 1_000L;
        for (int i = 0; i <= ReputationBounds.MAX_CREDIT_GROUP_TRACKERS; i++) {
            trackers.consume(new ResourceLocation("mcareputation", "grp_" + i),
                    window, Optional.empty(), false, 100L);
        }
        assertTrue(trackers.isOverflowing(), "exceeding MAX_CREDIT_GROUP_TRACKERS latches overflow");

        // Still inside the live window -> peek reports overflow.
        ResourceLocation fresh = new ResourceLocation("mcareputation", "fresh_group");
        CreditWindowTrackers.CreditWindow livePeek = trackers.peek(fresh, Optional.empty(), false, 500L);
        assertTrue(livePeek.capacityOverflow());

        // Past window expiry -> live count is 0, so peek() and consume() must both clear overflow!
        long afterExpiry = 2_000L;
        CreditWindowTrackers.CreditWindow expiredPeek = trackers.peek(fresh, Optional.empty(), false, afterExpiry);
        assertFalse(expiredPeek.capacityOverflow(),
                "peek must not report overflow once all groups have expired at now");
        CreditWindowTrackers.CreditWindow consumed = trackers.consume(fresh, window, Optional.empty(),
                false, afterExpiry);
        assertEquals(expiredPeek, consumed,
                "staging peek() and commit consume() must agree so no staging mismatch occurs");
        assertFalse(trackers.isOverflowing());
    }

    /** MR-008: Expired overflow in Community A must not poison PLAYER_GLOBAL credit in Community B. */
    @Test
    void expiredOverflowInCommunityADoesNotPoisonPlayerGlobalInCommunityB() {
        IncidentRegistry.replaceAll(Map.of(TestFixtures.ASSAULT,
                TestFixtures.definition(10, IncidentVisibility.VILLAGE, DecayPolicy.NONE, TestFixtures.PROFILE)));
        CreditPolicy globalPolicy = new CreditPolicy(
                new ResourceLocation("mcareputation", "global_overflow_test"),
                1_000L,
                List.of(10_000, 5_000, 0), 0,
                CreditPolicy.Scope.PLAYER_GLOBAL,
                Optional.empty());
        TestFixtures.publishProfile(TestFixtures.profile(TestFixtures.CREDIT_POLICY),
                globalPolicy, Map.of(TestFixtures.FACET, TestFixtures.facet()));

        // Saturate Community A past MAX_CREDIT_GROUP_TRACKERS at t = 100, then leave it untouched.
        CreditWindowTrackers communityA = ctx.data.getOrCreatePlayer(TestFixtures.PLAYER_A)
                .getOrCreate(TestFixtures.OVERWORLD_3).creditTrackers();
        for (int i = 0; i <= ReputationBounds.MAX_CREDIT_GROUP_TRACKERS; i++) {
            communityA.consume(new ResourceLocation("mcareputation", "sat_" + i),
                    1_000L, Optional.empty(), false, 100L);
        }
        assertTrue(communityA.isOverflowing());

        // At t = 2_000 (after all of Community A's windows expired), record in Community B.
        ReputationResult result = recordDeed(TestFixtures.NETHER_3, "global:after-expiry", List.of(), 2_000L);
        assertTrue(result.applied());
        CreditDecision decision = decisionOf(TestFixtures.NETHER_3, 0);
        assertEquals(CreditDecision.Reason.FULL_CREDIT, decision.reason(),
                "expired overflow in an unreconciled community must not suppress PLAYER_GLOBAL credit");
        assertEquals(10_000, decision.effectiveBp());
    }
}
