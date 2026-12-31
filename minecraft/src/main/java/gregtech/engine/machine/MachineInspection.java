package gregtech.engine.machine;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.inventory.GTItemHandler;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** On-demand observations only: no mutable slots, control handles or recipe lookup. */
public interface MachineInspection {
    BasicMachineSpec spec();

    FluidAmount getFluidInTank(int tank);

    long fluidDisplayCapacity(int tank);

    record Status(boolean enabled, boolean active, long progress, long progressMax) {}

    /** The visible input count includes potion slots. Only nonempty stacks are sent. */
    record Items(int slots, List<ItemStack> inputs, List<ItemStack> outputs, List<ItemStack> program) {
        public static Items copyOf(GTItemHandler view, int inputs, @Nullable GTItemHandler program) {
            return new Items(
                    inputs,
                    copy(view, 0, inputs),
                    copy(view, inputs, view.getSlots()),
                    program == null ? List.of() : copy(program, 0, 1));
        }

        private static List<ItemStack> copy(GTItemHandler handler, int first, int end) {
            var stacks = new ArrayList<ItemStack>();
            int limit = Math.min(handler.getSlots(), end);
            for (int i = first; i < limit; i++) {
                var stack = handler.getStackInSlot(i);
                if (!stack.isEmpty()) stacks.add(stack.copy());
            }
            return List.copyOf(stacks);
        }
    }

    Status inspectionStatus();

    Items inspectionItems();

    double averageEnergyInput();

    boolean isEnergyOverloaded();

    boolean isEnergyInsufficient();

    long minimumEnergy();

    int parallelCount();

    @Nullable
    RecipeProcessor.RecipeDetails recipeDetails();

    List<ItemStack> inspectionPendingItems();

    List<FluidAmount> inspectionPendingFluids();

    int inspectionPendingItemCount();
}
