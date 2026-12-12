package gregtech.content.recipe;

import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.platform.Mc;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

/** NeoForge 1.21.1 runtime pass that removes replaced plain recipes and generates tag-bound form conversions. */
final class FormConversionRecipeReplacement {
    private FormConversionRecipeReplacement() {}

    static void apply(List<RecipeHolder<?>> recipes, RegistryAccess access) {
        synchronized (FormConversionCraftingRecipeInjector.class) {
            var previousGenerated = FormConversionCraftingRecipeInjector.snapshotRegistered();
            boolean hasWireMerge = false;
            boolean hasWireSplit = false;
            for (var holder : recipes) {
                if (WireSizeRules.isActiveBareWireMerge(holder.id(), holder.value())) hasWireMerge = true;
                if (WireSizeRules.isActiveBareWireSplit(holder.id(), holder.value())) hasWireSplit = true;
            }
            boolean bareWireMergeActive = hasWireMerge;
            boolean bareWireSplitActive = hasWireSplit;
            int before = recipes.size();
            recipes.removeIf(holder -> holder.value() instanceof CraftingRecipe crafting
                    && !ConfiguredRecipeRules.keepVanillaStorageBlockRecipe(holder.id())
                    && FormConversionCraftingRecipeInjector.disallowsPlainRecipe(
                            holder.id(), crafting, access, bareWireMergeActive, bareWireSplitActive));
            int removed = before - recipes.size();
            int beforeRebind = recipes.size();
            recipes.removeIf(holder -> previousGenerated.contains(holder.id().toString())
                    || (holder.id().getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE)
                            && holder.id().getPath().startsWith("form_conversion/")
                            && holder.value() instanceof ToolShapelessRecipe));
            int rebound = beforeRebind - recipes.size();
            var sink = GeneratedCraftingSink.batch(recipes);
            FormConversionCraftingRecipeInjector.add(sink, ItemMaterialForms.aliases());
            Mc.logger()
                    .info(
                            "[gregtech] Replaced {} plain source-equivalent crafting rows; generated {} tag-bound conversions ({} prior rows)",
                            removed,
                            sink.writtenCount(),
                            rebound);
        }
    }
}
