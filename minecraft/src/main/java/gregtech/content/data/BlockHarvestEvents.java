package gregtech.content.data;

import gregtech.content.block.machine.TankBlock;
import gregtech.content.block.misc.SpikeBlock;
import gregtech.content.item.ElectricToolItem;
import gregtech.engine.tool.GTToolHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
*///?} else {
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
//?}

/** Enforces GT harvest policy at the ordinary mining and block removal entry points. */
@EventBusSubscriber(modid = gregtech.engine.mod.GregTechIdentity.MOD_ID)
public final class BlockHarvestEvents {
    private BlockHarvestEvents() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void breakSpeed(PlayerEvent.BreakSpeed event) {
        if (!event.getEntity().isCreative()
                && rejectsDismantling(event.getEntity().getMainHandItem(), event.getState())) {
            event.setNewSpeed(0.0F);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void breakBlock(BlockEvent.BreakEvent event) {
        if (!event.getPlayer().isCreative()
                && rejectsDismantling(event.getPlayer().getMainHandItem(), event.getState())) {
            event.setCanceled(true);
        }
    }

    private static boolean rejectsDismantling(ItemStack stack, BlockState state) {
        return GTToolHelper.requiresDismantlingTool(state, stack) && !GTToolHelper.canDismantleWith(stack, state);
    }

    @SubscribeEvent
    public static void harvest(PlayerEvent.HarvestCheck event) {
        BlockState state = event.getTargetBlock();
        if (state.getBlock() instanceof TankBlock) {
            event.setCanHarvest(true);
            return;
        }
        ItemStack stack = event.getEntity().getMainHandItem();
        var oreDecision = OreHostHarvest.decision(stack, state);
        if (oreDecision.isPresent()) {
            event.setCanHarvest(oreDecision.get());
            return;
        }
        if (GTToolHelper.requiresDismantlingTool(state, stack)) {
            event.setCanHarvest(GTToolHelper.canDismantleWith(stack, state));
            return;
        }
        var original = BlockHarvestPolicy.source(state.getBlock());
        if (original.isPresent() && original.get().handHarvestable()) {
            event.setCanHarvest(true);
            return;
        }
        int level = BlockHarvestPolicy.level(state.getBlock());
        boolean enforceLevel = level > 3 || original.isPresent();
        if (stack.getItem() instanceof ElectricToolItem electric && electric.hasNativeHarvestRules()) {
            // The native default already asks the item whenever a block requires a correct tool.
            if (!state.requiresCorrectToolForDrops() && enforceLevel) {
                event.setCanHarvest(stack.isCorrectToolForDrops(state));
            }
            return;
        }

        boolean isSpike = state.getBlock() instanceof SpikeBlock;
        int actual = enforceLevel || isSpike ? knownHarvestLevel(stack) : -1;
        // Spike harvest levels follow the registered variant at this position.
        if (isSpike && actual >= 0) {
            event.setCanHarvest(stack.isCorrectToolForDrops(state) && actual >= SpikeHarvestPolicy.level(state));
            return;
        }
        if (original.isPresent()) {
            event.setCanHarvest(stack.isCorrectToolForDrops(state));
        }
        if (GTToolHelper.isSpecialHarvestTool(stack, state)) {
            event.setCanHarvest(true);
        }
        // Vanilla supplies three tier tags. Source groups and higher GT levels carry their own requirement.
        if (enforceLevel && actual < level && (actual >= 0 || level > 3)) {
            event.setCanHarvest(false);
        }
    }

    private static int knownHarvestLevel(ItemStack stack) {
        if (GTToolHelper.isTool(stack)) {
            return GTToolHelper.getHarvestLevel(stack);
        }
        // The head remains available for addon subclasses without a GT6CE catalog entry.
        if (stack.getItem() instanceof ElectricToolItem electric) {
            return electric.headMaterial(stack).getToolQuality();
        }
        if (stack.getItem() instanceof TieredItem tiered) {
            return GTToolHelper.vanillaHarvestLevel(tiered.getTier());
        }
        return -1;
    }
}
