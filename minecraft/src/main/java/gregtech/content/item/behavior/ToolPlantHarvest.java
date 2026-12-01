package gregtech.content.item.behavior;

import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.stack.EnchantmentCompat;
import gregtech.engine.tool.GTToolType;
import gregtech.platform.Mc;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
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

    public static boolean isGrass(BlockState state) {
        return isShortGrass(state) || state.is(Blocks.TALL_GRASS);
    }

    public static ItemStack drop(GTToolType type, ItemStack tool, Level level, BlockState state) {
        if (!cutsPlants(type)) return ItemStack.EMPTY;
        Plant plant = plant(state);
        if (plant == null) return ItemStack.EMPTY;
        int fortune = EnchantmentCompat.fortune(tool, level);
        return switch (plant) {
            case SHORT_GRASS -> grass(1 + level.random.nextInt(1 + fortune));
            case TALL_GRASS -> grass(2 + level.random.nextInt(1 + fortune) + level.random.nextInt(1 + fortune));
            case DEAD_BUSH -> GTItems.getStack(MaterialPrefix.stick, GTMaterialRegistry.get("WoodDead"),
                    1 + level.random.nextInt(2 + fortune));
            case VINE -> new ItemStack(Blocks.VINE);
        };
    }

    private static boolean cutsPlants(GTToolType type) {
        return type == GTToolType.SWORD || type == GTToolType.KNIFE || type == GTToolType.SENSE;
    }

    private static boolean isShortGrass(BlockState state) {
//? if >=1.21.1 {
        /*return state.is(Blocks.SHORT_GRASS);
*///?} else {
        return state.is(Blocks.GRASS);
//?}
    }

    private static Plant plant(BlockState state) {
        if (isShortGrass(state) || state.is(Blocks.FERN)) return Plant.SHORT_GRASS;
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
