package gregtech.mixin;

import gregtech.content.recipe.HandRecipeBookMigration;
import java.util.function.Consumer;
import net.minecraft.nbt.ListTag;
import net.minecraft.stats.ServerRecipeBook;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Both loaders fire player loading events after vanilla has discarded unknown recipe IDs. */
@Mixin(ServerRecipeBook.class)
public abstract class HandRecipeBookMixin {
    // Vanilla uses this reader for both known recipes and pending highlights.
    @ModifyVariable(method = "loadRecipes", at = @At("HEAD"), argsOnly = true, require = 1)
    private ListTag gt6ce$handRecipeIds(ListTag saved, ListTag original, Consumer<?> consumer, RecipeManager manager) {
        return HandRecipeBookMigration.migrate(saved, manager);
    }
}
