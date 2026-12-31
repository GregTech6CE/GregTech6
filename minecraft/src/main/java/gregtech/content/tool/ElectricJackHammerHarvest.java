package gregtech.content.tool;

import gregtech.bridge.platform.Mc;
import gregtech.content.block.CrystalOreBlock;
import gregtech.content.block.OreBlock;
import gregtech.content.block.RockOreBlock;
import gregtech.content.block.misc.ColoredGlassBlock;
import gregtech.content.block.misc.ColoredGlassSlabBlock;
import gregtech.content.block.stone.GTStoneBlock;
import gregtech.content.item.ElectricToolItem;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.tool.JackHammerMiningPolicy;
import gregtech.engine.tool.JackHammerMiningPolicy.BlockKind;
import java.util.Set;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * GT6 {@code GT_Tool_JackHammer_HV} / {@code GT_Tool_JackHammer_HV_No_Ores} block classification
 * and ore-protection predicates.
 */
public final class ElectricJackHammerHarvest {
    private static final Set<Block> NATURAL_VANILLA_ROCKS = Set.of(
            Blocks.STONE,
            Blocks.COBBLESTONE,
            Blocks.MOSSY_COBBLESTONE,
            Blocks.SANDSTONE,
            Blocks.RED_SANDSTONE,
            Blocks.NETHERRACK,
            Blocks.END_STONE,
            Blocks.OBSIDIAN,
            Blocks.CRYING_OBSIDIAN,
            Blocks.GRANITE,
            Blocks.DIORITE,
            Blocks.ANDESITE,
            Blocks.DEEPSLATE,
            Blocks.COBBLED_DEEPSLATE,
            Blocks.TUFF,
            Blocks.BASALT,
            Blocks.SMOOTH_BASALT,
            Blocks.BLACKSTONE,
            Blocks.CALCITE,
            Blocks.DRIPSTONE_BLOCK);

    private ElectricJackHammerHarvest() {}

    public static BlockKind classify(BlockState state) {
        Block block = state.getBlock();
        // Gameplay exception: massive layer ores remain mineable even in No Ores mode.
        if (block instanceof RockOreBlock) return BlockKind.ROCK_ORE_LAYER;
        if (block instanceof OreBlock) {
            if (OreBlock.isBedrockOre(state)) return BlockKind.OTHER;
            return OreBlock.stoneOf(state).isSediment() ? BlockKind.SEDIMENT_ORE : BlockKind.REGULAR_ORE;
        }
        if (block instanceof CrystalOreBlock) return BlockKind.CRYSTAL_ORE;
        // Check ore tags before stone/material classifications so datapack-tagged ores stay protected.
        if (state.is(Mc.oresBlockTag()) || state.is(Blocks.ANCIENT_DEBRIS)) {
            return state.is(BlockTags.MINEABLE_WITH_PICKAXE) ? BlockKind.TAGGED_ORE : BlockKind.SEDIMENT_ORE;
        }
        if (block instanceof InfestedBlock) return BlockKind.INFESTED_ROCK;
        if (block instanceof GTStoneBlock stone) {
            return JackHammerMiningPolicy.isNaturalGtStone(stone.variant())
                    ? BlockKind.GT_STONE_NATURAL
                    : BlockKind.GT_STONE_PROCESSED;
        }
        if (ItemMaterialForms.nativeBlockForm(block) != null) {
            return state.is(BlockTags.MINEABLE_WITH_PICKAXE) ? BlockKind.PICKAXE_OTHER : BlockKind.OTHER;
        }
        if (isNaturalRock(state, block)) return BlockKind.NATURAL_ROCK;
        if (isGlassOrIce(state, block)) return BlockKind.GLASS_OR_ICE;
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) return BlockKind.PICKAXE_OTHER;
        return BlockKind.OTHER;
    }

    public static boolean target(BlockState state, boolean noOresMode) {
        return JackHammerMiningPolicy.canMine(noOresMode, classify(state));
    }

    public static boolean isProtectedOre(BlockState state) {
        return JackHammerMiningPolicy.isProtectedOre(classify(state));
    }

    /** Server-side break/speed guard preventing a No Ores JackHammer from destroying ore blocks. */
    public static boolean rejectsBreak(ItemStack stack, BlockState state) {
        return stack.getItem() instanceof ElectricToolItem electric
                && electric.isJackHammerNoOresMode(stack)
                && isProtectedOre(state);
    }

    private static boolean isNaturalRock(BlockState state, Block block) {
        return NATURAL_VANILLA_ROCKS.contains(block)
                || state.is(BlockTags.TERRACOTTA)
                || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.BASE_STONE_NETHER);
    }

    private static boolean isGlassOrIce(BlockState state, Block block) {
        return state.is(BlockTags.ICE)
                || block instanceof IceBlock
                || block == Blocks.PACKED_ICE
                || Mc.isGlassBlock(state)
                || block instanceof ColoredGlassBlock
                || block instanceof ColoredGlassSlabBlock
                || block instanceof StainedGlassBlock
                || block instanceof StainedGlassPaneBlock
                || state.is(Blocks.GLASS)
                || state.is(Blocks.GLASS_PANE)
                || state.is(Blocks.TINTED_GLASS);
    }
}
