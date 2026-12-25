package gregtech.compat.common;

import com.google.gson.Gson;
import gregtech.bridge.platform.LoaderHooks;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.registry.GTItems;
import gregtech.engine.compat.CompatSpecs;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.world.item.crafting.RecipeManager;

/**
 * Adds compat crafting rows and disables audited foreign recipes by id.
 * The in-memory pack is not always the last datapack, so a reload listener also drops those ids
 * after the recipe manager has applied every pack.
 */
public final class CompatCraftingPack {
    private static final Gson GSON = new Gson();

    private CompatCraftingPack() {}

    /** Namespaces this pack can override for the installed mods, regardless of the current recipe switch. */
    public static void addOverrideNamespaces(Set<String> namespaces) {
        for (var module : CompatSpecs.modules()) {
            if (!LoaderHooks.isModLoaded(module.modernId())) continue;
            for (var removal : module.removals()) {
                namespaces.add(ResourceLocation.parse(removal.recipeId()).getNamespace());
            }
        }
    }

    public static void contribute(Map<ResourceLocation, byte[]> generated) {
        for (var module : CompatSpecs.modules()) {
            if (!LoaderHooks.isModLoaded(module.modernId())) continue;
            for (var row : module.crafting()) add(generated, row);
            for (var row : module.shaped()) addShaped(generated, row);
            if (gregtech.GregTechConfig.Rule.REPLACE_MOD_RECIPES.enabled())
                for (var removal : module.removals()) disable(generated, removal);
        }
    }

    private static void add(Map<ResourceLocation, byte[]> generated, CompatSpecs.CraftingRow row) {
        var ingredients = new ArrayList<Object>();
        for (var input : row.inputs()) {
            var ingredient = ingredient(input);
            if (ingredient == null) return;
            ingredients.add(ingredient);
        }
        var output = ingredient(row.output());
        if (!(output instanceof Map<?, ?> result)) return;
        var json = new LinkedHashMap<String, Object>();
        json.put("type", "minecraft:crafting_shapeless");
        json.put("group", "gt.compat");
        json.put("ingredients", ingredients);
        json.put(
                "result",
                CompatCommonBridge.recipeResult(result.get("item"), row.output().count()));
        put(generated, CompatCommonBridge.recipeFile("gt6ce", row.id()), json);
    }

    private static void addShaped(Map<ResourceLocation, byte[]> generated, CompatSpecs.ShapedRow row) {
        var key = new LinkedHashMap<String, Object>();
        for (var entry : row.keys()) {
            var ingredient = ingredient(entry.stack());
            if (ingredient == null || entry.symbol().length() != 1) return;
            key.put(entry.symbol(), ingredient);
        }
        var output = ingredient(row.output());
        if (!(output instanceof Map<?, ?> result)) return;
        var json = new LinkedHashMap<String, Object>();
        json.put("type", row.toolRecipe() ? "gt6ce:tool_shaped" : "minecraft:crafting_shaped");
        if (row.toolRecipe()) {
            json.put("allow_mirror", false);
        }
        json.put("group", "gt.compat");
        json.put("pattern", row.pattern());
        json.put("key", key);
        json.put(
                "result",
                CompatCommonBridge.recipeResult(result.get("item"), row.output().count()));
        put(generated, CompatCommonBridge.recipeFile("gt6ce", row.id()), json);
    }

    private static void disable(Map<ResourceLocation, byte[]> generated, CompatSpecs.Removal removal) {
        var id = ResourceLocation.parse(removal.recipeId());
        var json = new LinkedHashMap<String, Object>();
        json.put("type", "minecraft:crafting_shapeless");
        CompatCommonBridge.writeDisabledEntry(json);
        put(generated, CompatCommonBridge.recipeFile(id.getNamespace(), id.getPath()), json);
    }

    private static Object ingredient(CompatSpecs.Stack stack) {
        if (stack instanceof CompatSpecs.Stack.Item item) return Map.of("item", item.id());
        if (stack instanceof CompatSpecs.Stack.Tag tag) return Map.of("tag", CompatCommonBridge.tagId(tag));
        if (stack instanceof CompatSpecs.Stack.Form form) {
            var prefix = PrefixRegistry.byName(form.prefix());
            var material = GTMaterialRegistry.get(form.material());
            if (prefix == null || !material.isValid()) return null;
            var resolved = GTItems.getStack(prefix, material, 1);
            if (resolved.isEmpty()) return null;
            var key = BuiltInRegistries.ITEM.getKey(resolved.getItem());
            return key == null ? null : Map.of("item", key.toString());
        }
        throw new IllegalStateException(stack.getClass().getName());
    }

    private static void put(Map<ResourceLocation, byte[]> generated, ResourceLocation file, Map<String, Object> json) {
        generated.put(file, GSON.toJson(json).getBytes(StandardCharsets.UTF_8));
    }

    /** Runs after the recipe manager because both loaders append these listeners to the reload. */
    public static void addReloadListeners(RecipeManager manager, Consumer<PreparableReloadListener> add) {
        add.accept((barrier, resources, preparations, reload, background, game) ->
                barrier.wait(null).thenRunAsync(() -> Removals.strip(manager), game));
    }

    static final class Removals {
        private Removals() {}

        private static void strip(RecipeManager manager) {
            if (!gregtech.GregTechConfig.Rule.REPLACE_MOD_RECIPES.enabled()) return;
            var removed = new HashSet<ResourceLocation>();
            for (var module : CompatSpecs.modules()) {
                if (!LoaderHooks.isModLoaded(module.modernId())) continue;
                for (var removal : module.removals()) removed.add(ResourceLocation.parse(removal.recipeId()));
            }
            if (removed.isEmpty()) return;
            var kept = new ArrayList<RecipeLookupCompat.RecipeEntry>();
            int dropped = 0;
            for (var entry : RecipeLookupCompat.entries(manager)) {
                if (removed.contains(entry.id())) dropped++;
                else kept.add(entry);
            }
            if (dropped == 0) return;
            RecipeLookupCompat.replaceUnique(manager, kept);
            com.mojang.logging.LogUtils.getLogger()
                    .info("[gregtech] Removed {} compat recipes still provided by a later datapack", dropped);
        }
    }
}
