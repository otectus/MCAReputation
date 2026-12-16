package dev.otectus.mcareputation.api;

import dev.otectus.mcareputation.McaReputationConfig;
import dev.otectus.mcareputation.TestFixtures;
import dev.otectus.mcareputation.incident.BuiltinIncidents;
import dev.otectus.mcareputation.incident.IncidentStatus;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * §23's integration toggles, wired for real: {@code enableQuestsIntegration} and
 * {@code enableConversationsIntegration} were documented for a full version while having zero call
 * sites, so switching them off did nothing. They now gate the API surface each companion uses.
 */
class McaReputationApiTest {

    @AfterEach
    void tearDown() {
        McaReputationConfig.TestOverrides.reset();
        dev.otectus.mcareputation.compat.townstead.TownsteadIntake.clear();
    }

    private static ReputationRequest requestFrom(net.minecraft.resources.ResourceLocation source) {
        return new ReputationRequest(null, TestFixtures.PLAYER_A, TestFixtures.OVERWORLD_3,
                TestFixtures.ASSAULT, source, Optional.empty(), OptionalInt.empty(), Optional.empty(),
                List.of(), Set.of(), Map.of(), 0L);
    }

    @Test
    void aDisabledQuestsIntegrationRefusesQuestsSourcedWrites() {
        McaReputationConfig.TestOverrides.questsIntegration = false;
        ReputationResult record = McaReputationApi.record(requestFrom(BuiltinIncidents.SOURCE_QUESTS));
        assertFalse(record.applied());
        assertEquals(ReputationResult.Reason.DISABLED, record.reason());

        ResolutionResult resolve = McaReputationApi.resolve(null, TestFixtures.PLAYER_A,
                TestFixtures.OVERWORLD_3, java.util.UUID.randomUUID(), IncidentStatus.ATONED,
                BuiltinIncidents.SOURCE_QUESTS);
        assertEquals(ResolutionResult.Reason.DISABLED, resolve.reason());
    }

    @Test
    void aDisabledConversationsIntegrationRefusesConversationsSourcedWrites() {
        McaReputationConfig.TestOverrides.conversationsIntegration = false;
        ReputationResult record =
                McaReputationApi.record(requestFrom(BuiltinIncidents.SOURCE_CONVERSATIONS));
        assertEquals(ReputationResult.Reason.DISABLED, record.reason());
    }

    @Test
    void aDisabledConversationsIntegrationServesNeutralReads() {
        McaReputationConfig.TestOverrides.conversationsIntegration = false;
        assertEquals(0, McaReputationApi.getCheckBias(null, TestFixtures.PLAYER_A,
                TestFixtures.OVERWORLD_3, "trust"), "authored disabled-context fallbacks must fire");
        assertFalse(McaReputationApi.matches(null, TestFixtures.PLAYER_A, TestFixtures.OVERWORLD_3,
                ReputationQuery.builder().minTier("friend").build()));
        assertTrue(McaReputationApi.gossipCandidate(null, TestFixtures.PLAYER_A,
                TestFixtures.OVERWORLD_3, java.util.UUID.randomUUID(), "Ada").isEmpty());
    }

    @Test
    void aDisabledKingdomsIntegrationRefusesKingdomsSourcedWritesUnderEitherLoaderId() {
        McaReputationConfig.TestOverrides.kingdomsIntegration = false;
        for (String namespace : List.of("mcakingdoms", "ultima_kingdoms")) {
            ReputationResult record = McaReputationApi.record(requestFrom(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(namespace, "mca_reputation_sync")));
            assertFalse(record.applied(), namespace);
            assertEquals(ReputationResult.Reason.DISABLED, record.reason(),
                    namespace + ": MCA: Kingdoms writes under its current and pre-rename namespace share one switch");
        }
    }

    @Test
    void anEnabledKingdomsIntegrationPassesTheToggleGate() {
        McaReputationConfig.TestOverrides.kingdomsIntegration = true;
        ReputationResult record = McaReputationApi.record(
                requestFrom(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mcakingdoms", "mca_reputation_sync")));
        assertEquals(ReputationResult.Reason.ERROR, record.reason(), "past the gate, it fails only for want of a server");
    }

    private static final net.minecraft.resources.ResourceLocation TOWNSTEAD_DEEDS =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("townstead", "deeds");

    @Test
    void aDisabledTownsteadIntegrationRefusesEveryTownsteadWriteAndKeepsNothingToReplay() {
        dev.otectus.mcareputation.compat.townstead.TownsteadIntake.clear();
        McaReputationConfig.TestOverrides.townsteadIntegration = false;
        try {
            ReputationResult record = McaReputationApi.record(requestFrom(TOWNSTEAD_DEEDS));
            assertFalse(record.applied());
            assertEquals(ReputationResult.Reason.DISABLED, record.reason());

            DeliveryOutcome delivered = McaReputationApi.deliver(new IncidentDelivery(requestFrom(TOWNSTEAD_DEEDS),
                    "townstead", "minecraft:overworld/3:12:bakery", 1L));
            assertEquals(ReceiptOutcome.REFUSED_DISABLED, delivered.outcome());
            assertTrue(delivered.receipt().isEmpty(), "a suppressed deed leaves no receipt that could replay it");

            assertEquals(ResolutionResult.Reason.DISABLED, McaReputationApi.resolve(null, TestFixtures.PLAYER_A,
                    TestFixtures.OVERWORLD_3, java.util.UUID.randomUUID(), IncidentStatus.ATONED,
                    TOWNSTEAD_DEEDS).reason(), "resolutions are gated the same way as deeds");
            assertEquals(ResolutionResult.Reason.DISABLED, McaReputationApi.resolveBound(null,
                    TestFixtures.PLAYER_A, TestFixtures.OVERWORLD_3, java.util.UUID.randomUUID(),
                    IncidentStatus.ATONED, TOWNSTEAD_DEEDS, "op").reason());

            dev.otectus.mcareputation.compat.townstead.TownsteadIntake.Snapshot seen =
                    dev.otectus.mcareputation.compat.townstead.TownsteadIntake.snapshot();
            assertEquals(2L, seen.deeds().get(
                    dev.otectus.mcareputation.compat.townstead.TownsteadIntake.Outcome.SUPPRESSED),
                    "the diagnostic counts what the switch refused");
            assertEquals(2L, seen.resolutionTotal());
        } finally {
            dev.otectus.mcareputation.compat.townstead.TownsteadIntake.clear();
        }
    }

    @Test
    void theTownsteadSwitchLeavesEveryOtherCompanionAlone() {
        McaReputationConfig.TestOverrides.townsteadIntegration = false;
        for (net.minecraft.resources.ResourceLocation source : List.of(BuiltinIncidents.SOURCE_QUESTS,
                BuiltinIncidents.SOURCE_CONVERSATIONS, BuiltinIncidents.SOURCE_CORE,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mcacrime", "civic"),
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mcakingdoms", "mca_reputation_sync"))) {
            assertEquals(ReputationResult.Reason.ERROR, McaReputationApi.record(requestFrom(source)).reason(),
                    source + " passes the gate and fails only for want of a server");
        }
    }

    @Test
    void anEnabledTownsteadIntegrationPassesTheGateAndOtherSwitchesDoNotTouchIt() {
        dev.otectus.mcareputation.compat.townstead.TownsteadIntake.clear();
        McaReputationConfig.TestOverrides.townsteadIntegration = true;
        McaReputationConfig.TestOverrides.questsIntegration = false;
        McaReputationConfig.TestOverrides.crimeIntegration = false;
        McaReputationConfig.TestOverrides.kingdomsIntegration = false;
        try {
            assertEquals(ReputationResult.Reason.ERROR, McaReputationApi.record(requestFrom(TOWNSTEAD_DEEDS)).reason());
            assertEquals(1L, dev.otectus.mcareputation.compat.townstead.TownsteadIntake.snapshot().deeds().get(
                    dev.otectus.mcareputation.compat.townstead.TownsteadIntake.Outcome.FAILED),
                    "a contained failure is reported as one, not as a rejection");
        } finally {
            dev.otectus.mcareputation.compat.townstead.TownsteadIntake.clear();
        }
    }

    @Test
    void coreAndThirdPartySourcesAreNeverGatedByTheIntegrationToggles() {
        McaReputationConfig.TestOverrides.questsIntegration = false;
        McaReputationConfig.TestOverrides.conversationsIntegration = false;
        // A core-sourced request passes the toggle gate; with no server behind it, it fails later
        // with ERROR — the point is that the refusal is not DISABLED.
        ReputationResult record = McaReputationApi.record(requestFrom(BuiltinIncidents.SOURCE_CORE));
        assertFalse(record.applied());
        assertEquals(ReputationResult.Reason.ERROR, record.reason());
    }

    @Test
    void aDisabledCorpsesIntegrationRefusesCorpsesSourcedWrites() {
        McaReputationConfig.TestOverrides.corpsesIntegration = false;
        ReputationResult record = McaReputationApi.record(
                requestFrom(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mcacorpses", "corpses")));
        assertFalse(record.applied());
        assertEquals(ReputationResult.Reason.DISABLED, record.reason());
    }

    @Test
    void crimeWritesAcceptedProbeWithNullServerRefusesWithoutErrorOrNpe() {
        ResourceLocation crimeSource = ResourceLocation.fromNamespaceAndPath("mcacrime", "crime_bridge");

        McaReputationConfig.TestOverrides.enabled = true;
        McaReputationConfig.TestOverrides.crimeIntegration = true;
        ResolutionResult active = McaReputationApi.resolve(null, null, null, null,
                IncidentStatus.ATONED, crimeSource);
        assertFalse(active.applied());
        assertEquals(ResolutionResult.Reason.INVALID, active.reason());

        McaReputationConfig.TestOverrides.crimeIntegration = false;
        ResolutionResult crimeOff = McaReputationApi.resolve(null, null, null, null,
                IncidentStatus.ATONED, crimeSource);
        assertFalse(crimeOff.applied());
        assertEquals(ResolutionResult.Reason.DISABLED, crimeOff.reason());

        McaReputationConfig.TestOverrides.crimeIntegration = true;
        McaReputationConfig.TestOverrides.enabled = false;
        ResolutionResult masterOff = McaReputationApi.resolve(null, null, null, null,
                IncidentStatus.ATONED, crimeSource);
        assertFalse(masterOff.applied());
        assertEquals(ResolutionResult.Reason.DISABLED, masterOff.reason());
    }

    @Test
    void resolveSelectorAndBoundWithNullServerReturnInvalidOrDisabledWithoutThrowing() {
        ResourceLocation source = ResourceLocation.fromNamespaceAndPath("examplemod", "quests");
        IncidentQuery selector = IncidentQuery.builder().newestOnly(true).build();
        SpeakerContext speaker = SpeakerContext.of(TestFixtures.VILLAGER_1, true);
        java.util.UUID incidentId = java.util.UUID.randomUUID();

        McaReputationConfig.TestOverrides.enabled = true;
        assertEquals(ResolutionResult.Reason.INVALID,
                McaReputationApi.resolveBySelector(null, TestFixtures.PLAYER_A, TestFixtures.OVERWORLD_3,
                        selector, IncidentStatus.ATONED, source).reason());
        assertEquals(ResolutionResult.Reason.INVALID,
                McaReputationApi.resolveBySelector(null, TestFixtures.PLAYER_A, TestFixtures.OVERWORLD_3,
                        selector, speaker, IncidentStatus.ATONED, source).reason());
        assertEquals(ResolutionResult.Reason.INVALID,
                McaReputationApi.resolveBound(null, TestFixtures.PLAYER_A, TestFixtures.OVERWORLD_3,
                        incidentId, IncidentStatus.ATONED, source, "op-1").reason());

        McaReputationConfig.TestOverrides.enabled = false;
        assertEquals(ResolutionResult.Reason.DISABLED,
                McaReputationApi.resolveBySelector(null, TestFixtures.PLAYER_A, TestFixtures.OVERWORLD_3,
                        selector, IncidentStatus.ATONED, source).reason());
        assertEquals(ResolutionResult.Reason.DISABLED,
                McaReputationApi.resolveBySelector(null, TestFixtures.PLAYER_A, TestFixtures.OVERWORLD_3,
                        selector, speaker, IncidentStatus.ATONED, source).reason());
        assertEquals(ResolutionResult.Reason.DISABLED,
                McaReputationApi.resolveBound(null, TestFixtures.PLAYER_A, TestFixtures.OVERWORLD_3,
                        incidentId, IncidentStatus.ATONED, source, "op-1").reason());
    }

    @Test
    void isIntegrationEnabledReflectsMasterAndCompanionSwitches() {
        ResourceLocation quests = BuiltinIncidents.SOURCE_QUESTS;
        ResourceLocation conversations = BuiltinIncidents.SOURCE_CONVERSATIONS;
        ResourceLocation crime = ResourceLocation.fromNamespaceAndPath("mcacrime", "crime_bridge");
        ResourceLocation corpses = ResourceLocation.fromNamespaceAndPath("mcacorpses", "corpses");
        ResourceLocation kingdoms = ResourceLocation.fromNamespaceAndPath("mcakingdoms", "mca_reputation_sync");
        ResourceLocation legacyKingdoms = ResourceLocation.fromNamespaceAndPath("ultima_kingdoms", "mca_reputation_sync");
        ResourceLocation townstead = TOWNSTEAD_DEEDS;
        ResourceLocation thirdParty = ResourceLocation.fromNamespaceAndPath("examplemod", "custom");

        McaReputationConfig.TestOverrides.enabled = false;
        assertFalse(McaReputationApi.isIntegrationEnabled(null));
        assertFalse(McaReputationApi.isIntegrationEnabled(thirdParty));
        assertFalse(McaReputationApi.isIntegrationEnabled(crime));

        McaReputationConfig.TestOverrides.enabled = true;
        assertTrue(McaReputationApi.isIntegrationEnabled(null));
        assertTrue(McaReputationApi.isIntegrationEnabled(thirdParty));
        assertTrue(McaReputationApi.isIntegrationEnabled(quests));
        assertTrue(McaReputationApi.isIntegrationEnabled(conversations));
        assertTrue(McaReputationApi.isIntegrationEnabled(crime));
        assertTrue(McaReputationApi.isIntegrationEnabled(corpses));
        assertTrue(McaReputationApi.isIntegrationEnabled(kingdoms));
        assertTrue(McaReputationApi.isIntegrationEnabled(legacyKingdoms));
        assertTrue(McaReputationApi.isIntegrationEnabled(townstead));

        McaReputationConfig.TestOverrides.questsIntegration = false;
        assertFalse(McaReputationApi.isIntegrationEnabled(quests));
        assertTrue(McaReputationApi.isIntegrationEnabled(crime));

        McaReputationConfig.TestOverrides.conversationsIntegration = false;
        assertFalse(McaReputationApi.isIntegrationEnabled(conversations));

        McaReputationConfig.TestOverrides.crimeIntegration = false;
        assertFalse(McaReputationApi.isIntegrationEnabled(crime));

        McaReputationConfig.TestOverrides.corpsesIntegration = false;
        assertFalse(McaReputationApi.isIntegrationEnabled(corpses));

        McaReputationConfig.TestOverrides.kingdomsIntegration = false;
        assertFalse(McaReputationApi.isIntegrationEnabled(kingdoms));
        assertFalse(McaReputationApi.isIntegrationEnabled(legacyKingdoms));

        McaReputationConfig.TestOverrides.townsteadIntegration = false;
        assertFalse(McaReputationApi.isIntegrationEnabled(townstead));
        assertTrue(McaReputationApi.isIntegrationEnabled(thirdParty));
    }
}
