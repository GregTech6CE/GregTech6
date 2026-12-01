package gregtech.client;

import gregtech.engine.inventory.menu.AdvancedCraftingMenu;
import gregtech.engine.inventory.menu.AdvancedCraftingTransfer;
import gregtech.network.PacketFillAdvancedCrafting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
*///?} else {
import gregtech.network.GTPackets;
//?}

/** Sends worktable transfer requests for both recipe viewers. */
public final class AdvancedCraftingTransferClient {
    private AdvancedCraftingTransferClient() {}

    public static @Nullable AdvancedCraftingTransfer.Recipe find(Level level, ResourceLocation id, AdvancedCraftingMenu menu) {
        var transfer = AdvancedCraftingTransfer.find(level, id, menu.blueprint());
        if (transfer != null && transfer.requiresToolShapedSupport() && !menu.supportsTransfer(transfer)) return null;
        return transfer;
    }

    public static boolean supported(AdvancedCraftingMenu menu, AdvancedCraftingTransfer.Recipe transfer) {
        return menu.supportsTransfer(transfer) && supported();
    }

    private static boolean supported() {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return false;
//? if >=1.21.1 {
        /*return NetworkRegistry.hasChannel(connection, PacketFillAdvancedCrafting.TYPE.id());
*///?} else {
        return GTPackets.ADVANCED_CRAFTING.isRemotePresent(connection.getConnection());
//?}
    }

    public static Component unsupportedMessage() {
        return Component.translatable("gt6ce.crafting.worktable_transfer_unsupported");
    }

    public static Component blueprintMessage() {
        return Component.translatable("gt6ce.crafting.blueprint_conflict");
    }

    public static boolean send(PacketFillAdvancedCrafting packet) {
        if (!supported()) return false;
//? if >=1.21.1 {
        /*PacketDistributor.sendToServer(packet);
*///?} else {
        GTPackets.ADVANCED_CRAFTING.sendToServer(packet);
//?}
        return true;
    }
}
