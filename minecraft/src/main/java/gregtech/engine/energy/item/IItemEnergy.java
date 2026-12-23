package gregtech.engine.energy.item;

import gregtech.api.energy.EnergyType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Item charge API (GT6 {@code IItemEnergy}). */
public interface IItemEnergy {

    /** Apply a fuel-cell empty-shell replacement to the owning slot after an executed transfer. */
    default ItemStack afterEnergyTransfer(ItemStack stack) {
        return stack;
    }

    boolean isEnergyType(ItemStack stack, EnergyType energyType);

    /** Theoretical capability, independent of current charge or free capacity. */
    default boolean canEnergyInjection(ItemStack stack, EnergyType type, long size) {
        return stack.getCount() == 1 && size > 0 && isEnergyType(stack, type);
    }

    default boolean canEnergyExtraction(ItemStack stack, EnergyType type, long size) {
        return canEnergyInjection(stack, type, size);
    }

    long getEnergyCapacity(ItemStack stack, EnergyType energyType);

    long getEnergyStored(ItemStack stack, EnergyType energyType);

    long doEnergyInjection(
            EnergyType energyType,
            ItemStack stack,
            long size,
            long amount,
            Level level,
            BlockPos pos,
            boolean doInject);

    long doEnergyExtraction(
            EnergyType energyType,
            ItemStack stack,
            long size,
            long amount,
            Level level,
            BlockPos pos,
            boolean doExtract);
}
