package gregtech.platform.neoforge.logistics;

import gregtech.content.registry.GTBlockEntities;

public final class CraftingTableCapabilities {

    public static void capabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent e) {
        e.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                GTBlockEntities.ADVANCED_CRAFTING_TABLE.get(),
                (be, side) -> be.automation());
        e.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                GTBlockEntities.CHARGING_CRAFTING_TABLE.get(),
                (be, side) -> be.automation());
        e.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,
                GTBlockEntities.CHARGING_CRAFTING_TABLE.get(),
                (be, side) -> be.flux());
    }
}
