package dev.otectus.mcareputation.compat.townstead;

import dev.otectus.mcareputation.TestFixtures;
import dev.otectus.mcareputation.incident.DecayPolicy;
import dev.otectus.mcareputation.incident.GossipSpec;
import dev.otectus.mcareputation.incident.IncidentDefinition;
import dev.otectus.mcareputation.incident.IncidentDisplay;
import dev.otectus.mcareputation.incident.IncidentRecord;
import dev.otectus.mcareputation.incident.IncidentSeverity;
import dev.otectus.mcareputation.incident.IncidentSubject;
import dev.otectus.mcareputation.incident.IncidentVisibility;
import dev.otectus.mcareputation.incident.ResolutionPolicy;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Townstead 0.8.0's three deeds read as sentences instead of " raised a  for the village", from the
 * context Townstead stores, and only while Townstead's own shipped definitions are the ones loaded.
 */
class TownsteadDeedPresentationTest {

    private static final ResourceLocation SOURCE = ResourceLocation.fromNamespaceAndPath("townstead", "deeds");

    /** Townstead 0.8.0's definition for one of its deeds, as data/townstead/mcareputation/incidents ships it. */
    private static IncidentDefinition shipped(ResourceLocation type) {
        String path = type.getPath();
        List<String> with = TownsteadDeedPresentation.SPIRIT_TIER_REACHED.equals(type)
                ? List.of("player") : List.of("player", "building");
        return definition(Component.translatable("townstead.incident." + path),
                new GossipSpec(Optional.of("praise"), Optional.of("townstead.gossip." + path), with));
    }

    private static IncidentDefinition definition(Component display, GossipSpec gossip) {
        return new IncidentDefinition(display, 6, IncidentVisibility.VILLAGE, IncidentSeverity.MODERATE,
                List.of("service", "building"), Optional.empty(), DecayPolicy.NONE, ResolutionPolicy.DEFAULT,
                gossip, false, Optional.of(40), false, false);
    }

    private static IncidentRecord record(ResourceLocation type, List<IncidentSubject> subjects, String... context) {
        IncidentRecord record = IncidentRecord.create(UUID.randomUUID(), type, TestFixtures.PLAYER_A,
                TestFixtures.OVERWORLD_3, 100L, SOURCE, Optional.of("minecraft:overworld/3:12:bakery"), 6,
                IncidentVisibility.VILLAGE, IncidentSeverity.MODERATE, subjects);
        for (int i = 0; i + 1 < context.length; i += 2) {
            record.putContext(context[i], context[i + 1]);
        }
        return record;
    }

    private static TranslatableContents translatable(Component component) {
        return assertInstanceOf(TranslatableContents.class, component.getContents());
    }

    @Test
    void anEstablishedBuildingNamesTheBuildingByItsTranslationKeyAndKeepsTheIdAsFallbackSource() {
        IncidentRecord record = record(TownsteadDeedPresentation.BUILDING_RAISED, List.of(),
                "building", "bakery", "family", "bakery", "tier", "1");

        Component line = IncidentDisplay.resolve(shipped(TownsteadDeedPresentation.BUILDING_RAISED), record);

        TranslatableContents contents = translatable(line);
        assertEquals("mcareputation.compat.townstead.incident.building_raised", contents.getKey());
        TranslatableContents building = translatable((Component) contents.getArgs()[0]);
        assertEquals("buildingType.bakery", building.getKey(), "the label resolves on the reader's client");
        assertEquals("Bakery", building.getFallback(), "a removed or renamed type still reads");
        assertEquals("bakery", record.context("building").orElseThrow(), "the stored id is never localised");
    }

    @Test
    void anUpgradeUsesTheNewTypeAndATieredFallbackDropsItsSuffix() {
        IncidentRecord record = record(TownsteadDeedPresentation.BUILDING_UPGRADED, List.of(),
                "building", "compat/butchery/butcher_shop_l2", "tier", "2");

        TranslatableContents contents = translatable(
                IncidentDisplay.resolve(shipped(TownsteadDeedPresentation.BUILDING_UPGRADED), record));

        assertEquals("mcareputation.compat.townstead.incident.building_upgraded", contents.getKey());
        TranslatableContents building = translatable((Component) contents.getArgs()[0]);
        assertEquals("buildingType.compat/butchery/butcher_shop_l2", building.getKey());
        assertEquals("Butcher Shop", building.getFallback());
    }

    @Test
    void aSpiritMilestoneNamesTheSpiritWhenKnownAndStillReadsWithoutOne() {
        TranslatableContents named = translatable(IncidentDisplay.resolve(
                shipped(TownsteadDeedPresentation.SPIRIT_TIER_REACHED),
                record(TownsteadDeedPresentation.SPIRIT_TIER_REACHED, List.of(), "tier", "2", "spirit", "nautical")));
        assertEquals("mcareputation.compat.townstead.incident.spirit_tier_reached", named.getKey());
        TranslatableContents spirit = translatable((Component) named.getArgs()[0]);
        assertEquals("townstead.spirit.nautical", spirit.getKey());
        assertEquals("Nautical", spirit.getFallback());

        // Townstead writes an empty spirit when the village has no primary one.
        TranslatableContents unnamed = translatable(IncidentDisplay.resolve(
                shipped(TownsteadDeedPresentation.SPIRIT_TIER_REACHED),
                record(TownsteadDeedPresentation.SPIRIT_TIER_REACHED, List.of(), "tier", "2", "spirit", "")));
        assertEquals("mcareputation.compat.townstead.incident.spirit_tier_reached.unnamed", unnamed.getKey());
        assertEquals(0, unnamed.getArgs().length);
    }

    @Test
    void aMissingOrImplausibleBuildingIdReadsAsAnUnnamedBuilding() {
        for (String value : new String[] {null, "", "Not An Id!", "x".repeat(200)}) {
            IncidentRecord record = value == null
                    ? record(TownsteadDeedPresentation.BUILDING_RAISED, List.of())
                    : record(TownsteadDeedPresentation.BUILDING_RAISED, List.of(), "building", value);
            TranslatableContents contents = translatable(
                    IncidentDisplay.resolve(shipped(TownsteadDeedPresentation.BUILDING_RAISED), record));
            assertEquals("mcareputation.compat.townstead.incident.building_raised.unnamed", contents.getKey(),
                    "context " + value);
        }
    }

    @Test
    void aPackThatOverridesTheDefinitionKeepsItsOwnText() {
        IncidentDefinition overridden = definition(Component.translatable("mypack.incident.building_raised"),
                GossipSpec.NONE);
        IncidentRecord record = record(TownsteadDeedPresentation.BUILDING_RAISED, List.of(), "building", "bakery");

        TranslatableContents contents = translatable(IncidentDisplay.resolve(overridden, record));

        assertEquals("mypack.incident.building_raised", contents.getKey(),
                "any display other than Townstead 0.8.0's own is the pack's to keep");
        assertTrue(TownsteadDeedPresentation.display(overridden, record).isEmpty());
    }

    @Test
    void theRuleStepsAsideOnceTownsteadSuppliesSubjects() {
        IncidentRecord record = record(TownsteadDeedPresentation.BUILDING_RAISED,
                List.of(IncidentSubject.villager(TestFixtures.VILLAGER_1, "Anna", "subject")), "building", "bakery");

        TranslatableContents contents = translatable(
                IncidentDisplay.resolve(shipped(TownsteadDeedPresentation.BUILDING_RAISED), record));

        assertEquals("townstead.incident.building_raised", contents.getKey(),
                "with subjects present Townstead's own convention is satisfied again");
        assertEquals("Anna", contents.getArgs()[0]);
    }

    @Test
    void aRemovedTownsteadFallsBackToTheUnknownDeedLine() {
        IncidentRecord record = record(TownsteadDeedPresentation.BUILDING_RAISED, List.of(), "building", "bakery");

        TranslatableContents contents = translatable(IncidentDisplay.resolve(
                IncidentDefinition.unknown(TownsteadDeedPresentation.BUILDING_RAISED), record));

        assertEquals("mcareputation.incident.unknown", contents.getKey());
    }

    @Test
    void otherDeedsAreUntouched() {
        IncidentDefinition assault = definition(Component.translatable("mcareputation.incident.villager_assaulted"),
                GossipSpec.NONE);
        IncidentRecord record = TestFixtures.record(-5);

        assertTrue(TownsteadDeedPresentation.display(assault, record).isEmpty());
        assertEquals("mcareputation.incident.villager_assaulted",
                translatable(IncidentDisplay.resolve(assault, record)).getKey());
    }

    @Test
    void gossipGetsALocalisedBuildingUnderTheShippedPhraseOnly() {
        IncidentRecord record = record(TownsteadDeedPresentation.BUILDING_RAISED, List.of(), "building", "bakery");

        List<Component> arguments = IncidentDisplay.gossipArguments(
                shipped(TownsteadDeedPresentation.BUILDING_RAISED), record, "Steve");

        assertEquals(2, arguments.size());
        assertEquals("Steve", assertInstanceOf(PlainTextContents.class, arguments.get(0).getContents()).text());
        assertEquals("buildingType.bakery", translatable(arguments.get(1)).getKey());

        IncidentDefinition repacked = definition(Component.translatable("townstead.incident.building_raised"),
                new GossipSpec(Optional.of("praise"), Optional.of("mypack.gossip.raised"), List.of("player", "building")));
        List<Component> packArguments = IncidentDisplay.gossipArguments(repacked, record, "Steve");
        assertEquals("bakery", assertInstanceOf(PlainTextContents.class, packArguments.get(1).getContents()).text(),
                "a pack's own phrase keeps the ordinary context expansion");
    }

    @Test
    void humanizedFallbacksAreReadable() {
        assertEquals("Fishermans Hut", TownsteadDeedPresentation.humanize("fishermans_hut"));
        assertEquals("Smokehouse", TownsteadDeedPresentation.humanize("compat/butchery/smokehouse"));
        assertEquals("Butcher Shop", TownsteadDeedPresentation.humanize("compat/butchery/butcher_shop_l3"));
        assertEquals("Market", TownsteadDeedPresentation.humanize("market_l1"));
    }
}
