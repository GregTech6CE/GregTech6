package gregtech.network;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialForm;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

final class PacketSyncMaterialFormsTest {
    @Test
    void valuesExclusionsAndEmptyGenerationRoundTrip() {
        var form = new MaterialForm(
                new FormKey("oreSmall"),
                new MaterialKey("Iron"),
                Map.of(
                        new DataKey("gt6ce", "host"), new MaterialForm.IdRef(new DataKey("gt6ce", "gravel")),
                        new DataKey("sample", "base"), new MaterialForm.MaterialRef(new MaterialKey("Iron"))));
        var data = Map.of(
                ResourceLocation.parse("sample:ore"), Optional.of(form),
                ResourceLocation.parse("sample:excluded"), Optional.<MaterialForm>empty());
        var batches = new ArrayList<PacketSyncMaterialForms>();
        PacketSyncMaterialForms.split(37, true, data, batches::add);
        PacketSyncMaterialForms.split(38, false, Map.of(), batches::add);
        assertEquals(2, batches.size());
        assertEquals(new PacketSyncMaterialForms(37, true, 0, 2, data), roundTrip(batches.get(0)));
        assertEquals(new PacketSyncMaterialForms(38, false, 0, 0, Map.of()), roundTrip(batches.get(1)));
    }

    @Test
    void splitKeepsMaximumSizedKeysUnderThePlayPayloadLimit() {
        var roles = new LinkedHashMap<DataKey, MaterialForm.RoleValue>();
        var ref = new MaterialForm.IdRef(new DataKey("r", "a".repeat(254)));
        for (int n = 0; n < 32; n++) roles.put(new DataKey("r", "a".repeat(252) + (n + 10)), ref);
        var form = new MaterialForm(new FormKey("x".repeat(256)), new MaterialKey("Y".repeat(256)), roles);
        var data = new LinkedHashMap<ResourceLocation, Optional<MaterialForm>>();
        for (int n = 0; n < 49; n++)
            data.put(ResourceLocation.parse("a:" + "a".repeat(252) + (n + 10)), Optional.of(form));
        var batches = new ArrayList<PacketSyncMaterialForms>();
        PacketSyncMaterialForms.split(2, false, data, batches::add);
        assertTrue(batches.size() > 1);
        var received = new LinkedHashMap<ResourceLocation, Optional<MaterialForm>>();
        for (var batch : batches) {
            assertEquals(received.size(), batch.offset());
            assertEquals(data.size(), batch.total());
            received.putAll(roundTrip(batch).entries());
        }
        assertEquals(data, received);
    }

    private static PacketSyncMaterialForms roundTrip(PacketSyncMaterialForms packet) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            PacketSyncMaterialForms.encode(packet, buf);
            assertTrue(buf.readableBytes() < 1_048_576);
            var decoded = PacketSyncMaterialForms.decode(buf);
            assertEquals(0, buf.readableBytes());
            return decoded;
        } finally {
            buf.release();
        }
    }

    @Test
    void rejectsOversizedAndDuplicateEntriesOrRoles() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            header(buf, 49);
            assertThrows(IllegalArgumentException.class, () -> PacketSyncMaterialForms.decode(buf));
            header(buf, 1);
            buf.writeUtf("missing_namespace").writeBoolean(false);
            assertThrows(IllegalArgumentException.class, () -> PacketSyncMaterialForms.decode(buf));
            header(buf, 2);
            for (int n = 0; n < 2; n++) buf.writeUtf("test:item").writeBoolean(false);
            assertThrows(IllegalArgumentException.class, () -> PacketSyncMaterialForms.decode(buf));
            for (int size : new int[] {33, 2}) {
                header(buf, 1);
                buf.writeUtf("test:item").writeBoolean(true);
                buf.writeUtf("ingot").writeUtf("Iron").writeVarInt(size);
                for (int n = 0; n < 2; n++) {
                    buf.writeUtf("gt6ce:base").writeByte(0);
                    buf.writeUtf("Iron");
                }
                assertThrows(IllegalArgumentException.class, () -> PacketSyncMaterialForms.decode(buf));
            }
        } finally {
            buf.release();
        }
    }

    private static void header(FriendlyByteBuf buf, int size) {
        buf.clear();
        buf.writeVarLong(1).writeBoolean(false);
        buf.writeVarInt(0).writeVarInt(size).writeVarInt(size);
    }
}
