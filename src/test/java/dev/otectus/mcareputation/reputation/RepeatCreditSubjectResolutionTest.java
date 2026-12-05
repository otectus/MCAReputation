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
}
