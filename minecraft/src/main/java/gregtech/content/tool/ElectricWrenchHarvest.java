package gregtech.content.tool;

import gregtech.content.transport.pipe.MaterialPipeBlock;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** Original powered wrench targets. */
public final class ElectricWrenchHarvest {
    private static final net.minecraft.tags.TagKey<Block> WRENCH =
            BlockTags.create(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("gt6ce", "mineable/wrench"));
    private static final net.minecraft.tags.TagKey<Block> MONKEY_WRENCH = BlockTags.create(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("gt6ce", "mineable/monkey_wrench"));

    private ElectricWrenchHarvest() {}

    public static boolean target(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof MaterialPipeBlock pipe && pipe.harvestTool() != GTToolType.WRENCH) return false;
        return state.is(WRENCH)
                || state.is(MONKEY_WRENCH)
                || GTToolHelper.isWrenchAlsoEffective(state)
                || block instanceof net.minecraft.world.level.block.piston.PistonBaseBlock
                || block instanceof net.minecraft.world.level.block.piston.PistonHeadBlock
                || block instanceof RedstoneLampBlock
                || block instanceof HopperBlock
                || block instanceof DispenserBlock;
    }
}
