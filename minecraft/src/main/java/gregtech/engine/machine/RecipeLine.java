package gregtech.engine.machine;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.MachineParts;
import gregtech.api.platform.machine.PartContext;
import gregtech.api.platform.machine.PartKey;
import gregtech.content.data.GregTechTags;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * A standard powered recipe workflow. The owner samples controls before calling {@link #step},
 * and handles cover work and visuals afterwards. No second inventory, job or startup ledger.
 */
public final class RecipeLine {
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
    private final BlockEntity owner;
    private final MachineEnergyPort energy;
    private final ControlPanel.Activity activity;
    private final Rules rules;
    private final Runnable autoIO;
    private final Binding binding = new Binding();
    private final RecipeProcessor processor = new RecipeProcessor(binding, binding, binding);
    private final BasicMachineSpec spec;
    private final MachineInventory inventory;
    private final boolean limitFluidOutputs;
    private boolean stepping;
    private boolean possible;

    /** Install just this job. The host chooses any shared stores, energy budget and tick order. */
    public static RecipeLine installProcess(
            MachineParts parts,
            PartKey<RecipeLine> key,
            BasicMachineSpec spec,
            MachineInventory inventory,
            MachineEnergyPort energy,
            ControlPanel.Activity activity,
            Rules rules,
            boolean limitFluidOutputs,
            Runnable autoIO) {
        return parts.add(
                key,
                context ->
                        new RecipeLine(context, spec, inventory, energy, activity, rules, limitFluidOutputs, autoIO));
    }

    private RecipeLine(
            PartContext context,
            BasicMachineSpec spec,
            MachineInventory inventory,
            MachineEnergyPort energy,
            ControlPanel.Activity activity,
            Rules rules,
            boolean limitFluidOutputs,
            Runnable autoIO) {
        this.context = context;
        this.owner = context.owner();
        this.spec = spec;
        this.inventory = inventory;
        this.energy = energy;
        this.activity = activity;
        this.rules = rules;
        this.limitFluidOutputs = limitFluidOutputs;
        this.autoIO = autoIO;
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
        if (!inventoryChanged && owner.getLevel().getGameTime() % 12 != 0) return;
        var evaluation = processor.evaluation();
        possible = evaluation != null && evaluation.parallel() > 0 && evaluation.cost() != null;
    }

    public boolean possible() {
        return possible || processor.hasJob();
    }

    /** Called once for an enabled line; the primary budget dissipates even on an idle tick. */
    public void step(Level level, boolean inventoryChanged, boolean constantEnergy) {
        if (owner.getLevel() != level || !context.canMutate()) return;
        if (stepping) throw new IllegalStateException("Reentrant recipe step");
        stepping = true;
        try {
            if (!energy.supply(level, binding.usesTimeEnergy(), activity.running() || inventoryChanged)
                    || !context.canMutate()) return;
            process(constantEnergy);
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

        if (!processor.hasJob()) tryStart();
        activity.run(processor.hasJob());
        if (processor.hasJob()) advance(Math.min(spec.energyInMax(), energy.stored()));
        else autoIO.run();
    }

    private void tryStart() {
        if (processor.startJob() == RecipeProcessor.StartResult.NO_RECIPE) energy.clearStartup();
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
                energy.clearStartup();
                // Coke ovens renew ignition before checking the next batch in this same tick.
                rules.onFinished.run();
                if (supplied > 0 && context.canMutate() && !processor.hasJob()) tryStart();
            } else {
                processor.holdAtTotal();
            }
        }
        if (context.canMutate()) autoIO.run();
        context.changed(Change.SAVE);
    }

    /** Direct specification and store references keep the processor usable without a specific BE subclass. */
    private final class Binding implements RecipeProcessor.Config, RecipeProcessor.IO, RecipeProcessor.Gate {
        public RecipeMap recipeMap() {
            return spec.recipeMap();
        }

        public boolean searchOutputTanks() {
            return spec.searchOutputTanks();
        }

        public boolean exclusiveOutputs() {
            return spec.exclusiveOutputs();
        }

        public boolean requireEmptyOutputs() {
            return rules.emptyOutputsOnly.getAsBoolean();
        }

        public int parallelLimit() {
            return spec.parallelLimit();
        }

        public boolean limitFluidOutputAccumulation() {
            return limitFluidOutputs;
        }

        public boolean parallelScalesDuration() {
            return spec.parallelScalesDuration();
        }

        public boolean cheapOverclocking() {
            return spec.cheapOverclocking();
        }

        public boolean usesTimeEnergy() {
            return spec.energyTag() == GregTechTags.Energy.TU;
        }

        public int efficiency() {
            return spec.processingEfficiency();
        }

        public long inputMinimum() {
            return spec.energyInMin();
        }

        public long inputMaximum() {
            return spec.energyInMax();
        }

        public long nominalEnergyInput() {
            return spec.energyIn();
        }

        public long startupEnergyFor(Recipe recipe) {
            var auxiliary = spec.auxiliaryEnergy();
            return auxiliary != null && auxiliary.startup() ? Math.max(0, recipe.specialValue) : 0;
        }

        public MachineInventory inventory() {
            return inventory;
        }

        public Level level() {
            return owner.getLevel();
        }

        public BlockEntity owner() {
            return owner;
        }

        public ItemStack autocraftingProgram() {
            return rules.program.get();
        }

        public void setStartupEnergy(long value) {
            energy.setStartup(value);
        }

        public void clearStartupEnergy() {
            energy.clearStartup();
        }

        public void markJobStarted() {
            context.changed(Change.INVENTORY);
        }

        public boolean structureComplete() {
            return rules.formed.getAsBoolean();
        }

        public boolean switchesAllowRunning() {
            return rules.enabled.getAsBoolean();
        }

        public boolean recipeStartAllowed() {
            return rules.startWhen.getAsBoolean();
        }

        /** Ignore nighttime sky darkening, without loading the neighbouring chunk. */
        public boolean lightAllowsStart() {
            if (spec.minimumLightAbove() <= 0 || level() == null) return true;
            var above = owner.getBlockPos().above();
            return level().hasChunkAt(above) && level().getRawBrightness(above, 0) >= spec.minimumLightAbove();
        }
    }
}
