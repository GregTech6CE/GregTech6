package gregtech.client;

import gregtech.bridge.client.BakedModelMap;
import gregtech.bridge.client.ClientFluidVisuals;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.content.block.FluidSpringBlock;
import gregtech.content.blockentity.FluidSpringBlockEntity;
import gregtech.content.registry.GTFluidSprings;
import java.util.Arrays;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Shared model wrapping and fluid tint callbacks for world fluid springs. */
public final class FluidSpringClient {
    private FluidSpringClient() {}

    public static Fluid fluid(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem item
                && item.getBlock() instanceof FluidSpringBlock block
                && block.spring() != null) {
            return Mc.fluid(Mc.parseId(block.spring().fluidId()));
        }
        var data = BlockEntityData.read(stack);
        var id = data == null ? null : ResourceLocation.tryParse(data.getString("spring"));
        return id != null && Mc.hasFluid(id) ? Mc.fluid(id) : Fluids.WATER;
    }

    public static void models(BakedModelMap models) {
        for (var block : GTFluidSprings.allBlocks()) {
            var fluid = ((FluidSpringBlock) block).spring();
            var output = fluid == null ? Fluids.WATER : Mc.fluid(Mc.parseId(fluid.fluidId()));
            var blockId = Mc.blockId(block);
            // FluidSpringBlock has no state properties, so its only blockstate variant is "".
            var stateModel = models.get(blockId, "");
            if (stateModel != null) models.put(blockId, "", new FluidSpringBakedModel(stateModel, output));
            var itemModel = models.get(blockId, "inventory");
            if (itemModel != null) models.put(blockId, "inventory", new FluidSpringBakedModel(itemModel, output));
        }
    }

    public static void registerBlockColors(ClientRegistrar.BlockColors colors) {
        colors.register(
                (state, level, pos, layer) -> {
                    var definition = ((FluidSpringBlock) state.getBlock()).spring();
                    Fluid output = definition == null ? Fluids.WATER : Mc.fluid(Mc.parseId(definition.fluidId()));
                    if (definition == null
                            && level != null
                            && pos != null
                            && level.getBlockEntity(pos) instanceof FluidSpringBlockEntity be
                            && be.fluid() != null) {
                        output = be.fluid();
                    }
                    return layer == 0 ? ClientFluidVisuals.tintColor(output) : 0xFFFFFFFF;
                },
                GTFluidSprings.allBlocks());
    }

    public static void registerItemColors(ClientRegistrar.ItemColors colors) {
        Item[] items =
                Arrays.stream(GTFluidSprings.allBlocks()).map(Block::asItem).toArray(Item[]::new);
        colors.registerArgb(
                (stack, layer) -> layer == 0 ? ClientFluidVisuals.tintColor(fluid(stack)) : 0xFFFFFFFF, items);
    }
}
