package dev.otectus.mcareputation.compat.townstead;

import dev.otectus.mcareputation.community.CommunityKey;

import java.util.Optional;

/**
 * Townstead's view of one village, matched to a community by exact dimension and village id and never
 * by proximity: a deed stays with the village it was filed under even when the player has moved on.
 *
 * @param spirit Townstead's spirit readout ({@code classification/tier, primary}), when available
 */
public record TownsteadVillage(CommunityKey community, String name, int buildingCount, int residentCount,
                               boolean playerFounded, Optional<String> spirit) {

    public TownsteadVillage {
        name = name == null ? "" : name;
        spirit = spirit == null ? Optional.empty() : spirit;
    }
}
