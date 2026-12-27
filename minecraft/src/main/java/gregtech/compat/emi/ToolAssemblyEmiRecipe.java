package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.recipe.RecipeLookupCompat.CraftingEntry;
import gregtech.compat.common.MaterialAtlas;
import gregtech.content.recipe.GTToolAssemblyRecipe;
import gregtech.content.recipe.GTToolHeadRecipe;
import gregtech.content.recipe.GTToolPatternRecipe;
import gregtech.content.recipe.ToolAssemblyCatalog;
import gregtech.content.recipe.ToolAssemblyCatalog.ToolAssemblyInfo;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/** Only head + handle assemblies have their own tab. Shaped rows use EMI's crafting grid. */
public final class ToolAssemblyEmiRecipe extends EmiBridge.BackingCraftingRecipe {
    private final EmiRecipeCategory assemblyCategory;
    private final @Nullable CraftingEntry source;
    private final boolean fixedOutput;

    public ToolAssemblyEmiRecipe(EmiRecipeCategory category, ToolAssemblyInfo info) {
        this(category, info, new EmiItemCandidates(), null);
    }

    private ToolAssemblyEmiRecipe(
            EmiRecipeCategory category,
            ToolAssemblyInfo info,
            EmiItemCandidates candidates,
            @Nullable CraftingEntry source) {
        super(
                ingredients(info, candidates),
                EmiStack.of(info.output()),
                MaterialAtlas.toolId(info),
                info.headAssembly(),
                null);
        this.assemblyCategory = category;
        this.source = source;
        // The displayed handle is representative when several handle materials are accepted.
        this.fixedOutput = !info.headAssembly() && info.inputs().stream().allMatch(options -> options.size() == 1);
        var pattern = info.pattern();
        if (source != null && pattern != null && !pattern.tools().isEmpty())
            EmiCraftingRemainders.apply(source.recipe(), input, slot -> {
                int x = slot % 3;
                int y = slot / 3;
                return x < pattern.width()
                        && y < pattern.height()
                        && pattern.tools().containsKey(pattern.at(x, y));
            });
    }

    private static List<EmiIngredient> ingredients(ToolAssemblyInfo info, EmiItemCandidates candidates) {
        var slots = new ArrayList<EmiIngredient>();
        for (var options : info.inputs()) {
            // Tool remainders belong to this grid, never to a shared candidate stack.
            slots.add(
                    options.size() == 1
                            ? EmiStack.of(options.get(0))
                            : new MachineEmiIngredient(candidates.of(options), 1));
        }
        if (info.headAssembly()) return slots;
        var grid = new ArrayList<EmiIngredient>(Collections.nCopies(9, EmiStack.EMPTY));
        var cells = info.grid();
        int slot = 0;
        for (int i = 0; i < cells.size(); i++) if (!cells.get(i).isEmpty()) grid.set(i, slots.get(slot++));
        return grid;
    }

    // The same tool can have both early shaped patterns and a shapeless assembly.
    private record PatternKey(GTToolType type, boolean head, int index) {
        static final int ASSEMBLY = -1;
    }

    public static void register(EmiRegistry registry) {
        var candidates = new EmiItemCandidates();
        try {
            register(registry, candidates, ToolAssemblyCatalog.build());
        } finally {
            candidates.finish();
        }
    }

    static void register(EmiRegistry registry, EmiItemCandidates candidates, List<ToolAssemblyInfo> rows) {
        if (rows.isEmpty()) return;
        var category =
                new EmiRecipeCategory(
                        ResourceLocation.fromNamespaceAndPath("gt6ce", "tool_assembly"),
                        EmiStack.of(gregtech.compat.common.RecipeViewerIcons.toolAssembly())) {
                    @Override
                    public Component getName() {
                        return Component.translatable("gt6ce.jei.category.tool_assembly");
                    }
                };
        registry.addCategory(category);
        registry.addWorkstation(category, EmiStack.of(Items.CRAFTING_TABLE));
        var sources = new HashMap<PatternKey, CraftingEntry>();
        for (var entry : RecipeLookupCompat.craftingEntries(registry.getRecipeManager())) {
            if (entry.recipe() instanceof GTToolPatternRecipe tool) {
                sources.put(
                        new PatternKey(tool.toolType(), tool instanceof GTToolHeadRecipe, tool.patternIndex()), entry);
            } else if (entry.recipe() instanceof GTToolAssemblyRecipe assembly) {
                sources.put(new PatternKey(assembly.toolType(), false, PatternKey.ASSEMBLY), entry);
            }
        }

        var replaced = new HashSet<ResourceLocation>();
        var missingSources = new HashSet<PatternKey>();
        for (var row : rows) {
            var key = new PatternKey(
                    row.type(), row.producesHead(), row.headAssembly() ? PatternKey.ASSEMBLY : row.patternIndex());
            var source = sources.get(key);
            if (source == null) {
                if (missingSources.add(key)) {
                    Mc.logger().warn("[gregtech] EMI tool assembly skipped rows for missing backing recipe: {}", key);
                }
                continue;
            }
            registry.addRecipe(new ToolAssemblyEmiRecipe(category, row, candidates, source));
            replaced.add(source.id());
        }
        // EMI also imports one sample per native recipe. Keep unrelated crafting and machine rows.
        registry.removeRecipes(recipe -> recipe instanceof EmiCraftingRecipe && replaced.contains(recipe.getId()));
    }

    @Override
    protected @Nullable CraftingEntry resolveBacking() {
        return source;
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return shapeless ? assemblyCategory : super.getCategory();
    }

    @Override
    public boolean supportsRecipeTree() {
        return fixedOutput;
    }

    @Override
    public int getDisplayWidth() {
        return shapeless ? 150 : super.getDisplayWidth();
    }

    @Override
    public int getDisplayHeight() {
        return shapeless ? 82 : super.getDisplayHeight();
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        if (!shapeless) {
            super.addWidgets(widgets);
            return;
        }
        for (int i = 0; i < input.size(); i++) widgets.addSlot(input.get(i), i * 18, 18);
        widgets.addSlot(output, 90, 18).recipeContext(this);
        widgets.addText(Component.translatable("gt6ce.jei.info.tool_head_and_handle"), 1, 58, 0xff404040, false);
        widgets.addText(Component.translatable("gt6ce.jei.info.tool_any_material"), 1, 68, 0xff707070, false);
    }
}
