package gregtech.mixin;

import gregtech.engine.material.MaterialIngredientCandidates;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Arbitrate form tags after expansion, retaining the original lazy ingredient and reload semantics. */
@Mixin(Ingredient.class)
public abstract class MaterialIngredientCandidatesMixin {
    @Unique
    private ItemStack[] gt6ce$lastCandidates;

    @Unique
    private long gt6ce$formRevision = -1;

    @Unique
    private ItemStack[] gt6ce$resolvedCandidates;

    @Inject(method = "getItems", at = @At("RETURN"), cancellable = true, require = 1)
    private void gt6ce$materialCandidates(CallbackInfoReturnable<ItemStack[]> result) {
        ItemStack[] candidates = result.getReturnValue();
        long revision = gregtech.engine.material.ItemMaterialForms.revision();
        if (candidates != gt6ce$lastCandidates || revision != gt6ce$formRevision) {
            gt6ce$formRevision = revision;
            gt6ce$lastCandidates = candidates;
            gt6ce$resolvedCandidates = MaterialIngredientCandidates.resolve((Ingredient) (Object) this, candidates);
        }
        if (candidates != gt6ce$resolvedCandidates) result.setReturnValue(gt6ce$resolvedCandidates);
    }
}
