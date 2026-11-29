package gregtech.content.item.behavior;

import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.stack.EnchantmentCompat;
import gregtech.engine.tool.GTToolType;
import gregtech.platform.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** GT_Tool_Sword/Knife/Sense drop conversion; original seed drops are retained. */
public final class ToolPlantHarvest {
    private ToolPlantHarvest() {}

    private enum Plant {
        SHORT_GRASS,
        TALL_GRASS,
        DEAD_BUSH,
        VINE
    }

    public static boolean canHarvest(GTToolType type, BlockState state) {
        return cutsPlants(type) && plant(state) != null;
    }

    public static void harvest(GTToolType type, ItemStack tool, Level level, BlockState state, BlockPos pos) {
        if (level.isClientSide || !cutsPlants(type)) return;
        Plant plant = plant(state);
        if (plant == null) return;
        int fortune = EnchantmentCompat.fortune(tool, level);
        ItemStack drop = switch (plant) {
            case SHORT_GRASS -> grass(1 + level.random.nextInt(1 + fortune));
            case TALL_GRASS -> grass(2 + level.random.nextInt(1 + fortune) + level.random.nextInt(1 + fortune));
            case DEAD_BUSH -> GTItems.getStack(MaterialPrefix.stick, GTMaterialRegistry.get("WoodDead"),
                    1 + level.random.nextInt(2 + fortune));
            case VINE -> new ItemStack(Blocks.VINE);
        };
        Block.popResource(level, pos, drop);
    }

    private static boolean cutsPlants(GTToolType type) {
        return type == GTToolType.SWORD || type == GTToolType.KNIFE || type == GTToolType.SENSE;
    }

    private static Plant plant(BlockState state) {
//? if >=1.21.1 {
        /*if (state.is(Blocks.SHORT_GRASS) || state.is(Blocks.FERN)) return Plant.SHORT_GRASS;
*///?} else {
        if (state.is(Blocks.GRASS) || state.is(Blocks.FERN)) return Plant.SHORT_GRASS;
//?}
        if (state.is(Blocks.TALL_GRASS) || state.is(Blocks.LARGE_FERN)) return Plant.TALL_GRASS;
        if (state.is(Blocks.DEAD_BUSH)) return Plant.DEAD_BUSH;
        if (state.is(Blocks.VINE)) return Plant.VINE;
        return null;
    }

    private static ItemStack grass(int count) {
        var grass = BuiltInRegistries.ITEM.get(Mc.gregtechId("grass_2"));
        if (grass == Items.AIR) throw new IllegalStateException("Missing source cut grass item");
        return new ItemStack(grass, count);
    }
}
