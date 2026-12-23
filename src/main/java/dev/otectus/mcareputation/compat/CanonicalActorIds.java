package dev.otectus.mcareputation.compat;

import dev.otectus.mcareputation.McaReputation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Resolves a bridged or native entity to one canonical character UUID across MCA and
 * {@code MCA: Mob Compatibility} without compiling against Mob Compatibility (XM-014).
 *
 * <p>Resolution order:
 * <ol>
 *   <li>{@code MobCompatibilityAPI.characterUuid(Entity)} (optional reflection when loaded);</li>
 *   <li>{@code MobCompatibilityAPI.characterInfo(Entity)} → {@code CharacterInfo.character()};</li>
 *   <li>the persistent {@code mcamobcompat:proxy} UUID tag on a bridged host body;</li>
 *   <li>the entity's own {@link Entity#getUUID()} as fallback.</li>
 * </ol>
 *
 * <p>Every external class name stays a dotted string literal so {@code mcamobcompat} never enters
 * this mod's bytecode constant pool and remains strictly optional.
 */
public final class CanonicalActorIds {

    private static final UUID ZERO = new UUID(0L, 0L);
    private static final String API_CLASS = "dev.otectus.mcamobcompat.api.MobCompatibilityAPI";
    private static final String INFO_CLASS = "dev.otectus.mcamobcompat.api.CharacterInfo";

    private static volatile boolean initialized;
    private static volatile boolean apiBound;
    @Nullable
    private static Method characterUuidMethod;
    @Nullable
    private static Method characterInfoMethod;
    @Nullable
    private static Method infoCharacterMethod;

    private CanonicalActorIds() {
    }

    /**
     * Returns the canonical character UUID for {@code entity} when bridged through Mob Compatibility,
     * otherwise {@code entity.getUUID()} (or {@link #ZERO} for {@code null}).
     */
    public static UUID of(@Nullable Entity entity) {
        if (entity == null) {
            return ZERO;
        }
        UUID apiUuid = resolveViaMobCompatApi(entity).orElse(null);
        UUID persistentProxy = readPersistentProxyUuid(entity).orElse(null);
        return resolve(apiUuid, persistentProxy, entity.getUUID());
    }

    /**
     * Pure precedence rule: API canonical character UUID first, persistent proxy link second, raw
     * entity UUID last.
     */
    static UUID resolve(@Nullable UUID apiCharacterUuid, @Nullable UUID persistentProxyUuid,
                        @Nullable UUID rawEntityUuid) {
        if (apiCharacterUuid != null) {
            return apiCharacterUuid;
        }
        if (persistentProxyUuid != null) {
            return persistentProxyUuid;
        }
        return rawEntityUuid != null ? rawEntityUuid : ZERO;
    }

    /**
     * Canonical UUID followed by raw entity UUID (when distinct), so reads stay backward-compatible
     * with saves written before bridged entities were canonicalised.
     */
    public static Set<UUID> candidateUuids(@Nullable Entity entity) {
        if (entity == null) {
            return Set.of();
        }
        Set<UUID> out = new LinkedHashSet<>(2);
        UUID canonical = of(entity);
        if (!ZERO.equals(canonical)) {
            out.add(canonical);
        }
        UUID raw = entity.getUUID();
        if (raw != null) {
            out.add(raw);
        }
        return out;
    }

    private static Optional<UUID> readPersistentProxyUuid(Entity entity) {
        try {
            CompoundTag data = entity.getPersistentData();
            if (data != null && data.hasUUID(McaCompat.MOB_COMPAT_PROXY_KEY)) {
                return Optional.of(data.getUUID(McaCompat.MOB_COMPAT_PROXY_KEY));
            }
        } catch (Throwable ignored) {
        }
        return Optional.empty();
    }

    private static Optional<UUID> resolveViaMobCompatApi(Entity entity) {
        if (!isMobCompatLoaded()) {
            return Optional.empty();
        }
        ensureInit();
        if (!apiBound) {
            return Optional.empty();
        }
        if (characterUuidMethod != null) {
            try {
                Object result = characterUuidMethod.invoke(null, entity);
                if (result instanceof Optional<?> opt && opt.isPresent() && opt.get() instanceof UUID id) {
                    return Optional.of(id);
                }
            } catch (Throwable ignored) {
            }
        }
        if (characterInfoMethod != null && infoCharacterMethod != null) {
            try {
                Object optInfo = characterInfoMethod.invoke(null, entity);
                if (optInfo instanceof Optional<?> opt && opt.isPresent()) {
                    Object id = infoCharacterMethod.invoke(opt.get());
                    if (id instanceof UUID uuid) {
                        return Optional.of(uuid);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return Optional.empty();
    }

    private static boolean isMobCompatLoaded() {
        try {
            ModList mods = ModList.get();
            return mods != null && mods.isLoaded(McaReputation.MOB_COMPAT_MOD_ID);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void ensureInit() {
        if (initialized) {
            return;
        }
        synchronized (CanonicalActorIds.class) {
            if (initialized) {
                return;
            }
            try {
                ClassLoader loader = CanonicalActorIds.class.getClassLoader();
                Class<?> api = Class.forName(API_CLASS, false, loader);
                characterUuidMethod = optionalMethod(api, "characterUuid", Entity.class);
                characterInfoMethod = optionalMethod(api, "characterInfo", Entity.class);
                if (characterInfoMethod != null) {
                    Class<?> infoClass = Class.forName(INFO_CLASS, false, loader);
                    infoCharacterMethod = optionalMethod(infoClass, "character");
                }
                apiBound = characterUuidMethod != null
                        || (characterInfoMethod != null && infoCharacterMethod != null);
            } catch (Throwable ignored) {
                apiBound = false;
            }
            initialized = true;
        }
    }

    @Nullable
    private static Method optionalMethod(Class<?> owner, String name, Class<?>... params) {
        try {
            return owner.getMethod(name, params);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
