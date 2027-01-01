package gregtech.engine.recipe;

import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.registry.GTConstructionVariants;
import gregtech.engine.material.MaterialEquivalence;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;

/** Conservative whole-domain collision checks: a single overlapping member never rejects a group. */
final class RecipeTagInputs {
    private RecipeTagInputs() {}

    static boolean covers(Recipe existing, Recipe candidate) {
        if (existing.fakeRecipe
                || existing.hasItemInputGuards()
                || existing.hasSameItemInputPredicates()
                || candidate.hasItemInputGuards()
                || candidate.hasSameItemInputPredicates()
                || existing.itemInputs.length != candidate.itemInputs.length
                || existing.fluidInputs.length != candidate.fluidInputs.length) return false;
        return IngredientAllocation.canAssignDistinct(
                        existing.itemInputs.length,
                        candidate.itemInputs.length,
                        (a, b) -> itemCovers(existing, a, candidate, b))
                && IngredientAllocation.canAssignDistinct(
                        existing.fluidInputs.length,
                        candidate.fluidInputs.length,
                        (a, b) -> fluidCovers(existing, a, candidate, b));
    }

    private static <T> boolean coversGroup(InputChoices<T> existing, InputChoices<T> candidate, Registry<T> registry) {
        // A local union must survive both unbound tags and later changes to their members.
        if (existing.tags().containsAll(candidate.tags()) && existing.values().containsAll(candidate.values()))
            return true;
        // Legacy public tags also compare their bound members at registration.
        if (existing.singleTag() == null || candidate.singleTag() == null) return false;
        boolean found = false;
        for (var holder : registry.getTagOrEmpty(candidate.singleTag())) {
            if (!existing.accepts(holder)) return false;
            found = true;
        }
        return found;
    }

    private static boolean itemCovers(Recipe a, int ai, Recipe b, int bi) {
        var required = a.itemInputs[ai];
        var offered = b.itemInputs[bi];
        if (required == null || required.isEmpty() || offered == null || offered.isEmpty())
            return (required == null || required.isEmpty()) && (offered == null || offered.isEmpty());
        if (required.getCount() > offered.getCount() || a.isCatalystInput(ai) != b.isCatalystInput(bi)) return false;
        var existing = a.itemChoices(ai);
        var candidate = b.itemChoices(bi);
        if (candidate == null) {
            if (existing == null) return StackCompat.sameItem(required, offered);
            if (!a.matchesItemInput(ai, offered)) return false;
            // A tag in a local union can lose this member on reload.
            if (a.hasItemAlternatives(ai) && !existing.values().contains(offered.getItem())) return false;
            if (b.exactItemInputs) return true;
            // Palette normalization accepts the legacy and fixed-colour identities in both directions.
            if (offered.getItem() instanceof BlockItem block && GTConstructionVariants.family(block.getBlock()) != null)
                return false;
            if (StackData.hasAnyData(offered)) return true;
            // A concrete wildcard can combine differently marked stacks and accept equivalent forms.
            // The grouped slot needs one stack identity for its entire demand.
            return required.getCount() == 1 && MaterialEquivalence.substitutionForm(offered) == null;
        }
        if (!a.hasItemAlternatives(ai)
                && RecipeInputs.requiresEmptyContainer(required)
                && (b.hasItemAlternatives(bi) || !RecipeInputs.requiresEmptyContainer(offered))) return false;
        if (existing != null) return coversGroup(existing, candidate, BuiltInRegistries.ITEM);
        // A grouped input accepts data variants even when the recipe's concrete inputs are exact.
        if (a.exactItemInputs || StackData.hasAnyData(required)) return false;
        if (candidate.singleTag() == null)
            return candidate.tags().isEmpty()
                    && candidate.values().size() == 1
                    && candidate.values().contains(required.getItem());
        var members = b.itemInputMembers(bi);
        return !members.isEmpty() && members.stream().allMatch(stack -> StackCompat.sameItem(required, stack));
    }

    private static boolean fluidCovers(Recipe a, int ai, Recipe b, int bi) {
        var required = a.fluidInputs[ai];
        var offered = b.fluidInputs[bi];
        if (required == null || required.isEmpty() || offered == null || offered.isEmpty())
            return (required == null || required.isEmpty()) && (offered == null || offered.isEmpty());
        if (required.amount() > offered.amount()
                || a.isPresenceFluidInput(ai) != b.isPresenceFluidInput(bi)
                || a.isCatalystFluidInput(ai) != b.isCatalystFluidInput(bi)) return false;
        var candidate = b.fluidChoices(bi);
        if (candidate == null) return a.matchesFluidInput(ai, offered);
        // A concrete fluid checks stack data. A group accepts every variant of its fluid identities.
        var existing = a.fluidChoices(ai);
        return existing != null && coversGroup(existing, candidate, BuiltInRegistries.FLUID);
    }
}
