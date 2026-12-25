package gregtech.bridge.platform;

import gregtech.bridge.registry.DeferredRegistry;
import java.util.Objects;
import java.util.function.Consumer;
//? if >=1.21.1 {
/*import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
*///?} else {
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
//?}

/** Loader-neutral handle to the active mod event bus. */
public final class ModBus {
    private final IEventBus raw;

    private ModBus(IEventBus raw) {
        this.raw = Objects.requireNonNull(raw, "mod event bus");
    }

    public static ModBus of(IEventBus bus) {
        return new ModBus(bus);
    }

    public IEventBus raw() {
        return raw;
    }

    public DeferredRegistry.Binder binder() {
        return DeferredRegistry.binder(raw);
    }

    public void onCommonSetup(Consumer<Consumer<Runnable>> listener) {
        raw.addListener((FMLCommonSetupEvent event) -> listener.accept(work -> event.enqueueWork(work)));
    }

    public void onLoadComplete(Consumer<Consumer<Runnable>> listener) {
        raw.addListener((FMLLoadCompleteEvent event) -> listener.accept(work -> event.enqueueWork(work)));
    }
}
