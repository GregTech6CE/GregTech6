package gregtech.engine.machine;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.inventory.menu.MachineMenuHost;
import gregtech.engine.machine.runtime.PartContext;
import gregtech.engine.recipe.MachineWorkOutputs;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.world.item.ItemStack;

/** Shared display and pending-output snapshots. A timed job has no per-tick energy input. */
public abstract class MachineObservation implements MachineInspection {
    private final PartContext context;
    private final MachineMenuHost menu;
    private final MachineInventory inventory;
    private final ControlPanel control;

    protected MachineObservation(
            PartContext context, MachineMenuHost menu, MachineInventory inventory, ControlPanel control) {
        this.context = context;
        this.menu = menu;
        this.inventory = inventory;
        this.control = control;
    }

    protected abstract @Nullable MachineWorkOutputs pending();

    @Override
    public BasicMachineSpec spec() {
        return menu.spec();
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        return inventory.getFluidInTank(tank);
    }

    @Override
    public long fluidDisplayCapacity(int tank) {
        return menu.fluidDisplayCapacity(tank);
    }

    @Override
    public Status inspectionStatus() {
        var view = control.view();
        if (!context.revalidate() || !view.available()) return new Status(false, false, 0, 0);
        return new Status(view.enabled(), view.active(), view.progress(), view.progressMax());
    }

    @Override
    public Items inspectionItems() {
        return Items.copyOf(inventory.itemView(), inventory.inputCount(), menu.autocraftingProgram());
    }

    @Override
    public List<ItemStack> inspectionPendingItems() {
        var products = pending();
        return products == null ? List.of() : products.inspectionItems(24);
    }

    @Override
    public List<FluidAmount> inspectionPendingFluids() {
        var products = pending();
        return products == null ? List.of() : products.inspectionFluids(16);
    }

    @Override
    public int inspectionPendingItemCount() {
        var products = pending();
        return products == null ? 0 : products.pendingItemStacks();
    }

    @Override
    public double averageEnergyInput() {
        return 0;
    }

    @Override
    public boolean isEnergyOverloaded() {
        return false;
    }

    @Override
    public boolean isEnergyInsufficient() {
        return false;
    }

    @Override
    public long minimumEnergy() {
        return 0;
    }

    @Override
    public int parallelCount() {
        return 1;
    }

    @Override
    public @Nullable RecipeProcessor.RecipeDetails recipeDetails() {
        return null;
    }
}
