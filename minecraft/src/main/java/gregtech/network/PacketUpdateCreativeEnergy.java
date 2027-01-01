package gregtech.network;

import gregtech.engine.inventory.menu.CreativeEnergyMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Client -> server: updates output rate, packet count, and enabled state of an open creative energy GUI. */
public record PacketUpdateCreativeEnergy(int containerId, long rate, int packets, boolean enabled) {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt6ce", "update_creative_energy");

    public static void encode(PacketUpdateCreativeEnergy packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.containerId);
        buf.writeVarLong(packet.rate);
        buf.writeVarInt(packet.packets);
        buf.writeBoolean(packet.enabled);
    }

    public static PacketUpdateCreativeEnergy decode(FriendlyByteBuf buf) {
        return new PacketUpdateCreativeEnergy(buf.readVarInt(), buf.readVarLong(), buf.readVarInt(), buf.readBoolean());
    }

    public void apply(ServerPlayer player) {
        if (player == null) return;
        if (player.containerMenu instanceof CreativeEnergyMenu menu && menu.containerId == containerId) {
            menu.tryUpdate(player, rate, packets, enabled);
        }
    }

    public static void sendToServer(PacketUpdateCreativeEnergy packet) {
        PacketTransport.get().sendUpdateCreativeEnergy(packet);
    }
}
