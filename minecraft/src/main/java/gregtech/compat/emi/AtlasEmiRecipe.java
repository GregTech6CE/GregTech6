package gregtech.compat.emi;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.*;
import dev.emi.emi.api.stack.*;
import dev.emi.emi.api.widget.*;
import gregtech.compat.common.AtlasPanel;
import gregtech.compat.common.MaterialAtlas;
import gregtech.content.block.OreBlock;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

public final class AtlasEmiRecipe implements EmiRecipe {
    private static final Comparison TOOL_HEAD =
            Comparison.compareData(stack -> MaterialAtlas.toolMaterial(stack.getItemStack()));
    private final MaterialAtlas.Page page;
    private final EmiRecipeCategory category;
    private final List<EmiIngredient> inputs;
    private final List<EmiStack> outputs;

    private AtlasEmiRecipe(
            MaterialAtlas.Page page, EmiRecipeCategory category, Map<OreBlock, List<EmiStack>> oreHosts) {
        this.page = page;
        this.category = category;
        var stacks = new java.util.ArrayList<EmiStack>();
        var seenItems = isOreChart()
                ? java.util.Collections.newSetFromMap(new IdentityHashMap<net.minecraft.world.item.Item, Boolean>())
                : null;
        for (var stack : page.lookup()) {
            if (stack.getItem() instanceof BlockItem block && block.getBlock() instanceof OreBlock ore) {
                // Always index every real host-rock block state statically so disabling
                // compat.emi_focus_lookup at runtime never drops host-rock ore lookups and
                // resource-pack filters apply uniformly through EMI's recipe manager.
                stacks.addAll(oreHosts.computeIfAbsent(
                        ore,
                        o -> o.getStateDefinition().getPossibleStates().stream()
                                .map(state -> EmiStack.of(OreBlock.withStone(new ItemStack(o), state)))
                                .toList()));
                if (seenItems != null) seenItems.add(stack.getItem());
                continue;
            }
            var item = EmiStack.of(stack);
            if (MaterialAtlas.toolMaterial(stack) != null) item.comparison(TOOL_HEAD);
            stacks.add(item);
            if (seenItems != null) seenItems.add(stack.getItem());
        }
        for (var fluid : page.fluidLookup()) {
            stacks.add(MachineEmiRecipe.fluid(fluid));
        }
        this.inputs = List.copyOf(stacks);
        if (isOreChart()) {
            var outputStacks = new java.util.ArrayList<EmiStack>(stacks);
            for (var stack : page.oreOutputs()) {
                if (seenItems.add(stack.getItem())) {
                    outputStacks.add(EmiStack.of(stack));
                }
            }
            for (var fluid : page.oreFluidOutputs()) {
                outputStacks.add(MachineEmiRecipe.fluid(fluid));
            }
            this.outputs = List.copyOf(outputStacks);
        } else {
            this.outputs = List.copyOf(stacks);
        }
    }

    public MaterialAtlas.Page page() {
        return page;
    }

    public boolean isOreChart() {
        return page.kind() == MaterialAtlas.Kind.ORE;
    }

    private static EmiStack ingredient(MaterialAtlas.Icon hovered) {
        if (hovered == null || hovered.isEmpty()) return EmiStack.EMPTY;
        return hovered.isFluid() ? EmiBridge.displayFluid(hovered.fluid()) : EmiStack.of(hovered.item());
    }

    static void register(EmiRegistry registry, MaterialAtlas atlas) {
        var oreHosts = new IdentityHashMap<OreBlock, List<EmiStack>>();
        for (var kind : MaterialAtlas.Kind.values()) {
            var icon = EmiStack.of(kind.icon());
            var category =
                    new EmiRecipeCategory(
                            ResourceLocation.fromNamespaceAndPath("gt6ce", kind.id),
                            icon,
                            icon,
                            EmiRecipeSorting.none()) {
                        @Override
                        public Component getName() {
                            return kind.title();
                        }
                    };
            registry.addCategory(category);
            for (var page : atlas.pages(kind)) {
                registry.addRecipe(new AtlasEmiRecipe(page, category, oreHosts));
            }
        }
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return category;
    }

    @Override
    public ResourceLocation getId() {
        return ResourceLocation.fromNamespaceAndPath(
                "gt6ce", "/" + page.kind().id + "/" + page.entry().material.getId());
    }

    @Override
    public List<EmiIngredient> getInputs() {
        return inputs;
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
    public int getDisplayWidth() {
        return AtlasPanel.WIDTH;
    }

    @Override
    public int getDisplayHeight() {
        // EMI clips this request to its configured recipe space, then supplies that height to the widget.
        return net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight();
    }

    /** Manual tool rows are resolved on focus rather than registered, so rebuild them by id. */
    private static EmiRecipe previewRecipe(MaterialAtlas.Preview preview) {
        var target = EmiApi.getRecipeManager().getRecipe(preview.id());
        if (target == null && preview instanceof MaterialAtlas.Assembly assembly)
            target = EmiDynamicLookupBridge.resolveDynamicCrafting(assembly.id(), assembly.output());
        return target;
    }

    /**
     * Resolves the exact {@link EmiRecipe} instance already present in the newly opened results
     * screen so {@link EmiApi#focusRecipe} satisfies EMI's reference-equality check.
     */
    private static @org.jetbrains.annotations.Nullable EmiRecipe focusTargetRecipe(MaterialAtlas.Preview preview) {
        var target = EmiApi.getRecipeManager().getRecipe(preview.id());
        if (target != null) return target;
        return EmiDynamicLookupBridge.lastOutputRecipe(preview.id());
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        var panel = new AtlasPanel(
                page,
                widgets.getHeight(),
                preview -> {
                    var target = previewRecipe(preview);
                    if (target != null) EmiApi.displayRecipe(target);
                },
                () -> {
                    var id = ResourceLocation.fromNamespaceAndPath(
                            "gt6ce",
                            "/" + MaterialAtlas.Kind.MATERIAL.id + "/"
                                    + page.entry().material.getId());
                    var material = EmiApi.getRecipeManager().getRecipe(id);
                    if (material != null) EmiApi.displayRecipe(material);
                });
        class AtlasSlot extends SlotWidget implements EmiWidgetInput.Input {
            private int mouseX, mouseY;

            AtlasSlot() {
                super(EmiStack.EMPTY, 0, 0);
            }

            @Override
            public EmiIngredient getStack() {
                return ingredient(panel.hovered(mouseX, mouseY));
            }

            @Override
            public Bounds getBounds() {
                return new Bounds(0, 0, AtlasPanel.WIDTH, widgets.getHeight());
            }

            @Override
            public void render(GuiGraphics g, int x, int y, float delta) {
                EmiWidgetInput.rendered(this, g);
                mouseX = x;
                mouseY = y;
                panel.draw(g, x, y);
            }

            @Override
            public List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> getTooltip(
                    int x, int y) {
                var hovered = panel.hovered(x, y);
                if (hovered.isEmpty()) {
                    var control = panel.controlTooltip(x, y);
                    if (control.isEmpty()) return List.of();
                    var lines = new java.util.ArrayList<
                            net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent>(control.size());
                    for (var line : control) {
                        lines.add(net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent.create(
                                line.getVisualOrderText()));
                    }
                    return lines;
                }
                var lines = new java.util.ArrayList<>(ingredient(hovered).getTooltip());
                for (var note : panel.notes(x, y))
                    lines.add(net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent.create(
                            note.getVisualOrderText()));
                if (panel.workstationAt(x, y) != null)
                    lines.add(net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent.create(
                            MaterialAtlas.label("open_process").getVisualOrderText()));
                var card = panel.card(x, y);
                if (card != null) lines.add(card);
                return lines;
            }

            @Override
            public boolean keyPressed(int key, int scan, int modifiers) {
                if (getStack().isEmpty()) return false;
                var screen = net.minecraft.client.Minecraft.getInstance().screen;
                boolean handled = super.keyPressed(key, scan, modifiers);
                if (handled) focusInResults(screen);
                return handled;
            }

            private void focusInResults(net.minecraft.client.gui.screens.Screen previousScreen) {
                if (net.minecraft.client.Minecraft.getInstance().screen == previousScreen) return;
                var card = panel.card(mouseX, mouseY);
                if (card == null) return;
                var target = focusTargetRecipe(card.preview());
                if (target != null) EmiApi.focusRecipe(target);
            }

            @Override
            public boolean pressed(double x, double y, int button) {
                return button == 0 && panel.scrollbar(x, y);
            }

            @Override
            public boolean dragged(int button, double dx, double dy) {
                panel.drag(dy);
                return true;
            }

            @Override
            public boolean scrolled(double x, double y, double delta) {
                return panel.wheel(y, delta);
            }

            @Override
            public boolean mouseClicked(int x, int y, int button) {
                mouseX = x;
                mouseY = y;
                if (button == 0
                        && !net.minecraft.client.gui.screens.Screen.hasShiftDown()
                        && !net.minecraft.client.gui.screens.Screen.hasControlDown()
                        && !net.minecraft.client.gui.screens.Screen.hasAltDown()
                        && panel.clickControl(x, y)) return true;
                if (getStack().isEmpty()) return false;
                var screen = net.minecraft.client.Minecraft.getInstance().screen;
                boolean handled = super.mouseClicked(x, y, button);
                if (handled && button == 0) focusInResults(screen);
                return handled;
            }
        }
        widgets.add(new AtlasSlot());
    }
}
