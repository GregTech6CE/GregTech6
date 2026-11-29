package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.*;
import dev.emi.emi.api.stack.*;
import dev.emi.emi.api.widget.WidgetHolder;
import gregtech.compat.common.RecipeViewerIcons;
import gregtech.compat.common.WorldgenInfoData;
import gregtech.content.worldgen.OreGenerationSummary;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

/** Native, non-craftable geology pages sourced from the active world generation catalogs. */
public final class WorldgenEmiRecipe implements EmiRecipe {
    private final EmiRecipeCategory category;
    private final ResourceLocation id;
    private final List<EmiStack> outputs;
    private final List<EmiStack> displayedOutputs;
    private List<List<Component>> outputTooltips = List.of();
    private boolean headerLayout;
    private final List<EmiIngredient> catalysts;
    private final List<Component> captions;

    private WorldgenEmiRecipe(
            EmiRecipeCategory category,
            int index,
            List<ItemStack> outputs,
            List<ItemStack> catalysts,
            List<Component> captions) {
        this.category = category;
        id = ResourceLocation.fromNamespaceAndPath(
                "gt6ce", "/worldgen/" + category.getId().getPath() + "/" + index);
        this.displayedOutputs =
                outputs.stream().filter(s -> !s.isEmpty()).map(EmiStack::of).toList();
        this.outputs = new ArrayList<>(displayedOutputs);
        this.catalysts = catalysts.stream()
                .filter(s -> !s.isEmpty())
                .map(s -> (EmiIngredient) EmiStack.of(s))
                .toList();
        this.captions = List.copyOf(captions);
    }

    private WorldgenEmiRecipe withAliases(List<ItemStack> aliases) {
        for (ItemStack stack : aliases) {
            if (!stack.isEmpty()) {
                EmiStack alias = EmiStack.of(stack);
                if (!outputs.contains(alias)) outputs.add(alias);
            }
        }
        return this;
    }

    private WorldgenEmiRecipe withOutputTooltips(List<List<Component>> tooltips) {
        outputTooltips = List.copyOf(tooltips);
        return this;
    }

    private WorldgenEmiRecipe withHeaderLayout() {
        headerLayout = true;
        return this;
    }

    private static EmiRecipeCategory category(EmiRegistry registry, String path, String title, ItemStack icon) {
        var category = new EmiRecipeCategory(ResourceLocation.fromNamespaceAndPath("gt6ce", path), EmiStack.of(icon)) {
            @Override
            public Component getName() {
                return Component.translatable("gt6ce.jei.category." + title);
            }
        };
        registry.addCategory(category);
        return category;
    }

    private static Component line(String key, Object... args) {
        return Component.translatable("gt6ce.jei.info." + key, args);
    }

    public static void register(EmiRegistry registry, OreGenerationSummary summary) {
        var veins = category(registry, "ore_veins", "ore_veins", RecipeViewerIcons.item("ore_iridium"));
        int index = 0;
        for (var vein : WorldgenInfoData.buildVeins(summary)) {
            var previews = vein.previews();
            registry.addRecipe(new WorldgenEmiRecipe(
                            veins,
                            index++,
                            previews.stream()
                                    .map(WorldgenInfoData.OrePreview::stack)
                                    .toList(),
                            vein.hosts(),
                            vein.captions())
                    .withAliases(vein.aliases())
                    .withOutputTooltips(previews.stream()
                            .map(preview -> preview.tooltip(summary))
                            .toList()));
        }
        var small = category(registry, "small_ores_info", "small_ores", RecipeViewerIcons.item("ore_small_iridium"));
        index = 0;
        for (var ore : WorldgenInfoData.buildSmallOres(summary)) {
            registry.addRecipe(new WorldgenEmiRecipe(
                            small,
                            index++,
                            ore.ores().stream()
                                    .map(WorldgenInfoData.OrePreview::stack)
                                    .toList(),
                            List.of(),
                            ore.captions())
                    .withAliases(ore.aliases())
                    .withOutputTooltips(ore.ores().stream()
                            .map(preview -> preview.tooltip(summary))
                            .toList()));
        }
        var layers = category(registry, "stone_layers_info", "stone_layers", RecipeViewerIcons.item("block_ore_salt"));
        index = 0;
        for (var layer : WorldgenInfoData.buildLayers(summary)) {
            var previews = WorldgenInfoData.layerPreviews(layer);
            registry.addRecipe(new WorldgenEmiRecipe(
                            layers,
                            index++,
                            previews.stream()
                                    .map(WorldgenInfoData.OrePreview::stack)
                                    .toList(),
                            layer.hosts(),
                            List.of(
                                    line("layer_stone", layer.host()),
                                    line(layer.ores().isEmpty() ? "layer_no_ores" : "layer_ores")))
                    .withHeaderLayout()
                    .withAliases(WorldgenInfoData.layerAliases(layer))
                    .withOutputTooltips(previews.stream()
                            .map(preview -> preview.tooltip(summary))
                            .toList()));
        }
        var bedrock = category(registry, "bedrock_ores", "bedrock_ores", RecipeViewerIcons.bedrockOre());
        index = 0;
        for (var ore : WorldgenInfoData.buildBedrockOres(summary)) {
            registry.addRecipe(new WorldgenEmiRecipe(
                            bedrock,
                            index++,
                            List.of(WorldgenInfoData.bedrockOreStack(ore.material())),
                            List.of(ore.flower()),
                            WorldgenInfoData.bedrockCaptions(ore))
                    .withAliases(WorldgenInfoData.bedrockAliases(ore))
                    .withOutputTooltips(List.of(WorldgenInfoData.oreSourceCaptions(ore.material(), summary))));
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
    public List<EmiIngredient> getInputs() {
        return List.of();
    }

    @Override
    public List<EmiIngredient> getCatalysts() {
        return catalysts;
    }

    @Override
    public List<EmiStack> getOutputs() {
        return outputs;
    }

    @Override
    public boolean supportsRecipeTree() {
        return false;
    }

    @Override
    public boolean hideCraftable() {
        return true;
    }

    @Override
    public int getDisplayWidth() {
        return 176;
    }

    @Override
    public int getDisplayHeight() {
        if (headerLayout) {
            int rows = (displayedOutputs.size() + 7) / 8;
            return rows == 0 ? 22 : 24 + rows * 19;
        }
        return 40 + ((displayedOutputs.size() + catalysts.size() + 7) / 8) * 18 + captions.size() * 10;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        var font = Minecraft.getInstance().font;
        if (headerLayout) {
            for (int i = 0; i < catalysts.size(); i++) {
                var slot = widgets.addSlot(catalysts.get(i), 1 + i * 19, 1);
                for (var caption : captions) slot.appendTooltip(caption);
            }
            int textX = 3 + catalysts.size() * 19;
            int maxWidth = Math.max(40, getDisplayWidth() - textX - 2);
            int y = 2;
            for (int i = 0; i < captions.size(); i++) {
                widgets.addText(
                        Component.literal(
                                font.plainSubstrByWidth(captions.get(i).getString(), maxWidth)),
                        textX,
                        y,
                        i == 0 ? 0xff404040 : 0xff707070,
                        false);
                y += 9;
            }
            for (int i = 0; i < displayedOutputs.size(); i++) {
                var slot = widgets.addSlot(displayedOutputs.get(i), 1 + i % 8 * 19, 22 + i / 8 * 19)
                        .recipeContext(this);
                if (!captions.isEmpty()) slot.appendTooltip(captions.get(0));
                if (i < outputTooltips.size()) {
                    for (Component caption : outputTooltips.get(i)) slot.appendTooltip(caption);
                }
            }
            return;
        }
        var stacks = new ArrayList<EmiIngredient>(catalysts);
        stacks.addAll(displayedOutputs);
        for (int i = 0; i < stacks.size(); i++) {
            var slot = widgets.addSlot(stacks.get(i), 1 + i % 8 * 19, 1 + i / 8 * 19);
            if (i >= catalysts.size()) slot.recipeContext(this);
            for (var caption : captions) slot.appendTooltip(caption);
            int output = i - catalysts.size();
            if (output >= 0 && output < outputTooltips.size()) {
                for (Component caption : outputTooltips.get(output)) slot.appendTooltip(caption);
            }
        }
        int y = 24 + ((stacks.size() + 7) / 8 - 1) * 19;
        for (var caption : captions) {
            widgets.addText(
                    Component.literal(font.plainSubstrByWidth(caption.getString(), 172)), 1, y, 0xff404040, false);
            y += 10;
        }
    }
}
