package gregtech.client;

import gregtech.content.material.Materials;
import gregtech.content.registry.AddonPipeRegistration;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTFluidPipes;
import gregtech.content.registry.GTHoppers;
import gregtech.content.registry.GTItemPipes;
import gregtech.content.registry.GTRelaysFilters;
import gregtech.content.registry.GTTanks;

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
        renderers.blockEntity(GTBlockEntities.ITEM_PIPE.get(), ItemPipeCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.LOGISTICS_CORE.get(), LogisticsCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.MULTIBLOCK_PORT.get(), LogisticsCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.LOGISTICS_WIRE.get(), LogisticsCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.EXTENDER.get(), ExtenderCoverRenderer::new);
        renderers.blockEntity(GTBlockEntities.SENSOR.get(), SensorRenderer::new);
    }
}
