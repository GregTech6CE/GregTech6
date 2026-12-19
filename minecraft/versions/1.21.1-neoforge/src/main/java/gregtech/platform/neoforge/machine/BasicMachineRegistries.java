package gregtech.platform.neoforge.machine;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** NeoForge capabilities for the shared machine catalogs. */
public final class BasicMachineRegistries {
    private BasicMachineRegistries() {}

    public static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.BEDROCK_DRILL.get(),
                gregtech.content.blockentity.machine.BedrockDrillControllerBlockEntity::itemCapability);
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.BEDROCK_DRILL.get(),
                gregtech.content.blockentity.machine.BedrockDrillControllerBlockEntity::fluidCapability);
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.LARGE_CRUCIBLE.get(),
                gregtech.content.blockentity.machine.LargeCrucibleControllerBlockEntity::fluidCapability);
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.LARGE_CRUCIBLE.get(),
                gregtech.content.blockentity.machine.LargeCrucibleControllerBlockEntity::itemCapability);
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.LARGE_TURBINE.get(),
                gregtech.content.blockentity.machine.LargeTurbineControllerBlockEntity::fluidCapability);
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.LARGE_GAS_TURBINE.get(),
                gregtech.content.blockentity.machine.LargeGasTurbineControllerBlockEntity::fluidCapability);
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.LARGE_HEAT_EXCHANGER.get(),
                gregtech.content.blockentity.machine.LargeHeatExchangerControllerBlockEntity::fluidCapability);

        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.ORIGINAL_LARGE_BOILER.get(),
                gregtech.content.blockentity.machine.OriginalLargeBoilerControllerBlockEntity::fluidCapability);
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.MULTIBLOCK_TANK.get(),
                gregtech.content.blockentity.machine.MultiblockTankControllerBlockEntity::fluidCapability);
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.MULTIBLOCK_PORT.get(),
                gregtech.content.blockentity.machine.MultiblockPortBlockEntity::itemCapability);
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.MULTIBLOCK_PORT.get(),
                gregtech.content.blockentity.machine.MultiblockPortBlockEntity::fluidCapability);
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.ADDON_ENERGY_PART.get(),
                gregtech.content.blockentity.machine.AddonEnergyPartBlockEntity::itemCapability);
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.ADDON_ENERGY_PART.get(),
                gregtech.content.blockentity.machine.AddonEnergyPartBlockEntity::fluidCapability);
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.ADDON_FUNCTIONAL_PART.get(),
                gregtech.content.blockentity.machine.AddonFunctionalPartBlockEntity::itemCapability);
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                gregtech.content.registry.GTBlockEntities.ADDON_FUNCTIONAL_PART.get(),
                gregtech.content.blockentity.machine.AddonFunctionalPartBlockEntity::fluidCapability);
    }
}
