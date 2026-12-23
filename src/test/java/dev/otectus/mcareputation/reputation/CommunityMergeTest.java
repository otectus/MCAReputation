package dev.otectus.mcareputation.reputation;

import dev.otectus.mcareputation.McaReputationConfig;
import dev.otectus.mcareputation.TestFixtures;
import dev.otectus.mcareputation.api.ChangeCause;
import dev.otectus.mcareputation.api.DeliveryOutcome;
import dev.otectus.mcareputation.api.IncidentDelivery;
import dev.otectus.mcareputation.api.ReceiptOutcome;
import dev.otectus.mcareputation.api.ReputationRequest;
import dev.otectus.mcareputation.api.event.ReputationChangedEvent;
import dev.otectus.mcareputation.community.CommunityKey;
import dev.otectus.mcareputation.community.CommunityMetadata;
import dev.otectus.mcareputation.incident.DecayPolicy;
import dev.otectus.mcareputation.incident.IncidentRegistry;
import dev.otectus.mcareputation.incident.IncidentSubject;
import dev.otectus.mcareputation.incident.IncidentVisibility;
import dev.otectus.mcareputation.profile.ProfileRegistryBundle;
import dev.otectus.mcareputation.state.CommunityReputationRecord;
import dev.otectus.mcareputation.state.ReputationSavedData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
 * Verifies MR-003 MCA village merge reconciliation: merging an absorbed community into its
 * surviving village preserves incidents, profile evidence, baselines, titles, tier high-water,
 * repeat-credit counters, delivery receipts, decay immunity, and persisted merge aliases without
 * altering format-4 saves that have no aliases.
 */
class CommunityMergeTest {

    private static final CommunityKey ABSORBED = TestFixtures.OVERWORLD_3;
    private static final CommunityKey SURVIVOR = TestFixtures.OVERWORLD_7;
    private static final ResourceLocation TITLE_OLD = new ResourceLocation("mcareputation", "old_hero");
    private static final ResourceLocation TITLE_NEW = new ResourceLocation("mcareputation", "new_hero");

    private final TestServiceContext ctx = new TestServiceContext();

    @BeforeEach
    void setUp() {
        IncidentRegistry.replaceAll(Map.of(TestFixtures.ASSAULT,
                TestFixtures.definition(15, IncidentVisibility.VILLAGE, DecayPolicy.NONE, TestFixtures.PROFILE)));
        TestFixtures.publishProfile(TestFixtures.profile(TestFixtures.CREDIT_POLICY),
                TestFixtures.creditPolicyWithSubject(), Map.of(TestFixtures.FACET, TestFixtures.facet()));
        ctx.gameTime = 1_000L;
    }

    @AfterEach
    void tearDown() {
        IncidentRegistry.replaceAll(Map.of());
        ProfileRegistryBundle.clear();
        McaReputationConfig.TestOverrides.reset();
    }

    @Test
    void mergingAbsorbedVillageConsolidatesAllStateAndRemapsReceiptsIdempotently() {
        // Player A has records in both absorbed and survivor villages.
        DeliveryOutcome absorbedDeed = ReputationService.deliverWith(ctx, IncidentDelivery.of(
                new ReputationRequest(null, TestFixtures.PLAYER_A, ABSORBED, TestFixtures.ASSAULT,
                        TestFixtures.SOURCE, Optional.of("deed:absorbed"), OptionalInt.of(20),
                        Optional.empty(),
                        List.of(IncidentSubject.villager(TestFixtures.VILLAGER_1, "Anna", "beneficiary")),
                        Set.of(TestFixtures.VILLAGER_1), Map.of(), 1_000L),
                "mcaquests", "op:absorbed"));
        assertEquals(ReceiptOutcome.APPLIED, absorbedDeed.outcome());

        DeliveryOutcome survivorDeed = ReputationService.deliverWith(ctx, IncidentDelivery.of(
                new ReputationRequest(null, TestFixtures.PLAYER_A, SURVIVOR, TestFixtures.ASSAULT,
                        TestFixtures.SOURCE, Optional.of("deed:survivor"), OptionalInt.of(10),
                        Optional.empty(),
                        List.of(IncidentSubject.villager(TestFixtures.VILLAGER_2, "Bram", "beneficiary")),
                        Set.of(TestFixtures.VILLAGER_2), Map.of(), 1_010L),
                "mcaquests", "op:survivor"));
        assertEquals(ReceiptOutcome.APPLIED, survivorDeed.outcome());

        CommunityReputationRecord absorbedRec = ctx.data.player(TestFixtures.PLAYER_A).orElseThrow()
                .community(ABSORBED).orElseThrow();
        absorbedRec.addBaseline(5, -1000, 1000);
        absorbedRec.grantTitle(TITLE_OLD);
        absorbedRec.setTierHighWater(ReputationTiers.DEFAULT_ID, "honored");
        absorbedRec.setMetadata(new CommunityMetadata("Oldbrook", Optional.empty(), 1_000L));

        CommunityReputationRecord survivorRec = ctx.data.player(TestFixtures.PLAYER_A).orElseThrow()
                .community(SURVIVOR).orElseThrow();
        survivorRec.grantTitle(TITLE_NEW);
        survivorRec.setTierHighWater(ReputationTiers.DEFAULT_ID, "trusted");

        // Player B only had standing in the absorbed village.
        ctx.data.getOrCreatePlayer(TestFixtures.PLAYER_B).getOrCreate(ABSORBED)
                .addBaseline(30, -1000, 1000);
        ctx.data.setDecayImmune(ABSORBED, true);

        ctx.posted.clear();
        ReputationService.MergeSummary summary =
                ReputationService.mergeCommunitiesWith(ctx, ABSORBED, SURVIVOR, 1_100L);

        assertTrue(summary.applied());
        assertEquals(2, summary.playersMerged());
        assertEquals(1, summary.incidentsTransferred());
        assertEquals(1, summary.titlesTransferred());
        assertEquals(1, summary.receiptsRemapped());

        // Absorbed community removed; survivor holds combined baseline + incidents + titles + high-water.
        assertTrue(ctx.data.player(TestFixtures.PLAYER_A).orElseThrow().community(ABSORBED).isEmpty());
        CommunityReputationRecord mergedA = ctx.data.player(TestFixtures.PLAYER_A).orElseThrow()
                .community(SURVIVOR).orElseThrow();
        assertEquals(35, mergedA.score(), "baseline 5 + incident 20 + incident 10");
        assertEquals(2, mergedA.incidents().size());
        assertTrue(mergedA.incidents().stream().allMatch(i -> i.community().equals(SURVIVOR)),
                "transferred incident community key must be rewritten to the survivor");
        assertTrue(mergedA.incident(absorbedDeed.result().incidentId().orElseThrow()).orElseThrow()
                .profileEvidence().isPresent(), "frozen profile evidence must survive merge");
        assertTrue(mergedA.titles().containsAll(Set.of(TITLE_OLD, TITLE_NEW)));
        assertEquals(Optional.of("honored"), mergedA.tierHighWater(ReputationTiers.DEFAULT_ID),
                "higher tier high-water must be preserved");
        assertEquals("Oldbrook", mergedA.metadata().name(),
                "cached name carries over when survivor had no cached name yet");

        // Player B migrated cleanly onto survivor.
        assertTrue(ctx.data.player(TestFixtures.PLAYER_B).orElseThrow().community(ABSORBED).isEmpty());
        assertEquals(30, ctx.data.player(TestFixtures.PLAYER_B).orElseThrow()
                .community(SURVIVOR).orElseThrow().score());

        // Decay immunity & receipts transferred; migration events posted.
        assertFalse(ctx.data.isDecayImmune(ABSORBED));
        assertTrue(ctx.data.isDecayImmune(SURVIVOR));
        assertTrue(ReputationService.findReceiptWith(ctx, "mcaquests", TestFixtures.PLAYER_A,
                SURVIVOR, "op:absorbed").isPresent());
        assertTrue(ctx.posted(ReputationChangedEvent.class).stream()
                .allMatch(e -> e.cause() == ChangeCause.MIGRATION));

        // Alias survives NBT save/load round-trip.
        assertEquals(SURVIVOR, ctx.data.resolveCommunityAlias(ABSORBED));
        ReputationSavedData reloaded = ctx.data.roundTripForTest();
        assertEquals(SURVIVOR, reloaded.resolveCommunityAlias(ABSORBED));

        // Idempotent on repeat invocation.
        ReputationService.MergeSummary repeat =
                ReputationService.mergeCommunitiesWith(ctx, ABSORBED, SURVIVOR, 1_200L);
        assertFalse(repeat.applied());
        assertEquals(0, repeat.playersMerged());
        assertEquals(2, mergedA.incidents().size());
    }

    @Test
    void formatFourSaveOmitsMergedCommunitiesTagWhenNoAliasesExist() {
        ReputationSavedData clean = ReputationSavedData.createForTest();
        clean.getOrCreatePlayer(TestFixtures.PLAYER_A).getOrCreate(SURVIVOR);
        CompoundTag saved = clean.save(new CompoundTag());
        assertFalse(saved.contains("mergedCommunities"),
                "empty alias map must not alter format-4 serialized NBT");
    }
}
