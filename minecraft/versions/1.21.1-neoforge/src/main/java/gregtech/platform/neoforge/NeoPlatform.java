package gregtech.platform.neoforge;

import com.mojang.logging.LogUtils;
import gregtech.GregTechConfig;
import gregtech.bootstrap.BootDump;
import gregtech.bootstrap.ContentRegistration;
import gregtech.bootstrap.PlatformBootstrap;
import gregtech.bootstrap.PlatformInfo;
import gregtech.content.data.*;
import gregtech.content.material.MaterialItemCompositions;
import gregtech.content.recipe.GTBumbleBeeRecipes;
import gregtech.content.registry.*;
import gregtech.content.worldgen.GTFeatures;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.engine.recipe.MachineWorkCost;
import gregtech.platform.LoaderHooks;
import gregtech.platform.neoforge.enchantment.GTEnchantmentEffectTypes;
import gregtech.platform.neoforge.fluid.FluidRegistries;
import gregtech.platform.neoforge.machine.AddonSensorRegistration;
import gregtech.platform.neoforge.machine.BasicMachineRegistries;
import gregtech.platform.neoforge.smeltery.SmelteryRegistries;
import net.minecraft.SharedConstants;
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
    public PlatformInfo info() {
        return new PlatformInfo(
                LoaderHooks.loaderId(), SharedConstants.getCurrentVersion().getName());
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
    public void initializeDataHolders() {
        PrefixRegistry.ensurePrefixesLoaded();
        ModReferences.UNKNOWN.getClass();
    }

    @Override
    public ContentRegistration.PlatformContent content() {
        return this;
    }

    @Override
    public void queuePlatformRegistries() {}

    @Override
    public void linkMaterials() {
        GTSpecialOreBlocks.registerCompositions();
        GTBlackSands.registerCompositions();
        MaterialItemCompositions.registerVanillaBindings();
        MaterialItemCompositions.registerCommon();
        gregtech.engine.material.MaterialFormContent.publish();
        MachineRecipeMaps.bootstrap();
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
        FluidRegistries.register(registrar);
        GTSpecialOreBlocks.registerAll(registrar);
        GTPlants.registerAll(registrar);
        GTBlackSands.initialize(registrar);
        GTGrassSoils.initialize(registrar);
        GTSafes.initialize(registrar);
        GTCraftingTables.initialize(registrar);
        GTStorageContainers.initialize(registrar);
        GTRelaysFilters.initialize(registrar);
        GTManualStations.initialize(registrar);
        GTRemainingDecor.initialize(registrar);
        GTMetalChests.initialize(registrar);
        GTBumbleBlocks.initialize(registrar);
        GTSurfaceBlocks.initialize(registrar);
    }

    @Override
    public void machines(ContentRegistrar registrar) {
        GTToolBlocks.registerAll(registrar);
        AddonSensorRegistration.register(registrar);
        GTMassStorages.initialize(registrar);
        GTLogisticsWire.register(registrar);
        GTFluidPipes.registerAll(registrar);
        GTTanks.registerAll(registrar);
        GTBasicMachines.registerAll(registrar);
        SmelteryRegistries.register(registrar);
        GTHoppers.register(registrar);
        // Last: fills the icon ids no earlier family claimed, so it must follow every block family.
        GTRemainingIconBlocks.initialize(registrar);
    }

    @Override
    public void submit() {
        FluidRegistries.submit(bus);
        GTSounds.REGISTRY.register(bus);
        BasicMachineRegistries.submit(bus);
        SmelteryRegistries.submit(bus);
        GTEnchantmentEffectTypes.submit(bus);
        GTItems.ITEMS.register(bus);
        GTItems.registerAddonItems(bus);
        GTBlocks.BLOCKS.register(bus);
        GTBlocks.BLOCK_ITEMS.register(bus);
        GTBlocks.registerAddonBlocks(bus);
        GTBlockEntities.register(bus);
        GTMenuTypes.registerAll();
        GTMenuTypes.submit(bus);
        GTToolBlocks.submit(bus);
        GTEnergyNodes.submit(bus);
        GTItemPipes.submit(bus);
        GTRadiationProtection.MATERIALS.register(bus);
        GTCreativeTabs.TABS.register(bus);
        GTProjectiles.register(bus);
        GTFeatures.register(bus);
        gregtech.content.recipe.NeoRecipeSerializers.register(bus);
    }
}
