package dev.otectus.mcareputation.compat.townstead.v1;

import com.aetherianartificer.townstead.api.v1.ChroniclesApi;
import com.aetherianartificer.townstead.api.v1.EventsApi;
import com.aetherianartificer.townstead.api.v1.PoliticsApi;
import com.aetherianartificer.townstead.api.v1.SettingsApi;
import com.aetherianartificer.townstead.api.v1.TownsteadApiV1;
import com.aetherianartificer.townstead.api.v1.VillagesApi;
import com.aetherianartificer.townstead.api.v1.event.BuildingEstablishedEvent;
import com.aetherianartificer.townstead.api.v1.event.BuildingRemovedEvent;
import com.aetherianartificer.townstead.api.v1.event.BuildingUpgradedEvent;
import com.aetherianartificer.townstead.api.v1.event.Subscription;
import com.aetherianartificer.townstead.api.v1.event.VillageSpiritChangedEvent;
import com.aetherianartificer.townstead.api.v1.event.WorldSettingsChangedEvent;
import com.aetherianartificer.townstead.api.v1.model.SpiritSnapshot;
import com.aetherianartificer.townstead.api.v1.model.VillageId;
import dev.otectus.mcareputation.TestFixtures;
import dev.otectus.mcareputation.compat.townstead.TownsteadCapabilities;
import dev.otectus.mcareputation.compat.townstead.TownsteadCapability;
import dev.otectus.mcareputation.compat.townstead.TownsteadObservations;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The typed adapter against a fake {@code api.v1}: probing by version and revision rather than by mod
 * version, one facade failing without taking the others down, and exactly one set of subscriptions per
 * attached world.
 */
class TownsteadV1BindingTest {

    private static final VillageId VILLAGE = new VillageId(ResourceLocation.fromNamespaceAndPath("minecraft", "overworld"), 3);

    /** A subscription the fake feed hands out; closing it stops delivery, like Townstead's. */
    private static final class FakeSubscription implements Subscription {
        final Class<?> type;
        final Consumer<Object> listener;
        boolean active = true;

        FakeSubscription(Class<?> type, Consumer<Object> listener) {
            this.type = type;
            this.listener = listener;
        }

        @Override
        public boolean isActive() {
            return active;
        }

        @Override
        public void close() {
            active = false;
        }
    }

    /** A fake api.v1 with a recording event feed and switchable failures. */
    private static final class FakeApi {
        final List<FakeSubscription> subscriptions = new ArrayList<>();
        int apiVersion = 1;
        int revision = 2;
        boolean chroniclesThrows;
        Class<?> refuseSubscription;
        Map<String, Boolean> systems = Map.of("chronicles", true, "politics", false, "spirit", true);

        @SuppressWarnings("unchecked")
        final EventsApi events = proxy(EventsApi.class, (method, args) -> {
            if (method.equals("subscribe")) {
                Class<?> type = (Class<?>) args[0];
                if (type.equals(refuseSubscription)) {
                    throw new IllegalStateException("no " + type.getSimpleName() + " here");
                }
                FakeSubscription subscription = new FakeSubscription(type, (Consumer<Object>) args[1]);
                subscriptions.add(subscription);
                return subscription;
            }
            return null;
        });

        final SettingsApi settings = new SettingsApi() {
            @Override
            public List<String> systems() {
                return List.copyOf(systems.keySet());
            }

            @Override
            public boolean systemEnabled(String system) {
                return systems.getOrDefault(system, true);
            }
        };

        final PoliticsApi politics = new PoliticsApi() {
        };

        TownsteadApiV1 api() {
            return proxy(TownsteadApiV1.class, (method, args) -> switch (method) {
                case "getApiVersion" -> apiVersion;
                case "getApiRevision" -> revision;
                case "getModVersion" -> "0.8.0+1.20.1";
                case "events" -> events;
                case "villages" -> new NoVillages();
                case "chronicles" -> {
                    if (chroniclesThrows) {
                        throw new IllegalStateException("chronicles archive offline");
                    }
                    yield new NoChronicles();
                }
                case "settings" -> settings;
                case "politics" -> politics;
                // villagers(), work(), calendar() and the rest: the adapter never touches them.
                default -> null;
            });
        }

        void fire(Object event) {
            for (FakeSubscription subscription : List.copyOf(subscriptions)) {
                if (subscription.active && subscription.type.isInstance(event)) {
                    subscription.listener.accept(event);
                }
            }
        }

        long active() {
            return subscriptions.stream().filter(subscription -> subscription.active).count();
        }
    }

    private interface Handler {
        Object answer(String method, Object[] args);
    }

    /*
     * Plain classes rather than proxies for the facades whose signatures name Minecraft types: a proxy's
     * static initialiser initialises every parameter type, and Entity or MinecraftServer cannot initialise
     * without a bootstrapped game. The adapter only needs these to exist.
     */

    private static final class NoVillages implements VillagesApi {
        @Override public Optional<com.aetherianartificer.townstead.api.v1.model.VillageSnapshot> village(
                net.minecraft.server.MinecraftServer server, VillageId id) { return Optional.empty(); }
        @Override public Optional<com.aetherianartificer.townstead.api.v1.model.VillageSnapshot> village(
                net.minecraft.server.level.ServerLevel level, int villageId) { return Optional.empty(); }
        @Override public Optional<com.aetherianartificer.townstead.api.v1.model.VillageSnapshot> nearest(
                net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) { return Optional.empty(); }
        @Override public List<com.aetherianartificer.townstead.api.v1.model.VillageSnapshot> all(
                net.minecraft.server.level.ServerLevel level) { return List.of(); }
        @Override public Optional<VillageId> homeOf(net.minecraft.world.entity.Entity entity) { return Optional.empty(); }
        @Override public Optional<SpiritSnapshot> spirit(net.minecraft.server.MinecraftServer server, VillageId id) {
            return Optional.empty();
        }
        @Override public List<com.aetherianartificer.townstead.api.v1.model.BuildingSnapshot> buildings(
                net.minecraft.server.MinecraftServer server, VillageId id) { return List.of(); }
        @Override public Optional<com.aetherianartificer.townstead.api.v1.model.BuildingSnapshot> buildingAt(
                net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) { return Optional.empty(); }
        @Override public Optional<com.aetherianartificer.townstead.api.v1.model.VillageNeedsSummary> needs(
                net.minecraft.server.MinecraftServer server, VillageId id) { return Optional.empty(); }
        @Override public List<String> spiritIds() { return List.of(); }
        @Override public boolean isKnownSpirit(String spiritId) { return false; }
        @Override public List<Integer> spiritTierThresholds() { return List.of(); }
    }

    private static final class NoChronicles implements ChroniclesApi {
        @Override public boolean archiveAvailable() { return false; }
        @Override public int counter(net.minecraft.server.MinecraftServer server, java.util.UUID subject, String key) {
            return 0;
        }
        @Override public Map<String, Integer> counters(net.minecraft.server.MinecraftServer server, java.util.UUID subject) {
            return Map.of();
        }
        @Override public java.util.concurrent.CompletableFuture<com.aetherianartificer.townstead.api.v1.model.Page<
                com.aetherianartificer.townstead.api.v1.model.ChronicleEventView>> bySubject(java.util.UUID subject,
                com.aetherianartificer.townstead.api.v1.model.Cursor cursor, int limit) { return null; }
        @Override public java.util.concurrent.CompletableFuture<com.aetherianartificer.townstead.api.v1.model.Page<
                com.aetherianartificer.townstead.api.v1.model.ChronicleEventView>> byVillage(VillageId village,
                com.aetherianartificer.townstead.api.v1.model.Cursor cursor, int limit) { return null; }
        @Override public java.util.concurrent.CompletableFuture<com.aetherianartificer.townstead.api.v1.model.Page<
                com.aetherianartificer.townstead.api.v1.model.ChronicleEventView>> byDay(long worldDay,
                com.aetherianartificer.townstead.api.v1.model.Cursor cursor, int limit) { return null; }
        @Override public java.util.concurrent.CompletableFuture<com.aetherianartificer.townstead.api.v1.model.Page<
                com.aetherianartificer.townstead.api.v1.model.ChronicleEventView>> byDayRange(long fromDay, long toDay,
                com.aetherianartificer.townstead.api.v1.model.Cursor cursor, int limit) { return null; }
        @Override public java.util.concurrent.CompletableFuture<Optional<
                com.aetherianartificer.townstead.api.v1.model.ChronicleEventView>> byId(long eventId) { return null; }
        @Override public List<com.aetherianartificer.townstead.api.v1.model.ChronicleEventView> recent(
                java.util.function.Predicate<com.aetherianartificer.townstead.api.v1.model.ChronicleEventView> filter,
                int limit) { return List.of(); }
        @Override public Optional<com.aetherianartificer.townstead.api.v1.model.VillageDigestView> digest(
                net.minecraft.server.MinecraftServer server, VillageId village,
                com.aetherianartificer.townstead.api.v1.model.Cursor cursor, int limit) { return Optional.empty(); }
        @Override public java.util.OptionalLong emit(net.minecraft.server.level.ServerLevel level,
                net.minecraft.world.entity.LivingEntity actor, net.minecraft.world.entity.LivingEntity other,
                String triggerKey, float magnitude, Map<String, String> params) { return java.util.OptionalLong.empty(); }
        @Override public boolean addCounter(net.minecraft.server.MinecraftServer server, java.util.UUID subject,
                String key, int amount) { return false; }
        @Override public Beliefs beliefs() { return null; }
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Handler handler) {
        return (T) Proxy.newProxyInstance(TownsteadV1BindingTest.class.getClassLoader(), new Class<?>[] {type},
                (self, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "equals" -> self == args[0];
                            case "hashCode" -> System.identityHashCode(self);
                            default -> type.getSimpleName() + "(fake)";
                        };
                    }
                    return handler.answer(method.getName(), args == null ? new Object[0] : args);
                });
    }

    private static SpiritSnapshot spirit(String classification, int tier, String primary) {
        return new SpiritSnapshot(VILLAGE, Map.of(), 0, 0, classification, tier, Optional.ofNullable(primary),
                Optional.empty(), List.of(), Component.literal(""));
    }

    @Test
    void revisionTwoReportsEveryServerCapabilityAndNoDialogueEntry() {
        FakeApi fake = new FakeApi();
        TownsteadV1Binding binding = new TownsteadV1Binding("0.8.0+1.20.1", fake.api());
        binding.attachTo(new Object());

        TownsteadCapabilities capabilities = binding.capabilities();
        assertEquals(TownsteadCapabilities.State.BOUND, capabilities.state());
        assertEquals(1, capabilities.apiVersion().getAsInt());
        assertEquals(2, capabilities.apiRevision().getAsInt());
        for (TownsteadCapability capability : List.of(TownsteadCapability.VILLAGE_QUERIES,
                TownsteadCapability.EVENTS, TownsteadCapability.SETTINGS, TownsteadCapability.CHRONICLES,
                TownsteadCapability.POLITICS)) {
            assertTrue(capabilities.usable(capability), capability + ": " + capabilities.availability(capability));
        }
        assertFalse(capabilities.usable(TownsteadCapability.CLIENT_UI),
                "api.v1 0.8.0 has no dialogue action hook, so no entry is offered");
        assertTrue(capabilities.availability(TownsteadCapability.POLITICS).detail().contains("off in this world"),
                "a system switched off in Switchboard is reported as such");
        assertEquals(Map.of("chronicles", true, "politics", false, "spirit", true), binding.systems());
    }

    @Test
    void revisionOneDegradesTheRevisionTwoSurfaceWithoutFailingToLink() {
        FakeApi fake = new FakeApi();
        fake.revision = 1;
        TownsteadV1Binding binding = new TownsteadV1Binding("0.8.0-alpha", fake.api());
        binding.attachTo(new Object());

        TownsteadCapabilities capabilities = binding.capabilities();
        assertEquals(TownsteadCapabilities.State.BOUND, capabilities.state());
        assertFalse(capabilities.usable(TownsteadCapability.SETTINGS));
        assertTrue(capabilities.availability(TownsteadCapability.SETTINGS).detail().contains("revision 2"));
        assertFalse(capabilities.usable(TownsteadCapability.POLITICS));
        assertTrue(binding.systems().isEmpty(), "unsupported is not the same as every system on");
        assertEquals(4, fake.active(), "no WorldSettingsChangedEvent subscription below revision 2");
    }

    @Test
    void anotherApiGenerationIsUnsupported() {
        FakeApi fake = new FakeApi();
        fake.apiVersion = 2;
        TownsteadV1Binding binding = new TownsteadV1Binding("9.0.0", fake.api());
        binding.attachTo(new Object());

        assertEquals(TownsteadCapabilities.State.UNSUPPORTED, binding.capabilities().state());
        assertEquals(0, fake.active(), "nothing is subscribed against an API this build was not written for");
    }

    @Test
    void oneFailingFacadeOrSubscriptionLeavesTheRestUsable() {
        FakeApi fake = new FakeApi();
        fake.chroniclesThrows = true;
        fake.refuseSubscription = BuildingRemovedEvent.class;
        TownsteadV1Binding binding = new TownsteadV1Binding("0.8.0+1.20.1", fake.api());
        binding.attachTo(new Object());

        TownsteadCapabilities capabilities = binding.capabilities();
        assertFalse(capabilities.usable(TownsteadCapability.CHRONICLES));
        assertTrue(capabilities.availability(TownsteadCapability.CHRONICLES).detail().contains("archive offline"));
        assertTrue(capabilities.usable(TownsteadCapability.VILLAGE_QUERIES));
        assertTrue(capabilities.usable(TownsteadCapability.EVENTS), "four of five subscriptions still feed it");
        assertTrue(capabilities.availability(TownsteadCapability.EVENTS).detail().contains("BuildingRemovedEvent"));
        assertEquals(4, binding.activeSubscriptions());
    }

    @Test
    void eachWorldHoldsExactlyOneSetOfSubscriptionsAndNothingFromTheLastOne() {
        FakeApi fake = new FakeApi();
        TownsteadV1Binding binding = new TownsteadV1Binding("0.8.0+1.20.1", fake.api());
        Object firstWorld = new Object();

        binding.attachTo(firstWorld);
        binding.attachTo(firstWorld);
        assertEquals(5, fake.active(), "attaching the same world twice subscribes once");
        fake.fire(new BuildingEstablishedEvent(null, VILLAGE, 12, "bakery", "bakery", 1));
        assertEquals(1, binding.observations().buildingsEstablished());

        binding.detach();
        assertEquals(0, fake.active(), "every subscription is closed when the world stops");
        assertEquals(0, binding.activeSubscriptions());
        assertFalse(binding.attached());
        assertEquals(TownsteadObservations.NONE, binding.observations());
        fake.fire(new BuildingEstablishedEvent(null, VILLAGE, 13, "inn", "inn", 1));
        assertEquals(0, binding.observations().buildingsEstablished(), "a closed subscription delivers nothing");

        binding.attachTo(new Object());
        assertEquals(5, fake.active(), "the second world gets one fresh set");
        assertEquals(5, binding.activeSubscriptions());
        assertEquals(0, binding.observations().buildingsEstablished(), "and none of the first world's counts");
    }

    @Test
    void attachingAnotherWorldReplacesTheOldSetInsteadOfAddingToIt() {
        FakeApi fake = new FakeApi();
        TownsteadV1Binding binding = new TownsteadV1Binding("0.8.0+1.20.1", fake.api());

        binding.attachTo(new Object());
        binding.attachTo(new Object());

        assertEquals(5, fake.active());
        assertEquals(10, fake.subscriptions.size());
    }

    @Test
    void eventsAreCountedForDiagnosticsAndCreditableChangesAreToldApart() {
        FakeApi fake = new FakeApi();
        TownsteadV1Binding binding = new TownsteadV1Binding("0.8.0+1.20.1", fake.api());
        binding.attachTo(new Object());

        fake.fire(new BuildingEstablishedEvent(null, VILLAGE, 12, "bakery", "bakery", 1));
        fake.fire(new BuildingUpgradedEvent(null, VILLAGE, 12, "smithy_l1", "smithy_l2", 1, 2));
        fake.fire(new BuildingUpgradedEvent(null, VILLAGE, 12, "smithy_l2", "smithy_l1", 2, 1));
        fake.fire(new BuildingRemovedEvent(null, VILLAGE, 12, "smithy_l1"));
        fake.fire(new VillageSpiritChangedEvent(null, VILLAGE, spirit("single", 1, "nautical"),
                spirit("single", 2, "nautical")));
        fake.fire(new VillageSpiritChangedEvent(null, VILLAGE, spirit("single", 2, "nautical"),
                spirit("blend", 2, "nautical")));

        TownsteadObservations observed = binding.observations();
        assertEquals(1, observed.buildingsEstablished());
        assertEquals(2, observed.buildingsUpgraded());
        assertEquals(1, observed.buildingTierUps(), "a downgrade is a change, not a creditable one");
        assertEquals(1, observed.buildingsRemoved());
        assertEquals(2, observed.spiritChanges());
        assertEquals(1, observed.spiritTierUps(), "a classification change at the same tier is not a milestone");
        assertEquals(3, observed.creditableChanges());
        assertTrue(observed.lastEvent().orElseThrow().contains("single/2 nautical -> blend/2 nautical"),
                observed.lastEvent().toString());
    }

    @Test
    void aSettingsChangeInvalidatesTheCachedSystems() {
        FakeApi fake = new FakeApi();
        TownsteadV1Binding binding = new TownsteadV1Binding("0.8.0+1.20.1", fake.api());
        binding.attachTo(new Object());
        assertEquals(Boolean.TRUE, binding.systems().get("chronicles"));

        fake.systems = Map.of("chronicles", false);
        assertEquals(Boolean.TRUE, binding.systems().get("chronicles"), "cached until Townstead says it changed");
        fake.fire(new WorldSettingsChangedEvent(null, Set.of(), Set.of(), Set.of("chronicles")));

        assertEquals(Map.of("chronicles", false), binding.systems());
        assertEquals(1, binding.observations().settingsChanges());
        assertTrue(binding.capabilities().availability(TownsteadCapability.CHRONICLES).detail()
                .contains("off in this world"));
    }

    @Test
    void theMapperKeepsDimensionAndIdExactly() {
        VillageId nether = new VillageId(ResourceLocation.fromNamespaceAndPath("minecraft", "the_nether"), 3);

        assertEquals(TestFixtures.NETHER_3, TownsteadCommunityMapper.community(nether).orElseThrow());
        assertEquals(nether, TownsteadCommunityMapper.village(TestFixtures.NETHER_3));
        assertEquals(TestFixtures.OVERWORLD_3, TownsteadCommunityMapper.community(VILLAGE).orElseThrow());
        assertTrue(TownsteadCommunityMapper.community(null).isEmpty());
    }

    @Test
    void anUnattachedBindingIgnoresTheFeed() {
        FakeApi fake = new FakeApi();
        TownsteadV1Binding binding = new TownsteadV1Binding("0.8.0+1.20.1", fake.api());

        binding.onEstablished(new BuildingEstablishedEvent(null, VILLAGE, 1, "bakery", "bakery", 1));

        assertEquals(0, binding.observations().buildingsEstablished());
        assertEquals(0, fake.active(), "nothing subscribes before a world exists");
    }
}
