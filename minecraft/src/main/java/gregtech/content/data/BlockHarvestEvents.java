package gregtech.content.data;

import gregtech.content.block.machine.TankBlock;
import gregtech.content.block.misc.SpikeBlock;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.tool.ElectricJackHammerHarvest;
import gregtech.engine.tool.GTToolHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.level.block.state.BlockState;

/** Enforces GT harvest policy at the ordinary mining and block removal entry points. */
public final class BlockHarvestEvents {
    private BlockHarvestEvents() {}

    public static boolean rejectsBreakSpeed(Player player, BlockState state) {
        if (player.isCreative()) return false;
        ItemStack held = player.getMainHandItem();
        return rejectsDismantling(held, state) || ElectricJackHammerHarvest.rejectsBreak(held, state);
    }

    public static boolean rejectsBreakBlock(Player player, BlockState state) {
        if (player.isCreative()) return false;
        ItemStack held = player.getMainHandItem();
        return rejectsDismantling(held, state) || ElectricJackHammerHarvest.rejectsBreak(held, state);
    }

    private static boolean rejectsDismantling(ItemStack stack, BlockState state) {
        return GTToolHelper.requiresDismantlingTool(state, stack) && !GTToolHelper.canDismantleWith(stack, state);
    }

    public static boolean harvest(Player player, BlockState state, boolean currentCanHarvest) {
        if (state.getBlock() instanceof TankBlock) {
            return true;
        }
        ItemStack stack = player.getMainHandItem();
        if (!player.isCreative() && ElectricJackHammerHarvest.rejectsBreak(stack, state)) {
            return false;
        }
        var oreDecision = OreHostHarvest.decision(stack, state);
        if (oreDecision.isPresent()) {
            return oreDecision.get();
        }
        if (GTToolHelper.requiresDismantlingTool(state, stack)) {
            return GTToolHelper.canDismantleWith(stack, state);
        }
        var original = BlockHarvestPolicy.source(state.getBlock());
        if (original.isPresent() && original.get().handHarvestable()) {
            return true;
        }
        int level = BlockHarvestPolicy.level(state.getBlock());
        boolean enforceLevel = level > 3 || original.isPresent();
        if (stack.getItem() instanceof ElectricToolItem electric && electric.hasNativeHarvestRules()) {
            // The native default already asks the item whenever a block requires a correct tool.
            if (!state.requiresCorrectToolForDrops() && enforceLevel) {
                return stack.isCorrectToolForDrops(state);
            }
            return currentCanHarvest;
        }

        boolean isSpike = state.getBlock() instanceof SpikeBlock;
        int actual = enforceLevel || isSpike ? knownHarvestLevel(stack) : -1;
        // Spike harvest levels follow the registered variant at this position.
        if (isSpike && actual >= 0) {
            return stack.isCorrectToolForDrops(state) && actual >= SpikeHarvestPolicy.level(state);
        }
        boolean result = currentCanHarvest;
        if (original.isPresent()) {
            result = stack.isCorrectToolForDrops(state);
        }
        if (GTToolHelper.isSpecialHarvestTool(stack, state)) {
            result = true;
        }
        // Vanilla supplies three tier tags. Source groups and higher GT levels carry their own requirement.
        if (enforceLevel && actual < level && (actual >= 0 || level > 3)) {
            result = false;
        }
        return result;
    }

    private static int knownHarvestLevel(ItemStack stack) {
        if (GTToolHelper.isTool(stack)) {
            return GTToolHelper.getHarvestLevel(stack);
        }
        // The head remains available for addon subclasses without a GT6CE catalog entry.
        if (stack.getItem() instanceof ElectricToolItem electric) {
            return electric.hasHead(stack) ? electric.headMaterial(stack).getToolQuality() : -1;
        }
        if (stack.getItem() instanceof TieredItem tiered) {
            return GTToolHelper.vanillaHarvestLevel(tiered.getTier());
        }
        return -1;
    }
}
