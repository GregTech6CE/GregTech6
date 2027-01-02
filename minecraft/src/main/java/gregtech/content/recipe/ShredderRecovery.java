package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.ItemMaterialRuntimeFacts;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.engine.recipe.Recipe;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import net.minecraft.world.item.ItemStack;

/** Bind a single item's complete dust plan; only durability can require a new plan at lookup. */
final class ShredderRecovery {
    private ShredderRecovery() {}

    static Recipe bind(ItemStack input, MaterialRecoveryRules.ShredderPlan plan, RecoveryInputProof proof) {
        return bind(input, plan, proof, GTItems::getStack);
    }

    static Recipe bind(
            ItemStack input,
            MaterialRecoveryRules.ShredderPlan plan,
            RecoveryInputProof proof,
            BiFunction<MaterialPrefix, GTMaterial, ItemStack> dustStacks) {
        var row = bindOutputs(input, plan, dustStacks);
        return row == null ? null : row.withSameItemInputPredicate(0, proof);
    }

    static Recipe scalable(
            ItemStack input, MaterialRecoveryRules.ShredderPlan plan, RecoveryInputProof proof, boolean staticPrefix) {
        if (!input.isDamageableItem() && ItemMaterialRuntimeFacts.compositionDurability(input) == null)
            return bind(input, plan, proof);
        var template = bindOutputs(input, plan);
        if (template == null) return null;
        // The map checks the template before asking for the executable row. Never return the
        // admission predicate as a consumption guard, even for a tool at full durability.
        return template.withSameItemInputPredicate(0, ItemMaterialRegistry::canRecover)
                .withRuntimeResolver(inputs -> {
                    for (var offered : inputs) {
                        if (!template.matchesItemInput(0, offered)) continue;
                        Recipe row = ItemMaterialRuntimeFacts.compositionDurability(offered) == null
                                ? bind(input, plan, proof)
                                : damaged(offered, staticPrefix);
                        if (row == null) return null;
                        row.recoveryOwnership = template.recoveryOwnership;
                        row.explicitCatalystsOnly = template.explicitCatalystsOnly;
                        row.exactItemInputs = template.exactItemInputs;
                        row.needsEmptyOutput = template.needsEmptyOutput;
                        return row.withSource(template.source).withPriority(template.priority);
                    }
                    return null;
                });
    }

    private static Recipe bindOutputs(ItemStack input, MaterialRecoveryRules.ShredderPlan plan) {
        return bindOutputs(input, plan, GTItems::getStack);
    }

    private static Recipe bindOutputs(
            ItemStack input,
            MaterialRecoveryRules.ShredderPlan plan,
            BiFunction<MaterialPrefix, GTMaterial, ItemStack> dustStacks) {
        if (!plan.accepted()) return null;
        var outputs = new ArrayList<ItemStack>();
        for (var output : plan.outputs()) {
            for (var pile : output.dust().piles()) {
                var base = dustStacks.apply(pile.prefix(), output.material());
                var dust = base == null || base.isEmpty() ? ItemStack.EMPTY : base.copyWithCount(pile.count());
                if (dust.isEmpty() || dust.is(input.getItem())) return null;
                outputs.add(dust);
            }
        }
        if (outputs.isEmpty()) return null;
        return new Recipe(
                        new ItemStack[] {input.copyWithCount(1)},
                        outputs.toArray(ItemStack[]::new),
                        null,
                        null,
                        null,
                        plan.duration(),
                        16,
                        0)
                .withMaterialRecovery();
    }

    private static Recipe damaged(ItemStack input, boolean staticPrefix) {
        ItemComposition remaining =
                ItemMaterialRegistry.recoverableComposition(input).orElse(null);
        if (remaining == null) return null;
        var plan = MaterialRecoveryRules.planShredderDamaged(
                remaining, MachineRecipeMaps.Shredder.itemOutputSlots, staticPrefix);
        var row = bindOutputs(input, plan);
        if (row == null) return null;
        var proof = new RecoveryInputProof(input.getItem(), remaining.components());
        return row.withSameItemInputPredicate(0, proof::matchesRemaining);
    }

    /** Fallback for a damaged item without a registered row. */
    static Recipe findDamaged(List<ItemStack> inputs) {
        for (ItemStack input : inputs) {
            if (input.isEmpty() || ItemMaterialRuntimeFacts.compositionDurability(input) == null) continue;
            var prefix = ItemMaterialForms.processingPrefix(input.getItem());
            if (prefix != null && !RecoveryFormCatalog.shredder(PrefixRegistry.sourceName(prefix.getName()))) continue;
            var row = damaged(input, false);
            if (row != null)
                return RecoveryRecipePublisher.generic(row, "shredder-damaged").withSource("recovery:damaged-shredder");
        }
        return null;
    }
}
