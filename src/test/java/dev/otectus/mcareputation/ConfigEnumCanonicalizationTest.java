package dev.otectus.mcareputation;

import com.electronwill.nightconfig.core.CommentedConfig;
import dev.otectus.mcareputation.reputation.ReputationPolicy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.6.6: the two enum settings must be held as the names the TOML stores once the loader has
 * corrected the file. The loader's own {@code correct} inserts a missing or invalid enum key as an
 * {@code Enum} instance, which Jupiter reported as a missing entry for {@code coreAuthorityUndeclaredKinds}
 * and {@code reputationButtonCorner}.
 */
class ConfigEnumCanonicalizationTest {

    private static final String UNDECLARED = "integration.coreAuthorityUndeclaredKinds";
    private static final String CORNER = "display.reputationButtonCorner";

    @Test
    void freshCommonConfigEndsWithTheEnumDefaultAsItsName() {
        CommentedConfig data = CommentedConfig.inMemory();
        McaReputationConfig.COMMON_SPEC.correct(data);
        // The cause, as the loader leaves it.
        assertInstanceOf(ReputationPolicy.UndeclaredAuthorityMode.class, data.get(UNDECLARED));

        assertEquals(1, McaReputationConfig.canonicalizeEnumValues(McaReputationConfig.COMMON_SPEC.getSpec(), data));
        assertEquals(ReputationPolicy.DEFAULT_UNDECLARED_AUTHORITY_MODE.name(), data.get(UNDECLARED));
        assertTrue(McaReputationConfig.COMMON_SPEC.isCorrect(data));
        assertEquals(0, McaReputationConfig.canonicalizeEnumValues(McaReputationConfig.COMMON_SPEC.getSpec(), data));
    }

    @Test
    void freshClientConfigEndsWithTheEnumDefaultAsItsName() {
        CommentedConfig data = CommentedConfig.inMemory();
        McaReputationConfig.CLIENT_SPEC.correct(data);
        assertInstanceOf(McaReputationConfig.ButtonCorner.class, data.get(CORNER));

        assertEquals(1, McaReputationConfig.canonicalizeEnumValues(McaReputationConfig.CLIENT_SPEC.getSpec(), data));
        assertEquals("BOTTOM_LEFT", data.get(CORNER));
        assertTrue(McaReputationConfig.CLIENT_SPEC.isCorrect(data));
    }

    @Test
    void anOlderFileKeepsItsChoicesWhenTheMissingKeyIsAdded() {
        // A pre-0.5.0 common file: no coreAuthorityUndeclaredKinds, a custom unrelated value.
        CommentedConfig common = CommentedConfig.inMemory();
        common.set("witnesses.witnessRadius", 40);
        McaReputationConfig.COMMON_SPEC.correct(common);
        McaReputationConfig.canonicalizeEnumValues(McaReputationConfig.COMMON_SPEC.getSpec(), common);
        assertEquals(40, (int) common.get("witnesses.witnessRadius"));
        assertEquals("ASSAULT_KILL_ONLY", common.get(UNDECLARED));

        // A 0.6.0 common file that already chose IGNORE keeps it untouched.
        CommentedConfig chosen = CommentedConfig.inMemory();
        chosen.set(UNDECLARED, "IGNORE");
        McaReputationConfig.COMMON_SPEC.correct(chosen);
        McaReputationConfig.canonicalizeEnumValues(McaReputationConfig.COMMON_SPEC.getSpec(), chosen);
        assertEquals("IGNORE", chosen.get(UNDECLARED));

        // A pre-0.6.3 client file: no reputationButtonCorner, a custom unrelated value.
        CommentedConfig client = CommentedConfig.inMemory();
        client.set("display.showExactScore", false);
        McaReputationConfig.CLIENT_SPEC.correct(client);
        McaReputationConfig.canonicalizeEnumValues(McaReputationConfig.CLIENT_SPEC.getSpec(), client);
        assertEquals(false, client.get("display.showExactScore"));
        assertEquals("BOTTOM_LEFT", client.get(CORNER));
    }

    @Test
    void aCaseVariantTheLoaderAcceptsIsWrittenAsTheConstantsName() {
        CommentedConfig client = CommentedConfig.inMemory();
        McaReputationConfig.CLIENT_SPEC.correct(client);
        client.set(CORNER, "bottom_right");
        // Accepted as is: the loader would not correct it, and the choice must survive.
        assertTrue(McaReputationConfig.CLIENT_SPEC.isCorrect(client));

        assertEquals(1, McaReputationConfig.canonicalizeEnumValues(McaReputationConfig.CLIENT_SPEC.getSpec(), client));
        assertEquals("BOTTOM_RIGHT", client.get(CORNER));
    }

    @Test
    void aWrongTypeFallsBackToTheDefaultAndOnlyThatKeyChanges() {
        CommentedConfig client = CommentedConfig.inMemory();
        McaReputationConfig.CLIENT_SPEC.correct(client);
        client.set("display.showExactScore", false);
        client.set(CORNER, 3);
        CommentedConfig common = CommentedConfig.inMemory();
        McaReputationConfig.COMMON_SPEC.correct(common);
        common.set("witnesses.witnessRadius", 40);
        common.set(UNDECLARED, true);

        McaReputationConfig.CLIENT_SPEC.correct(client);
        McaReputationConfig.COMMON_SPEC.correct(common);
        McaReputationConfig.canonicalizeEnumValues(McaReputationConfig.CLIENT_SPEC.getSpec(), client);
        McaReputationConfig.canonicalizeEnumValues(McaReputationConfig.COMMON_SPEC.getSpec(), common);

        assertEquals("BOTTOM_LEFT", client.get(CORNER));
        assertEquals(false, client.get("display.showExactScore"));
        assertEquals("ASSAULT_KILL_ONLY", common.get(UNDECLARED));
        assertEquals(40, (int) common.get("witnesses.witnessRadius"));
        assertTrue(McaReputationConfig.CLIENT_SPEC.isCorrect(client));
        assertTrue(McaReputationConfig.COMMON_SPEC.isCorrect(common));
    }

    @Test
    void aNameThatIsNoConstantIsLeftForTheLoadersValidation() {
        CommentedConfig client = CommentedConfig.inMemory();
        McaReputationConfig.CLIENT_SPEC.correct(client);
        client.set(CORNER, "SIDEWAYS");
        assertEquals(0, McaReputationConfig.canonicalizeEnumValues(McaReputationConfig.CLIENT_SPEC.getSpec(), client));
        assertEquals("SIDEWAYS", client.get(CORNER));
    }
}
