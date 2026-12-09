package gregtech.platform.neoforge;

import com.mojang.logging.LogUtils;
import gregtech.GregTechConfig;
import gregtech.bootstrap.BootDump;
import gregtech.bootstrap.ContentRegistration;
import gregtech.bootstrap.PlatformBootstrap;
import gregtech.bootstrap.SharedRegisters;
import gregtech.content.data.*;
import gregtech.content.material.MaterialItemCompositions;
import gregtech.content.recipe.GTBumbleBeeRecipes;
import gregtech.content.recipe.NeoRecipeSerializers;
import gregtech.content.registry.*;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.MachineWorkCost;
import gregtech.platform.neoforge.enchantment.GTEnchantmentEffectTypes;
import gregtech.platform.neoforge.fluid.FluidRegistries;
import gregtech.platform.neoforge.machine.BasicMachineRegistries;
import gregtech.platform.neoforge.smeltery.SmelteryRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

/**
 * NeoForge startup adapter: the NeoForge-only content families, the one register submission point,
 * and the loader steps the shared orchestrator calls.
 */
public final class NeoPlatform implements PlatformBootstrap, ContentRegistration.PlatformContent {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final IEventBus bus;
    private final ModContainer modContainer;

    public NeoPlatform(IEventBus bus, ModContainer modContainer) {
        this.bus = bus;
        this.modContainer = modContainer;
        BootDump.install();
    }

    @Override
    public java.nio.file.Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public void registerConfigs() {
        modContainer.registerConfig(ModConfig.Type.COMMON, GregTechConfig.SPEC, GregTechConfig.COMMON_FILE);
        modContainer.registerConfig(ModConfig.Type.CLIENT, GregTechConfig.CLIENT_SPEC, GregTechConfig.CLIENT_FILE);
    }

    @Override
    public void registerNetwork() {
        bus.addListener(gregtech.network.MachinePayloads::register);
    }

    @Override
    public ContentRegistration.PlatformContent content() {
        return this;
    }

    @Override
    public void queuePlatformRegistries() {
        NeoRecipeSerializers.queue();
    }

    @Override
    public void linkMaterials() {
        GTSpecialOreBlocks.registerCompositions();
        GTBlackSands.registerCompositions();
        MaterialItemCompositions.registerVanillaBindings();
        MaterialItemCompositions.registerCommon();
        gregtech.engine.material.MaterialFormContent.publish();
        GTBumbleBeeRecipes.register();
        LOGGER.info("[gregtech] Native bumblebee scanning display rows: {}", GTBumbleBeeRecipes.registerDisplayRows());
        GTMaterialRegistry.postInit();
    }

    @Override
    public void verify() {
        MachineWorkCost.Cost cost = MachineWorkCost.calculate(8, 20, 1, false, 10_000, 8, 32, false);
        if (cost == null || cost.minimumPower() != 8 || cost.totalWork() != 160) {
            throw new IllegalStateException("GT6 shared machine work accounting failed to initialize");
        }
        LOGGER.info(
                "GregTech shared core initialized: minimumPower={}, totalWork={}",
                cost.minimumPower(),
                cost.totalWork());
    }

    @Override
    public void blocks(ContentRegistrar registrar) {
        ContentRegistration.platformFamily(registrar, "FluidRegistries", FluidRegistries::register);
        ContentRegistration.platformFamily(registrar, "GTSpecialOreBlocks", GTSpecialOreBlocks::registerAll);
        ContentRegistration.platformFamily(registrar, "GTPlants", GTPlants::registerAll);
        ContentRegistration.platformFamily(registrar, "GTBlackSands", GTBlackSands::initialize);
        ContentRegistration.platformFamily(registrar, "GTGrassSoils", GTGrassSoils::initialize);
        ContentRegistration.platformFamily(registrar, "GTRemainingDecor", GTRemainingDecor::initialize);
    }

    @Override
    public void machines(ContentRegistrar registrar) {
        // Last: fills the icon ids no earlier family claimed, so it must follow every block family.
        ContentRegistration.platformFamily(registrar, "GTRemainingIconBlocks", GTRemainingIconBlocks::initialize);
    }

    @Override
    public java.util.Set<String> families() {
        return java.util.Set.of(
                "FluidRegistries",
                "GTSpecialOreBlocks",
                "GTPlants",
                "GTBlackSands",
                "GTGrassSoils",
                "GTRemainingDecor",
                "GTRemainingIconBlocks");
    }

    @Override
    public void submit() {
        SharedRegisters.submit(bus);
        NeoRecipeSerializers.submit(bus);
        GTEnchantmentEffectTypes.submit(bus);
        BasicMachineRegistries.submit(bus);
        SmelteryRegistries.submit(bus);
    }
}
