package gregtech.content.recipe;

import gregtech.platform.neoforge.recipe.OriginalCraftingJson;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;

/** Version-specific datapack JSON output target for {@link GeneratedCraftingSink}. */
public final class CraftingDatapackTarget {
    private final Map<ResourceLocation, byte[]> data;

    private CraftingDatapackTarget(Map<ResourceLocation, byte[]> data) {
        this.data = Objects.requireNonNull(data, "data");
    }

    public static CraftingDatapackTarget of(Map<ResourceLocation, byte[]> data) {
        return new CraftingDatapackTarget(data);
    }

    public int size() {
        return data.size();
    }

    public void shaped(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            String[] pattern,
            Map<Character, Ingredient> key,
            boolean allowMirror) {
        OriginalCraftingJson.shaped(data, id, group, category, output, pattern, key, allowMirror);
    }

    public void shapeless(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients) {
        OriginalCraftingJson.shapeless(data, id, group, category, output, ingredients);
    }

    public void toolShapeless(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients) {
        OriginalCraftingJson.toolShapeless(data, id, group, category, output, ingredients);
    }

    public void orderedFormConversion(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients,
            FormConversionSelector selector,
            String inputPrefix,
            String materialName) {
        OriginalCraftingJson.orderedFormConversion(
                data, id, group, category, output, ingredients, selector, inputPrefix, materialName);
    }
}
