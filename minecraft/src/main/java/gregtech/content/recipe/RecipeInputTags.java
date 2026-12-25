package gregtech.content.recipe;

import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.content.data.DyeCatalog;
import gregtech.content.data.MaterialGroups;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.recipe.RecipeInputGroups.Fluids;
import gregtech.content.recipe.RecipeInputGroups.Items;
import gregtech.content.registry.GTFluids;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;

/** Public datapack extension points. Defaults are independent of recipe order and admission. */
public final class RecipeInputTags {
    static final List<String> PANELS = List.of("concrete", "cfoam", "asphalt");

    private RecipeInputTags() {}

    // Item and fluid registries become usable at different stages of bootstrap.
    private static final class ItemDefaults {
        static final Map<String, Items> ALL = itemDefaults();
    }

    private static final class FluidDefaults {
        static final Map<String, Fluids> ALL = fluidDefaults();
    }

    private static Map<String, Items> itemDefaults() {
        var groups = new LinkedHashMap<String, Items>();
        var calcites = ConcreteMixerRecipes.members(MaterialGroups.Calcite);
        var ashes = ConcreteMixerRecipes.members(MaterialGroups.Ash);
        groups.put("calcite_dusts", ConcreteMixerRecipes.group(calcites, false));
        groups.put("calcite_dust_blocks", ConcreteMixerRecipes.group(calcites, true));
        groups.put("ash_dusts", ConcreteMixerRecipes.group(ashes, false));
        groups.put("ash_dust_blocks", ConcreteMixerRecipes.group(ashes, true));
        groups.values().removeIf(Objects::isNull);
        groups.put("stone_dusts", RecipeInputGroups.privateExactItems(DyeProcessingRecipes.stoneDusts()));
        for (String kind : PANELS) {
            var panels = DyeCatalog.DYES.stream()
                    .map(dye -> ResourceLocation.fromNamespaceAndPath("gt6ce", "panel_" + kind + "_" + dye.id()))
                    .map(id ->
                            new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow()))
                    .toList();
            groups.put("panels/" + kind, RecipeInputGroups.privateExactItems(panels));
        }
        for (var prefix : List.of(MaterialPrefix.dust, MaterialPrefix.dustTiny))
            for (boolean persulfate : new boolean[] {true, false}) {
                var members = reagentMembers(persulfate, prefix, 1);
                if (members.size() > 1)
                    groups.put(reagentPath(persulfate, prefix), RecipeInputGroups.privateItems(members));
            }
        return groups;
    }

    static String reagentPath(boolean persulfate, MaterialPrefix prefix) {
        return "bath_reagents/" + (persulfate ? "persulfate" : "firestone") + "/"
                + prefix.getName().toLowerCase(Locale.ROOT);
    }

    static List<ItemStack> reagentMembers(boolean persulfate, MaterialPrefix prefix, int count) {
        var names = persulfate
                ? List.of("SodiumPersulfate", "PotassiumPersulfate")
                : List.of("Firestone", "Pyrotheum", "Octine");
        return names.stream()
                .map(name -> SharedOreWashingRows.directForm(prefix, GTMaterialRegistry.get(name), count))
                .filter(stack -> !stack.isEmpty())
                .toList();
    }

    private static Map<String, Fluids> fluidDefaults() {
        var groups = new LinkedHashMap<String, Fluids>();
        groups.put("any_water", RecipeInputGroups.privateFluids("Water", "MnWtr", "DistW"));
        groups.put("undistilled_water", RecipeInputGroups.privateFluids("Water", "MnWtr"));
        groups.put("lubricants", RecipeInputGroups.privateFluids("Lubricant"));
        groups.put(ArcWeldingRules.INERT_GAS_TAG_PATH, RecipeInputGroups.privateFluids("Argon", "Helium"));
        groups.put(
                "vegetable_oils",
                RecipeInputGroups.privateFluids(
                        "Oil_Sunflower", "Oil_Olive", "Oil_Nut", "Oil_Seed", "Oil_Lin", "Oil_Hemp"));
        groups.put(
                "wood_treatment_oils",
                RecipeInputGroups.privateFluids(
                        "Oil_Seed", "Oil_Lin", "Oil_Hemp", "Oil_Nut", "Oil_Olive", "Oil_Sunflower", "Oil_Creosote"));
        var cooking = new TreeSet<String>();
        RegisteredFluids.all().forEach((field, entry) -> {
            if (!entry.hasFlag(RegisteredFluids.FluidFlags.COOKING_OIL)) return;
            var stack = GTFluids.stack(field, 1);
            if (stack != null && !stack.isEmpty()) cooking.add(field);
        });
        if (!cooking.isEmpty())
            groups.put("cooking_oils", RecipeInputGroups.privateFluids(cooking.toArray(String[]::new)));
        return groups;
    }

    static Items items(String path) {
        var group = ItemDefaults.ALL.get(path);
        if (group == null) return null;
        var key = ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
        return new Items(InputChoices.tagged(key), group.representative());
    }

    static Fluids fluids(String path) {
        var group = FluidDefaults.ALL.get(path);
        if (group == null) return null;
        var key = TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath("gt6ce", path));
        return new Fluids(InputChoices.tagged(key), group.representative());
    }

    public static void tags(BiConsumer<String, String> items, BiConsumer<String, String> fluids) {
        ItemDefaults.ALL.forEach((path, group) -> {
            for (var tag : group.choices().tags()) items.accept(path, "#" + tag.location());
            for (var item : group.choices().values())
                items.accept(path, BuiltInRegistries.ITEM.getKey(item).toString());
        });
        FluidDefaults.ALL.forEach((path, group) -> {
            for (var fluid : group.choices().values())
                fluids.accept(path, BuiltInRegistries.FLUID.getKey(fluid).toString());
        });
    }

    /** Optional common tags must not invalidate the group when the other loader is absent. */
    public static Collection<?> tagValues(String resource, Collection<?> values) {
        String prefix = resource.startsWith("gt6ce:tags/items/") ? "gt6ce:tags/items/" : "gt6ce:tags/item/";
        if (!resource.startsWith(prefix)
                || !resource.endsWith(".json")
                || !ItemDefaults.ALL.containsKey(resource.substring(prefix.length(), resource.length() - 5)))
            return values;
        return values.stream()
                .map(value -> value instanceof String id && (id.startsWith("#forge:") || id.startsWith("#c:"))
                        ? Map.of("id", id, "required", false)
                        : value)
                .toList();
    }
}
