package gregtech.content.recipe;

import gregtech.GregTechConfig;
import gregtech.bridge.platform.Mc;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.content.transport.TrackRecipeCatalog;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.mod.GregTechIdentity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;

/**
 * Removes conflicting shaped vanilla/mod rail rows and registers GT6's track crafting recipes from
 * {@link TrackRecipeCatalog}.
 */
public final class TrackCraftingRecipeInjector {
    private static final Set<Item> REPLACED =
            Set.of(Items.RAIL, Items.POWERED_RAIL, Items.DETECTOR_RAIL, Items.ACTIVATOR_RAIL);
    private static final List<String> REGISTERED = new ArrayList<>();

    private TrackCraftingRecipeInjector() {}

    /** Recipe ids the last server start added, for tests and reports. */
    public static List<String> registeredIds() {
        return List.copyOf(REGISTERED);
    }

    static int apply(RuntimeRecipeBatch batch, RegistryAccess access) {
        REGISTERED.clear();
        int removed = batch.removeIf((id, recipe) -> !id.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE)
                && (id.getNamespace().equals("minecraft")
                                ? GregTechConfig.Rule.REPLACE_VANILLA_RECIPES
                                : GregTechConfig.Rule.REPLACE_MOD_RECIPES)
                        .enabled()
                && recipe instanceof ShapedRecipe
                && REPLACED.contains(recipe.getResultItem(access).getItem()));
        if (removed > 0) {
            Mc.logger().info("[gregtech] Replaced {} conflicting shaped rail recipes", removed);
        }
        var sink = batch.sink();
        int added = 0;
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
                Mc.logger().warn("[gregtech] Missing source rail crafting identity {}", row.id());
                continue;
            }
            ResourceLocation id = Mc.gregtechId(row.id());
            sink.plainShaped(id, "gt.tracks", CraftingBookCategory.MISC, output, patternRows, keys);
            REGISTERED.add(id.toString());
            added++;
        }
        Mc.logger().info("Registered {} GT6 track crafting rows (missing={})", added, skipped);
        return added;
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
