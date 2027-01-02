package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.jetbrains.annotations.Nullable;

/**
 * Mirrors GT6 {@code AdvancedCrafting1ToY}/{@code AdvancedCraftingXToY} tooltip indexing.
 * <p>
 * When an item is shown in tooltip, GT6 lists input amounts for shapeless prefix conversions
 * (e.g. 1 crushed  -> 9 crushedTiny). The GT workbench uses the same managers at craft time.
 * The index builds lazily on the first tooltip query so headless servers and reload ticks pay
 * no upfront scan cost when tooltips are never rendered.
 */
public final class ShapelessRecipeTooltipIndex {
    private static volatile @Nullable Map<String, List<Integer>> inputCounts;
    private static @Nullable RecipeManager pendingRecipes;
    private static @Nullable net.minecraft.core.HolderLookup.Provider pendingLookup;

    private ShapelessRecipeTooltipIndex() {}

    /** Records the latest recipe snapshot; materialization is deferred until the first query. */
    public static synchronized void rebuild(
            @Nullable RecipeManager recipes, @Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        pendingRecipes = recipes;
        pendingLookup = lookup;
        inputCounts = null;
    }

    static boolean isBuilt() {
        return inputCounts != null;
    }

    private static Map<String, List<Integer>> ensureBuilt() {
        var counts = inputCounts;
        if (counts != null) return counts;
        synchronized (ShapelessRecipeTooltipIndex.class) {
            counts = inputCounts;
            if (counts != null) return counts;
            counts = buildIndex(pendingRecipes, pendingLookup);
            pendingRecipes = null;
            pendingLookup = null;
            inputCounts = counts;
            return counts;
        }
    }

    private static Map<String, List<Integer>> buildIndex(
            @Nullable RecipeManager recipes, @Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        var counts = new HashMap<String, List<Integer>>();
        registerBuiltInPrefixChains(counts);
        if (recipes != null) {
            if (FormConversionRules.isActive(recipes)) {
                registerDynamicFormConversions(counts);
            }
            if (HandMaterialRules.isActive(recipes)) {
                registerDynamicHandMaterials(counts);
            }
            scanShapelessRecipes(counts, recipes, lookup);
        }
        var frozen = new HashMap<String, List<Integer>>(counts.size() * 2);
        counts.forEach((k, v) -> frozen.put(k, List.copyOf(new TreeSet<>(v))));
        return Collections.unmodifiableMap(frozen);
    }

    /** GT6 {@code Loader_Recipes_Handlers} 1-input prefix chains. */
    private static void registerBuiltInPrefixChains(Map<String, List<Integer>> counts) {
        chain(counts, MaterialPrefix.crushed, MaterialPrefix.crushedTiny, 1);
        chain(counts, MaterialPrefix.crushedPurified, MaterialPrefix.crushedPurifiedTiny, 1);
        chain(counts, MaterialPrefix.crushedCentrifuged, MaterialPrefix.crushedCentrifugedTiny, 1);
        chain(counts, MaterialPrefix.ingot, MaterialPrefix.nugget, 1);
        chain(counts, MaterialPrefix.ingot, MaterialPrefix.chunkGt, 1);
        chain(counts, MaterialPrefix.billet, MaterialPrefix.nugget, 1);
        chain(counts, MaterialPrefix.dust, MaterialPrefix.dustTiny, 1);
        chain(counts, MaterialPrefix.dust, MaterialPrefix.dustSmall, 1);
        chain(counts, MaterialPrefix.dustTiny, MaterialPrefix.dustDiv72, 1);
        chain(counts, MaterialPrefix.dustSmall, MaterialPrefix.dustDiv72, 1);
        chain(counts, MaterialPrefix.gem, MaterialPrefix.gemChipped, 1);
        chain(counts, MaterialPrefix.gem, MaterialPrefix.gemFlawed, 1);
        chain(counts, MaterialPrefix.plate, MaterialPrefix.plateTiny, 1);
        chain(counts, MaterialPrefix.plateGem, MaterialPrefix.plateGemTiny, 1);
        chain(counts, MaterialPrefix.stick, MaterialPrefix.bolt, 1);
        chain(counts, MaterialPrefix.stickLong, MaterialPrefix.bolt, 1);
        chain(counts, MaterialPrefix.oreRaw, MaterialPrefix.gem, 1);
    }

    private static void registerDynamicFormConversions(Map<String, List<Integer>> counts) {
        for (var entry : FormConversionRules.allEntries()) {
            if (!entry.conversion().single()) continue;
            MaterialPrefix outputPrefix =
                    PrefixRegistry.byName(entry.conversion().output());
            if (outputPrefix != null) {
                add(counts, outputPrefix, entry.material(), 1);
            }
        }
    }

    private static void registerDynamicHandMaterials(Map<String, List<Integer>> counts) {
        for (var entry : HandMaterialRules.allEntries()) {
            if (entry.shaped() || entry.slots().size() != 1) continue;
            var outputItem = gregtech.engine.material.MaterialEquivalence.pureForm(entry.output());
            if (outputItem == null) continue;
            var slot = entry.slots().get(0);
            if (!(slot instanceof HandMaterialRules.SlotMatcher.ExactItem exact)) continue;
            var inputItem = gregtech.engine.material.MaterialEquivalence.pureForm(exact.item());
            if (inputItem == null) continue;
            if (inputItem.material().resolve() != outputItem.material().resolve()) continue;
            add(counts, outputItem.prefix(), outputItem.material(), 1);
        }
    }

    private static void chain(
            Map<String, List<Integer>> counts, MaterialPrefix input, MaterialPrefix output, int inputCount) {
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!input.isValidFor(material) || !output.isValidFor(material)) {
                continue;
            }
            add(counts, output, material, inputCount);
        }
    }

    private static void scanShapelessRecipes(
            Map<String, List<Integer>> counts,
            RecipeManager recipes,
            @Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        for (var recipe : RecipeLookupCompat.craftingRecipes(recipes)) {
            if (!(recipe instanceof ShapelessRecipe shapeless)) {
                continue;
            }
            ItemStack result = RecipeLookupCompat.resultItem(shapeless, lookup);
            var outputItem = gregtech.engine.material.MaterialEquivalence.pureForm(result);
            if (result.isEmpty() || outputItem == null) {
                continue;
            }

            List<ItemStack> inputs = new ArrayList<>();
            for (Ingredient ingredient : shapeless.getIngredients()) {
                for (ItemStack stack : ingredient.getItems()) {
                    if (!stack.isEmpty()) {
                        inputs.add(stack);
                        break;
                    }
                }
            }
            var inputItem =
                    inputs.size() == 1 ? gregtech.engine.material.MaterialEquivalence.pureForm(inputs.get(0)) : null;
            if (inputItem == null) {
                continue;
            }
            if (inputItem.material().resolve() != outputItem.material().resolve()) {
                continue;
            }
            add(
                    counts,
                    outputItem.prefix(),
                    outputItem.material(),
                    inputs.get(0).getCount());
        }
    }

    private static void add(
            Map<String, List<Integer>> counts, MaterialPrefix outputPrefix, GTMaterial material, int inputCount) {
        if (outputPrefix == null || material == null || inputCount <= 0) {
            return;
        }
        counts.computeIfAbsent(key(outputPrefix, material), k -> new ArrayList<>())
                .add(inputCount);
    }

    public static List<Integer> inputAmounts(MaterialPrefix outputPrefix, GTMaterial material) {
        if (outputPrefix == null || material == null) {
            return List.of();
        }
        GTMaterial resolved = material.resolve();
        List<Integer> amounts = ensureBuilt().get(key(outputPrefix, resolved));
        return amounts == null ? List.of() : amounts;
    }

    private static String key(MaterialPrefix outputPrefix, GTMaterial material) {
        return outputPrefix.getName() + "/" + material.getName();
    }

    public static Map<String, List<Integer>> debugView() {
        return ensureBuilt();
    }
}
