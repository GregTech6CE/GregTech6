package gregtech.network;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.inventory.menu.CreativeFluidTankMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Client -> server: assigns or clears the locked fluid of an open creative fluid tank GUI. */
public record PacketSetCreativeTankFluid(int containerId, FluidAmount fluid) {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt6ce", "set_creative_tank_fluid");

    public PacketSetCreativeTankFluid {
        fluid = fluid == null ? FluidAmount.EMPTY : fluid;
    }

    public static void encode(PacketSetCreativeTankFluid packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.containerId);
        FluidCompat.writeFluid(buf, packet.fluid);
    }

    public static PacketSetCreativeTankFluid decode(FriendlyByteBuf buf) {
        return new PacketSetCreativeTankFluid(buf.readVarInt(), FluidCompat.readFluid(buf));
    }

    public void apply(ServerPlayer player) {
        if (player == null) return;
        if (player.containerMenu instanceof CreativeFluidTankMenu menu && menu.containerId == containerId) {
            menu.trySetFluid(player, fluid);
        }
    }

    public static void sendToServer(PacketSetCreativeTankFluid packet) {
        PacketTransport.get().sendSetCreativeTankFluid(packet);
    }
}
