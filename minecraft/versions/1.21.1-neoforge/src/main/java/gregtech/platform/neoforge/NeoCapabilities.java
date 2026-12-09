package gregtech.platform.neoforge;

import gregtech.content.registry.GTEnergyNodes;
import gregtech.content.registry.GTItemPipes;
import gregtech.content.transport.fluid.FluidTransportRegistries;
import gregtech.platform.neoforge.energy.EngineCapabilities;
import gregtech.platform.neoforge.energy.LaserCapabilities;
import gregtech.platform.neoforge.fluid.FluidCapabilities;
import gregtech.platform.neoforge.logistics.BookShelfCapabilities;
import gregtech.platform.neoforge.logistics.CraftingTableCapabilities;
import gregtech.platform.neoforge.logistics.LongDistanceCapabilities;
import gregtech.platform.neoforge.logistics.MetalChestCapabilities;
import gregtech.platform.neoforge.logistics.StorageCapabilities;
import gregtech.platform.neoforge.logistics.StorageContainerCapabilities;
import gregtech.platform.neoforge.machine.BasicMachineRegistries;
import gregtech.platform.neoforge.smeltery.SmelteryItemCapabilities;
import gregtech.platform.neoforge.smeltery.SmelteryRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * The one {@link RegisterCapabilitiesEvent} listener. Each family keeps its own registration
 * method; this class fixes their order and makes the subscription explicit at {@code submit}.
 */
public final class NeoCapabilities {
    private NeoCapabilities() {}

    public static void register(IEventBus bus) {
        bus.addListener(NeoCapabilities::capabilities);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        EngineCapabilities.register(event);
        LaserCapabilities.capabilities(event);
        FluidCapabilities.register(event);
        BookShelfCapabilities.capabilities(event);
        CraftingTableCapabilities.capabilities(event);
        LongDistanceCapabilities.capabilities(event);
        MetalChestCapabilities.capabilities(event);
        StorageCapabilities.register(event);
        StorageContainerCapabilities.capabilities(event);
        SmelteryItemCapabilities.register(event);
        FluidTransportRegistries.capabilities(event);
        BasicMachineRegistries.capabilities(event);
        SmelteryRegistries.capabilities(event);
        GTEnergyNodes.capabilities(event);
        GTItemPipes.capabilities(event);
    }
}
