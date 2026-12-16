package dev.otectus.mcareputation.compat.townstead;

import dev.otectus.mcareputation.TestFixtures;
import dev.otectus.mcareputation.api.ReputationRequest;
import dev.otectus.mcareputation.api.ReputationResult;
import dev.otectus.mcareputation.community.CommunityKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The adapter's front door: an absent Townstead binds nothing, an old one (no {@code api.v1}) or a broken
 * one degrades to a no-op that says why, and each world attaches and detaches exactly once.
 */
class TownsteadBridgeTest {

    @AfterEach
    void reset() {
        TownsteadBridge.reset();
        TownsteadIntake.clear();
    }

    @Test
    void withNoTownsteadInstalledTheBindingIsAnInertNoop() {
        // No FML in a unit test, so ModList reports nothing installed: the production absence path.
        TownsteadBinding binding = TownsteadBridge.binding();

        assertInstanceOf(NoopTownsteadBinding.class, binding);
        TownsteadCapabilities capabilities = binding.capabilities();
        assertEquals(TownsteadCapabilities.State.ABSENT, capabilities.state());
        assertFalse(capabilities.installed());
        for (TownsteadCapability capability : TownsteadCapability.values()) {
            assertFalse(capabilities.usable(capability), capability.name());
        }
        binding.attach(null);
        assertFalse(binding.attached());
        assertEquals(0, binding.activeSubscriptions());
        assertTrue(binding.systems().isEmpty());
    }

    @Test
    void aTownsteadWithoutApiV1IsUnsupportedNotACrash() throws Exception {
        // Townstead 0.7.x: the mod is there, its api.v1 package is not. The adapter class is defined in a
        // loader that cannot see Townstead at all, exactly as on such a server.
        try (NoTownsteadLoader loader = new NoTownsteadLoader(getClass().getClassLoader())) {
            TownsteadBinding binding = TownsteadBridge.load(Optional.of("0.7.6+1.20.1"),
                    TownsteadBridge.V1_BINDING, loader);

            TownsteadCapabilities capabilities = binding.capabilities();
            assertEquals(TownsteadCapabilities.State.UNSUPPORTED, capabilities.state());
            assertTrue(capabilities.reason().orElseThrow().contains("no api.v1"), capabilities.reason().toString());
            assertEquals(Optional.of("0.7.6+1.20.1"), capabilities.modVersion());
            assertFalse(capabilities.usable(TownsteadCapability.EVENTS));
            assertFalse(capabilities.usable(TownsteadCapability.CLIENT_UI));
        }
    }

    @Test
    void anApiV1WithoutItsImplementationFailsWithAReason() {
        // The api.v1 classes are on the test classpath (the vendored jar) but Townstead's implementation
        // is not, so TownsteadApiV1.get() throws inside the constructor.
        TownsteadBinding binding = TownsteadBridge.load(Optional.of("0.8.0+1.20.1"), TownsteadBridge.V1_BINDING,
                getClass().getClassLoader());

        TownsteadCapabilities capabilities = binding.capabilities();
        assertEquals(TownsteadCapabilities.State.FAILED, capabilities.state());
        assertTrue(capabilities.reason().orElseThrow().contains("implementation is missing"),
                capabilities.reason().toString());
    }

    @Test
    void anUnloadableAdapterIsAFailureNotAnUnsupportedTownstead() {
        TownsteadBinding binding = TownsteadBridge.load(Optional.of("0.8.0+1.20.1"),
                "dev.otectus.mcareputation.compat.townstead.v1.DoesNotExist", getClass().getClassLoader());

        assertEquals(TownsteadCapabilities.State.FAILED, binding.capabilities().state());
    }

    @Test
    void eachWorldAttachesOnStartAndIsReleasedOnStop() {
        RecordingBinding binding = new RecordingBinding();
        TownsteadBridge.install(binding);

        TownsteadBridge.serverStarted(null);
        assertEquals(1, binding.attaches);
        TownsteadIntake.deed(request(), ReputationResult.rejected(ReputationResult.Reason.DISABLED,
                TestFixtures.OVERWORLD_3), true);
        assertEquals(1, TownsteadIntake.snapshot().deedTotal());

        TownsteadBridge.serverStopped();
        assertEquals(1, binding.detaches);
        assertEquals(0, TownsteadIntake.snapshot().deedTotal(), "the next world starts with an empty tally");

        TownsteadBridge.serverStarted(null);
        assertEquals(2, binding.attaches, "a second world in the same JVM attaches again, once");
    }

    @Test
    void aBindingThatThrowsOnAttachDoesNotStopTheServer() {
        TownsteadBridge.install(new RecordingBinding() {
            @Override
            public void attach(MinecraftServer server) {
                throw new IllegalStateException("boom");
            }

            @Override
            public void detach() {
                throw new IllegalStateException("boom");
            }
        });
        TownsteadBridge.serverStarted(null);
        TownsteadBridge.serverStopped();
    }

    @Test
    void capabilitiesFillEveryRowAndExplainTheMissingDialogueHook() {
        TownsteadCapabilities bound = new TownsteadCapabilities(TownsteadCapabilities.State.BOUND,
                Optional.of("0.8.0+1.20.1"), OptionalInt.of(1), OptionalInt.of(2),
                Map.of(TownsteadCapability.EVENTS, TownsteadCapabilities.Availability.usable("subscribed")),
                Optional.empty());

        assertTrue(bound.usable(TownsteadCapability.EVENTS));
        assertFalse(bound.usable(TownsteadCapability.CLIENT_UI));
        assertTrue(bound.availability(TownsteadCapability.CLIENT_UI).detail().contains("dialogue"),
                "the dialogue entry is unavailable for a stated reason, not merely unprobed");
        assertFalse(bound.usable(TownsteadCapability.SETTINGS));
        assertTrue(bound.summary().contains("revision 2"), bound.summary());
        assertTrue(bound.with(TownsteadCapability.SETTINGS, TownsteadCapabilities.Availability.usable("on"))
                .usable(TownsteadCapability.SETTINGS));
    }

    private static ReputationRequest request() {
        return new ReputationRequest(null, TestFixtures.PLAYER_A, TestFixtures.OVERWORLD_3,
                ResourceLocation.fromNamespaceAndPath("townstead", "building_raised"), ResourceLocation.fromNamespaceAndPath("townstead", "deeds"),
                Optional.empty(), OptionalInt.empty(), Optional.empty(), java.util.List.of(), Set.of(), Map.of(), 0L);
    }

    /** Counts lifecycle calls. */
    private static class RecordingBinding implements TownsteadBinding {
        int attaches;
        int detaches;

        @Override
        public TownsteadCapabilities capabilities() {
            return TownsteadCapabilities.absent();
        }

        @Override
        public void attach(MinecraftServer server) {
            attaches++;
        }

        @Override
        public void detach() {
            detaches++;
        }

        @Override
        public boolean attached() {
            return attaches > detaches;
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

    /**
     * Defines the {@code v1} adapter itself and refuses every Townstead class, so the adapter links the
     * way it would on a server running a Townstead with no {@code api.v1}. Everything else, including the
     * {@link TownsteadBinding} interface the adapter implements, comes from the parent.
     */
    private static final class NoTownsteadLoader extends ClassLoader implements AutoCloseable {

        private static final String ADAPTER = "dev.otectus.mcareputation.compat.townstead.v1.";

        NoTownsteadLoader(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                if (name.startsWith("com.aetherianartificer.")) {
                    throw new ClassNotFoundException(name);
                }
                if (name.startsWith(ADAPTER)) {
                    Class<?> loaded = findLoadedClass(name);
                    if (loaded == null) {
                        try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                            if (in == null) {
                                throw new ClassNotFoundException(name);
                            }
                            byte[] bytes = in.readAllBytes();
                            loaded = defineClass(name, bytes, 0, bytes.length);
                        } catch (IOException e) {
                            throw new ClassNotFoundException(name, e);
                        }
                    }
                    if (resolve) {
                        resolveClass(loaded);
                    }
                    return loaded;
                }
                return super.loadClass(name, resolve);
            }
        }

        @Override
        public void close() {
        }
    }
}
