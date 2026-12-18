package gregtech.client;

import gregtech.client.gui.BumbliaryScreen;
import gregtech.content.block.misc.PanelBlock;
import gregtech.content.block.plant.BushBlock;
import gregtech.content.block.tool.CrankBlock;
import gregtech.content.block.tool.FluidAttachmentBlock;
import gregtech.content.block.tool.PortableContainerBlock;
import gregtech.content.item.PortableFluidContainerItem;
import gregtech.content.plant.BedrockFlowers;
import gregtech.content.registry.GTBars;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTBumbleBlocks;
import gregtech.content.registry.GTBushes;
import gregtech.content.registry.GTDungeonBlocks;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTManualStations;
import gregtech.content.registry.GTMenuTypes;
import gregtech.content.registry.GTSandwich;
import gregtech.content.registry.GTSpikes;
import gregtech.content.registry.GTToolBlocks;
import gregtech.platform.Mc;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** Shared client registration for world flora, food, decorative blocks, tools, and manual stations. */
public final class WorldToolClientRegistration {
    private WorldToolClientRegistration() {}

    public static void registerBlockColors(ClientRegistrar.BlockColors colors) {
        colors.register(
                (state, level, pos, tint) ->
                        ((BushBlock) state.getBlock()).tintColour(tint, state.getValue(BushBlock.STAGE)),
                GTBushes.allBlocks());
        for (var holder : List.of(GTBumbleBlocks.BUMBLIARY, GTBumbleBlocks.ADVANCED_BUMBLIARY)) {
            var block = holder.get();
            colors.registerRgb(block.tintRgb(), block);
        }
        if (GTManualStations.CRANK != null && GTManualStations.CRANK.isPresent()) {
            colors.registerRgb(CrankBlock.tintRgb(), GTManualStations.CRANK.get());
        }
        for (var holder : GTManualStations.ROPES)
            colors.registerRgb(holder.get().tintRgb(), holder.get());
        for (var holder : GTManualStations.SCAFFOLDS)
            colors.registerRgb(holder.get().tintRgb(), holder.get());
        for (var holder : GTManualStations.SHAPED)
            colors.registerRgb(holder.get().tintRgb(), holder.get());
        for (var holder : GTManualStations.VESSELS)
            colors.registerRgb(holder.get().tintRgb(), holder.get());
        for (var holder : GTManualStations.ANVILS)
            colors.registerRgb(holder.get().tintRgb(), holder.get());
        for (var holder : GTManualStations.MANUAL) {
            var block = holder.get();
            colors.register((state, level, pos, layer) -> block.tint(layer), block);
        }
        for (var holder : GTToolBlocks.explosives()) {
            var block = holder.get();
            colors.registerRgb(block.tintRgb(), block);
        }
        for (var holder : GTBars.all()) {
            var block = holder.get();
            colors.registerRgb(block.tintRgb(), block);
        }
        for (var holder : GTSpikes.all()) {
            var block = holder.get();
            colors.registerRgb(block.materialTint(), block);
        }
        for (Block block : Mc.blocks()) {
            if (block instanceof PortableContainerBlock container) {
                colors.registerRgb(container.spec().material().getColor(), block);
            } else if (block instanceof FluidAttachmentBlock attachment) {
                colors.registerRgb(attachment.spec().material().getColor(), block);
            } else if (block instanceof PanelBlock panel) {
                colors.registerRgb(panel.tintRgb(), block);
            }
        }
        SurfaceRockModels.colors(colors);
        SurfaceTwigModels.colors(colors);
    }

    public static void registerItemColors(ClientRegistrar.ItemColors colors) {
        Item[] bushItems =
                Arrays.stream(GTBushes.allBlocks()).map(Block::asItem).toArray(Item[]::new);
        colors.registerRgb(
                (stack, tint) -> ((BushBlock) ((BlockItem) stack.getItem()).getBlock()).inventoryColour(tint),
                bushItems);
        for (var holder : List.of(GTBumbleBlocks.BUMBLIARY, GTBumbleBlocks.ADVANCED_BUMBLIARY)) {
            var block = holder.get();
            colors.registerRgb(block.tintRgb(), block);
        }
        if (GTManualStations.CRANK != null && GTManualStations.CRANK.isPresent()) {
            colors.registerRgb(CrankBlock.tintRgb(), GTManualStations.CRANK.get());
        }
        for (var holder : GTManualStations.ROPES)
            colors.registerRgb(holder.get().tintRgb(), holder.get());
        for (var holder : GTManualStations.SCAFFOLDS)
            colors.registerRgb(holder.get().tintRgb(), holder.get());
        for (var holder : GTManualStations.SHAPED)
            colors.registerRgb(holder.get().tintRgb(), holder.get());
        for (var holder : GTManualStations.VESSELS)
            colors.registerRgb(holder.get().tintRgb(), holder.get());
        for (var holder : GTManualStations.ANVILS)
            colors.registerRgb(holder.get().tintRgb(), holder.get());
        for (var holder : GTManualStations.MANUAL) {
            var block = holder.get();
            colors.registerRgb((stack, layer) -> block.tint(layer), block);
        }
        for (var holder : GTElectricItems.tools()) {
            var tool = holder.get();
            colors.registerRgb(tool::tint, tool);
        }
        for (var holder : GTToolBlocks.explosives()) {
            var block = holder.get();
            colors.registerRgb(block.tintRgb(), block);
        }
        for (var holder : GTBars.all()) {
            var block = holder.get();
            colors.registerRgb(block.tintRgb(), block);
        }
        for (var holder : GTSpikes.all()) {
            var block = holder.get();
            colors.registerRgb(block.materialTint(), block);
        }
        for (Item item : Mc.items()) {
            if (item instanceof PortableFluidContainerItem container) {
                colors.registerRgb(container.spec().material().getColor(), item);
            } else if (item instanceof BlockItem blockItem) {
                Block block = blockItem.getBlock();
                if (block instanceof FluidAttachmentBlock attachment) {
                    colors.registerRgb(attachment.spec().material().getColor(), item);
                } else if (block instanceof PanelBlock panel) {
                    colors.registerRgb(panel.tintRgb(), item);
                }
            }
        }
    }

    public static void registerRenderers(ClientRegistrar.Renderers renderers) {
        renderers.blockEntity(GTBlockEntities.PORTABLE_CONTAINER.get(), CapsuleCellRenderer::new);
        renderers.blockEntity(GTBlockEntities.PROCESSING_TOOL.get(), ProcessingToolRenderer::new);
        renderers.blockEntity(GTBlockEntities.MATERIAL_ANVIL.get(), MaterialAnvilRenderer::new);
        renderers.blockEntity(GTBlockEntities.SANDWICH_BLOCK.get(), SandwichRenderer::new);
    }

    public static void registerScreens(ClientRegistrar.Screens screens) {
        screens.register(GTMenuTypes.BUMBLIARY.get(), BumbliaryScreen::new);
        screens.register(GTMenuTypes.ADVANCED_BUMBLIARY.get(), BumbliaryScreen::new);
    }

    public static void registerExtensions(ClientRegistrar.Extensions extensions) {
        extensions.itemRenderer(SandwichItemRenderer::instance, GTSandwich.SANDWICH_BLOCK.get());
    }

    public static void clientSetup(ClientRegistrar.ClientSetup setup) {
        for (var flower : BedrockFlowers.ALL) {
            setup.renderLayer(GTDungeonBlocks.pottedFlower(flower.id()), RenderType.cutout());
        }
    }
}
