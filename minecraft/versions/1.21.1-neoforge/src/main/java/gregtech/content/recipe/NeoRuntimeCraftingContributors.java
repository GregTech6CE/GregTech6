package gregtech.content.recipe;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.OriginalHandCraftingRows;
import gregtech.content.food.BottleFillingRows;
import gregtech.content.item.BottleItem;
import gregtech.content.recipe.WoodCraftingRow.IngredientSpec;
import gregtech.content.recipe.WoodCraftingRow.ItemSpec;
import gregtech.content.recipe.WoodCraftingRow.Shaped;
import gregtech.content.recipe.WoodCraftingRow.Shapeless;
import gregtech.content.recipe.WoodCraftingRow.Tag;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.content.tool.ManualToolRecipeCatalog;
import gregtech.content.transport.TrackRecipeCatalog;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.tool.GTToolType;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.slf4j.Logger;

/** NeoForge 1.21.1 runtime builders for bulk crafting families previously emitted as virtual JSON packs. */
final class NeoRuntimeCraftingContributors {
    private static final Logger LOGGER = LogUtils.getLogger();

    private NeoRuntimeCraftingContributors() {}

    static void addBottleFilling(List<RecipeHolder<?>> recipes) {
        int before = recipes.size();
        for (var family : BottleFillingRows.all()) {
            var outputItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse(family.itemId()));
            var emptyItem = family.itemId().equals("minecraft:honey_bottle")
                    ? Items.GLASS_BOTTLE
                    : BottleItem.emptyBottle().getItem();
            var container = new FiniteBottleFillingRecipe.ContainerIngredient(family.fluidKey()).toVanilla();
            var emptyIngredient = Ingredient.of(emptyItem);
            for (int count = 4; count >= 1; count--) {
                NonNullList<Ingredient> ingredients = NonNullList.createWithCapacity(count + 1);
                ingredients.add(container);
                for (int i = 0; i < count; i++) ingredients.add(emptyIngredient);
                var base = new ShapelessRecipe(
                        "gt.bottles", CraftingBookCategory.MISC, new ItemStack(outputItem, count), ingredients);
                var id = ResourceLocation.fromNamespaceAndPath(
                        GregTechIdentity.REGISTRY_NAMESPACE, "bottles/" + family.bottleId() + "_x" + count);
                recipes.add(new RecipeHolder<>(id, new FiniteBottleFillingRecipe(base)));
            }
        }
        LOGGER.info("[gregtech] Runtime finite bottle filling recipes: {} rows", recipes.size() - before);
    }

    static void addHandCrafting(List<RecipeHolder<?>> recipes, RegistryAccess access) {
        Map<ResourceLocation, byte[]> rows = new LinkedHashMap<>();
        OriginalHandCraftingRows.add(rows);
        var ops = access.createSerializationContext(JsonOps.INSTANCE);
        int added = 0;
        for (var entry : rows.entrySet()) {
            var path = entry.getKey().getPath();
            if (!path.startsWith("recipe/") || !path.endsWith(".json")) {
                throw new IllegalStateException("Invalid hand recipe resource " + entry.getKey());
            }
            var id = ResourceLocation.fromNamespaceAndPath(
                    entry.getKey().getNamespace(), path.substring(7, path.length() - 5));
            var json = JsonParser.parseString(new String(entry.getValue(), StandardCharsets.UTF_8));
            var recipe = Recipe.CODEC
                    .parse(ops, json)
                    .getOrThrow(message ->
                            new IllegalStateException("Invalid hand crafting recipe " + id + ": " + message));
            recipes.add(new RecipeHolder<>(id, recipe));
            added++;
        }
        LOGGER.info("[gregtech] Runtime original hand crafting recipes: {} rows", added);
    }

    static void addToolCrafting(List<RecipeHolder<?>> recipes) {
        int shaped = 0;
        int heads = 0;
        int assemblies = 0;
        List<String> without = new ArrayList<>();
        for (var type : GTToolType.values()) {
            var patterns = GTToolRecipes.shaped(type);
            for (int i = 0; i < patterns.size(); i++) {
                if (!GTToolPatternRecipe.hasMaterials(type, patterns.get(i))) continue;
                var id = ResourceLocation.fromNamespaceAndPath(
                        GregTechIdentity.REGISTRY_NAMESPACE, "tools/" + type.id() + (i == 0 ? "" : "_" + i));
                Recipe<?> recipe = type == GTToolType.FLINT_AND_TINDER
                        ? new GTFlintAndTinderRecipe(id)
                        : new GTToolCraftingRecipe(id, type, i);
                recipes.add(new RecipeHolder<>(id, recipe));
                shaped++;
            }
            boolean assembly = ManualToolRecipeCatalog.isHeadAssembly(type.definition());
            if (assembly) {
                var id = ResourceLocation.fromNamespaceAndPath(
                        GregTechIdentity.REGISTRY_NAMESPACE, "tools/" + type.id() + "_assembly");
                recipes.add(new RecipeHolder<>(id, new GTToolAssemblyRecipe(id, type)));
                assemblies++;
            }
            if (patterns.isEmpty() && !assembly) without.add(type.id());
            var headPatterns = GTToolRecipes.heads(type);
            for (int i = 0; i < headPatterns.size(); i++) {
                if (!GTToolPatternRecipe.hasMaterials(type, headPatterns.get(i))) continue;
                var id = ResourceLocation.fromNamespaceAndPath(
                        GregTechIdentity.REGISTRY_NAMESPACE, "tool_heads/" + type.id() + (i == 0 ? "" : "_" + i));
                recipes.add(new RecipeHolder<>(id, new GTToolHeadRecipe(id, type, i)));
                heads++;
            }
        }
        LOGGER.info(
                "[gregtech] Runtime manual tool recipes: {} shaped tools, {} head+handle assemblies, {} heads; original table without manual row: {}",
                shaped,
                assemblies,
                heads,
                without);

        Map<Integer, List<ItemStack>> batteriesByTier = new HashMap<>();
        for (var entry : GTChemicalBatteries.all()) {
            var block = entry.get();
            batteriesByTier
                    .computeIfAbsent(block.spec().tier(), ignored -> new ArrayList<>())
                    .add(new ItemStack(block.asItem()));
        }
        var assembliesByType = ElectricToolAssembly.values();
        int powered = 0;
        for (var material : GTMaterialRegistry.allMaterials()) {
            for (var spec : assembliesByType) {
                var batteries = batteriesByTier.get(spec.definition().tier());
                if (batteries == null || !spec.hasNonBatteryIngredients(material)) continue;
                for (var battery : batteries) {
                    if (!spec.acceptsBattery(battery)) continue;
                    var batteryId = BuiltInRegistries.ITEM.getKey(battery.getItem());
                    String suffix = "/" + batteryId.getPath();
                    var recipe = spec.recipe(material, battery, suffix);
                    if (recipe == null) continue;
                    var id = ResourceLocation.fromNamespaceAndPath(
                            GregTechIdentity.REGISTRY_NAMESPACE,
                            "electric_tools/" + spec.id + "/"
                                    + material.getName().toLowerCase(Locale.ROOT) + suffix);
                    recipes.add(new RecipeHolder<>(id, recipe));
                    powered++;
                }
            }
        }
        LOGGER.info("[gregtech] Runtime powered tool recipes: {} concrete material/battery assemblies", powered);
    }

    static void addTracks(List<RecipeHolder<?>> recipes) {
        int before = recipes.size();
        int skipped = 0;
        for (var row : TrackRecipeCatalog.rows()) {
            var output = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(row.output())), row.count());
            String[] patternRows = row.pattern().split("\\|");
            Map<Character, Ingredient> keys = new LinkedHashMap<>();
            boolean missing = output.isEmpty();
            for (var key : row.ingredients().entrySet()) {
                char symbol = key.getKey().charAt(0);
                if (!patternUsesSymbol(patternRows, symbol)) continue;
                var stack = resolveTrackIngredient(key.getValue());
                if (stack.isEmpty()) {
                    missing = true;
                    break;
                }
                keys.put(symbol, Ingredient.of(stack));
            }
            if (missing) {
                skipped++;
                LOGGER.warn("[gregtech] Missing source rail crafting identity {}", row.id());
                continue;
            }
            var pattern = ShapedRecipePattern.of(keys, List.of(patternRows));
            var recipe = new ShapedRecipe("gt.tracks", CraftingBookCategory.MISC, pattern, output);
            var id = ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, row.id());
            recipes.add(new RecipeHolder<>(id, recipe));
        }
        LOGGER.info(
                "[gregtech] Runtime original track crafting rows: {}; missing={}", recipes.size() - before, skipped);
    }

    static void addWoodCrafting(List<RecipeHolder<?>> recipes) {
        int before = recipes.size();
        for (var row : GTWoodRecipes.buildingRows()) addWoodRow(recipes, row, CraftingBookCategory.BUILDING);
        for (var row : TreatedWoodCraftingRows.ROWS) addWoodRow(recipes, row, CraftingBookCategory.MISC);
        LOGGER.info(
                "[gregtech] Runtime original wood crafting recipes: {} rows; source-explicit skipped tree rod rows={}",
                recipes.size() - before,
                GTWoodRecipes.SKIPPED_CRAFT_ROWS.size());
    }

    private static void addWoodRow(List<RecipeHolder<?>> recipes, WoodCraftingRow row, CraftingBookCategory category) {
        var id = ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, "wood/" + row.path());
        var output = resolveWoodStack(row, row.output());
        output.setCount(row.count());
        if (row.shape() instanceof Shaped shaped) {
            var keys = new LinkedHashMap<Character, Ingredient>();
            for (var key : shaped.keys()) keys.put(key.symbol(), woodIngredient(row, key.ingredient()));
            var base = new ShapedRecipe("gt.wood", category, ShapedRecipePattern.of(keys, shaped.pattern()), output);
            recipes.add(new RecipeHolder<>(id, new ToolShapedRecipe(base, shaped.allowMirror())));
        } else {
            var shapeless = (Shapeless) row.shape();
            NonNullList<Ingredient> ingredients =
                    NonNullList.createWithCapacity(shapeless.ingredients().size());
            for (var spec : shapeless.ingredients()) ingredients.add(woodIngredient(row, spec));
            recipes.add(new RecipeHolder<>(id, new ShapelessRecipe("gt.wood", category, output, ingredients)));
        }
    }

    private static ItemStack resolveWoodStack(WoodCraftingRow row, ItemSpec spec) {
        var stack = WoodCraftingRecipeInjector.resolve(spec);
        if (stack.isEmpty()) {
            throw new IllegalStateException(row.path() + " (" + row.source() + "): unresolved wood item " + spec);
        }
        return stack;
    }

    private static Ingredient woodIngredient(WoodCraftingRow row, IngredientSpec spec) {
        if (spec instanceof Tag tag) return Ingredient.of(ItemTags.create(ResourceLocation.parse(tag.id())));
        return Ingredient.of(resolveWoodStack(row, (ItemSpec) spec));
    }

    private static ItemStack resolveTrackIngredient(String value) {
        if (value.startsWith("item:")) {
            return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(value.substring(5))));
        }
        int colon = value.indexOf(':');
        var material = GTMaterialRegistry.get(value.substring(colon + 1));
        if (material == null || !material.isValid()) return ItemStack.EMPTY;
        return GTItems.getStack(
                value.startsWith("rail:") ? MaterialPrefix.railGt : MaterialPrefix.stick, material.resolve(), 1);
    }

    private static boolean patternUsesSymbol(String[] rows, char symbol) {
        for (String row : rows) if (row.indexOf(symbol) >= 0) return true;
        return false;
    }
}
