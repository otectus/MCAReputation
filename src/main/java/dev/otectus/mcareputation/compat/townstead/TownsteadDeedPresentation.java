package dev.otectus.mcareputation.compat.townstead;

import dev.otectus.mcareputation.incident.IncidentDefinition;
import dev.otectus.mcareputation.incident.IncidentRecord;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A narrowly scoped presentation rule for the three deeds Townstead 0.8.0 files (finding 6 of the
 * Townstead compatibility plan).
 *
 * <p>Townstead's display strings put the player in {@code %1$s} and the building in {@code %2$s}, but
 * this mod fills those slots with the deed's first and second <em>subjects</em> ({@link
 * dev.otectus.mcareputation.incident.IncidentDisplay}), and Townstead files its deeds with no subject at
 * all, so its ledger lines read " raised a  for the village". Its gossip names the building by its raw
 * type id. Neither convention changes here: other packs rely on the argument order, so instead the three
 * known deeds are rendered from the context Townstead already stores, in sentences that stay true when
 * a name is unavailable and that claim help rather than authorship (a deed is credited to whoever
 * reported the building, which is not proof of who built it).
 *
 * <h2>When the rule applies</h2>
 *
 * <p>Only while all of these hold, so it retires itself as soon as anything upstream changes:
 * <ul>
 *   <li>the deed's type is one of the three ids below;</li>
 *   <li>the loaded definition still carries Townstead 0.8.0's own template key, with no arguments of its
 *       own. A pack that overrides the definition with any other display, or Townstead shipping new
 *       text, takes precedence; with Townstead removed the ordinary unknown-deed line applies;</li>
 *   <li>the deed has no subjects. Once Townstead supplies them, its own text is correct again.</li>
 * </ul>
 *
 * <p>The building is stored as its canonical type id ({@code context.building}) and stays that way: the
 * label is a {@code buildingType.<id>} translation resolved on the reader's client, with a readable
 * fallback built from the id for a type a datapack has since removed or renamed. Nothing localised is
 * ever written into the record.
 */
public final class TownsteadDeedPresentation {

    static final ResourceLocation BUILDING_RAISED = ResourceLocation.fromNamespaceAndPath("townstead", "building_raised");
    static final ResourceLocation BUILDING_UPGRADED = ResourceLocation.fromNamespaceAndPath("townstead", "building_upgraded");
    static final ResourceLocation SPIRIT_TIER_REACHED = ResourceLocation.fromNamespaceAndPath("townstead", "spirit_tier_reached");

    /** The display templates Townstead 0.8.0 ships; the only ones this rule replaces. */
    static final Map<ResourceLocation, String> SHIPPED_DISPLAY = Map.of(
            BUILDING_RAISED, "townstead.incident.building_raised",
            BUILDING_UPGRADED, "townstead.incident.building_upgraded",
            SPIRIT_TIER_REACHED, "townstead.incident.spirit_tier_reached");

    /** The gossip phrases Townstead 0.8.0 ships; only these get a localised building argument. */
    static final Map<ResourceLocation, String> SHIPPED_GOSSIP = Map.of(
            BUILDING_RAISED, "townstead.gossip.building_raised",
            BUILDING_UPGRADED, "townstead.gossip.building_upgraded",
            SPIRIT_TIER_REACHED, "townstead.gossip.spirit_tier_reached");

    /** The context keys Townstead 0.8.0 writes. */
    static final String CONTEXT_BUILDING = "building";
    static final String CONTEXT_SPIRIT = "spirit";

    /**
     * What a building type or spirit id may look like before it is used to build a translation key: a
     * resource path, as MCA and Townstead name them ({@code bakery}, {@code compat/butchery/smokehouse_l2}).
     */
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z0-9_./-]{1,128}");

    /** A Townstead tier suffix, {@code _l2}; dropped from the fallback label. */
    private static final Pattern TIER_SUFFIX = Pattern.compile("_l\\d+$");

    private TownsteadDeedPresentation() {
    }

    /** Whether this deed type is one the rule knows. */
    public static boolean covers(ResourceLocation type) {
        return type != null && SHIPPED_DISPLAY.containsKey(type);
    }

    /** The replacement ledger line, or empty when the rule does not apply (see the class javadoc). */
    public static Optional<Component> display(IncidentDefinition definition, IncidentRecord record) {
        if (definition == null || record == null || !covers(record.type()) || !record.subjects().isEmpty()) {
            return Optional.empty();
        }
        if (!isShippedTemplate(definition.display(), SHIPPED_DISPLAY.get(record.type()))) {
            return Optional.empty();
        }
        Optional<String> building = identifier(record, CONTEXT_BUILDING);
        MutableComponent line;
        if (BUILDING_RAISED.equals(record.type())) {
            line = building.isPresent()
                    ? Component.translatable("mcareputation.compat.townstead.incident.building_raised",
                            buildingLabel(building.get()))
                    : Component.translatable("mcareputation.compat.townstead.incident.building_raised.unnamed");
        } else if (BUILDING_UPGRADED.equals(record.type())) {
            line = building.isPresent()
                    ? Component.translatable("mcareputation.compat.townstead.incident.building_upgraded",
                            buildingLabel(building.get()))
                    : Component.translatable("mcareputation.compat.townstead.incident.building_upgraded.unnamed");
        } else {
            Optional<String> spirit = identifier(record, CONTEXT_SPIRIT);
            line = spirit.isPresent()
                    ? Component.translatable("mcareputation.compat.townstead.incident.spirit_tier_reached",
                            spiritLabel(spirit.get()))
                    : Component.translatable("mcareputation.compat.townstead.incident.spirit_tier_reached.unnamed");
        }
        return Optional.of(line.setStyle(definition.display().getStyle()));
    }

    /**
     * A localised replacement for one gossip variable, or empty to keep the ordinary expansion. Only
     * {@code building} is replaced, and only under Townstead 0.8.0's own phrase.
     */
    public static Optional<Component> gossipArgument(IncidentDefinition definition, IncidentRecord record,
                                                     String variable) {
        if (definition == null || record == null || !covers(record.type())
                || !CONTEXT_BUILDING.equals(variable == null ? null : variable.toLowerCase(Locale.ROOT))) {
            return Optional.empty();
        }
        if (definition.gossip() == null
                || !definition.gossip().phrase().map(SHIPPED_GOSSIP.get(record.type())::equals).orElse(false)) {
            return Optional.empty();
        }
        return identifier(record, CONTEXT_BUILDING).map(TownsteadDeedPresentation::buildingLabel);
    }

    /** The building's own label, {@code buildingType.<id>}, falling back to a name made from the id. */
    static Component buildingLabel(String type) {
        return Component.translatableWithFallback("buildingType." + type, humanize(type));
    }

    /** Townstead's spirit name, {@code townstead.spirit.<id>}, with the same kind of fallback. */
    static Component spiritLabel(String spirit) {
        return Component.translatableWithFallback("townstead.spirit." + spirit, humanize(spirit));
    }

    /**
     * {@code compat/butchery/butcher_shop_l2} becomes "Butcher Shop": the last path segment, its tier
     * suffix dropped, words capitalised. Only ever shown when no translation exists.
     */
    static String humanize(String id) {
        String segment = id.substring(id.lastIndexOf('/') + 1);
        segment = TIER_SUFFIX.matcher(segment).replaceFirst("");
        StringBuilder out = new StringBuilder();
        for (String word : segment.split("[_.-]+")) {
            if (word.isEmpty()) {
                continue;
            }
            if (!out.isEmpty()) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.isEmpty() ? id : out.toString();
    }

    private static Optional<String> identifier(IncidentRecord record, String key) {
        return record.context(key).map(String::trim).filter(value -> IDENTIFIER.matcher(value).matches());
    }

    private static boolean isShippedTemplate(Component display, String key) {
        return display != null
                && display.getContents() instanceof TranslatableContents translatable
                && translatable.getKey().equals(key)
                && translatable.getArgs().length == 0;
    }
}
