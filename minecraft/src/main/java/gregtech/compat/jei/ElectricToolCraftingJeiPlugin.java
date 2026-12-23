package gregtech.compat.jei;

import gregtech.api.material.GTMaterial;
import gregtech.compat.common.ElectricToolModularCatalog;
import gregtech.content.item.ChemicalBatteryItem;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.registry.GTItems;
import gregtech.content.tool.ElectricToolAssembly;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import mezz.jei.api.registration.IAdvancedRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.RecipeHolder;
*///?}

/**
 * Lazy JEI lookup for dynamic modular and 3x3 direct electric tool assembly in the vanilla crafting
 * category.
 *
 * <p>Concrete head-material lookups (querying a specific tool output or a specific tool head input)
 * return exact single-material shaped/shapeless recipes supporting JEI crafting transfer and AE2/RS
 * pattern encoding. Material-agnostic input lookups (empty chassis, batteries, screwdrivers, motors,
 * plates, screws) return one aggregated cycling {@link ElectricToolSummaryJeiRecipe} per tool with
 * JEI focus-linked head and output slots instead of expanding all 168 materials.</p>
 */
public final class ElectricToolCraftingJeiPlugin {
    private ElectricToolCraftingJeiPlugin() {}

    static void registerPlugin(IAdvancedRegistration registration) {
        registration.addTypedRecipeManagerPlugin(RecipeTypes.CRAFTING, new Lookup());
    }

    public static List<CraftingRecipe> recipesForInput(@Nullable RecipeManager manager, ItemStack stack) {
        return collectForInput(manager, stack, (id, recipe) -> recipe);
    }

    public static List<CraftingRecipe> recipesForOutput(@Nullable RecipeManager manager, ItemStack stack) {
        return collectForOutput(manager, stack, (id, recipe) -> recipe);
    }

    /** Lays out an aggregated cycling electric tool assembly recipe with focus-linked heads and output. */
    static void layoutSummary(
            ElectricToolSummaryJeiRecipe recipe,
            IRecipeLayoutBuilder builder,
            ICraftingGridHelper grid,
            IFocusGroup focuses) {
        var assembly = recipe.assembly();
        var focusedBattery = recipe.focusedBattery();
        var outputBattery = focusedBattery != null ? focusedBattery : assembly.defaultBattery();

        var headStacks = new ArrayList<ItemStack>();
        var outputStacks = new ArrayList<ItemStack>();
        for (var material : assembly.validMaterials()) {
            var head = GTItems.getStack(assembly.inputHeadPrefix(), material, 1);
            if (head.isEmpty()) continue;
            headStacks.add(head);
            outputStacks.add(assembly.item().assembled(material, outputBattery, 0L));
        }
        if (headStacks.isEmpty()) return;

        List<ItemStack> batteryStacks = focusedBattery != null
                ? List.of(new ItemStack(focusedBattery))
                : assembly.compatibleBatteries().stream().map(ItemStack::new).toList();
        if (batteryStacks.isEmpty()) return;

        var headSlotIndices = new ArrayList<Integer>(2);
        List<List<ItemStack>> slotInputs;
        int width;
        int height;
        if (recipe.modular()) {
            builder.setShapeless();
            slotInputs = new ArrayList<>(assembly.headInputCount() + 2);
            slotInputs.add(List.of(assembly.canonicalEmptyChassis()));
            for (int i = 0; i < assembly.headInputCount(); i++) {
                headSlotIndices.add(slotInputs.size());
                slotInputs.add(headStacks);
            }
            slotInputs.add(batteryStacks);
            width = 0;
            height = 0;
        } else {
            String[] rows = assembly.rows();
            slotInputs = new ArrayList<>(9);
            for (int i = 0; i < 9; i++) {
                char symbol = rows[i / 3].charAt(i % 3);
                if (symbol == ' ') {
                    slotInputs.add(List.of());
                } else if (symbol == 'A' || symbol == 'S') {
                    headSlotIndices.add(i);
                    slotInputs.add(headStacks);
                } else if (symbol == 'V') {
                    slotInputs.add(batteryStacks);
                } else {
                    var fixed = assembly.fixedDisplayIngredient(symbol);
                    slotInputs.add(fixed.isEmpty() ? List.of() : Arrays.asList(fixed.getItems()));
                }
            }
            width = 3;
            height = 3;
        }

        var inputSlots = grid.createAndSetInputs(builder, slotInputs, width, height);
        var outputSlot = grid.createAndSetOutputs(builder, outputStacks);
        var linked = new ArrayList<IIngredientAcceptor<?>>(headSlotIndices.size() + 1);
        for (int index : headSlotIndices) {
            if (index >= 0 && index < inputSlots.size()) {
                linked.add(inputSlots.get(index));
            }
        }
        linked.add(outputSlot);
        if (linked.size() > 1) {
            builder.createFocusLink(linked.toArray(IIngredientAcceptor[]::new));
        }
    }

    private static boolean hasInputMatch(@Nullable RecipeManager manager, ItemStack stack) {
        if (stack.isEmpty()) return false;
        boolean modular = ElectricToolModularCatalog.isModularActive(manager);
        boolean direct = ElectricToolModularCatalog.isDirectActive(manager);
        if (!modular && !direct) return false;

        if (stack.getItem() instanceof ElectricToolItem electric && !electric.hasHead(stack)) {
            return modular && ElectricToolAssembly.isCanonicalChassisItem(electric);
        }
        for (var assembly : ElectricToolAssembly.values()) {
            if (assembly.matchHeadInput(stack) != null
                    || assembly.matchBattery(stack) != null
                    || (direct && assembly.matchesAnyFixedSlot(stack))) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasOutputMatch(@Nullable RecipeManager manager, ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ElectricToolItem electric) || !electric.hasHead(stack)) {
            return false;
        }
        if (!ElectricToolModularCatalog.isModularActive(manager)
                && !ElectricToolModularCatalog.isDirectActive(manager)) {
            return false;
        }
        var assembly = ElectricToolAssembly.byItem(electric);
        return assembly != null && assembly.supportsMaterial(electric.headMaterial(stack));
    }

    private static <R> List<R> collectForInput(
            @Nullable RecipeManager manager, ItemStack stack, BiFunction<ResourceLocation, CraftingRecipe, R> wrap) {
        if (stack.isEmpty()) return List.of();
        boolean modular = ElectricToolModularCatalog.isModularActive(manager);
        boolean direct = ElectricToolModularCatalog.isDirectActive(manager);
        if (!modular && !direct) return List.of();

        var result = new ArrayList<R>();
        if (stack.getItem() instanceof ElectricToolItem electric && !electric.hasHead(stack)) {
            if (!modular || !ElectricToolAssembly.isCanonicalChassisItem(electric)) return List.of();
            for (var target : ElectricToolAssembly.headTargetsFor(electric)) {
                var id = target.modularSummaryRecipeId();
                result.add(wrap.apply(id, new ElectricToolSummaryJeiRecipe(id, target, true, null)));
            }
            return result;
        }

        Set<ResourceLocation> seen = new HashSet<>();
        for (var assembly : ElectricToolAssembly.values()) {
            GTMaterial headMaterial = assembly.matchHeadInput(stack);
            if (headMaterial != null) {
                appendConcretePair(result, seen, assembly, headMaterial, null, modular, direct, wrap);
            }
            ChemicalBatteryItem matchedBattery = assembly.matchBattery(stack);
            if (matchedBattery != null) {
                if (modular) {
                    var id = assembly.modularSummaryRecipeId();
                    if (seen.add(id)) {
                        result.add(wrap.apply(id, new ElectricToolSummaryJeiRecipe(id, assembly, true, matchedBattery)));
                    }
                }
                if (direct) {
                    var id = assembly.directSummaryRecipeId();
                    if (seen.add(id)) {
                        result.add(
                                wrap.apply(id, new ElectricToolSummaryJeiRecipe(id, assembly, false, matchedBattery)));
                    }
                }
            }
            if (direct && assembly.matchesAnyFixedSlot(stack)) {
                var id = assembly.directSummaryRecipeId();
                if (seen.add(id)) {
                    result.add(wrap.apply(id, new ElectricToolSummaryJeiRecipe(id, assembly, false, null)));
                }
            }
        }
        return result;
    }

    private static <R> List<R> collectForOutput(
            @Nullable RecipeManager manager, ItemStack stack, BiFunction<ResourceLocation, CraftingRecipe, R> wrap) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ElectricToolItem electric) || !electric.hasHead(stack)) {
            return List.of();
        }
        boolean modular = ElectricToolModularCatalog.isModularActive(manager);
        boolean direct = ElectricToolModularCatalog.isDirectActive(manager);
        if (!modular && !direct) return List.of();

        var assembly = ElectricToolAssembly.byItem(electric);
        if (assembly == null) return List.of();
        GTMaterial material = electric.headMaterial(stack);
        if (!assembly.supportsMaterial(material)) return List.of();

        ChemicalBatteryItem focusedBattery = electric.batteryItem(stack);
        var result = new ArrayList<R>(2);
        appendConcretePair(result, new HashSet<>(), assembly, material, focusedBattery, modular, direct, wrap);
        return result;
    }

    private static <R> void appendConcretePair(
            List<R> out,
            Set<ResourceLocation> seen,
            ElectricToolAssembly assembly,
            GTMaterial material,
            @Nullable ChemicalBatteryItem focusedBattery,
            boolean modular,
            boolean direct,
            BiFunction<ResourceLocation, CraftingRecipe, R> wrap) {
        var batteryIngredient = focusedBattery != null
                ? net.minecraft.world.item.crafting.Ingredient.of(new ItemStack(focusedBattery))
                : assembly.batteryIngredient();
        var previewBattery = focusedBattery != null ? focusedBattery : assembly.defaultBattery();
        if (modular) {
            var id = assembly.modularDisplayRecipeId(material);
            if (seen.add(id)) {
                var recipe = assembly.modularDisplayRecipe(material, batteryIngredient, previewBattery);
                if (recipe != null) out.add(wrap.apply(id, recipe));
            }
        }
        if (direct) {
            var id = assembly.directDisplayRecipeId(material);
            if (seen.add(id)) {
                var recipe = assembly.directDisplayRecipe(material, batteryIngredient, previewBattery);
                if (recipe != null) out.add(wrap.apply(id, recipe));
            }
        }
    }

    private abstract static class BaseLookup<R> implements ISimpleRecipeManagerPlugin<R> {
        protected abstract R wrap(ResourceLocation id, CraftingRecipe recipe);

        private static @Nullable RecipeManager recipeManager() {
            var level = Minecraft.getInstance().level;
            return level == null ? null : level.getRecipeManager();
        }

        private static ItemStack stackOf(ITypedIngredient<?> ingredient) {
            return ingredient.getIngredient(VanillaTypes.ITEM_STACK).orElse(ItemStack.EMPTY);
        }

        @Override
        public boolean isHandledInput(ITypedIngredient<?> input) {
            return hasInputMatch(recipeManager(), stackOf(input));
        }

        @Override
        public boolean isHandledOutput(ITypedIngredient<?> output) {
            return hasOutputMatch(recipeManager(), stackOf(output));
        }

        @Override
        public List<R> getRecipesForInput(ITypedIngredient<?> input) {
            return collectForInput(recipeManager(), stackOf(input), this::wrap);
        }

        @Override
        public List<R> getRecipesForOutput(ITypedIngredient<?> output) {
            return collectForOutput(recipeManager(), stackOf(output), this::wrap);
        }

        @Override
        public List<R> getAllRecipes() {
            return List.of();
        }
    }

    private static final class Lookup
//? if >=1.21.1 {
            /*extends BaseLookup<RecipeHolder<CraftingRecipe>> {
        @Override
        protected RecipeHolder<CraftingRecipe> wrap(ResourceLocation id, CraftingRecipe recipe) {
            return new RecipeHolder<>(id, recipe);
        }
*///?} else {
            extends BaseLookup<CraftingRecipe> {
        @Override
        protected CraftingRecipe wrap(ResourceLocation id, CraftingRecipe recipe) {
            return recipe;
        }
//?}
    }
}
