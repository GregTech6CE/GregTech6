package gregtech.engine.recipe;

import gregtech.api.addon.recipe.MaterialUnitIngredient;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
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
        for (var item : ItemMaterialRegistry.materialItems(material)) {
            var candidate = new ItemStack(item);
            for (var form : MaterialEquivalence.pureForms(candidate)) {
                if (form.material() != material
                        || !ingredient.forms().contains(form.prefix().getName())) continue;
                long units = form.prefix().getMaterialWeight();
                if (units <= 0 || form.prefix() == MaterialPrefix.unit) continue;
                found.add(form.prefix().getName());
                rule.source(
                        candidate,
                        units,
                        stack -> MaterialEquivalence.pureForms(stack).contains(form),
                        0,
                        0);
            }
            var block = MaterialEquivalence.pureBlockForm(candidate);
            if (block == null
                    || block.material() != material
                    || !ingredient.forms().contains(block.name())) continue;
            long units = block.blockPrefix().getMaterialWeight();
            if (units <= 0) continue;
            found.add(block.name());
            rule.source(candidate, units, stack -> block.equals(MaterialEquivalence.pureBlockForm(stack)), 0, 0);
        }
        if (!found.containsAll(ingredient.forms()))
            throw new IllegalArgumentException(
                    "Missing material forms for " + ingredient.material() + ": " + ingredient.forms());
        return rule.publish(map);
    }
}
