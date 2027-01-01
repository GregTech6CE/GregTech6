package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.content.item.GTToolItem;
import gregtech.content.tool.OriginalToolMaterials;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.GTToolType;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * GT6's flint and tinder rows ({@code Loader_Tools}): {@code "T "/" F"} — a whitelisted striking
 * material above a piece of flint, restricted to the per-group prefixes from
 * {@link OriginalToolMaterials#flintAndTinderPrefixes(GTMaterial)}.
 */
public final class GTFlintAndTinderRecipe extends GTToolPatternRecipe {

    public GTFlintAndTinderRecipe(ResourceLocation id) {
        super(
                id,
                GTToolType.FLINT_AND_TINDER,
                GTToolRecipes.shaped(GTToolType.FLINT_AND_TINDER).get(0));
    }

    @Override
    public int patternIndex() {
        return 0;
    }

    /**
     * Accepts only the striking prefixes registered for the resolved material in GT6
     * {@code Loader_Tools}.
     */
    @Override
    protected GTMaterial classify(ItemStack stack, char letter, @Nullable GTMaterial material) {
        if (letter != 'T') return super.classify(stack, letter, material);
        var form = gregtech.engine.material.ItemMaterialForms.itemForm(stack);
        if (form == null) return null;
        GTMaterial found = form.material().resolve();
        if (found == null
                || !OriginalToolMaterials.flintAndTinderPrefixes(found).contains(form.prefix())) {
            return null;
        }
        return material == null || material == found ? found : null;
    }

    /**
     * GT6 registers these rows per explicit whitelist group without requiring tool stats, so
     * eligibility follows {@link OriginalToolMaterials#flintAndTinderPrefixes(GTMaterial)}.
     */
    @Override
    protected boolean acceptsMaterial(GTMaterial material) {
        return !OriginalToolMaterials.flintAndTinderPrefixes(material).isEmpty();
    }

    @Override
    protected ItemStack assembleFrom(Match match) {
        GTMaterial flint = GTMaterialRegistry.get("Flint");
        return GTToolItem.create(type, match.material(), flint == null ? match.material() : flint);
    }

    @Override
    public net.minecraft.world.item.crafting.RecipeSerializer<?> getSerializer() {
        return GTToolRecipeSerializers.CRAFTING;
    }
}
