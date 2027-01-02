package gregtech.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.netty.buffer.Unpooled;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

final class PacketSyncCodecTest {
    @Test
    void componentCoversRoundTripAndDefensiveCopy() {
        var mutablePos = new BlockPos.MutableBlockPos(12, 64, -35);
        var tag = new CompoundTag();
        tag.putString("cover", "gt6ce:plate_iron");
        tag.putInt("side", 3);
        var entityType = ResourceLocation.fromNamespaceAndPath("gt6ce", "basic_machine");

        var original = new PacketSyncComponentCovers(mutablePos, entityType, tag);
        mutablePos.set(0, 0, 0);
        tag.putString("cover", "mutated");

        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            PacketSyncComponentCovers.encode(original, buf);
            var decoded = PacketSyncComponentCovers.decode(buf);
            assertEquals(new BlockPos(12, 64, -35), decoded.pos());
            assertEquals(entityType, decoded.entityTypeId());
            assertEquals("gt6ce:plate_iron", decoded.tag().getString("cover"));
            assertEquals(3, decoded.tag().getInt("side"));
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    @Test
    void structureLayoutsRoundTrip() {
        var layouts = new LinkedHashMap<String, String>();
        layouts.put("gt6ce:smeltery", "{\"layers\":[[\"A\"]]}");
        layouts.put("addon:reactor", "{\"layers\":[[\"B\",\"C\"]]}");

        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var original = new PacketSyncStructureLayouts(layouts);
            PacketSyncStructureLayouts.encode(original, buf);
            var decoded = PacketSyncStructureLayouts.decode(buf);
            assertEquals(layouts, decoded.layouts());
            assertEquals(0, buf.readableBytes());

            buf.clear();
            PacketSyncStructureLayouts.encode(new PacketSyncStructureLayouts(Map.of()), buf);
            assertEquals(Map.of(), PacketSyncStructureLayouts.decode(buf).layouts());
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    @Test
    void creativeEnergyPacketRoundTripsBothActions() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var params = PacketUpdateCreativeEnergy.updateParams(7, 131_072L, 7);
            PacketUpdateCreativeEnergy.encode(params, buf);
            var decodedParams = PacketUpdateCreativeEnergy.decode(buf);
            assertEquals(PacketUpdateCreativeEnergy.Action.UPDATE_PARAMS, decodedParams.action());
            assertEquals(7, decodedParams.containerId());
            assertEquals(131_072L, decodedParams.rate());
            assertEquals(7, decodedParams.packets());
            assertEquals(0, buf.readableBytes());

            buf.clear();
            var toggle = PacketUpdateCreativeEnergy.setEnabled(7, false);
            PacketUpdateCreativeEnergy.encode(toggle, buf);
            var decodedToggle = PacketUpdateCreativeEnergy.decode(buf);
            assertEquals(PacketUpdateCreativeEnergy.Action.SET_ENABLED, decodedToggle.action());
            assertEquals(7, decodedToggle.containerId());
            assertEquals(false, decodedToggle.enabled());
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    @Test
    void packetTransportThrowsWhenUnbound() {
        assertThrows(IllegalStateException.class, PacketTransport::get);
    }
}
