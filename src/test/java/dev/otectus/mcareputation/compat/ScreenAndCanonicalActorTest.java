package dev.otectus.mcareputation.compat;

import dev.otectus.mcareputation.TestPaths;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.OptionalInt;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers MR-014 (cached McaScreenCompat field probe + MCA villager guard), XM-014 (canonical actor
 * UUID precedence), and MR-011 (ReputationNetwork hostile mobcompat filtering).
 */
class ScreenAndCanonicalActorTest {

    private static final class FakeVillagerWrapper {
        private final Entity wrapped;

        private FakeVillagerWrapper(Entity wrapped) {
            this.wrapped = wrapped;
        }

        @SuppressWarnings("unused")
        public Entity asEntity() {
            return wrapped;
        }
    }

    private static class BaseFakeScreen {
        @SuppressWarnings("unused")
        private final Object unrelated;
        @SuppressWarnings("unused")
        private final FakeVillagerWrapper villager;

        private BaseFakeScreen(Object unrelated, FakeVillagerWrapper villager) {
            this.unrelated = unrelated;
            this.villager = villager;
        }
    }

    private static final class DerivedFakeScreen extends BaseFakeScreen {
        private DerivedFakeScreen(Object unrelated, FakeVillagerWrapper villager) {
            super(unrelated, villager);
        }
    }

    @Test
    void screenCompatRejectsNonVillagersAndCachesSuperclassField() {
        DerivedFakeScreen screen = new DerivedFakeScreen("not-an-entity", new FakeVillagerWrapper(null));
        assertEquals(OptionalInt.empty(), McaScreenCompat.resolveVillagerEntityId(screen, e -> true));
        assertNull(McaScreenCompat.cachedFieldForTest(DerivedFakeScreen.class));

        Field[] candidates;
        try {
            var method = McaScreenCompat.class.getDeclaredMethod("collectCandidateFields", Class.class);
            method.setAccessible(true);
            candidates = (Field[]) method.invoke(null, DerivedFakeScreen.class);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        assertNotNull(candidates);
        assertTrue(candidates.length >= 2);
        assertEquals("villager", candidates[0].getName(),
                "superclass field named 'villager' must be prioritised ahead of unrelated fields");
        assertSame(BaseFakeScreen.class, candidates[0].getDeclaringClass());
    }

    @Test
    void canonicalActorIdsFollowsPrecedenceWithRawFallback() {
        UUID api = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
        UUID proxy = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
        UUID raw = UUID.fromString("00000000-0000-0000-0000-0000000000c3");

        assertEquals(api, CanonicalActorIds.resolve(api, proxy, raw));
        assertEquals(proxy, CanonicalActorIds.resolve(null, proxy, raw));
        assertEquals(raw, CanonicalActorIds.resolve(null, null, raw));
        assertEquals(new UUID(0L, 0L), CanonicalActorIds.resolve(null, null, null));
    }

    @Test
    void reputationNetworkUsesSocialVillagerCheckEverywhere() throws Exception {
        Path source = TestPaths.mainSourceRoot().resolve("network/ReputationNetwork.java");
        String content = Files.readString(source);
        assertTrue(content.contains("isLivingSocialMcaVillager"),
                "ReputationNetwork must gate villager context lookups with isLivingSocialMcaVillager");
        assertTrue(!content.contains("isLivingMcaVillager("),
                "ReputationNetwork must not leave bare isLivingMcaVillager calls that admit hostile proxies");
    }
}
