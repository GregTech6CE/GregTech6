package gregtech.content.transport.fluid;

import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** NeoForge capabilities for the shared tank/pipe catalog. */
public final class FluidTransportRegistries {
    private FluidTransportRegistries() {}

    public static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK, GTBlockEntities.TANK.get(), TankBlockEntity::capabilityHandler);
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                GTBlockEntities.FLUID_PIPE.get(),
                FluidPipeBlockEntity::capabilityHandler);
    }
}
