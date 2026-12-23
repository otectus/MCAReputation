package dev.otectus.mcareputation.reputation;

import dev.otectus.mcareputation.McaReputationConfig;
import dev.otectus.mcareputation.TestFixtures;
import dev.otectus.mcareputation.api.DeliveryOutcome;
import dev.otectus.mcareputation.api.GossipStory;
import dev.otectus.mcareputation.api.IncidentDelivery;
import dev.otectus.mcareputation.api.ReceiptOutcome;
import dev.otectus.mcareputation.api.ReputationRequest;
import dev.otectus.mcareputation.api.ReputationResult;
import dev.otectus.mcareputation.api.ReputationSnapshot;
import dev.otectus.mcareputation.api.SupersedeSpec;
import dev.otectus.mcareputation.api.profile.ProfiledDelivery;
import dev.otectus.mcareputation.community.CommunityKey;
import dev.otectus.mcareputation.community.CommunityMetadata;
import dev.otectus.mcareputation.incident.DecayPolicy;
import dev.otectus.mcareputation.incident.GossipSpec;
import dev.otectus.mcareputation.incident.IncidentDefinition;
import dev.otectus.mcareputation.incident.IncidentRecord;
import dev.otectus.mcareputation.incident.IncidentRegistry;
import dev.otectus.mcareputation.incident.IncidentSeverity;
import dev.otectus.mcareputation.incident.IncidentStatus;
import dev.otectus.mcareputation.incident.IncidentSubject;
import dev.otectus.mcareputation.incident.IncidentVisibility;
import dev.otectus.mcareputation.incident.ResolutionPolicy;
import dev.otectus.mcareputation.profile.ProfileRegistryBundle;
import dev.otectus.mcareputation.state.CommunityReputationRecord;
import dev.otectus.mcareputation.state.ReputationSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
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
 * Verifies §12.3 village name resolution across all write and read paths:
 * live MCA values first, cached metadata when unloaded or dissolved, and
 * {@code Village #<id>} only when neither has a name.
 */
class CommunityNameResolutionTest {

    private static final CommunityKey OVERWORLD_0 =
            new CommunityKey(new ResourceLocation("minecraft", "overworld"), 0);
    private static final CommunityKey NETHER_3 = TestFixtures.NETHER_3;
    private static final ResourceLocation CRIME = new ResourceLocation("mcacrime", "crime");

    private final TestDeliverySeam seam = new TestDeliverySeam();

    @BeforeEach
    void setUp() {
        IncidentDefinition gossipingAssault = new IncidentDefinition(
                Component.translatable("test.incident"),
                -10,
                IncidentVisibility.VILLAGE,
                IncidentSeverity.MODERATE,
                List.of("crime"),
                Optional.empty(),
                DecayPolicy.NONE,
                ResolutionPolicy.DEFAULT,
                new GossipSpec(Optional.of("negative"), Optional.of("mcareputation.gossip.villager_assaulted"),
                        List.of("player", "subject")),
                false,
                Optional.of(100),
                false,
                false,
                Optional.of(TestFixtures.PROFILE));
        IncidentRegistry.replaceAll(Map.of(TestFixtures.ASSAULT, gossipingAssault));
        TestFixtures.publishProfile(TestFixtures.profile(null), null);
        seam.gameTime(1000L);
    }

    @AfterEach
    void tearDown() {
        IncidentRegistry.replaceAll(Map.of());
        ProfileRegistryBundle.clear();
        McaReputationConfig.TestOverrides.reset();
    }

    private ReputationRequest request(UUID player, CommunityKey community, String dedupeKey) {
        return new ReputationRequest(null, player, community, TestFixtures.ASSAULT, CRIME,
                Optional.ofNullable(dedupeKey), OptionalInt.empty(), Optional.empty(),
                List.of(IncidentSubject.villager(TestFixtures.VILLAGER_1, "Anna", "victim")),
                Set.of(TestFixtures.VILLAGER_1), Map.of(), seam.gameTime());
    }

    @Test
    void companionDeliveriesAndAdminMutationsCacheLiveVillageName() {
        seam.liveVillage(OVERWORLD_0, "Serenum", 1000L);

        // 1. Keyed delivery (e.g. MCA: Crime)
        DeliveryOutcome delivered = seam.deliver(IncidentDelivery.of(
                request(TestFixtures.PLAYER_A, OVERWORLD_0, null), "mcacrime", "crime:1"));
        assertEquals(ReceiptOutcome.APPLIED, delivered.outcome());
        assertEquals("Serenum",
                seam.communityMetadata(TestFixtures.PLAYER_A, OVERWORLD_0).displayName(OVERWORLD_0).getString());
        assertEquals("Serenum",
                seam.store().player(TestFixtures.PLAYER_A).orElseThrow()
                        .community(OVERWORLD_0).orElseThrow().metadata().name());

        // 2. Unkeyed record + supersede
        seam.liveVillage(NETHER_3, "Emberfall", 1000L);
        ReputationResult first = seam.record(request(TestFixtures.PLAYER_A, NETHER_3, "assault-1"));
        assertTrue(first.applied());
        ReputationResult superseded = seam.recordSuperseding(
                request(TestFixtures.PLAYER_A, NETHER_3, "kill-1"),
                SupersedeSpec.of(first.incidentId().orElseThrow(), 200L, true));
        assertTrue(superseded.applied());
        assertEquals("Emberfall",
                seam.snapshot(TestFixtures.PLAYER_A, NETHER_3).orElseThrow().metadata().name());

        // 3. Profiled delivery + resolution
        seam.liveVillage(TestFixtures.OVERWORLD_7, "Oakridge", 1000L);
        DeliveryOutcome profiled = seam.deliverProfiled(ProfiledDelivery.of(
                IncidentDelivery.of(request(TestFixtures.PLAYER_B, TestFixtures.OVERWORLD_7, null),
                        "mcaquests", "quest:1"))).outcome();
        assertEquals(ReceiptOutcome.APPLIED, profiled.outcome());
        assertTrue(seam.resolve(TestFixtures.PLAYER_B, TestFixtures.OVERWORLD_7,
                profiled.result().incidentId().orElseThrow(), IncidentStatus.ATONED, CRIME).applied());
        assertEquals("Oakridge",
                seam.snapshot(TestFixtures.PLAYER_B, TestFixtures.OVERWORLD_7).orElseThrow().metadata().name());

        // 4. Administrative baseline mutations (setScore / addScore)
        seam.liveVillage(TestFixtures.OVERWORLD_3, "Riverbend", 1000L);
        assertTrue(seam.setScore(TestFixtures.PLAYER_B, TestFixtures.OVERWORLD_3, 30, CRIME).applied());
        assertEquals("Riverbend",
                seam.communityMetadata(TestFixtures.PLAYER_B, TestFixtures.OVERWORLD_3).name());
        seam.liveVillage(TestFixtures.OVERWORLD_3, "Riverbend Harbor", 1100L);
        assertTrue(seam.addScore(TestFixtures.PLAYER_B, TestFixtures.OVERWORLD_3, 5, CRIME).applied());
        assertEquals("Riverbend Harbor",
                seam.snapshot(TestFixtures.PLAYER_B, TestFixtures.OVERWORLD_3).orElseThrow().metadata().name());
    }

    @Test
    void legacyRecordsWithEmptyMetadataResolveAndPersistLiveNameOnReads() {
        // Simulate a pre-0.6.4 save record with EMPTY metadata.
        CommunityReputationRecord record = seam.store().getOrCreatePlayer(TestFixtures.PLAYER_A)
                .getOrCreate(OVERWORLD_0);
        record.addBaseline(-80, -1000, 1000);
        record.addIncident(IncidentRecord.create(UUID.randomUUID(), TestFixtures.ASSAULT,
                TestFixtures.PLAYER_A, OVERWORLD_0, 500L, CRIME, Optional.empty(), -80,
                IncidentVisibility.VILLAGE, IncidentSeverity.MODERATE, List.of()));
        assertTranslatable(record.metadata().displayName(OVERWORLD_0),
                "mcareputation.community.unnamed", 0);

        // Once the live village is visible, feedback lookup and read paths resolve & cache the name.
        seam.liveVillage(OVERWORLD_0, "Oakhaven", 1000L);
        assertEquals("Oakhaven",
                seam.communityMetadata(TestFixtures.PLAYER_A, OVERWORLD_0).displayName(OVERWORLD_0).getString());
        assertEquals("Oakhaven",
                seam.snapshot(TestFixtures.PLAYER_A, OVERWORLD_0).orElseThrow().metadata().name());
        List<ReputationSnapshot> all = seam.knownCommunities(TestFixtures.PLAYER_A);
        assertEquals(1, all.size());
        assertEquals("Oakhaven", all.get(0).metadata().name());

        GossipStory story = seam.gossipStory(TestFixtures.PLAYER_A, OVERWORLD_0,
                TestFixtures.VILLAGER_1, true).orElseThrow();
        assertEquals("Oakhaven", story.candidate().orElseThrow().communityName());

        // Survives save/load even if the village later unloads.
        seam.reload();
        seam.clearLiveVillages();
        assertEquals("Oakhaven",
                seam.snapshot(TestFixtures.PLAYER_A, OVERWORLD_0).orElseThrow().metadata().name());
    }

    @Test
    void villageRenamesUpdateCachedMetadataAndDissolvedVillagesKeepLastKnownName() {
        seam.liveVillage(OVERWORLD_0, "Old Town", 1000L);
        seam.deliver(IncidentDelivery.of(
                request(TestFixtures.PLAYER_A, OVERWORLD_0, null), "mcacrime", "crime:rename-1"));
        assertEquals("Old Town",
                seam.snapshot(TestFixtures.PLAYER_A, OVERWORLD_0).orElseThrow().metadata().name());

        // Renamed in MCA; reading through snapshot / communityMetadata updates cache.
        seam.gameTime(2000L);
        seam.liveVillage(OVERWORLD_0, "New Haven", 2000L);
        assertEquals("New Haven",
                seam.communityMetadata(TestFixtures.PLAYER_A, OVERWORLD_0).name());
        assertEquals("New Haven",
                seam.knownCommunities(TestFixtures.PLAYER_A).get(0).metadata().name());

        // Blank MCA name (e.g. village has center only) must not wipe cached name.
        seam.liveMetadata(OVERWORLD_0, new CommunityMetadata("   ", Optional.of(BlockPos.ZERO), 2500L));
        assertEquals("New Haven",
                seam.snapshot(TestFixtures.PLAYER_A, OVERWORLD_0).orElseThrow().metadata().name());

        // Dissolved/unloaded village retains last known name, and another player with EMPTY metadata
        // can borrow it without mutating their own record.
        seam.clearLiveVillages();
        CommunityReputationRecord playerBRecord = seam.store().getOrCreatePlayer(TestFixtures.PLAYER_B)
                .getOrCreate(OVERWORLD_0);
        assertEquals("New Haven",
                seam.communityMetadata(TestFixtures.PLAYER_B, OVERWORLD_0).displayName(OVERWORLD_0).getString());
        assertFalse(playerBRecord.metadata().hasName());

        // With no live village and no cached name anywhere, falls back to Village #n.
        assertTranslatable(seam.communityMetadata(TestFixtures.PLAYER_A, NETHER_3).displayName(NETHER_3),
                "mcareputation.community.unnamed_in", 3, "minecraft:the_nether");
    }

    private static void assertTranslatable(Component component, String key, Object... args) {
        assertTrue(component.getContents() instanceof TranslatableContents,
                () -> "expected translatable component " + key + ", got " + component);
        TranslatableContents contents = (TranslatableContents) component.getContents();
        assertEquals(key, contents.getKey());
        assertEquals(args.length, contents.getArgs().length);
        for (int i = 0; i < args.length; i++) {
            assertEquals(args[i], contents.getArgs()[i]);
        }
    }

    @Test
    void readOnlyStoreAndNonServerThreadDoNotMutateRecords() {
        CompoundTag futureTag = new CompoundTag();
        futureTag.putInt("version", ReputationSavedData.FORMAT_VERSION + 1);
        ReputationSavedData readOnly = ReputationSavedData.load(futureTag);
        assertTrue(readOnly.isReadOnly());
        seam.store(readOnly);
        seam.liveVillage(OVERWORLD_0, "Serenum", 1000L);

        assertEquals("Serenum",
                seam.communityMetadata(TestFixtures.PLAYER_A, OVERWORLD_0).displayName(OVERWORLD_0).getString());
        assertFalse(readOnly.isDirty());
        assertEquals(0, readOnly.playerCount());

        // Non-server thread read returns cached metadata without touching live lookup.
        TestServiceContext offThread = new TestServiceContext();
        offThread.serverThread = false;
        offThread.liveVillage(OVERWORLD_0, "ShouldNotBeReadOffThread", 1000L);
        offThread.data.getOrCreatePlayer(TestFixtures.PLAYER_A)
                .getOrCreate(OVERWORLD_0)
                .setMetadata(new CommunityMetadata("Cached Town", Optional.empty(), 500L));
        assertEquals("Cached Town",
                ReputationService.communityMetadataWith(offThread, TestFixtures.PLAYER_A, OVERWORLD_0, 1000L)
                        .name());
    }

    /** MR-013: Indexed metadata lookup avoids O(P) player scans, updates on direct setMetadata, and survives reload. */
    @Test
    void indexedMetadataFallbackWorksAcrossManyPlayersAndSurvivesReload() {
        for (int i = 0; i < 2_000; i++) {
            UUID filler = new UUID(0x1000L, i + 1L);
            seam.store().getOrCreatePlayer(filler).getOrCreate(OVERWORLD_0);
        }
        // Direct setMetadata on one non-empty player record updates the store's O(1) index.
        CommunityReputationRecord namedRecord = seam.store().getOrCreatePlayer(TestFixtures.PLAYER_A)
                .getOrCreate(OVERWORLD_0);
        namedRecord.addBaseline(10, -1000, 1000);
        namedRecord.setMetadata(new CommunityMetadata("Indexed Vale", Optional.of(BlockPos.ZERO), 1500L));

        assertEquals("Indexed Vale",
                seam.communityMetadata(TestFixtures.PLAYER_B, OVERWORLD_0).name());

        // Survives save/load round-trip because ReputationSavedData.load re-populates the index.
        seam.reload();
        assertEquals("Indexed Vale",
                seam.communityMetadata(TestFixtures.PLAYER_B, OVERWORLD_0).name());
        assertFalse(seam.store().player(TestFixtures.PLAYER_B).isPresent(),
                "fallback metadata lookup must not create a player record");
    }
}
