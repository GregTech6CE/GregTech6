package gregtech.platform.neoforge.logistics;

public final class LongDistanceCapabilities {
    private LongDistanceCapabilities() {}

    public static void capabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.LONG_DIST_ENDPOINT.get(),
                (be, side) -> be.itemHandler(side));
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.LONG_DIST_ENDPOINT.get(),
                (be, side) -> be.fluidHandler(side));
    }
}
