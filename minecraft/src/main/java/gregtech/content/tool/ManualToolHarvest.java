package gregtech.content.tool;

import gregtech.bridge.platform.Mc;
import gregtech.content.block.BlackSandBlock;
import gregtech.content.block.GTGrassBlock;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.block.misc.BarsBlock;
import gregtech.content.block.misc.BumbleHiveBlock;
import gregtech.content.block.misc.DiggableBlock;
import gregtech.content.block.plant.GTPlantSign;
import gregtech.content.block.stone.GTStoneBlock;
import gregtech.content.worldgen.GTOreBlockResolver;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.List;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.level.block.PumpkinBlock;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Original tool-specific harvest targets beyond the native mineable tags. */
public final class ManualToolHarvest {
    private static final TagKey<Block> SWORD = BlockTags.create(Mc.gregtechId("mineable/sword"));
    private static final TagKey<Block> SAW = BlockTags.create(Mc.gregtechId("mineable/saw"));
    private static final TagKey<Block> CROWBAR = BlockTags.create(Mc.gregtechId("mineable/crowbar"));
    private static final TagKey<Block> SHEARS = BlockTags.create(Mc.gregtechId("mineable/shears"));

    private ManualToolHarvest() {}

    /** GT6 WD.ore_stone uses ore hosts, not the jackhammer's broader set of breakable rocks. */
    public static boolean isOreOrStone(BlockState state) {
        return state.is(Blocks.OBSIDIAN)
                || state.is(Blocks.SANDSTONE)
                || state.is(Blocks.RED_SANDSTONE)
                || state.is(Blocks.ANCIENT_DEBRIS)
                || state.is(Mc.oresBlockTag())
                || GTOreBlockResolver.oreMaterialOf(state.getBlock()) != null
                || GTOreBlockResolver.isBaseRock(state)
                || state.is(BlockTags.STONE_ORE_REPLACEABLES)
                || state.is(BlockTags.DEEPSLATE_ORE_REPLACEABLES);
    }

    /** BlocksGT.harvestableSpade takes precedence over the sand and snow material exclusions. */
    private static boolean spadeCollectsIntact(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK)
                || state.is(Blocks.DIRT)
                || state.is(Blocks.COARSE_DIRT)
                || state.is(Blocks.PODZOL)
                || state.is(Blocks.MYCELIUM)
                || state.is(Blocks.CLAY)
                || state.is(Blocks.MUD)
                || state.is(Blocks.GRAVEL)
                || state.is(Blocks.SNOW_BLOCK)
                || state.getBlock() instanceof GTGrassBlock
                || state.getBlock() instanceof DiggableBlock;
    }

    public static boolean isSpadeTarget(BlockState state) {
        // GT6 sand, red sand and gravel ores use Material.sand; only mud ore uses Material.ground.
        if (state.getBlock() instanceof OreBlock) return OreBlock.stoneOf(state) == OreHostStone.MUD;
        return spadeCollectsIntact(state)
                || state.is(BlockTags.MINEABLE_WITH_SHOVEL)
                        && !state.is(BlockTags.SAND)
                        && !state.is(BlockTags.SNOW)
                        && !(state.getBlock() instanceof BlackSandBlock);
    }

    public static List<ItemStack> convertDrops(BlockState state, ItemStack tool, List<ItemStack> drops) {
        if (GTToolHelper.matchesTool(tool, GTToolType.SPADE) && spadeCollectsIntact(state)) {
            int prefix = gregtech.content.cover.CoverDrops.smeltablePrefix(drops);
            if (prefix >= drops.size()) return List.of(new ItemStack(state.getBlock()));
            var converted = new java.util.ArrayList<ItemStack>(1 + drops.size() - prefix);
            converted.add(new ItemStack(state.getBlock()));
            for (int i = prefix; i < drops.size(); i++) converted.add(drops.get(i));
            return converted;
        }
        return drops;
    }

    public static boolean isAdditionalTarget(GTToolType type, BlockState state) {
        Block block = state.getBlock();
        return switch (type) {
            case SWORD, KNIFE -> isSwordTarget(state) || state.is(Blocks.WATER);
            case SENSE ->
                !state.is(Blocks.LILY_PAD)
                        && (isFoliage(state) || isPlant(state) || state.is(Blocks.NETHER_WART_BLOCK));
            case HOE -> isGourd(state);
            case AXE, DOUBLE_AXE -> isVegetation(state) || isCoral(state);
            case SAW ->
                state.is(SAW) || isVegetation(state) || isCoral(state) || isBars(state) || state.is(BlockTags.ICE);
            case FILE -> isBars(state);
            case CROWBAR -> isRailOrCircuit(state) || state.is(CROWBAR) || isUnboxable(block);
            case UNIVERSAL_SPADE ->
                isRailOrCircuit(state)
                        || state.is(CROWBAR)
                        || isUnboxable(block)
                        || state.is(BlockTags.MINEABLE_WITH_AXE)
                        || state.is(SAW)
                        || isSwordTarget(state)
                        || state.is(BlockTags.FIRE);
            case SCREWDRIVER -> isRailOrCircuit(state);
            case SCISSORS ->
                state.is(SHEARS) || state.is(BlockTags.WOOL) || state.is(Blocks.COBWEB) || state.is(Blocks.VINE);
            case BRANCH_CUTTER -> isFoliage(state);
            case PLOW -> state.is(BlockTags.SNOW) || state.is(BlockTags.FIRE);
            case SHOVEL, SPADE -> state.is(BlockTags.FIRE);
            case CHISEL -> isChiselTarget(state);
            case PICKAXE, GEM_PICK, CONSTRUCTION_PICK -> isGlassOrIce(state) || block instanceof FlowerPotBlock;
            case HARD_HAMMER, CLUB -> isGlassOrIce(state) || state.is(Blocks.SPAWNER);
            case SCOOP -> block instanceof BumbleHiveBlock;
            case PLUNGER, PINCERS -> state.is(Blocks.DRAGON_EGG);
            default -> false;
        };
    }

    private static boolean isSwordTarget(BlockState state) {
        return state.is(SWORD)
                || isVegetation(state)
                || state.is(BlockTags.WOOL)
                || state.is(BlockTags.WOOL_CARPETS)
                || state.is(Blocks.COBWEB)
                || state.getBlock() instanceof CakeBlock
                || state.is(Blocks.TNT)
                || state.is(Blocks.SPONGE)
                || state.is(Blocks.WET_SPONGE);
    }

    private static boolean isVegetation(BlockState state) {
        return isFoliage(state) || isPlant(state) || state.getBlock() instanceof CactusBlock || isGourd(state);
    }

    private static boolean isGourd(BlockState state) {
        return state.getBlock() instanceof PumpkinBlock
                || state.getBlock() instanceof CarvedPumpkinBlock
                || state.is(Blocks.MELON);
    }

    private static boolean isPlant(BlockState state) {
        return GTPlantSign.isPlant(state)
                || state.getBlock() instanceof GrowingPlantBlock
                || state.getBlock() instanceof SugarCaneBlock;
    }

    private static boolean isFoliage(BlockState state) {
        return state.is(BlockTags.LEAVES) || state.is(Blocks.VINE);
    }

    private static boolean isCoral(BlockState state) {
        return state.is(BlockTags.CORALS) || state.is(BlockTags.CORAL_BLOCKS);
    }

    private static boolean isBars(BlockState state) {
        return state.is(Blocks.IRON_BARS) || state.getBlock() instanceof BarsBlock;
    }

    private static boolean isChiselTarget(BlockState state) {
        Block block = state.getBlock();
        return state.is(Blocks.STONE)
                || state.is(Blocks.STONE_BRICKS)
                || state.is(Blocks.MOSSY_STONE_BRICKS)
                || state.is(Blocks.CRACKED_STONE_BRICKS)
                || state.is(Blocks.CHISELED_STONE_BRICKS)
                || state.is(Blocks.GRANITE)
                || state.is(Blocks.POLISHED_GRANITE)
                || state.is(Blocks.DIORITE)
                || state.is(Blocks.POLISHED_DIORITE)
                || state.is(Blocks.ANDESITE)
                || state.is(Blocks.POLISHED_ANDESITE)
                || state.is(Blocks.BASALT)
                || state.is(Blocks.POLISHED_BASALT)
                || state.is(Blocks.SMOOTH_BASALT)
                || block instanceof InfestedBlock
                || block instanceof GTStoneBlock;
    }

    private static boolean isGlassOrIce(BlockState state) {
        Block block = state.getBlock();
        return state.is(BlockTags.ICE)
                || state.is(Blocks.GLASS)
                || state.is(Blocks.GLASS_PANE)
                || state.is(Blocks.TINTED_GLASS)
                || block instanceof StainedGlassBlock
                || block instanceof StainedGlassPaneBlock;
    }

    private static boolean isRailOrCircuit(BlockState state) {
        return state.is(BlockTags.RAILS)
                || state.getBlock() instanceof FlowerPotBlock
                || state.is(Blocks.LADDER)
                || state.is(Blocks.LEVER)
                || state.is(Blocks.STONE_BUTTON)
                || state.is(Blocks.TRIPWIRE)
                || state.is(Blocks.TRIPWIRE_HOOK);
    }

    /**
     * GT6's crowbar and universal spade share these Unboxinator targets. Material crates
     * open by interaction in CE.
     */
    public static boolean isUnboxable(Block block) {
        if (block == Blocks.IRON_BLOCK
                || block == Blocks.GOLD_BLOCK
                || block == Blocks.LAPIS_BLOCK
                || block == Blocks.DIAMOND_BLOCK
                || block == Blocks.EMERALD_BLOCK
                || block == Blocks.REDSTONE_BLOCK
                || block == Blocks.COAL_BLOCK) return true;
        var materialBlock = ItemMaterialForms.nativeBlockForm(block);
        if (materialBlock == null) return false;
        return switch (materialBlock.blockPrefix().getName()) {
            case "blockRaw", "blockGem", "blockDust", "blockIngot", "blockPlate", "blockPlateGem" -> true;
            default -> false;
        };
    }
}
