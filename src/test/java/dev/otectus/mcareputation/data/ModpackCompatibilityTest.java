package dev.otectus.mcareputation.data;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import dev.otectus.mcareputation.TestFixtures;
import dev.otectus.mcareputation.api.McaReputationApi;
import dev.otectus.mcareputation.api.event.ReputationTierChangedEvent;
import dev.otectus.mcareputation.community.CommunityKey;
import dev.otectus.mcareputation.community.CommunityResolver;
import dev.otectus.mcareputation.compat.McaCompat;
import dev.otectus.mcareputation.credit.CreditPolicy;
import dev.otectus.mcareputation.incident.IncidentDefinition;
import dev.otectus.mcareputation.incident.IncidentVisibility;
import dev.otectus.mcareputation.profile.FacetDefinition;
import dev.otectus.mcareputation.profile.IncidentProfileDefinition;
import dev.otectus.mcareputation.profile.RecognitionTierSet;
import dev.otectus.mcareputation.reputation.ReputationTierSet;
import dev.otectus.mcareputation.reputation.ReputationTiers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies 0.6.5 Runecraft RPG compatibility contracts: {@code mcacorpses} visibility alias and
 * fallback profiles, {@code mcamobcompat_hostile} filtering, and pinned {@code runicskills} API
 * reflection signatures.
 */
class ModpackCompatibilityTest {

    @Test
    void incidentVisibilityAcceptsPublicAsAliasForVillage() {
        assertEquals(Optional.of(IncidentVisibility.VILLAGE), IncidentVisibility.byName("public"));
        assertEquals(Optional.of(IncidentVisibility.VILLAGE), IncidentVisibility.byName(" PUBLIC "));

        DataResult<IncidentVisibility> parsed = IncidentVisibility.CODEC.parse(
                JsonOps.INSTANCE, JsonParser.parseString("\"public\""));
        assertEquals(Optional.of(IncidentVisibility.VILLAGE), parsed.result());
        assertEquals("village", parsed.result().orElseThrow().jsonName());

        DataResult<IncidentVisibility> rejected = IncidentVisibility.CODEC.parse(
                JsonOps.INSTANCE, JsonParser.parseString("\"bogus\""));
        assertTrue(rejected.error().isPresent());
        assertTrue(rejected.error().get().message().contains("expected one of: private, witnessed, village, global"));
    }

    @Test
    void companionFallbackProfilesSeedOnlyWhenCorpsesIncidentsArePresentAndValidateCleanly() {
        FacetDefinition facet = new FacetDefinition(Component.literal("Test"), Optional.empty(),
                new FacetDefinition.Range(-100, 100), Component.literal("+"),
                Optional.of(Component.literal("-")), 10, 5, 1, 5000, Map.of());
        Map<ResourceLocation, FacetDefinition> facets = Map.of(
                new ResourceLocation("mcareputation", "compassion"), facet,
                new ResourceLocation("mcareputation", "lawfulness"), facet);
        ResourceLocation cureId = new ResourceLocation("mcareputation", "cure_service");
        CreditPolicy curePolicy = new CreditPolicy(cureId, 14 * TestFixtures.DAY,
                List.of(10_000, 10_000, 5_000, 0), 0, CreditPolicy.Scope.PLAYER_COMMUNITY,
                Optional.of(new CreditPolicy.SubjectLimit("beneficiary", List.of(10_000, 0), 0)));
        Map<ResourceLocation, CreditPolicy> policies = Map.of(cureId, curePolicy);

        // Standalone: no mcacorpses incidents -> nothing seeded
        Map<ResourceLocation, IncidentProfileDefinition> standaloneProfiles = new LinkedHashMap<>();
        CompanionFallbackProfiles.seed(Map.of(TestFixtures.ASSAULT,
                        TestFixtures.definition(-8, IncidentVisibility.WITNESSED,
                                dev.otectus.mcareputation.incident.DecayPolicy.NONE)),
                facets, policies, standaloneProfiles);
        assertTrue(standaloneProfiles.isEmpty());

        // With mcacorpses incidents loaded: fallback profiles seed and pass full validation cleanly
        ResourceLocation looted = new ResourceLocation("mcacorpses", "corpse_looted");
        ResourceLocation revived = new ResourceLocation("mcacorpses", "villager_revived");
        Map<ResourceLocation, IncidentDefinition> incidents = Map.of(
                looted, TestFixtures.definition(-5, IncidentVisibility.WITNESSED,
                        dev.otectus.mcareputation.incident.DecayPolicy.NONE, looted),
                revived, TestFixtures.definition(10, IncidentVisibility.VILLAGE,
                        dev.otectus.mcareputation.incident.DecayPolicy.NONE, revived));
        Map<ResourceLocation, IncidentProfileDefinition> seeded = new LinkedHashMap<>();
        CompanionFallbackProfiles.seed(incidents, facets, policies, seeded);
        assertEquals(Set.of(looted, revived), seeded.keySet());

        ReputationContentValidator.ProfileValidation validation =
                ReputationContentValidator.validateProfileContent(incidents,
                        new ReputationContentValidator.ProfileContent(
                                facets,
                                Map.of(RecognitionTierSet.DEFAULT_ID, RecognitionTierSet.BUILTIN_DEFAULT),
                                seeded,
                                policies));
        assertFalse(validation.hasErrors(), () -> "errors: " + validation.problems());
        assertTrue(validation.problems().isEmpty(), () -> "problems: " + validation.problems());
    }

    @Test
    void hostileMobCompatTagHelperRecognizesContractTag() {
        assertTrue(McaCompat.hasHostileTag(Set.of("mcamobcompat_hostile")));
        assertFalse(McaCompat.hasHostileTag(Set.of("mcamobcompat_proxy")));
        assertFalse(McaCompat.hasHostileTag(List.of()));
        assertFalse(McaCompat.hasHostileTag(null));
    }

    @Test
    void runicSkillsPinnedEntryPointsRemainBinaryCompatible() throws NoSuchMethodException {
        assertNotNull(CommunityResolver.class.getMethod("resolveNearest", ServerLevel.class, BlockPos.class));
        assertNotNull(McaReputationApi.class.getMethod("getApiVersion"));
        assertNotNull(McaReputationApi.class.getMethod("knownCommunities", MinecraftServer.class, UUID.class));
        assertNotNull(McaReputationApi.class.getMethod("getTierId", MinecraftServer.class, UUID.class, CommunityKey.class));
        assertNotNull(ReputationTierChangedEvent.class.getMethod("upward"));
        assertNotNull(ReputationTierChangedEvent.class.getMethod("firstTime"));
        assertNotNull(ReputationTierChangedEvent.class.getMethod("player"));
        assertNotNull(ReputationTiers.class.getMethod("getDefault"));
        assertNotNull(ReputationTierSet.class.getMethod("indexOf", String.class));
    }
}
