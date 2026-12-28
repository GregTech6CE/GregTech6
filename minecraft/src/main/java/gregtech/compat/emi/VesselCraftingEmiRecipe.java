package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.recipe.RecipeLookupCompat.CraftingEntry;
import gregtech.content.recipe.CreosoteAxleRecipe;
import gregtech.content.recipe.FiniteBottleFillingRecipe;
import gregtech.content.recipe.QuarterFluidCraftingIngredient;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.jetbrains.annotations.Nullable;

final class VesselCraftingEmiRecipe extends EmiBridge.BackingCraftingRecipe {
    private final CraftingEntry backing;
    private final boolean focusedCopy;

    private VesselCraftingEmiRecipe(
            List<EmiIngredient> inputs,
            EmiStack output,
            ResourceLocation id,
            boolean shapeless,
            CraftingEntry backing,
            boolean focusedCopy) {
        super(inputs, output, id, shapeless, null);
        this.backing = backing;
        this.focusedCopy = focusedCopy;
    }

    boolean isFocusedCopy() {
        return focusedCopy;
    }

    boolean isShapeless() {
        return shapeless;
    }

    @Override
    public boolean supportsRecipeTree() {
        return !focusedCopy && super.supportsRecipeTree();
    }

    @Override
    protected @Nullable CraftingEntry resolveBacking() {
        return backing;
    }

    /**
     * Returns a non-BoM focused copy pinning every matching {@link VesselEmiIngredient} slot to
     * {@code focused} (preserving its per-stack crafting remainder and real backing recipe), or
     * {@code null} if no vessel slot in this recipe accepts {@code focused}.
     */
    @Nullable
    VesselCraftingEmiRecipe withFocusedVessel(ItemStack focused) {
        if (focused == null || focused.isEmpty()) return null;
        List<EmiIngredient> narrowed = null;
        for (int i = 0; i < input.size(); i++) {
            EmiIngredient slot = input.get(i);
            if (!(slot instanceof VesselEmiIngredient vessel)) continue;
            EmiStack match = matchVesselCandidate(vessel.getEmiStacks(), focused);
            if (match == null) continue;
            if (narrowed == null) narrowed = new ArrayList<>(input);
            EmiStack pinned = match.copy();
            pinned.setAmount(vessel.getAmount());
            pinned.setChance(vessel.getChance());
            narrowed.set(i, pinned);
        }
        if (narrowed == null) return null;
        return new VesselCraftingEmiRecipe(List.copyOf(narrowed), output, id, shapeless, backing, true);
    }

    static @Nullable EmiStack matchVesselCandidate(List<EmiStack> candidates, ItemStack focused) {
        for (EmiStack candidate : candidates) {
            if (candidate == null || candidate.isEmpty()) continue;
            if (EmiDynamicSupport.matchesVesselStack(candidate.getItemStack(), focused)) {
                return candidate;
            }
        }
        return null;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        widgets.addTexture(EmiTexture.EMPTY_ARROW, 60, 18);
        if (shapeless) {
            widgets.addTexture(EmiTexture.SHAPELESS, 97, 0);
        }
        int sOff = 0;
        if (!shapeless) {
            if (canFit(1, 3)) sOff -= 1;
            if (canFit(3, 1)) sOff -= 3;
        }
        for (int i = 0; i < 9; i++) {
            int s = i + sOff;
            if (s >= 0 && s < input.size()) {
                widgets.add(CyclingIngredientSlotWidget.of(input.get(s), i % 3 * 18, i / 3 * 18));
            } else {
                widgets.addSlot(EmiStack.EMPTY, i % 3 * 18, i / 3 * 18);
            }
        }
        // Focused copies are dynamically created outside EmiRecipeManager and must not attach
        // recipeContext(this) so EMI's "View Recipe Tree" keybind cannot push them into BoM.
        var outputSlot = widgets.addSlot(output, 92, 14).large(true);
        if (!focusedCopy) {
            outputSlot.recipeContext(this);
        }
    }

    private static boolean vessel(Ingredient ingredient) {
        var custom = CraftingRecipeCompat.customIngredientOf(ingredient);
        return custom instanceof FiniteBottleFillingRecipe.ContainerIngredient
                || custom instanceof QuarterFluidCraftingIngredient
                || custom instanceof CreosoteAxleRecipe.ContainerIngredient;
    }

    static void register(EmiRegistry registry) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var replaced = new HashSet<ResourceLocation>();
        for (var entry : RecipeLookupCompat.craftingEntries(registry.getRecipeManager())) {
            var crafting = entry.recipe();
            var id = entry.id();
            if (crafting.isSpecial() || crafting.getIngredients().stream().noneMatch(VesselCraftingEmiRecipe::vessel))
                continue;
            var output = crafting.getResultItem(level.registryAccess());
            if (output.isEmpty() || !crafting.canCraftInDimensions(3, 3)) continue;
            var inputs = new ArrayList<EmiIngredient>();
            int width = crafting instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
            for (var ingredient : crafting.getIngredients()) {
                var input = EmiIngredient.of(ingredient);
                if (vessel(ingredient) && input.getEmiStacks().size() > 1)
                    input = new VesselEmiIngredient(input.getEmiStacks(), input.getAmount());
                inputs.add(input);
                if (inputs.size() % 3 == width) while (inputs.size() % 3 != 0) inputs.add(EmiStack.EMPTY);
            }
            EmiCraftingRemainders.apply(crafting, inputs, slot -> true);
            registry.addRecipe(new VesselCraftingEmiRecipe(
                    inputs, EmiStack.of(output), id, !(crafting instanceof ShapedRecipe), entry, false));
            replaced.add(id);
        }
        registry.removeRecipes(recipe -> recipe instanceof EmiCraftingRecipe
                && !(recipe instanceof VesselCraftingEmiRecipe)
                && replaced.contains(recipe.getId()));
    }
}
