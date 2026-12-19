package gregtech.platform.neoforge.registry;

import gregtech.GregTechConfig;
import gregtech.bootstrap.PlatformBootstrap;
import gregtech.content.blockentity.GTBlockEntity;
import gregtech.content.recipe.NeoRecipeSerializers;
import gregtech.content.registry.*;
import gregtech.content.transport.fluid.FluidTransportRegistries;
import gregtech.network.MachinePayloads;
import gregtech.platform.neoforge.enchantment.GTEnchantmentEffectTypes;
import gregtech.platform.neoforge.energy.EngineCapabilities;
import gregtech.platform.neoforge.energy.LaserCapabilities;
import gregtech.platform.neoforge.fluid.FluidCapabilities;
import gregtech.platform.neoforge.fluid.FluidRegistries;
import gregtech.platform.neoforge.machine.BasicMachineRegistries;
import gregtech.platform.neoforge.smeltery.SmelteryItemCapabilities;
import gregtech.platform.neoforge.smeltery.SmelteryRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

public final class NeoContent implements PlatformBootstrap {
    private final ModContainer container;

    public NeoContent(ModContainer container) {
        this.container = container;
    }

    @Override
    public void bind() {
        GregTechConfig.prepareDirectory(FMLPaths.CONFIGDIR.get());
        container.registerConfig(ModConfig.Type.COMMON, GregTechConfig.SPEC, GregTechConfig.COMMON_FILE);
        container.registerConfig(ModConfig.Type.CLIENT, GregTechConfig.CLIENT_SPEC, GregTechConfig.CLIENT_FILE);
    }

    @Override
    public void blocks(ContentRegistrar registrar) {
        FluidRegistries.register(registrar);
        GTSpecialOreBlocks.registerAll(registrar);
        GTPlants.registerAll(registrar);
        GTBlackSands.initialize(registrar);
        GTGrassSoils.initialize(registrar);
        GTRemainingDecor.initialize(registrar);
    }

    @Override
    public void remainingBlocks(ContentRegistrar registrar) {
        // Last: fills the icon ids no earlier family claimed, so it must follow every block family.
        GTRemainingIconBlocks.initialize(registrar);
    }

    @Override
    public void queueRecipes() {
        NeoRecipeSerializers.queue();
    }

    @Override
    public void submit(IEventBus bus) {
        GTEnchantmentEffectTypes.submit(bus);
        GTFluidComponents.TYPES.register(bus);
        GTRadiationProtection.MATERIALS.register(bus);
        NeoRecipeSerializers.submit(bus);
        bus.addListener(MachinePayloads::register);
        bus.addListener(NeoContent::capabilities);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        BasicMachineRegistries.capabilities(event);
        SmelteryRegistries.capabilities(event);
        GTEnergyNodes.capabilities(event);
        FluidTransportRegistries.capabilities(event);
        EngineCapabilities.register(event);
        LaserCapabilities.capabilities(event);
        FluidCapabilities.register(event);
        SmelteryItemCapabilities.register(event);
        registerGTBlockEntity(event, GTBlockEntities.BOOKSHELF.get());
        registerGTBlockEntity(event, GTBlockEntities.ADVANCED_CRAFTING_TABLE.get());
        registerGTBlockEntity(event, GTBlockEntities.CHARGING_CRAFTING_TABLE.get());
        registerGTBlockEntity(event, GTBlockEntities.METAL_CHEST.get());
        registerGTBlockEntity(event, GTBlockEntities.MASS_STORAGE.get());
        registerGTBlockEntity(event, GTBlockEntities.LOGISTICS_MASS_STORAGE.get());
        registerGTBlockEntity(event, GTBlockEntities.LONG_DIST_ENDPOINT.get());
        registerGTBlockEntity(event, GTBlockEntities.DUNGEON_PORTAL.get());
        registerGTBlockEntity(event, GTBlockEntities.ZPM_DISCHARGER.get());
        registerGTBlockEntity(event, GTBlockEntities.DUST_FUNNEL.get());
        registerGTBlockEntity(event, GTBlockEntities.SAP_BAG.get());
        registerGTBlockEntity(event, GTBlockEntities.ENDER_GARBAGE_DUMP.get());
        registerGTBlockEntity(event, GTBlockEntities.PROCESSING_TOOL.get());
        registerGTBlockEntity(event, GTBlockEntities.MANUAL_TOOL.get());
        registerGTBlockEntity(event, GTBlockEntities.MATERIAL_ANVIL.get());
        registerGTBlockEntity(event, GTBlockEntities.EXTENDER.get());
        registerGTBlockEntity(event, GTBlockEntities.FILTER.get());
        registerGTBlockEntity(event, GTBlockEntities.USB_SWITCH.get());
        registerGTBlockEntity(event, GTBlockEntities.ENDER_GARBAGE.get());
        registerGTBlockEntity(event, GTBlockEntities.DRAWER_QUAD.get());
        registerGTBlockEntity(event, GTBlockEntities.BOTTLE_CRATE.get());
        registerGTBlockEntity(event, GTBlockEntities.PORTABLE_CONTAINER.get());
        registerGTBlockEntity(event, GTBlockEntities.BUMBLIARY.get());
        registerGTBlockEntity(event, GTBlockEntities.HOPPER.get());
        registerGTBlockEntity(event, GTBlockEntities.QUEUE_HOPPER.get());
        registerGTBlockEntity(event, GTBlockEntities.FLUID_PIPE.get());
        registerGTBlockEntity(event, GTBlockEntities.ITEM_PIPE.get());
    }

    static <BE extends BlockEntity> void registerGTBlockEntity(
            RegisterCapabilitiesEvent event, BlockEntityType<BE> type) {
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                type,
                (be, side) -> be instanceof GTBlockEntity gt ? gt.resolveItemCapability(side) : null);
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                type,
                (be, side) -> be instanceof GTBlockEntity gt ? gt.resolveFluidCapability(side) : null);
        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                type,
                (be, side) -> be instanceof GTBlockEntity gt ? gt.resolveEnergyCapability(side) : null);
    }
}
