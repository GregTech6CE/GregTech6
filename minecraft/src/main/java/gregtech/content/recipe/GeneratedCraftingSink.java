package gregtech.content.recipe;

import gregtech.bridge.recipe.RecipeLookupCompat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.jetbrains.annotations.Nullable;

/**
 * Shared output sink for generated crafting recipes.
 *
 * <p>Builds concrete crafting recipes directly into a runtime batch on both loaders, and also
 * supports datapack JSON emission on 1.21.1 when explicitly requested.</p>
 */
public final class GeneratedCraftingSink {
    private final @Nullable RecipeManager manager;
    private final @Nullable RecipeLookupCompat.MutableBatch batch;
    private final @Nullable CraftingDatapackTarget datapack;
    private final int initialSize;

    private GeneratedCraftingSink(
            @Nullable RecipeManager manager,
            @Nullable RecipeLookupCompat.MutableBatch batch,
            @Nullable CraftingDatapackTarget datapack) {
        this.manager = manager;
        this.batch = batch;
        this.datapack = datapack;
        this.initialSize = batch != null
                ? batch.size()
                : Objects.requireNonNull(datapack, "datapack").size();
    }

    public static GeneratedCraftingSink datapack(Map<ResourceLocation, byte[]> data) {
        return new GeneratedCraftingSink(null, null, CraftingDatapackTarget.of(data));
    }

    public static GeneratedCraftingSink runtime(RecipeManager manager) {
        return new GeneratedCraftingSink(
                Objects.requireNonNull(manager, "manager"), RecipeLookupCompat.MutableBatch.fromManager(manager), null);
    }

    public static GeneratedCraftingSink batch(RecipeLookupCompat.MutableBatch batch) {
        return new GeneratedCraftingSink(null, Objects.requireNonNull(batch, "batch"), null);
    }

    public void shaped(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            String[] pattern,
            Map<Character, Ingredient> key,
            boolean allowMirror) {
        shaped(id, group, category, output, pattern, key, allowMirror, false);
    }

    public void shaped(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            String[] pattern,
            Map<Character, Ingredient> key,
            boolean allowMirror,
            boolean requireEmptyFluidContainers) {
        if (batch != null) {
            ShapedRecipe base = RecipeLookupCompat.shapedFromPattern(id, group, category, output, pattern, key);
            batch.add(id, new ToolShapedRecipe(base, allowMirror, requireEmptyFluidContainers));
            return;
        }
        if (requireEmptyFluidContainers) {
            throw new UnsupportedOperationException("Empty fluid container flag requires runtime batch sink");
        }
        datapack.shaped(id, group, category, output, pattern, key, allowMirror);
    }

    public void creosoteAxle(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            String[] pattern,
            Map<Character, Ingredient> key) {
        if (batch == null) throw new UnsupportedOperationException("Creosote axle requires runtime batch sink");
        ShapedRecipe base = RecipeLookupCompat.shapedFromPattern(id, group, category, output, pattern, key);
        batch.add(id, new CreosoteAxleRecipe(base));
    }

    public void plainShaped(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            String[] pattern,
            Map<Character, Ingredient> key) {
        if (batch == null) throw new UnsupportedOperationException("Plain shaped recipe requires runtime batch sink");
        batch.add(id, RecipeLookupCompat.shapedFromPattern(id, group, category, output, pattern, key));
    }

    public void shapeless(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients) {
        if (batch != null) {
            batch.add(id, RecipeLookupCompat.shapeless(id, group, category, output, toNonNullList(ingredients)));
            return;
        }
        datapack.shapeless(id, group, category, output, ingredients);
    }

    public void toolShapeless(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients,
            FormConversionSelector selector) {
        toolShapeless(id, group, category, output, ingredients, selector, false);
    }

    public void toolShapeless(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients,
            FormConversionSelector selector,
            boolean requireEmptyFluidContainers) {
        if (batch != null) {
            batch.add(
                    id,
                    new ToolShapelessRecipe(
                            RecipeLookupCompat.shapeless(id, group, category, output, toNonNullList(ingredients)),
                            selector,
                            "",
                            "",
                            requireEmptyFluidContainers,
                            FormConversionPlacement.FIXED));
            return;
        }
        if (requireEmptyFluidContainers) {
            throw new UnsupportedOperationException("Empty fluid container flag requires runtime batch sink");
        }
        datapack.toolShapeless(id, group, category, output, ingredients);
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
        if (batch != null) {
            batch.add(
                    id,
                    ToolShapelessRecipe.withExpandedTools(
                            RecipeLookupCompat.shapeless(id, group, category, output, toNonNullList(ingredients)),
                            selector,
                            inputPrefix,
                            materialName,
                            false,
                            FormConversionPlacement.FIXED));
            return;
        }
        datapack.orderedFormConversion(id, group, category, output, ingredients, selector, inputPrefix, materialName);
    }

    public void custom(ResourceLocation id, CraftingRecipe recipe) {
        if (batch == null) {
            throw new UnsupportedOperationException("Custom crafting recipe requires runtime batch sink");
        }
        batch.add(id, recipe);
    }

    public int writtenCount() {
        return (batch != null ? batch.size() : datapack.size()) - initialSize;
    }

    public boolean isDatapack() {
        return batch == null;
    }

    public void commit() {
        if (manager != null && batch != null) batch.replaceUnique(manager);
    }

    private static NonNullList<Ingredient> toNonNullList(List<Ingredient> ingredients) {
        if (ingredients instanceof NonNullList<Ingredient> existing) return existing;
        NonNullList<Ingredient> list = NonNullList.createWithCapacity(ingredients.size());
        list.addAll(ingredients);
        return list;
    }
}
