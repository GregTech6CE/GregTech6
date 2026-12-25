package gregtech.client;

import gregtech.bridge.platform.Mc;
import gregtech.client.gui.BumbliaryScreen;
import gregtech.content.block.inventory.UsbSwitchBlock;
import gregtech.content.block.misc.ColoredConstructionBlock;
import gregtech.content.block.misc.ColoredGlassBlock;
import gregtech.content.block.misc.ColoredGlassSlabBlock;
import gregtech.content.block.misc.ConcreteBlock;
import gregtech.content.block.misc.FixedConstructionColor;
import gregtech.content.block.misc.PanelBlock;
import gregtech.content.block.plant.BushBlock;
import gregtech.content.block.tool.CrankBlock;
import gregtech.content.block.tool.FluidAttachmentBlock;
import gregtech.content.block.tool.PortableContainerBlock;
import gregtech.content.block.wood.WoodSpecies;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.PanelItemView;
import gregtech.content.item.PortableFluidContainerItem;
import gregtech.content.item.WoodenBucketItem;
import gregtech.content.material.Materials;
import gregtech.content.plant.BedrockFlowers;
import gregtech.content.registry.GTBars;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTBumbleBlocks;
import gregtech.content.registry.GTBushes;
import gregtech.content.registry.GTConstructionBlocks;
import gregtech.content.registry.GTDungeonBlocks;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTManualStations;
import gregtech.content.registry.GTMenuTypes;
import gregtech.content.registry.GTMultiItems;
import gregtech.content.registry.GTSandwich;
import gregtech.content.registry.GTSpikes;
import gregtech.content.registry.GTToolBlocks;
import gregtech.content.registry.GTToolItems;
import gregtech.content.registry.GTWoods;
import gregtech.content.registry.RegisteredBlock;
import gregtech.content.tool.AutomaticToolRules;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.engine.tool.WoodenBucketVisuals;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Shared client registration for world flora, food, decorative blocks, tools, and manual stations. */
public final class WorldToolClientRegistration {
    private static final int[] RAINBOW_LEAVES_COLORS = {
        0xff0000, 0xff4000, 0xff8000, 0xffc000, 0xffff00, 0xc0ff00,
        0x80ff00, 0x40ff00, 0x00ff00, 0x00ff40, 0x00ff80, 0x00ffc0,
        0x00ffff, 0x00c0ff, 0x0080ff, 0x0040ff, 0x0000ff, 0x4000ff,
        0x8000ff, 0xc000ff, 0xff00ff, 0xff00c0, 0xff0080, 0xff0040
    };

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
        for (Block block : automaticToolBlocks()) {
            colors.registerRgb(automaticToolRgb(block), block);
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
        Block[] construction = constructionBlocks();
        colors.register(
                (state, level, pos, layer) ->
                        layer == 0 ? ConcreteBlock.tint(FixedConstructionColor.colorOf(state)) : 0xFFFFFF,
                construction);
        colors.register(
                (state, level, pos, tint) -> tint == 0 ? rainbowLeavesColor(pos) : 0xFFFFFF,
                GTWoods.leaves(WoodSpecies.RAINBOWOOD));
        Block opaqueRainbow = opaqueRainbowLeaves();
        if (opaqueRainbow != null) {
            colors.register((state, level, pos, tint) -> tint == 0 ? rainbowLeavesColor(pos) : 0xFFFFFF, opaqueRainbow);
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
        for (Block block : automaticToolBlocks()) {
            colors.registerRgb(automaticToolRgb(block), block);
        }
        registerGtToolItemColors(colors);
        for (var holder : GTElectricItems.all()) {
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
            } else if (item instanceof PanelItemView panelItem) {
                // Covers both decorative PanelItem and PanelBlockItem without duplicating tint registration.
                colors.registerRgb(panelItem.panelSpec().tint(), item);
            } else if (item instanceof BlockItem blockItem) {
                Block block = blockItem.getBlock();
                if (block instanceof FluidAttachmentBlock attachment) {
                    colors.registerRgb(attachment.spec().material().getColor(), item);
                } else if (block instanceof PanelBlock panel) {
                    colors.registerRgb(panel.tintRgb(), item);
                }
            }
        }
        Item[] constructionItems =
                Arrays.stream(constructionBlocks()).map(Block::asItem).toArray(Item[]::new);
        colors.registerRgb(
                (stack, layer) -> layer == 0 ? ConcreteBlock.tint(ColoredConstructionBlock.itemColor(stack)) : 0xFFFFFF,
                constructionItems);
        colors.registerRgb(
                (stack, tint) -> tint == 0 ? rainbowLeavesColor(null) : 0xFFFFFF,
                GTWoods.leaves(WoodSpecies.RAINBOWOOD));
        Block opaqueRainbow = opaqueRainbowLeaves();
        if (opaqueRainbow != null) {
            colors.registerRgb((stack, tint) -> tint == 0 ? rainbowLeavesColor(null) : 0xFFFFFF, opaqueRainbow);
        }
        Item[] woodenBuckets = GTMultiItems.all().stream()
                .map(reg -> reg.get())
                .filter(WoodenBucketItem.class::isInstance)
                .toArray(Item[]::new);
        if (woodenBuckets.length > 0) {
            colors.registerRgb(
                    (stack, layer) -> stack.getItem() instanceof WoodenBucketItem bucket
                            ? WoodenBucketVisuals.tintRgb(bucket.band(), bucket.content(), layer)
                            : 0xFFFFFF,
                    woodenBuckets);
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
        for (Block block : constructionBlocks()) {
            if (block instanceof ColoredGlassBlock || block instanceof ColoredGlassSlabBlock) {
                setup.renderLayer(block, ConfiguredAlphaModels.gtTranslucent());
            }
        }
        ResourceLocation compassFrame = Mc.gregtechId("compass_frame");
        setup.enqueueWork(() -> {
            for (String mode : List.of("north", "face", "spawn", "center", "death")) {
                ItemProperties.register(
                        Mc.item(Mc.gregtechId("compass_" + mode)), compassFrame, (stack, level, entity, seed) -> {
                            var player = Minecraft.getInstance().player;
                            if (player == null) return 0;
                            double yaw = player.getYRot();
                            double angle;
                            if (mode.equals("north")) {
                                angle = yaw + 180;
                            } else if (mode.equals("face")) {
                                angle = 180 - yaw;
                            } else {
                                BlockPos target = mode.equals("spawn")
                                        ? player.level().getSharedSpawnPos()
                                        : mode.equals("center")
                                                ? BlockPos.ZERO
                                                : player.getLastDeathLocation()
                                                        .filter(pos -> pos.dimension()
                                                                .equals(player.level()
                                                                        .dimension()))
                                                        .map(GlobalPos::pos)
                                                        .orElse(null);
                                if (target == null)
                                    return Math.floorMod(player.level().getGameTime(), 16);
                                double x = target.getX() + .5 - player.getX();
                                double z = target.getZ() + .5 - player.getZ();
                                if (x * x + z * z < 1)
                                    return Math.floorMod(player.level().getGameTime(), 16);
                                angle = yaw + 90 - Math.toDegrees(Math.atan2(z, x));
                            }
                            return Math.floorMod((int) Math.floor(.5 + 16 * angle / 360), 16);
                        });
            }
        });
    }

    private static void registerGtToolItemColors(ClientRegistrar.ItemColors colors) {
        Item[] tools =
                GTToolItems.all().values().stream().map(holder -> holder.get()).toArray(Item[]::new);
        colors.registerArgb(
                (stack, tintIndex) -> {
                    if (!GTToolHelper.isTool(stack)) {
                        return 0xFFFFFFFF;
                    }
                    int headColor = 0xFF000000 | (GTToolHelper.getHead(stack).getColor() & 0xFFFFFF);
                    if (tintIndex == ToolIconSets.OVERLAY_TINT) {
                        return 0xFFFFFFFF;
                    }
                    GTToolType type = ((GTToolItem) stack.getItem()).toolType();
                    if (type.definition().isGun()) {
                        return tintIndex == 0
                                ? headColor
                                : tintIndex == 1
                                        ? 0xFF000000
                                                | (GTToolHelper.getHandle(stack).getColor() & 0xFFFFFF)
                                        : 0xFFFFFFFF;
                    }
                    if (type == GTToolType.GEM_PICK) {
                        if (tintIndex == 0) {
                            return 0xFF000000 | (GTToolHelper.getHandle(stack).getColor() & 0xFFFFFF);
                        }
                        if (tintIndex == 1) {
                            return headColor;
                        }
                        return 0xFFFFFFFF;
                    }
                    if (type.isHeadless()) {
                        return tintIndex == 0 ? headColor : 0xFFFFFFFF;
                    }
                    if (tintIndex == 0) {
                        return 0xFF000000 | (GTToolHelper.getHandle(stack).getColor() & 0xFFFFFF);
                    }
                    if (tintIndex == 1) {
                        return headColor;
                    }
                    return 0xFFFFFFFF;
                },
                tools);
    }

    private static List<Block> automaticToolBlocks() {
        var ids = new ArrayList<String>();
        AutomaticToolRules.ALL.forEach(spec -> ids.add(spec.id()));
        ids.add("usb_switch");
        ids.add("hdd_switch");
        ids.add("advanced_button");
        ids.add("dust_funnel");
        var result = new ArrayList<Block>(ids.size());
        for (String id : ids) {
            result.add(Mc.block(Mc.gregtechId(id)));
        }
        return result;
    }

    private static int automaticToolRgb(Block block) {
        String id = Mc.blockId(block).getPath();
        if (id.equals("advanced_button")) return Materials.TinAlloy.getColor();
        if (id.equals("dust_funnel")) return Materials.Steel.getColor();
        if (block instanceof UsbSwitchBlock) return Materials.SteelGalvanized.getColor();
        return AutomaticToolRules.material(AutomaticToolRules.profile(id)).getColor();
    }

    private static Block[] constructionBlocks() {
        return GTConstructionBlocks.all().stream().map(RegisteredBlock::get).toArray(Block[]::new);
    }

    private static int rainbowLeavesColor(@Nullable BlockPos pos) {
        if (pos == null) {
            var level = Minecraft.getInstance().level;
            return RAINBOW_LEAVES_COLORS[
                    level == null ? 0 : (int) Math.floorMod(level.getGameTime() / 10, RAINBOW_LEAVES_COLORS.length)];
        }
        long sum = Math.abs((long) pos.getX()) + Math.abs((long) pos.getY()) + Math.abs((long) pos.getZ());
        return RAINBOW_LEAVES_COLORS[(int) (sum % RAINBOW_LEAVES_COLORS.length)];
    }

    public static void registerItemDecorations(ClientRegistrar.ItemDecorators decorators) {
        for (var entry : GTElectricItems.all()) {
            decorators.register(entry.get(), ElectricToolBarDecorator::render);
        }
    }

    @Nullable
    private static Block opaqueRainbowLeaves() {
        Block block = Mc.block(Mc.gregtechId("leaves_opaque_rainbowood"));
        return block == Blocks.AIR ? null : block;
    }
}
