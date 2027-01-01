package gregtech.engine.recipe;

import gregtech.api.addon.recipe.MaterialUnitIngredient;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;

/** Shared admission boundary for pure material conversions, data packs and addons. */
public final class MaterialUnitRecipes {
    private MaterialUnitRecipes() {}

    public static void discardUnregistered() {
        MaterialUnitRecipeIndex.discardUnregistered();
    }

    public static ItemStack display(MaterialUnitIngredient ingredient) {
        var registered = GTMaterialRegistry.registeredNameIgnoringCase(ingredient.material());
        var material = registered == null ? null : GTMaterialRegistry.get(registered);
        if (material == null || !material.isValid())
            throw new IllegalArgumentException("Unknown material " + ingredient.material());
        var display = GTItems.getStack(MaterialPrefix.unit, material.resolve(), 1);
        if (display.isEmpty()) throw new IllegalArgumentException("Missing unit item " + ingredient.material());
        return display;
    }

    public static Recipe add(RecipeMap map, Recipe template, int slot, MaterialUnitIngredient ingredient) {
        if (slot < 0 || slot >= template.itemInputs.length || template.itemChoices(slot) != null)
            throw new IllegalArgumentException("Material input slot");
        var display = display(ingredient);
        template.itemInputs[slot] = display;
        template.materialDeclarations = java.util.Map.of(slot, ingredient);
        var registered = GTMaterialRegistry.registeredNameIgnoringCase(ingredient.material());
        var material = (registered == null
                        ? GTMaterialRegistry.get(ingredient.material())
                        : GTMaterialRegistry.get(registered))
                .resolve();
        var rule = new MaterialUnitRecipe(template, slot, material, ingredient.amount(), ingredient.rounding());
        for (String name : ingredient.forms()) {
            var prefix = PrefixRegistry.byName(name);
            var block = BlockPrefixRegistry.byName(name);
            long units = prefix != null ? prefix.getMaterialWeight() : block == null ? 0 : block.getMaterialWeight();
            if (units <= 0 || prefix == MaterialPrefix.unit || !addProcessingSources(rule, name, units))
                throw new IllegalArgumentException(
                        "Missing material forms for " + ingredient.material() + ": " + ingredient.forms());
        }
        return rule.publish(map);
    }

    /** Input aliases are direct sources for the declared form, never implicit two-way substitutes. */
    public static boolean addProcessingSources(MaterialUnitRecipe rule, String form, long units) {
        var key = new FormIdentity.Key(form, rule.material.getName());
        Predicate<ItemStack> admits = stack -> MaterialEquivalence.admitsProcessing(stack, key, units);
        boolean found = false;
        for (var item : ItemMaterialForms.aliases().getOrDefault(key, List.of())) {
            var candidate = new ItemStack(item);
            if (!admits.test(candidate)) continue;
            rule.source(candidate, units, admits, 0, 0);
            found = true;
        }
        return found;
    }
}
