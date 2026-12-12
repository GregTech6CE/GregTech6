package gregtech.bootstrap;

//? if >=1.21.1 {
/*import net.neoforged.bus.api.IEventBus;
*///?} else {
import net.minecraftforge.eventbus.api.IEventBus;
//?}

/** Loader-specific operations in the order owned by {@link GregTechBootstrap}. */
public interface PlatformBootstrap extends ContentRegistration.PlatformContent {
    void bind();
    void queueRecipes();

    /** Attaches registers and listeners. Native entries become available at their registry events. */
    void submit(IEventBus bus);

    default void registerCompositions() {}

    default void registerVanillaInteractions() {}
}
