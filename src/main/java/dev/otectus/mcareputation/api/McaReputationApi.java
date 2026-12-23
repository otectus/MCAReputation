package dev.otectus.mcareputation.api;

import dev.otectus.mcareputation.McaReputation;
import dev.otectus.mcareputation.McaReputationConfig;
import dev.otectus.mcareputation.api.profile.ProfileCapabilities;
import dev.otectus.mcareputation.api.profile.ProfileAvailability;
import dev.otectus.mcareputation.api.profile.ProfileQuery;
import dev.otectus.mcareputation.api.profile.ProfileQueryResult;
import dev.otectus.mcareputation.api.profile.ProfileSnapshot;
import dev.otectus.mcareputation.api.profile.ProfiledDelivery;
import dev.otectus.mcareputation.api.profile.ProfiledDeliveryResult;
import dev.otectus.mcareputation.api.profile.VillagerProfileSnapshot;
import dev.otectus.mcareputation.community.CommunityKey;
import dev.otectus.mcareputation.community.CommunityResolver;
import dev.otectus.mcareputation.compat.CanonicalActorIds;
import dev.otectus.mcareputation.compat.townstead.TownsteadIntake;
import dev.otectus.mcareputation.event.CoreIncidentAuthorities;
import dev.otectus.mcareputation.incident.IncidentStatus;
import dev.otectus.mcareputation.profile.VillagerProfileResolver;
import dev.otectus.mcareputation.reputation.ProfileService;
import dev.otectus.mcareputation.reputation.ReputationService;
import dev.otectus.mcareputation.reputation.ReputationTierSet;
import dev.otectus.mcareputation.reputation.ReputationTiers;
import dev.otectus.mcareputation.reputation.StandingAvailability;
import dev.otectus.mcareputation.reputation.TitleService;
import dev.otectus.mcareputation.state.ReputationSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.LevelResource;

import org.jetbrains.annotations.Nullable;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

/**
 * The stable public entry point for other mods (spec §25). Everything here takes and returns
 * Minecraft and Java types; no MCA internal type and no mutable internal record ever crosses this
 * boundary.
 *
 * <h2>Contracts every method honours</h2>
 *
 * <ul>
 *   <li><b>Writes are server-thread only.</b> Called from elsewhere they refuse and log rather than
 *       corrupting the store.</li>
 *   <li><b>Queries never expose mutable collections.</b></li>
 *   <li><b>Nothing here throws at an integration.</b> A dialogue evaluation, a quest condition, or a
 *       reward claim must never crash because of this mod; failures come back as a documented
 *       fallback or a typed failure result.</li>
 *   <li><b>Unknown player or community reads as absent or zero</b>, per each method's documentation.
 *       There is no meaningful difference between "no record" and "a stranger".</li>
 * </ul>
 *
 * <h2>Versioning</h2>
 *
 * <p>{@link #getApiVersion()} lets a bridge refuse an incompatible future version gracefully instead
 * of dying on a {@code NoSuchMethodError}. Bump it only for a breaking change to these signatures;
 * {@code API.md} documents what each version guarantees.
 *
 * <p><b>This is version 2.</b> The public event types in {@code api.event} now extend NeoForge's
 * event base rather than Forge's, so the bytecode a bridge compiled against version 1 no longer
 * links: a companion written against 1 must re-target this API and recompile, not merely re-resolve.
 */
public final class McaReputationApi {

    /** Incremented only on a breaking change to this class's signatures (§25). */
    private static final int API_VERSION = 2;

    private McaReputationApi() {
    }

    /** The binary API generation. Bridges should refuse anything they were not written against. */
    public static int getApiVersion() {
        return API_VERSION;
    }

    /** Whether the reputation system is switched on. False means every query returns its neutral value. */
    public static boolean isEnabled() {
        return McaReputationConfig.enabled();
    }

    /**
     * Whether the reputation system is switched on and currently accepts writes attributed to
     * {@code source}'s mod namespace (§23's per-companion integration switches).
     *
     * <p>Read-only and server-free: safe to call from setup, capability negotiation, or authority
     * checks without a {@code MinecraftServer} and without invoking a mutating entry point. Returns
     * {@code false} when the master switch ({@link #isEnabled()}) is off or when {@code source}'s
     * companion switch is off; sources with no dedicated switch (or {@code null}) follow
     * {@link #isEnabled()}.
     *
     * <p>Additive to API version 2; {@link #getApiVersion()} deliberately does not move.
     *
     * @since MCA: Reputation 0.7.1
     */
    public static boolean isIntegrationEnabled(@Nullable ResourceLocation source) {
        try {
            return isEnabled() && integrationEnabled(source);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] isIntegrationEnabled failed; returning false", t);
            return false;
        }
    }

    /**
     * Whether requests attributed to this source's mod are currently accepted (§23's
     * {@code enableQuestsIntegration} / {@code enableConversationsIntegration} /
     * {@code enableCrimeIntegration} / {@code enableCorpsesIntegration} /
     * {@code enableKingdomsIntegration} / {@code enableTownsteadIntegration}). Sources from any other
     * namespace — the core hooks, commands, other third-party mods — are always accepted.
     */
    private static boolean integrationEnabled(@Nullable ResourceLocation source) {
        if (source == null) {
            return true;
        }
        if (McaReputation.QUESTS_MOD_ID.equals(source.getNamespace())) {
            return McaReputationConfig.questsIntegrationEnabled();
        }
        if (McaReputation.CONVERSATIONS_MOD_ID.equals(source.getNamespace())) {
            return McaReputationConfig.conversationsIntegrationEnabled();
        }
        if (McaReputation.CRIME_MOD_ID.equals(source.getNamespace())) {
            return McaReputationConfig.crimeIntegrationEnabled();
        }
        if (McaReputation.CORPSES_MOD_ID.equals(source.getNamespace())) {
            return McaReputationConfig.corpsesIntegrationEnabled();
        }
        if (McaReputation.KINGDOMS_MOD_ID.equals(source.getNamespace())
                || McaReputation.LEGACY_KINGDOMS_MOD_ID.equals(source.getNamespace())) {
            return McaReputationConfig.kingdomsIntegrationEnabled();
        }
        if (McaReputation.TOWNSTEAD_MOD_ID.equals(source.getNamespace())) {
            return McaReputationConfig.townsteadIntegrationEnabled();
        }
        return true;
    }

    // ------------------------------------------------------------------
    // Core-incident authority
    // ------------------------------------------------------------------

    /**
     * Claims one or more {@linkplain CoreIncidentKind core detection kinds} for a companion mod, so
     * this mod stops detecting them itself (§20, §25.1).
     *
     * <p>This exists to solve double detection and nothing else. Two mods watching the same
     * {@code LivingDamageEvent.Post} and both filing an assault charge one punch twice, and neither
     * can fix that alone. The claimant files the equivalent incident through {@link #record} instead;
     * because it is the same incident type, scores, decay, gossip, witnesses and the ledger are
     * unchanged.
     *
     * <p>Call at mod setup. Hold the returned handle: closing it is the only way to withdraw the
     * claim, after which detection resumes here on the very next event.
     *
     * @return the handle that withdraws the claim; never null
     * @since MCA: Reputation 0.3.0
     */
    public static CoreIncidentAuthorityRegistration registerCoreIncidentAuthority(CoreIncidentAuthority authority) {
        return CoreIncidentAuthorities.register(authority);
    }

    /**
     * What this build can currently do, in one object a bridge can negotiate against (§6).
     *
     * <p>Additive to API version 1, which deliberately does not move (D4): a companion probes for this
     * method and falls back to its own assumptions without it. {@link ReputationCapabilities#nativeKinds}
     * lists the kinds this mod is still detecting itself right now — enabled by config and not
     * effectively claimed — so a claimant can confirm its claim took effect rather than trusting it.
     *
     * @since MCA: Reputation 0.4.1
     */
    public static ReputationCapabilities capabilities(MinecraftServer server) {
        boolean enabled = isEnabled();
        Set<CoreIncidentKind> nativeKinds = new LinkedHashSet<>();
        Map<CoreIncidentKind, Optional<ResourceLocation>> claimants = new LinkedHashMap<>();
        Optional<String> readinessReason = Optional.empty();
        try {
            for (CoreIncidentAuthorities.AuthorityStatus status : CoreIncidentAuthorities.inspect()) {
                Optional<ResourceLocation> claimant = status.claimed()
                        ? status.claimantId().map(ResourceLocation::tryParse)
                        : Optional.empty();
                claimants.put(status.kind(), claimant);
                if (enabled && claimant.isEmpty() && detectsNatively(status.kind())) {
                    nativeKinds.add(status.kind());
                }
            }
            if (!enabled) {
                readinessReason = Optional.of("mcareputation is disabled in the common config");
            } else if (server == null) {
                readinessReason = Optional.of("no server is running; only static capabilities are known");
            }
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] capabilities failed; reporting what is known", t);
            readinessReason = Optional.of("capability inspection failed: " + t);
        }
        return new ReputationCapabilities(API_VERSION, enabled,
                McaReputationConfig.scoreDecayEnabled(), McaReputationConfig.villagerOpinionEnabled(),
                featureSet(Set.of(ReputationCapabilities.FEATURE_STANDING_CHANGE,
                        ReputationCapabilities.FEATURE_EFFECTIVE_AUTHORITY,
                        ReputationCapabilities.FEATURE_DUPLICATE_IDENTITY,
                        ReputationCapabilities.FEATURE_SUPERSEDE,
                        ReputationCapabilities.FEATURE_OCCURRENCE_TIME,
                        ReputationCapabilities.FEATURE_RECEIPTS,
                        ReputationCapabilities.FEATURE_DELIVERY,
                        ReputationCapabilities.FEATURE_READ_ONLY_LOOKUP,
                        ReputationCapabilities.FEATURE_SPEAKER_QUERY,
                        ReputationCapabilities.FEATURE_BOUND_RESOLUTION,
                        ReputationCapabilities.FEATURE_TITLE_SYNC,
                        ReputationCapabilities.FEATURE_LADDER_HIGH_WATER,
                        ReputationCapabilities.FEATURE_GOSSIP_STORY,
                        ReputationCapabilities.FEATURE_INCIDENT_EXEMPTIONS)),
                nativeKinds, claimants, readinessReason);
    }

    /**
     * The stable feature set plus the profile features, when those are actually live.
     *
     * <p>The profile rows are conditional and the older rows are not, and the difference is what a
     * companion does with them. Every row above is true of this binary whatever the config says, so
     * withdrawing one would only make a bridge re-probe. A profile feature, in contrast, cannot
     * answer at all while profiles are switched off or no pack has published content — advertising
     * it then would make a consumer skip the authored fallback it needs and treat an unavailable
     * result as a negative answer. The stable half of that information is not lost: it is in
     * {@link #profileCapabilities}, which keeps reporting {@code supported} through a temporary
     * disablement exactly as §14.4 requires.
     */
    private static Set<String> featureSet(Set<String> stable) {
        if (!ProfileService.live(McaReputationConfig.snapshot())) {
            return stable;
        }
        Set<String> features = new LinkedHashSet<>(stable);
        features.addAll(ProfileService.FEATURES);
        return features;
    }

    /** Whether the core hook behind a kind is switched on at all (§23's {@code core_events} block). */
    private static boolean detectsNatively(CoreIncidentKind kind) {
        return switch (kind) {
            case MCA_VILLAGER_ASSAULT -> McaReputationConfig.coreAssaultEnabled();
            case MCA_VILLAGER_KILL -> McaReputationConfig.coreKillingEnabled();
            case MCA_VILLAGER_RESCUE -> McaReputationConfig.coreRescueEnabled();
            case MCA_VILLAGER_CURE -> McaReputationConfig.coreCureEnabled();
            case MCA_RAID_REPELLED -> McaReputationConfig.coreRaidEnabled();
            case PLAYER_KILL_IN_VILLAGE -> McaReputationConfig.corePvpEnabled();
        };
    }

    /**
     * Whether a companion is currently detecting this kind, leaving this mod stood down for it.
     *
     * <p>The question a claimant asks straight after registering, to confirm the claim actually took —
     * and the question an operator is really asking when villager assaults stop appearing in the
     * ledger. Also drives {@code /mcareputation debug authorities}.
     *
     * <p>False when nobody has claimed it, when every claimant's own configuration currently says it
     * is not detecting, and when a claimant threw while being asked. That last case is deliberate:
     * detection staying here risks a visible duplicate, whereas assuming the claim held would lose the
     * deed silently.
     *
     * @since MCA: Reputation 0.3.0
     */
    public static boolean hasExternalAuthority(CoreIncidentKind kind) {
        return CoreIncidentAuthorities.isClaimed(kind);
    }

    // ------------------------------------------------------------------
    // Communities
    // ------------------------------------------------------------------

    /** The community an MCA villager belongs to, or empty (§12.2). */
    public static Optional<CommunityKey> resolveCommunity(Entity villager) {
        try {
            return CommunityResolver.resolve(villager);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] resolveCommunity(entity) failed; returning empty", t);
            return Optional.empty();
        }
    }

    /** The nearest community to a position within {@code radius}, or empty. */
    public static Optional<CommunityKey> resolveCommunity(ServerLevel level, BlockPos pos, int radius) {
        try {
            return CommunityResolver.resolveNearest(level, pos, radius);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] resolveCommunity(level,pos) failed; returning empty", t);
            return Optional.empty();
        }
    }

    /** Every community this player has a record for. Empty list for an unknown player. */
    public static List<CommunityKey> knownCommunities(MinecraftServer server, UUID player) {
        try {
            return dev.otectus.mcareputation.state.ReputationSavedData.get(server).player(player)
                    .map(record -> List.copyOf(record.communityKeys()))
                    .orElseGet(List::of);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] knownCommunities failed; returning empty", t);
            return List.of();
        }
    }

    /**
     * A read-only, point-in-time list of every canonical local standing for explicit migration tools.
     * This does not create records, reconcile decay, emit events, or mark the store dirty.
     */
    public static List<StandingBaseline> standingBaselines(MinecraftServer server) {
        try {
            if (server == null || !server.isSameThread()) return List.of();
            return ReputationSavedData.get(server).standingBaselines();
        } catch (Throwable t) {
            McaReputation.LOGGER.error("[MCA: Reputation] standing baseline enumeration failed", t);
            return List.of();
        }
    }

    // ------------------------------------------------------------------
    // Reads
    // ------------------------------------------------------------------

    /**
     * A player's current standing, or empty when they have no record for this community. Decay is
     * brought up to date first, exactly as {@link #getSnapshot} does, so this, the snapshot and the
     * standing screen can never report two different numbers for the same moment (§15.1).
     */
    public static OptionalInt getScore(MinecraftServer server, UUID player, CommunityKey community) {
        try {
            return ReputationService.currentScore(server, player, canonical(server, community));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] getScore failed; returning empty", t);
            return OptionalInt.empty();
        }
    }

    /** A player's standing, treating an unknown record as {@code 0}. */
    public static int getScoreOrZero(MinecraftServer server, UUID player, CommunityKey community) {
        return getScore(server, player, community).orElse(0);
    }

    /** The full snapshot: score, tier, next tier, titles, and recent history. */
    public static Optional<ReputationSnapshot> getSnapshot(MinecraftServer server, UUID player,
                                                           CommunityKey community) {
        try {
            return ReputationService.snapshot(server, player, canonical(server, community), gameTime(server));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] getSnapshot failed; returning empty", t);
            return Optional.empty();
        }
    }

    /** Every known community's snapshot, best standing first. */
    public static List<ReputationSnapshot> getAllSnapshots(MinecraftServer server, UUID player) {
        try {
            return ReputationService.knownCommunities(server, player, gameTime(server));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] getAllSnapshots failed; returning empty", t);
            return List.of();
        }
    }

    /**
     * The current tier id on the default ladder, or {@code "stranger"}-equivalent for an unknown
     * record — the floor tier containing score zero. Never empty, so a dialogue condition always has
     * something to compare.
     */
    public static String getTierId(MinecraftServer server, UUID player, CommunityKey community) {
        try {
            return ReputationService.currentTierId(getScoreOrZero(server, player, community));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] getTierId failed; returning the floor tier", t);
            return ReputationTiers.BUILTIN_DEFAULT.tierFor(0).id();
        }
    }

    /**
     * The bounded check bias for a Conversations axis (§30.3). Only {@code trust} and {@code respect}
     * are ever non-zero, and the value is hard-clamped to ±8 whatever the datapack says. Returns
     * {@code 0} when the mod is disabled, so authored disabled-context fallbacks fire.
     */
    public static int getCheckBias(MinecraftServer server, UUID player, CommunityKey community, String axis) {
        try {
            if (!isEnabled() || !McaReputationConfig.conversationsIntegrationEnabled() || community == null) {
                return 0;
            }
            ReputationTierSet ladder = ReputationTiers.getDefault();
            return ladder.tierFor(getScoreOrZero(server, player, community)).biasFor(axis);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] getCheckBias failed; returning 0", t);
            return 0;
        }
    }

    /**
     * Whether a player's standing satisfies an authored query (§30.2, §5 F14). Unknown ids fail to match.
     *
     * <p>Not gated on the Conversations integration switch: this same method backs Reputation's own
     * standing condition and its loot condition, and a dialogue mod's toggle has no business
     * disabling either. Evaluation goes through the one truth table, so a valid community with no
     * stored record answers from the effective neutral standing and creates nothing; an unresolvable
     * community fails closed.
     */
    public static boolean matches(MinecraftServer server, UUID player, CommunityKey community,
                                  ReputationQuery query) {
        try {
            if (query == null || server == null || player == null || community == null) {
                return false;
            }
            CommunityKey resolved = canonical(server, community);
            ReputationSavedData data = ReputationSavedData.get(server);
            // Through the publishing gate: evaluating a condition must not be the read that ages the
            // ledger without telling mirrors, the outbox or the scoreboard.
            StandingAvailability.EffectiveStanding standing =
                    ReputationService.effectiveStanding(server, player, resolved);
            Set<ResourceLocation> villageTitles = Set.of();
            Set<ResourceLocation> globalTitles = Set.of();
            if (standing.state().isAvailable()) {
                var playerRecord = data.player(player);
                villageTitles = playerRecord.flatMap(record -> record.community(resolved))
                        .map(record -> record.titles()).orElseGet(Set::of);
                globalTitles = playerRecord.map(record -> record.globalTitles()).orElseGet(Set::of);
            }
            return StandingAvailability.matches(standing, query, villageTitles, globalTitles);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] matches failed; returning false", t);
            return false;
        }
    }

    /** Recent incidents, newest first, capped at {@code limit}. */
    public static List<ReputationIncidentView> recentIncidents(MinecraftServer server, UUID player,
                                                               CommunityKey community, int limit) {
        try {
            return ReputationService.recentIncidents(server, player, canonical(server, community),
                    limit, gameTime(server));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] recentIncidents failed; returning empty", t);
            return List.of();
        }
    }

    /**
     * Incidents matching a selector, in deterministic order (§29.6).
     *
     * <p><b>Fails closed</b> since 0.4.1: a selector asking for {@code known_to_speaker} with no speaker
     * to evaluate it against answers with nothing. Use
     * {@link #selectIncidents(MinecraftServer, UUID, CommunityKey, IncidentQuery, SpeakerContext)} to
     * supply one.
     */
    public static List<ReputationIncidentView> selectIncidents(MinecraftServer server, UUID player,
                                                               CommunityKey community, IncidentQuery query) {
        try {
            if (query == null) {
                return List.of();
            }
            if (query.knownToSpeaker()) {
                McaReputation.LOGGER.debug("[MCA: Reputation] selectIncidents was asked for incidents "
                        + "known to a speaker without naming one; answering with nothing");
                return List.of();
            }
            return query.select(ReputationService.recentIncidents(server, player,
                    canonical(server, community), Integer.MAX_VALUE, gameTime(server)));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] selectIncidents failed; returning empty", t);
            return List.of();
        }
    }

    /**
     * The same selection, evaluated on behalf of one villager (§6 "Speaker-aware query").
     *
     * <p>{@link IncidentQuery#knownToSpeaker()} is honoured here and only here: the speaker's own
     * knowledge, including the deterministic delay before hearsay reaches them, decides what the
     * selector can see. Without the flag the speaker is irrelevant and the answer matches the
     * four-argument form.
     *
     * @since MCA: Reputation 0.4.1
     */
    public static List<ReputationIncidentView> selectIncidents(MinecraftServer server, UUID player,
                                                               CommunityKey community, IncidentQuery query,
                                                               SpeakerContext speaker) {
        try {
            return ReputationService.selectIncidents(server, player, canonical(server, community),
                    query, speaker, gameTime(server));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] selectIncidents failed; returning empty", t);
            return List.of();
        }
    }

    /**
     * The speaker a villager entity stands for, with residency resolved exactly as
     * {@link #villagerKnows} resolves it. Empty when the villager belongs to no community this mod can
     * name.
     *
     * @since MCA: Reputation 0.4.1
     */
    public static Optional<SpeakerContext> speakerContext(MinecraftServer server, Entity villager) {
        try {
            if (server == null || villager == null) {
                return Optional.empty();
            }
            UUID canonicalId = CanonicalActorIds.of(villager);
            return resolveCommunity(villager).map(community -> {
                CommunityKey resolved = canonical(server, community);
                return new SpeakerContext(canonicalId,
                        isResidentEntity(server, resolved, villager, canonicalId));
            });
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] speakerContext failed; returning empty", t);
            return Optional.empty();
        }
    }

    /**
     * One incident, normalized into a tellable story for MCA: Conversations (§30.4).
     *
     * <p>Reputation supplies the fact, a phrase key, and its arguments; Conversations renders it in the
     * speaker's personality and locale and owns the per-teller/per-listener "already told" memory.
     * Empty when the incident is unknown or its definition carries no gossip phrase — not every deed
     * is worth a sentence.
     *
     * @param playerName the deed's actor as the speaker would name them, bound to {@code {player}}
     */
    public static Optional<dev.otectus.mcareputation.api.ExternalGossipCandidate> gossipCandidate(
            MinecraftServer server, UUID player, CommunityKey community, UUID incidentId,
            String playerName) {
        try {
            if (!McaReputationConfig.conversationsIntegrationEnabled()) {
                return Optional.empty();
            }
            return ReputationService.gossipCandidate(server, player, canonical(server, community),
                    incidentId, playerName, gameTime(server));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] gossipCandidate failed; returning empty", t);
            return Optional.empty();
        }
    }

    /**
     * The newest story this villager could tell about this player, enriched for MCA: Conversations
     * (§6 "Gossip story").
     *
     * <p>Additive to {@link #gossipCandidate}, which is untouched: an adapter that only knows the older
     * call keeps its exact behaviour. What this adds is the semantic revision that says whether the
     * village's belief about a deed has actually changed - a resolution or a supersession moves it,
     * ordinary decay does not - and the corrections a speaker should acknowledge rather than repeat.
     *
     * @since MCA: Reputation 0.4.1
     */
    public static Optional<GossipStory> gossipStory(MinecraftServer server, Entity villager, UUID player,
                                                    CommunityKey community) {
        try {
            if (!McaReputationConfig.conversationsIntegrationEnabled() || server == null
                    || villager == null || community == null) {
                return Optional.empty();
            }
            CommunityKey resolved = canonical(server, community);
            UUID canonicalId = CanonicalActorIds.of(villager);
            boolean resident = isResidentEntity(server, resolved, villager, canonicalId);
            long now = gameTime(server);
            Optional<GossipStory> story = ReputationService.gossipStory(server, player, resolved,
                    canonicalId, resident, now);
            if (story.isPresent() || canonicalId.equals(villager.getUUID())) {
                return story;
            }
            return ReputationService.gossipStory(server, player, resolved,
                    villager.getUUID(), resident, now);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] gossipStory failed; returning empty", t);
            return Optional.empty();
        }
    }

    /**
     * Whether a villager knows about an incident (§19.3). Residency is resolved from MCA, so a
     * villager who moved away keeps only what they witnessed themselves.
     */
    public static boolean villagerKnows(MinecraftServer server, Entity villager, UUID player, UUID incident) {
        try {
            Optional<CommunityKey> community = resolveCommunity(villager);
            if (community.isEmpty()) {
                return false;
            }
            CommunityKey resolved = canonical(server, community.get());
            UUID canonicalId = CanonicalActorIds.of(villager);
            boolean resident = isResidentEntity(server, resolved, villager, canonicalId);
            long now = gameTime(server);
            if (ReputationService.villagerKnows(server, player, resolved, incident,
                    canonicalId, resident, now)) {
                return true;
            }
            return !canonicalId.equals(villager.getUUID())
                    && ReputationService.villagerKnows(server, player, resolved, incident,
                    villager.getUUID(), resident, now);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] villagerKnows failed; returning false", t);
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Per-villager opinion
    // ------------------------------------------------------------------

    /**
     * What one villager personally makes of a player (§19.3), derived from the community ledger
     * through what that villager saw, was part of, or has had time to hear. Nothing is stored, and
     * nothing done to the villager directly moves it.
     *
     * <p>Empty when the feature is switched off, when the mod is disabled, or when the villager,
     * player or community could not be resolved. A villager who knows nothing — including in a village
     * with no ledger yet — answers with a present {@code VillagerOpinion} at {@code 0} and
     * {@link VillagerOpinion.OpinionBasis#NONE}, which is a different and useful answer.
     * {@link #getVillagerOpinionDetailed} says which of those cases produced an empty result.
     *
     * <p>Additive to API version 1; {@link #getApiVersion()} deliberately does not move. A companion
     * probes for this method with {@code getMethod} and degrades to village-level standing without it.
     *
     * @since MCA: Reputation 0.4.0
     */
    public static Optional<VillagerOpinion> getVillagerOpinion(MinecraftServer server, UUID player,
                                                               UUID villager, CommunityKey community) {
        return getVillagerOpinionDetailed(server, player, villager, community).opinion();
    }

    /**
     * The same answer, with the reason there is or is not one (§5 F14).
     *
     * <p>The distinction the plain overload cannot make: a villager who has simply never heard of this
     * player is {@link OpinionResult.OpinionAvailability#AVAILABLE} with a zero opinion, and a caller
     * must not answer that with public standing. Only {@code DISABLED}, {@code UNSUPPORTED} and
     * {@code UNRESOLVED} license that fallback.
     *
     * @since MCA: Reputation 0.4.1
     */
    public static OpinionResult getVillagerOpinionDetailed(MinecraftServer server, UUID player,
                                                           UUID villager, CommunityKey community) {
        try {
            if (!isEnabled() || !McaReputationConfig.villagerOpinionEnabled()) {
                return OpinionResult.unavailable(OpinionResult.OpinionAvailability.DISABLED);
            }
            if (server == null || player == null || villager == null || community == null) {
                return OpinionResult.unavailable(OpinionResult.OpinionAvailability.UNRESOLVED);
            }
            CommunityKey resolved = canonical(server, community);
            long gameTime = gameTime(server);
            // Targeted: only the community being asked about, not every community this player knows
            // (§5 F07). One villager wondering about you is no reason to age the rest of the world.
            ReputationService.reconcileCommunity(server, player, resolved, gameTime);
            var record = ReputationSavedData.get(server).player(player)
                    .flatMap(playerRecord -> playerRecord.community(resolved));
            if (record.isEmpty()) {
                return uninformedOpinion(villager, resolved);
            }
            boolean resident = CommunityResolver.isResident(server, resolved, villager);
            var opinion = dev.otectus.mcareputation.reputation.OpinionResolver.resolve(
                    record.get(), villager, resident, gameTime,
                    McaReputationConfig.minRumorDelayTicks(), McaReputationConfig.maxRumorDelayTicks(),
                    McaReputationConfig.opinionHearsayPercent(),
                    McaReputationConfig.opinionInvolvedPercent(),
                    McaReputationConfig.minimumScore(), McaReputationConfig.maximumScore());
            // The UUID overload has no entity to read a name from; the entity overload fills it in.
            return OpinionResult.available(new VillagerOpinion(villager, "", resolved,
                    opinion.score(), ReputationTiers.getDefault().tierFor(opinion.score()).id(),
                    opinion.basis(), opinion.knownIncidents()));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] getVillagerOpinion failed; returning unresolved", t);
            return OpinionResult.unavailable(OpinionResult.OpinionAvailability.UNRESOLVED);
        }
    }

    /**
     * The same question asked about a villager entity: their community is resolved from MCA, and their
     * name comes back with the answer.
     *
     * @since MCA: Reputation 0.4.0
     */
    public static Optional<VillagerOpinion> getVillagerOpinion(MinecraftServer server, UUID player,
                                                               Entity villager) {
        return getVillagerOpinionDetailed(server, player, villager).opinion();
    }

    /**
     * A valid community with no ledger: this villager genuinely knows nothing, which is a real answer
     * and not a fallback (§5 F14). Package-visible so the rule can be asserted without a server.
     */
    static OpinionResult uninformedOpinion(UUID villager, CommunityKey community) {
        return OpinionResult.available(new VillagerOpinion(villager, "", community, 0,
                ReputationTiers.getDefault().tierFor(0).id(), VillagerOpinion.OpinionBasis.NONE, 0));
    }

    /**
     * The entity overload of {@link #getVillagerOpinionDetailed(MinecraftServer, UUID, UUID,
     * CommunityKey)}. A villager whose community cannot be resolved is {@code UNRESOLVED}, never a
     * silent zero.
     *
     * @since MCA: Reputation 0.4.1
     */
    public static OpinionResult getVillagerOpinionDetailed(MinecraftServer server, UUID player,
                                                           Entity villager) {
        try {
            if (villager == null) {
                return OpinionResult.unavailable(OpinionResult.OpinionAvailability.UNRESOLVED);
            }
            Optional<CommunityKey> community = resolveCommunity(villager);
            if (community.isEmpty()) {
                return OpinionResult.unavailable(OpinionResult.OpinionAvailability.UNRESOLVED);
            }
            UUID canonicalId = CanonicalActorIds.of(villager);
            OpinionResult result = getVillagerOpinionDetailed(server, player, canonicalId,
                    community.get());
            if (!canonicalId.equals(villager.getUUID())
                    && result.opinion().map(op -> op.basis() == VillagerOpinion.OpinionBasis.NONE).orElse(false)) {
                OpinionResult raw = getVillagerOpinionDetailed(server, player, villager.getUUID(),
                        community.get());
                if (raw.opinion().map(op -> op.basis() != VillagerOpinion.OpinionBasis.NONE).orElse(false)) {
                    result = raw;
                }
            }
            return new OpinionResult(result.availability(), result.opinion()
                    .map(opinion -> new VillagerOpinion(canonicalId,
                            villager.getName().getString(), opinion.community(), opinion.opinion(),
                            opinion.tierId(), opinion.basis(), opinion.knownIncidents())));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] getVillagerOpinion(entity) failed; returning "
                    + "unresolved", t);
            return OpinionResult.unavailable(OpinionResult.OpinionAvailability.UNRESOLVED);
        }
    }

    /**
     * The bounded check bias for a Conversations axis, read from the <em>villager's own</em> opinion
     * tier rather than the village's (§30.3). Same ±8 ceiling and the same two axes as
     * {@link #getCheckBias}; {@code 0} whenever opinion is unavailable, so an authored fallback fires.
     *
     * <p>Since 0.6.0 this is the <b>canonical resolved term</b> (§13.2, §16.2): when a profile answer
     * is available the rung is picked from the villager's facet-aware final opinion rather than from
     * their scalar one. Still exactly one term — the facet interpretation is inside that opinion, not
     * a bonus beside this bias — and still within ±8, because a rung's authored bias is all that ever
     * leaves this method. With profiles disabled, unpublished or unresolvable the pre-0.6.0 answer is
     * returned unchanged, and the villager-opinion switch gates both.
     *
     * @since MCA: Reputation 0.4.0
     */
    public static int getOpinionBias(MinecraftServer server, UUID player, UUID villager,
                                     CommunityKey community, String axis) {
        try {
            if (!McaReputationConfig.conversationsIntegrationEnabled()) {
                return 0;
            }
            if (!isEnabled() || !McaReputationConfig.villagerOpinionEnabled()) {
                // The switch this term has always obeyed: a facet-aware opinion is still an opinion,
                // and an operator who turned villager opinion off did not ask for one (§20).
                return 0;
            }
            ReputationTierSet ladder = ReputationTiers.getDefault();
            // §16.2: replace the previous opinion term with the canonical resolved one where it
            // exists, never add both. The facet interpretation is already inside finalOpinion, so
            // this stays one term picked from one rung of the ladder — within ±8 under the maximal
            // facet term as much as under none at all (§13.2).
            ProfileQueryResult<VillagerProfileSnapshot> profiled =
                    getVillagerProfileDetailed(server, player, villager, community);
            if (profiled.isAvailable()) {
                return dev.otectus.mcareputation.reputation.OpinionResolver.externalCheckBias(ladder,
                        profiled.value().orElseThrow().finalOpinion(), axis);
            }
            // Profiles disabled, unpublished or unresolvable: the pre-0.6.0 term, unchanged.
            return getVillagerOpinion(server, player, villager, community)
                    .map(opinion -> dev.otectus.mcareputation.reputation.OpinionResolver
                            .externalCheckBias(ladder, opinion.opinion(), axis))
                    .orElse(0);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] getOpinionBias failed; returning 0", t);
            return 0;
        }
    }

    // ------------------------------------------------------------------
    // Writes
    // ------------------------------------------------------------------

    /** Records one deed. The only way to change canonical standing (§8, §18). */
    public static ReputationResult record(ReputationRequest request) {
        if (request != null && !integrationEnabled(request.source())) {
            return TownsteadIntake.deed(request,
                    ReputationResult.rejected(ReputationResult.Reason.DISABLED, request.community()), true);
        }
        return TownsteadIntake.deed(request, ReputationService.record(request), false);
    }

    /**
     * Records one deed under a producer-owned operation identity, and answers with a receipt
     * (§5 F03, §6 "Incident delivery").
     *
     * <p>Use this instead of {@link #record} when the delivery has to be exactly-once across a crash.
     * Replaying the same {@code namespace + player + community + operationKey} returns the first
     * delivery's answer — including for an operation that produced no incident at all, which a dedupe
     * key alone cannot express. {@link #receiptFloor} says how far back that memory reaches.
     *
     * @since MCA: Reputation 0.4.1
     */
    public static DeliveryOutcome deliver(IncidentDelivery delivery) {
        if (delivery != null && !integrationEnabled(delivery.request().source())) {
            return TownsteadIntake.delivery(delivery.request(), DeliveryOutcome.of(ReceiptOutcome.REFUSED_DISABLED,
                    ReputationResult.rejected(ReputationResult.Reason.DISABLED,
                            delivery.request().community())), true);
        }
        return TownsteadIntake.delivery(delivery == null ? null : delivery.request(),
                ReputationService.deliver(delivery), false);
    }

    /**
     * Delivers one explicit companion-owned semantic effect to one community with a durable receipt.
     * The operation key is scoped by producer namespace, player and community, so a retry cannot
     * duplicate the local effect and no other community is changed.
     */
    public static DeliveryOutcome deliverStandingEffect(MinecraftServer server, UUID player,
                                                         CommunityKey community, int delta,
                                                         ResourceLocation source, String operationKey,
                                                         long producerRevision, String description) {
        try {
            ResourceLocation incident = ResourceLocation.fromNamespaceAndPath("mcareputation", "situation_resolved");
            ReputationRequest request = ReputationRequest.builder(server, player, community, incident, source)
                    .dedupeKey(operationKey)
                    .delta(delta)
                    .context("semantic_effect", description == null ? "" : description)
                    .build();
            return deliver(new IncidentDelivery(request, source.getNamespace(), operationKey,
                    producerRevision));
        } catch (Throwable throwable) {
            McaReputation.LOGGER.error("[MCA: Reputation] semantic standing effect delivery failed", throwable);
            return DeliveryOutcome.of(ReceiptOutcome.REFUSED_INVALID,
                    ReputationResult.rejected(ReputationResult.Reason.INVALID, community));
        }
    }

    /**
     * The receipt for one operation, or empty when this side has no memory of it. Strictly read-only:
     * it creates no player record, reconciles nothing, and posts no event.
     *
     * <p>The namespaced identity is tried first and the legacy unnamespaced form second, so an
     * operation key written before receipts existed still resolves.
     *
     * @since MCA: Reputation 0.4.1
     */
    public static Optional<ReceiptView> findReceipt(MinecraftServer server, String namespace, UUID player,
                                                    CommunityKey community, String operationKey) {
        try {
            return ReputationService.findReceipt(server, namespace, player,
                    readOnlyCanonical(server, community), operationKey);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] findReceipt failed; returning empty", t);
            return Optional.empty();
        }
    }

    /**
     * One incident, read exactly as stored. Strictly read-only, which is the whole point: the probe
     * this replaces could create the record it was asked about.
     *
     * @since MCA: Reputation 0.4.1
     */
    public static Optional<ReputationIncidentView> findIncident(MinecraftServer server, UUID player,
                                                                CommunityKey community, UUID incidentId) {
        try {
            return ReputationService.findIncidentView(server, player,
                    readOnlyCanonical(server, community), incidentId);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] findIncident failed; returning empty", t);
            return Optional.empty();
        }
    }

    /**
     * The oldest occurrence time this player's receipts can still answer for, or empty while nothing
     * has been forgotten. A producer whose operation predates the floor knows it must recover
     * explicitly rather than trusting a "never seen" answer (§5 F09).
     *
     * @since MCA: Reputation 0.4.1
     */
    public static OptionalLong receiptFloor(MinecraftServer server, UUID player) {
        try {
            return ReputationService.receiptFloor(server, player);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] receiptFloor failed; returning empty", t);
            return OptionalLong.empty();
        }
    }

    /**
     * Records a deed that absorbs an earlier one, as one encounter rather than two (§5 F05).
     *
     * <p>The seam the native fatal-encounter path itself uses, so a producer that owns crime files the
     * same shape of transaction: one fold, one record, one standing change. When the spec does not
     * validate the successor is still recorded on its own — a real deed is never dropped for a
     * bookkeeping mismatch.
     *
     * @since MCA: Reputation 0.4.1
     */
    public static ReputationResult recordSuperseding(ReputationRequest successor, SupersedeSpec spec) {
        if (successor != null && !integrationEnabled(successor.source())) {
            return TownsteadIntake.deed(successor,
                    ReputationResult.rejected(ReputationResult.Reason.DISABLED, successor.community()), true);
        }
        return TownsteadIntake.deed(successor, ReputationService.recordSuperseding(successor, spec), false);
    }

    /** Moves an incident to a stronger status (§15.2). Idempotent; a weaker status is refused. */
    public static ResolutionResult resolve(MinecraftServer server, UUID player, CommunityKey community,
                                           UUID incident, IncidentStatus status, ResourceLocation source) {
        if (!integrationEnabled(source)) {
            return TownsteadIntake.resolution(server, source, community,
                    ResolutionResult.notApplied(ResolutionResult.Reason.DISABLED), true);
        }
        return TownsteadIntake.resolution(server, source, community,
                ReputationService.resolve(server, player, community, incident, status, source, gameTime(server)),
                false);
    }

    /** Resolves whichever incident a selector picks — server-side and deterministic (§29.6). */
    public static ResolutionResult resolveBySelector(MinecraftServer server, UUID player,
                                                     CommunityKey community, IncidentQuery selector,
                                                     IncidentStatus status, ResourceLocation source) {
        if (!integrationEnabled(source)) {
            return TownsteadIntake.resolution(server, source, community,
                    ResolutionResult.notApplied(ResolutionResult.Reason.DISABLED), true);
        }
        return TownsteadIntake.resolution(server, source, community,
                ReputationService.resolveBySelector(server, player, community, selector, status, source,
                        gameTime(server)), false);
    }

    /**
     * The same, with a speaker so a {@code known_to_speaker} selector can be evaluated rather than
     * refused (§6 "Speaker-aware query").
     *
     * @since MCA: Reputation 0.4.1
     */
    public static ResolutionResult resolveBySelector(MinecraftServer server, UUID player,
                                                     CommunityKey community, IncidentQuery selector,
                                                     SpeakerContext speaker, IncidentStatus status,
                                                     ResourceLocation source) {
        if (!integrationEnabled(source)) {
            return TownsteadIntake.resolution(server, source, community,
                    ResolutionResult.notApplied(ResolutionResult.Reason.DISABLED), true);
        }
        return TownsteadIntake.resolution(server, source, community,
                ReputationService.resolveBySelector(server, player, community, selector, speaker, status,
                        source, gameTime(server)), false);
    }

    /**
     * Resolves one incident named by id, exactly once per operation key (§6 "Bound resolution").
     *
     * <p>What a committed reward should use. A selector discovers an incident; this one binds to the
     * one already discovered, so a retry after a crash cannot pick a different record, and a replay of
     * the same {@code operationKey} returns the settled answer without moving anything a second time.
     * A superseded record is refused: its weight belongs to the incident that absorbed it.
     *
     * @param source names the producer; its namespace scopes the operation key
     * @since MCA: Reputation 0.4.1
     */
    public static ResolutionResult resolveBound(MinecraftServer server, UUID player, CommunityKey community,
                                                UUID incidentId, IncidentStatus status,
                                                ResourceLocation source, String operationKey) {
        if (!integrationEnabled(source)) {
            return TownsteadIntake.resolution(server, source, community,
                    ResolutionResult.notApplied(ResolutionResult.Reason.DISABLED), true);
        }
        return TownsteadIntake.resolution(server, source, community,
                ReputationService.resolveBound(server, player, community, incidentId, status, source,
                        operationKey, gameTime(server)), false);
    }

    // ------------------------------------------------------------------
    // Titles
    // ------------------------------------------------------------------

    /**
     * Whether the player holds a title. With {@code community} empty, answers "anywhere" — which is
     * what a dialogue condition without a village context means.
     */
    public static boolean hasTitle(MinecraftServer server, UUID player, ResourceLocation title,
                                   Optional<CommunityKey> community) {
        try {
            return TitleService.hasTitle(server, player, title,
                    community.map(key -> readOnlyCanonical(server, key)).orElse(null));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] hasTitle failed; returning false", t);
            return false;
        }
    }

    /**
     * Every global title this player holds, for a caller with no village in hand.
     *
     * <p>Strictly read-only and record-safe: an offline or entirely unknown player answers with an
     * empty set, and no record is created to say so.
     *
     * @since MCA: Reputation 0.4.1
     */
    public static Set<ResourceLocation> globalTitles(MinecraftServer server, UUID player) {
        try {
            if (server == null || player == null) {
                return Set.of();
            }
            return TitleService.globalTitles(server, player);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] globalTitles failed; returning empty", t);
            return Set.of();
        }
    }

    /**
     * The highest tier this player has ever reached with a community on one ladder (§6 "Title
     * synchronization"). Empty when they have never been ranked on it.
     *
     * @since MCA: Reputation 0.4.1
     */
    public static Optional<String> highWaterTierId(MinecraftServer server, UUID player,
                                                   CommunityKey community, ResourceLocation ladder) {
        try {
            return ReputationService.tierHighWater(server, player, readOnlyCanonical(server, community), ladder);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] highWaterTierId failed; returning empty", t);
            return Optional.empty();
        }
    }

    /** @return true when newly granted. */
    public static boolean grantTitle(MinecraftServer server, UUID player, ResourceLocation title,
                                     @Nullable CommunityKey community) {
        try {
            return TitleService.grant(server, player, server.getPlayerList().getPlayer(player),
                    community, title);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] grantTitle failed; nothing granted", t);
            return false;
        }
    }

    /** @return true when it was held and removed. */
    public static boolean revokeTitle(MinecraftServer server, UUID player, ResourceLocation title,
                                      @Nullable CommunityKey community) {
        try {
            return TitleService.revoke(server, player, community, title);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] revokeTitle failed; nothing revoked", t);
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Integration plumbing
    // ------------------------------------------------------------------

    // ------------------------------------------------------------------
    // Public profiles (§14.3)
    // ------------------------------------------------------------------

    /**
     * What the profile feature can do right now (§14.4).
     *
     * <p>Answer the readiness question here rather than by reflecting over methods or guessing from
     * the mod version: {@link ProfileCapabilities#ready()} is the one boolean that means "a profile
     * query asked now will return a real answer". A null server answers with the static half, so a
     * companion may call this from common setup.
     *
     * <p>Deliberately not gated on {@code enableConversationsIntegration} (R02). That switch belongs
     * to one adapter; turning it off must not disable quest eligibility, admin inspection, or this
     * mod's own queries.
     *
     * @since MCA: Reputation 0.6.0
     */
    public static ProfileCapabilities profileCapabilities(@Nullable MinecraftServer server) {
        try {
            return ProfileService.capabilities(McaReputationConfig.snapshot(),
                    server == null ? null : ReputationSavedData.get(server));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] profileCapabilities failed; reporting the "
                    + "static half", t);
            return ProfileService.capabilities(null, null);
        }
    }

    /**
     * A community's public profile for one player: recognition, facets, dominant traits, revisions
     * and coverage (§14.3).
     *
     * <p>Detailed by design, with no convenience zero beside it. "This player has no recognition
     * here" and "we cannot say" are different facts, and a gate that reads an ambiguous zero as the
     * first will eventually admit a player on the strength of a disabled feature. Reconciles the
     * community it was asked about through the canonical gate, creates no player or community record,
     * and synthesises a neutral read model — unsaved — for a valid combination that has none.
     *
     * @since MCA: Reputation 0.6.0
     */
    public static ProfileQueryResult<ProfileSnapshot> getProfileDetailed(MinecraftServer server,
                                                                         UUID player,
                                                                         CommunityKey community) {
        try {
            if (server == null) {
                return ProfileQueryResult.unavailable(ProfileAvailability.UNRESOLVED,
                        "unresolved_target");
            }
            CommunityKey resolved = canonical(server, community);
            reconcileForRead(server, player, resolved);
            return ProfileService.profile(McaReputationConfig.snapshot(),
                    ReputationSavedData.get(server), player, resolved, gameTime(server), false);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] getProfileDetailed failed; returning "
                    + "unavailable", t);
            return ProfileQueryResult.unavailable(ProfileAvailability.ERROR, "internal_error");
        }
    }

    /**
     * The stored profile exactly as it sits on disk, for diagnostics (§14.3).
     *
     * <p>Strictly read-only: the gate is entered with {@code INSPECT}, so neither clock moves,
     * neither ledger ages, no tracker retires and nothing is marked dirty. A diagnostic that changed
     * the state it reports would be worse than no diagnostic.
     *
     * @since MCA: Reputation 0.6.0
     */
    public static ProfileQueryResult<ProfileSnapshot> inspectStoredProfile(MinecraftServer server,
                                                                           UUID player,
                                                                           CommunityKey community) {
        try {
            if (server == null) {
                return ProfileQueryResult.unavailable(ProfileAvailability.UNRESOLVED,
                        "unresolved_target");
            }
            return ProfileService.profile(McaReputationConfig.snapshot(),
                    ReputationSavedData.get(server), player, readOnlyCanonical(server, community),
                    gameTime(server), true);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] inspectStoredProfile failed; returning "
                    + "unavailable", t);
            return ProfileQueryResult.unavailable(ProfileAvailability.ERROR, "internal_error");
        }
    }

    /**
     * What one villager makes of a player's public profile, from the evidence that villager actually
     * knows (§13).
     *
     * <p>The filtering happens before the aggregation, not after: the community's facet vector is
     * never computed and scaled down, because the shape of that vector is itself evidence of events
     * this speaker may never have learned (§13.1). A villager who knows nothing answers
     * {@code AVAILABLE} with an empty profile and a zero opinion — a real answer, and one a caller
     * must <b>not</b> replace with the community-wide view (§13.3).
     *
     * @since MCA: Reputation 0.6.0
     */
    public static ProfileQueryResult<VillagerProfileSnapshot> getVillagerProfileDetailed(
            MinecraftServer server, UUID player, UUID villager, CommunityKey community) {
        try {
            if (server == null || villager == null || community == null) {
                return ProfileQueryResult.unavailable(ProfileAvailability.UNRESOLVED,
                        villager == null ? "no_speaker_context" : "unresolved_target");
            }
            // Traits from the loaded villager this UUID names, through the same resolver the entity
            // overload uses (§13.2). An unloaded villager interprets neutrally rather than being
            // guessed at, and no chunk is loaded to find one.
            return villagerProfile(server, player, villager, community,
                    VillagerProfileResolver.traits(server, community, villager));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] getVillagerProfileDetailed failed; returning "
                    + "unavailable", t);
            return ProfileQueryResult.unavailable(ProfileAvailability.ERROR, "internal_error");
        }
    }

    /**
     * The same question asked about a villager entity: their community and residency are resolved
     * here, so the entity and UUID entry points answer identically for the same loaded villager
     * (§13.2).
     *
     * <p>A villager belonging to no community this mod can name is {@code UNRESOLVED}, never a silent
     * zero and never the nearest village's profile.
     *
     * @since MCA: Reputation 0.6.0
     */
    public static ProfileQueryResult<VillagerProfileSnapshot> getVillagerProfileDetailed(
            MinecraftServer server, UUID player, Entity villager) {
        try {
            if (villager == null) {
                return ProfileQueryResult.unavailable(ProfileAvailability.UNRESOLVED,
                        "no_speaker_context");
            }
            Optional<CommunityKey> community = resolveCommunity(villager);
            if (community.isEmpty()) {
                return ProfileQueryResult.unavailable(ProfileAvailability.UNRESOLVED,
                        "unresolved_community");
            }
            if (server == null) {
                return ProfileQueryResult.unavailable(ProfileAvailability.UNRESOLVED,
                        "unresolved_target");
            }
            // Read from the entity in hand rather than found again by UUID. The two agree because the
            // UUID overload's lookup resolves this same loaded entity and both then go through one
            // resolver; reading it here also answers correctly for a villager whose dimension is not
            // the community's.
            CommunityKey resolved = canonical(server, community.get());
            UUID canonicalId = CanonicalActorIds.of(villager);
            boolean resident = isResidentEntity(server, resolved, villager, canonicalId);
            VillagerProfileResolver.ObserverTraits traits = VillagerProfileResolver.traits(villager);
            reconcileForRead(server, player, resolved);
            ProfileQueryResult<VillagerProfileSnapshot> result = ProfileService.speakerProfile(
                    McaReputationConfig.snapshot(), ReputationSavedData.get(server), player, resolved,
                    SpeakerContext.of(canonicalId, resident), traits, gameTime(server));
            if (!canonicalId.equals(villager.getUUID())
                    && result.value().map(v -> v.knownIncidents() == 0).orElse(false)) {
                ProfileQueryResult<VillagerProfileSnapshot> raw = ProfileService.speakerProfile(
                        McaReputationConfig.snapshot(), ReputationSavedData.get(server), player, resolved,
                        SpeakerContext.of(villager.getUUID(), resident), traits, gameTime(server));
                if (raw.value().map(v -> v.knownIncidents() > 0).orElse(false)) {
                    return raw;
                }
            }
            return result;
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] getVillagerProfileDetailed(entity) failed; "
                    + "returning unavailable", t);
            return ProfileQueryResult.unavailable(ProfileAvailability.ERROR, "internal_error");
        }
    }

    /**
     * The one body behind both {@code getVillagerProfileDetailed} overloads (§13.2).
     *
     * <p>Residency is resolved the same way {@link #villagerKnows} resolves it, and the traits are
     * already resolved by the caller through {@link VillagerProfileResolver}, so the only difference
     * between the two entry points is where the entity came from.
     */
    private static ProfileQueryResult<VillagerProfileSnapshot> villagerProfile(MinecraftServer server,
            UUID player, UUID villager, CommunityKey community,
            VillagerProfileResolver.ObserverTraits traits) {
        CommunityKey resolved = canonical(server, community);
        boolean resident = CommunityResolver.isResident(server, resolved, villager);
        reconcileForRead(server, player, resolved);
        return ProfileService.speakerProfile(McaReputationConfig.snapshot(),
                ReputationSavedData.get(server), player, resolved,
                SpeakerContext.of(villager, resident), traits, gameTime(server));
    }

    /**
     * Whether a player's public profile satisfies an authored predicate (§14.5).
     *
     * <p>Every clause is ANDed. An unknown facet or recognition tier fails closed — a typo cannot
     * open a gate — and an unobserved facet is not negative evidence, so a "nonviolent" requirement
     * is not satisfied by a community that has simply never seen this player. A clause that depends
     * on complete history refuses distinguishably on a save whose history is not complete, so the
     * authored fallback runs instead of a wrong answer.
     *
     * <p>Not gated on the Conversations integration switch: this same predicate backs quest
     * eligibility and admin inspection (R02).
     *
     * @since MCA: Reputation 0.6.0
     */
    public static ProfileQueryResult<Boolean> matchesProfile(MinecraftServer server, UUID player,
                                                             CommunityKey community,
                                                             ProfileQuery query) {
        try {
            if (server == null) {
                return ProfileQueryResult.unavailable(ProfileAvailability.UNRESOLVED,
                        "unresolved_target");
            }
            CommunityKey resolved = canonical(server, community);
            reconcileForRead(server, player, resolved);
            return ProfileService.matches(McaReputationConfig.snapshot(),
                    ReputationSavedData.get(server), player, resolved, query, gameTime(server));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] matchesProfile failed; returning unavailable", t);
            return ProfileQueryResult.unavailable(ProfileAvailability.ERROR, "internal_error");
        }
    }

    /**
     * The same predicate, evaluated against what one villager knows (§13.1, §14.5).
     *
     * <p><b>Never widens.</b> A missing or unresolvable {@link SpeakerContext} answers
     * {@code UNRESOLVED} rather than falling back to the community profile: a speaker-scoped gate
     * that quietly became a community gate is how a stranger gets treated as a friend, and §13.3
     * forbids it outright. A valid zero speaker view stays zero.
     *
     * <p>The community is an explicit argument because {@link SpeakerContext} does not carry one —
     * it names a villager and their residency, and "which village is this question about" is a
     * separate fact. Use {@link #matchesSpeakerProfile(MinecraftServer, UUID, Entity, ProfileQuery)}
     * to have both resolved from a loaded villager.
     *
     * @since MCA: Reputation 0.6.0
     */
    public static ProfileQueryResult<Boolean> matchesSpeakerProfile(MinecraftServer server, UUID player,
                                                                     CommunityKey community,
                                                                     @Nullable SpeakerContext speaker,
                                                                     ProfileQuery query) {
        try {
            if (server == null) {
                return ProfileQueryResult.unavailable(ProfileAvailability.UNRESOLVED,
                        "unresolved_target");
            }
            CommunityKey resolved = canonical(server, community);
            reconcileForRead(server, player, resolved);
            return ProfileService.matchesSpeaker(McaReputationConfig.snapshot(),
                    ReputationSavedData.get(server), player, resolved, speaker, query,
                    VillagerProfileResolver.traits(server, resolved,
                            speaker == null ? null : speaker.speakerId()),
                    gameTime(server));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] matchesSpeakerProfile failed; returning "
                    + "unavailable", t);
            return ProfileQueryResult.unavailable(ProfileAvailability.ERROR, "internal_error");
        }
    }

    /**
     * The speaker-scoped predicate with the speaker and their community resolved from a loaded
     * villager entity.
     *
     * <p>Identical in every other respect, including the refusal to widen: a villager whose community
     * cannot be named is {@code UNRESOLVED}.
     *
     * @since MCA: Reputation 0.6.0
     */
    public static ProfileQueryResult<Boolean> matchesSpeakerProfile(MinecraftServer server, UUID player,
                                                                     Entity villager,
                                                                     ProfileQuery query) {
        try {
            if (villager == null) {
                return ProfileQueryResult.unavailable(ProfileAvailability.UNRESOLVED,
                        "no_speaker_context");
            }
            Optional<CommunityKey> community = resolveCommunity(villager);
            Optional<SpeakerContext> speaker = speakerContext(server, villager);
            if (community.isEmpty() || speaker.isEmpty()) {
                return ProfileQueryResult.unavailable(ProfileAvailability.UNRESOLVED,
                        "unresolved_community");
            }
            CommunityKey resolved = canonical(server, community.get());
            reconcileForRead(server, player, resolved);
            return ProfileService.matchesSpeaker(McaReputationConfig.snapshot(),
                    ReputationSavedData.get(server), player, resolved, speaker.get(), query,
                    VillagerProfileResolver.traits(villager), gameTime(server));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] matchesSpeakerProfile(entity) failed; "
                    + "returning unavailable", t);
            return ProfileQueryResult.unavailable(ProfileAvailability.ERROR, "internal_error");
        }
    }

    /**
     * Delivers one deed with an authored profile selection, a profile-aware supersession, or both
     * (§9.5, §14.3).
     *
     * <p>The same canonical commit as {@link #deliver} and {@link #recordSuperseding}: one dedupe
     * rule, one receipt index, one admission decision, one publication order. The answer reports the
     * two halves separately, because they fail independently — a deed can be recorded and move
     * standing while profiles are switched off, and §16.3 is explicit that a social delivery
     * failure must never undo a legal settlement.
     *
     * @since MCA: Reputation 0.6.0
     */
    public static ProfiledDeliveryResult deliverProfiled(ProfiledDelivery delivery) {
        if (delivery != null && !integrationEnabled(delivery.delivery().request().source())) {
            ProfiledDeliveryResult refused = ProfiledDeliveryResult.withoutProfile(
                    DeliveryOutcome.of(ReceiptOutcome.REFUSED_DISABLED,
                            ReputationResult.rejected(ReputationResult.Reason.DISABLED,
                                    delivery.delivery().request().community())),
                    ProfileAvailability.DISABLED);
            TownsteadIntake.delivery(delivery.delivery().request(), refused.outcome(), true);
            return refused;
        }
        ProfiledDeliveryResult result = ReputationService.deliverProfiled(delivery);
        if (delivery != null && delivery.delivery() != null && result != null) {
            TownsteadIntake.delivery(delivery.delivery().request(), result.outcome(), false);
        }
        return result;
    }

    // ------------------------------------------------------------------
    // Decay immunity
    // ------------------------------------------------------------------

    /**
     * Whether decay is currently switched off for a community, for every player at once (§15.1).
     * A protected village's ledger ages only when a deed moves it.
     *
     * <p>False for an unknown server or community, and false when anything goes wrong — the safe
     * answer is the ordinary one, where decay runs.
     *
     * <p>Additive to API version 1; {@link #getApiVersion()} deliberately does not move. A companion
     * probes for this method with {@code getMethod} and treats its absence as "not immune".
     *
     * @since MCA: Reputation 0.4.0
     */
    public static boolean isDecayImmune(MinecraftServer server, CommunityKey community) {
        try {
            if (server == null || community == null) {
                return false;
            }
            return dev.otectus.mcareputation.state.ReputationSavedData.get(server)
                    .isDecayImmune(readOnlyCanonical(server, community));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] isDecayImmune failed; returning false", t);
            return false;
        }
    }

    /**
     * Switches decay off or back on for a community. A write, so server-thread only: called from
     * anywhere else it refuses and logs rather than racing the save.
     *
     * @return true when the flag actually changed
     * @since MCA: Reputation 0.4.0
     */
    public static boolean setDecayImmune(MinecraftServer server, CommunityKey community, boolean immune) {
        try {
            if (server == null || community == null) {
                return false;
            }
            if (!server.isSameThread()) {
                McaReputation.LOGGER.warn("[MCA: Reputation] setDecayImmune called off the server thread; "
                        + "refusing to write");
                return false;
            }
            return dev.otectus.mcareputation.state.ReputationSavedData.get(server)
                    .setDecayImmune(community, immune);
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] setDecayImmune failed; nothing changed", t);
            return false;
        }
    }

    /** Registers a fallback mirror (§25.1). Call at mod setup; see {@link ReputationMirror}. */
    public static void registerMirror(ReputationMirror mirror) {
        ReputationService.registerMirror(mirror);
    }

    public static void unregisterMirror(ReputationMirror mirror) {
        ReputationService.unregisterMirror(mirror);
    }

    public static Optional<StandingRegistration> registerStandingConsumer(MinecraftServer server, StandingConsumer consumer) {
        try {
            if (server == null || consumer == null || !server.isSameThread()) return Optional.empty();
            ReputationSavedData data = ReputationSavedData.get(server);
            if (!data.writable() || !data.standingOutbox().register(consumer)) return Optional.empty();
            data.setDirty();
            return data.standingOutbox().registration(consumer.id());
        } catch (Throwable throwable) {
            McaReputation.LOGGER.error("[MCA: Reputation] standing consumer registration failed", throwable);
            return Optional.empty();
        }
    }

    public static void unregisterStandingConsumer(MinecraftServer server, ResourceLocation consumerId) {
        try {
            if (server != null && consumerId != null && server.isSameThread()) {
                ReputationSavedData.get(server).standingOutbox().unregister(consumerId);
            }
        } catch (Throwable throwable) {
            McaReputation.LOGGER.error("[MCA: Reputation] standing consumer removal failed", throwable);
        }
    }

    public static StandingDeliveryBatch pollStandingChanges(MinecraftServer server, ResourceLocation consumerId,
                                                             UUID epoch, long after, int limit) {
        try {
            if (server == null || !server.isSameThread()) return invalidBatch(epoch);
            return ReputationSavedData.get(server).standingOutbox().poll(consumerId, epoch, after, limit);
        } catch (Throwable throwable) {
            McaReputation.LOGGER.error("[MCA: Reputation] standing outbox poll failed", throwable);
            return invalidBatch(epoch);
        }
    }

    public static StandingAckResult ackStandingChanges(MinecraftServer server, ResourceLocation consumerId,
                                                       UUID epoch, long through) {
        try {
            if (server == null || !server.isSameThread()) return StandingAckResult.INVALID;
            ReputationSavedData data = ReputationSavedData.get(server);
            StandingAckResult result = data.standingOutbox().acknowledge(
                    consumerId, epoch, through, data.writable());
            if (result == StandingAckResult.ACCEPTED) data.setDirty();
            return result;
        } catch (Throwable throwable) {
            McaReputation.LOGGER.error("[MCA: Reputation] standing outbox acknowledgement failed", throwable);
            return StandingAckResult.INVALID;
        }
    }

    /**
     * Persists this mod's canonical store when the standing journal has unpublished entries or cursor
     * changes. Consumers call this before polling so delivery need not wait for a broad world autosave;
     * an unchanged journal performs no IO.
     */
    public static boolean flushStandingChanges(MinecraftServer server) {
        try {
            if (server == null || !server.isSameThread()) return false;
            ReputationSavedData data = ReputationSavedData.get(server);
            if (!data.standingOutbox().needsDurableSave()) return true;
            data.save(server.getWorldPath(LevelResource.ROOT).resolve("data")
                    .resolve(ReputationSavedData.DATA_NAME + ".dat").toFile(), server.registryAccess());
            return !data.standingOutbox().needsDurableSave();
        } catch (Throwable throwable) {
            McaReputation.LOGGER.error("[MCA: Reputation] standing outbox flush failed", throwable);
            return false;
        }
    }

    private static StandingDeliveryBatch invalidBatch(UUID epoch) {
        return new StandingDeliveryBatch(StandingDeliveryBatch.Status.INVALID,
                epoch == null ? new UUID(0L, 0L) : epoch, 0L, 0L, List.of());
    }

    /**
     * Registers a legacy import provider (§32.2), consulted at each login and by
     * {@code /mcareputation migrate}. This is the supported registration path — companions must not
     * reach into internal packages for it.
     */
    public static void registerImportProvider(LegacyImportProvider provider) {
        dev.otectus.mcareputation.event.LegacyImportProviders.register(provider);
    }

    public static void unregisterImportProvider(LegacyImportProvider provider) {
        dev.otectus.mcareputation.event.LegacyImportProviders.unregister(provider);
    }

    /** The registered import providers' names, for diagnostics. */
    public static List<String> importProviderNames() {
        return dev.otectus.mcareputation.event.LegacyImportProviders.providerNames();
    }

    /** Applies a one-time import of pre-Reputation standing (§32.2). Idempotent per source id. */
    public static ImportResult importLegacy(LegacyImportRequest request) {
        return ReputationService.importLegacy(request);
    }

    /**
     * Opens the standing screen on this player's client, preselecting {@code community} (§29.7 —
     * the Quests Journal's "View Deeds" link). The caller is responsible for having validated the
     * interaction server-side; this method's own guarantee is that a fresh snapshot is sent ahead of
     * the open, so the screen never shows another moment's cache.
     *
     * @return false when the push could not be sent; nothing is shown in that case
     */
    public static boolean openReputationScreen(net.minecraft.server.level.ServerPlayer player,
                                               @Nullable CommunityKey community) {
        try {
            if (player == null) {
                return false;
            }
            dev.otectus.mcareputation.network.ReputationNetwork.openScreenWithSnapshot(player, community);
            return true;
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] openReputationScreen failed; nothing shown", t);
            return false;
        }
    }

    private static CommunityKey canonical(@Nullable MinecraftServer server,
                                          @Nullable CommunityKey community) {
        if (server == null || community == null) {
            return community;
        }
        return ReputationService.reconcileMergedCommunity(server, community, gameTime(server));
    }

    private static CommunityKey readOnlyCanonical(@Nullable MinecraftServer server,
                                                  @Nullable CommunityKey community) {
        if (server == null || community == null) {
            return community;
        }
        return ReputationSavedData.get(server).resolveCommunityAlias(community);
    }

    private static boolean isResidentEntity(MinecraftServer server, CommunityKey community,
                                            Entity villager, UUID canonicalId) {
        if (CommunityResolver.isResident(server, community, canonicalId)) {
            return true;
        }
        UUID rawId = villager.getUUID();
        return !canonicalId.equals(rawId) && CommunityResolver.isResident(server, community, rawId);
    }

    /**
     * Brings one community's decay up to date through the publishing gate before a live read (§15.1),
     * which is what {@link #getVillagerOpinionDetailed} has always done. The profile service reconciles
     * on its own as well, but through the bare gate: without this, a profile query that happened to
     * observe a decay step first would persist it with no standing change published for it.
     */
    private static void reconcileForRead(@Nullable MinecraftServer server, @Nullable UUID player,
                                         @Nullable CommunityKey community) {
        if (server != null && player != null && community != null) {
            ReputationService.reconcileCommunity(server, player, community, gameTime(server));
        }
    }

    /**
     * The game time queries should be evaluated against. Read from the overworld so every dimension's
     * communities age on one clock — otherwise an incident's decay would depend on which dimension the
     * player happened to be standing in when it was queried.
     */
    private static long gameTime(@Nullable MinecraftServer server) {
        if (server == null) {
            return 0L;
        }
        try {
            ServerLevel overworld = server.overworld();
            return overworld == null ? 0L : overworld.getGameTime();
        } catch (Throwable t) {
            return 0L;
        }
    }
}
