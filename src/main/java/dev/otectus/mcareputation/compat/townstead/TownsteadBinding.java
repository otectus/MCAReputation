package dev.otectus.mcareputation.compat.townstead;

import dev.otectus.mcareputation.community.CommunityKey;
import net.minecraft.server.MinecraftServer;

import java.util.Map;
import java.util.Optional;

/**
 * This mod's side of Townstead, behind which the typed {@code api.v1} adapter lives.
 *
 * <p>No signature here names a Townstead type, so this interface, {@link TownsteadBridge} and everything
 * that calls them load on a server without Townstead. The one implementation that does name Townstead
 * types, {@code compat.townstead.v1.TownsteadV1Binding}, is loaded by name only after
 * {@code ModList} says Townstead is installed; otherwise {@link NoopTownsteadBinding} answers.
 *
 * <p>The binding object lives for the JVM; everything it holds for a world — event subscriptions,
 * observations, cached settings — is taken in {@link #attach} and released in {@link #detach}, so a
 * second world in the same JVM gets exactly one fresh set and nothing from the first. Every method is
 * server-thread only and never throws.
 *
 * <p>Read-only towards Townstead and towards this mod's ledger: nothing behind this interface records,
 * resolves or pays a deed. Townstead's three deeds stay with Townstead's own producer.
 */
public interface TownsteadBinding {

    /** What is usable now, including what only {@link #attach} could find out. */
    TownsteadCapabilities capabilities();

    /** Takes this world's subscriptions. Idempotent for the same server. */
    void attach(MinecraftServer server);

    /** Releases this world's subscriptions and forgets its observations. Idempotent. */
    void detach();

    /** Whether a world is attached. */
    boolean attached();

    /** Open event subscriptions; exactly one set while attached, none otherwise. */
    int activeSubscriptions();

    /** What the event feed reported this world. */
    TownsteadObservations observations();

    /**
     * The world's effective Townstead systems, as Townstead lists them. Empty when settings are
     * unavailable — which is not the same as "everything on": an unknown system id is not reported.
     */
    Map<String, Boolean> systems();

    /** Townstead's view of the village behind a community, by exact id; empty when it has none. */
    Optional<TownsteadVillage> village(MinecraftServer server, CommunityKey community);
}
