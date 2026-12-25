package gregtech.client;

import com.mojang.logging.LogUtils;
import gregtech.api.material.MaterialTextureSet;
import gregtech.bridge.client.BakedModelMap;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.energy.AxleBlock;
import gregtech.content.block.energy.ElectricWireBlock;
import gregtech.content.registry.AddonPipeRegistration;
import gregtech.content.registry.GTAxles;
import gregtech.content.registry.GTFluidPipes;
import gregtech.content.registry.GTItemPipes;
import gregtech.content.registry.GTSignalWires;
import gregtech.content.registry.GTWires;
import gregtech.content.transport.pipe.fluid.FluidPipeBlock;
import gregtech.content.transport.pipe.item.ItemPipeBlock;
import gregtech.engine.energy.WireSpec;
import gregtech.engine.machine.ItemPipeSpec;
import gregtech.engine.machine.PipeSpec;
import gregtech.engine.mod.GregTechIdentity;
import java.util.Locale;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;

/**
 * Replaces every pipe, wire, cable, and axle blockstate variant with dynamic connection models
 * ({@link PipeWireBakedModel} / {@link AxleBakedModel}) and wraps their inventory items with
 * standard block-item display transforms.
 */
public final class PipeWireClientModels {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation RESTRICTOR_TEX = Mc.gregtechId("block/iconsets/pipe_restrictor");
    private static final ResourceLocation SIGNAL_INSULATION_TEX = Mc.gregtechId("block/iconsets/insulation_full");

    private PipeWireClientModels() {}

    public static void onModifyBakingResult(BakedModelMap models) {
        int replaced = 0;

        for (var entry : GTFluidPipes.all()) {
            if (!entry.isPresent()) continue;
            replaced += replaceFluidPipe(models, entry.get());
        }
        for (var block : AddonPipeRegistration.fluidBlocks()) {
            replaced += replaceFluidPipe(models, block);
        }

        for (var entry : GTItemPipes.all()) {
            if (!entry.isPresent()) continue;
            replaced += replaceItemPipe(models, entry.get());
        }
        for (var block : AddonPipeRegistration.itemBlocks()) {
            replaced += replaceItemPipe(models, block);
        }

        ResourceLocation wireTex = BlockMaterialIcons.resolveTexture(MaterialTextureSet.METALLIC, "wire");
        ResourceLocation rubberTex = BlockMaterialIcons.resolveTexture(MaterialTextureSet.RUBBER, "pipeside");

        for (var entry : GTWires.all()) {
            if (!entry.isPresent()) continue;
            ElectricWireBlock block = entry.get();
            WireSpec spec = block.spec();
            double half = spec.halfThickness();
            double ring = Math.max(1.0, Math.min(2.0, half / 4.0));
            PipeWireBakedModel model = spec.insulated()
                    ? new PipeWireBakedModel(half, rubberTex, 1, wireTex, 0, ring, null)
                    : new PipeWireBakedModel(half, wireTex, 0, wireTex, 0, 0, null);
            replaced += replace(models, block, model);
        }

        for (var entry : GTSignalWires.all()) {
            var block = entry.get();
            PipeWireBakedModel model = block.insulated()
                    ? new PipeWireBakedModel(2, SIGNAL_INSULATION_TEX, 1, wireTex, 0, 1, null)
                    : new PipeWireBakedModel(1, wireTex, 0, wireTex, 0, 0, null);
            replaced += replace(models, block, model);
        }

        for (var entry : GTAxles.all()) {
            if (!entry.isPresent()) continue;
            AxleBlock block = entry.get();
            replaced += replace(models, block, new AxleBakedModel(block.spec().halfThickness()));
        }

        LOGGER.info(
                "[{}] Dynamic pipe/wire models: {} state variants replaced",
                GregTechIdentity.REGISTRY_NAMESPACE,
                replaced);
    }

    private static int replaceFluidPipe(BakedModelMap models, FluidPipeBlock block) {
        PipeSpec spec = block.spec();
        MaterialTextureSet set = MaterialIcons.resolveTextureSet(spec.material());
        double half = Math.max(1.0, spec.diameter() * 8.0);
        ResourceLocation side = BlockMaterialIcons.resolveTexture(set, "pipeside");
        ResourceLocation end = BlockMaterialIcons.resolveTexture(
                set, "pipe" + spec.size().name().toLowerCase(Locale.ROOT));
        return replace(models, block, new PipeWireBakedModel(half, side, 0, end, 0, 0, null));
    }

    private static int replaceItemPipe(BakedModelMap models, ItemPipeBlock block) {
        ItemPipeSpec spec = block.spec();
        MaterialTextureSet set = MaterialIcons.resolveTextureSet(spec.material());
        double half = Math.max(1.0, spec.diameter() * 8.0);
        String sizeName = spec.size().name().toLowerCase(Locale.ROOT).replace("restrictive_", "");
        ResourceLocation side = BlockMaterialIcons.resolveTexture(set, "pipeside");
        ResourceLocation end = BlockMaterialIcons.resolveTexture(set, "pipe" + sizeName);
        ResourceLocation overlay = spec.restrictive() ? RESTRICTOR_TEX : null;
        return replace(models, block, new PipeWireBakedModel(half, side, 0, end, 0, 0, overlay));
    }

    private static int replace(BakedModelMap models, Block block, BakedModel model) {
        if (Mc.blockId(block) == null) return 0;
        BlockItemClientModels.alias(models, block, model, BlockItemClientModels.asBlockItem(model));
        return block.getStateDefinition().getPossibleStates().size();
    }
}
