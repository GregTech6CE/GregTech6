package gregtech.event;

import gregtech.GregTechConfig;
import gregtech.bridge.tool.ToolDamage;
import gregtech.content.item.behavior.BehaviorFlintAndTinder;
import gregtech.platform.BlockRightClickContext;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;

/** Roll once before vanilla or machine-specific block ignition, not on entity use. */
public final class VanillaFlintAndSteelHandler {
    private VanillaFlintAndSteelHandler() {}

    public static void ignite(BlockRightClickContext event) {
        var level = event.level();
        var player = event.player();
        var held = player.getItemInHand(event.hand());
        if (level.isClientSide
                || !held.is(Items.FLINT_AND_STEEL)
                || player.getAbilities().instabuild
                || !player.mayBuild()
                || !level.mayInteract(player, event.pos())
                || !GregTechConfig.Rule.RANDOMIZE_VANILLA_FLINT_AND_STEEL.enabled()) return;
        if (level.random.nextInt(100) < BehaviorFlintAndTinder.DEFAULT_FLINT_CHANCE) return;
        event.cancel(InteractionResult.CONSUME);
        ToolDamage.hurtAndBreak(held, 1, player, event.hand());
    }
}
