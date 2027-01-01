package gregtech.engine.machine;

import gregtech.engine.machine.runtime.Change;
import gregtech.engine.machine.runtime.PartContext;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * A standard powered recipe workflow. The owner samples controls before calling {@link #step},
 * and handles cover work and visuals afterwards. Lines may share an inventory, but each needs
 * its own energy port because the port owns this job's startup debt and per-tick budget.
 */
public final class MachineRecipeLine {
    public record Rules(
            BooleanSupplier formed,
            BooleanSupplier enabled,
            BooleanSupplier startWhen,
            Runnable onFinished,
            BooleanSupplier emptyOutputsOnly,
            Supplier<ItemStack> program) {
        public static Rules standard() {
            return new Rules(() -> true, () -> true, () -> true, () -> {}, () -> false, () -> ItemStack.EMPTY);
        }
    }

    private final PartContext context;
    private final MachineEnergyPort energy;
    private final ControlPanel.Activity activity;
    private final Rules rules;
    private final Runnable autoIO;
    private final RecipeProcessor processor;
    private final BasicMachineSpec spec;
    private boolean stepping;
    private boolean possible;

    public MachineRecipeLine(
            PartContext context,
            BasicMachineSpec spec,
            MachineInventory inventory,
            MachineEnergyPort energy,
            ControlPanel.Activity activity,
            Rules rules,
            boolean limitFluidOutputs,
            Runnable autoIO) {
        this.context = context;
        energy.bindRecipeLine(context.owner());
        this.spec = spec;
        this.energy = energy;
        this.activity = activity;
        this.rules = rules;
        processor = new RecipeProcessor(context, spec, inventory, energy, rules, limitFluidOutputs);
        this.autoIO = autoIO;
    }

    public MachineEnergyPort energy() {
        return energy;
    }

    public void save(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        energy.save(tag);
        processor.save(tag, lookup);
    }

    public void load(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        possible = false;
        energy.load(tag);
        processor.load(tag, lookup);
        processor.sanitize();
        energy.sanitize(processor.hasPendingOutputs() && processor.hasJob());
    }

    public RecipeProcessor processor() {
        return processor;
    }

    /** Interest comes from attached detectors or controllers. Reads never start a job or roll outputs. */
    public void refreshPossible(boolean needed, boolean inventoryChanged) {
        if (!needed || processor.hasJob()) {
            possible = false;
            return;
        }
        if (!inventoryChanged && context.owner().getLevel().getGameTime() % 12 != 0) return;
        var evaluation = processor.evaluation();
        possible = evaluation != null && evaluation.parallel() > 0 && evaluation.cost() != null;
    }

    public boolean possible() {
        return possible || processor.hasJob();
    }

    /** Called once for an enabled line; the primary budget dissipates even on an idle tick. */
    public void step(Level level, boolean inventoryChanged, boolean constantEnergy) {
        if (stepping) throw new IllegalStateException("Reentrant recipe step");
        stepping = true;
        try {
            if (!energy.supply(level, spec.usesTimeEnergy(), activity.running() || inventoryChanged)) return;
            // Polling a neighbour can break the shell. Keep the job, but settle this tick's input.
            if (rules.formed.getAsBoolean()) process(constantEnergy);
            else activity.stop();
            energy.drain(spec.energyInMax());
        } finally {
            stepping = false;
        }
    }

    private void process(boolean constantEnergy) {
        // Retry only the rolled remainder, even if the primary input has since gone dark.
        if (processor.hasJob() && processor.progress() >= processor.totalWork()) {
            advance(0);
            activity.stop();
            return;
        }

        if (energy.stored() < Math.max(spec.energyInMin(), processor.minimumEnergy())) {
            if (constantEnergy && processor.hasJob() && processor.progress() > 0) {
                processor.loseProgress();
                context.changed(Change.SAVE);
            }
            activity.stop();
            return;
        }

        if (!processor.hasJob()) processor.startJob();
        activity.run(processor.hasJob());
        if (processor.hasJob()) advance(Math.min(spec.energyInMax(), energy.stored()));
        else autoIO.run();
    }

    private void advance(long supplied) {
        if (!energy.payStartup()) {
            context.changed(Change.SAVE);
            return;
        }
        if (processor.advance(supplied)) {
            boolean finished = processor.flushOutputs();
            context.changed(Change.INVENTORY);
            if (finished) {
                activity.complete();
                processor.reset();
                // Coke ovens renew ignition before checking the next batch in this same tick.
                rules.onFinished.run();
                if (supplied > 0 && context.canMutate() && !processor.hasJob()) processor.startJob();
            } else {
                processor.holdAtTotal();
            }
        }
        if (context.canMutate()) autoIO.run();
        context.changed(Change.SAVE);
    }
}
