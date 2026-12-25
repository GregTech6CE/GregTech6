package gregtech.content.recipe;

import gregtech.bridge.platform.Mc;
import gregtech.content.block.wood.WoodSpecies;
import gregtech.content.recipe.WoodCraftingRow.IngredientSpec;
import gregtech.content.recipe.WoodCraftingRow.Item;
import gregtech.content.recipe.WoodCraftingRow.ItemSpec;
import gregtech.content.recipe.WoodCraftingRow.MaterialForm;
import gregtech.content.recipe.WoodCraftingRow.Shaped;
import gregtech.content.recipe.WoodCraftingRow.Shapeless;
import gregtech.content.recipe.WoodCraftingRow.Tag;
import gregtech.content.recipe.WoodCraftingRow.Tool;
import gregtech.content.recipe.WoodCraftingRow.WoodBlock;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTToolItems;
import gregtech.content.registry.GTWoods;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

/** Resolves original wood recipes and holds shared diagnostics for runtime injection. */
public final class WoodCraftingRecipeInjector {
    private static final String NATURAL_PREFIX = GregTechIdentity.REGISTRY_NAMESPACE + ":wood/natural/";
    private static final List<String> REGISTERED = new ArrayList<>();
    private static final List<String> TREATED_REGISTERED = new ArrayList<>();

    private WoodCraftingRecipeInjector() {}

    public static ItemStack resolve(ItemSpec spec) {
        if (spec instanceof Item item)
            return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(item.id())));
        if (spec instanceof MaterialForm form) {
            var material = GTMaterialRegistry.get(form.material());
            return material == null || !material.isValid()
                    ? ItemStack.EMPTY
                    : GTItems.getStack(form.prefix(), material, 1);
        }
        if (spec instanceof Tool tool) {
            var item = GTToolItems.get(
                    switch (tool) {
                        case SAW -> GTToolType.SAW;
                        case FILE -> GTToolType.FILE;
                    });
            return item == null ? ItemStack.EMPTY : new ItemStack(item);
        }
        var wood = (WoodBlock) spec;
        for (WoodSpecies species : WoodSpecies.values()) {
            if (!species.id().equals(wood.species())) continue;
            return switch (wood.form()) {
                case LOG -> new ItemStack(GTWoods.log(species));
                case PLANKS -> new ItemStack(GTWoods.planks(species));
                case STRIPPED -> new ItemStack(GTWoods.strippedLog(species));
            };
        }
        return ItemStack.EMPTY;
    }

    /** Recipe ids the last server start added, for tests and reports. */
    public static List<String> registeredIds() {
        return REGISTERED.stream().filter(id -> !id.startsWith(NATURAL_PREFIX)).toList();
    }

    public static List<String> treatedRegisteredIds() {
        return List.copyOf(TREATED_REGISTERED);
    }

    public static List<String> speciesIds() {
        return GTWoodRecipes.SPECIES.stream().map(GTWoodRecipes.Species::id).toList();
    }

    static void clearDiagnostics() {
        REGISTERED.clear();
        TREATED_REGISTERED.clear();
    }

    static void recordRegistered(String id, boolean treated) {
        (treated ? TREATED_REGISTERED : REGISTERED).add(id);
    }

    static int totalRegisteredCount() {
        return REGISTERED.size() + TREATED_REGISTERED.size();
    }

    static int add(GeneratedCraftingSink sink) {
        clearDiagnostics();
        for (var row : GTWoodRecipes.buildingRows()) addRow(sink, row, CraftingBookCategory.BUILDING);
        for (var row : TreatedWoodCraftingRows.ROWS) addRow(sink, row, CraftingBookCategory.MISC);
        int added = totalRegisteredCount();
        Mc.logger()
                .info(
                        "Registered {} GT6 wood dictionary crafting rows for {} species",
                        added,
                        speciesIds().size());
        return added;
    }

    private static void addRow(GeneratedCraftingSink sink, WoodCraftingRow row, CraftingBookCategory category) {
        boolean treated = category == CraftingBookCategory.MISC;
        var id = Mc.gregtechId("wood/" + row.path());
        var output = resolve(row.output());
        if (output.isEmpty()) {
            unresolved(row, "result " + row.output(), treated);
            return;
        }
        output.setCount(row.count());
        if (row.shape() instanceof Shaped shaped) {
            var keys = new LinkedHashMap<Character, Ingredient>();
            for (var key : shaped.keys()) {
                var ingredient = ingredient(key.ingredient());
                if (ingredient == null) {
                    unresolved(row, "key '" + key.symbol() + "' (" + key.ingredient() + ")", treated);
                    return;
                }
                keys.put(key.symbol(), ingredient);
            }
            sink.shaped(
                    id,
                    "gt.wood",
                    category,
                    output,
                    shaped.pattern().toArray(String[]::new),
                    keys,
                    shaped.allowMirror());
        } else {
            var shapeless = (Shapeless) row.shape();
            var ingredients = new ArrayList<Ingredient>(shapeless.ingredients().size());
            for (var spec : shapeless.ingredients()) {
                var ingredient = ingredient(spec);
                if (ingredient == null) {
                    unresolved(row, "ingredient " + spec, treated);
                    return;
                }
                ingredients.add(ingredient);
            }
            sink.shapeless(id, "gt.wood", category, output, ingredients);
        }
        recordRegistered(id.toString(), treated);
    }

    private static @Nullable Ingredient ingredient(IngredientSpec spec) {
        if (spec instanceof Tag tag) return Ingredient.of(ItemTags.create(ResourceLocation.parse(tag.id())));
        var stack = resolve((ItemSpec) spec);
        return stack.isEmpty() ? null : Ingredient.of(stack);
    }

    private static void unresolved(WoodCraftingRow row, String spec, boolean required) {
        String message = row.path() + " (" + row.source() + "): unresolved " + spec;
        if (required) throw new IllegalStateException(message);
        Mc.logger().debug("[gregtech] wood row skipped: {}", message);
    }
}
