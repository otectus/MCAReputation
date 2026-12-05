package dev.otectus.mcareputation.reputation;

import dev.otectus.mcareputation.community.CommunityKey;
import dev.otectus.mcareputation.community.CommunityMetadata;
import dev.otectus.mcareputation.state.ReputationSavedData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * A {@link ServiceContext} for the transaction tests: an in-memory store, no online players, and an
 * event "bus" that records every post in order. A test that needs to behave like a broken add-on
 * installs a {@link #listener} that throws — {@code post} still records the event first, exactly as
 * the real bus delivers to listeners registered before the broken one.
 */
final class TestServiceContext implements ServiceContext {

    final ReputationSavedData data = ReputationSavedData.createForTest();
    final List<Event> posted = new ArrayList<>();
    final Map<CommunityKey, CommunityMetadata> liveMetadata = new HashMap<>();

    boolean serverThread = true;

    /** Invoked after each post is recorded; throw from here to simulate a broken listener. */
    @Nullable
    Consumer<Event> listener;

    // Null means "whatever the config says right now", which is what a test that flips a
    // McaReputationConfig.TestOverrides flag after construction expects.
    @Nullable
    private ReputationPolicy policy;

    // The game time the clock below reports unless a test installs a supplier of its own.
    long gameTime;

    // Explicit clock: a test that needs ordering sets it rather than reading a real level.
    LongSupplier clock = () -> gameTime;

    TestServiceContext() {
        this.policy = null;
    }

    TestServiceContext(ReputationPolicy policy) {
        this.policy = policy;
    }

    @Override
    public ReputationPolicy policy() {
        return policy != null ? policy : ServiceContext.super.policy();
    }

    /** Swaps the injected policy mid-test: what an operator flipping a config option looks like. */
    void policy(@Nullable ReputationPolicy replacement) {
        this.policy = replacement;
    }

    @Override
    public long now() {
        return clock.getAsLong();
    }

    @Override
    public boolean isServerThread() {
        return serverThread;
    }

    @Override
    public ReputationSavedData data() {
        return data;
    }

    @Override
    @Nullable
    public ServerPlayer onlinePlayer(UUID playerId) {
        return null;
    }

    @Override
    public void post(Event event) {
        posted.add(event);
        if (listener != null) {
            listener.accept(event);
        }
    }

    @Override
    public CommunityMetadata resolveMetadata(CommunityKey community, long gameTime) {
        return liveMetadata.getOrDefault(community, CommunityMetadata.EMPTY);
    }

    TestServiceContext liveVillage(CommunityKey key, String name, long seen) {
        liveMetadata.put(key, new CommunityMetadata(name, Optional.empty(), seen));
        return this;
    }

    TestServiceContext clearLiveVillages() {
        liveMetadata.clear();
        return this;
    }

    List<Class<?>> postedTypes() {
        List<Class<?>> types = new ArrayList<>(posted.size());
        for (Event event : posted) {
            types.add(event.getClass());
        }
        return types;
    }

    <T extends Event> List<T> posted(Class<T> type) {
        List<T> out = new ArrayList<>();
        for (Event event : posted) {
            if (type.isInstance(event)) {
                out.add(type.cast(event));
            }
        }
        return out;
    }
}
