package dev.otectus.mcareputation.compat;

import net.minecraft.world.entity.Entity;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

/**
 * The client-side half of the MCA compatibility layer: recognising MCA's own screens (spec §28.1).
 *
 * <p>The class deliberately names no client type at all: the screen parameter is {@code Object}, and
 * the type check uses {@code Class.isInstance()}, so this class loads on either dist. It is nevertheless
 * called only from {@code ReputationClient} in the client package. The probe lives here rather than in
 * {@link McaReflect} because {@code McaReflect} is initialised on a dedicated server and must never ask
 * a server's classloader for a client class.
 *
 * <p>Resolved by name for the same reason as everything else in this package: MCA renamed its base
 * package from {@code net.mca} to {@code net.conczin.mca} in 7.7.1, so an {@code import} would bind
 * this class to one MCA generation. See {@link McaReflect} for the full account.
 *
 * <p><b>Why a type check and not a mixin.</b> {@code InteractScreen} keeps its villager in a private
 * field with no accessor, so reading it would need an accessor mixin — and an accessor cannot be made
 * optional, so a field rename in a future MCA would stop the game from starting. Instead the button is
 * added through Forge's {@code ScreenEvent.Init.Post} and the villager's identity comes from the
 * cached field probe below or the client's own record of what the player just interacted with, which
 * the server then validates anyway (§27.2). The worst case if MCA reshapes this screen is that the
 * button stops appearing.
 */
public final class McaScreenCompat {

    /** Null when no supported MCA is present; the button then simply never appears. */
    private static final Class<?> INTERACT_SCREEN = probe();

    /** Per-screen-class cached candidate fields (ordered with {@code villager} first). */
    private static final ClassValue<Field[]> CANDIDATE_FIELDS = new ClassValue<>() {
        @Override
        protected Field[] computeValue(Class<?> type) {
            return collectCandidateFields(type);
        }
    };

    /** Per-screen-class last-confirmed villager field, avoiding repeated full scans (MR-014). */
    private static final ClassValue<AtomicReference<Field>> RESOLVED_FIELD = new ClassValue<>() {
        @Override
        protected AtomicReference<Field> computeValue(Class<?> type) {
            return new AtomicReference<>();
        }
    };

    private McaScreenCompat() {
    }

    private static Class<?> probe() {
        for (String root : McaReflect.SUPPORTED_ROOTS) {
            try {
                return Class.forName(root + ".client.gui.InteractScreen", false,
                        McaScreenCompat.class.getClassLoader());
            } catch (Throwable t) {
                // Wrong root, or MCA absent. Try the next one; a miss is not an error here.
            }
        }
        return null;
    }

    /** True when this is MCA's villager interaction screen. The {@code Object} parameter is intentional: it keeps this class client-type-free. */
    public static boolean isVillagerInteractScreen(Object screen) {
        return INTERACT_SCREEN != null && INTERACT_SCREEN.isInstance(screen);
    }

    /**
     * Resolves the interacted villager's runtime entity id from an {@code InteractScreen} instance
     * when MCA exposes it in a declared field, falling back silently to empty otherwise.
     */
    public static OptionalInt villagerEntityId(Object screen) {
        if (!isVillagerInteractScreen(screen)) {
            return OptionalInt.empty();
        }
        return resolveVillagerEntityId(screen, McaCompat::isMcaVillager);
    }

    /**
     * Package-private seam for unit testing field caching and non-MCA entity rejection without
     * loading MCA's client screen class.
     */
    static OptionalInt resolveVillagerEntityId(Object screen, Predicate<Entity> villagerCheck) {
        if (screen == null || villagerCheck == null) {
            return OptionalInt.empty();
        }
        AtomicReference<Field> cachedRef = RESOLVED_FIELD.get(screen.getClass());
        Field cached = cachedRef.get();
        if (cached != null) {
            OptionalInt id = readEntityId(screen, cached, villagerCheck);
            if (id.isPresent()) {
                return id;
            }
        }
        for (Field field : CANDIDATE_FIELDS.get(screen.getClass())) {
            if (field == cached) {
                continue;
            }
            OptionalInt id = readEntityId(screen, field, villagerCheck);
            if (id.isPresent()) {
                cachedRef.set(field);
                return id;
            }
        }
        return OptionalInt.empty();
    }

    static Field cachedFieldForTest(Class<?> screenClass) {
        return RESOLVED_FIELD.get(screenClass).get();
    }

    private static Field[] collectCandidateFields(Class<?> screenClass) {
        List<Field> namedVillager = new ArrayList<>();
        List<Field> others = new ArrayList<>();
        for (Class<?> type = screenClass; type != null && type != Object.class; type = type.getSuperclass()) {
            try {
                for (Field field : type.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    Class<?> fieldType = field.getType();
                    if (fieldType.isPrimitive() || fieldType == String.class
                            || Number.class.isAssignableFrom(fieldType)
                            || Boolean.class == fieldType) {
                        continue;
                    }
                    try {
                        field.setAccessible(true);
                    } catch (Throwable ignored) {
                        continue;
                    }
                    if ("villager".equals(field.getName())) {
                        namedVillager.add(field);
                    } else {
                        others.add(field);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        namedVillager.addAll(others);
        return namedVillager.toArray(new Field[0]);
    }

    private static OptionalInt readEntityId(Object screen, Field field, Predicate<Entity> villagerCheck) {
        try {
            return extractEntityId(field.get(screen), villagerCheck);
        } catch (Throwable ignored) {
            return OptionalInt.empty();
        }
    }

    private static OptionalInt extractEntityId(Object value, Predicate<Entity> villagerCheck) {
        if (value == null) {
            return OptionalInt.empty();
        }
        if (value instanceof Entity entity) {
            return villagerCheck.test(entity) ? OptionalInt.of(entity.getId()) : OptionalInt.empty();
        }
        try {
            Method asEntity = value.getClass().getMethod("asEntity");
            Object resolved = asEntity.invoke(value);
            if (resolved instanceof Entity entity && villagerCheck.test(entity)) {
                return OptionalInt.of(entity.getId());
            }
        } catch (Throwable ignored) {
        }
        return OptionalInt.empty();
    }
}
