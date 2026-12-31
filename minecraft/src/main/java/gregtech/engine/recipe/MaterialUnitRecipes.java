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
import net.minecraft.world.item.ItemStack;

/** Shared admission boundary for data packs and addons; a rule's allowed forms are explicit. */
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
        var found = new java.util.HashSet<String>();
        for (String name : ingredient.forms()) {
            var prefix = PrefixRegistry.byName(name);
            var block = BlockPrefixRegistry.byName(name);
            long units = prefix != null ? prefix.getMaterialWeight() : block == null ? 0 : block.getMaterialWeight();
            if (units <= 0 || prefix == MaterialPrefix.unit) continue;
            var key = new FormIdentity.Key(name, material.getName());
            for (var item : ItemMaterialForms.aliases().getOrDefault(key, List.of())) {
                var candidate = new ItemStack(item);
                if (!MaterialEquivalence.admitsProcessing(candidate, key, units)) continue;
                found.add(name);
                rule.source(candidate, units, stack -> MaterialEquivalence.admitsProcessing(stack, key, units), 0, 0);
            }
        }
        if (!found.containsAll(ingredient.forms()))
            throw new IllegalArgumentException(
                    "Missing material forms for " + ingredient.material() + ": " + ingredient.forms());
        return rule.publish(map);
    }
}
