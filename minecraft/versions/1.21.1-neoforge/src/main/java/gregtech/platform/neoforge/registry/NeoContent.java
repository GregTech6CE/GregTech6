package gregtech.platform.neoforge.registry;

import gregtech.GregTechConfig;
import gregtech.bootstrap.PlatformBootstrap;
import gregtech.bridge.blockentity.GTBlockEntity;
import gregtech.bridge.platform.ModBus;
import gregtech.content.registry.*;
import gregtech.network.PacketTransport;
import gregtech.platform.neoforge.enchantment.GTEnchantmentEffectTypes;
import gregtech.platform.neoforge.fluid.FluidCapabilities;
import gregtech.platform.neoforge.fluid.FluidRegistries;
import gregtech.platform.neoforge.network.MachinePayloads;
import gregtech.platform.neoforge.recipe.NeoRecipeSerializers;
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
        PacketTransport.bind(MachinePayloads.transport());
        SpecialOreBlocks.bind(GTSpecialOreBlocks::all);
        GregTechConfig.prepareDirectory(FMLPaths.CONFIGDIR.get());
        container.registerConfig(ModConfig.Type.COMMON, GregTechConfig.SPEC.nativeSpec(), GregTechConfig.COMMON_FILE);
        container.registerConfig(
                ModConfig.Type.CLIENT, GregTechConfig.CLIENT_SPEC.nativeSpec(), GregTechConfig.CLIENT_FILE);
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
    public void submit(ModBus bus) {
        IEventBus raw = bus.raw();
        GTEnchantmentEffectTypes.submit(raw);
        GTFluidComponents.TYPES.register(raw);
        NeoRecipeSerializers.submit(raw);
        raw.addListener(MachinePayloads::register);
        raw.addListener(NeoContent::capabilities);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        for (BlockEntityType<?> type : GTBlockEntities.allTypes()) {
            registerGTBlockEntity(event, type);
        }
        FluidCapabilities.register(event);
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
