package gregtech.content.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gregtech.GregTechConfig;
import gregtech.api.material.GTMaterial;
import gregtech.content.data.GeneratedRecipeJson;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Normal wooden torches from GT6 Loader_Recipes_Vanilla's explicit fuel roster, not furnace fuels. */
public final class TorchCraftingRecipes {
    private static final List<String> BASE =
            List.of("oreRaw", "gem", "dust", "crushed", "crushedPurified", "crushedCentrifuged");
    private static final List<String> FULL =
            List.of("rockGt", "oreRaw", "ingot", "gem", "dust", "crushed", "crushedPurified", "crushedCentrifuged");
    private static final List<Fuel> BASIC_FUELS = List.of(
            new Fuel("Sulfur", 2, BASE),
            new Fuel("Phosphor", 6, BASE),
            new Fuel("Phosphorus", 6, BASE),
            new Fuel("BluePhosphorus", 6, BASE),
            new Fuel("RedPhosphorus", 6, BASE),
            new Fuel("WhitePhosphorus", 6, BASE),
            new Fuel("Blaze", 2, List.of("dustTiny")),
            new Fuel("Peat", 4, FULL));
    private static final List<Fuel> COAL_FUELS = List.of(
            new Fuel("Charcoal", 4, List.of("oreRaw", "ingot", "gem", "dust")),
            new Fuel("Coal", 4, FULL),
            new Fuel("CoalCoke", 8, FULL),
            new Fuel("Lignite", 2, FULL),
            new Fuel("LigniteCoke", 4, FULL),
            new Fuel("OilShale", 4, FULL));

    private record Fuel(String name, int count, List<String> prefixes) {
        GTMaterial material() {
            var material = GTMaterialRegistry.get(name);
            if (material == null || !material.isValid())
                throw new IllegalStateException("Missing source torch material " + name);
            return material;
        }
    }

    private TorchCraftingRecipes() {}

    public static Map<ResourceLocation, JsonObject> recipes() {
        var rows = new LinkedHashMap<ResourceLocation, JsonObject>();
        // Original disabledrecipes.torchesFromCoal defaults false and guards this entire family.
        List<Fuel> coalFuels = GregTechConfig.Rule.DISABLE_COAL_TORCHES.enabled() ? List.of() : COAL_FUELS;
        var registeredForms = registeredForms(coalFuels);
        for (var fuel : BASIC_FUELS) forms(rows, fuel, registeredForms);

        direct(rows, "resin", "gt6ce:rubber_resin", 4);
        direct(rows, "dry_grass", "gt6ce:dry_grass", 1);
        // External solid tar, torchberries and Netherlicious shroomlight belong to their compatibility loaders.
        // Never substitute a fluid bottle or the unrelated vanilla shroomlight block for those source items.
        fluid(rows, "Resin_Rubber", 6, 6);
        fluid(rows, "Resin_Spruce", 6, 6);
        fluid(rows, "Sap_Maple", 6, 2);
        fluid(rows, "Sap_Rainbow", 8, 4);
        fluid(rows, "Creosote", 6, 2);
        for (var fuel : coalFuels) forms(rows, fuel, registeredForms);
        rows.put(ResourceLocation.fromNamespaceAndPath("gt6ce", "vanilla/soul_torches"), soulTorches());
        return Map.copyOf(rows);
    }

    /** Modern soul conversion uses the live block tag, not a similarly named item tag. */
    private static JsonObject soulTorches() {
        var json = new JsonObject();
        json.addProperty("type", "minecraft:crafting_shapeless");
        var ingredients = new JsonArray();
        for (int i = 0; i < 4; i++) ingredients.add(item("minecraft:torch"));
        var base = new JsonObject();
        base.addProperty("type", "gt6ce:block_tag");
        base.addProperty("tag", "minecraft:soul_fire_base_blocks");
        ingredients.add(base);
        json.add("ingredients", ingredients);
        json.add("result", GeneratedRecipeJson.resultJson("minecraft:soul_torch", 4));
        return json;
    }

    private static Map<GTMaterial, Map<String, List<String>>> registeredForms(List<Fuel> coalFuels) {
        Map<GTMaterial, Map<String, List<String>>> index = new IdentityHashMap<>();
        for (var fuels : List.of(BASIC_FUELS, coalFuels)) {
            for (var fuel : fuels) {
                var byPrefix = index.computeIfAbsent(fuel.material().resolve(), ignored -> new HashMap<>());
                for (String prefix : fuel.prefixes()) byPrefix.computeIfAbsent(prefix, ignored -> new ArrayList<>());
            }
        }
        for (var item : BuiltInRegistries.ITEM) {
            for (var form : ItemMaterialForms.registeredForms(item)) {
                var byPrefix = index.get(form.material());
                if (byPrefix == null) continue;
                var ids = byPrefix.get(PrefixRegistry.sourceName(form.prefix().getName()));
                if (ids == null) continue;
                // Resolve the same GT aliases as ConfiguredRecipeRules before collecting alternatives.
                var stack = new ItemStack(item);
                var target = MaterialUnification.hiddenDuplicate(stack)
                        ? MaterialUnification.canonical(stack).getItem()
                        : item;
                ids.add(BuiltInRegistries.ITEM.getKey(target).toString());
            }
        }
        return index;
    }

    private static void forms(
            Map<ResourceLocation, JsonObject> rows,
            Fuel fuel,
            Map<GTMaterial, Map<String, List<String>>> registeredForms) {
        var material = fuel.material();
        var byPrefix = registeredForms.get(material.resolve());
        for (String prefix : fuel.prefixes()) {
            var ids = new LinkedHashSet<String>();
            var canonical = GTItems.getStack(PrefixRegistry.byName(prefix), material, 1);
            if (!canonical.isEmpty())
                ids.add(BuiltInRegistries.ITEM.getKey(canonical.getItem()).toString());
            // Include extant GT form identities even where preferred output unification selects vanilla.
            ids.addAll(byPrefix.get(prefix));
            if (ids.isEmpty()) continue; // The source ore-dictionary recipe is likewise unavailable without this form.
            var alternatives = new JsonArray();
            ids.forEach(id -> alternatives.add(item(id)));
            put(
                    rows,
                    fuel.name().toLowerCase(Locale.ROOT) + "/" + prefix.toLowerCase(Locale.ROOT),
                    fuel.count(),
                    List.of("X", "S"),
                    Map.of("X", alternatives, "S", tag("gt6ce:ammunition/sticks_wood")));
        }
    }

    private static void direct(Map<ResourceLocation, JsonObject> rows, String name, String id, int count) {
        if (BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)) == Items.AIR) return;
        put(rows, name, count, List.of("X", "S"), Map.of("X", item(id), "S", tag("gt6ce:ammunition/sticks_wood")));
    }

    private static void fluid(Map<ResourceLocation, JsonObject> rows, String fluid, int large, int small) {
        for (int amount : new int[] {1000, 250}) {
            var container = new JsonObject();
            container.addProperty("type", "gt6ce:finite_fluid_container_" + amount);
            container.addProperty("fluid", fluid);
            for (boolean string : new boolean[] {false, true})
                put(
                        rows,
                        fluid.toLowerCase(Locale.ROOT) + "/" + amount + (string ? "_string" : "_wool"),
                        amount == 1000 ? large : small,
                        string ? List.of("WCW", "WSW") : List.of("WC", "S "),
                        Map.of(
                                "W",
                                string ? item("minecraft:string") : tag("minecraft:wool"),
                                "C",
                                container,
                                "S",
                                tag("gt6ce:ammunition/sticks_wood")));
        }
    }

    private static JsonObject item(String id) {
        var json = new JsonObject();
        json.addProperty("item", id);
        return json;
    }

    private static JsonObject tag(String id) {
        var json = new JsonObject();
        json.addProperty("tag", id);
        return json;
    }

    private static void put(
            Map<ResourceLocation, JsonObject> rows,
            String id,
            int count,
            List<String> pattern,
            Map<String, ? extends JsonElement> ingredients) {
        var json = new JsonObject();
        json.addProperty("type", "gt6ce:tool_shaped");
        json.addProperty("group", "gt.torches");
        json.addProperty("allow_mirror", false);
        var shape = new JsonArray();
        pattern.forEach(shape::add);
        json.add("pattern", shape);
        var key = new JsonObject();
        ingredients.forEach(key::add);
        json.add("key", key);
        json.add("result", GeneratedRecipeJson.resultJson("minecraft:torch", count));
        rows.put(ResourceLocation.fromNamespaceAndPath("gt6ce", "vanilla/torch/" + id), json);
    }
}
