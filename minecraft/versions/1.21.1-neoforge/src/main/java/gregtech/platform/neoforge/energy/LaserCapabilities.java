package gregtech.platform.neoforge.energy;

public final class LaserCapabilities {
    private LaserCapabilities() {}

    public static void capabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,
                gregtech.content.registry.GTBlockEntities.LASER_CONVERTER.get(),
                (be, side) -> be.fluxHandler(side));
    }
}
