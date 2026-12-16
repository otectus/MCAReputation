package dev.otectus.mcareputation.reputation;

import dev.otectus.mcareputation.TestFixtures;
import dev.otectus.mcareputation.state.ReputationSavedData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Verifies {@link TitleService} refuses every mutation when saved data is read-only.
 */
class TitleReadOnlyTest {

    @Test
    void grantsAndRevokesRefuseOnReadOnlySavedData() {
        CompoundTag future = new CompoundTag();
        future.putInt("version", ReputationSavedData.FORMAT_VERSION + 1);
        ReputationSavedData readOnly = ReputationSavedData.loadPayload(future);
        assertFalse(readOnly.writable());

        ServiceContext ctx = new ServiceContext() {
            @Override
            public ReputationPolicy policy() {
                return ReputationPolicy.defaults();
            }

            @Override
            public long now() {
                return 0L;
            }

            @Override
            public ReputationSavedData data() {
                return readOnly;
            }

            @Override
            public boolean isServerThread() {
                return true;
            }

            @Override
            public ServerPlayer onlinePlayer(UUID playerId) {
                return null;
            }

            @Override
            public void post(Event event) {
            }
        };

        ResourceLocation title = ResourceLocation.fromNamespaceAndPath("mcareputation", "protector");
        assertFalse(TitleService.grantVillage(ctx, TestFixtures.PLAYER_A, null, TestFixtures.OVERWORLD_3, title));
        assertFalse(TitleService.grantGlobal(ctx, TestFixtures.PLAYER_A, null, title));
        assertFalse(TitleService.revoke(ctx, TestFixtures.PLAYER_A, TestFixtures.OVERWORLD_3, title));
        assertFalse(readOnly.player(TestFixtures.PLAYER_A).isPresent());
    }
}
