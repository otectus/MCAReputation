package dev.otectus.mcareputation.compat.townstead.v1;

import com.aetherianartificer.townstead.api.v1.model.VillageId;
import dev.otectus.mcareputation.community.CommunityKey;

import java.util.Optional;

/**
 * Townstead's {@link VillageId} and this mod's {@link CommunityKey} name a village the same way, by
 * dimension and MCA village id, so the mapping is exact in both directions and keeps the dimension.
 *
 * <p>Deliberately nothing more. No proximity, home-village or nearest-village fallback is ever used to
 * attribute anything: a deed stays with the village it was filed under even after the player has moved,
 * and with no authoritative old-to-new mapping a merged or renumbered village keeps its old history
 * rather than having it handed to the closest settlement.
 */
final class TownsteadCommunityMapper {

    private TownsteadCommunityMapper() {
    }

    static Optional<CommunityKey> community(VillageId village) {
        return village == null || village.dimension() == null
                ? Optional.empty()
                : CommunityKey.of(village.dimension(), village.villageId());
    }

    static VillageId village(CommunityKey community) {
        return new VillageId(community.dimension(), community.villageId());
    }

    /** The {@code dimension/id} form both mods print. */
    static String describe(VillageId village) {
        return village == null ? "?" : village.asString();
    }
}
