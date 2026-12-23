package dev.otectus.mcareputation.community;

import dev.otectus.mcareputation.McaReputationConfig;
import dev.otectus.mcareputation.compat.McaCompat;
import dev.otectus.mcareputation.compat.McaReflect;
import dev.otectus.mcareputation.state.ReputationSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * Turns a villager or a place into the community whose opinion is at stake (spec §12.2).
 *
 * <p>The single most important behaviour here is what happens when nothing resolves: the answer is
 * {@link Optional#empty()}, and the caller records nothing. §12.2 forbids inventing an anchor
 * community in 0.1.0, and for good reason — attaching a deed to whichever village happened to be
 * nearest would let a player build or destroy standing with people who have no connection to what
 * they did.
 *
 * <p>Resolution never retains a live MCA object (§34): it extracts an id and a dimension and lets the
 * village go, so a cached {@link CommunityKey} cannot pin a level or an entity in memory.
 */
public final class CommunityResolver {

    /** Matches MCA's {@code Village.BORDER_MARGIN} used when matching a home bed to its village. */
    private static final int HOME_BED_SEARCH_RADIUS = 64;

    private CommunityResolver() {
    }

    /**
     * The community a villager belongs to.
     *
     * <ol>
     *   <li>their home village in the dimension they are currently in;</li>
     *   <li>their persisted cross-dimension home village when travelling outside their home dimension
     *       (MCA 7.8.5+, MR-002), resolved through merge survivors when applicable (MR-003);</li>
     *   <li>failing that, the nearest village within the configured fallback radius.</li>
     * </ol>
     */
    public static Optional<CommunityKey> resolve(Entity villager) {
        if (villager == null || !(villager.level() instanceof ServerLevel level)) {
            return Optional.empty();
        }
        if (!McaCompat.isMcaVillager(villager)) {
            return Optional.empty();
        }
        OptionalInt home = McaCompat.homeVillageId(villager);
        if (home.isPresent()) {
            return CommunityKey.of(level.dimension(), home.getAsInt())
                    .map(key -> resolveCanonical(level.getServer(), key, villager.getUUID()));
        }
        Optional<CommunityKey> crossDim = resolveCrossDimensionHome(level, villager);
        if (crossDim.isPresent()) {
            return crossDim;
        }
        return resolveNearest(level, villager.blockPosition(), McaReputationConfig.villageSearchRadius());
    }

    /**
     * Resolves a travelling villager's home village in another loaded dimension when
     * {@code Residency#getHomeVillage()} returned empty (MR-002).
     */
    private static Optional<CommunityKey> resolveCrossDimensionHome(ServerLevel currentLevel, Entity villager) {
        MinecraftServer server = currentLevel.getServer();
        if (server == null) {
            return Optional.empty();
        }
        UUID villagerUuid = villager.getUUID();
        Optional<McaReflect.HomeVillageRef> ref = McaCompat.homeVillageReference(villager);
        Optional<GlobalPos> bed = McaCompat.homeBedPos(villager);

        // 1. Explicit persisted (HomeVillageDimension, HomeVillage) pair (MCA 7.8.5+).
        if (ref.isPresent() && !ref.get().dimension().isEmpty()) {
            ResourceLocation dimId = ResourceLocation.tryParse(ref.get().dimension());
            if (dimId != null) {
                Optional<ServerLevel> homeLevel = levelOf(server, dimId);
                if (homeLevel.isPresent()) {
                    OptionalInt surviving = McaCompat.resolveSurvivingVillageId(
                            homeLevel.get(), ref.get().villageId(), villagerUuid);
                    if (surviving.isPresent()) {
                        return CommunityKey.of(homeLevel.get().dimension(), surviving.getAsInt());
                    }
                }
            }
        }

        // 2. Home bed GlobalPos in another dimension (works on both 7.7.6 and 7.8.5 even before
        //    HomeVillageDimension is stamped).
        if (bed.isPresent() && !bed.get().dimension().equals(currentLevel.dimension())) {
            ServerLevel homeLevel = server.getLevel(bed.get().dimension());
            if (homeLevel != null && !McaCompat.hasUnreadableSavedData(homeLevel)) {
                if (ref.isPresent()) {
                    OptionalInt surviving = McaCompat.resolveSurvivingVillageId(
                            homeLevel, ref.get().villageId(), villagerUuid);
                    if (surviving.isPresent()
                            && (McaCompat.isResident(homeLevel, surviving.getAsInt(), villagerUuid)
                            || McaCompat.isWithinVillage(homeLevel, surviving.getAsInt(), bed.get().pos()))) {
                        return CommunityKey.of(homeLevel.dimension(), surviving.getAsInt());
                    }
                }
                OptionalInt byRoster = McaCompat.findVillageIdContainingResident(homeLevel, villagerUuid);
                if (byRoster.isPresent()) {
                    return CommunityKey.of(homeLevel.dimension(), byRoster.getAsInt());
                }
                OptionalInt nearBed = McaCompat.nearestVillageId(homeLevel, bed.get().pos(),
                        HOME_BED_SEARCH_RADIUS);
                if (nearBed.isPresent()) {
                    return CommunityKey.of(homeLevel.dimension(), nearBed.getAsInt());
                }
            }
        }

        // 3. HomeVillage id present without a stamped dimension or bed: accept only a unique
        //    corroborated owner across the other loaded dimensions (matching MCA 7.8.5's guard).
        if (ref.isPresent() && ref.get().dimension().isEmpty()) {
            CommunityKey unique = null;
            for (ServerLevel other : server.getAllLevels()) {
                if (other == currentLevel) {
                    continue;
                }
                if (McaCompat.hasUnreadableSavedData(other)) {
                    return Optional.empty();
                }
                OptionalInt surviving = McaCompat.resolveSurvivingVillageId(
                        other, ref.get().villageId(), villagerUuid);
                if (surviving.isPresent() && McaCompat.isResident(other, surviving.getAsInt(), villagerUuid)) {
                    Optional<CommunityKey> candidate = CommunityKey.of(other.dimension(), surviving.getAsInt());
                    if (candidate.isEmpty()) {
                        continue;
                    }
                    if (unique != null && !unique.equals(candidate.get())) {
                        return Optional.empty();
                    }
                    unique = candidate.get();
                }
            }
            if (unique != null) {
                return Optional.of(unique);
            }
        }
        return Optional.empty();
    }

    /**
     * Pure cross-dimension resolution helper for unit testing MR-002 fallback precedence without a
     * live Minecraft server.
     */
    static Optional<CommunityKey> resolveCrossDimensionKey(@Nullable ResourceLocation currentDimension,
                                                           @Nullable ResourceLocation homeDimension,
                                                           int homeVillageId,
                                                           boolean homeVillageExists,
                                                           @Nullable CommunityKey bedFallback,
                                                           @Nullable CommunityKey nearestFallback) {
        if (homeDimension != null && homeVillageId >= 0 && homeVillageExists) {
            return Optional.of(new CommunityKey(homeDimension, homeVillageId));
        }
        if (bedFallback != null && (currentDimension == null || !bedFallback.dimension().equals(currentDimension))) {
            return Optional.of(bedFallback);
        }
        return Optional.ofNullable(nearestFallback);
    }

    /** The nearest community to a position within {@code radius}. */
    public static Optional<CommunityKey> resolveNearest(ServerLevel level, BlockPos pos, int radius) {
        if (level == null || pos == null) {
            return Optional.empty();
        }
        OptionalInt nearest = McaCompat.nearestVillageId(level, pos, Math.max(1, radius));
        return nearest.isPresent()
                ? CommunityKey.of(level.dimension(), nearest.getAsInt())
                        .map(key -> resolveCanonical(level.getServer(), key))
                : Optional.empty();
    }

    /** The nearest community to a position, using the configured fallback radius. */
    public static Optional<CommunityKey> resolveNearest(ServerLevel level, BlockPos pos) {
        return resolveNearest(level, pos, McaReputationConfig.villageSearchRadius());
    }

    /** The community around an entity's own position — the "here" of the command tree. */
    public static Optional<CommunityKey> resolveAround(Entity entity) {
        if (entity == null || !(entity.level() instanceof ServerLevel level)) {
            return Optional.empty();
        }
        return resolveNearest(level, entity.blockPosition());
    }

    /**
     * Resolves {@code key} through any persisted merge alias or live MCA village merge survivor
     * ({@code absorbedVillageIds}), returning {@code key} unchanged when no merge applies (MR-003).
     */
    public static CommunityKey resolveCanonical(@Nullable MinecraftServer server, CommunityKey key) {
        return resolveCanonical(server, key, null);
    }

    /**
     * Resolves {@code key} through any persisted merge alias or live MCA merge survivor, using
     * {@code residentUuid} as corroboration when available (MR-003).
     */
    public static CommunityKey resolveCanonical(@Nullable MinecraftServer server, CommunityKey key,
                                                @Nullable UUID residentUuid) {
        if (server == null || key == null) {
            return key;
        }
        CommunityKey candidate = ReputationSavedData.get(server).resolveCommunityAlias(key);
        Optional<ServerLevel> maybeLevel = levelOf(server, candidate);
        if (maybeLevel.isEmpty()) {
            return candidate;
        }
        ServerLevel level = maybeLevel.get();
        if (McaCompat.villageExists(level, candidate.villageId())
                || McaCompat.hasUnreadableSavedData(level)) {
            return candidate;
        }
        OptionalInt surviving = McaCompat.resolveSurvivingVillageId(level, candidate.villageId(), residentUuid);
        if (surviving.isPresent() && surviving.getAsInt() != candidate.villageId()) {
            return CommunityKey.of(level.dimension(), surviving.getAsInt()).orElse(candidate);
        }
        return candidate;
    }

    /**
     * Freshly resolved presentation facts for a community, or {@link CommunityMetadata#EMPTY} when the
     * village is gone. Callers merge this over what they already cached rather than replacing it, so a
     * deleted village keeps the name it had (§35.1).
     */
    public static CommunityMetadata readMetadata(ServerLevel level, CommunityKey key, long gameTime) {
        if (level == null || key == null || !key.dimension().equals(level.dimension().location())) {
            return CommunityMetadata.EMPTY;
        }
        int villageId = key.villageId();
        Optional<String> name = McaCompat.villageName(level, villageId);
        Optional<BlockPos> center = McaCompat.villageCenter(level, villageId);
        if (name.isEmpty() && center.isEmpty() && !McaCompat.hasUnreadableSavedData(level)) {
            OptionalInt surviving = McaCompat.resolveSurvivingVillageId(level, villageId);
            if (surviving.isPresent() && surviving.getAsInt() != villageId) {
                name = McaCompat.villageName(level, surviving.getAsInt());
                center = McaCompat.villageCenter(level, surviving.getAsInt());
            }
        }
        if (name.isEmpty() && center.isEmpty()) {
            return CommunityMetadata.EMPTY;
        }
        return new CommunityMetadata(name.orElse(""), center, gameTime);
    }

    /**
     * Freshly resolved presentation facts for a community from its dimension's level when loaded, or
     * {@link CommunityMetadata#EMPTY} when the dimension is unloaded or the village is gone.
     */
    public static CommunityMetadata readMetadata(MinecraftServer server, CommunityKey key, long gameTime) {
        if (server == null || key == null) {
            return CommunityMetadata.EMPTY;
        }
        CommunityKey canonical = resolveCanonical(server, key);
        return levelOf(server, canonical)
                .map(level -> readMetadata(level, canonical, gameTime))
                .orElse(CommunityMetadata.EMPTY);
    }

    /** The level a community lives in, or empty when that dimension is not loaded. */
    public static Optional<ServerLevel> levelOf(MinecraftServer server, CommunityKey key) {
        return key == null ? Optional.empty() : levelOf(server, key.dimension());
    }

    private static Optional<ServerLevel> levelOf(MinecraftServer server, ResourceLocation dimension) {
        if (server == null || dimension == null) {
            return Optional.empty();
        }
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().location().equals(dimension)) {
                return Optional.of(level);
            }
        }
        return Optional.empty();
    }

    /**
     * Whether a villager currently belongs to a community, which is what a non-witness needs in order
     * to hear a rumour (§19.3). Follows merged village survivors and recorded merge aliases (MR-003)
     * while falling back to "not a resident" when the dimension is unloaded or village data is unreadable.
     */
    public static boolean isResident(MinecraftServer server, CommunityKey community, UUID villagerUuid) {
        if (server == null || community == null || villagerUuid == null) {
            return false;
        }
        Optional<ServerLevel> maybeLevel = levelOf(server, community);
        if (maybeLevel.isPresent()) {
            ServerLevel level = maybeLevel.get();
            if (McaCompat.isResident(level, community.villageId(), villagerUuid)) {
                return true;
            }
            if (!McaCompat.villageExists(level, community.villageId())
                    && !McaCompat.hasUnreadableSavedData(level)) {
                OptionalInt surviving = McaCompat.resolveSurvivingVillageId(
                        level, community.villageId(), villagerUuid);
                if (surviving.isPresent()
                        && McaCompat.isResident(level, surviving.getAsInt(), villagerUuid)) {
                    return true;
                }
            }
        }
        CommunityKey aliased = ReputationSavedData.get(server).resolveCommunityAlias(community);
        if (!aliased.equals(community)) {
            return levelOf(server, aliased)
                    .map(level -> McaCompat.isResident(level, aliased.villageId(), villagerUuid))
                    .orElse(false);
        }
        return false;
    }
}
