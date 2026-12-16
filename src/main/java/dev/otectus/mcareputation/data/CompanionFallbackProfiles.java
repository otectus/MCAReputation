package dev.otectus.mcareputation.data;

import dev.otectus.mcareputation.McaReputation;
import dev.otectus.mcareputation.credit.CreditPolicy;
import dev.otectus.mcareputation.incident.IncidentDefinition;
import dev.otectus.mcareputation.profile.FacetDefinition;
import dev.otectus.mcareputation.profile.IncidentProfileDefinition;
import dev.otectus.mcareputation.profile.IncidentProfileDefinition.Contribution;
import dev.otectus.mcareputation.profile.IncidentProfileDefinition.CreditClass;
import dev.otectus.mcareputation.profile.IncidentProfileDefinition.ResolutionMode;
import dev.otectus.mcareputation.profile.IncidentProfileDefinition.ResolutionMultipliers;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Fallback social profiles seeded during datapack preparation for known companion mods whose
 * shipped incident JSONs reference a {@code social_profile} without bundling its profile file.
 *
 * <p>Seeded conditionally only when both the companion's incident definition and its target
 * {@code social_profile} reference are loaded, and only if neither a companion jar nor a datapack
 * already defined that profile id. Standalone installations without those companions receive
 * nothing extra and produce zero {@code allowed_incidents} warnings.
 */
final class CompanionFallbackProfiles {

    private static final ResourceLocation CORPSE_LOOTED =
            ResourceLocation.fromNamespaceAndPath(McaReputation.CORPSES_MOD_ID, "corpse_looted");
    private static final ResourceLocation VILLAGER_REVIVED =
            ResourceLocation.fromNamespaceAndPath(McaReputation.CORPSES_MOD_ID, "villager_revived");

    private static final ResourceLocation FACET_COMPASSION = McaReputation.id("compassion");
    private static final ResourceLocation FACET_LAWFULNESS = McaReputation.id("lawfulness");
    private static final ResourceLocation CURE_CREDIT_POLICY = McaReputation.id("cure_service");

    private static final long RECOGNITION_LIFETIME_TICKS = 1_344_000L;
    private static final long FACET_LIFETIME_TICKS = 672_000L;

    private CompanionFallbackProfiles() {
    }

    static void seed(Map<ResourceLocation, IncidentDefinition> incidents,
                     Map<ResourceLocation, FacetDefinition> facets,
                     Map<ResourceLocation, CreditPolicy> creditPolicies,
                     Map<ResourceLocation, IncidentProfileDefinition> profiles) {
        if (shouldSeed(incidents, profiles, CORPSE_LOOTED)) {
            Map<ResourceLocation, Contribution> profileFacets = new LinkedHashMap<>();
            if (facets.containsKey(FACET_LAWFULNESS)) {
                profileFacets.put(FACET_LAWFULNESS, new Contribution(
                        -8, FACET_LIFETIME_TICKS, ResolutionMode.EVALUATIVE,
                        ResolutionMultipliers.DEFAULT));
            }
            if (facets.containsKey(FACET_COMPASSION)) {
                profileFacets.put(FACET_COMPASSION, new Contribution(
                        -4, FACET_LIFETIME_TICKS, ResolutionMode.EVALUATIVE,
                        ResolutionMultipliers.DEFAULT));
            }
            profiles.put(CORPSE_LOOTED, new IncidentProfileDefinition(
                    List.of(CORPSE_LOOTED),
                    Optional.of(new Contribution(4, RECOGNITION_LIFETIME_TICKS,
                            ResolutionMode.RECOGNITION, ResolutionMultipliers.DEFAULT)),
                    profileFacets,
                    CreditClass.ADVERSE,
                    Optional.empty(),
                    false,
                    Optional.empty()));
        }

        if (shouldSeed(incidents, profiles, VILLAGER_REVIVED)) {
            Map<ResourceLocation, Contribution> profileFacets = new LinkedHashMap<>();
            if (facets.containsKey(FACET_COMPASSION)) {
                profileFacets.put(FACET_COMPASSION, new Contribution(
                        10, FACET_LIFETIME_TICKS, ResolutionMode.HISTORICAL,
                        ResolutionMultipliers.DEFAULT));
            }
            Optional<ResourceLocation> policy = creditPolicies.containsKey(CURE_CREDIT_POLICY)
                    ? Optional.of(CURE_CREDIT_POLICY)
                    : Optional.empty();
            profiles.put(VILLAGER_REVIVED, new IncidentProfileDefinition(
                    List.of(VILLAGER_REVIVED),
                    Optional.of(new Contribution(10, RECOGNITION_LIFETIME_TICKS,
                            ResolutionMode.RECOGNITION, ResolutionMultipliers.DEFAULT)),
                    profileFacets,
                    CreditClass.COMMENDABLE,
                    policy,
                    false,
                    Optional.empty()));
        }
    }

    private static boolean shouldSeed(Map<ResourceLocation, IncidentDefinition> incidents,
                                      Map<ResourceLocation, IncidentProfileDefinition> profiles,
                                      ResourceLocation id) {
        if (profiles.containsKey(id)) {
            return false;
        }
        IncidentDefinition definition = incidents.get(id);
        return definition != null && definition.socialProfile().filter(id::equals).isPresent();
    }
}
