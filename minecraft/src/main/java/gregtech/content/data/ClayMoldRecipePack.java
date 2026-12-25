package gregtech.content.data;

import gregtech.bridge.platform.Mc;
import gregtech.content.recipe.ClayMoldCatalog.Form;
import gregtech.content.recipe.ClayMoldRecipeRules;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialUnification;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Emits the clay mold forming, imprint and recovery recipes from {@link ClayMoldRecipeRules}. */
public final class ClayMoldRecipePack {
    private ClayMoldRecipePack() {}

    public static void contribute(Map<ResourceLocation, byte[]> generated) {
        var recipes = ClayMoldRecipeRules.recipes();
        var choices = imprintChoices(recipes);
        for (var recipe : recipes) {
            // Optional forms with no registered item cannot supply an imprint slot.
            if (!choices.keySet().containsAll(recipe.forms())) continue;
            GeneratedRecipeJson.put(
                    generated, recipe.path(), recipe.shaped() ? shaped(recipe) : shapeless(recipe, choices));
        }
    }

    private static Map<Form, Set<String>> imprintChoices(List<ClayMoldRecipeRules.Recipe> recipes) {
        var byPrefix = recipes.stream()
                .flatMap(recipe -> recipe.forms().stream())
                .distinct()
                .collect(Collectors.groupingBy(Form::materialPrefix));
        var choices = new HashMap<Form, Set<String>>();
        // Vanilla inputs are available even before the material bindings have been installed.
        choices.put(new Form("stick", "AnyWoodPlastic"), new TreeSet<>(Set.of("minecraft:stick")));
        choices.put(new Form("ingot", "Brick"), new TreeSet<>(Set.of("minecraft:brick")));
        for (var item : Mc.items()) {
            var source = MaterialEquivalence.registeredForm(item);
            if (source == null) continue;
            for (var form : byPrefix.getOrDefault(source.prefix(), List.of())) {
                if (!form.accepts(source.prefix(), source.material())) continue;
                var preferred = MaterialUnification.canonical(new ItemStack(item));
                choices.computeIfAbsent(form, ignored -> new TreeSet<>())
                        .add(Mc.itemId(preferred.getItem()).toString());
            }
        }
        return choices;
    }

    private static Map<String, Object> shaped(ClayMoldRecipeRules.Recipe recipe) {
        var key = new TreeMap<String, Object>();
        for (var entry : recipe.key()) {
            key.put(String.valueOf(entry.symbol()), GeneratedRecipeJson.spec(entry.spec()));
        }
        int count = recipe.count() == null ? 1 : recipe.count();
        return GeneratedRecipeJson.shaped(
                recipe.type(), recipe.pattern(), key, recipe.result(), count, recipe.allowMirror());
    }

    private static Map<String, Object> shapeless(ClayMoldRecipeRules.Recipe recipe, Map<Form, Set<String>> choices) {
        var ingredients = new ArrayList<Object>(
                recipe.ingredients().size() + recipe.forms().size());
        for (var spec : recipe.ingredients()) ingredients.add(GeneratedRecipeJson.spec(spec));
        for (var form : recipe.forms()) {
            ingredients.add(
                    choices.get(form).stream().map(GeneratedRecipeJson::item).toList());
        }
        return GeneratedRecipeJson.shapeless(recipe.type(), ingredients, recipe.result(), recipe.count());
    }
}
