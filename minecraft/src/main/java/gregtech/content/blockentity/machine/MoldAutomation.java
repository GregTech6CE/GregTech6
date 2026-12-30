package gregtech.content.blockentity.machine;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.MoltenFluidHandler;
import gregtech.engine.fluid.MoltenFluidPlans;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.ITileEntityMold;
import gregtech.engine.machine.crucible.MoldCastingRules;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/** Casting accepts a complete liquid portion and exposes only cooled, extractable products. */
public final class MoldAutomation implements GTFluidHandler, GTItemHandler {
    public interface Access extends ITileEntityMold {
        long fillMold(GTMaterial material, long amount, long temperature, int side, boolean execute);

        ItemStack automaticOutput();

        ItemStack extractAutomaticOutput(int count, boolean simulate);

        default int automaticOutputSlots() {
            return 1;
        }

        default ItemStack automaticOutput(int slot) {
            return slot == 0 ? automaticOutput() : ItemStack.EMPTY;
        }

        default ItemStack extractAutomaticOutput(int slot, int count, boolean simulate) {
            return slot == 0 ? extractAutomaticOutput(count, simulate) : ItemStack.EMPTY;
        }
    }

    static <M extends MachineBlockEntity & Access> void install(M mold) {
        var faces = new Faces(mold);
        mold.exposeFluids(faces::view);
        mold.exposeItems(faces::view);
    }

    private static final class Faces {
        private final Access mold;
        private final MoldAutomation[] views = new MoldAutomation[7];

        private Faces(Access mold) {
            this.mold = mold;
        }

        private MoldAutomation view(@Nullable Direction side) {
            int slot = side == null ? 6 : side.ordinal();
            if (views[slot] == null) views[slot] = new MoldAutomation(mold, side);
            return views[slot];
        }
    }

    private final Access mold;
    private final int side;

    private MoldAutomation(Access mold, @Nullable Direction side) {
        this.mold = mold;
        this.side = (side == null ? Direction.UP : side).ordinal();
    }

    @Override
    public int getSlots() {
        return mold.automaticOutputSlots();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return mold.automaticOutput(slot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return stack;
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return amount > 0 ? mold.extractAutomaticOutput(slot, amount, simulate) : ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return false;
    }

    @Override
    public int getTanks() {
        return 1;
    }
    // Casting contents are material units, not a drainable fluid tank.
    @Override
    public FluidAmount getFluidInTank(int tank) {
        return FluidAmount.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return tank == 0 ? MoltenFluidPlans.millibuckets(mold.getMoldRequiredMaterialUnits()) : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount fluid) {
        return tank == 0
                && mold.isMoldInputSide(side)
                && !fluid.isEmpty()
                && MoldCastingRules.canCast(MoltenFluidHandler.material(fluid));
    }

    @Override
    public int fill(FluidAmount fluid, FluidAction action) {
        if (!isFluidValid(0, fluid)) return 0;
        var material = MoltenFluidHandler.material(fluid);
        long temperature = Math.max(FluidCompat.temperature(fluid), material.getMeltingPoint());
        var ratio = MoltenFluidHandler.ratio(material, fluid);
        long available = MoltenFluidPlans.toUnits(fluid.amountInt(), ratio);
        long accepted = mold.fillMold(material, available, temperature, side, false);
        long charge = ratio.castingMillibuckets(accepted);
        // Lava's 9 U/bucket does not divide into whole mB per plate. GT6 rounds the
        // consumed charge up: never mint material, and never mutate on simulation.
        if (charge <= 0 || charge > fluid.amount()) return 0;
        int amount = (int) charge;
        if (action.execute() && mold.fillMold(material, accepted, temperature, side, true) != accepted)
            throw new IllegalStateException("Casting input changed during fluid transfer");
        return amount;
    }

    @Override
    public int minimumFillAmount(int simulatedFill) {
        // Simulation already priced exactly one casting, including fluid ratios and basin redirects.
        return simulatedFill;
    }

    @Override
    public FluidAmount drain(FluidAmount fluid, FluidAction action) {
        return FluidAmount.EMPTY;
    }

    @Override
    public FluidAmount drain(int amount, FluidAction action) {
        return FluidAmount.EMPTY;
    }
}
