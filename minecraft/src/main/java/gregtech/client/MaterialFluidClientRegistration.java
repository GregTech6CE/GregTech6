package gregtech.client;

import gregtech.bridge.client.ClientFluidVisuals;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.RegistryContext;
import gregtech.content.block.MaterialBlockItem;
import gregtech.content.blockentity.misc.PileBlockEntity;
import gregtech.content.item.EnergyCrystalItem;
import gregtech.content.item.FluidDisplayItemLike;
import gregtech.content.registry.GTFluidItems;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTMaterialPiles;
import gregtech.content.registry.GTProjectiles;
import gregtech.engine.fluid.FluidDisplayBinding;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialFormItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Shared client registration for material blocks/items/piles and fluids. */
public final class MaterialFluidClientRegistration {
    private MaterialFluidClientRegistration() {}

    public static void registerBlockColors(ClientRegistrar.BlockColors colors) {
        for (Block block : Mc.blocks()) {
            var materialBlock = ItemMaterialForms.nativeBlockForm(block);
            if (materialBlock != null) {
                colors.registerRgb(materialBlock.material().getColor(), block);
            }
        }
        for (var holder : GTMaterialPiles.all()) {
            colors.register(
                    (state, level, pos, layer) -> {
                        if (layer == 0
                                && level != null
                                && pos != null
                                && level.getBlockEntity(pos) instanceof PileBlockEntity pile) {
                            var material = PileBlockEntity.materialOf(pile.stored());
                            if (material != null) return material.getColor();
                        }
                        return 0xFFFFFF;
                    },
                    holder.get());
        }
        FluidSpringClient.registerBlockColors(colors);
    }

    public static void registerItemColors(ClientRegistrar.ItemColors colors) {
        for (Item item : Mc.items()) {
            if (item instanceof MaterialBlockItem blockItem && blockItem.material() != null) {
                colors.registerRgb(blockItem.getTintColor(), blockItem);
            }
        }
        for (var entry : GTItems.allEntries()) {
            Item raw = entry.get();
            if (raw instanceof MaterialFormItem materialItem && !(raw instanceof EnergyCrystalItem)) {
                colors.registerRgb(materialItem.getTintColor(), raw);
            }
        }
        for (var entry : GTFluidItems.allEntries()) {
            if (!entry.isPresent() || !(entry.get() instanceof FluidDisplayItemLike fluidItem)) continue;
            colors.registerArgb(
                    (stack, layer) -> {
                        if (layer != 0) return 0xFFFFFFFF;
                        if (FluidDisplayBinding.hasPayload(stack)) {
                            var actual = FluidDisplayBinding.resolveCurrent(stack);
                            if (!actual.isEmpty()) return ClientFluidVisuals.tintColor(actual);
                        }
                        return FluidAppearance.appearance(fluidItem.fluidEntry())
                                .tint();
                    },
                    (Item) fluidItem);
        }
        FluidSpringClient.registerItemColors(colors);
    }

    public static void registerRenderers(ClientRegistrar.Renderers renderers) {
        renderers.entity(GTProjectiles.MATERIAL_ARROW.get(), MaterialArrowRenderer::new);
    }

    public static void registerExtensions(ClientRegistrar.Extensions extensions) {
        for (var binding : GTFluids.entries().entrySet()) {
            extensions.fluidVisual(binding.getKey(), binding.getValue());
        }
    }

    public static void clientSetup(ClientRegistrar.ClientSetup setup) {
        for (var binding : GTFluids.entries().entrySet()) {
            ResourceLocation stillId = binding.getKey();
            Fluid still = Mc.fluid(stillId);
            if (still != Fluids.EMPTY) {
                setup.renderLayer(still, RenderType.translucent());
                // Use the fluid's actual world block; registry names can overlap with solid blocks
                // such as cfoam_gray/cfoam_black and their foam fluids.
                Block legacyBlock =
                        still.defaultFluidState().createLegacyBlock().getBlock();
                if (legacyBlock != Blocks.AIR) {
                    setup.renderLayer(legacyBlock, RenderType.translucent());
                }
            }
            Fluid flowing = Mc.fluid(Mc.id(stillId.getNamespace(), stillId.getPath() + "_flowing"));
            if (flowing != Fluids.EMPTY) {
                setup.renderLayer(flowing, RenderType.translucent());
            }
        }
        setup.enqueueWork(() -> RegistryContext.setClientLookup(() -> {
            var client = Minecraft.getInstance();
            if (client.level != null) return client.level.registryAccess();
            return client.getConnection() == null
                    ? null
                    : client.getConnection().registryAccess();
        }));
    }
}
