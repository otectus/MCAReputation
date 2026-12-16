package dev.otectus.mcareputation.compat.townstead.v1;

import com.aetherianartificer.townstead.api.v1.EventsApi;
import com.aetherianartificer.townstead.api.v1.PoliticsApi;
import com.aetherianartificer.townstead.api.v1.SettingsApi;
import com.aetherianartificer.townstead.api.v1.TownsteadApiV1;
import com.aetherianartificer.townstead.api.v1.VillagesApi;
import com.aetherianartificer.townstead.api.v1.event.BuildingEstablishedEvent;
import com.aetherianartificer.townstead.api.v1.event.BuildingRemovedEvent;
import com.aetherianartificer.townstead.api.v1.event.BuildingUpgradedEvent;
import com.aetherianartificer.townstead.api.v1.event.Subscription;
import com.aetherianartificer.townstead.api.v1.event.TownsteadEvent;
import com.aetherianartificer.townstead.api.v1.event.VillageSpiritChangedEvent;
import com.aetherianartificer.townstead.api.v1.event.WorldSettingsChangedEvent;
import com.aetherianartificer.townstead.api.v1.model.SpiritSnapshot;
import com.aetherianartificer.townstead.api.v1.model.VillageId;
import com.aetherianartificer.townstead.api.v1.model.VillageSnapshot;
import dev.otectus.mcareputation.McaReputation;
import dev.otectus.mcareputation.community.CommunityKey;
import dev.otectus.mcareputation.compat.townstead.TownsteadBinding;
import dev.otectus.mcareputation.compat.townstead.TownsteadCapabilities;
import dev.otectus.mcareputation.compat.townstead.TownsteadCapabilities.Availability;
import dev.otectus.mcareputation.compat.townstead.TownsteadCapability;
import dev.otectus.mcareputation.compat.townstead.TownsteadObservations;
import dev.otectus.mcareputation.compat.townstead.TownsteadVillage;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The typed adapter over Townstead's public {@code api.v1}, the only class family in this mod that names
 * a Townstead type.
 *
 * <p>Compiled against the hash-pinned, compile-only API jar in {@code libs/api/} (extracted from the
 * published Townstead 0.8.0 artifact) and loaded by {@code TownsteadBridge} by name, after Townstead is
 * known to be installed. It links only to {@code api.v1} — never to {@code api.impl}, never to a private
 * field — and {@code TownsteadBindingProbeTest} replays every member it links against the published jar.
 *
 * <p>What it does is deliberately small. It probes the API generation and revision once and reports each
 * facade separately; for each world it subscribes, through {@code events()} only and never the loader
 * bus mirror, to the building, spirit and settings events, which feed diagnostics and invalidate the
 * cached settings; and it answers exact-id village reads for {@code debug townstead}. It records no deed,
 * resolves nothing and reads no political answer into standing: Townstead's own producer still files its
 * three deeds, and nothing here could become a second one.
 *
 * <p>Revision-2 surface ({@code settings()}, {@code politics()}, {@code WorldSettingsChangedEvent}) is
 * touched only from {@link Revision2}, and only once the probed revision says it exists, so a revision-1
 * build degrades instead of failing to link.
 */
public final class TownsteadV1Binding implements TownsteadBinding {

    /** The {@code api.v1} generation this adapter was written against. */
    static final int SUPPORTED_API_VERSION = 1;

    /** The revision that added {@code settings()}, {@code politics()} and {@code WorldSettingsChangedEvent}. */
    static final int SETTINGS_REVISION = 2;

    /** Townstead lists about twenty systems; this only bounds what a diagnostic will hold. */
    static final int MAX_SYSTEMS = 64;

    private final TownsteadApiV1 api;
    private final TownsteadCapabilities probed;
    private final int revision;

    // ---- per world: taken in attach, released in detach. The server is held only as an identity.
    private final List<Subscription> subscriptions = new ArrayList<>();
    private Object world;
    private Availability eventsAvailability;
    private Map<String, Boolean> systems;
    private long established;
    private long upgraded;
    private long tierUps;
    private long removed;
    private long spiritChanges;
    private long spiritTierUps;
    private long settingsChanges;
    private String lastEvent;
    private long lastEventGameTime = -1L;

    /** The production constructor {@code TownsteadBridge} calls by name. */
    public TownsteadV1Binding(String modVersion) {
        this(modVersion, TownsteadApiV1.get());
    }

    /** Test seam: binds an explicit implementation instead of Townstead's installed one. */
    TownsteadV1Binding(String modVersion, TownsteadApiV1 api) {
        this.api = api;
        this.probed = probe(modVersion, api);
        this.revision = probed.apiRevision().orElse(0);
    }

    /** One probe, at construction: generation, revision, and each facade on its own. */
    static TownsteadCapabilities probe(String modVersion, TownsteadApiV1 api) {
        Optional<String> version = Optional.ofNullable(modVersion).filter(value -> !value.isBlank());
        if (api == null) {
            return TownsteadCapabilities.failed(version, "TownsteadApiV1.get() returned nothing");
        }
        int apiVersion;
        int apiRevision;
        try {
            apiVersion = api.getApiVersion();
            apiRevision = api.getApiRevision();
            if (version.isEmpty()) {
                version = Optional.ofNullable(api.getModVersion()).filter(value -> !value.isBlank());
            }
        } catch (Throwable t) {
            return TownsteadCapabilities.failed(version, "the api.v1 version probe threw " + t);
        }
        if (apiVersion != SUPPORTED_API_VERSION) {
            return TownsteadCapabilities.unsupported(version, "api.v1 reports generation " + apiVersion
                    + "; this build was written against " + SUPPORTED_API_VERSION);
        }
        EnumMap<TownsteadCapability, Availability> capabilities = new EnumMap<>(TownsteadCapability.class);
        capabilities.put(TownsteadCapability.VILLAGE_QUERIES, facade(api::villages,
                "villages(): exact village, building and spirit reads"));
        capabilities.put(TownsteadCapability.EVENTS, facade(api::events,
                "events(): subscribed when a world starts"));
        capabilities.put(TownsteadCapability.CHRONICLES, facade(api::chronicles,
                "chronicles(): reachable; Townstead projects Reputation incidents itself"));
        if (apiRevision >= SETTINGS_REVISION) {
            capabilities.put(TownsteadCapability.SETTINGS, Revision2.settings(api));
            capabilities.put(TownsteadCapability.POLITICS, Revision2.politics(api));
        } else {
            Availability missing = Availability.unavailable("needs api.v1 revision " + SETTINGS_REVISION
                    + " (found " + apiRevision + ")");
            capabilities.put(TownsteadCapability.SETTINGS, missing);
            capabilities.put(TownsteadCapability.POLITICS, missing);
        }
        return new TownsteadCapabilities(TownsteadCapabilities.State.BOUND, version, OptionalInt.of(apiVersion),
                OptionalInt.of(apiRevision), capabilities, Optional.empty());
    }

    private static Availability facade(Supplier<?> facade, String detail) {
        try {
            return facade.get() != null ? Availability.usable(detail)
                    : Availability.unavailable("the facade is missing (null)");
        } catch (Throwable t) {
            return Availability.unavailable("the facade threw " + t);
        }
    }

    @Override
    public synchronized TownsteadCapabilities capabilities() {
        TownsteadCapabilities result = probed;
        if (!probed.bound()) {
            return result;
        }
        if (eventsAvailability != null) {
            result = result.with(TownsteadCapability.EVENTS, eventsAvailability);
        }
        Map<String, Boolean> effective = systems();
        if (probed.usable(TownsteadCapability.CHRONICLES) && Boolean.FALSE.equals(effective.get("chronicles"))) {
            result = result.with(TownsteadCapability.CHRONICLES, Availability.usable(
                    "chronicles(): reachable, but the chronicles system is off in this world"));
        }
        if (probed.usable(TownsteadCapability.POLITICS) && Boolean.FALSE.equals(effective.get("politics"))) {
            result = result.with(TownsteadCapability.POLITICS, Availability.usable(
                    "politics(): reachable, but the politics system is off in this world"));
        }
        return result;
    }

    @Override
    public void attach(MinecraftServer server) {
        attachTo(server);
    }

    /**
     * Takes one world's subscriptions. Keyed on the server's identity alone, which is all that is needed:
     * the same server again is a no-op, a different one replaces the old set rather than adding to it.
     */
    synchronized void attachTo(Object world) {
        if (world == null || !probed.bound()) {
            return;
        }
        if (this.world == world) {
            return;
        }
        if (this.world != null) {
            detach();
        }
        this.world = world;
        List<String> failures = new ArrayList<>();
        EventsApi events;
        try {
            events = api.events();
        } catch (Throwable t) {
            events = null;
            failures.add("events() threw " + t);
        }
        if (events != null) {
            subscribe(events, BuildingEstablishedEvent.class, this::onEstablished, failures);
            subscribe(events, BuildingUpgradedEvent.class, this::onUpgraded, failures);
            subscribe(events, BuildingRemovedEvent.class, this::onRemoved, failures);
            subscribe(events, VillageSpiritChangedEvent.class, this::onSpiritChanged, failures);
            if (revision >= SETTINGS_REVISION) {
                Revision2.subscribeSettings(this, events, failures);
            }
        } else if (failures.isEmpty()) {
            failures.add("events() is missing (null)");
        }
        if (failures.isEmpty()) {
            eventsAvailability = Availability.usable("events(): " + subscriptions.size()
                    + " subscriptions for this world");
        } else if (subscriptions.isEmpty()) {
            eventsAvailability = Availability.unavailable(String.join("; ", failures));
        } else {
            eventsAvailability = Availability.usable("events(): " + subscriptions.size()
                    + " subscriptions, some failed: " + String.join("; ", failures));
        }
        if (!failures.isEmpty()) {
            McaReputation.LOGGER.warn("[MCA: Reputation] Townstead event subscriptions incomplete: {}",
                    String.join("; ", failures));
        }
    }

    <E extends TownsteadEvent> void subscribe(EventsApi events, Class<E> type, Consumer<E> listener,
                                              List<String> failures) {
        try {
            Subscription subscription = events.subscribe(type, event -> {
                try {
                    listener.accept(event);
                } catch (Throwable t) {
                    McaReputation.LOGGER.debug("[MCA: Reputation] Townstead {} listener failed", type.getSimpleName(), t);
                }
            });
            if (subscription != null) {
                subscriptions.add(subscription);
            } else {
                failures.add(type.getSimpleName() + ": subscribe returned nothing");
            }
        } catch (Throwable t) {
            failures.add(type.getSimpleName() + ": " + t);
        }
    }

    @Override
    public synchronized void detach() {
        for (Subscription subscription : subscriptions) {
            try {
                subscription.close();
            } catch (Throwable t) {
                McaReputation.LOGGER.debug("[MCA: Reputation] closing a Townstead subscription failed", t);
            }
        }
        subscriptions.clear();
        world = null;
        eventsAvailability = null;
        systems = null;
        established = 0;
        upgraded = 0;
        tierUps = 0;
        removed = 0;
        spiritChanges = 0;
        spiritTierUps = 0;
        settingsChanges = 0;
        lastEvent = null;
        lastEventGameTime = -1L;
    }

    @Override
    public synchronized boolean attached() {
        return world != null;
    }

    @Override
    public synchronized int activeSubscriptions() {
        int active = 0;
        for (Subscription subscription : subscriptions) {
            try {
                if (subscription.isActive()) {
                    active++;
                }
            } catch (Throwable ignored) {
                // A subscription that cannot say is not counted as live.
            }
        }
        return active;
    }

    @Override
    public synchronized TownsteadObservations observations() {
        return new TownsteadObservations(established, upgraded, tierUps, removed, spiritChanges, spiritTierUps,
                settingsChanges, Optional.ofNullable(lastEvent), lastEventGameTime);
    }

    @Override
    public synchronized Map<String, Boolean> systems() {
        if (world == null || revision < SETTINGS_REVISION || !probed.usable(TownsteadCapability.SETTINGS)) {
            return Map.of();
        }
        if (systems == null) {
            try {
                systems = Revision2.systems(api, MAX_SYSTEMS);
            } catch (Throwable t) {
                McaReputation.LOGGER.debug("[MCA: Reputation] reading Townstead's systems failed", t);
                return Map.of();
            }
        }
        return systems;
    }

    @Override
    public Optional<TownsteadVillage> village(MinecraftServer server, CommunityKey community) {
        if (server == null || community == null || !probed.usable(TownsteadCapability.VILLAGE_QUERIES)) {
            return Optional.empty();
        }
        try {
            VillagesApi villages = api.villages();
            VillageId id = TownsteadCommunityMapper.village(community);
            Optional<VillageSnapshot> found = villages.village(server, id);
            if (found.isEmpty()) {
                return Optional.empty();
            }
            VillageSnapshot village = found.get();
            Optional<String> spirit = villages.spirit(server, id).map(TownsteadV1Binding::describeSpirit);
            return Optional.of(new TownsteadVillage(community, village.name(), village.buildingCount(),
                    village.residentCount(), village.playerFounded(), spirit));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] Townstead village read failed for {}", community, t);
            return Optional.empty();
        }
    }

    // ------------------------------------------------------------------
    // Event feed: counters only, and only while a world is attached. Subscriptions are closed on
    // detach, so nothing from a previous world can arrive in the next one's counts.
    // ------------------------------------------------------------------

    synchronized void onEstablished(BuildingEstablishedEvent event) {
        if (world == null) {
            return;
        }
        established++;
        note(event.level(), "building established " + TownsteadCommunityMapper.describe(event.village())
                + " #" + event.buildingId() + " " + event.type());
    }

    synchronized void onUpgraded(BuildingUpgradedEvent event) {
        if (world == null) {
            return;
        }
        upgraded++;
        if (event.tierAfter() > event.tierBefore()) {
            tierUps++;
        }
        note(event.level(), "building changed " + TownsteadCommunityMapper.describe(event.village()) + " #"
                + event.buildingId() + " " + event.typeBefore() + " -> " + event.typeAfter());
    }

    synchronized void onRemoved(BuildingRemovedEvent event) {
        if (world == null) {
            return;
        }
        removed++;
        note(event.level(), "building removed " + TownsteadCommunityMapper.describe(event.village()) + " #"
                + event.buildingId() + " " + event.type());
    }

    synchronized void onSpiritChanged(VillageSpiritChangedEvent event) {
        if (world == null) {
            return;
        }
        spiritChanges++;
        if (event.after() != null && event.before() != null && event.after().tierIndex() > event.before().tierIndex()) {
            spiritTierUps++;
        }
        note(event.level(), "spirit " + TownsteadCommunityMapper.describe(event.village()) + " "
                + describeSpirit(event.before()) + " -> " + describeSpirit(event.after()));
    }

    synchronized void onSettingsChanged(MinecraftServer source) {
        if (world == null || source != null && source != world) {
            return;
        }
        settingsChanges++;
        systems = null;
    }

    private void note(ServerLevel level, String description) {
        lastEvent = description;
        try {
            lastEventGameTime = level == null ? -1L : level.getGameTime();
        } catch (Throwable t) {
            lastEventGameTime = -1L;
        }
    }

    static String describeSpirit(SpiritSnapshot spirit) {
        if (spirit == null) {
            return "?";
        }
        return spirit.classification() + "/" + spirit.tierIndex()
                + spirit.primarySpiritId().map(primary -> " " + primary).orElse("");
    }

    /**
     * Everything that only exists from API revision 2. Kept in its own class so a revision-1 Townstead,
     * which lacks these types, never has to resolve them.
     */
    private static final class Revision2 {

        static Availability settings(TownsteadApiV1 api) {
            try {
                SettingsApi settings = api.settings();
                return settings == null || settings == SettingsApi.EMPTY
                        ? Availability.unavailable("settings() answers its empty default")
                        : Availability.usable("settings(): effective Switchboard state, read-only");
            } catch (Throwable t) {
                return Availability.unavailable("settings() threw " + t);
            }
        }

        static Availability politics(TownsteadApiV1 api) {
            try {
                PoliticsApi politics = api.politics();
                return politics == null || politics == PoliticsApi.EMPTY
                        ? Availability.unavailable("politics() answers its empty default")
                        : Availability.usable("politics(): read-only; never consulted for standing or permission");
            } catch (Throwable t) {
                return Availability.unavailable("politics() threw " + t);
            }
        }

        /** The systems Townstead lists, each with its effective state; ids it does not list are not guessed. */
        static Map<String, Boolean> systems(TownsteadApiV1 api, int max) {
            SettingsApi settings = api.settings();
            if (settings == null) {
                return Map.of();
            }
            LinkedHashMap<String, Boolean> states = new LinkedHashMap<>();
            for (String system : settings.systems()) {
                if (states.size() >= max) {
                    break;
                }
                if (system != null && !system.isBlank()) {
                    states.put(system, settings.systemEnabled(system));
                }
            }
            return Collections.unmodifiableMap(states);
        }

        static void subscribeSettings(TownsteadV1Binding binding, EventsApi events, List<String> failures) {
            binding.subscribe(events, WorldSettingsChangedEvent.class,
                    event -> binding.onSettingsChanged(event.server()), failures);
        }
    }
}
