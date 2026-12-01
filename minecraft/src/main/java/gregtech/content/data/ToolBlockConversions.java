package gregtech.content.data;

import gregtech.content.tool.ClubRockCrushing;
import gregtech.content.tool.ManualToolHarvest;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Recipe-backed GT6 tool loot conversion and its durability cost. */
public final class ToolBlockConversions {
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

    private ToolBlockConversions() {}

    /** {@code club} selects GT6's own club rows before the hard-hammer map the club inherits. */
    private record Conversion(RecipeMap map, int blockBreakDamage, int perConversionDamage, boolean club) {}

    /** Converted block drops, how many conversions were charged, and whether anything changed. */
    public record Result(List<ItemStack> drops, int conversions, boolean converted) {}

    public record Plan(List<ItemStack> drops, int damage) {}

    /** Direct chisel recipes also define blocks that can be harvested with a chisel. */
    public static boolean canChisel(BlockState state, ItemStack tool) {
        return remainingDurability(tool) >= CHISEL_BLOCK_BREAK + CHISEL_PER_CONVERSION
                && blockRecipe(state, MachineRecipeMaps.Chisel) != null;
    }

    private static Conversion conversionFor(ItemStack stack, BlockState state) {
        if (GTToolHelper.matchesTool(stack, GTToolType.HARD_HAMMER)) {
            return new Conversion(MachineRecipeMaps.Hammer, HAMMER_BLOCK_BREAK, HAMMER_PER_CONVERSION, false);
        }
        if (GTToolHelper.matchesTool(stack, GTToolType.CLUB)) {
            return new Conversion(MachineRecipeMaps.Hammer, CLUB_BLOCK_BREAK, CLUB_PER_CONVERSION, true);
        }
        if (GTToolHelper.matchesTool(stack, GTToolType.CHISEL)) {
            return new Conversion(MachineRecipeMaps.Chisel, CHISEL_BLOCK_BREAK, CHISEL_PER_CONVERSION, false);
        }
        // GT6 GT_Tool_UniversalSpade / GT_Tool_Crowbar unpack the block's drops through RM.Unboxinator.
        if (GTToolHelper.matchesTool(stack, GTToolType.UNIVERSAL_SPADE)
                && ManualToolHarvest.isUnboxable(state.getBlock())) {
            return new Conversion(MachineRecipeMaps.Unboxinator, SPADE_BLOCK_BREAK, SPADE_PER_CONVERSION, false);
        }
        if (GTToolHelper.matchesTool(stack, GTToolType.CROWBAR) && ManualToolHarvest.isUnboxable(state.getBlock())) {
            return new Conversion(MachineRecipeMaps.Unboxinator, CROWBAR_BLOCK_BREAK, CROWBAR_PER_CONVERSION, false);
        }
        return null;
    }

    /**
     * GT6's {@code convertBlockDrops} core: the block itself converts when the map has a recipe
     * for it (blocks with a block entity never do), otherwise each drop converts individually.
     */
    public static Result convert(ServerLevel level, BlockState state, List<ItemStack> drops, ItemStack tool) {
        Conversion conversion = conversionFor(tool, state);
        if (conversion == null) return new Result(List.copyOf(drops), 0, false);
        return convert(level, state, () -> drops, conversion);
    }

    private static Result convert(
            ServerLevel level, BlockState state, Supplier<List<ItemStack>> loot, Conversion conversion) {
        List<ItemStack> drops = null;
        if (conversion.club()) {
            drops = loot.get();
            // GT_Tool_Club returns 0 conversions for its own rows: the block-break cost pays for them.
            List<ItemStack> crushed = ClubRockCrushing.crush(state, drops, level.random);
            if (crushed != null) return new Result(crushed, 0, true);
        }

        List<ItemStack> converted = new ArrayList<>();
        int conversions = 0;
        Recipe blockRecipe = blockRecipe(state, conversion.map());
        if (blockRecipe != null) {
            converted.addAll(roll(level, blockRecipe));
            conversions = 1;
        } else {
            if (drops == null) drops = loot.get();
            for (ItemStack drop : drops) {
                if (drop.isEmpty()) continue;
                Recipe perDrop = conversion.map().findRecipe(List.of(drop), List.of(), false, 1, 1);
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

    @Nullable
    private static Recipe blockRecipe(BlockState state, RecipeMap map) {
        return state.hasBlockEntity()
                ? null
                : map.findRecipe(List.of(new ItemStack(state.getBlock())), List.of(), false, 1, 1);
    }

    @Nullable
    public static Plan plan(
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity owner,
            Player player,
            ItemStack tool) {
        return plan(level, state, tool, () -> Block.getDrops(state, level, pos, owner, player, tool));
    }

    @Nullable
    public static Plan plan(ServerLevel level, BlockState state, ItemStack tool, Supplier<List<ItemStack>> loot) {
        Conversion conversion = conversionFor(tool, state);
        if (conversion == null) return null;
        int remaining = remainingDurability(tool);
        if (remaining < conversion.blockBreakDamage() + (conversion.club() ? 0 : conversion.perConversionDamage()))
            return null;
        Result result = convert(level, state, loot, conversion);
        if (!result.converted()) return null;
        int damage = conversion.blockBreakDamage() + result.conversions() * conversion.perConversionDamage();
        return remaining >= damage ? new Plan(result.drops(), damage) : null;
    }

    private static int remainingDurability(ItemStack tool) {
        return GTToolHelper.getMaxDurability(tool) - tool.getDamageValue();
    }

    /** One rolled output set of a conversion recipe, in GT6's {@code getOutputs(random)} sense. */
    private static List<ItemStack> roll(ServerLevel level, Recipe recipe) {
        List<ItemStack> result = new ArrayList<>();
        for (int i = 0; i < recipe.itemOutputs.length; i++) {
            if (recipe.itemOutputs[i] == null || recipe.itemOutputs[i].isEmpty()) continue;
            long count = recipe.rollOutputCount(i, 1, level.random::nextInt);
            if (count > 0)
                result.add(gregtech.engine.material.ItemMaterialForms.canonical(
                        recipe.itemOutputs[i].copyWithCount((int) Math.min(count, 64))));
        }
        return result;
    }
}
