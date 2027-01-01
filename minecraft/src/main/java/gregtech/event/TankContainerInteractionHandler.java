package gregtech.event;

import gregtech.GregTechConfig;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.blockentity.machine.MultiblockTankControllerBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.engine.fluid.FluidContainerInteraction;
import gregtech.platform.BlockRightClickContext;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Gate the player click, leaving the tank capability available to taps, funnels and automation. */
public final class TankContainerInteractionHandler {
    private TankContainerInteractionHandler() {}

    public static void use(BlockRightClickContext event) {
        if (!GregTechConfig.Rule.TANKS_REQUIRE_FLUID_TOOLS.enabled()
                || event.player().isSpectator()) return;
        var held = event.itemStack();
        // Pre-filled creative fluid tanks act as direct editing tools, not survival vessels.
        if (gregtech.engine.fluid.CreativeFluidTankData.hasFluid(held)) return;
        if (held.isEmpty() || !tank(event.level().getBlockEntity(event.pos()))) return;
        // Empty tank block items (ordinary tanks & empty creative tanks) place directly onto tanks.
        if (FluidContainerInteraction.isEmptyTankBlockItem(held)) {
            event.denyBlockUse();
            return;
        }
        if (StackCompat.fluidHandler(held.copyWithCount(1)) == null) return;
        if (event.player().isShiftKeyDown() && held.getItem() instanceof BlockItem) {
            // Sneaking still places a portable container instead of pouring its contents.
            event.denyBlockUse();
            return;
        }
        // Consume the click as well, otherwise BucketItem may spill water next to the refused tank.
        event.cancel(InteractionResult.SUCCESS);
    }

    private static boolean tank(BlockEntity entity) {
        if (entity instanceof MultiblockPortBlockEntity port) entity = port.sensorTarget();
        return entity instanceof TankBlockEntity || entity instanceof MultiblockTankControllerBlockEntity;
    }
}
