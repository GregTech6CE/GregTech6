package gregtech.gametest;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

final class FluidToolAccessTestSupport {
    private FluidToolAccessTestSupport() {}

    static FluidPipeBlockEntity verticalPipe(GameTestHelper helper, int x, int z) {
        return FluidNetworkTests.pipe(helper, x, z, "pipe_large_steel", Direction.UP, Direction.DOWN);
    }

    static ItemStack containerWithFluid(ItemStack stack, Fluid fluid, int amount) {
        return containerWithFluid(stack, FluidAmount.of(fluid, amount));
    }

    static ItemStack containerWithFluid(ItemStack stack, FluidAmount fluid) {
        var handler = StackCompat.fluidHandlerOrThrow(stack.copyWithCount(1));
        int filled = handler.fill(fluid, GTFluidHandler.FluidAction.EXECUTE);
        if (filled != fluid.amountInt()) {
            String msg = "Container " + stack + " only accepted " + filled + " of " + fluid.amount();
            throw new IllegalStateException(msg);
        }
        return handler.getContainer().copyWithCount(stack.getCount());
    }

    static FluidAmount containedFluid(ItemStack stack) {
        return StackCompat.fluidContained(stack);
    }

    static int countItem(Player player, Item item) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    static GTFluidHandler fluidCapability(ServerLevel level, BlockPos pos, Direction side) {
        return BlockCapabilities.fluidHandler(level, pos, side);
    }
}
