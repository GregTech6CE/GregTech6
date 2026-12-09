package gregtech.platform.neoforge.logistics;

import gregtech.content.registry.GTBlockEntities;

public final class BookShelfCapabilities {
    public static void capabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent e) {
        e.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                GTBlockEntities.BOOKSHELF.get(),
                (be, side) -> be.inventory());
    }
}
