package gregtech.network;

import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.inventory.menu.BasicMachineContainerMenu;
import gregtech.engine.inventory.menu.SlotFluid;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

/** Server -> client: syncs one fluid stack to a specific SlotFluid in the open menu. */
public record PacketSyncFluids(int containerId, int slotIndex, FluidStack fluid, long amount, long capacity) {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt6ce", "sync_fluids");

    public PacketSyncFluids {
        fluid = fluid.copy();
    }

    public static void encode(PacketSyncFluids packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.containerId);
        buf.writeVarInt(packet.slotIndex);
        FluidCompat.writeFluid(buf, packet.fluid);
        buf.writeVarLong(packet.amount);
        buf.writeVarLong(packet.capacity);
    }

    public static PacketSyncFluids decode(FriendlyByteBuf buf) {
        return new PacketSyncFluids(
                buf.readVarInt(),
                buf.readVarInt(),
                FluidCompat.readFluid(buf),
                buf.readVarLong(),
                buf.readVarLong());
    }

    public void apply(AbstractContainerMenu menu) {
        if (menu instanceof BasicMachineContainerMenu
                && menu.containerId == containerId
                && slotIndex >= 0
                && slotIndex < menu.slots.size()
                && menu.slots.get(slotIndex) instanceof SlotFluid slot) {
            slot.setFluid(fluid, amount, capacity);
        }
    }

    public static void send(ServerPlayer player, PacketSyncFluids packet) {
        PacketTransport.get().sendFluids(player, packet);
    }
}
