package gregtech.client;

import com.mojang.logging.LogUtils;
import gregtech.bridge.client.BakedModelMap;
import gregtech.engine.mod.GregTechIdentity;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/**
 * Single shared orchestration point for every client model pass.
 *
 * <p>Block-item transforms are captured first, every NORMAL map mutator follows, then the LOW
 * portable-fluid pass, and finally the LOWEST alpha pass, which rebuilds the tool resolver before
 * installing the saved-state item models. Nothing here may be wrapped in {@code SetupOnce}: F3+T
 * and resource-pack reloads repeat the whole bake.
 */
public final class ClientModelBootstrap {
    private static final Logger LOGGER = LogUtils.getLogger();

    private ClientModelBootstrap() {}

    public static void registerAdditional(Consumer<ResourceLocation> registrar) {
        CrucibleClientModels.registerSharedModels(registrar);
        FluidItemClientModels.registerSharedModels(registrar);
        GTToolModel.registerIconsetModels(registrar);
        MachineBlockClientModels.registerSharedModels(registrar);
        MaterialBlockClientModels.registerSharedModels(registrar);
        MaterialClientModels.registerSharedModels(registrar);
        OreClientModels.registerTemplate(registrar);
        SurfaceRockModels.register(registrar);
        SmelteryClientModels.registerSharedModels(registrar);
        StoneBlockClientModels.registerSharedModels(registrar);
        HopperClientModels.registerSharedModels(registrar);
        PartDesignClientModels.register(registrar);
    }

    public static void modifyBakingResult(BakedModelMap models) {
        // Every bake owns new transforms; capture once before any handler reads them.
        BlockItemModelHelper.captureFromVanillaBlockItem(models);
        MachineBlockClientModels.onModifyBakingResult(models);
        MaterialBlockClientModels.onModifyBakingResult(models);
        MaterialClientModels.onModifyBakingResult(models);
        OreClientModels.onModifyBakingResult(models);
        StoneBlockClientModels.onModifyBakingResult(models);
        SmelteryClientModels.onModifyBakingResult(models);
        CrucibleClientModels.onModifyBakingResult(models);
        CreativeTabIconClientModels.onModifyBakingResult(models);
        GTToolModel.onModifyBakingResult(models);
        FluidItemClientModels.onModifyBakingResult(models);
        FluidSpringClient.models(models);
        SurfaceRockModels.bake(models);
        SurfaceTwigModels.bake(models);
        GearboxClientModels.onModifyBakingResult(models);
        HopperClientModels.onModifyBakingResult(models);
        PartDesignClientModels.bake(models);
        PipeWireClientModels.onModifyBakingResult(models);
        LOGGER.info("[{}] Client model bootstrap: NORMAL baking pass", GregTechIdentity.REGISTRY_NAMESPACE);
    }

    public static void modifyBakingResultLow(BakedModelMap models) {
        PortableFluidItemModels.models(models);
    }

    public static void modifyBakingResultLowest(BakedModelMap models) {
        ConfiguredAlphaModels.models(models);
        BottleCrateItemRenderer.models(models);
        SavedBlockItemModels.models(models);
    }
}
