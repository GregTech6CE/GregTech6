package gregtech.engine.inventory.menu;

import gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity;
import gregtech.content.registry.GTMenuTypes;
import gregtech.engine.fluid.FluidAmount;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Menu for configuring the locked fluid of a placed {@link CreativeFluidTankBlockEntity}. */
public final class CreativeFluidTankMenu extends AbstractContainerMenu {
    public static final int BUTTON_CLEAR = 0;

    private final @Nullable CreativeFluidTankBlockEntity tank;

    public CreativeFluidTankMenu(int id, Inventory inventory, BlockPos pos) {
        this(
                id,
                inventory,
                inventory.player.level().getBlockEntity(pos) instanceof CreativeFluidTankBlockEntity be ? be : null);
    }

    public CreativeFluidTankMenu(int id, Inventory inventory, @Nullable CreativeFluidTankBlockEntity tank) {
        super(GTMenuTypes.CREATIVE_FLUID_TANK.get(), id);
        this.tank = tank;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, 142));
        }
    }

    public FluidAmount lockedFluid() {
        return tank == null ? FluidAmount.EMPTY : tank.lockedFluid();
    }

    /** Server-authoritative creative-only fluid assignment (empty clears the tank). */
    public boolean trySetFluid(Player player, @Nullable FluidAmount fluid) {
        if (tank == null || !stillValid(player) || !player.getAbilities().instabuild) return false;
        tank.setLockedFluid(fluid);
        return true;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_CLEAR) {
            return trySetFluid(player, FluidAmount.EMPTY);
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return tank != null
                && !tank.isRemoved()
                && tank.getLevel() == player.level()
                && player.distanceToSqr(tank.getBlockPos().getCenter()) <= 64.0D;
    }
}
