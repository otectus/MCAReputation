package dev.otectus.mcareputation.compat.townstead;

import dev.otectus.mcareputation.McaReputation;
import dev.otectus.mcareputation.McaReputationConfig;
import dev.otectus.mcareputation.api.McaReputationApi;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.InvocationTargetException;
import java.util.Optional;

/**
 * The single entry point to the optional Townstead adapter.
 *
 * <h2>Isolation</h2>
 *
 * <p>Nothing outside {@code compat.townstead.v1} names a Townstead type, and that package is reached
 * only from here, by name, after {@link ModList} reports Townstead installed. A Townstead without
 * {@code api.v1} (0.7.x) fails that load with a {@link LinkageError}, which is caught and reported as
 * {@link TownsteadCapabilities.State#UNSUPPORTED}; the mod then runs exactly as it does with no
 * Townstead at all. {@code OptionalClassloadTest} keeps every other class free of Townstead types.
 *
 * <h2>Ownership</h2>
 *
 * <p>The adapter reads; it never records. Townstead 0.8.0 files its own three deeds through
 * {@code McaReputationApi.record} under {@code townstead:deeds}, gated by
 * {@code enableTownsteadIntegration}, and projects Reputation's incidents into its own Chronicles. Neither
 * moves here until Townstead offers an explicit hand-over, so a second producer for the same deeds is
 * never registered.
 *
 * <h2>Lifecycle</h2>
 *
 * <p>The binding is resolved once per JVM, at the first server start (never at mod construction, and no
 * world is read before a server exists). Each world {@linkplain TownsteadBinding#attach attaches} on
 * start and {@linkplain TownsteadBinding#detach detaches} on stop, and {@link TownsteadIntake} is cleared
 * with it, so a second world in the same JVM holds exactly one set of subscriptions and nothing from the
 * first. JVM-scoped registrations elsewhere in this mod (core incident authorities, exemptions) are not
 * touched.
 */
public final class TownsteadBridge {

    /** The typed adapter, compiled against Townstead's api.v1 jar and loaded only by this name. */
    static final String V1_BINDING = "dev.otectus.mcareputation.compat.townstead.v1.TownsteadV1Binding";

    /**
     * Where Townstead's public API lives; a missing class under it means no api.v1. Dot form on purpose:
     * {@code OptionalClassloadTest} scans constant pools for the slash form, which only the adapter may name.
     */
    private static final String API_PACKAGE = "com.aetherianartificer.townstead.api.v1.";

    private static volatile TownsteadBinding binding;

    private TownsteadBridge() {
    }

    /** The binding, resolving it on first use. Never null, never throws. */
    public static TownsteadBinding binding() {
        TownsteadBinding current = binding;
        if (current == null) {
            synchronized (TownsteadBridge.class) {
                current = binding;
                if (current == null) {
                    current = resolve();
                    binding = current;
                }
            }
        }
        return current;
    }

    /** What the installed Townstead lets this mod do. */
    public static TownsteadCapabilities capabilities() {
        return binding().capabilities();
    }

    /**
     * A world is ready: attach it and report, once, what is usable. The line is INFO when Townstead is
     * installed and DEBUG when it is not, so a server without Townstead hears nothing about it.
     */
    public static void serverStarted(MinecraftServer server) {
        TownsteadBinding current = binding();
        try {
            current.attach(server);
        } catch (Throwable t) {
            McaReputation.LOGGER.warn("[MCA: Reputation] Townstead adapter could not attach to this world; "
                    + "its diagnostics will be incomplete", t);
        }
        TownsteadCapabilities capabilities = current.capabilities();
        if (!capabilities.installed()) {
            McaReputation.LOGGER.debug("[MCA: Reputation] Townstead not installed; adapter inactive");
            return;
        }
        McaReputation.LOGGER.info("[MCA: Reputation] {}. Reputation API generation {}. Townstead's own deeds "
                        + "(townstead:deeds) are {}; this mod registers no producer of its own.",
                capabilities.summary(), McaReputationApi.getApiVersion(),
                McaReputationConfig.townsteadIntegrationEnabled()
                        ? "accepted" : "refused, because enableTownsteadIntegration is false");
    }

    /** The world is gone: release its subscriptions and forget what was observed in it. */
    public static void serverStopped() {
        TownsteadBinding current = binding;
        if (current != null) {
            try {
                current.detach();
            } catch (Throwable t) {
                McaReputation.LOGGER.warn("[MCA: Reputation] Townstead adapter did not detach cleanly", t);
            }
        }
        TownsteadIntake.clear();
    }

    private static TownsteadBinding resolve() {
        Optional<String> version = installedVersion();
        if (version.isEmpty()) {
            return new NoopTownsteadBinding(TownsteadCapabilities.absent());
        }
        TownsteadBinding loaded = load(version, V1_BINDING, TownsteadBridge.class.getClassLoader());
        TownsteadCapabilities capabilities = loaded.capabilities();
        if (capabilities.state() == TownsteadCapabilities.State.FAILED) {
            McaReputation.LOGGER.warn("[MCA: Reputation] {}", capabilities.summary());
        }
        return loaded;
    }

    /** Townstead's version when it is installed, empty otherwise (and outside a running loader). */
    static Optional<String> installedVersion() {
        try {
            ModList mods = ModList.get();
            if (mods == null || !mods.isLoaded(McaReputation.TOWNSTEAD_MOD_ID)) {
                return Optional.empty();
            }
            return Optional.of(mods.getModContainerById(McaReputation.TOWNSTEAD_MOD_ID)
                    .map(container -> container.getModInfo().getVersion().toString())
                    .orElse("unknown"));
        } catch (Throwable t) {
            return Optional.empty();
        }
    }

    /**
     * Loads the typed adapter by name. Any failure becomes a no-op binding that says why: a missing
     * Townstead API class is {@code UNSUPPORTED} (an older Townstead), anything else {@code FAILED}.
     */
    static TownsteadBinding load(Optional<String> modVersion, String className, ClassLoader loader) {
        try {
            Class<?> type = Class.forName(className, true, loader);
            Object instance = type.getDeclaredConstructor(String.class).newInstance(modVersion.orElse(""));
            if (instance instanceof TownsteadBinding loaded) {
                return loaded;
            }
            return new NoopTownsteadBinding(TownsteadCapabilities.failed(modVersion,
                    className + " is not a TownsteadBinding"));
        } catch (InvocationTargetException e) {
            return failure(modVersion, e.getCause() == null ? e : e.getCause());
        } catch (Throwable t) {
            return failure(modVersion, t);
        }
    }

    static NoopTownsteadBinding failure(Optional<String> modVersion, Throwable cause) {
        if (cause instanceof LinkageError && String.valueOf(cause.getMessage()).replace('/', '.')
                .contains(API_PACKAGE)) {
            return new NoopTownsteadBinding(TownsteadCapabilities.unsupported(modVersion,
                    "no api.v1 (Townstead 0.8.0 introduced it): " + cause.getMessage()));
        }
        return new NoopTownsteadBinding(TownsteadCapabilities.failed(modVersion,
                "the api.v1 adapter failed to load: " + cause));
    }

    /** Test seam: replaces the resolved binding. */
    static void install(TownsteadBinding replacement) {
        binding = replacement;
    }

    /** Test seam: forgets the resolved binding so the next call resolves again. */
    static void reset() {
        binding = null;
    }
}
