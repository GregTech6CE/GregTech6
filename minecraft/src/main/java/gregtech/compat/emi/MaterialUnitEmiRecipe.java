package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiIngredientRecipe;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import gregtech.compat.common.MaterialUnitSources;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** An ingredient page belongs to the current EMI registration and the exact source set of a row. */
final class MaterialUnitEmiRecipe extends EmiIngredientRecipe {
    private final EmiRecipeCategory category;
    private final ResourceLocation id;
    private final EmiStack unit;
    private final List<EmiStack> members;
    private final List<EmiStack> molds;

    private MaterialUnitEmiRecipe(
            EmiRecipeCategory category,
            ResourceLocation id,
            EmiStack unit,
            List<EmiStack> members,
            List<EmiStack> molds) {
        this.category = category;
        this.id = id;
        this.unit = unit;
        this.members = members;
        this.molds = molds;
    }

    static Map<List<ItemStack>, MaterialUnitEmiRecipe> register(EmiRegistry registry, EmiItemCandidates candidates) {
        var pages = new IdentityHashMap<List<ItemStack>, MaterialUnitEmiRecipe>();
        var ids = new HashMap<String, Integer>();
        var categories = new HashMap<String, EmiRecipeCategory>();
        for (var entry : MaterialUnitSources.entries()) {
            var unit = EmiStack.of(entry.unit());
            String family = entry.family();
            var category = categories.computeIfAbsent(family, key -> {
                var value =
                        new EmiRecipeCategory(
                                ResourceLocation.fromNamespaceAndPath("gt6ce", "material_inputs/" + key), unit) {
                            @Override
                            public Component getName() {
                                return Component.translatable("gt6ce.recipe.material_inputs." + key);
                            }
                        };
                registry.addCategory(value);
                return value;
            });
            var key = BuiltInRegistries.ITEM.getKey(entry.unit().getItem());
            String path = "/material_inputs/" + family + "/" + key.getNamespace() + "/" + key.getPath();
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", path + "/" + ids.merge(path, 1, Integer::sum));
            var page = new MaterialUnitEmiRecipe(
                    category, id, unit, candidates.of(entry.members()), candidates.of(entry.molds()));
            registry.addRecipe(page);
            pages.put(entry.members(), page);
        }
        return pages;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        super.addWidgets(widgets);
        if (!molds.isEmpty()) {
            widgets.add(new CyclingIngredientSlotWidget(new MachineEmiIngredient(molds, 1), 83, 0));
        }
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return category;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    protected EmiIngredient getIngredient() {
        return unit;
    }

    @Override
    protected List<EmiStack> getStacks() {
        return members;
    }

    @Override
    protected EmiRecipe getRecipeContext(EmiStack stack, int index) {
        return null;
    }

    @Override
    public List<EmiIngredient> getInputs() {
        return List.of(unit);
    }

    @Override
    public List<EmiStack> getOutputs() {
        return List.of(unit);
    }
}
