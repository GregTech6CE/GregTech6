package gregtech.content.data;

import gregtech.bridge.platform.Mc;
import gregtech.content.block.OreBlock;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.tool.ClubRockCrushing;
import gregtech.content.tool.ElectricJackHammerHarvest;
import gregtech.content.tool.ElectricToolWear;
import gregtech.content.tool.ManualToolHarvest;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.tool.ElectricToolWearRules;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * GT6 tool-driven block conversion.
 * <p>
 * In GregTech 6 a hard hammer or HV electric jackhammer hitting a block converts its drops through
 * {@code RM.Hammer}, a chisel does the same through {@code RM.Chisel}, a crowbar or universal spade
 * unpacks block drops through {@code RM.Unboxinator}, and a club first crushes rocky blocks into
 * rocks before falling back to the hard-hammer rows ({@code GT_Tool_HardHammer#convertBlockDrops},
 * {@code GT_Tool_JackHammer_HV#convertBlockDrops}, {@code GT_Tool_Club#convertBlockDrops}).
 * </p>
 * <p>
 * 1.20.1 has no drop-modifying event, so the break is intercepted, the block is removed, and
 * the converted drops are spawned in its place.
 * </p>
 */
public final class ToolBlockConversionEvents {
    /** GT6 {@code getToolDamagePerBlockBreak} per tool. */
    private static final int HAMMER_BLOCK_BREAK = 25;

    private static final int CLUB_BLOCK_BREAK = 50;
    private static final int CHISEL_BLOCK_BREAK = 50;
    private static final int SPADE_BLOCK_BREAK = 100;
    private static final int CROWBAR_BLOCK_BREAK = 50;
    /** GT6 {@code getToolDamagePerDropConversion} per tool. */
    private static final int HAMMER_PER_CONVERSION = 50;

    private static final int CLUB_PER_CONVERSION = 100;
    private static final int CHISEL_PER_CONVERSION = 100;
    private static final int SPADE_PER_CONVERSION = 100;
    private static final int CROWBAR_PER_CONVERSION = 100;

    private ToolBlockConversionEvents() {}

    /** {@code club} selects GT6's own club rows before the hard-hammer map the club inherits. */
    private record Conversion(
            RecipeMap map, int blockBreakDamage, int perConversionDamage, boolean club, boolean electric) {}

    /** Converted block drops, how many conversions were charged, and whether anything changed. */
    public record Result(List<ItemStack> drops, int conversions, boolean converted) {}

    private static Conversion conversionFor(ItemStack stack) {
        if (stack.getItem() instanceof ElectricToolItem electric
                && electric.isJackHammer()
                && electric.isPoweredUsable(stack)) {
            return new Conversion(
                    MachineRecipeMaps.Hammer,
                    electric.definition().blockCost(),
                    ElectricToolWearRules.JACKHAMMER_CONVERSION_COST,
                    false,
                    true);
        }
        if (GTToolHelper.matchesTool(stack, GTToolType.HARD_HAMMER)) {
            return new Conversion(MachineRecipeMaps.Hammer, HAMMER_BLOCK_BREAK, HAMMER_PER_CONVERSION, false, false);
        }
        if (GTToolHelper.matchesTool(stack, GTToolType.CLUB)) {
            return new Conversion(MachineRecipeMaps.Hammer, CLUB_BLOCK_BREAK, CLUB_PER_CONVERSION, true, false);
        }
        if (GTToolHelper.matchesTool(stack, GTToolType.CHISEL)) {
            return new Conversion(MachineRecipeMaps.Chisel, CHISEL_BLOCK_BREAK, CHISEL_PER_CONVERSION, false, false);
        }
        // GT6 GT_Tool_UniversalSpade / GT_Tool_Crowbar unpack the block's drops through RM.Unboxinator.
        if (GTToolHelper.matchesTool(stack, GTToolType.UNIVERSAL_SPADE)) {
            return new Conversion(MachineRecipeMaps.Unboxinator, SPADE_BLOCK_BREAK, SPADE_PER_CONVERSION, false, false);
        }
        if (GTToolHelper.matchesTool(stack, GTToolType.CROWBAR)) {
            return new Conversion(
                    MachineRecipeMaps.Unboxinator, CROWBAR_BLOCK_BREAK, CROWBAR_PER_CONVERSION, false, false);
        }
        return null;
    }

    /**
     * GT6's {@code convertBlockDrops} core: the block itself converts when the map has a recipe
     * for it (blocks with a block entity never do), otherwise each drop converts individually.
     */
    public static Result convert(ServerLevel level, BlockState state, List<ItemStack> drops, ItemStack tool) {
        Conversion conversion = conversionFor(tool);
        if (conversion == null) return new Result(List.copyOf(drops), 0, false);
        if (conversion.electric()
                && tool.getItem() instanceof ElectricToolItem electric
                && !ElectricJackHammerHarvest.target(state, electric.isJackHammerNoOresMode(tool))) {
            return new Result(List.copyOf(drops), 0, false);
        }
        // GT6's crowbar and universal spade only unpack blocks in BlocksGT.openableCrowbar; other
        // blocks keep their ordinary drops. Material crates open by interaction in the port.
        if (conversion.map() == MachineRecipeMaps.Unboxinator && !ManualToolHarvest.isUnboxable(state.getBlock()))
            return new Result(List.copyOf(drops), 0, false);

        if (conversion.club()) {
            // GT_Tool_Club returns 0 conversions for its own rows: the block-break cost pays for them.
            List<ItemStack> crushed = ClubRockCrushing.crush(state, drops, level.random);
            if (crushed != null) return new Result(crushed, 0, true);
        }

        List<ItemStack> converted = new ArrayList<>();
        int conversions = 0;
        ItemStack blockInput = state.getBlock() instanceof OreBlock
                ? OreBlock.withStone(new ItemStack(state.getBlock()), state)
                : new ItemStack(state.getBlock());
        Recipe blockRecipe = state.hasBlockEntity()
                ? null
                : conversion.map().findRecipe(List.of(blockInput), List.of(), false, 1, 1);
        if (blockRecipe != null) {
            converted.addAll(roll(level, blockRecipe));
            conversions = 1;
        } else {
            for (ItemStack drop : drops) {
                if (drop.isEmpty()) continue;
                // Each roll and each unit of wear converts one item, not the entire drop stack.
                Recipe perDrop = conversion.map().findRecipe(List.of(drop.copyWithCount(1)), List.of(), false, 1, 1);
                if (perDrop == null) {
                    converted.add(drop);
                    continue;
                }
                for (int i = 0; i < drop.getCount(); i++) converted.addAll(roll(level, perDrop));
                conversions += drop.getCount();
            }
        }
        return new Result(List.copyOf(converted), conversions, conversions > 0);
    }

    public static boolean convertBlockDrops(LevelAccessor accessor, BlockPos pos, Player player) {
        if (!(accessor instanceof ServerLevel level)) return false;
        // The break event runs before vanilla removes the block in creative mode.
        if (player.isCreative()) return false;
        ItemStack tool = player.getMainHandItem();
        Conversion conversion = conversionFor(tool);
        if (conversion == null) return false;

        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return false;

        ElectricToolItem electric = conversion.electric() ? (ElectricToolItem) tool.getItem() : null;
        float hardness = state.getDestroySpeed(level, pos);
        if (electric != null && !canElectricConvert(electric, tool, state, level, pos, player, hardness)) {
            return false;
        }

        BlockEntity blockEntity = level.getBlockEntity(pos);
        List<ItemStack> drops = Block.getDrops(state, level, pos, blockEntity, player, tool);
        Result result = convert(level, state, drops, tool);
        if (!result.converted()) return false;

        long cost = conversionCost(conversion, electric, hardness, result.conversions());
        // GT6 only converts while the tool can pay for it; otherwise the break happens normally.
        long remaining = remainingDurability(tool, electric);
        if (remaining < cost) return false;

        int exp = electric != null ? Mc.blockExpDrop(state, level, pos, blockEntity, player, tool) : 0;
        boolean removed = electric != null
                ? state.onDestroyedByPlayer(level, pos, player, true, state.getFluidState())
                : level.removeBlock(pos, false);
        if (!removed) return false;

        if (electric != null) {
            state.getBlock().destroy(level, pos, state);
        }
        for (ItemStack stack : result.drops()) {
            if (!stack.isEmpty()) Block.popResource(level, pos, stack);
        }
        if (electric != null) {
            if (exp > 0) state.getBlock().popExperience(level, pos, exp);
            electric.consumeInteractionEnergy(tool, cost, player);
            player.awardStat(Stats.BLOCK_MINED.get(state.getBlock()));
            player.causeFoodExhaustion(0.005F);
            level.levelEvent(player, 2001, pos, Block.getId(state));
        } else {
            GTToolHelper.damageForUse(tool, (int) cost, player);
        }
        return true;
    }

    private static boolean canElectricConvert(
            ElectricToolItem electric,
            ItemStack tool,
            BlockState state,
            ServerLevel level,
            BlockPos pos,
            Player player,
            float hardness) {
        return hardness >= 0.0F
                && !GTToolHelper.isInstantHarvestTarget(state)
                && player.mayBuild()
                && level.mayInteract(player, pos)
                && electric.getDestroySpeed(tool, state) > 0.0F;
    }

    private static long conversionCost(
            Conversion conversion, @javax.annotation.Nullable ElectricToolItem electric, float hardness, int count) {
        if (electric != null) {
            return ElectricToolWearRules.jackHammerBreakConversionCost(hardness, conversion.blockBreakDamage(), count);
        }
        return conversion.blockBreakDamage() + (long) count * conversion.perConversionDamage();
    }

    private static long remainingDurability(ItemStack tool, @javax.annotation.Nullable ElectricToolItem electric) {
        if (electric != null) {
            return ElectricToolWear.maximum(electric, tool) - ElectricToolWear.damage(tool);
        }
        return GTToolHelper.getMaxDurability(tool) - tool.getDamageValue();
    }

    /** One rolled output set of a conversion recipe, in GT6's {@code getOutputs(random)} sense. */
    private static List<ItemStack> roll(ServerLevel level, Recipe recipe) {
        List<ItemStack> result = new ArrayList<>();
        for (int i = 0; i < recipe.itemOutputs.length; i++) {
            if (recipe.itemOutputs[i] == null || recipe.itemOutputs[i].isEmpty()) continue;
            long count = recipe.rollOutputCount(i, 1, level.random::nextInt);
            if (count <= 0) continue;
            ItemStack output = MaterialUnification.canonicalOutput(recipe.itemOutputs[i]);
            while (count > 0) {
                int take = (int) Math.min(count, output.getMaxStackSize());
                result.add(output.copyWithCount(take));
                count -= take;
            }
        }
        return result;
    }
}
