package gregtech.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import gregtech.client.RecipeDisplayCaptions;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.engine.recipe.MachineGuiLayout;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluids;

/** Compact presentation shared by JEI and EMI; recipe indices never become compacted indices. */
public final class RecipeGuiLayout {
    public record Slot(boolean input, boolean fluid, int index, int x, int y) {}

    public record Point(int x, int y) {}

    public record Size(int width, int height) {}

    private final List<Slot> slots;
    private final List<Component> captions;
    private final GuiTemplate template;
    private final GuiTemplate.Progress progress;
    private final RecipeMap map;
    private final int width, height, captionY, arrowX, arrowY;

    public RecipeGuiLayout(RecipeMap map, Recipe recipe) {
        this(map, recipe, slot -> false);
    }

    public RecipeGuiLayout(RecipeMap map, Recipe recipe, java.util.function.IntPredicate hideOutput) {
        this.map = map;
        template = template(map);
        progress = progress(template);
        var left = side(recipe, true, keepEmptyInputs(map));
        var right = side(recipe, false, false);
        right.removeIf(slot -> !slot.fluid() && hideOutput.test(slot.index()));
        int leftColumns = Math.min(3, left.size()), rightColumns = Math.min(3, right.size());
        int leftWidth = leftColumns * 18;
        int centerWidth = Math.max(18, progress.width());
        int contentWidth = contentWidth(left.size(), right.size(), progress.width());
        width = panelWidth(contentWidth);
        int contentHeight = contentHeight(left.size(), right.size(), progress.height());
        int startX = (width - contentWidth) / 2;
        arrowX = startX + leftWidth + 6 + (centerWidth - progress.width()) / 2;
        arrowY = 4 + (contentHeight - progress.height()) / 2;
        var placed = new ArrayList<Slot>();
        place(placed, left, startX, 4 + (contentHeight - slotRows(left.size()) * 18) / 2, leftColumns);
        place(
                placed,
                right,
                startX + leftWidth + centerWidth + 12,
                4 + (contentHeight - slotRows(right.size()) * 18) / 2,
                rightColumns);
        slots = List.copyOf(placed);
        captions = RecipeDisplayCaptions.lines(map, recipe);
        captionY = captionY(contentHeight, captions.size());
        height = panelHeight(captionY, captions.size());
    }

    /** Measure category bounds without creating any rendered slots or captions. */
    public static Size fit(RecipeMap map, Iterable<Recipe> recipes) {
        var progress = progress(template(map));
        boolean keepEmpty = keepEmptyInputs(map);
        int width = 140;
        int height = 26;
        for (var recipe : recipes) {
            int left = countSlots(recipe, true, keepEmpty);
            int right = countSlots(recipe, false, false);
            int captions = RecipeDisplayCaptions.lineCount(map, recipe);
            int contentHeight = contentHeight(left, right, progress.height());
            width = Math.max(width, panelWidth(contentWidth(left, right, progress.width())));
            height = Math.max(height, panelHeight(captionY(contentHeight, captions), captions));
        }
        return new Size(width, height);
    }

    private static GuiTemplate template(RecipeMap map) {
        return GuiTemplates.find(GuiTemplates.forTexture(MachineGuiLayout.texture(map)))
                .orElse(null);
    }

    private static GuiTemplate.Progress progress(GuiTemplate template) {
        return template != null && template.progress() != null
                ? template.progress()
                : new GuiTemplate.Progress(GuiTemplates.sprite("progress_bar/progress_bar_alloying"), 78, 24);
    }

    private static boolean keepEmptyInputs(RecipeMap map) {
        return map == MachineRecipeMaps.Anvil
                || map == MachineRecipeMaps.AnvilBendBig
                || map == MachineRecipeMaps.AnvilBendSmall;
    }

    private static int contentWidth(int left, int right, int progressWidth) {
        return (Math.min(3, left) + Math.min(3, right)) * 18 + Math.max(18, progressWidth) + 12;
    }

    private static int contentHeight(int left, int right, int progressHeight) {
        return Math.max(progressHeight, Math.max(slotRows(left), slotRows(right)) * 18);
    }

    private static int slotRows(int count) {
        return (count + 2) / 3;
    }

    private static int panelWidth(int contentWidth) {
        return Math.max(140, contentWidth + 8);
    }

    private static int captionY(int contentHeight, int captions) {
        return 4 + contentHeight + (captions == 0 ? 0 : 4);
    }

    private static int panelHeight(int captionY, int captions) {
        return captionY + captions * 12 + 4;
    }

    private static int countSlots(Recipe recipe, boolean input, boolean keepEmpty) {
        var items = input ? recipe.itemInputs : recipe.itemOutputs;
        var fluids = input ? recipe.fluidInputs : recipe.fluidOutputs;
        int count = 0;
        for (var item : items) if (keepEmpty || item != null && !item.isEmpty()) count++;
        for (var fluid : fluids) if (fluid != null && fluid.getFluid() != Fluids.EMPTY) count++;
        return count;
    }

    private static List<Slot> side(Recipe recipe, boolean input, boolean keepEmpty) {
        var result = new ArrayList<Slot>();
        var items = input ? recipe.itemInputs : recipe.itemOutputs;
        var fluids = input ? recipe.fluidInputs : recipe.fluidOutputs;
        for (int i = 0; i < items.length; i++)
            if (keepEmpty || items[i] != null && !items[i].isEmpty()) result.add(new Slot(input, false, i, 0, 0));
        for (int i = 0; i < fluids.length; i++)
            if (fluids[i] != null && fluids[i].getFluid() != Fluids.EMPTY) result.add(new Slot(input, true, i, 0, 0));
        return result;
    }

    private static void place(List<Slot> target, List<Slot> side, int x, int y, int columns) {
        for (int i = 0; i < side.size(); i++) {
            var slot = side.get(i);
            target.add(new Slot(
                    slot.input(), slot.fluid(), slot.index(), x + i % columns * 18 + 1, y + i / columns * 18 + 1));
        }
    }

    public List<Slot> slots() {
        return slots;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public Point point(boolean input, boolean fluid, int index) {
        for (var slot : slots)
            if (slot.input() == input && slot.fluid() == fluid && slot.index() == index)
                return new Point(slot.x(), slot.y());
        throw new IllegalArgumentException("No visible recipe slot " + input + "/" + fluid + "/" + index);
    }

    private MachineGuiLayout.Point machinePoint(Slot slot) {
        if (slot.fluid()) return MachineGuiLayout.fluid(slot.input(), slot.index());
        if (slot.input() && map.potionInputSlots > 0) {
            // The potion slot keeps the vanilla position; ordinary inputs shift left to make room.
            if (slot.index() >= map.itemInputSlots) return new MachineGuiLayout.Point(53, 25);
            return new MachineGuiLayout.Point(35 - slot.index() * 18, 25);
        }
        return MachineGuiLayout.item(
                slot.input(),
                slot.index(),
                slot.input() ? map.itemInputSlots : map.itemOutputSlots,
                slot.input() ? map.fluidInputTanks : map.fluidOutputTanks);
    }

    public void draw(GuiGraphics graphics) {
        // Recipe viewers own the surrounding panel; only compose the recipe contents here.
        RenderSystem.enableBlend();
        graphics.setColor(1, 1, 1, 1);
        for (var slot : slots) {
            GuiTemplates.sprite(slot.fluid() ? "slot/fluid" : "slot/item").draw(graphics, slot.x() - 1, slot.y() - 1);
            if (template == null) continue;
            var original = machinePoint(slot);
            for (var element : template.elements())
                if (element.x() == original.x()
                        && element.y() == original.y()
                        && element.sprite().width() == 16
                        && element.sprite().height() == 16) element.sprite().draw(graphics, slot.x(), slot.y());
        }
        var level = Minecraft.getInstance().level;
        float fraction = level == null ? 0 : level.getGameTime() % 40 / 40f;
        progress.draw(graphics, arrowX, arrowY, fraction);
        RecipeDisplayCaptions.draw(graphics, captions, 4, captionY, width - 8);
    }
}
