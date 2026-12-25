package gregtech.content.recipe;

import gregtech.api.addon.recipe.MaterialUnitIngredient.Rounding;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.bridge.platform.Mc;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTFluidPipes;
import gregtech.content.registry.GTItemPipes;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTTechnological;
import gregtech.engine.machine.ItemPipeSpec;
import gregtech.engine.machine.PipeSpec;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.MaterialUnitRecipe;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/**
 * GT6's Welder rows that turn curved plates into pipes: {@code Loader_Recipes_Handlers} (hard
 * materials) and (easy-heatable ones).
 *
 * <pre>
 * plateCurved 1 + circuit tag 1 -> pipeTiny 2
 * plateCurved 1 + circuit tag 2 -> pipeSmall 1
 * plateCurved 3 + circuit tag 3 -> pipeMedium 1
 * plateCurved 6 + circuit tag 4 -> pipeLarge 1
 * plateCurved 12 + circuit tag 5 -> pipeHuge 1
 * </pre>
 *
 * <p>GT6 registers one <em>prefix</em> per pipe size and maps it onto a block item per material
 * ({@code OreDictManager.setTarget_(OP.pipeMedium, aMat, …)}), which is why the same row yields a
 * fluid pipe for steel but an item pipe for brass. The port has no ore-dictionary target layer, so the
 * mapping is done here: a material with an item pipe of that size gets the item pipe, every other
 * material gets the fluid pipe.</p>
 *
 * <p>The port previously skipped these rows because it assumed it had no per-size pipe forms; the
 * blocks ({@code GTFluidPipes}/{@code GTItemPipes}) have existed all along, which left every pipe in
 * the mod unobtainable outside of creative mode.</p>
 */
public final class PipeRecipes {
    private static final List<PipeWeldingRules.Row> ROWS = PipeWeldingRules.ROWS;

    /** Item pipes only exist for these sizes in GT6 ({@code MultiTileEntityPipeItem}). */
    private static final Map<PipeSpec.PipeSize, ItemPipeSpec.ItemPipeSize> ITEM_PIPE_SIZES = Map.of(
            PipeSpec.PipeSize.MEDIUM, ItemPipeSpec.ItemPipeSize.MEDIUM,
            PipeSpec.PipeSize.LARGE, ItemPipeSpec.ItemPipeSize.LARGE,
            PipeSpec.PipeSize.HUGE, ItemPipeSpec.ItemPipeSize.HUGE);

    /** One registered row, for tests and reports. */
    public record Entry(String material, PipeSpec.PipeSize size, String output, boolean itemPipe, Recipe recipe) {}

    record WeldedPipe(GTMaterial material, PipeWeldingRules.Row row, ItemStack output) {}

    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static final Map<String, Map<Integer, ItemStack>> WELDED_BY_MATERIAL = new HashMap<>();
    private static final Map<net.minecraft.world.item.Item, WeldedPipe> WELDED_BY_OUTPUT =
            new java.util.IdentityHashMap<>();

    private static boolean registered;

    private PipeRecipes() {}

    public static List<Entry> entries() {
        return Collections.unmodifiableList(ENTRIES);
    }

    static ItemStack pipeOutput(GTMaterial material, int circuit) {
        if (material == null) return ItemStack.EMPTY;
        var perCircuit = WELDED_BY_MATERIAL.get(material.resolve().getName());
        if (perCircuit == null) return ItemStack.EMPTY;
        ItemStack stack = perCircuit.get(circuit);
        return stack == null ? ItemStack.EMPTY : stack.copy();
    }

    static WeldedPipe weldedPipeForOutput(net.minecraft.world.item.Item item) {
        return WELDED_BY_OUTPUT.get(item);
    }

    public static int register() {
        if (registered) throw new IllegalStateException("Pipe recipes registered twice");
        registered = true;

        Map<String, Map<PipeSpec.PipeSize, ItemStack>> fluid = new HashMap<>();
        for (var holder : GTFluidPipes.all()) {
            if (!holder.isBound()) continue;
            PipeSpec spec = holder.get().spec();
            fluid.computeIfAbsent(spec.material().getName(), k -> new HashMap<>())
                    .put(spec.size(), new ItemStack(holder.get().asItem()));
        }
        for (var block : gregtech.content.registry.AddonPipeRegistration.fluidBlocks()) {
            PipeSpec spec = block.spec();
            fluid.computeIfAbsent(spec.material().getName(), k -> new HashMap<>())
                    .putIfAbsent(spec.size(), new ItemStack(block.asItem()));
        }
        Map<String, Map<ItemPipeSpec.ItemPipeSize, ItemStack>> item = new HashMap<>();
        for (var holder : GTItemPipes.all()) {
            if (!holder.isPresent()) continue;
            ItemPipeSpec spec = holder.get().spec();
            item.computeIfAbsent(spec.material().getName(), k -> new HashMap<>())
                    .put(spec.size(), new ItemStack(holder.get().asItem()));
        }
        for (var block : gregtech.content.registry.AddonPipeRegistration.itemBlocks()) {
            ItemPipeSpec spec = block.spec();
            item.computeIfAbsent(spec.material().getName(), k -> new HashMap<>())
                    .putIfAbsent(spec.size(), new ItemStack(block.asItem()));
        }

        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!material.isValid()) continue;
            if (material.has(MaterialProperty.ANTIMATTER)) continue;
            if (material.has(MaterialProperty.SMITHABLE) && !material.has(MaterialProperty.FLAMMABLE)) {
                for (PipeWeldingRules.Row row : ROWS) weld(material, row, fluid, item);
            }
            // GT6's boxinator/unboxinator pipe rows apply to every registered pipe, not just the
            // smithable (weldable) ones: carbon, plastic, rubber and treated wood pack too.
            bundle(material, fluid);
        }
        Mc.logger().info("Registered {} GT6 pipe welding rows", ENTRIES.size());
        return ENTRIES.size();
    }

    /**
     * GT6 {@code Loader_Recipes_Handlers} (Boxinator) and (Unboxinator): four
     * medium pipes pack into one quadruple pipe, nine small ones into a nonuple — and both split again.
     * The crafting-grid direction lives in {@code Loader_FormConversionCraftingRecipes}
     * ({@code MultiTileEntityPipeFluid}).
     */
    private static void bundle(GTMaterial material, Map<String, Map<PipeSpec.PipeSize, ItemStack>> fluid) {
        Map<PipeSpec.PipeSize, ItemStack> sizes = fluid.getOrDefault(material.getName(), Map.of());
        ItemStack medium = sizes.get(PipeSpec.PipeSize.MEDIUM);
        ItemStack quadruple = sizes.get(PipeSpec.PipeSize.QUADRUPLE);
        ItemStack small = sizes.get(PipeSpec.PipeSize.SMALL);
        ItemStack nonuple = sizes.get(PipeSpec.PipeSize.NONUPLE);
        if (medium != null && quadruple != null) {
            ItemStack four = medium.copy();
            four.setCount(4);
            ItemStack tag = new ItemStack(GTTechnological.selectorTag(4));
            Recipe pack = MachineRecipeMaps.Boxinator.register(RecipeBuilder.of(16, 16)
                    .optimize(true)
                    .itemInputs(four, tag)
                    .itemOutputs(quadruple.copy()));
            if (pack != null)
                ENTRIES.add(new Entry(
                        material.getName(),
                        PipeSpec.PipeSize.QUADRUPLE,
                        quadruple.getItem().toString(),
                        false,
                        pack));
            Recipe unpack = MachineRecipeMaps.Unboxinator.register(RecipeBuilder.of(16, 16)
                    .optimize(true)
                    .itemInputs(quadruple.copy())
                    .itemOutputs(four.copy()));
            if (unpack != null)
                ENTRIES.add(new Entry(
                        material.getName(),
                        PipeSpec.PipeSize.MEDIUM,
                        medium.getItem().toString(),
                        false,
                        unpack));
        }
        if (small != null && nonuple != null) {
            ItemStack nine = small.copy();
            nine.setCount(9);
            ItemStack tag = new ItemStack(GTTechnological.selectorTag(9));
            Recipe pack = MachineRecipeMaps.Boxinator.register(RecipeBuilder.of(16, 16)
                    .optimize(true)
                    .itemInputs(nine.copy(), tag)
                    .itemOutputs(nonuple.copy()));
            if (pack != null)
                ENTRIES.add(new Entry(
                        material.getName(),
                        PipeSpec.PipeSize.NONUPLE,
                        nonuple.getItem().toString(),
                        false,
                        pack));
            Recipe unpack = MachineRecipeMaps.Unboxinator.register(RecipeBuilder.of(16, 16)
                    .optimize(true)
                    .itemInputs(nonuple.copy())
                    .itemOutputs(nine.copy()));
            if (unpack != null)
                ENTRIES.add(new Entry(
                        material.getName(),
                        PipeSpec.PipeSize.SMALL,
                        small.getItem().toString(),
                        false,
                        unpack));
        }
    }

    private static void weld(
            GTMaterial material,
            PipeWeldingRules.Row row,
            Map<String, Map<PipeSpec.PipeSize, ItemStack>> fluid,
            Map<String, Map<ItemPipeSpec.ItemPipeSize, ItemStack>> item) {
        ItemStack input = GTItems.getStack(MaterialPrefix.plateCurved, material, row.curved());
        if (input.isEmpty()) return;

        ItemStack output = ItemStack.EMPTY;
        boolean itemPipe = false;
        ItemPipeSpec.ItemPipeSize itemSize = ITEM_PIPE_SIZES.get(row.size());
        if (itemSize != null) {
            ItemStack candidate =
                    item.getOrDefault(material.getName(), Map.of()).get(itemSize);
            if (candidate != null && !candidate.isEmpty()) {
                output = candidate.copy();
                itemPipe = true;
            }
        }
        if (output.isEmpty()) {
            ItemStack candidate =
                    fluid.getOrDefault(material.getName(), Map.of()).get(row.size());
            if (candidate == null || candidate.isEmpty()) return;
            output = candidate.copy();
        }
        int count = row.size() == PipeSpec.PipeSize.TINY ? 2 : 1; // GT6 pipeTiny 2, all others 1
        output.setCount(count);

        // GT6's RecipeMapHandlerPrefix#getCosts with multiplier 64 for the hard pass, and an
        // explicit 16 * <curved plates> for the easy-heatable pass - the same two-branch cost
        // WelderFamilyRecipes uses for the other prefix rows.
        long ticks = PipeWeldingRules.ticks(material, row);

        ItemStack tag = new ItemStack(GTTechnological.selectorTag(row.circuit()));
        var template = RecipeBuilder.of(16, ticks)
                .optimize(true)
                .itemInputs(input, tag)
                .itemOutputs(output)
                .build();
        if (template == null) return;
        int batchCount = template.itemInputs[0].getCount();
        long required = Math.multiplyExact(MaterialPrefix.plateCurved.getMaterialWeight(), batchCount);
        var rule = new MaterialUnitRecipe(template, 0, material, required, Rounding.WHOLE_OUTPUTS);
        rule.source(input.copyWithCount(batchCount), MaterialPrefix.plateCurved.getMaterialWeight());
        Recipe recipe = rule.publish(MachineRecipeMaps.Welder);
        ENTRIES.add(new Entry(material.getName(), row.size(), output.getItem().toString(), itemPipe, recipe));
        WELDED_BY_MATERIAL
                .computeIfAbsent(material.resolve().getName(), k -> new HashMap<>())
                .put(row.circuit(), output.copy());
        WELDED_BY_OUTPUT.putIfAbsent(output.getItem(), new WeldedPipe(material.resolve(), row, output.copy()));
    }
}
