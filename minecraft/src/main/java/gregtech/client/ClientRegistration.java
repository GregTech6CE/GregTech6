package gregtech.client;

/**
 * Single shared dispatch entry for client registrations across domain modules.
 * Invoked exclusively by each platform's {@code Dist.CLIENT} bootstrap.
 */
public final class ClientRegistration {
    private ClientRegistration() {}

    public static void registerBlockColors(ClientRegistrar.BlockColors colors) {
        MachineClientRegistration.registerBlockColors(colors);
        EnergyClientRegistration.registerBlockColors(colors);
        LogisticsClientRegistration.registerBlockColors(colors);
        StorageClientRegistration.registerBlockColors(colors);
        MaterialFluidClientRegistration.registerBlockColors(colors);
        WorldToolClientRegistration.registerBlockColors(colors);
    }

    public static void registerItemColors(ClientRegistrar.ItemColors colors) {
        MachineClientRegistration.registerItemColors(colors);
        EnergyClientRegistration.registerItemColors(colors);
        LogisticsClientRegistration.registerItemColors(colors);
        StorageClientRegistration.registerItemColors(colors);
        MaterialFluidClientRegistration.registerItemColors(colors);
        WorldToolClientRegistration.registerItemColors(colors);
    }

    public static void registerRenderers(ClientRegistrar.Renderers renderers) {
        MachineClientRegistration.registerRenderers(renderers);
        EnergyClientRegistration.registerRenderers(renderers);
        LogisticsClientRegistration.registerRenderers(renderers);
        StorageClientRegistration.registerRenderers(renderers);
        MaterialFluidClientRegistration.registerRenderers(renderers);
        WorldToolClientRegistration.registerRenderers(renderers);
    }

    public static void registerScreens(ClientRegistrar.Screens screens) {
        MachineClientRegistration.registerScreens(screens);
        StorageClientRegistration.registerScreens(screens);
        WorldToolClientRegistration.registerScreens(screens);
    }

    public static void registerExtensions(ClientRegistrar.Extensions extensions) {
        StorageClientRegistration.registerExtensions(extensions);
        MaterialFluidClientRegistration.registerExtensions(extensions);
        WorldToolClientRegistration.registerExtensions(extensions);
    }

    public static void clientSetup(ClientRegistrar.ClientSetup setup) {
        EnergyClientRegistration.clientSetup(setup);
        LogisticsClientRegistration.clientSetup(setup);
        MaterialFluidClientRegistration.clientSetup(setup);
        WorldToolClientRegistration.clientSetup(setup);
    }

    public static void registerTooltipFactories(ClientRegistrar.TooltipFactories factories) {
        StorageClientRegistration.registerTooltipFactories(factories);
    }

    public static void registerReloadListeners(ClientRegistrar.ReloadListeners listeners) {
        listeners.register(gregtech.client.gui.MachineGuiChrome.reloadListener());
    }

    public static void registerItemDecorations(ClientRegistrar.ItemDecorators decorators) {
        WorldToolClientRegistration.registerItemDecorations(decorators);
    }
}
