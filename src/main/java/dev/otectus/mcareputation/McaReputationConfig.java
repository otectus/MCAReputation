package dev.otectus.mcareputation;

import dev.otectus.mcareputation.reputation.ReputationBounds;
import dev.otectus.mcareputation.reputation.ReputationPolicy;
import dev.otectus.mcareputation.state.StandingOutbox;
import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import net.minecraftforge.common.ForgeConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

import java.util.List;
import java.util.function.Supplier;

/**
 * Server-authoritative common configuration and client presentation configuration (spec §23).
 *
 * <p>Two properties matter more than the individual options:
 *
 * <ol>
 *   <li><b>Every read is safe before the config is loaded.</b> {@link #read} swallows the
 *       {@code IllegalStateException} Forge throws for an unloaded spec and returns the documented
 *       default. Pure domain tests, early classloading, and datagen therefore all see sane values
 *       instead of an exception, and no caller has to remember to guard.</li>
 *   <li><b>Config may tighten a bound, never loosen one.</b> Every accessor that feeds a stored
 *       collection or a score is clamped against {@link ReputationBounds}, so hand-editing the TOML
 *       cannot produce an unbounded witness list or a score that overflows an {@code int} (§23.1).</li>
 * </ol>
 *
 * <p>Disabling a subsystem changes behaviour only. Nothing here deletes saved records: a server owner
 * who turns decay off and back on gets the same ledger they left (§23.1).
 */
public final class McaReputationConfig {

    public static final Common COMMON;
    public static final ForgeConfigSpec COMMON_SPEC;
    public static final Client CLIENT;
    public static final ForgeConfigSpec CLIENT_SPEC;

    static {
        Pair<Common, ForgeConfigSpec> common = new ForgeConfigSpec.Builder().configure(Common::new);
        COMMON = common.getLeft();
        COMMON_SPEC = common.getRight();

        Pair<Client, ForgeConfigSpec> client = new ForgeConfigSpec.Builder().configure(Client::new);
        CLIENT = client.getLeft();
        CLIENT_SPEC = client.getRight();
    }

    private McaReputationConfig() {
    }

    /**
     * Reads a config value, falling back to {@code fallback} when the spec is not loaded yet (or at
     * all, as in unit tests and on a client that never joined a server).
     */
    private static <T> T read(Supplier<T> value, T fallback) {
        try {
            T read = value.get();
            return read == null ? fallback : read;
        } catch (Throwable t) {
            return fallback;
        }
    }

    /**
     * Rewrites every enum-typed value held in {@code data} to its constant's exact name, in place, and
     * returns how many it rewrote (0.6.6).
     *
     * <p>When the loader inserts a missing or invalid enum key it puts the default into the live config
     * as an {@code Enum} instance, although the file receives its name. A value read back from the file
     * may also differ from the constant in case only ({@code "bottom_left"}), which the loader accepts.
     * Config tools that read the live config as the file would hold it reject both — Jupiter reports the
     * key as a missing entry. Only the representation changes: a value that names no constant is left
     * for the loader's own validation, and every other key is untouched.
     */
    public static int canonicalizeEnumValues(UnmodifiableConfig spec, Config data) {
        int rewritten = 0;
        for (UnmodifiableConfig.Entry entry : spec.entrySet()) {
            List<String> key = List.of(entry.getKey());
            Object specValue = entry.getValue();
            Object stored = data.get(key);
            if (specValue instanceof UnmodifiableConfig section) {
                if (stored instanceof Config child) {
                    rewritten += canonicalizeEnumValues(section, child);
                }
            } else if (specValue instanceof ForgeConfigSpec.ValueSpec value
                    && value.getDefault() instanceof Enum<?> fallback) {
                String canonical = canonicalEnumName(fallback.getDeclaringClass(), stored);
                if (canonical != null && !canonical.equals(stored)) {
                    data.set(key, canonical);
                    rewritten++;
                }
            }
        }
        return rewritten;
    }

    /** The exact constant name {@code stored} denotes in {@code type}, or {@code null} if it names none. */
    private static String canonicalEnumName(Class<?> type, Object stored) {
        if (stored instanceof Enum<?> constant) {
            return type.isInstance(constant) ? constant.name() : null;
        }
        if (stored instanceof String name) {
            for (Object constant : type.getEnumConstants()) {
                if (((Enum<?>) constant).name().equalsIgnoreCase(name)) {
                    return ((Enum<?>) constant).name();
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Common (server-authoritative)
    // ------------------------------------------------------------------

    public static final class Common {

        public final ForgeConfigSpec.BooleanValue enableReputation;
        public final ForgeConfigSpec.IntValue minimumScore;
        public final ForgeConfigSpec.IntValue maximumScore;
        public final ForgeConfigSpec.IntValue defaultVillageSearchRadius;
        public final ForgeConfigSpec.BooleanValue enableCoreAssaultIncidents;
        public final ForgeConfigSpec.BooleanValue enableCoreKillingIncidents;
        public final ForgeConfigSpec.BooleanValue enableCoreRescueIncidents;
        public final ForgeConfigSpec.BooleanValue enableCoreCureIncidents;
        public final ForgeConfigSpec.BooleanValue enableCoreRaidIncidents;
        public final ForgeConfigSpec.BooleanValue enableCorePvpIncidents;
        public final ForgeConfigSpec.IntValue rescueThreatWindowTicks;
        public final ForgeConfigSpec.IntValue rescueCoalesceTicks;
        public final ForgeConfigSpec.DoubleValue minimumIncidentDamage;
        public final ForgeConfigSpec.IntValue witnessRadius;
        public final ForgeConfigSpec.IntValue maxWitnesses;
        public final ForgeConfigSpec.BooleanValue requireWitnessLineOfSight;
        public final ForgeConfigSpec.BooleanValue attributeTamedDamage;
        public final ForgeConfigSpec.IntValue selfDefenseWindowTicks;
        public final ForgeConfigSpec.DoubleValue selfDefenseMultiplier;
        public final ForgeConfigSpec.IntValue assaultCoalesceTicks;
        public final ForgeConfigSpec.IntValue minRumorDelayTicks;
        public final ForgeConfigSpec.IntValue maxRumorDelayTicks;
        public final ForgeConfigSpec.BooleanValue enableVillagerOpinion;
        public final ForgeConfigSpec.IntValue opinionHearsayPercent;
        public final ForgeConfigSpec.IntValue opinionInvolvedPercent;
        public final ForgeConfigSpec.IntValue maxIncidentsPerCommunity;
        public final ForgeConfigSpec.IntValue maxIncidentsPerPlayer;
        public final ForgeConfigSpec.IntValue receiptRetentionTicks;
        public final ForgeConfigSpec.IntValue reconcileOnlineIntervalTicks;
        public final ForgeConfigSpec.BooleanValue enableScoreboardObjective;
        public final ForgeConfigSpec.ConfigValue<String> scoreboardObjectiveName;
        public final ForgeConfigSpec.BooleanValue enableTabListTier;
        public final ForgeConfigSpec.IntValue displayRefreshIntervalTicks;
        public final ForgeConfigSpec.BooleanValue enableScoreDecay;
        public final ForgeConfigSpec.BooleanValue enableTierTitles;
        public final ForgeConfigSpec.BooleanValue strictJsonValidation;
        public final ForgeConfigSpec.EnumValue<ReputationPolicy.UndeclaredAuthorityMode>
                coreAuthorityUndeclaredKinds;
        public final ForgeConfigSpec.BooleanValue enableProfiles;
        public final ForgeConfigSpec.BooleanValue enableRepeatCredit;
        public final ForgeConfigSpec.BooleanValue enableFacetOpinion;
        public final ForgeConfigSpec.IntValue maxFacetOpinionAdjustment;
        public final ForgeConfigSpec.BooleanValue enableQuestsIntegration;
        public final ForgeConfigSpec.BooleanValue enableConversationsIntegration;
        public final ForgeConfigSpec.BooleanValue enableCrimeIntegration;
        public final ForgeConfigSpec.BooleanValue enableCorpsesIntegration;
        public final ForgeConfigSpec.BooleanValue enableKingdomsIntegration;
        /** Deprecated alias of {@link #enableKingdomsIntegration}, kept for one release. */
        public final ForgeConfigSpec.BooleanValue enableUltimaKingdomsIntegration;
        public final ForgeConfigSpec.BooleanValue enableTownsteadIntegration;
        public final ForgeConfigSpec.IntValue standingJournalMaxEntries;
        public final ForgeConfigSpec.BooleanValue mirrorQuestsFallbackState;
        public final ForgeConfigSpec.BooleanValue migrateLegacyQuestsData;
        public final ForgeConfigSpec.BooleanValue debugLogging;

        Common(ForgeConfigSpec.Builder builder) {
            builder.comment("MCA: Reputation — server-authoritative settings.",
                    "Disabling a subsystem changes behaviour only; no saved record is ever deleted.").push("general");
            enableReputation = builder
                    .comment("Master switch. When false no incident is recorded and no score changes;",
                            "existing standing, titles, and history remain in the save untouched.")
                    .define("enableReputation", true);
            debugLogging = builder
                    .comment("Verbose DEBUG logging for MCA access failures, witness selection, dedupe",
                            "refusals, and score arithmetic. Never one line per tick.")
                    .define("debugLogging", false);
            builder.pop();

            builder.comment("Score bounds and community resolution.").push("scoring");
            minimumScore = builder
                    .comment("Lower clamp on a player's standing with one community.")
                    .defineInRange("minimumScore", ReputationBounds.DEFAULT_MIN_SCORE,
                            -ReputationBounds.ABSOLUTE_SCORE_LIMIT, 0);
            maximumScore = builder
                    .comment("Upper clamp on a player's standing with one community.",
                            "Must be greater than minimumScore; the two are swapped if inverted.")
                    .defineInRange("maximumScore", ReputationBounds.DEFAULT_MAX_SCORE,
                            0, ReputationBounds.ABSOLUTE_SCORE_LIMIT);
            defaultVillageSearchRadius = builder
                    .comment("Blocks searched for a nearby village when an action has no obvious home",
                            "community. Never used to invent an anchor community (spec 12.2).")
                    .defineInRange("defaultVillageSearchRadius", 128, 16, 512);
            enableScoreDecay = builder
                    .comment("Whether incident contributions fade according to their datapack decay policy.",
                            "Turning this off freezes contributions where they are; it does not restore",
                            "decay that has already happened.")
                    .define("enableScoreDecay", true);
            enableTierTitles = builder
                    .comment("Whether crossing a tier threshold grants that tier's title.")
                    .define("enableTierTitles", true);
            builder.pop();

            builder.comment("Automatic detection of core MCA actions (spec 20).").push("core_events");
            enableCoreAssaultIncidents = builder
                    .comment("Record an incident when a player harms an MCA villager.")
                    .define("enableCoreAssaultIncidents", true);
            enableCoreKillingIncidents = builder
                    .comment("Record an incident when a player kills an MCA villager.")
                    .define("enableCoreKillingIncidents", true);
            enableCoreRescueIncidents = builder
                    .comment("Record an incident when a player kills the mob attacking an MCA villager.")
                    .define("enableCoreRescueIncidents", true);
            enableCoreCureIncidents = builder
                    .comment("Record an incident when a player cures a zombie MCA villager.")
                    .define("enableCoreCureIncidents", true);
            enableCoreRaidIncidents = builder
                    .comment("Record an incident when a player is credited with a village surviving a raid.")
                    .define("enableCoreRaidIncidents", true);
            enableCorePvpIncidents = builder
                    .comment("Record an incident when a player kills another player where a village can see.",
                            "Off by default: on most servers duelling is not the village's business.")
                    .define("enableCorePvpIncidents", false);
            rescueThreatWindowTicks = builder
                    .comment("How recently a mob must have struck a villager for killing it to still count",
                            "as a rescue, when the mob is no longer targeting them.")
                    .defineInRange("rescueThreatWindowTicks", 100, 1, 1200);
            rescueCoalesceTicks = builder
                    .comment("Rescues of the same villager by the same player within one bucket of this",
                            "length count once, so a kited mob farm earns nothing. 0 disables bucketing.")
                    .defineInRange("rescueCoalesceTicks", 6000, 0, 72000);
            minimumIncidentDamage = builder
                    .comment("Damage below this is ignored, so chip damage and thorns do not create incidents.")
                    .defineInRange("minimumIncidentDamage", 1.0D, 0.0D, 1024.0D);
            attributeTamedDamage = builder
                    .comment("Attribute damage from a player's tamed animal to that player.")
                    .define("attributeTamedDamage", true);
            selfDefenseWindowTicks = builder
                    .comment("If the villager damaged the player within this many ticks beforehand, the",
                            "retaliation is treated as self-defence.")
                    .defineInRange("selfDefenseWindowTicks", 100, 0, 6000);
            selfDefenseMultiplier = builder
                    .comment("Penalty multiplier applied to a self-defence assault, rounded toward zero.")
                    .defineInRange("selfDefenseMultiplier", 0.25D, 0.0D, 1.0D);
            assaultCoalesceTicks = builder
                    .comment("Repeated hits on the same villager within this window are one incident, so a",
                            "sustained beating is not charged once per damage tick.")
                    .defineInRange("assaultCoalesceTicks", 200, 1, 24000);
            builder.pop();

            builder.comment("Who sees a deed, and how word gets around (spec 19).").push("witnesses");
            witnessRadius = builder
                    .comment("Block radius searched for villagers who saw an incident happen.")
                    .defineInRange("witnessRadius", 24, 1, 128);
            maxWitnesses = builder
                    .comment("Maximum witnesses stored per incident.")
                    .defineInRange("maxWitnesses", ReputationBounds.MAX_WITNESSES, 1, ReputationBounds.MAX_WITNESSES);
            requireWitnessLineOfSight = builder
                    .comment("Require unobstructed line of sight before a villager counts as a witness.")
                    .define("requireWitnessLineOfSight", true);
            minRumorDelayTicks = builder
                    .comment("Shortest deterministic delay before a non-witness resident hears a rumour.")
                    .defineInRange("minRumorDelayTicks", 6000, 0, 1_000_000);
            maxRumorDelayTicks = builder
                    .comment("Longest such delay. Clamped up to minRumorDelayTicks if set lower.")
                    .defineInRange("maxRumorDelayTicks", 48000, 0, 10_000_000);
            enableVillagerOpinion = builder
                    .comment("Derive what one villager personally makes of a player from the deeds that",
                            "villager knows about. Nothing extra is saved; turning this off only stops",
                            "the question being answered.")
                    .define("enableVillagerOpinion", true);
            opinionHearsayPercent = builder
                    .comment("Weight, in percent, of a deed a villager only heard about — and of the",
                            "community baseline, which reaches them the same way.")
                    .defineInRange("opinionHearsayPercent", 50, 0, 100);
            opinionInvolvedPercent = builder
                    .comment("Weight, in percent, of a deed the villager was a subject of. Above 100",
                            "because what was done to you counts for more than what you watched.")
                    .defineInRange("opinionInvolvedPercent", 150, 100, 300);
            builder.pop();

            builder.comment("Public profiles: what a village knows a player for, and how repeated",
                            "services are credited (spec 20). Tuning lives in datapacks, not here —",
                            "these four settings switch behaviour and bound it, nothing more.")
                    .push("profiles");
            enableProfiles = builder
                    .comment("Enables new profile evidence creation and profile queries. When false,",
                            "existing payloads are retained, their profile-aging clock freezes, and",
                            "profiles report themselves disabled; scalar standing continues under its",
                            "own rules. Nothing is deleted either way.")
                    .define("enableProfiles", ReputationPolicy.DEFAULT_PROFILES_ENABLED);
            enableRepeatCredit = builder
                    .comment("Enables reward scaling for repeated services. When false, future qualified",
                            "awards take 100% of their authored value, but accepted operations still",
                            "advance the bounded accounting for the current window — an explicit operator",
                            "bypass, never a rewrite of a decision already recorded on a deed.")
                    .define("enableRepeatCredit", ReputationPolicy.DEFAULT_REPEAT_CREDIT_ENABLED);
            enableFacetOpinion = builder
                    .comment("Enables the bounded facet contribution to a villager's opinion. This is an",
                            "adjustment to an opinion this mod resolves, never a write to MCA's own",
                            "hearts, warmth, familiarity, fear, or legal state.")
                    .define("enableFacetOpinion", ReputationPolicy.DEFAULT_FACET_OPINION_ENABLED);
            maxFacetOpinionAdjustment = builder
                    .comment("Clamps the combined facet interpretation, in opinion points. A pack's own",
                            "authored weights apply first; this is the operator's ceiling over their sum.")
                    .defineInRange("maxFacetOpinionAdjustment",
                            ReputationPolicy.DEFAULT_MAX_FACET_OPINION_ADJUSTMENT, 0,
                            ReputationPolicy.MAX_FACET_OPINION_ADJUSTMENT_LIMIT);
            builder.pop();

            builder.comment("Storage bounds. These may only tighten the hard caps in the source.").push("limits");
            maxIncidentsPerCommunity = builder
                    .comment("Incidents retained for one player in one community.")
                    .defineInRange("maxIncidentsPerCommunity", ReputationBounds.MAX_INCIDENTS_PER_COMMUNITY,
                            1, ReputationBounds.MAX_INCIDENTS_PER_COMMUNITY);
            maxIncidentsPerPlayer = builder
                    .comment("Incidents retained across all of one player's communities.")
                    .defineInRange("maxIncidentsPerPlayer", ReputationBounds.MAX_INCIDENTS_PER_PLAYER,
                            1, ReputationBounds.MAX_INCIDENTS_PER_PLAYER);
            receiptRetentionTicks = builder
                    .comment("How long a delivery receipt stays answerable, in ticks. A companion that",
                            "replays an operation older than this gets no memory of it and has to",
                            "recover explicitly. The default is 14 in-game days (336000 ticks).")
                    .defineInRange("receiptRetentionTicks",
                            (int) ReputationPolicy.DEFAULT_RECEIPT_RETENTION_TICKS, 0, 100_000_000);
            reconcileOnlineIntervalTicks = builder
                    .comment("How often decay is reconciled for online players. This is a bounded sweep over",
                            "online players only — never a scan of the save or of the world.")
                    .defineInRange("reconcileOnlineIntervalTicks", 1200, 20, 72000);
            strictJsonValidation = builder
                    .comment("Treat any datapack validation error as a failed reload. The previously loaded",
                            "registries stay live either way; strict mode simply refuses to swap them.")
                    .define("strictJsonValidation", false);
            builder.pop();

            builder.comment("Showing standing outside the standing screen. Both displays are off by",
                    "default: they are always-on surfaces, and a server that wants one will say so.")
                    .push("visibility");
            enableScoreboardObjective = builder
                    .comment("Keep a dummy scoreboard objective holding each online player's standing with",
                            "the village the standing screen would open on. The objective is created and",
                            "written; which slot it is displayed in, if any, is left to the server.")
                    .define("enableScoreboardObjective", false);
            scoreboardObjectiveName = builder
                    .comment("Name of that objective. An existing objective with this name is used as it is,",
                            "never recreated.")
                    .define("scoreboardObjectiveName", "mcareputation",
                            value -> value instanceof String name && !name.isBlank());
            enableTabListTier = builder
                    .comment("Append the tier name to each player's tab-list entry. Appended to whatever",
                            "name other mods produced, so it stacks rather than overwrites.")
                    .define("enableTabListTier", false);
            displayRefreshIntervalTicks = builder
                    .comment("How often the displays are swept for online players. Standing changes and",
                            "dimension changes update immediately; this sweep exists because walking into",
                            "another village raises no event.")
                    .defineInRange("displayRefreshIntervalTicks", 100, 20, 1200);
            builder.pop();

            builder.comment("Optional companion mods. Each is a no-op when that mod is absent.").push("integration");
            enableQuestsIntegration = builder
                    .comment("Accept reputation outcomes from MCA: Quests and serve its bridge.")
                    .define("enableQuestsIntegration", true);
            enableConversationsIntegration = builder
                    .comment("Serve dialogue context, check bias, and gossip candidates to MCA: Conversations.")
                    .define("enableConversationsIntegration", true);
            enableCrimeIntegration = builder
                    .comment("Accept civic incidents and resolutions from MCA: Crime. With this off its",
                            "writes are refused as DISABLED; its detection-authority claim is unaffected,",
                            "so switch its own enableReputation off as well to hand detection back here.")
                    .define("enableCrimeIntegration", true);
            enableCorpsesIntegration = builder
                    .comment("Accept corpse looting and villager revival incidents from MCA: Corpses",
                            "(source namespace mcacorpses). With this off its writes are refused as DISABLED.")
                    .define("enableCorpsesIntegration", true);
            enableKingdomsIntegration = builder
                    .comment("Accept faction-synchronisation effects from MCA: Kingdoms (source namespace",
                            "mcakingdoms, or ultima_kingdoms from before its 0.1.1 rename). With this off its",
                            "deliverStandingEffect writes are refused as DISABLED; its reads and its",
                            "standing-journal consumer still work.")
                    .define("enableKingdomsIntegration", true);
            enableUltimaKingdomsIntegration = builder
                    .comment("Deprecated: the name enableKingdomsIntegration had before MCA: Kingdoms was",
                            "renamed from Ultima Kingdoms. Still honoured for one release: if either switch is",
                            "false, Kingdoms' writes are refused. Set enableKingdomsIntegration instead.")
                    .define("enableUltimaKingdomsIntegration", true);
            enableTownsteadIntegration = builder
                    .comment("Accept deeds and resolutions Townstead files under its own namespace",
                            "(townstead:*; its building, upgrade and spirit-milestone deeds). With this off they",
                            "are refused as DISABLED and nothing is queued here, so switching it back on pays",
                            "nothing out for the time it was off; standing already earned is kept. Townstead's",
                            "own listener keeps running: its deed points, Chronicles and political standing",
                            "are switched in Townstead's config, not here.")
                    .define("enableTownsteadIntegration", true);
            standingJournalMaxEntries = builder
                    .comment("The most standing-journal entries kept for companion consumers (MCA:",
                            "Kingdoms' faction layer is the first). Entries every consumer has acknowledged",
                            "are trimmed at each save regardless; this bounds the rest when a consumer stalls",
                            "or its mod is removed. A consumer further behind than this lapses: its next poll",
                            "reports GAP and it resumes from the oldest entry kept. /mcareputation standing",
                            "consumers lists them; ... forget <id> drops one for good.")
                    .defineInRange("standingJournalMaxEntries", StandingOutbox.DEFAULT_MAX_RETAINED, 256, 1_048_576);
            coreAuthorityUndeclaredKinds = builder
                    .comment("How much to trust a companion that claims core incidents without saying which",
                            "kinds it detects. TRUST_LEGACY honours every kind it claims; ASSAULT_KILL_ONLY",
                            "honours only villager assault and killing, the two kinds that existed before",
                            "declaration was possible; IGNORE honours none. A companion that declares its",
                            "kinds is unaffected by this setting.")
                    .defineEnum("coreAuthorityUndeclaredKinds",
                            ReputationPolicy.DEFAULT_UNDECLARED_AUTHORITY_MODE);
            mirrorQuestsFallbackState = builder
                    .comment("After each canonical commit, mirror score/tier/title into Quests' own fallback",
                            "store so removing this mod leaves Quests with sensible standing.")
                    .define("mirrorQuestsFallbackState", true);
            migrateLegacyQuestsData = builder
                    .comment("Import a pre-Reputation world's shared Quests village scores into per-player",
                            "baselines exactly once per player (spec 32.2).")
                    .define("migrateLegacyQuestsData", true);
            builder.pop();
        }
    }

    // ------------------------------------------------------------------
    // Client (presentation only — server logic never reads these)
    // ------------------------------------------------------------------

    public static final class Client {

        public final ForgeConfigSpec.BooleanValue showReputationButton;
        public final ForgeConfigSpec.EnumValue<ButtonCorner> reputationButtonCorner;
        public final ForgeConfigSpec.BooleanValue showChangeActionBar;
        public final ForgeConfigSpec.BooleanValue showTierToasts;
        public final ForgeConfigSpec.BooleanValue showNegativeTierMessages;
        public final ForgeConfigSpec.BooleanValue mergeChangeNotifications;
        public final ForgeConfigSpec.BooleanValue showExactScore;
        public final ForgeConfigSpec.BooleanValue showIncidentDeltas;
        public final ForgeConfigSpec.BooleanValue showVillagerOpinion;
        public final ForgeConfigSpec.BooleanValue showRecognition;
        public final ForgeConfigSpec.BooleanValue showKnownFor;
        public final ForgeConfigSpec.BooleanValue showObserverProfile;
        public final ForgeConfigSpec.BooleanValue showExactProfileValues;

        Client(ForgeConfigSpec.Builder builder) {
            builder.comment("MCA: Reputation — client presentation.",
                    "Hiding a number changes only what you see; the server's arithmetic is unaffected.")
                    .push("display");
            showReputationButton = builder
                    .comment("Add a Standing button to MCA's villager interaction screen.")
                    .define("showReputationButton", true);
            reputationButtonCorner = builder
                    .comment("Which corner of MCA's interaction screen holds the Standing button. BOTTOM_LEFT (the",
                            "default) keeps it clear of MCA's villager information in the top-left corner.")
                    .defineEnum("reputationButtonCorner", ButtonCorner.BOTTOM_LEFT);
            showChangeActionBar = builder
                    .comment("Show routine standing changes as a single merged action-bar line.")
                    .define("showChangeActionBar", true);
            showTierToasts = builder
                    .comment("Show a toast the first time you reach a new best tier with a village.")
                    .define("showTierToasts", true);
            showNegativeTierMessages = builder
                    .comment("Show a subdued message when your standing falls to a lower tier.")
                    .define("showNegativeTierMessages", true);
            mergeChangeNotifications = builder
                    .comment("Combine several changes that land at once into one message.")
                    .define("mergeChangeNotifications", true);
            showExactScore = builder
                    .comment("Show the numeric score. When false, standing is described by tier name and",
                            "qualitative progress only.")
                    .define("showExactScore", true);
            showIncidentDeltas = builder
                    .comment("Show each deed's numeric contribution in the standing screen.")
                    .define("showIncidentDeltas", true);
            showVillagerOpinion = builder
                    .comment("When the screen was opened from a villager, show what that villager",
                            "personally makes of you beneath the village's own view.")
                    .define("showVillagerOpinion", true);
            builder.pop();

            builder.comment("What the standing screen says about your public profile. Presentation only:",
                            "the server records and interprets the same evidence whatever is hidden here.")
                    .push("profiles");
            showRecognition = builder
                    .comment("Show how widely known you are in the selected village.")
                    .define("showRecognition", true);
            showKnownFor = builder
                    .comment("Show the traits the village would describe you by.")
                    .define("showKnownFor", true);
            showObserverProfile = builder
                    .comment("When the screen was opened from a villager, show what that villager",
                            "personally knows you for beneath the village's own view.")
                    .define("showObserverProfile", true);
            showExactProfileValues = builder
                    .comment("Show the numbers behind recognition and each trait. Off by default, and",
                            "separate from showExactScore: the scalar score and the profile values are",
                            "different quantities and a player may reasonably want one without the other.")
                    .define("showExactProfileValues", false);
            builder.pop();
        }
    }

    // ------------------------------------------------------------------
    // Test overrides
    // ------------------------------------------------------------------

    /**
     * Headless test seam. Unit tests cannot load a Forge config file, so off-game every accessor
     * reports its shipped default — which would leave one whole side of every config-guarded branch
     * (decay off, titles off, the mod disabled) untestable. A test sets the field it needs and calls
     * {@link #reset()} in teardown. Production code never touches this; the fields stay {@code null}
     * outside tests and cost one null check.
     */
    public static final class TestOverrides {

        public static volatile Boolean enabled;
        public static volatile Boolean scoreDecay;
        public static volatile Boolean tierTitles;
        public static volatile Boolean villagerOpinion;
        public static volatile Boolean migrateLegacyQuestsData;
        public static volatile Boolean questsIntegration;
        public static volatile Boolean conversationsIntegration;
        public static volatile Boolean crimeIntegration;
        public static volatile Boolean corpsesIntegration;
        public static volatile Boolean kingdomsIntegration;
        public static volatile Boolean townsteadIntegration;
        public static volatile Boolean profiles;
        public static volatile Boolean repeatCredit;
        public static volatile Boolean facetOpinion;
        public static volatile Integer maxFacetOpinionAdjustment;

        private TestOverrides() {
        }

        /** Clears every override; call from test teardown so no override leaks across tests. */
        public static void reset() {
            enabled = null;
            scoreDecay = null;
            tierTitles = null;
            villagerOpinion = null;
            migrateLegacyQuestsData = null;
            questsIntegration = null;
            conversationsIntegration = null;
            crimeIntegration = null;
            corpsesIntegration = null;
            kingdomsIntegration = null;
            townsteadIntegration = null;
            profiles = null;
            repeatCredit = null;
            facetOpinion = null;
            maxFacetOpinionAdjustment = null;
        }
    }

    // ------------------------------------------------------------------
    // Safe accessors — every caller uses these, never the raw ConfigValues
    // ------------------------------------------------------------------

    public static boolean enabled() {
        if (TestOverrides.enabled != null) {
            return TestOverrides.enabled;
        }
        return read(COMMON.enableReputation::get, true);
    }

    // One immutable read of every policy-relevant COMMON option, built from the accessors below so
    // it inherits their unloaded-spec guarantee.
    public static ReputationPolicy snapshot() {
        return ReputationPolicy.fromConfig();
    }

    public static boolean debugLogging() {
        return read(COMMON.debugLogging::get, false);
    }

    /** Lower score clamp. Guaranteed strictly below {@link #maximumScore()} (§23.1). */
    public static int minimumScore() {
        int min = read(COMMON.minimumScore::get, ReputationBounds.DEFAULT_MIN_SCORE);
        int max = read(COMMON.maximumScore::get, ReputationBounds.DEFAULT_MAX_SCORE);
        return Math.min(min, max);
    }

    /** Upper score clamp. Guaranteed strictly above {@link #minimumScore()} (§23.1). */
    public static int maximumScore() {
        int min = read(COMMON.minimumScore::get, ReputationBounds.DEFAULT_MIN_SCORE);
        int max = read(COMMON.maximumScore::get, ReputationBounds.DEFAULT_MAX_SCORE);
        return min == max ? max + 1 : Math.max(min, max);
    }

    public static int villageSearchRadius() {
        return Math.max(16, Math.min(512, read(COMMON.defaultVillageSearchRadius::get, 128)));
    }

    public static boolean coreAssaultEnabled() {
        return read(COMMON.enableCoreAssaultIncidents::get, true);
    }

    public static boolean coreKillingEnabled() {
        return read(COMMON.enableCoreKillingIncidents::get, true);
    }

    public static boolean coreRescueEnabled() {
        return read(COMMON.enableCoreRescueIncidents::get, true);
    }

    public static boolean coreCureEnabled() {
        return read(COMMON.enableCoreCureIncidents::get, true);
    }

    public static boolean coreRaidEnabled() {
        return read(COMMON.enableCoreRaidIncidents::get, true);
    }

    /** Off by default; a duel is not the village's business unless an operator says it is. */
    public static boolean corePvpEnabled() {
        return read(COMMON.enableCorePvpIncidents::get, false);
    }

    public static int rescueThreatWindowTicks() {
        return Math.max(1, Math.min(1200, read(COMMON.rescueThreatWindowTicks::get, 100)));
    }

    /** Bucket length for rescue dedupe. {@code 0} means every rescue is its own deed. */
    public static int rescueCoalesceTicks() {
        return Math.max(0, Math.min(72000, read(COMMON.rescueCoalesceTicks::get, 6000)));
    }

    public static double minimumIncidentDamage() {
        double value = read(COMMON.minimumIncidentDamage::get, 1.0D);
        return Double.isFinite(value) ? Math.max(0.0D, value) : 1.0D;
    }

    public static int witnessRadius() {
        return Math.max(1, Math.min(128, read(COMMON.witnessRadius::get, 24)));
    }

    public static int maxWitnesses() {
        return Math.max(1, Math.min(ReputationBounds.MAX_WITNESSES,
                read(COMMON.maxWitnesses::get, ReputationBounds.MAX_WITNESSES)));
    }

    public static boolean requireWitnessLineOfSight() {
        return read(COMMON.requireWitnessLineOfSight::get, true);
    }

    public static boolean attributeTamedDamage() {
        return read(COMMON.attributeTamedDamage::get, true);
    }

    public static int selfDefenseWindowTicks() {
        return Math.max(0, read(COMMON.selfDefenseWindowTicks::get, 100));
    }

    public static double selfDefenseMultiplier() {
        double value = read(COMMON.selfDefenseMultiplier::get, 0.25D);
        return Double.isFinite(value) ? Math.max(0.0D, Math.min(1.0D, value)) : 0.25D;
    }

    public static int assaultCoalesceTicks() {
        return Math.max(1, read(COMMON.assaultCoalesceTicks::get, 200));
    }

    public static int minRumorDelayTicks() {
        return Math.max(0, Math.min(minRumorRaw(), maxRumorRaw()));
    }

    /** Always ≥ {@link #minRumorDelayTicks()}, even if the TOML was hand-edited the wrong way round. */
    public static int maxRumorDelayTicks() {
        return Math.max(0, Math.max(minRumorRaw(), maxRumorRaw()));
    }

    private static int minRumorRaw() {
        return read(COMMON.minRumorDelayTicks::get, 6000);
    }

    private static int maxRumorRaw() {
        return read(COMMON.maxRumorDelayTicks::get, 48000);
    }

    /** Whether per-villager opinion is answered at all. Nothing is stored either way. */
    public static boolean villagerOpinionEnabled() {
        if (TestOverrides.villagerOpinion != null) {
            return TestOverrides.villagerOpinion;
        }
        return read(COMMON.enableVillagerOpinion::get, true);
    }

    /** Weight of hearsay, and of the baseline, in percent. */
    public static int opinionHearsayPercent() {
        return Math.max(0, Math.min(100, read(COMMON.opinionHearsayPercent::get, 50)));
    }

    /** Weight of a deed the villager was a subject of, in percent. Never below full weight. */
    public static int opinionInvolvedPercent() {
        return Math.max(100, Math.min(300, read(COMMON.opinionInvolvedPercent::get, 150)));
    }

    public static int maxIncidentsPerCommunity() {
        return Math.max(1, Math.min(ReputationBounds.MAX_INCIDENTS_PER_COMMUNITY,
                read(COMMON.maxIncidentsPerCommunity::get, ReputationBounds.MAX_INCIDENTS_PER_COMMUNITY)));
    }

    public static int maxIncidentsPerPlayer() {
        return Math.max(1, Math.min(ReputationBounds.MAX_INCIDENTS_PER_PLAYER,
                read(COMMON.maxIncidentsPerPlayer::get, ReputationBounds.MAX_INCIDENTS_PER_PLAYER)));
    }

    /** How long a delivery receipt stays answerable, in ticks. Zero switches the horizon off. */
    public static long receiptRetentionTicks() {
        return Math.max(0L, read(COMMON.receiptRetentionTicks::get,
                (int) ReputationPolicy.DEFAULT_RECEIPT_RETENTION_TICKS).longValue());
    }

    public static int reconcileOnlineIntervalTicks() {
        return Math.max(20, read(COMMON.reconcileOnlineIntervalTicks::get, 1200));
    }

    /** Whether the scoreboard objective is maintained at all. */
    public static boolean scoreboardObjectiveEnabled() {
        return read(COMMON.enableScoreboardObjective::get, false);
    }

    /** Objective name; never blank, since a blank one cannot be created. */
    public static String scoreboardObjectiveName() {
        String name = read(COMMON.scoreboardObjectiveName::get, "mcareputation");
        return name.isBlank() ? "mcareputation" : name;
    }

    /** Whether the tier name is appended to tab-list entries. */
    public static boolean tabListTierEnabled() {
        return read(COMMON.enableTabListTier::get, false);
    }

    public static int displayRefreshIntervalTicks() {
        return Math.max(20, Math.min(1200, read(COMMON.displayRefreshIntervalTicks::get, 100)));
    }

    public static boolean scoreDecayEnabled() {
        if (TestOverrides.scoreDecay != null) {
            return TestOverrides.scoreDecay;
        }
        return read(COMMON.enableScoreDecay::get, true);
    }

    public static boolean tierTitlesEnabled() {
        if (TestOverrides.tierTitles != null) {
            return TestOverrides.tierTitles;
        }
        return read(COMMON.enableTierTitles::get, true);
    }

    public static boolean strictJsonValidation() {
        return read(COMMON.strictJsonValidation::get, false);
    }

    public static boolean questsIntegrationEnabled() {
        if (TestOverrides.questsIntegration != null) {
            return TestOverrides.questsIntegration;
        }
        return read(COMMON.enableQuestsIntegration::get, true);
    }

    public static boolean conversationsIntegrationEnabled() {
        if (TestOverrides.conversationsIntegration != null) {
            return TestOverrides.conversationsIntegration;
        }
        return read(COMMON.enableConversationsIntegration::get, true);
    }

    public static boolean crimeIntegrationEnabled() {
        if (TestOverrides.crimeIntegration != null) {
            return TestOverrides.crimeIntegration;
        }
        return read(COMMON.enableCrimeIntegration::get, true);
    }

    public static boolean corpsesIntegrationEnabled() {
        if (TestOverrides.corpsesIntegration != null) {
            return TestOverrides.corpsesIntegration;
        }
        return read(COMMON.enableCorpsesIntegration::get, true);
    }

    /**
     * Whether MCA: Kingdoms' writes are accepted. Both the switch and its pre-rename alias default to on,
     * so a server that switched the old name off stays off after the rename; either one off refuses.
     */
    public static boolean kingdomsIntegrationEnabled() {
        if (TestOverrides.kingdomsIntegration != null) {
            return TestOverrides.kingdomsIntegration;
        }
        return read(COMMON.enableKingdomsIntegration::get, true)
                && read(COMMON.enableUltimaKingdomsIntegration::get, true);
    }

    /**
     * Whether writes attributed to Townstead ({@code townstead:*}) are accepted. Off refuses them as
     * {@code DISABLED} without queueing anything, so re-enabling replays nothing.
     */
    public static boolean townsteadIntegrationEnabled() {
        if (TestOverrides.townsteadIntegration != null) {
            return TestOverrides.townsteadIntegration;
        }
        return read(COMMON.enableTownsteadIntegration::get, true);
    }

    /** The standing journal's retention bound, in entries; see {@code StandingOutbox}. */
    public static int standingJournalMaxEntries() {
        return read(COMMON.standingJournalMaxEntries::get, StandingOutbox.DEFAULT_MAX_RETAINED);
    }

    /**
     * §20: whether profile evidence is created and profile questions are answered at all.
     *
     * <p>False retains every stored payload and freezes the profile clock; it is not a delete and not
     * a reason to restore unlimited positive standing.
     */
    public static boolean profilesEnabled() {
        if (TestOverrides.profiles != null) {
            return TestOverrides.profiles;
        }
        return read(COMMON.enableProfiles::get, ReputationPolicy.DEFAULT_PROFILES_ENABLED);
    }

    /** §20: whether repeated services are discounted. Off is a bypass, never a historical rewrite. */
    public static boolean repeatCreditEnabled() {
        if (TestOverrides.repeatCredit != null) {
            return TestOverrides.repeatCredit;
        }
        return read(COMMON.enableRepeatCredit::get, ReputationPolicy.DEFAULT_REPEAT_CREDIT_ENABLED);
    }

    /** §20: whether known facets contribute their one bounded term to a villager's opinion. */
    public static boolean facetOpinionEnabled() {
        if (TestOverrides.facetOpinion != null) {
            return TestOverrides.facetOpinion;
        }
        return read(COMMON.enableFacetOpinion::get, ReputationPolicy.DEFAULT_FACET_OPINION_ENABLED);
    }

    /** §20's operator ceiling on the combined facet adjustment, in opinion points. Clamped 0..100. */
    public static int maxFacetOpinionAdjustment() {
        int value = TestOverrides.maxFacetOpinionAdjustment != null
                ? TestOverrides.maxFacetOpinionAdjustment
                : read(COMMON.maxFacetOpinionAdjustment::get,
                        ReputationPolicy.DEFAULT_MAX_FACET_OPINION_ADJUSTMENT);
        return Math.max(0, Math.min(ReputationPolicy.MAX_FACET_OPINION_ADJUSTMENT_LIMIT, value));
    }

    public static ReputationPolicy.UndeclaredAuthorityMode coreAuthorityUndeclaredKinds() {
        return read(COMMON.coreAuthorityUndeclaredKinds::get,
                ReputationPolicy.DEFAULT_UNDECLARED_AUTHORITY_MODE);
    }

    public static boolean mirrorQuestsFallbackState() {
        return read(COMMON.mirrorQuestsFallbackState::get, true);
    }

    public static boolean migrateLegacyQuestsData() {
        if (TestOverrides.migrateLegacyQuestsData != null) {
            return TestOverrides.migrateLegacyQuestsData;
        }
        return read(COMMON.migrateLegacyQuestsData::get, true);
    }

    // --- client -------------------------------------------------------------

    public static boolean showReputationButton() {
        return read(CLIENT.showReputationButton::get, true);
    }

    public static ButtonCorner reputationButtonCorner() {
        return read(CLIENT.reputationButtonCorner::get, ButtonCorner.BOTTOM_LEFT);
    }

    /** A corner of a screen, for the Standing button on MCA's interaction screen (0.6.3). */
    public enum ButtonCorner {
        TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT;

        /** The button's top-left position for a {@code width} x {@code height} button {@code margin} from the edges. */
        public int[] place(int screenWidth, int screenHeight, int width, int height, int margin) {
            int x = this == TOP_LEFT || this == BOTTOM_LEFT ? margin : screenWidth - width - margin;
            int y = this == TOP_LEFT || this == TOP_RIGHT ? margin : screenHeight - height - margin;
            return new int[] {Math.max(0, x), Math.max(0, y)};
        }
    }

    public static boolean showChangeActionBar() {
        return read(CLIENT.showChangeActionBar::get, true);
    }

    public static boolean showTierToasts() {
        return read(CLIENT.showTierToasts::get, true);
    }

    public static boolean showNegativeTierMessages() {
        return read(CLIENT.showNegativeTierMessages::get, true);
    }

    public static boolean mergeChangeNotifications() {
        return read(CLIENT.mergeChangeNotifications::get, true);
    }

    public static boolean showExactScore() {
        return read(CLIENT.showExactScore::get, true);
    }

    public static boolean showIncidentDeltas() {
        return read(CLIENT.showIncidentDeltas::get, true);
    }

    public static boolean showVillagerOpinion() {
        return read(CLIENT.showVillagerOpinion::get, true);
    }

    /** Presentation: whether the screen says how widely known the player is (§20). */
    public static boolean showRecognition() {
        return read(CLIENT.showRecognition::get, true);
    }

    /** Presentation: whether the screen names the traits the village knows the player for (§20). */
    public static boolean showKnownFor() {
        return read(CLIENT.showKnownFor::get, true);
    }

    /** Presentation: whether one villager's own view of the player is drawn (§20). */
    public static boolean showObserverProfile() {
        return read(CLIENT.showObserverProfile::get, true);
    }

    /**
     * Presentation: whether recognition and facet magnitudes are shown as numbers (§20).
     *
     * <p>Off by default and deliberately independent of {@link #showExactScore()}: standing points
     * and profile points are different quantities on different scales.
     */
    public static boolean showExactProfileValues() {
        return read(CLIENT.showExactProfileValues::get, false);
    }
}
