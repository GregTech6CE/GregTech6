package gregtech.platform.neoforge;

import gregtech.GregTechConfig;
import gregtech.bootstrap.BootDump;
import gregtech.bootstrap.ContentRegistration;
import gregtech.bootstrap.PlatformBootstrap;
import gregtech.bootstrap.SharedRegisters;
import gregtech.content.data.*;
import gregtech.content.recipe.NeoRecipeSerializers;
import gregtech.content.recipe.RecipePublication;
import gregtech.content.recipe.RuntimeCraftingContributions;
import gregtech.content.registry.*;
import gregtech.platform.neoforge.enchantment.GTEnchantmentEffectTypes;
import gregtech.platform.neoforge.fluid.FluidRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLPaths;

/**
 * NeoForge startup adapter: the NeoForge-only content families, the one register submission point,
 * and the loader steps the shared orchestrator calls.
 */
public final class NeoPlatform implements PlatformBootstrap, ContentRegistration.PlatformContent {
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
    public void registerPlatformCompositions() {
        GTSpecialOreBlocks.registerCompositions();
        GTBlackSands.registerCompositions();
    }

    @Override
    public RecipePublication.Contribution runtimeCrafting() {
        return RuntimeCraftingContributions.contribution();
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
        NeoCapabilities.register(bus);
    }
}
