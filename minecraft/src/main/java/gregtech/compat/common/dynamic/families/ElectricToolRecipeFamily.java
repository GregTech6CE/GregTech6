package gregtech.compat.common.dynamic.families;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.ElectricToolModularCatalog;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.DynamicRecipeFamily;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.RemainderSpec;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.item.ChemicalBatteryItem;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTItems;
import gregtech.content.tool.ElectricToolAssembly;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Modular (shapeless) and 3x3 direct assembly of electric tools in the vanilla crafting category.
 *
 * <p>EMI registers two compact summaries per tool (modular and direct) whose head, battery and
 * assembled-tool slots cycle in lockstep. Focusing a concrete assembled tool or a concrete head
 * material resolves exact single-material rows backed by transient vanilla recipes, so crafting
 * transfer and pattern encoding work in both viewers. Focusing a material-agnostic component
 * (empty chassis, battery, fixed direct-assembly part) resolves the summaries.</p>
 */
public final class ElectricToolRecipeFamily implements DynamicRecipeFamily {
    public static final String FAMILY_ID = "electric_tools";

    private record HeadEntry(GTMaterial material, ItemStack stack) {}

    @Override
    public String familyId() {
        return FAMILY_ID;
    }

    @Override
    public Tier tier() {
        return Tier.TIER_2_FOCUS_EXACT;
    }

    @Override
    public boolean hidesNativeRecipe(ResourceLocation id) {
        return ElectricToolAssembly.MODULAR_RECIPE_ID.equals(id) || ElectricToolAssembly.DIRECT_RECIPE_ID.equals(id);
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
        boolean modular = ElectricToolModularCatalog.isModularActive(manager);
        boolean direct = ElectricToolModularCatalog.isDirectActive(manager);
        if (!modular && !direct) return List.of();
        var specs = new ArrayList<CraftingDisplaySpec>();
        for (var assembly : ElectricToolAssembly.values()) {
            specs.addAll(summaries(assembly, null, modular, direct));
        }
        return List.copyOf(specs);
    }

    /**
     * Lockstep summaries (modular and/or direct) for one tool. A focused battery narrows the battery
     * column to that battery and builds the assembled tools with it.
     */
    private static List<CraftingDisplaySpec> summaries(
            ElectricToolAssembly assembly,
            @Nullable ChemicalBatteryItem focusedBattery,
            boolean modular,
            boolean direct) {
        List<ChemicalBatteryItem> batteries =
                focusedBattery != null ? List.of(focusedBattery) : assembly.compatibleBatteries();
        List<HeadEntry> heads = validHeads(assembly);
        if (batteries.isEmpty() || heads.isEmpty()) return List.of();

        var headStacks = new ArrayList<ItemStack>(heads.size());
        for (var head : heads) headStacks.add(head.stack().copy());
        var batteryStacks = new ArrayList<ItemStack>(batteries.size());
        for (var battery : batteries) batteryStacks.add(new ItemStack(battery));

        ChemicalBatteryItem defaultBattery = focusedBattery != null ? focusedBattery : assembly.defaultBattery();
        var frames = new ArrayList<CycleSpec.CorrelatedFrames.Frame>();
        var indexOutputs = new ArrayList<ItemStack>();
        int frameCount = Math.max(heads.size(), batteries.size());
        for (int i = 0; i < frameCount; i++) {
            var head = heads.get(i % heads.size());
            var battery = batteries.get(i % batteries.size());
            var output = assembly.item().assembled(head.material(), battery, 0L);
            frames.add(
                    new CycleSpec.CorrelatedFrames.Frame(List.of(head.stack().copy(), new ItemStack(battery)), output));
        }
        // Every material stays reachable through the default battery when focus hooks are disabled.
        for (var head : heads) {
            indexOutputs.add(assembly.item().assembled(head.material(), defaultBattery, 0L));
        }
        for (int i = 0; i < frameCount; i++) {
            if (batteries.get(i % batteries.size()) != defaultBattery) {
                indexOutputs.add(frames.get(i).output().copy());
            }
        }
        var cycle = new CycleSpec.CorrelatedFrames(CycleSpec.Mode.ROTATING, frames);
        ItemStack output = assembly.item().assembled(representative(heads), defaultBattery, 0L);

        var specs = new ArrayList<CraftingDisplaySpec>(2);
        if (modular) {
            var inputs = new ArrayList<SlotSpec>(assembly.headInputCount() + 2);
            inputs.add(SlotSpec.Exact.of(assembly.canonicalEmptyChassis()));
            for (int i = 0; i < assembly.headInputCount(); i++) {
                inputs.add(new SlotSpec.Cycled(0, headStacks, false));
            }
            inputs.add(new SlotSpec.Cycled(1, batteryStacks, false));
            specs.add(summarySpec(
                    summaryId(assembly.modularSummaryRecipeId(), focusedBattery),
                    GridShape.shapeless(inputs.size()),
                    inputs,
                    output,
                    indexOutputs,
                    cycle));
        }
        if (direct) {
            var grid = directInputs(assembly, null, null, true);
            if (grid != null) {
                specs.add(summarySpec(
                        summaryId(assembly.directSummaryRecipeId(), focusedBattery),
                        directShape(),
                        grid.withCycled(headStacks, batteryStacks),
                        output,
                        indexOutputs,
                        cycle));
            }
        }
        return specs;
    }

    private static CraftingDisplaySpec summarySpec(
            ResourceLocation id,
            GridShape shape,
            List<SlotSpec> inputs,
            ItemStack output,
            List<ItemStack> indexOutputs,
            CycleSpec cycle) {
        return new CraftingDisplaySpec(
                id,
                FAMILY_ID,
                shape,
                inputs,
                output,
                indexOutputs,
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                cycle,
                null);
    }

    private static ResourceLocation summaryId(ResourceLocation base, @Nullable ChemicalBatteryItem battery) {
        String path = "/" + base.getPath();
        if (battery != null)
            path += "/" + BuiltInRegistries.ITEM.getKey(battery).getPath();
        return Mc.gregtechId(path);
    }

    private static GTMaterial representative(List<HeadEntry> heads) {
        for (var head : heads) {
            if (head.material() == Materials.Steel) return head.material();
        }
        return heads.get(0).material();
    }

    private static List<HeadEntry> validHeads(ElectricToolAssembly assembly) {
        var heads = new ArrayList<HeadEntry>();
        for (var material : assembly.validMaterials()) {
            var stack = GTItems.getStack(assembly.inputHeadPrefix(), material, 1);
            if (stack.isEmpty() || assembly.headIngredient(material).isEmpty()) continue;
            heads.add(new HeadEntry(material, stack));
        }
        return heads;
    }

    @Override
    public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
        if (query == null || !query.isItem()) return LookupResult.EMPTY;
        ItemStack focus = query.item();
        if (focus == null || focus.isEmpty() || !singleItem(query, focus)) return LookupResult.EMPTY;
        boolean modular = ElectricToolModularCatalog.isModularActive(manager);
        boolean direct = ElectricToolModularCatalog.isDirectActive(manager);
        if (!modular && !direct) return LookupResult.EMPTY;
        return query.isOutput()
                ? lookupOutput(focus, modular, direct, manager)
                : lookupInput(focus, modular, direct, manager);
    }

    /** Ingredient-wide focuses (several distinct candidate items) stay on the summaries. */
    private static boolean singleItem(FocusQuery query, ItemStack focus) {
        for (var candidate : query.candidateItems()) {
            if (!candidate.isEmpty() && candidate.getItem() != focus.getItem()) return false;
        }
        return true;
    }

    private static LookupResult lookupOutput(
            ItemStack focus, boolean modular, boolean direct, @Nullable RecipeManager manager) {
        if (!(focus.getItem() instanceof ElectricToolItem electric) || !electric.hasHead(focus)) {
            return LookupResult.EMPTY;
        }
        var assembly = ElectricToolAssembly.byItem(electric);
        if (assembly == null) return LookupResult.EMPTY;
        GTMaterial material = electric.headMaterial(focus);
        if (!assembly.supportsMaterial(material)) return LookupResult.EMPTY;
        return LookupResult.exact(exactPair(assembly, material, electric.batteryItem(focus), modular, direct, manager));
    }

    private static LookupResult lookupInput(
            ItemStack focus, boolean modular, boolean direct, @Nullable RecipeManager manager) {
        if (focus.getItem() instanceof ElectricToolItem electric && !electric.hasHead(focus)) {
            if (!modular || !ElectricToolAssembly.isCanonicalChassisItem(electric)) return LookupResult.EMPTY;
            var found = new LinkedHashMap<ResourceLocation, CraftingDisplaySpec>();
            for (var target : ElectricToolAssembly.headTargetsFor(electric)) {
                collect(found, summaries(target, null, true, false));
            }
            return LookupResult.append(List.copyOf(found.values()));
        }

        // Exact rows replace the family's static summaries; component summaries only add to them.
        var exact = new LinkedHashMap<ResourceLocation, CraftingDisplaySpec>();
        var components = new LinkedHashMap<ResourceLocation, CraftingDisplaySpec>();
        for (var assembly : ElectricToolAssembly.values()) {
            GTMaterial head = assembly.matchHeadInput(focus);
            if (head != null) collect(exact, exactPair(assembly, head, null, modular, direct, manager));
            ChemicalBatteryItem battery = assembly.matchBattery(focus);
            if (battery != null) collect(exact, summaries(assembly, battery, modular, direct));
            if (direct && assembly.matchesAnyFixedSlot(focus)) {
                collect(components, summaries(assembly, null, false, true));
            }
        }
        if (!exact.isEmpty()) {
            components.keySet().removeAll(exact.keySet());
            exact.putAll(components);
            return new LookupResult(List.copyOf(exact.values()), true);
        }
        return LookupResult.append(List.copyOf(components.values()));
    }

    private static void collect(Map<ResourceLocation, CraftingDisplaySpec> into, List<CraftingDisplaySpec> specs) {
        for (var spec : specs) into.putIfAbsent(spec.id(), spec);
    }

    private static List<CraftingDisplaySpec> exactPair(
            ElectricToolAssembly assembly,
            GTMaterial material,
            @Nullable ChemicalBatteryItem focusedBattery,
            boolean modular,
            boolean direct,
            @Nullable RecipeManager manager) {
        ItemStack headStack = GTItems.getStack(assembly.inputHeadPrefix(), material, 1);
        Ingredient headIngredient = assembly.headIngredient(material);
        SlotSpec headSlot = slotOf(headIngredient, List.of(headStack), false);
        SlotSpec batterySlot = focusedBattery != null
                ? SlotSpec.Exact.of(new ItemStack(focusedBattery))
                : slotOf(assembly.batteryIngredient(), null, false);
        if (headStack.isEmpty() || headSlot == null || batterySlot == null) return List.of();
        ChemicalBatteryItem outputBattery = focusedBattery != null ? focusedBattery : assembly.defaultBattery();
        ItemStack output = assembly.item().assembled(material, outputBattery, 0L);

        var specs = new ArrayList<CraftingDisplaySpec>(2);
        if (modular) {
            var inputs = new ArrayList<SlotSpec>(assembly.headInputCount() + 2);
            inputs.add(SlotSpec.Exact.of(assembly.canonicalEmptyChassis()));
            for (int i = 0; i < assembly.headInputCount(); i++) inputs.add(headSlot);
            inputs.add(batterySlot);
            specs.add(exactSpec(
                    assembly.modularDisplayRecipeId(material),
                    GridShape.shapeless(inputs.size()),
                    inputs,
                    output,
                    null));
        }
        if (direct) {
            var grid = directInputs(assembly, headSlot, batterySlot, false);
            if (grid != null) {
                specs.add(exactSpec(
                        assembly.directDisplayRecipeId(material),
                        directShape(),
                        grid.slots(),
                        output,
                        directRemainder(manager)));
            }
        }
        return specs;
    }

    private static CraftingDisplaySpec exactSpec(
            ResourceLocation id,
            GridShape shape,
            List<SlotSpec> inputs,
            ItemStack output,
            @Nullable RemainderSpec remainder) {
        return new CraftingDisplaySpec(
                id,
                FAMILY_ID,
                shape,
                inputs,
                output,
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                remainder);
    }

    private static @Nullable RemainderSpec directRemainder(@Nullable RecipeManager manager) {
        if (manager == null) return null;
        return RecipeLookupCompat.byKey(manager, ElectricToolAssembly.DIRECT_RECIPE_ID) instanceof CraftingRecipe recipe
                ? RemainderSpec.ofBacking(recipe)
                : null;
    }

    /** The direct pattern is position sensitive, so it always occupies the whole 3x3 grid. */
    private static GridShape directShape() {
        return new GridShape.Shaped(3, 3, false, true);
    }

    /**
     * Row-major direct grid whose fixed parts are resolved once; head and battery cells are either
     * the given exact slots or placeholders (see {@link DirectGrid#withCycled}).
     */
    private record DirectGrid(List<SlotSpec> slots, List<Integer> headCells, List<Integer> batteryCells) {
        List<SlotSpec> withCycled(List<ItemStack> headStacks, List<ItemStack> batteryStacks) {
            var cycled = new ArrayList<>(slots);
            for (int cell : headCells) cycled.set(cell, new SlotSpec.Cycled(0, headStacks, false));
            for (int cell : batteryCells) cycled.set(cell, new SlotSpec.Cycled(1, batteryStacks, false));
            return List.copyOf(cycled);
        }
    }

    private static @Nullable DirectGrid directInputs(
            ElectricToolAssembly assembly,
            @Nullable SlotSpec headSlot,
            @Nullable SlotSpec batterySlot,
            boolean summary) {
        String[] rows = assembly.rows();
        var slots = new ArrayList<SlotSpec>(Collections.nCopies(9, SlotSpec.EMPTY));
        var headCells = new ArrayList<Integer>();
        var batteryCells = new ArrayList<Integer>();
        for (int cell = 0; cell < 9; cell++) {
            char symbol = rows[cell / 3].charAt(cell % 3);
            if (symbol == ' ') continue;
            if (symbol == 'A' || symbol == 'S') {
                headCells.add(cell);
                if (!summary) slots.set(cell, headSlot);
            } else if (symbol == 'V') {
                batteryCells.add(cell);
                if (!summary) slots.set(cell, batterySlot);
            } else {
                // Crafting tools take wear in the direct recipe; the summaries never craft.
                boolean remainder = !summary && assembly.isCraftingToolSymbol(symbol);
                SlotSpec fixed = slotOf(assembly.fixedDisplayIngredient(symbol), null, remainder);
                if (fixed == null) return null;
                slots.set(cell, fixed);
            }
        }
        return new DirectGrid(List.copyOf(slots), List.copyOf(headCells), List.copyOf(batteryCells));
    }

    /**
     * One slot for an ingredient. Single-tag ingredients keep their tag so pattern encoders see the
     * same material semantics as the real recipe; everything else becomes explicit candidates.
     */
    private static @Nullable SlotSpec slotOf(
            Ingredient ingredient, @Nullable List<ItemStack> preview, boolean returnsRemainder) {
        if (ingredient == null || ingredient.isEmpty()) return null;
        List<ItemStack> stacks = preview != null ? preview : Arrays.asList(ingredient.getItems());
        var kind = CraftingRecipeCompat.inspectPlainIngredient(ingredient, id -> false);
        if (kind instanceof CraftingRecipeCompat.PlainIngredientKind.SingleTag tag) {
            return new SlotSpec.Tag(TagKey.create(Registries.ITEM, tag.tagId()), copies(stacks), returnsRemainder);
        }
        var candidates = copies(stacks);
        if (candidates.isEmpty()) return null;
        return candidates.size() == 1
                ? new SlotSpec.Exact(candidates.get(0), returnsRemainder)
                : new SlotSpec.Candidates(candidates, returnsRemainder);
    }

    private static List<ItemStack> copies(List<ItemStack> stacks) {
        var copies = new ArrayList<ItemStack>(stacks.size());
        for (var stack : stacks) {
            if (!stack.isEmpty()) copies.add(stack.copy());
        }
        return copies;
    }
}
