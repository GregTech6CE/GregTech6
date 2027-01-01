package gregtech.client;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.platform.ModelValues;
import gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity;
import gregtech.content.cover.MachineCoverSpec;
import gregtech.content.material.Materials;
import gregtech.content.registry.AddonPipeRegistration;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTFluidPipes;
import gregtech.content.registry.GTHoppers;
import gregtech.content.registry.GTItemPipes;
import gregtech.content.registry.GTRelaysFilters;
import gregtech.content.registry.GTTanks;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.CreativeFluidTankTint;
import gregtech.engine.fluid.FluidAmount;
import java.util.List;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;

/** Shared client registration for pipes, tanks, hoppers, logistics nodes, filters, and sensors. */
public final class LogisticsClientRegistration {
    private LogisticsClientRegistration() {}

    public static void registerBlockColors(ClientRegistrar.BlockColors colors) {
        for (var holder : GTFluidPipes.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        for (var block : AddonPipeRegistration.fluidBlocks()) {
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        for (var holder : GTTanks.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        if (GTTanks.CREATIVE_FLUID_TANK != null && GTTanks.CREATIVE_FLUID_TANK.isPresent()) {
            colors.register(
                    (state, level, pos, layer) -> {
                        if (layer != 0) return 0xFFFFFF;
                        FluidAmount fluid = ModelValues.get(level, pos, CreativeFluidTankBlockEntity.MODEL_FLUID);
                        if (fluid == null
                                && level != null
                                && pos != null
                                && level.getBlockEntity(pos) instanceof CreativeFluidTankBlockEntity tank) {
                            fluid = tank.lockedFluid();
                        }
                        return creativeTankTint(fluid);
                    },
                    GTTanks.CREATIVE_FLUID_TANK.get());
        }
        for (var holder : GTItemPipes.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        for (var block : AddonPipeRegistration.itemBlocks()) {
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        for (var holder : GTHoppers.hoppers()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        for (var holder : GTHoppers.queues()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        int filterTint = Materials.SteelGalvanized.getColor();
        for (var holder : GTRelaysFilters.FILTERS) {
            colors.registerRgb(filterTint, holder.get());
        }
        for (var holder : GTRelaysFilters.EXTENDERS) {
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
    }

    public static void registerItemColors(ClientRegistrar.ItemColors colors) {
        for (var holder : GTFluidPipes.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        for (var block : AddonPipeRegistration.fluidBlocks()) {
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        for (var holder : GTTanks.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        if (GTTanks.CREATIVE_FLUID_TANK != null && GTTanks.CREATIVE_FLUID_TANK.isPresent()) {
            colors.registerRgb(
                    (stack, layer) ->
                            layer == 0 ? creativeTankTint(CreativeFluidTankData.readCurrent(stack)) : 0xFFFFFF,
                    GTTanks.CREATIVE_FLUID_TANK.get());
        }
        for (var holder : GTItemPipes.all()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        for (var block : AddonPipeRegistration.itemBlocks()) {
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        for (var holder : GTHoppers.hoppers()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        for (var holder : GTHoppers.queues()) {
            if (!holder.isPresent()) continue;
            var block = holder.get();
            colors.registerRgb(block.spec().tintRgb(), block);
        }
        int filterTint = Materials.SteelGalvanized.getColor();
        for (var holder : GTRelaysFilters.FILTERS) {
            colors.registerRgb(filterTint, holder.get());
        }
        for (var holder : GTRelaysFilters.EXTENDERS) {
            var block = holder.get();
            colors.registerRgb(block.spec().material().getColor(), block);
        }
    }

    public static void registerRenderers(ClientRegistrar.Renderers renderers) {
        renderers.blockEntity(GTBlockEntities.FLUID_PIPE.get(), PipeCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.TANK.get(), TankCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.CREATIVE_FLUID_TANK.get(), TankCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.ITEM_PIPE.get(), ItemPipeCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.LOGISTICS_CORE.get(), LogisticsCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.MULTIBLOCK_PORT.get(), LogisticsCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.LOGISTICS_WIRE.get(), LogisticsCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.EXTENDER.get(), ExtenderCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.AUTO_HAMMER.get(), AutoToolCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.AUTO_IGNITER.get(), AutoToolCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.SENSOR.get(), SensorRenderer::new);
    }

    public static void clientSetup(ClientRegistrar.ClientSetup setup) {
        ResourceLocation property = Mc.gregtechId("cover_inverted");
        setup.enqueueWork(() -> {
            for (String id : List.of("item_filter", "fluid_filter", "item_retriever_cover")) {
                var item = Mc.item(Mc.gregtechId(id));
                ItemProperties.register(
                        item, property, (stack, level, entity, seed) -> MachineCoverSpec.inverted(stack) ? 1.0F : 0.0F);
            }
        });
    }

    private static int creativeTankTint(FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return CreativeFluidTankTint.EMPTY_TINT;
        if (FluidAppearance.isRainbowFluid(fluid)) return 0xFFFFFF;
        return CreativeFluidTankTint.normalizeFluidTint(FluidAppearance.representativeTint(fluid));
    }
}
