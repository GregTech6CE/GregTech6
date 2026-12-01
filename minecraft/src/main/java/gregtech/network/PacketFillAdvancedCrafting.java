package gregtech.network;

import gregtech.engine.inventory.menu.AdvancedCraftingMenu;
import gregtech.engine.inventory.menu.AdvancedCraftingTransfer.Destination;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
//? if >=1.21.1 {
/*import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
*///?}

/** Requests a worktable recipe transfer. The host chooses the material from its own slots. */
//? if >=1.21.1 {
/*public record PacketFillAdvancedCrafting(int menu, ResourceLocation recipe, int amount, Destination destination)
        implements CustomPacketPayload {
    public static final Type<PacketFillAdvancedCrafting> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("gt6ce", "fill_advanced_crafting"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PacketFillAdvancedCrafting> STREAM_CODEC =
            StreamCodec.of(PacketFillAdvancedCrafting::write, PacketFillAdvancedCrafting::read);

    @Override
    public Type<PacketFillAdvancedCrafting> type() {
        return TYPE;
    }
*///?} else {
public record PacketFillAdvancedCrafting(int menu, ResourceLocation recipe, int amount, Destination destination) {
//?}
    static void write(FriendlyByteBuf buf, PacketFillAdvancedCrafting packet) {
        buf.writeVarInt(packet.menu);
        buf.writeResourceLocation(packet.recipe);
        buf.writeVarInt(packet.amount);
        buf.writeEnum(packet.destination);
    }

    static PacketFillAdvancedCrafting read(FriendlyByteBuf buf) {
        return new PacketFillAdvancedCrafting(
                buf.readVarInt(), buf.readResourceLocation(), buf.readVarInt(), buf.readEnum(Destination.class));
    }

    public void apply(ServerPlayer player) {
        if (amount <= 0 || !(player.containerMenu instanceof AdvancedCraftingMenu worktable)
                || worktable.containerId != menu || !worktable.stillValid(player)) return;
        worktable.fillRecipe(player, recipe, amount, destination);
    }
}
