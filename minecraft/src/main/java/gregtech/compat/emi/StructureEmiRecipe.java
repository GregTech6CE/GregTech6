package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.*;
import dev.emi.emi.api.stack.*;
import dev.emi.emi.api.widget.*;
import gregtech.client.MultiblockPreviewPanel;
import gregtech.client.PreviewViewport;
import gregtech.compat.common.RecipeViewerIcons;
import gregtech.content.multiblock.ControllerStructureLayouts;
import gregtech.content.multiblock.MultiblockInfoData;
import gregtech.engine.multiblock.tracking.StructurePlan;
import gregtech.platform.Mc;
import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;

/** Actual controller geometry and parts, available without JEI installed. */
public final class StructureEmiRecipe implements EmiRecipe {
    private static final EmiRecipeCategory CATEGORY =
            new EmiRecipeCategory(
                    ResourceLocation.fromNamespaceAndPath("gt6ce", "multiblock_assembly"),
                    EmiStack.of(RecipeViewerIcons.item("distillation_tower_main"))) {
                @Override
                public Component getName() {
                    return Component.translatable("gt6ce.jei.assembly");
                }
            };
    private final MultiblockInfoData.Info info;
    private final List<EmiIngredient> inputs;
    private final List<EmiIngredient> catalysts;
    private final List<EmiStack> outputs;

    public StructureEmiRecipe(MultiblockInfoData.Info info) {
        this.info = info;
        inputs = MultiblockInfoData.parts(info).stream()
                .map(stack -> (EmiIngredient) EmiStack.of(stack))
                .toList();
        var controller = EmiStack.of(info.controller());
        catalysts = List.of(controller);
        outputs = List.of(controller);
    }

    public static void register(EmiRegistry registry, List<MultiblockInfoData.Info> recipes) {
        registry.addCategory(CATEGORY);
        // Controllers are per-recipe catalysts and outputs, not category-wide workstations.
        for (var info : recipes) registry.addRecipe(new StructureEmiRecipe(info));
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return CATEGORY;
    }

    @Override
    public ResourceLocation getId() {
        return Mc.gregtechId(
                "/structure/" + Mc.itemId(info.controller().getItem()).getPath());
    }

    @Override
    public List<EmiIngredient> getInputs() {
        return inputs;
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
        return MultiblockPreviewPanel.preferredHeight();
    }

    public MultiblockInfoData.Info info() {
        return currentInfo(currentPlan());
    }

    private Block controllerBlock() {
        return info.controller().getItem() instanceof BlockItem blockItem ? blockItem.getBlock() : null;
    }

    private List<StructurePlan.Cell> currentPlan() {
        var block = controllerBlock();
        return block == null ? null : ControllerStructureLayouts.plans().get(block);
    }

    private MultiblockInfoData.Info currentInfo(List<StructurePlan.Cell> plan) {
        var block = controllerBlock();
        if (block == null || plan == null) return info;
        var latest = MultiblockInfoData.recipe(block, plan);
        return latest != null ? latest : info;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        long initialVersion = ControllerStructureLayouts.version();
        var initialPlan = currentPlan();
        var initialInfo = currentInfo(initialPlan);
        var currentInputs = initialInfo == info
                ? inputs
                : MultiblockInfoData.parts(initialInfo).stream()
                        .map(stack -> (EmiIngredient) EmiStack.of(stack))
                        .toList();
        var panel = new MultiblockPreviewPanel[] {new MultiblockPreviewPanel(initialInfo, widgets.getHeight())};
        var renderedVersion = new long[] {initialVersion};
        @SuppressWarnings("unchecked")
        List<StructurePlan.Cell>[] renderedPlan = new List[] {initialPlan};
        widgets.addSlot(outputs.get(0), 0, 0).recipeContext(this);
        for (int i = 0; i < currentInputs.size(); i++) widgets.addSlot(currentInputs.get(i), 20 + i * 19, 0);
        widgets.add(new EmiInteractiveWidget() {
            private MultiblockPreviewPanel activePanel() {
                long version = ControllerStructureLayouts.version();
                if (version != renderedVersion[0]) {
                    renderedVersion[0] = version;
                    var latestPlan = currentPlan();
                    if (latestPlan != null && !latestPlan.equals(renderedPlan[0])) {
                        renderedPlan[0] = latestPlan;
                        panel[0] = new MultiblockPreviewPanel(currentInfo(latestPlan), widgets.getHeight());
                    }
                }
                return panel[0];
            }

            @Override
            public Bounds getBounds() {
                return new Bounds(0, 20, 176, panel[0].height() - 20);
            }

            @Override
            public void render(net.minecraft.client.gui.GuiGraphics g, int x, int y, float delta) {
                EmiWidgetInput.rendered(this, g);
                activePanel().draw(g);
            }

            @Override
            public boolean mouseClicked(int x, int y, int button) {
                return activePanel().click(x, y, button);
            }

            @Override
            public boolean pressed(double x, double y, int button) {
                var current = activePanel();
                return y >= PreviewViewport.TOP && y < current.previewBottom() && (button == 0 || button == 1);
            }

            @Override
            public boolean dragged(int button, double dx, double dy) {
                return activePanel().drag(button, dx, dy);
            }

            @Override
            public boolean scrolled(double x, double y, double delta) {
                var current = activePanel();
                if (y < PreviewViewport.TOP || y >= current.previewBottom()) return false;
                current.scroll(delta);
                return true;
            }

            @Override
            public java.util.List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> getTooltip(
                    int x, int y) {
                return activePanel().tooltip(y).stream()
                        .map(c -> net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent.create(
                                c.getVisualOrderText()))
                        .toList();
            }
        });
    }
}
