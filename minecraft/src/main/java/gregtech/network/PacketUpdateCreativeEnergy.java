package gregtech.network;

import gregtech.engine.inventory.menu.CreativeEnergyMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Client -> server update for an open creative energy producer GUI.
 *
 * <p>Parameter updates and enabled-state toggles travel as distinct actions so concurrent players
 * editing voltage/amperage and toggling power never clobber each other's fields.</p>
 */
public record PacketUpdateCreativeEnergy(int containerId, Action action, long rate, int packets, boolean enabled) {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt6ce", "update_creative_energy");

    public enum Action {
        UPDATE_PARAMS,
        SET_ENABLED
    }

    public static PacketUpdateCreativeEnergy updateParams(int containerId, long rate, int packets) {
        return new PacketUpdateCreativeEnergy(containerId, Action.UPDATE_PARAMS, rate, packets, false);
    }

    public static PacketUpdateCreativeEnergy setEnabled(int containerId, boolean enabled) {
        return new PacketUpdateCreativeEnergy(containerId, Action.SET_ENABLED, 0L, 0, enabled);
    }

    public static void encode(PacketUpdateCreativeEnergy packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.containerId);
        buf.writeEnum(packet.action);
        switch (packet.action) {
            case UPDATE_PARAMS -> {
                buf.writeVarLong(packet.rate);
                buf.writeVarInt(packet.packets);
            }
            case SET_ENABLED -> buf.writeBoolean(packet.enabled);
        }
    }

    public static PacketUpdateCreativeEnergy decode(FriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        Action action = buf.readEnum(Action.class);
        return switch (action) {
            case UPDATE_PARAMS -> updateParams(containerId, buf.readVarLong(), buf.readVarInt());
            case SET_ENABLED -> setEnabled(containerId, buf.readBoolean());
        };
    }

    public void apply(ServerPlayer player) {
        if (player == null) return;
        if (player.containerMenu instanceof CreativeEnergyMenu menu && menu.containerId == containerId) {
            switch (action) {
                case UPDATE_PARAMS -> menu.tryUpdateParams(player, rate, packets);
                case SET_ENABLED -> menu.trySetEnabled(player, enabled);
            }
        }
    }

    public static void sendToServer(PacketUpdateCreativeEnergy packet) {
        PacketTransport.get().sendUpdateCreativeEnergy(packet);
    }
}
