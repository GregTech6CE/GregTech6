package gregtech.platform.neoforge.logistics;

import gregtech.content.registry.GTBlockEntities;

public final class MetalChestCapabilities {
    public static void capabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent e) {
        e.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                GTBlockEntities.METAL_CHEST.get(),
                (be, side) -> be.isRemoved() ? null : be.componentCapability(side));
    }
}
