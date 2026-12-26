package gregtech.engine.machine;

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

    private final BlockEntity owner;
    private final MachineEnergyPort energy;
    private final ControlPanel.Activity activity;
    private final Rules rules;
    private final Runnable autoIO;
    private final Runnable changed;
    private final Binding binding = new Binding();
    private final RecipeProcessor processor = new RecipeProcessor(binding, binding, binding);
    private BasicMachineSpec spec;
    private MachineInventory inventory;
    private boolean limitFluidOutputs;
    private boolean stepping;
    private boolean possible;

    public RecipeLine(
            BlockEntity owner,
            MachineEnergyPort energy,
            ControlPanel.Activity activity,
            Rules rules,
            Runnable autoIO,
            Runnable changed) {
        this.owner = owner;
        this.energy = energy;
        this.activity = activity;
        this.rules = rules;
        this.autoIO = autoIO;
        this.changed = changed;
    }

    /** Legacy hosts can receive their specification after construction or after reading the job. */
    public void configure(BasicMachineSpec spec, MachineInventory inventory, boolean limitFluidOutputs) {
        this.spec = spec;
        this.inventory = inventory;
        this.limitFluidOutputs = limitFluidOutputs;
        possible = false;
        processor.invalidate();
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
        if (spec == null || owner.isRemoved() || level.isClientSide) return;
        if (stepping) throw new IllegalStateException("Reentrant recipe step");
        stepping = true;
        try {
            energy.supply(level, binding.usesTimeEnergy(), activity.running() || inventoryChanged);
            if (owner.isRemoved()) return;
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
                changed.run();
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
            changed.run();
            return;
        }
        if (processor.advance(supplied)) {
            boolean finished = processor.flushOutputs();
            owner.setChanged();
            if (finished) {
                activity.complete();
                processor.reset();
                energy.clearStartup();
                // Coke ovens renew ignition before checking the next batch in this same tick.
                rules.onFinished.run();
                if (supplied > 0 && !owner.isRemoved() && !processor.hasJob()) tryStart();
            } else {
                processor.holdAtTotal();
            }
        }
        if (!owner.isRemoved()) autoIO.run();
        changed.run();
    }

    /** Direct specification and store references keep the processor usable without a specific BE subclass. */
    private final class Binding implements RecipeProcessor.Config, RecipeProcessor.IO, RecipeProcessor.Gate {
        public RecipeMap recipeMap() {
            return spec == null ? null : spec.recipeMap();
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
            owner.setChanged();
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
            if (spec == null || spec.minimumLightAbove() <= 0 || level() == null) return true;
            var above = owner.getBlockPos().above();
            return level().hasChunkAt(above) && level().getRawBrightness(above, 0) >= spec.minimumLightAbove();
        }
    }
}
