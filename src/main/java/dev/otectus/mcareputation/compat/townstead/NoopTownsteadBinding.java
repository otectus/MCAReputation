package dev.otectus.mcareputation.compat.townstead;

import dev.otectus.mcareputation.community.CommunityKey;
import net.minecraft.server.MinecraftServer;

import java.util.Map;
import java.util.Optional;

/**
 * The binding when there is nothing to bind: Townstead absent, too old for {@code api.v1}, or failed to
 * bind. Answers empty everywhere and says why through {@link #capabilities()}.
 */
public final class NoopTownsteadBinding implements TownsteadBinding {

    private final TownsteadCapabilities capabilities;

    public NoopTownsteadBinding(TownsteadCapabilities capabilities) {
        this.capabilities = capabilities == null ? TownsteadCapabilities.absent() : capabilities;
    }

    @Override
    public TownsteadCapabilities capabilities() {
        return capabilities;
    }

    @Override
    public void attach(MinecraftServer server) {
    }

    @Override
    public void detach() {
    }

    @Override
    public boolean attached() {
        return false;
    }

    @Override
    public int activeSubscriptions() {
        return 0;
    }

    @Override
    public TownsteadObservations observations() {
        return TownsteadObservations.NONE;
    }

    @Override
    public Map<String, Boolean> systems() {
        return Map.of();
    }

    @Override
    public Optional<TownsteadVillage> village(MinecraftServer server, CommunityKey community) {
        return Optional.empty();
    }
}
