package gregtech.content.recipe;

import com.google.gson.*;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.content.data.GeneratedRecipeJson;
import gregtech.content.registry.GTItems;
import gregtech.content.transport.TransportCraftingCatalog;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;

/** Native form/registry lookup for the shared original registration-pattern catalog. */
public final class TransportCraftingInputs {
    private TransportCraftingInputs() {}

    public static Ingredient resolve(TransportCraftingCatalog.Input input) {
        if (input.kind().equals("tag"))
            return Ingredient.of(net.minecraft.tags.ItemTags.create(ResourceLocation.parse(input.name())));
        if (input.kind().equals("item")) {
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(input.name()));
            return item == Items.AIR ? Ingredient.EMPTY : Ingredient.of(item);
        }
        if (input.kind().equals("casing")) {
            var prefix = input.name().equals("casingMachineDouble")
                    ? gregtech.engine.prefix.BlockMaterialPrefix.casingMachineDouble
                    : gregtech.engine.prefix.BlockMaterialPrefix.casingMachine;
            var material = input.material();
            var materials =
                    material.getId() < 0 ? gregtech.content.data.MaterialGroups.members(material) : Set.of(material);
            var stacks = materials.stream()
                    .map(m -> gregtech.content.registry.GTBlocks.getStack(prefix, m))
                    .filter(stack -> !stack.isEmpty())
                    .toList();
            return stacks.isEmpty() ? Ingredient.EMPTY : Ingredient.of(stacks.stream());
        }
        if (input.kind().equals("wire") || input.kind().equals("cable")) {
            boolean insulated = input.kind().equals("cable");
            int size = Integer.parseInt(input.name());
            var material = input.material();
            var targets =
                    material.getId() < 0 ? gregtech.content.data.MaterialGroups.members(material) : Set.of(material);
            var wires = gregtech.content.registry.GTWires.all().stream()
                    .map(v -> v.get())
                    .filter(b -> b.spec().size() == size
                            && b.spec().insulated() == insulated
                            && targets.contains(b.spec().material()))
                    .map(b -> new ItemStack(b))
                    .toList();
            return wires.isEmpty() ? Ingredient.EMPTY : Ingredient.of(wires.stream());
        }
        var prefix = PrefixRegistry.byName(input.name());
        if (prefix == null) return Ingredient.EMPTY;
        var material = input.material();
        var materials =
                material.getId() < 0 ? gregtech.content.data.MaterialGroups.members(material) : Set.of(material);
        var stacks = materials.stream()
                .map(m -> GTItems.getStack(prefix, m))
                .filter(s -> !s.isEmpty())
                .toList();
        return stacks.isEmpty() ? Ingredient.EMPTY : Ingredient.of(stacks.stream());
    }
    /** Resolved inputs for a transport crafting row, with unused shaped keys filtered out. */
    public record ResolvedRow(List<Ingredient> ingredients, Map<Character, Ingredient> key) {}

    public static Optional<ResolvedRow> resolveRow(TransportCraftingCatalog.Row row) {
        if (row.unpack()) {
            var ingredients = new ArrayList<Ingredient>(row.key().size());
            for (var entry : row.key().entrySet()) {
                var ingredient = resolve(entry.getValue());
                if (ingredient == Ingredient.EMPTY) return Optional.empty();
                ingredients.add(ingredient);
            }
            return Optional.of(new ResolvedRow(ingredients, Map.of()));
        }
        var key = new LinkedHashMap<Character, Ingredient>();
        for (var entry : row.key().entrySet()) {
            if (row.pattern().stream().noneMatch(p -> p.indexOf(entry.getKey()) >= 0)) continue;
            var ingredient = resolve(entry.getValue());
            if (ingredient == Ingredient.EMPTY) return Optional.empty();
            key.put(entry.getKey(), ingredient);
        }
        return Optional.of(new ResolvedRow(List.of(), key));
    }

    public static Optional<JsonObject> json(TransportCraftingCatalog.Row row) {
        var resolved = resolveRow(row);
        if (resolved.isEmpty()) return Optional.empty();
        var key = new JsonObject();
        var ingredients = new JsonArray();
        if (row.unpack()) {
            for (var ingredient : resolved.get().ingredients()) {
                ingredients.add(CraftingRecipeCompat.ingredientToJson(ingredient));
            }
        } else {
            for (var entry : resolved.get().key().entrySet()) {
                key.add(entry.getKey().toString(), CraftingRecipeCompat.ingredientToJson(entry.getValue()));
            }
        }
        var result = GeneratedRecipeJson.resultJson(row.output(), row.count());
        var json = new JsonObject();
        json.addProperty("type", row.unpack() ? "gt6ce:tool_shapeless" : "gt6ce:tool_shaped");
        json.addProperty("group", "gt.hand");
        json.addProperty("allow_mirror", false);
        json.addProperty("require_empty_fluid_containers", row.empty());
        if (row.unpack()) {
            json.add("ingredients", ingredients);
        } else {
            var pattern = new JsonArray();
            row.pattern().forEach(pattern::add);
            json.add("pattern", pattern);
            json.add("key", key);
        }
        json.add("result", result);
        return Optional.of(json);
    }
}
