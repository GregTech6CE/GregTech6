package gregtech.client;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.network.PacketSyncMaterialForms;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

final class MaterialSyncInboxTest {
    private final MaterialSyncInbox inbox = new MaterialSyncInbox();
    private final Connection server = new Connection(PacketFlow.CLIENTBOUND);

    @Test
    void forgeLoginWaitsForTagsThenReloadWaitsForRecipes() {
        inbox.receive(server, server, batch(5, 0, "ore"));
        inbox.receive(server, server, batch(5, 1, "rod"));
        assertNull(inbox.recipes(server));
        assertTrue(inbox.waitingForTags());
        var login = inbox.tags(server);
        assertFalse(inbox.waitingForTags());
        assertEquals(2, login.entries().size());
        assertTrue(login.degraded());
        assertNull(inbox.tags(server));
        inbox.receive(server, server, empty(6));
        assertNull(inbox.tags(server));
        inbox.receive(server, server, empty(5));
        var reload = inbox.recipes(server);
        assertEquals(6, reload.generation());
        assertFalse(reload.degraded());
        assertTrue(reload.entries().isEmpty());
        inbox.receive(server, server, empty(6));
        assertNull(inbox.tags(server));
        assertNull(inbox.recipes(server));
    }

    @Test
    void neoForgeLoginRequiresCurrentPlayTagsEvenAfterConfiguration() {
        assertNull(inbox.tags(server));
        inbox.receive(server, server, empty(7));
        assertNull(inbox.tags(server));
        assertEquals(7, inbox.recipes(server).generation());
        inbox.receive(server, server, empty(8));
        assertNull(inbox.recipes(server));
        inbox.receive(server, server, empty(9));
        assertNull(inbox.tags(server));
        assertEquals(9, inbox.recipes(server).generation());
    }

    @Test
    void disconnectAndNewServerRejectOldConnectionWithoutBlockingLowerGenerations() {
        var next = new Connection(PacketFlow.CLIENTBOUND);
        inbox.receive(server, server, empty(12));
        assertNull(inbox.recipes(server));
        assertTrue(inbox.disconnect(server));
        assertFalse(inbox.waitingForTags());
        inbox.receive(null, server, empty(13));
        assertNull(inbox.recipes(server));
        inbox.receive(next, next, empty(1));
        inbox.receive(next, server, empty(14));
        assertFalse(inbox.disconnect(server));
        assertNull(inbox.recipes(server));
        assertNull(inbox.tags(next));
        assertEquals(1, inbox.recipes(next).generation());
    }

    @Test
    void integratedClientCannotRepublishServerMaps() {
        var local = new Connection(PacketFlow.CLIENTBOUND) {
            @Override
            public boolean isMemoryConnection() {
                return true;
            }
        };
        inbox.receive(local, local, empty(1));
        assertNull(inbox.recipes(local));
        assertNull(inbox.tags(local));
        assertFalse(inbox.disconnect(local));
    }

    @Test
    void rejectsMissingOutOfOrderAndOverlappingBatches() {
        assertThrows(IllegalArgumentException.class, () -> inbox.receive(server, server, batch(1, 1, "b")));
        inbox.receive(server, server, batch(2, 0, "a"));
        assertNull(inbox.tags(server));
        assertThrows(IllegalStateException.class, () -> inbox.recipes(server));
        inbox.receive(server, server, batch(3, 0, "a"));
        assertThrows(IllegalArgumentException.class, () -> inbox.receive(server, server, batch(3, 1, "a")));
    }

    private static PacketSyncMaterialForms batch(long generation, int offset, String item) {
        return new PacketSyncMaterialForms(
                generation, true, offset, 2, Map.of(ResourceLocation.parse("sample:" + item), Optional.empty()));
    }

    private static PacketSyncMaterialForms empty(long generation) {
        return new PacketSyncMaterialForms(generation, false, 0, 0, Map.of());
    }
}
