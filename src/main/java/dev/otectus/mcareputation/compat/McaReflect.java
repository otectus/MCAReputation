package dev.otectus.mcareputation.compat;

import dev.otectus.mcareputation.McaReputation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Resolves Minecraft Comes Alive by name at runtime, because MCA moves its base package.
 *
 * <p><b>Why reflection and not imports.</b> MCA publishes no stable API and has already renamed its
 * base package once: {@code net.mca} became {@code net.conczin.mca} in {@code 7.7.1-alpha.2}, while
 * the mod id stayed {@code mca}. A compile-time import binds this jar to exactly one MCA generation,
 * and version 0.2.0 died with {@code NoClassDefFoundError} on the first damage event when the root
 * moved underneath it. Late binding by name turns a package move into one disabled feature instead of
 * a dead server tick loop, and it is what lets {@link #selfTest()} report against the MCA that is
 * actually installed rather than the one this jar was compiled against.
 *
 * <p><b>Class names appear as string literals only.</b> Never a class literal, never a method
 * reference to an MCA type. Either would put a {@code CONSTANT_Class} in this class's constant pool
 * and reintroduce exactly the linkage failure this exists to prevent. The jar content check in
 * {@code build.gradle} and {@code OptionalClassloadTest} both enforce that.
 *
 * <p><b>Vanilla methods are never reflected.</b> A reflected vanilla member would have to be named as
 * a string, which no mapping change tracks. {@code VillagerEntityMCA} extends
 * {@code net.minecraft.world.entity.npc.Villager}, so callers invoke {@code getDisplayName()} and
 * {@code isAlive()} on a statically-typed {@link Entity} receiver instead and let the compiler bind
 * them. Only MCA's own members are named here as strings.
 *
 * <p>Resolution happens once, in a static initialiser that <b>cannot throw</b>: on any failure the
 * fields are left null, {@link #isAvailable()} reports false, and every accessor returns its safe
 * default. {@link #selfTest()} runs at common setup so an incompatibility is one ERROR line at
 * startup rather than a surprise mid-tick.
 *
 * <p>The audited surface has <b>two tiers</b>. A member resolved through {@link #method} is required:
 * a miss there switches the whole integration off, because a deed recorded without it would be
 * wrong. A member resolved through {@code optionalMethod} only enriches an answer that already has a
 * mandatory neutral fallback; a miss there is listed in {@link #missingOptional()} and warned about
 * at startup, and nothing else changes. Both tiers are resolved at startup, so neither can surprise
 * a running server.
 */
public final class McaReflect {

    /**
     * Package roots to probe. The 1.21.1 MCA artifact ships unrelocated {@code net.conczin.mca}
     * classes. The old 1.20.1 roots are deliberately absent: a 1.20.1 MCA jar cannot satisfy this
     * mod's dependency anyway. Add another root only once a released artifact has been tested and its
     * complete member set passes.
     */
    public static final List<String> SUPPORTED_ROOTS = List.of("net.conczin.mca");

    /**
     * One audited MCA member: the class suffix under the detected root, the member name, whether MCA
     * declares it static, and its erased parameter types. {@link #AUDITED_MEMBERS} is the single
     * source of truth - the static initialiser below resolves from it, and {@code McaBinaryAbiTest}
     * audits the same entries against the MCA jar Gradle resolved.
     */
    record Member(String ownerSuffix, String name, boolean isStatic, Class<?>... params) {

        /** {@code root.owner#name}, for the missing-member report. */
        String describe(String root) {
            return root + "." + ownerSuffix + "#" + name;
        }
    }

    static final Member GET_AGE_STATE_M =
            new Member("entity.VillagerLike", "getAgeState", false);
    static final Member GET_VILLAGER_BRAIN_M =
            new Member("entity.VillagerEntityMCA", "getVillagerBrain", false);
    static final Member GET_PERSONALITY_M =
            new Member("entity.ai.brain.VillagerBrain", "getPersonality", false);
    static final Member GET_RESIDENCY_M =
            new Member("entity.VillagerEntityMCA", "getResidency", false);
    static final Member GET_HOME_VILLAGE_M =
            new Member("entity.ai.Residency", "getHomeVillage", false);
    static final Member RESIDENCY_GET_HOME_M =
            new Member("entity.ai.Residency", "getHome", false);
    static final Member VILLAGE_GET_ID_M =
            new Member("server.world.data.Village", "getId", false);
    static final Member VILLAGE_GET_NAME_M =
            new Member("server.world.data.Village", "getName", false);
    static final Member VILLAGE_GET_CENTER_M =
            new Member("server.world.data.Village", "getCenter", false);
    static final Member VILLAGE_IS_WITHIN_BORDER_M =
            new Member("server.world.data.Village", "isWithinBorder", false, BlockPos.class, int.class);
    // Overloaded: getResidents(int) yields names, getResidents(ServerLevel) yields entities.
    static final Member VILLAGE_GET_RESIDENTS_M =
            new Member("server.world.data.Village", "getResidents", false, ServerLevel.class);
    static final Member VILLAGE_GET_RESIDENT_UUIDS_M =
            new Member("server.world.data.Village", "getResidentsUUIDs", false);
    static final Member VILLAGE_GET_RESIDENT_NAMES_M =
            new Member("server.world.data.Village", "getResidentNames", false);
    static final Member MANAGER_GET_M =
            new Member("server.world.data.VillageManager", "get", true, ServerLevel.class);
    static final Member MANAGER_GET_OR_EMPTY_M =
            new Member("server.world.data.VillageManager", "getOrEmpty", false, int.class);
    static final Member MANAGER_FIND_NEAREST_M =
            new Member("server.world.data.VillageManager", "findNearestVillage", false, BlockPos.class, int.class);
    static final Member MANAGER_ITERATOR_M =
            new Member("server.world.data.VillageManager", "iterator", false);
    static final Member FAMILY_TREE_GET_M =
            new Member("server.world.data.FamilyTree", "get", true, ServerLevel.class);
    static final Member FAMILY_TREE_GET_OR_EMPTY_M =
            new Member("server.world.data.FamilyTree", "getOrEmpty", false, UUID.class);
    static final Member NODE_GET_NAME_M =
            new Member("server.world.data.FamilyTreeNode", "getName", false);

    /**
     * Audited-but-optional members. A miss degrades only the enrichment they back (role traits on
     * {@code getProfessionId}, MCA 7.8.4+ merge survivor resolution and unreadable-save checks on
     * {@code VillageManager}) and never takes deed recording down.
     */
    static final Member GET_PROFESSION_ID_M =
            new Member("entity.VillagerEntityMCA", "getProfessionId", false);
    static final Member MANAGER_RESOLVE_RESIDENT_VILLAGE_M =
            new Member("server.world.data.VillageManager", "resolveResidentVillage", false, int.class, UUID.class);
    static final Member MANAGER_HAS_UNREADABLE_SAVED_DATA_M =
            new Member("server.world.data.VillageManager", "hasUnreadableSavedData", false);

    /** The audited reflection surface, in spec order. */
    static final List<Member> AUDITED_MEMBERS = List.of(
            GET_AGE_STATE_M,
            GET_VILLAGER_BRAIN_M,
            GET_PERSONALITY_M,
            GET_RESIDENCY_M,
            GET_HOME_VILLAGE_M,
            RESIDENCY_GET_HOME_M,
            VILLAGE_GET_ID_M,
            VILLAGE_GET_NAME_M,
            VILLAGE_GET_CENTER_M,
            VILLAGE_IS_WITHIN_BORDER_M,
            VILLAGE_GET_RESIDENTS_M,
            VILLAGE_GET_RESIDENT_UUIDS_M,
            VILLAGE_GET_RESIDENT_NAMES_M,
            MANAGER_GET_M,
            MANAGER_GET_OR_EMPTY_M,
            MANAGER_FIND_NEAREST_M,
            MANAGER_ITERATOR_M,
            FAMILY_TREE_GET_M,
            FAMILY_TREE_GET_OR_EMPTY_M,
            NODE_GET_NAME_M);

    /**
     * The audited-but-optional surface. {@code McaBinaryAbiTest} checks these against the pinned
     * 7.8.5 jar as well: "optional" describes what this mod does when a member is gone, not whether
     * the pin was ever audited.
     */
    static final List<Member> AUDITED_OPTIONAL_MEMBERS = List.of(
            GET_PROFESSION_ID_M,
            MANAGER_RESOLVE_RESIDENT_VILLAGE_M,
            MANAGER_HAS_UNREADABLE_SAVED_DATA_M);

    /** Persisted home village reference read from MCA's tracked residency parameters (MR-002). */
    public record HomeVillageRef(int villageId, String dimension) {
    }

    private static final String ROOT;
    private static final List<String> MISSING;
    private static final List<String> MISSING_OPTIONAL;
    private static final boolean AVAILABLE;

    /** Hot path: consulted once per damage event and once per death. */
    private static final Class<?> VILLAGER;
    private static final Class<?> VILLAGER_LIKE;

    private static final MethodHandle GET_AGE_STATE;
    private static final MethodHandle GET_VILLAGER_BRAIN;
    private static final MethodHandle GET_PERSONALITY;
    private static final MethodHandle GET_PROFESSION_ID;
    private static final MethodHandle GET_RESIDENCY;
    private static final MethodHandle GET_HOME_VILLAGE;
    private static final MethodHandle RESIDENCY_GET_HOME;
    private static final MethodHandle VILLAGE_GET_ID;
    private static final MethodHandle VILLAGE_GET_NAME;
    private static final MethodHandle VILLAGE_GET_CENTER;
    private static final MethodHandle VILLAGE_IS_WITHIN_BORDER;
    private static final MethodHandle VILLAGE_GET_RESIDENTS;
    private static final MethodHandle VILLAGE_GET_RESIDENT_UUIDS;
    private static final MethodHandle VILLAGE_GET_RESIDENT_NAMES;
    private static final MethodHandle VILLAGE_ABSORBED_IDS;
    private static final MethodHandle MANAGER_GET;
    private static final MethodHandle MANAGER_GET_OR_EMPTY;
    private static final MethodHandle MANAGER_FIND_NEAREST;
    private static final MethodHandle MANAGER_ITERATOR;
    private static final MethodHandle MANAGER_RESOLVE_RESIDENT_VILLAGE;
    private static final MethodHandle MANAGER_HAS_UNREADABLE_SAVED_DATA;
    private static final MethodHandle FAMILY_TREE_GET;
    private static final MethodHandle FAMILY_TREE_GET_OR_EMPTY;
    private static final MethodHandle NODE_GET_NAME;
    private static final MethodHandle GET_TRACKED_VALUE;
    private static final Object RESIDENCY_VILLAGE_PARAM;
    private static final Object RESIDENCY_VILLAGE_DIM_PARAM;

    static {
        String root = null;
        Map<String, Class<?>> types = Map.of();
        MethodHandle getAgeState = null;
        MethodHandle getVillagerBrain = null;
        MethodHandle getPersonality = null;
        MethodHandle getProfessionId = null;
        MethodHandle getResidency = null;
        MethodHandle getHomeVillage = null;
        MethodHandle residencyGetHome = null;
        MethodHandle villageGetId = null;
        MethodHandle villageGetName = null;
        MethodHandle villageGetCenter = null;
        MethodHandle villageIsWithinBorder = null;
        MethodHandle villageGetResidents = null;
        MethodHandle villageGetResidentUuids = null;
        MethodHandle villageGetResidentNames = null;
        MethodHandle villageAbsorbedIds = null;
        MethodHandle managerGet = null;
        MethodHandle managerGetOrEmpty = null;
        MethodHandle managerFindNearest = null;
        MethodHandle managerIterator = null;
        MethodHandle managerResolveResidentVillage = null;
        MethodHandle managerHasUnreadableSavedData = null;
        MethodHandle familyTreeGet = null;
        MethodHandle familyTreeGetOrEmpty = null;
        MethodHandle nodeGetName = null;
        MethodHandle getTrackedValue = null;
        Object residencyVillageParam = null;
        Object residencyVillageDimParam = null;
        List<String> missing = new ArrayList<>();
        List<String> missingOptional = new ArrayList<>();

        try {
            root = detectRoot();
            if (root != null) {
                types = types(missing, root);

                getAgeState = method(missing, types, root, GET_AGE_STATE_M);
                getVillagerBrain = method(missing, types, root, GET_VILLAGER_BRAIN_M);
                getPersonality = method(missing, types, root, GET_PERSONALITY_M);
                // Optional tier: see the AUDITED-BUT-OPTIONAL note on optionalMethod. A removed
                // profession getter costs role sensitivity, and must not cost deed recording.
                getProfessionId = optionalMethod(missingOptional, types, root, GET_PROFESSION_ID_M);
                getResidency = method(missing, types, root, GET_RESIDENCY_M);
                getHomeVillage = method(missing, types, root, GET_HOME_VILLAGE_M);
                residencyGetHome = method(missing, types, root, RESIDENCY_GET_HOME_M);

                villageGetId = method(missing, types, root, VILLAGE_GET_ID_M);
                villageGetName = method(missing, types, root, VILLAGE_GET_NAME_M);
                villageGetCenter = method(missing, types, root, VILLAGE_GET_CENTER_M);
                villageIsWithinBorder = method(missing, types, root, VILLAGE_IS_WITHIN_BORDER_M);
                villageGetResidents = method(missing, types, root, VILLAGE_GET_RESIDENTS_M);
                villageGetResidentUuids = method(missing, types, root, VILLAGE_GET_RESIDENT_UUIDS_M);
                villageGetResidentNames = method(missing, types, root, VILLAGE_GET_RESIDENT_NAMES_M);
                villageAbsorbedIds = softDeclaredMethod(types.get("server.world.data.Village"),
                        "absorbedVillageIds");

                managerGet = method(missing, types, root, MANAGER_GET_M);
                managerGetOrEmpty = method(missing, types, root, MANAGER_GET_OR_EMPTY_M);
                managerFindNearest = method(missing, types, root, MANAGER_FIND_NEAREST_M);
                managerIterator = method(missing, types, root, MANAGER_ITERATOR_M);
                managerResolveResidentVillage = optionalMethod(missingOptional, types, root,
                        MANAGER_RESOLVE_RESIDENT_VILLAGE_M);
                managerHasUnreadableSavedData = optionalMethod(missingOptional, types, root,
                        MANAGER_HAS_UNREADABLE_SAVED_DATA_M);

                familyTreeGet = method(missing, types, root, FAMILY_TREE_GET_M);
                familyTreeGetOrEmpty = method(missing, types, root, FAMILY_TREE_GET_OR_EMPTY_M);
                nodeGetName = method(missing, types, root, NODE_GET_NAME_M);

                // Soft bindings for MCA 7.8.5 cross-dimension Residency tracked parameters (MR-002).
                Class<?> residencyType = types.get("entity.ai.Residency");
                residencyVillageParam = softStaticField(residencyType, "VILLAGE");
                residencyVillageDimParam = softStaticField(residencyType, "VILLAGE_DIMENSION");
                Class<?> cParamType = softClass(root + ".util.network.datasync.CParameter");
                if (cParamType != null && types.get("entity.VillagerEntityMCA") != null) {
                    getTrackedValue = softMethod(types.get("entity.VillagerEntityMCA"),
                            "getTrackedValue", cParamType);
                }
            }
        } catch (Throwable t) {
            // A static initialiser that throws would turn every later access into
            // ExceptionInInitializerError: the crash this class exists to prevent, in a new costume.
            missing.add("bridge initialisation threw " + t);
        }

        ROOT = root;
        VILLAGER = types.get("entity.VillagerEntityMCA");
        VILLAGER_LIKE = types.get("entity.VillagerLike");
        GET_AGE_STATE = getAgeState;
        GET_VILLAGER_BRAIN = getVillagerBrain;
        GET_PERSONALITY = getPersonality;
        GET_PROFESSION_ID = getProfessionId;
        GET_RESIDENCY = getResidency;
        GET_HOME_VILLAGE = getHomeVillage;
        RESIDENCY_GET_HOME = residencyGetHome;
        VILLAGE_GET_ID = villageGetId;
        VILLAGE_GET_NAME = villageGetName;
        VILLAGE_GET_CENTER = villageGetCenter;
        VILLAGE_IS_WITHIN_BORDER = villageIsWithinBorder;
        VILLAGE_GET_RESIDENTS = villageGetResidents;
        VILLAGE_GET_RESIDENT_UUIDS = villageGetResidentUuids;
        VILLAGE_GET_RESIDENT_NAMES = villageGetResidentNames;
        VILLAGE_ABSORBED_IDS = villageAbsorbedIds;
        MANAGER_GET = managerGet;
        MANAGER_GET_OR_EMPTY = managerGetOrEmpty;
        MANAGER_FIND_NEAREST = managerFindNearest;
        MANAGER_ITERATOR = managerIterator;
        MANAGER_RESOLVE_RESIDENT_VILLAGE = managerResolveResidentVillage;
        MANAGER_HAS_UNREADABLE_SAVED_DATA = managerHasUnreadableSavedData;
        FAMILY_TREE_GET = familyTreeGet;
        FAMILY_TREE_GET_OR_EMPTY = familyTreeGetOrEmpty;
        NODE_GET_NAME = nodeGetName;
        GET_TRACKED_VALUE = getTrackedValue;
        RESIDENCY_VILLAGE_PARAM = residencyVillageParam;
        RESIDENCY_VILLAGE_DIM_PARAM = residencyVillageDimParam;
        MISSING = List.copyOf(missing);
        MISSING_OPTIONAL = List.copyOf(missingOptional);
        AVAILABLE = root != null && missing.isEmpty();
    }

    private McaReflect() {
    }

    // ------------------------------------------------------------------
    // Resolution
    // ------------------------------------------------------------------

    /** The first root whose two sentinel classes both resolve, or null when MCA is absent/unknown. */
    private static String detectRoot() {
        for (String candidate : SUPPORTED_ROOTS) {
            if (resolves(candidate + ".entity.VillagerEntityMCA")
                    && resolves(candidate + ".server.world.data.VillageManager")) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * {@code initialize = false}: resolution is all that is wanted here, not {@code <clinit>}. The
     * JVM still loads supertypes while defining the class, so a class whose hierarchy is broken fails
     * here rather than later, which is the point. Catching {@link Throwable} rather than
     * {@link ClassNotFoundException} is therefore load-bearing, not padding.
     */
    private static boolean resolves(String name) {
        try {
            Class.forName(name, false, McaReflect.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Every distinct owner in {@link #AUDITED_MEMBERS}, resolved once. A missing owner records a miss. */
    private static Map<String, Class<?>> types(List<String> missing, String root) {
        Map<String, Class<?>> types = new LinkedHashMap<>();
        for (Member member : AUDITED_MEMBERS) {
            types.computeIfAbsent(member.ownerSuffix(), suffix -> {
                String name = root + "." + suffix;
                try {
                    return Class.forName(name, false, McaReflect.class.getClassLoader());
                } catch (Throwable t) {
                    missing.add("class " + name);
                    return null;
                }
            });
        }
        return types;
    }

    /**
     * {@code getMethod} rather than a hand-written {@code MethodType}, because several of these
     * signatures are generic and writing their erasures out by hand is a silent-breakage risk.
     */
    private static MethodHandle method(List<String> missing, Map<String, Class<?>> types, String root,
                                       Member member) {
        Class<?> owner = types.get(member.ownerSuffix());
        if (owner == null) {
            return null; // its class already recorded a miss; do not report the same failure twice
        }
        try {
            Method resolved = owner.getMethod(member.name(), member.params());
            return MethodHandles.lookup().unreflect(resolved);
        } catch (Throwable t) {
            missing.add(member.describe(root));
            return null;
        }
    }

    /**
     * The same resolution, recorded on the <b>audited-but-optional</b> surface.
     *
     * <p>Two tiers rather than one, because the cost of a missing member is not the same for every
     * member. Everything resolved through {@link #method} is load-bearing: without it no deed can be
     * recorded correctly, so a miss switches the whole integration off and says which member moved.
     * The members here only enrich an interpretation that has a mandatory neutral fallback (§13.2),
     * and taking deed recording down for one of them would be a self-inflicted outage — §13.2 is
     * explicit that role sensitivity must not hold up the core.
     *
     * <p>So a miss here is still audited: it is resolved at startup, listed in
     * {@link #missingOptional()}, and reported by {@link #selfTest()} as a degraded interpretation.
     * The accessor returns its safe default, and if the member is present but no longer links, the
     * {@link LinkageError} discipline in {@code McaCompat} latches the integration off on the first
     * call exactly as it does for any other member.
     */
    private static MethodHandle optionalMethod(List<String> missingOptional,
                                               Map<String, Class<?>> types, String root,
                                               Member member) {
        // types() only resolves the owners named by the required surface, so an optional member
        // whose owner is not among them resolves its own - and records that miss on the optional
        // list rather than the required one, which is the entire point of the second tier.
        Class<?> owner = types.get(member.ownerSuffix());
        if (owner == null) {
            try {
                owner = Class.forName(root + "." + member.ownerSuffix(), false,
                        McaReflect.class.getClassLoader());
            } catch (Throwable t) {
                missingOptional.add("class " + root + "." + member.ownerSuffix());
                return null;
            }
        }
        try {
            Method resolved = owner.getMethod(member.name(), member.params());
            return MethodHandles.lookup().unreflect(resolved);
        } catch (Throwable t) {
            missingOptional.add(member.describe(root));
            return null;
        }
    }

    private static Class<?> softClass(String name) {
        try {
            return Class.forName(name, false, McaReflect.class.getClassLoader());
        } catch (Throwable t) {
            return null;
        }
    }

    private static MethodHandle softMethod(Class<?> owner, String name, Class<?>... params) {
        if (owner == null) {
            return null;
        }
        try {
            return MethodHandles.lookup().unreflect(owner.getMethod(name, params));
        } catch (Throwable t) {
            return null;
        }
    }

    private static MethodHandle softDeclaredMethod(Class<?> owner, String name, Class<?>... params) {
        if (owner == null) {
            return null;
        }
        try {
            Method m = owner.getDeclaredMethod(name, params);
            m.setAccessible(true);
            return MethodHandles.lookup().unreflect(m);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object softStaticField(Class<?> owner, String name) {
        if (owner == null) {
            return null;
        }
        try {
            Field f = owner.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(null);
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Status
    // ------------------------------------------------------------------

    /** True when a supported MCA was found and every member this mod consumes resolved. */
    public static boolean isAvailable() {
        return AVAILABLE;
    }

    /**
     * True when the optional profile-interpretation members resolved too, i.e. when a villager's
     * profession can be read. False means neutral role interpretation, never a broken integration.
     */
    public static boolean areProfileTraitsAvailable() {
        return AVAILABLE && GET_PROFESSION_ID != null;
    }

    /** Audited-but-optional members that did not resolve, for logging and diagnostics. */
    public static List<String> missingOptional() {
        return MISSING_OPTIONAL;
    }

    /** The detected package root, for logging. Never null in a message. */
    public static String root() {
        return ROOT == null ? "none" : ROOT;
    }

    /** The MCA build actually installed, for logging. */
    public static String installedMca() {
        try {
            return ModList.get().getModContainerById(McaReputation.MCA_MOD_ID)
                    .map(container -> container.getModInfo().getModId() + " "
                            + container.getModInfo().getVersion())
                    .orElse("not installed");
        } catch (Throwable t) {
            return "unknown";
        }
    }

    /**
     * Forces resolution before any gameplay and reports the outcome in exactly one line.
     *
     * <p>This is what a compile-time binding cannot give: the check runs against the MCA that is
     * actually installed, not the one this jar happened to be built against.
     */
    public static void selfTest() {
        if (AVAILABLE) {
            McaReputation.LOGGER.info("[MCA: Reputation] MCA integration active: {} (package root {})",
                    installedMca(), root());
            if (!MISSING_OPTIONAL.isEmpty()) {
                // Not an error: every member below has a neutral fallback, and the core is unaffected.
                McaReputation.LOGGER.warn("[MCA: Reputation] Reduced villager interpretation: these "
                        + "optional MCA members did not resolve: {}. Profile interpretation falls back "
                        + "to neutral authored weights; deed recording and standing are unaffected.",
                        MISSING_OPTIONAL);
            }
            return;
        }
        if (ROOT == null) {
            McaReputation.LOGGER.error("[MCA: Reputation] No supported MCA package root found. "
                    + "Detected MCA: {}. This build supports {}. No new deeds will be recorded; "
                    + "standing already in the save is untouched and still readable with "
                    + "/mcareputation.", installedMca(), SUPPORTED_ROOTS);
            return;
        }
        McaReputation.LOGGER.error("[MCA: Reputation] MCA integration DISABLED: found package root {} "
                + "for {}, but these members did not resolve: {}. MCA has changed a signature this "
                + "mod depends on. No new deeds will be recorded; standing already in the save is "
                + "untouched and still readable with /mcareputation.", root(), installedMca(), MISSING);
    }

    // ------------------------------------------------------------------
    // Villager identity - the hot path
    // ------------------------------------------------------------------

    /** True for an MCA human villager. Zombie variants are a separate class and do not match. */
    public static boolean isVillager(Entity entity) {
        return VILLAGER != null && VILLAGER.isInstance(entity);
    }

    /** True for anything MCA treats as villager-like, human or zombie. */
    public static boolean isVillagerLike(Entity entity) {
        return VILLAGER_LIKE != null && VILLAGER_LIKE.isInstance(entity);
    }

    // ------------------------------------------------------------------
    // Villager reads
    // ------------------------------------------------------------------

    /**
     * The raw MCA age state name. {@code AgeState} is an enum on every MCA seen so far;
     * {@code toString()} is the fallback in case a future release makes it a registry class, the same
     * drift {@code Personality} already went through.
     */
    public static Optional<String> ageStateName(Entity villager) throws Throwable {
        if (!AVAILABLE || !isVillagerLike(villager)) {
            return Optional.empty();
        }
        Object state = GET_AGE_STATE.invoke(villager);
        if (state == null) {
            return Optional.empty();
        }
        return Optional.of(state instanceof Enum<?> constant ? constant.name() : state.toString());
    }

    /** The raw personality {@code toString()}: {@code "ODD"} on 7.6, {@code "mca:odd"} on 7.7. */
    public static Optional<String> personalityString(Entity villager) throws Throwable {
        if (!AVAILABLE || !isVillager(villager)) {
            return Optional.empty();
        }
        Object brain = GET_VILLAGER_BRAIN.invoke(villager);
        if (brain == null) {
            return Optional.empty();
        }
        Object personality = GET_PERSONALITY.invoke(brain);
        return personality == null ? Optional.empty() : Optional.of(personality.toString());
    }

    /**
     * The villager's profession as MCA itself reports it: {@code "minecraft:farmer"},
     * {@code "mca:guard"}.
     *
     * <p>MCA's own {@code getProfessionId()} rather than the vanilla villager data, for the reason
     * the class javadoc gives in reverse: MCA's method name survives obfuscation, while reaching
     * {@code getVillagerData().getProfession()} through reflection would need an intermediary name
     * this branch deliberately does not hardcode. Audited with {@code javap} against the artifact
     * {@code mca_jar_sha256} pins, where it is
     * {@code public net.minecraft.resources.ResourceLocation getProfessionId()} on
     * {@code net.conczin.mca.entity.VillagerEntityMCA}; {@code McaBinaryAbiTest} re-checks it there
     * on every {@code check}. Resolved on the optional tier, so an MCA that drops it costs role
     * interpretation and nothing else.
     */
    public static Optional<String> professionId(Entity villager) throws Throwable {
        if (!AVAILABLE || GET_PROFESSION_ID == null || !isVillager(villager)) {
            return Optional.empty();
        }
        Object profession = GET_PROFESSION_ID.invoke(villager);
        return profession == null ? Optional.empty() : Optional.of(profession.toString());
    }

    /** The id of the villager's home village. */
    public static OptionalInt homeVillageId(Entity villager) throws Throwable {
        if (!AVAILABLE || !isVillager(villager)) {
            return OptionalInt.empty();
        }
        Object residency = GET_RESIDENCY.invoke(villager);
        if (residency == null) {
            return OptionalInt.empty();
        }
        Optional<?> home = asOptional(GET_HOME_VILLAGE.invoke(residency));
        return home.isEmpty() ? OptionalInt.empty() : OptionalInt.of(villageId(home.get()));
    }

    /** The villager's home bed {@link GlobalPos} from {@code Residency#getHome()}, if any (MR-002). */
    public static Optional<GlobalPos> homeBedPos(Entity villager) throws Throwable {
        if (!AVAILABLE || RESIDENCY_GET_HOME == null || !isVillager(villager)) {
            return Optional.empty();
        }
        Object residency = GET_RESIDENCY.invoke(villager);
        if (residency == null) {
            return Optional.empty();
        }
        Optional<?> home = asOptional(RESIDENCY_GET_HOME.invoke(residency));
        if (home.isPresent() && home.get() instanceof GlobalPos globalPos) {
            return Optional.of(globalPos);
        }
        return Optional.empty();
    }

    /**
     * Reads MCA's tracked {@code HomeVillage} and {@code HomeVillageDimension} residency parameters
     * directly so cross-dimension travellers still report their home village (MR-002).
     */
    public static Optional<HomeVillageRef> homeVillageReference(Entity villager) throws Throwable {
        if (!AVAILABLE || GET_TRACKED_VALUE == null || RESIDENCY_VILLAGE_PARAM == null
                || !isVillager(villager)) {
            return Optional.empty();
        }
        Object rawId = GET_TRACKED_VALUE.invoke(villager, RESIDENCY_VILLAGE_PARAM);
        if (!(rawId instanceof Integer id) || id < 0) {
            return Optional.empty();
        }
        String dim = "";
        if (RESIDENCY_VILLAGE_DIM_PARAM != null) {
            Object rawDim = GET_TRACKED_VALUE.invoke(villager, RESIDENCY_VILLAGE_DIM_PARAM);
            if (rawDim instanceof String s) {
                dim = s.strip();
            }
        }
        return Optional.of(new HomeVillageRef(id, dim));
    }

    // ------------------------------------------------------------------
    // Family tree
    // ------------------------------------------------------------------

    /** A possibly-unloaded villager's recorded name. */
    public static Optional<String> familyTreeName(ServerLevel level, UUID villagerUuid) throws Throwable {
        if (!AVAILABLE || level == null || villagerUuid == null) {
            return Optional.empty();
        }
        Object tree = FAMILY_TREE_GET.invoke(level);
        if (tree == null) {
            return Optional.empty();
        }
        Optional<?> node = asOptional(FAMILY_TREE_GET_OR_EMPTY.invoke(tree, villagerUuid));
        if (node.isEmpty()) {
            return Optional.empty();
        }
        Object name = NODE_GET_NAME.invoke(node.get());
        return name == null ? Optional.empty() : Optional.of(name.toString());
    }

    // ------------------------------------------------------------------
    // Villages
    // ------------------------------------------------------------------

    /** The MCA village object for this id, or empty. The internal currency for the reads below. */
    private static Optional<?> village(ServerLevel level, int villageId) throws Throwable {
        if (!AVAILABLE || level == null) {
            return Optional.empty();
        }
        Object manager = MANAGER_GET.invoke(level);
        return manager == null ? Optional.empty()
                : asOptional(MANAGER_GET_OR_EMPTY.invoke(manager, villageId));
    }

    private static int villageId(Object village) throws Throwable {
        return (int) VILLAGE_GET_ID.invoke(village);
    }

    /** The nearest village id within {@code radius} of a position. */
    public static OptionalInt nearestVillageId(ServerLevel level, BlockPos pos, int radius) throws Throwable {
        if (!AVAILABLE || level == null || pos == null) {
            return OptionalInt.empty();
        }
        Object manager = MANAGER_GET.invoke(level);
        if (manager == null) {
            return OptionalInt.empty();
        }
        Optional<?> nearest = asOptional(MANAGER_FIND_NEAREST.invoke(manager, pos, radius));
        return nearest.isEmpty() ? OptionalInt.empty() : OptionalInt.of(villageId(nearest.get()));
    }

    public static boolean villageExists(ServerLevel level, int villageId) throws Throwable {
        return village(level, villageId).isPresent();
    }

    /** True when MCA 7.8.4+ detected unreadable/corrupt {@code VillageManager} saved data (MR-013). */
    public static boolean hasUnreadableSavedData(ServerLevel level) throws Throwable {
        if (!AVAILABLE || MANAGER_HAS_UNREADABLE_SAVED_DATA == null || level == null) {
            return false;
        }
        Object manager = MANAGER_GET.invoke(level);
        return manager != null && (boolean) MANAGER_HAS_UNREADABLE_SAVED_DATA.invoke(manager);
    }

    /**
     * Resolves {@code villageId} to the surviving village id in {@code level}, following MCA 7.8.4+
     * merge absorptions ({@code VillageManager#resolveResidentVillage} and
     * {@code Village#absorbedVillageIds}) when available (MR-003).
     */
    public static OptionalInt resolveSurvivingVillageId(ServerLevel level, int villageId,
                                                        UUID residentUuid) throws Throwable {
        if (!AVAILABLE || level == null || villageId < 0) {
            return OptionalInt.empty();
        }
        Object manager = MANAGER_GET.invoke(level);
        if (manager == null) {
            return OptionalInt.empty();
        }
        if (MANAGER_RESOLVE_RESIDENT_VILLAGE != null && residentUuid != null) {
            Optional<?> resolved = asOptional(
                    MANAGER_RESOLVE_RESIDENT_VILLAGE.invoke(manager, villageId, residentUuid));
            if (resolved.isPresent()) {
                return OptionalInt.of(villageId(resolved.get()));
            }
        }
        Optional<?> direct = asOptional(MANAGER_GET_OR_EMPTY.invoke(manager, villageId));
        if (direct.isPresent()) {
            return OptionalInt.of(villageId(direct.get()));
        }
        if (VILLAGE_ABSORBED_IDS != null && MANAGER_ITERATOR != null) {
            Object rawIter = MANAGER_ITERATOR.invoke(manager);
            if (rawIter instanceof Iterator<?> iter) {
                while (iter.hasNext()) {
                    Object candidate = iter.next();
                    if (candidate == null) {
                        continue;
                    }
                    Object absorbed = VILLAGE_ABSORBED_IDS.invoke(candidate);
                    if (absorbed instanceof Collection<?> ids && ids.contains(villageId)) {
                        return OptionalInt.of(villageId(candidate));
                    }
                }
            }
        }
        return OptionalInt.empty();
    }

    /** Finds a village in {@code level} whose resident UUID roster contains {@code villagerUuid}. */
    public static OptionalInt findVillageIdContainingResident(ServerLevel level, UUID villagerUuid)
            throws Throwable {
        if (!AVAILABLE || MANAGER_ITERATOR == null || level == null || villagerUuid == null) {
            return OptionalInt.empty();
        }
        Object manager = MANAGER_GET.invoke(level);
        if (manager == null) {
            return OptionalInt.empty();
        }
        Object rawIter = MANAGER_ITERATOR.invoke(manager);
        if (rawIter instanceof Iterator<?> iter) {
            while (iter.hasNext()) {
                Object candidate = iter.next();
                if (candidate == null) {
                    continue;
                }
                Object rawUuids = VILLAGE_GET_RESIDENT_UUIDS.invoke(candidate);
                if (rawUuids instanceof Stream<?> stream
                        && stream.anyMatch(villagerUuid::equals)) {
                    return OptionalInt.of(villageId(candidate));
                }
            }
        }
        return OptionalInt.empty();
    }

    public static Optional<String> villageName(ServerLevel level, int villageId) throws Throwable {
        Optional<?> village = village(level, villageId);
        if (village.isEmpty()) {
            return Optional.empty();
        }
        Object name = VILLAGE_GET_NAME.invoke(village.get());
        return name == null ? Optional.empty() : Optional.of(name.toString());
    }

    public static Optional<BlockPos> villageCenter(ServerLevel level, int villageId) throws Throwable {
        Optional<?> village = village(level, villageId);
        if (village.isEmpty()) {
            return Optional.empty();
        }
        Vec3i center = (Vec3i) VILLAGE_GET_CENTER.invoke(village.get());
        return center == null ? Optional.empty()
                : Optional.of(new BlockPos(center.getX(), center.getY(), center.getZ()));
    }

    public static boolean isWithinVillage(ServerLevel level, int villageId, BlockPos pos) throws Throwable {
        Optional<?> village = village(level, villageId);
        return village.isPresent() && pos != null
                && (boolean) VILLAGE_IS_WITHIN_BORDER.invoke(village.get(), pos, 0);
    }

    /** The full resident UUID set, independent of chunk loading. */
    public static Set<UUID> residentUuids(ServerLevel level, int villageId) throws Throwable {
        Optional<?> village = village(level, villageId);
        Set<UUID> uuids = new HashSet<>();
        if (village.isEmpty()) {
            return uuids;
        }
        Object raw = VILLAGE_GET_RESIDENT_UUIDS.invoke(village.get());
        if (raw instanceof Stream<?> stream) {
            stream.forEach(value -> {
                if (value instanceof UUID uuid) {
                    uuids.add(uuid);
                }
            });
        }
        return uuids;
    }

    /** Currently-loaded resident entities. */
    public static List<Entity> loadedResidents(ServerLevel level, int villageId) throws Throwable {
        Optional<?> village = village(level, villageId);
        List<Entity> residents = new ArrayList<>();
        if (village.isEmpty()) {
            return residents;
        }
        Object raw = VILLAGE_GET_RESIDENTS.invoke(village.get(), level);
        if (raw instanceof List<?> list) {
            for (Object value : list) {
                if (value instanceof Entity entity) {
                    residents.add(entity);
                }
            }
        }
        return residents;
    }

    /** UUID to name for the full residency set, including unloaded residents. */
    public static Map<UUID, String> residentNames(ServerLevel level, int villageId) throws Throwable {
        Optional<?> village = village(level, villageId);
        Map<UUID, String> names = new HashMap<>();
        if (village.isEmpty()) {
            return names;
        }
        Object raw = VILLAGE_GET_RESIDENT_NAMES.invoke(village.get());
        if (raw instanceof Map<?, ?> map) {
            map.forEach((key, value) -> {
                if (key instanceof UUID uuid && value != null) {
                    names.put(uuid, value.toString());
                }
            });
        }
        return names;
    }

    private static Optional<?> asOptional(Object value) {
        return value instanceof Optional<?> optional ? optional : Optional.empty();
    }
}
