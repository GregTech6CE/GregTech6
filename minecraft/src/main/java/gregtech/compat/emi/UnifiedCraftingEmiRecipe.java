package gregtech.compat.emi;

import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.WidgetHolder;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.RemainderSpec;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.SyntheticRecipeFactory;
import gregtech.compat.common.dynamic.TransferPolicy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.jetbrains.annotations.Nullable;

/**
 * Unified EMI crafting recipe adapter driven by a viewer-neutral {@link CraftingDisplaySpec}.
 *
 * <p>Always renders in {@link VanillaEmiRecipeCategories#CRAFTING}, delegates grid geometry and
 * {@code canFit} to {@link GridShape}, applies bounds-safe remainders via
 * {@link EmiCraftingRemainders}, renders synchronized cycling slots via
 * {@link SyncedCycleSlotWidget}, and enforces BoM / {@code recipeContext} / AE2 backing guards.</p>
 */
final class UnifiedCraftingEmiRecipe extends EmiBridge.BackingCraftingRecipe {
    private final CraftingDisplaySpec spec;
    private final boolean staticSummary;
    private final List<EmiStack> exposedOutputs;
    private final EmiStack displayOutput;
    private final int recipeSeed;
    private @Nullable RemainderSpec resolvedRemainder;
    private @Nullable List<List<EmiIngredient>> remainderFrames;

    private UnifiedCraftingEmiRecipe(CraftingDisplaySpec spec, boolean staticSummary) {
        super(
                buildInputs(Objects.requireNonNull(spec, "spec")),
                spec.output().isEmpty() ? EmiStack.EMPTY : EmiStack.of(spec.output()),
                spec.id(),
                spec.shape().shapeless(),
                null);
        this.spec = spec;
        this.staticSummary = staticSummary;
        this.displayOutput = this.output;
        this.exposedOutputs = buildExposedOutputs(spec);
        this.recipeSeed = spec.id().hashCode();
        applyRemainders();
    }

    static UnifiedCraftingEmiRecipe staticSummary(CraftingDisplaySpec spec) {
        return new UnifiedCraftingEmiRecipe(spec, true);
    }

    static UnifiedCraftingEmiRecipe dynamic(CraftingDisplaySpec spec) {
        return new UnifiedCraftingEmiRecipe(spec, false);
    }

    CraftingDisplaySpec spec() {
        return spec;
    }

    String familyId() {
        return spec.familyId();
    }

    boolean isStaticSummary() {
        return staticSummary;
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return VanillaEmiRecipeCategories.CRAFTING;
    }

    @Override
    public boolean canFit(int width, int height) {
        return spec.shape().canFit(width, height);
    }

    @Override
    public List<EmiStack> getOutputs() {
        return exposedOutputs;
    }

    @Override
    public boolean supportsRecipeTree() {
        return spec.effectiveSupportsRecipeTree();
    }

    @Override
    protected @Nullable RecipeLookupCompat.CraftingEntry resolveBacking() {
        if (spec.transferPolicy() != TransferPolicy.FULL_CRAFTING_AND_PATTERN) {
            return null;
        }
        CraftingRecipe backing = SyntheticRecipeFactory.create(spec);
        return backing == null ? null : new RecipeLookupCompat.CraftingEntry(spec.id(), backing);
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        widgets.addTexture(EmiTexture.EMPTY_ARROW, 60, 18);
        if (shapeless) {
            widgets.addTexture(EmiTexture.SHAPELESS, 97, 0);
        }

        CycleSpec.CorrelatedFrames correlated =
                spec.cycle() instanceof CycleSpec.CorrelatedFrames frames && frames.frameCount() > 0 ? frames : null;
        int slotOffset = computeShapedCenterOffset();
        List<SlotSpec> slotSpecs = spec.inputs();

        for (int visual = 0; visual < 9; visual++) {
            int x = (visual % 3) * 18;
            int y = (visual / 3) * 18;
            int source = visual + slotOffset;
            if (source < 0 || source >= slotSpecs.size()) {
                widgets.addSlot(EmiStack.EMPTY, x, y);
                continue;
            }
            SlotSpec slotSpec = slotSpecs.get(source);
            if (correlated != null && slotSpec instanceof SlotSpec.Cycled cycled) {
                widgets.add(new SyncedCycleSlotWidget(
                        correlated, recipeSeed, cycledInputFrames(correlated, source, cycled), x, y));
            } else {
                widgets.addSlot(input.get(source), x, y);
            }
        }

        SlotWidget outputWidget;
        if (correlated != null) {
            outputWidget = new SyncedCycleSlotWidget(
                            correlated, recipeSeed, buildCycledOutputFrames(correlated), 92, 14)
                    .large(true);
        } else {
            outputWidget = new SlotWidget(displayOutput, 92, 14).large(true);
        }
        // Guard: only attach recipeContext when getOutputs() is non-empty so EMI's tree keybind
        // cannot invoke BoM.setGoal(this) on an empty-output recipe.
        if (!getOutputs().isEmpty()) {
            outputWidget.recipeContext(this);
        }
        widgets.add(outputWidget);
    }

    private void applyRemainders() {
        if (!spec.hasRemainderSlots()) {
            return;
        }
        RemainderSpec remainder = spec.remainder();
        if (remainder == null && spec.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN) {
            CraftingRecipe backing = SyntheticRecipeFactory.create(spec);
            if (backing != null) {
                remainder = RemainderSpec.ofBacking(backing);
            }
        }
        if (remainder == null) {
            return;
        }
        resolvedRemainder = remainder;
        List<SlotSpec> slotSpecs = spec.inputs();
        EmiCraftingRemainders.apply(
                remainder,
                this.input,
                slot -> slot >= 0
                        && slot < slotSpecs.size()
                        && slotSpecs.get(slot).returnsRemainder());
    }

    private int computeShapedCenterOffset() {
        if (shapeless) {
            return 0;
        }
        int offset = 0;
        if (canFit(1, 3) && areColumnsEmpty(1, 2)) {
            offset -= 1;
        }
        if (canFit(3, 1) && areRowsEmpty(1, 2)) {
            offset -= 3;
        }
        return offset;
    }

    private boolean areColumnsEmpty(int colA, int colB) {
        List<SlotSpec> slotSpecs = spec.inputs();
        for (int row = 0; row < 3; row++) {
            int idxA = row * 3 + colA;
            int idxB = row * 3 + colB;
            if ((idxA < slotSpecs.size() && !slotSpecs.get(idxA).isEmpty())
                    || (idxB < slotSpecs.size() && !slotSpecs.get(idxB).isEmpty())) {
                return false;
            }
        }
        return true;
    }

    private boolean areRowsEmpty(int rowA, int rowB) {
        List<SlotSpec> slotSpecs = spec.inputs();
        for (int col = 0; col < 3; col++) {
            int idxA = rowA * 3 + col;
            int idxB = rowB * 3 + col;
            if ((idxA < slotSpecs.size() && !slotSpecs.get(idxA).isEmpty())
                    || (idxB < slotSpecs.size() && !slotSpecs.get(idxB).isEmpty())) {
                return false;
            }
        }
        return true;
    }

    private static List<EmiIngredient> buildInputs(CraftingDisplaySpec spec) {
        List<SlotSpec> slotSpecs = spec.inputs();
        var ingredients = new ArrayList<EmiIngredient>(slotSpecs.size());
        for (SlotSpec slot : slotSpecs) {
            ingredients.add(toEmiIngredient(slot, spec.cycle()));
        }
        return List.copyOf(ingredients);
    }

    private static EmiIngredient toEmiIngredient(SlotSpec slot, @Nullable CycleSpec cycle) {
        if (slot instanceof SlotSpec.Empty) {
            return EmiStack.EMPTY;
        }
        if (slot instanceof SlotSpec.Exact exact) {
            return exact.stack().isEmpty() ? EmiStack.EMPTY : EmiStack.of(exact.stack());
        }
        if (slot instanceof SlotSpec.Tag tag) {
            EmiIngredient tagged = EmiIngredient.of(tag.tag());
            if (!tagged.isEmpty() || tag.previewStacks().isEmpty()) {
                return tagged;
            }
            return ofItemStacks(tag.previewStacks());
        }
        if (slot instanceof SlotSpec.Candidates candidates) {
            return ofItemStacks(candidates.stacks());
        }
        if (slot instanceof SlotSpec.Cycled cycled) {
            if (!cycled.indexStacks().isEmpty()) {
                return ofItemStacks(cycled.indexStacks());
            }
            if (cycle instanceof CycleSpec.CorrelatedFrames correlated && correlated.frameCount() > 0) {
                var frameStacks = new ArrayList<ItemStack>(correlated.frameCount());
                for (var frame : correlated.frames()) {
                    ItemStack stack = frame.inputAt(cycled.cycleSlotIndex());
                    if (stack != null && !stack.isEmpty()) {
                        frameStacks.add(stack);
                    }
                }
                return ofItemStacks(frameStacks);
            }
            return EmiStack.EMPTY;
        }
        return EmiStack.EMPTY;
    }

    private static EmiIngredient ofItemStacks(List<ItemStack> stacks) {
        if (stacks == null || stacks.isEmpty()) {
            return EmiStack.EMPTY;
        }
        var emiStacks = new ArrayList<EmiStack>(stacks.size());
        for (ItemStack stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                emiStacks.add(EmiStack.of(stack));
            }
        }
        if (emiStacks.isEmpty()) {
            return EmiStack.EMPTY;
        }
        // Use MachineEmiIngredient instead of EmiIngredient.of(List) so EMI does not silently fold
        // multi-item tool/handle lists into a static, non-cycling TagEmiIngredient.
        return emiStacks.size() == 1 ? emiStacks.get(0) : new MachineEmiIngredient(emiStacks, 1);
    }

    private static List<EmiStack> buildExposedOutputs(CraftingDisplaySpec spec) {
        if (!spec.exposeInOutputIndex()) {
            return List.of();
        }
        List<ItemStack> raw = spec.effectiveIndexOutputs();
        var result = new ArrayList<EmiStack>(raw.size());
        for (ItemStack stack : raw) {
            if (stack != null && !stack.isEmpty()) {
                result.add(EmiStack.of(stack));
            }
        }
        return result.isEmpty() ? List.of() : List.copyOf(result);
    }

    /** Cycled frames for one grid slot, carrying per-frame remainders when the slot returns an item. */
    private List<EmiIngredient> cycledInputFrames(
            CycleSpec.CorrelatedFrames correlated, int source, SlotSpec.Cycled cycled) {
        if (!cycled.returnsRemainder() || resolvedRemainder == null) {
            return buildCycledInputFrames(correlated, cycled.cycleSlotIndex());
        }
        var frames = remainderFrames(correlated);
        var result = new ArrayList<EmiIngredient>(frames.size());
        for (var frame : frames) {
            result.add(frame.get(source));
        }
        return List.copyOf(result);
    }

    /** Resolve remainders frame by frame, with every correlated slot showing that frame's stack. */
    private List<List<EmiIngredient>> remainderFrames(CycleSpec.CorrelatedFrames correlated) {
        if (remainderFrames != null) {
            return remainderFrames;
        }
        List<SlotSpec> slotSpecs = spec.inputs();
        var all = new ArrayList<List<EmiIngredient>>(correlated.frameCount());
        for (var frame : correlated.frames()) {
            var grid = new ArrayList<EmiIngredient>(slotSpecs.size());
            for (int slot = 0; slot < slotSpecs.size(); slot++) {
                if (slotSpecs.get(slot) instanceof SlotSpec.Cycled cycled) {
                    ItemStack stack = frame.inputAt(cycled.cycleSlotIndex());
                    grid.add(stack == null || stack.isEmpty() ? EmiStack.EMPTY : EmiStack.of(stack));
                } else {
                    grid.add(input.get(slot));
                }
            }
            EmiCraftingRemainders.apply(
                    resolvedRemainder,
                    grid,
                    slot -> slot >= 0
                            && slot < slotSpecs.size()
                            && slotSpecs.get(slot) instanceof SlotSpec.Cycled cycled
                            && cycled.returnsRemainder());
            all.add(List.copyOf(grid));
        }
        remainderFrames = List.copyOf(all);
        return remainderFrames;
    }

    private static List<EmiIngredient> buildCycledInputFrames(
            CycleSpec.CorrelatedFrames correlated, int cycleSlotIndex) {
        var result = new ArrayList<EmiIngredient>(correlated.frameCount());
        for (var frame : correlated.frames()) {
            ItemStack stack = frame.inputAt(cycleSlotIndex);
            result.add(stack == null || stack.isEmpty() ? EmiStack.EMPTY : EmiStack.of(stack));
        }
        return List.copyOf(result);
    }

    private static List<EmiIngredient> buildCycledOutputFrames(CycleSpec.CorrelatedFrames correlated) {
        var result = new ArrayList<EmiIngredient>(correlated.frameCount());
        for (var frame : correlated.frames()) {
            ItemStack stack = frame.output();
            result.add(stack == null || stack.isEmpty() ? EmiStack.EMPTY : EmiStack.of(stack));
        }
        return List.copyOf(result);
    }
}
