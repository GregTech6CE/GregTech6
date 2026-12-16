package gregtech.engine.recipe.data;

import gregtech.api.addon.recipe.FluidComponent;
import gregtech.api.addon.recipe.ItemComponent;
import gregtech.api.addon.recipe.ItemResult;
import gregtech.api.addon.recipe.MachineRecipeRemovalDocument;
import gregtech.engine.recipe.IngredientAllocation;
import java.util.List;
import java.util.function.BiPredicate;

/** Static-row matching for {@link MachineRecipeRemovalDocument}. Dynamic providers are not visible here. */
public final class MachineRecipeMatch {
    private MachineRecipeMatch() {}

    /** All candidate ids occupy one slot. Public tags retain their identity, even when empty. */
    public record Input(List<String> ids, String tag, long amount) {
        private boolean matches(
                String id,
                String requestedTag,
                BiPredicate<String, String> inTag,
                BiPredicate<String, String> tagsOverlap) {
            if (tag != null) return requestedTag == null ? inTag.test(id, tag) : tagsOverlap.test(requestedTag, tag);
            if (requestedTag == null) return ids.contains(id);
            for (String member : ids) if (inTag.test(member, requestedTag)) return true;
            return false;
        }
    }

    /** A recipe reduced to ids, counts and chances. Empty stacks are already omitted. */
    public interface RecipeView {
        int inputItems();

        Input inputItem(int index);

        int inputFluids();

        Input inputFluid(int index);

        int outputItems();

        String outputItem(int index);

        int outputItemCount(int index);

        int outputItemChance(int index);

        int outputFluids();

        String outputFluid(int index);

        long outputFluidAmount(int index);
    }

    public interface TagQuery {
        boolean itemInTag(String itemId, String tagId);

        default boolean fluidInTag(String fluidId, String tagId) {
            return false;
        }

        default boolean itemTagsOverlap(String a, String b) {
            return a.equals(b);
        }

        default boolean fluidTagsOverlap(String a, String b) {
            return a.equals(b);
        }

        /** The item a material form resolves to, or null when the form is unknown. */
        default String materialItem(String material, String form) {
            return null;
        }
    }

    public static boolean matches(MachineRecipeRemovalDocument spec, RecipeView recipe, TagQuery tags) {
        if (spec.clear()) return true;
        return assign(spec.itemInputs(), recipe.inputItems(), (need, i) -> itemMatches(need, recipe.inputItem(i), tags))
                && assign(
                        spec.fluidInputs(),
                        recipe.inputFluids(),
                        (need, i) -> fluidInputMatches(need, recipe.inputFluid(i), tags))
                && assign(spec.itemOutputs(), recipe.outputItems(), (need, i) -> outputMatches(need, recipe, i, tags))
                && assign(
                        spec.fluidOutputs(),
                        recipe.outputFluids(),
                        (need, i) -> fluidOutputMatches(need, recipe, i, tags));
    }

    private static <T> boolean assign(List<T> needs, int size, BiPredicate<T, Integer> accepts) {
        return IngredientAllocation.canAssignDistinct(
                needs.size(), size, (need, slot) -> accepts.test(needs.get(need), slot));
    }

    private static boolean itemMatches(ItemComponent need, Input input, TagQuery tags) {
        if (need.count() != 0 && need.count() != input.amount()) return false;
        String resolvedItem = need.item();
        if (need.material() != null) {
            resolvedItem = tags.materialItem(need.material(), need.form());
            if (resolvedItem == null) return false;
        }
        return input.matches(resolvedItem, need.tag(), tags::itemInTag, tags::itemTagsOverlap);
    }

    private static boolean fluidInputMatches(FluidComponent need, Input input, TagQuery tags) {
        if (need.amount() != 0 && need.amount() != input.amount()) return false;
        return input.matches(need.fluid(), need.tag(), tags::fluidInTag, tags::fluidTagsOverlap);
    }

    private static boolean outputMatches(ItemResult need, RecipeView recipe, int index, TagQuery tags) {
        if (need.count() != 0 && need.count() != recipe.outputItemCount(index)) return false;
        if (need.chance() != 0 && need.chance() != recipe.outputItemChance(index)) return false;
        String actual = recipe.outputItem(index);
        if (need.material() != null) {
            var resolved = tags.materialItem(need.material(), need.form());
            return resolved != null && resolved.equals(actual);
        }
        if (need.tag() != null) return tags.itemInTag(actual, need.tag());
        return need.item().equals(actual);
    }

    private static boolean fluidOutputMatches(FluidComponent need, RecipeView recipe, int index, TagQuery tags) {
        if (need.amount() != 0 && need.amount() != recipe.outputFluidAmount(index)) return false;
        String actual = recipe.outputFluid(index);
        return need.tag() != null
                ? tags.fluidInTag(actual, need.tag())
                : need.fluid().equals(actual);
    }
}
