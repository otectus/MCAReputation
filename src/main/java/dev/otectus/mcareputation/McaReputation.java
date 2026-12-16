package dev.otectus.mcareputation;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/**
 * MCA: Reputation — the suite's public memory and civic consequence layer.
 *
 * <p>Hearts remain MCA Reborn's visible individual-affection economy; MCA: Conversations owns private
 * interpersonal nuance; MCA: Quests owns structured work. This mod owns exactly one thing: a player's
 * <b>public standing with a community</b>, and the structured history of deeds that explains it.
 *
 * <p>This class holds only identity and logging so it can be referenced from the pure domain without
 * dragging in mod lifecycle. The Forge entry point is {@link McaReputationMod}.
 */
public final class McaReputation {

    public static final String MOD_ID = "mcareputation";

    /** The id MCA: Quests has used since its own reputation system shipped; several paths alias it. */
    public static final String QUESTS_MOD_ID = "mcaquests";

    /** MCA: Conversations' mod id, used only for optional-presence checks. */
    public static final String CONVERSATIONS_MOD_ID = "mcaconversations";

    /** MCA: Crime's mod id, the namespace its civic writes are attributed to. */
    public static final String CRIME_MOD_ID = "mcacrime";

    /** MCA: Kingdoms' mod id, the namespace its faction-sync effects are attributed to. */
    public static final String KINGDOMS_MOD_ID = "mcakingdoms";

    /** MCA: Corpses' mod id, the namespace its corpse/revival incidents are attributed to. */
    public static final String CORPSES_MOD_ID = "mcacorpses";

    /** MCA: Mob Compatibility's mod id, for character/proxy compatibility. */
    public static final String MOB_COMPAT_MOD_ID = "mcamobcompat";

    /** Runic Skills' mod id, an optional consumer of local standing and resolution helpers. */
    public static final String RUNIC_SKILLS_MOD_ID = "runicskills";

    /**
     * The id the same mod used as Ultima Kingdoms, before its 0.1.1 rename. Writes under it are gated by
     * the same switch for one release, so a pack still shipping the old jar keeps working.
     */
    public static final String LEGACY_KINGDOMS_MOD_ID = "ultima_kingdoms";

    /**
     * Townstead's mod id: the namespace its deeds are filed under ({@code townstead:deeds}) and the one
     * {@code enableTownsteadIntegration} gates. Third-party; nothing here compiles against it outside
     * {@code compat/townstead/v1}.
     */
    public static final String TOWNSTEAD_MOD_ID = "townstead";

    /** MCA Reborn's mod id. */
    public static final String MCA_MOD_ID = "mca";

    public static final Logger LOGGER = LogUtils.getLogger();

    private McaReputation() {
    }

    /** A {@link ResourceLocation} in this mod's namespace. */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    /** A {@link ResourceLocation} in MCA: Quests' namespace, for the compatibility aliases. */
    public static ResourceLocation questsId(String path) {
        return ResourceLocation.fromNamespaceAndPath(QUESTS_MOD_ID, path);
    }
}
