package gregtech.mixin;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.compat.emi.EmiDynamicLookupBridge;
import gregtech.compat.emi.EmiFocusHook;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Controlled single fail-safe display hook for EMI focus-based recipe lookups.
 *
 * <p>Loaded conditionally by {@code GTOptimizationMixinPlugin} only when EMI is present. Observes
 * {@code EmiApi#pruneSources} and {@code EmiApi#pruneUses} on UI lookups without touching EMI's
 * background recipe index or recipe-tree paths.</p>
 */
@Pseudo
@Mixin(targets = "dev.emi.emi.api.EmiApi", remap = false)
public abstract class EmiFocusHookMixin {
    @Inject(method = "pruneSources", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
    private static void gregtech$onPruneSources(
            List<EmiRecipe> list, EmiStack context, CallbackInfoReturnable<List<EmiRecipe>> cir) {
        if (!EmiFocusHook.isEnabled()) return;
        List<EmiRecipe> current = cir.getReturnValue();
        List<EmiRecipe> updated = EmiDynamicLookupBridge.onLookupOutputs(context, current);
        if (updated != current) {
            cir.setReturnValue(updated);
        }
    }

    @Inject(method = "pruneUses", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
    private static void gregtech$onPruneUses(
            List<EmiRecipe> list, EmiIngredient context, CallbackInfoReturnable<List<EmiRecipe>> cir) {
        if (!EmiFocusHook.isEnabled()) return;
        List<EmiRecipe> current = cir.getReturnValue();
        List<EmiRecipe> updated = EmiDynamicLookupBridge.onLookupInputs(context, current);
        if (updated != current) {
            cir.setReturnValue(updated);
        }
    }
}
