package gregtech.content.recipe;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;

/** Version-specific datapack JSON output target for {@link GeneratedCraftingSink}. */
public final class CraftingDatapackTarget {
    private CraftingDatapackTarget() {}

    public static CraftingDatapackTarget of(Map<ResourceLocation, byte[]> data) {
        throw new UnsupportedOperationException("Datapack crafting sink is only supported on 1.21.1+");
    }

    public int size() {
        throw new UnsupportedOperationException("Datapack crafting sink is only supported on 1.21.1+");
    }

    public void shaped(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            String[] pattern,
            Map<Character, Ingredient> key,
            boolean allowMirror) {
        throw new UnsupportedOperationException("Datapack crafting sink is only supported on 1.21.1+");
    }

    public void shapeless(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients) {
        throw new UnsupportedOperationException("Datapack crafting sink is only supported on 1.21.1+");
    }

    public void toolShapeless(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients) {
        throw new UnsupportedOperationException("Datapack crafting sink is only supported on 1.21.1+");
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
        throw new UnsupportedOperationException("Datapack crafting sink is only supported on 1.21.1+");
    }
}
