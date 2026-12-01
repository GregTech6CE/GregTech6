package gregtech.compat.common;

import gregtech.api.material.GTValues;
import gregtech.client.PreviewViewport;
import gregtech.client.gui.GuiTemplates;
import gregtech.compat.common.MaterialAtlas.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** One viewport and hit map for both viewers. All cells are positioned in document coordinates. */
public final class AtlasPanel {
    public static final int WIDTH = 174, TOP = 24;
    private static final int RIGHT = WIDTH - 8, INK = 0xff393939, RULE = 0xff888888;
    private final Page page;
    private final Cell header;
    private final List<Cell> cells = new ArrayList<>();
    private final List<Caption> captions = new ArrayList<>();
    private final List<Line> lines = new ArrayList<>();
    private int height, scroll, recipeRevision;
    private final int bottom;
    private final Consumer<MachineRow> openRecipe;
    private final Runnable openMaterial;
    private AtlasRecipeCard card;
    private Cell cardCell;

    private record Caption(Component text, int x, int y, int width) {}

    private record Line(int x, int y, int right, int bottom) {}

    private static final int OUTPUT_PITCH = 22, OUTPUT_ROW = 26;

    private record Cell(int x, int y, int size, ItemStack stack, Preview preview, boolean machine, String detail) {
        Cell(int x, int y, int size, ItemStack stack, Preview preview) {
            this(x, y, size, stack, preview, false, "");
        }
    }

    public AtlasPanel(Page page, int availableHeight, Consumer<MachineRow> openRecipe, Runnable openMaterial) {
        this.bottom = availableHeight - 2;
        this.openRecipe = openRecipe;
        this.openMaterial = openMaterial;
        this.page = page;
        header = new Cell(1, 2, 18, page.entry().icon(), null);
        if (page.kind() == Kind.ORE) oreChart();
        else materialChart();
    }

    private void section(Component title) {
        captions.add(new Caption(title, 3, height + 2, RIGHT - 5));
        height += 14;
    }

    private void grid(List<ItemStack> stacks, List<Assembly> tools) {
        for (int i = 0; i < stacks.size(); i++)
            cells.add(new Cell(
                    3 + i % 9 * 18, height + i / 9 * 18, 18, stacks.get(i), tools.isEmpty() ? null : tools.get(i)));
        height += (stacks.size() + 8) / 9 * 18 + 3;
    }

    private void materialChart() {
        Entry e = page.entry();
        if (!e.material.getCompositionComponents().isEmpty()) {
            section(MaterialAtlas.label("composition"));
            for (var part : e.material.getCompositionComponents()) {
                var ingredient = e.component(part.material());
                if (ingredient != null) cells.add(new Cell(3, height, 18, ingredient.icon(), null));
                var amount = java.math.BigDecimal.valueOf(part.amount())
                        .divide(java.math.BigDecimal.valueOf(GTValues.U), 4, java.math.RoundingMode.HALF_UP)
                        .stripTrailingZeros()
                        .toPlainString();
                captions.add(new Caption(
                        Component.literal(amount + " × ").append(MaterialAtlas.name(part.material())),
                        25,
                        height + 5,
                        RIGHT - 26));
                height += 19;
            }
        }
        if (!e.tools.isEmpty()) {
            var handle = gregtech.content.tool.OriginalToolMaterials.requiredHandleMaterial(e.material);
            section(MaterialAtlas.label("handle_material", MaterialAtlas.name(handle)));
            enchantments(e, true);
            enchantments(e, false);
        }
        if (!e.forms.isEmpty()) {
            section(MaterialAtlas.label("forms", e.forms.size()));
            grid(e.forms.stream().map(Form::stack).toList(), List.of());
        }
        if (!e.tools.isEmpty()) {
            section(MaterialAtlas.label("tools", e.tools.size()));
            grid(e.tools.stream().map(Assembly::output).toList(), e.tools);
        }
        if (!e.products.isEmpty()) {
            section(MaterialAtlas.label("products", e.products.size()));
            grid(e.products, List.of());
        }
    }

    private void enchantments(Entry entry, boolean mining) {
        var levels = gregtech.content.tool.MaterialToolEnchantments.of(mining, !mining, false, entry.material);
        if (levels.isEmpty()) return;
        section(MaterialAtlas.label(mining ? "tool_enchantments" : "weapon_enchantments"));
        for (var level : levels.entrySet()) {
            var id = net.minecraft.resources.ResourceLocation.parse(
                    gregtech.content.tool.MaterialToolEnchantments.id(level.getKey()));
            var name = Component.translatable(id.toLanguageKey("enchantment"));
            captions.add(new Caption(name.append(" " + level.getValue()), 7, height, RIGHT - 8));
            height += 11;
        }
    }

    private void oreChart() {
        var entry = page.entry();
        recipeRevision = entry.recipeRevision;
        var byproducts = entry.byproducts;
        if (!byproducts.isEmpty()) {
            section(MaterialAtlas.label("byproducts"));
            int size = Math.min(18, Math.max(1, (RIGHT - 3) / byproducts.size()));
            int x = 3;
            for (var stack : byproducts) {
                cells.add(new Cell(x, height, size, stack, null));
                x += size;
            }
            height += size + 4;
        }
        for (var stage : MaterialAtlas.STAGES) {
            if (!MaterialAtlas.stage(stage).equals(stage)) continue;
            var branches = entry.routes.entrySet().stream()
                    .filter(r -> r.getKey().stage().equals(stage))
                    .map(Map.Entry::getValue)
                    .toList();
            if (branches.isEmpty()) continue;
            var forms = entry.forms.stream()
                    .filter(f ->
                            MaterialAtlas.STAGES.contains(f.prefix()) && stage.equals(MaterialAtlas.stage(f.prefix())))
                    .sorted(Comparator.comparingInt(f -> MaterialAtlas.STAGES.indexOf(f.prefix())))
                    .toList();
            int fx = 3;
            for (var form : forms) {
                if (fx + 18 > RIGHT) {
                    height += 18;
                    fx = 3;
                }
                cells.add(new Cell(fx, height, 18, form.stack(), null));
                fx += 18;
            }
            Component title = forms.get(0).stack().getHoverName();
            if (stage.equals("ore") && forms.size() > 1) {
                boolean dense = forms.stream().anyMatch(form -> form.prefix().equals("oreDense"));
                title = MaterialAtlas.label(dense ? "ore_inputs" : "ore_and_raw");
            }
            captions.add(new Caption(title, fx + 3, height + 5, RIGHT - fx - 3));
            height += 18;
            int trunk = height;
            height += 3;
            for (int i = 0; i < branches.size(); i += 2) {
                int mid = height + 2;
                lines.add(new Line(12, trunk, 13, mid + 1));
                int right = i + 1 < branches.size() ? 125 : 47;
                lines.add(new Line(12, mid, right + 1, mid + 1));
                int rowHeight = 0;
                for (int j = 0; j < 2 && i + j < branches.size(); j++) {
                    int x = 17 + j * 78;
                    int tip = x + 30;
                    lines.add(new Line(tip, mid, tip + 1, mid + 5));
                    lines.add(new Line(tip - 1, mid + 3, tip + 2, mid + 4));
                    int width = i + 1 < branches.size() ? 70 : RIGHT - x - 1;
                    rowHeight = Math.max(rowHeight, processCard(x, height + 7, width, branches.get(i + j), forms));
                }
                trunk = mid;
                height += 10 + rowHeight;
            }
            height += 4;
        }
    }

    private int processCard(int x, int y, int width, OreRoute route, List<Form> forms) {
        int left = x + 1, top = y;
        int columns = width / OUTPUT_PITCH;
        int index = 0;
        for (var machine : route.machines.values()) {
            cells.add(
                    new Cell(left + index % 4 * 16, y + index / 4 * 16, 14, machine.workstation(), machine, true, ""));
            if (route.machines.size() == 1) captions.add(new Caption(machine.title(), left + 16, y + 3, width - 16));
            index++;
        }
        y += (index + 3) / 4 * 16;

        record Band(boolean byproduct, List<String> sources) {}
        var bands = new LinkedHashMap<Band, List<OreRoute.Output>>();
        for (var output : route.outputs()) {
            var band = new Band(output.byproduct, sourceLabels(route, output, forms));
            bands.computeIfAbsent(band, ignored -> new ArrayList<>()).add(output);
        }
        for (var band : bands.entrySet()) {
            var labels = band.getKey();
            if (labels.byproduct() || !labels.sources().isEmpty()) {
                var caption = MaterialAtlas.label(labels.byproduct() ? "byproduct" : "input_source");
                var font = Minecraft.getInstance().font;
                captions.add(new Caption(caption, left, y, width));
                y += font.lineHeight;
                for (var source : labels.sources()) {
                    for (var line : font.getSplitter()
                            .splitLines(Component.literal(source), width, net.minecraft.network.chat.Style.EMPTY)) {
                        captions.add(new Caption(Component.literal(line.getString()), left, y, width));
                        y += font.lineHeight;
                    }
                }
            }
            index = 0;
            for (var output : band.getValue()) {
                cells.add(new Cell(
                        x + 4 + index % columns * OUTPUT_PITCH,
                        y + index / columns * OUTPUT_ROW,
                        18,
                        output.icon(),
                        output.recipe,
                        false,
                        output.detail()));
                index++;
            }
            y += (index + columns - 1) / columns * OUTPUT_ROW;
        }
        return y - top;
    }

    private static List<String> sourceLabels(OreRoute route, OreRoute.Output output, List<Form> forms) {
        record Profile(List<String> names, boolean all) {}
        var groups = new LinkedHashMap<Profile, List<String>>();
        for (var machine : route.machines.values()) {
            var sources = new ArrayList<String>();
            boolean partial = false;
            for (var form : forms) {
                var input = new OreRoute.Input(form.prefix(), machine.map());
                var count = output.sources.get(input);
                if (count == null) continue;
                Component name = MaterialAtlas.stage(form.prefix()).equals("ore")
                        ? MaterialAtlas.label("source." + form.prefix())
                        : form.stack().getHoverName();
                if (!count.equals(route.inputs.get(input))) {
                    partial = true;
                    name = MaterialAtlas.label("source.some", name);
                }
                sources.add(name.getString());
            }
            if (sources.isEmpty()) continue;
            boolean all = sources.size() == forms.size() && !partial;
            var profile = new Profile(sources, all);
            groups.computeIfAbsent(profile, ignored -> new ArrayList<>())
                    .add(machine.title().getString());
        }
        var labels = new ArrayList<String>();
        for (var group : groups.entrySet()) {
            boolean specificMachine = group.getValue().size() < route.machines.size();
            var names = String.join(" / ", group.getKey().names());
            if (specificMachine) {
                var machines = String.join(" / ", group.getValue());
                labels.add(machines + " · " + names);
            } else if (!group.getKey().all()) labels.add(names);
        }
        return labels;
    }

    private int limit() {
        return Math.max(0, height - (bottom - TOP));
    }

    private void position(double value) {
        scroll = (int) Math.round(Math.min(limit(), Math.max(0, value)));
    }

    public int offset() {
        return scroll;
    }

    public boolean wheel(double y, double delta) {
        if (y < TOP || y >= bottom || limit() == 0 || delta == 0) return false;
        position(scroll - Math.copySign(Math.max(1, Math.abs(delta) * 18), delta));
        return true;
    }

    private int thumb() {
        return Math.max(10, (bottom - TOP) * (bottom - TOP) / Math.max(1, height));
    }

    private int thumbStart() {
        return TOP + scroll * (bottom - TOP - thumb()) / Math.max(1, limit());
    }

    public boolean scrollbar(double x, double y) {
        if (x < RIGHT || x >= WIDTH || y < TOP || y >= bottom || limit() == 0) return false;
        if (y < thumbStart() || y >= thumbStart() + thumb())
            position((y - TOP - thumb() / 2.0) * limit() / (bottom - TOP - thumb()));
        return true;
    }

    public void drag(double dy) {
        position(scroll + dy * limit() / Math.max(1, bottom - TOP - thumb()));
    }

    private Cell hit(double x, double y) {
        if (x >= header.x && x < header.x + 18 && y >= header.y && y < header.y + 18) return header;
        if (x < 0 || x >= RIGHT || y < TOP || y >= bottom) return null;
        double localY = y - TOP + scroll;
        for (var c : cells) if (x >= c.x && x < c.x + c.size && localY >= c.y && localY < c.y + c.size) return c;
        return null;
    }

    public MachineRow workstationAt(double x, double y) {
        if (page.kind() != Kind.ORE) return null;
        var cell = hit(x, y);
        return cell != null && cell.machine ? (MachineRow) cell.preview : null;
    }

    public boolean clickControl(double x, double y) {
        var recipe = workstationAt(x, y);
        if (recipe != null) {
            openRecipe.accept(recipe);
            return true;
        }
        if (page.kind() == Kind.ORE && x >= 23 && x < RIGHT && y >= 1 && y < 11) {
            openMaterial.run();
            return true;
        }
        return false;
    }

    public void draw(GuiGraphics g, double mouseX, double mouseY) {
        var e = page.entry();
        if (page.kind() == Kind.ORE && recipeRevision != e.recipeRevision) {
            cells.clear();
            captions.clear();
            lines.clear();
            height = 0;
            oreChart();
            position(scroll);
        }
        g.renderItem(e.icon(), 2, 3);
        if (hit(mouseX, mouseY) == header) g.fill(2, 3, 18, 19, 0x66ffffff);
        text(g, MaterialAtlas.name(e.material), 23, 1, WIDTH - 24);
        var detail = page.kind() == Kind.MATERIAL && e.material.getToolDurability() > 0
                ? MaterialAtlas.label(
                        "tool_stats",
                        e.material.getToolQuality(),
                        e.material.getToolSpeed(),
                        e.material.getToolDurability())
                : Component.literal(e.material.getTooltipChemical());
        text(g, detail, 23, 12, WIDTH - 24);
        g.fill(1, TOP - 3, WIDTH - 1, TOP - 2, RULE);
        var region = PreviewViewport.screenBounds(g.pose().last().pose(), 0, TOP, RIGHT, bottom);
        g.flush();
        g.pose().pushPose();
        g.pose().setIdentity();
        g.enableScissor(region.left(), region.top(), region.right(), region.bottom());
        g.pose().popPose();
        var selected = hit(mouseX, mouseY);
        try {
            g.pose().pushPose();
            g.pose().translate(0, TOP - scroll, 0);
            for (var line : lines)
                if (visible(line.y, line.bottom - line.y)) g.fill(line.x, line.y, line.right, line.bottom, RULE);
            for (var t : captions) if (visible(t.y, 10)) text(g, t.text, t.x, t.y, t.width);
            for (var cell : cells) {
                if (visible(cell.y, cell.size + (cell.detail.isEmpty() ? 0 : 8))) drawCell(g, cell, cell == selected);
            }
            g.pose().popPose();
            g.flush();
        } finally {
            g.disableScissor();
        }
        if (limit() > 0) {
            g.fill(RIGHT + 2, TOP, WIDTH - 1, bottom, 0xff787878);
            g.fill(RIGHT + 2, thumbStart(), WIDTH - 1, thumbStart() + thumb(), 0xffe4e4e4);
            g.fill(WIDTH - 2, thumbStart() + 1, WIDTH - 1, thumbStart() + thumb(), RULE);
        }
    }

    private boolean visible(int y, int h) {
        return y + h > scroll && y < scroll + bottom - TOP;
    }

    private static void drawCell(GuiGraphics g, Cell cell, boolean selected) {
        if (cell.machine || cell.size != 18) {
            g.pose().pushPose();
            g.pose().translate(cell.x, cell.y, 0);
            float scale = cell.size / (cell.machine ? 16f : 18f);
            g.pose().scale(scale, scale, 1);
            if (cell.machine) g.renderItem(cell.stack, 0, 0);
            else slot(g, cell.stack, 0, 0);
            g.pose().popPose();
        } else {
            slot(g, cell.stack, cell.x, cell.y);
        }
        if (selected) g.fill(cell.x + 1, cell.y + 1, cell.x + cell.size - 1, cell.y + cell.size - 1, 0x66ffffff);
        if (!cell.detail.isEmpty()) {
            var font = Minecraft.getInstance().font;
            float scale = Math.min(.75f, (OUTPUT_PITCH - 1f) / font.width(cell.detail));
            g.pose().pushPose();
            g.pose().translate(cell.x, cell.y + cell.size, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(font, cell.detail, 0, 0, INK, false);
            g.pose().popPose();
        }
    }

    private static void text(GuiGraphics g, Component t, int x, int y, int width) {
        var font = Minecraft.getInstance().font;
        g.drawString(font, font.substrByWidth(t, width).getString(), x, y, INK, false);
    }

    static void item(GuiGraphics g, ItemStack s, int x, int y) {
        if (s.isEmpty()) return;
        g.renderItem(s, x, y);
        g.renderItemDecorations(Minecraft.getInstance().font, s, x, y);
    }

    static void slot(GuiGraphics g, ItemStack s, int x, int y) {
        GuiTemplates.sprite("slot/item").draw(g, x, y);
        item(g, s, x + 1, y + 1);
    }

    public ItemStack hovered(double x, double y) {
        var cell = hit(x, y);
        return cell == null ? ItemStack.EMPTY : cell.stack;
    }

    public AtlasRecipeCard card(double x, double y) {
        var cell = hit(x, y);
        if (cell == null || cell.machine) return null;
        var preview = cell.preview != null ? cell.preview : page.entry().preview(cell.stack);
        if (preview == null) return null;
        if (card == null || card.preview() != preview || cardCell != cell) {
            card = new AtlasRecipeCard(preview, page.kind() == Kind.ORE && cell.preview instanceof MachineRow);
            cardCell = cell;
        }
        return card;
    }
}
