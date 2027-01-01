package gregtech.compat.common;

import gregtech.api.material.GTValues;
import gregtech.bridge.client.ClientFluidVisuals;
import gregtech.client.PreviewViewport;
import gregtech.client.gui.GuiTemplates;
import gregtech.compat.common.MaterialAtlas.*;
import gregtech.engine.fluid.FluidAmount;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

/** One viewport and hit map for both viewers. All cells are positioned in document coordinates. */
public final class AtlasPanel {
    public static final int WIDTH = 174, TOP = 24;
    private static final int RIGHT = WIDTH - 8, SLOT = 16, SYMBOL_GAP = 11, INK = 0xff393939, RULE = 0xff888888;
    private static final Set<String> AMMO_FORMS =
            Set.of("arrowGtWood", "arrowGtPlastic", "bulletGtSmall", "bulletGtMedium", "bulletGtLarge");
    private static final Set<String> BULLET_FORMS = Set.of("bulletGtSmall", "bulletGtMedium", "bulletGtLarge");
    private final Page page;
    private final Cell header;
    private final List<Cell> cells = new ArrayList<>();
    private final List<Caption> captions = new ArrayList<>();
    private final List<Line> lines = new ArrayList<>();
    private final List<Symbol> symbols = new ArrayList<>();
    private int height, scroll, recipeRevision;
    private final int bottom;
    private final Consumer<MachineRow> openRecipe;
    private final Runnable openMaterial;
    private AtlasRecipeCard card;
    private Cell cardCell;

    private record Caption(Component text, int x, int y, int width) {}

    private record Line(int x, int y, int right, int bottom) {}

    private record Symbol(int x, int midY, boolean plus) {}

    private enum CellKind {
        ITEM,
        MACHINE
    }

    private record Cell(int x, int y, int size, Icon icon, Preview preview, CellKind kind, List<Component> notes) {
        Cell(int x, int y, int size, Icon icon, Preview preview) {
            this(x, y, size, icon, preview, CellKind.ITEM, List.of());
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

    private void grid(List<Icon> icons, List<Assembly> tools) {
        for (int i = 0; i < icons.size(); i++)
            cells.add(new Cell(
                    3 + i % 9 * 18, height + i / 9 * 18, 18, icons.get(i), tools.isEmpty() ? null : tools.get(i)));
        height += (icons.size() + 8) / 9 * 18 + 3;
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
                        Component.literal(amount + " \u00d7 ").append(MaterialAtlas.name(part.material())),
                        25,
                        height + 5,
                        RIGHT - 26));
                height += 19;
            }
        }
        if (showsHandleMaterial(e)) {
            var handle = gregtech.content.tool.OriginalToolMaterials.requiredHandleMaterial(e.material);
            section(MaterialAtlas.label("handle_material", MaterialAtlas.name(handle)));
        }
        if (showsEnchantments(e, true)) {
            enchantments(
                    "tool_enchantments",
                    gregtech.content.tool.MaterialToolEnchantments.of(true, false, false, e.material),
                    true);
        }
        if (showsEnchantments(e, false)) {
            enchantments(
                    "weapon_enchantments",
                    gregtech.content.tool.MaterialToolEnchantments.of(false, true, false, e.material),
                    false);
        }
        if (showsRangedEnchantments(e)) {
            enchantments(
                    "ranged_enchantments",
                    gregtech.content.tool.MaterialToolEnchantments.of(false, false, true, e.material),
                    false);
        }
        if (showsAmmoEnchantments(e)) {
            enchantments(
                    "ammo_enchantments", gregtech.content.tool.MaterialToolEnchantments.ammunition(e.material), false);
        }
        if (showsBulletDamage(e)) {
            bulletDamage(e);
        }
        if (!e.forms.isEmpty()) {
            section(MaterialAtlas.label("forms", e.forms.size()));
            grid(e.forms.stream().map(Form::icon).toList(), List.of());
        }
        if (!e.tools.isEmpty()) {
            section(MaterialAtlas.label("tools", e.tools.size()));
            grid(e.tools.stream().map(tool -> Icon.of(tool.output())).toList(), e.tools);
        }
        if (!e.products.isEmpty()) {
            section(MaterialAtlas.label("products", e.products.size()));
            grid(e.products.stream().map(Icon::of).toList(), List.of());
        }
    }

    static boolean showsToolStats(Page page) {
        return page.kind() == Kind.MATERIAL && page.entry().material.hasToolStats();
    }

    static boolean showsHandleMaterial(Entry entry) {
        return entry.tools.stream().anyMatch(AtlasPanel::usesHandle);
    }

    static boolean showsEnchantments(Entry entry, boolean mining) {
        return entry.tools.stream().anyMatch(tool -> mining ? isMiningTool(tool) : isWeaponTool(tool));
    }

    static boolean showsRangedEnchantments(Entry entry) {
        return entry.tools.stream().anyMatch(AtlasPanel::isRangedTool);
    }

    static boolean showsAmmoEnchantments(Entry entry) {
        return !"Empty".equals(entry.material.getName())
                && entry.forms.stream().anyMatch(form -> AMMO_FORMS.contains(form.prefix()));
    }

    static boolean showsBulletDamage(Entry entry) {
        return !"Empty".equals(entry.material.getName())
                && entry.forms.stream().anyMatch(form -> BULLET_FORMS.contains(form.prefix()));
    }

    List<Component> captionTexts() {
        return captions.stream().map(Caption::text).toList();
    }

    private static boolean usesHandle(Assembly assembly) {
        var tool = assembly.tool();
        if (tool == null) return false;
        return tool.headAssembly()
                || (tool.pattern() != null
                        && tool.pattern().normalHandle()
                        && tool.pattern().letters().contains('H'));
    }

    private static boolean isMiningTool(Assembly assembly) {
        if (assembly.tool() != null) return assembly.tool().type().definition().isMiningTool();
        if (assembly.output().getItem() instanceof gregtech.content.item.ElectricToolItem electric) {
            return gregtech.content.tool.OriginalToolFlags.of(
                            electric.definition().original())
                    .mining();
        }
        return false;
    }

    private static boolean isWeaponTool(Assembly assembly) {
        if (assembly.tool() != null) return assembly.tool().type().definition().isWeapon();
        if (assembly.output().getItem() instanceof gregtech.content.item.ElectricToolItem electric) {
            return gregtech.content.tool.OriginalToolFlags.of(
                            electric.definition().original())
                    .weapon();
        }
        return false;
    }

    private static boolean isRangedTool(Assembly assembly) {
        if (assembly.tool() != null) {
            return gregtech.content.tool.OriginalToolFlags.of(
                            assembly.tool().type().definition().name())
                    .ranged();
        }
        if (assembly.output().getItem() instanceof gregtech.content.item.ElectricToolItem electric) {
            return gregtech.content.tool.OriginalToolFlags.of(
                            electric.definition().original())
                    .ranged();
        }
        return false;
    }

    private void enchantments(String labelKey, Map<String, Integer> levels, boolean mining) {
        if (levels.isEmpty()) return;
        section(MaterialAtlas.label(labelKey));
        for (var level : levels.entrySet()) {
            var caption = enchantmentCaption(level.getKey(), level.getValue(), mining);
            captions.add(new Caption(caption, 7, height, RIGHT - 8));
            height += 11;
        }
    }

    static boolean isAutosmeltToolEnchantment(String enchantmentKey, int level, boolean mining) {
        return mining
                && level >= 3
                && "minecraft:fire_aspect".equals(gregtech.content.tool.MaterialToolEnchantments.id(enchantmentKey));
    }

    static Component enchantmentCaption(String enchantmentKey, int level, boolean mining) {
        var id = gregtech.bridge.platform.Mc.parseId(gregtech.content.tool.MaterialToolEnchantments.id(enchantmentKey));
        var name = Component.translatable(id.toLanguageKey("enchantment"));
        if (isAutosmeltToolEnchantment(enchantmentKey, level, mining)) {
            return MaterialAtlas.label("enchant_autosmelt", name, level);
        }
        return MaterialAtlas.label("enchant_level", name, level);
    }

    private void bulletDamage(Entry entry) {
        var rows = bulletDamageRows(entry);
        if (rows.isEmpty()) return;
        section(MaterialAtlas.label("bullet_damage"));
        for (var row : rows) {
            captions.add(new Caption(row, 7, height, RIGHT - 8));
            height += 11;
        }
    }

    static List<Component> bulletDamageRows(Entry entry) {
        if ("Empty".equals(entry.material.getName())) return List.of();
        var prefixes = new HashSet<String>();
        for (var form : entry.forms) {
            if (BULLET_FORMS.contains(form.prefix())) prefixes.add(form.prefix());
        }
        if (prefixes.isEmpty()) return List.of();
        var rows = new ArrayList<Component>(3);
        if (prefixes.contains("bulletGtSmall")) {
            rows.add(bulletDamageCaption("small", "pistol", entry.material));
        }
        if (prefixes.contains("bulletGtMedium")) {
            rows.add(bulletDamageCaption("medium", "carbine", entry.material));
        }
        if (prefixes.contains("bulletGtLarge")) {
            rows.add(bulletDamageCaption("large", "rifle", entry.material));
        }
        return rows;
    }

    static Component bulletDamageCaption(String caliberKey, String gunId, gregtech.api.material.GTMaterial material) {
        float damage =
                gregtech.content.tool.GunRules.bulletBaseDamage(gregtech.content.tool.GunRules.of(gunId), material);
        return MaterialAtlas.label(
                "bullet_damage." + caliberKey,
                String.format(Locale.ROOT, "%.1f", damage),
                String.format(Locale.ROOT, "%.1f", damage / 2.0F));
    }

    private void oreChart() {
        var entry = page.entry();
        recipeRevision = entry.recipeRevision;
        var byproducts = entry.byproducts;
        if (!byproducts.isEmpty()) {
            section(MaterialAtlas.label("byproducts"));
            int columns = Math.max(1, (RIGHT - 3) / SLOT);
            for (int i = 0; i < byproducts.size(); i++) {
                cells.add(new Cell(
                        3 + i % columns * SLOT, height + i / columns * SLOT, SLOT, Icon.of(byproducts.get(i)), null));
            }
            height += (byproducts.size() + columns - 1) / columns * SLOT + 4;
            if (!entry.routes.isEmpty()) {
                lines.add(new Line(3, height, RIGHT - 1, height + 1));
                height += 5;
            }
        }
        for (var stage : MaterialAtlas.STAGES) {
            if (!MaterialAtlas.stage(stage).equals(stage)) continue;
            var routes = entry.routes.entrySet().stream()
                    .filter(r -> r.getKey().stage().equals(stage))
                    .map(Map.Entry::getValue)
                    .toList();
            if (routes.isEmpty()) continue;
            var forms = entry.forms.stream()
                    .filter(f -> stage.equals(MaterialAtlas.stage(f.prefix())))
                    .toList();
            var icons = forms.stream()
                    .filter(f -> MaterialAtlas.STAGES.contains(f.prefix()))
                    .sorted(Comparator.comparingInt(f -> MaterialAtlas.STAGES.indexOf(f.prefix())))
                    .toList();
            if (icons.isEmpty()) icons = forms.stream().limit(1).toList();
            var title = stage.equals("ore") && icons.size() > 1
                    ? MaterialAtlas.label(
                            icons.stream().anyMatch(f -> f.prefix().equals("oreDense")) ? "ore_inputs" : "ore_and_raw")
                    : icons.get(0).stack().getHoverName();
            stageRow(icons, title, routes);
        }
        var finish = entry.routes.entrySet().stream()
                .filter(r -> r.getKey().stage().equals(OreRoute.GRINDING))
                .map(Map.Entry::getValue)
                .toList();
        if (!finish.isEmpty()) {
            var feeds = new LinkedHashSet<String>();
            for (var route : finish)
                for (var branch : route.branches.values())
                    for (var input : branch.inputs.keySet()) feeds.add(MaterialAtlas.stage(input.prefix()));
            var icons = new ArrayList<Form>();
            for (var stage : MaterialAtlas.STAGES) {
                if (!feeds.contains(stage)) continue;
                entry.forms.stream()
                        .filter(f -> stage.equals(MaterialAtlas.stage(f.prefix())))
                        .min(Comparator.comparing(f -> !f.prefix().equals(stage)))
                        .ifPresent(icons::add);
            }
            lines.add(new Line(3, height, RIGHT - 1, height + 1));
            height += 4;
            stageRow(icons, MaterialAtlas.label("grinding"), finish);
        }
    }

    private void stageRow(List<Form> forms, Component title, List<OreRoute> routes) {
        int x = 3;
        for (var form : forms) {
            if (x + SLOT > RIGHT) {
                x = 3;
                height += SLOT;
            }
            cells.add(new Cell(x, height, SLOT, form.icon(), null));
            x += SLOT;
        }
        captions.add(new Caption(title, x + 3, height + 4, RIGHT - x - 3));
        height += SLOT + 1;
        int trunk = height - 1;
        for (var route : routes) {
            int center = height + SLOT / 2;
            lines.add(new Line(6, trunk, 7, center + 1));
            lines.add(new Line(6, center, 11, center + 1));
            boolean firstBranch = true;
            for (var branch : route.branches.values()) {
                processBranch(route, branch, forms, firstBranch);
                firstBranch = false;
            }
            trunk = center;
        }
        height += 4;
    }

    private void processBranch(OreRoute route, OreRoute.Branch branch, List<Form> feeds, boolean showMachines) {
        int center = height + SLOT / 2;
        int x = 12;
        if (!route.machines.isEmpty()) {
            if (showMachines) {
                boolean firstMachine = true;
                for (var machine : route.machines.values()) {
                    if (!firstMachine) x += 1;
                    firstMachine = false;
                    cells.add(new Cell(
                            x, height + 1, 14, Icon.of(machine.workstation()), machine, CellKind.MACHINE, List.of()));
                    x += 14;
                }
            } else {
                x += route.machines.size() * 14 + route.machines.size() - 1;
            }
        }
        if (!branch.reagent.isEmpty()) {
            symbols.add(new Symbol(x + 3, center, true));
            x += SYMBOL_GAP;
            cells.add(new Cell(x, height, SLOT, branch.reagent, branch.recipe));
            x += SLOT;
        }
        symbols.add(new Symbol(x + 2, center, false));
        x += SYMBOL_GAP;
        var outputs = branch.orderedOutputs();
        int columns = Math.max(1, (RIGHT - x) / SLOT);
        for (int i = 0; i < outputs.size(); i++) {
            var output = outputs.get(i);
            cells.add(new Cell(
                    x + i % columns * SLOT,
                    height + i / columns * SLOT,
                    SLOT,
                    output.icon,
                    output.recipe,
                    CellKind.ITEM,
                    sourceNotes(branch, output, feeds)));
        }
        height += (outputs.size() + columns - 1) / columns * SLOT + 2;
    }

    /** Keep source restrictions on the ingredient they describe, including differing yields in ore host variants. */
    private List<Component> sourceNotes(OreRoute.Branch branch, OreRoute.Output output, List<Form> feeds) {
        var notes = new ArrayList<Component>();
        if (output.role == OreRoute.Role.BYPRODUCT) notes.add(MaterialAtlas.label("byproduct"));
        boolean tinyOnly = output.sources.keySet().stream()
                .allMatch(input -> !OreRoute.whole(input.prefix()).equals(input.prefix()));
        boolean allFeeds = feeds.stream()
                .allMatch(feed -> output.sources.keySet().stream()
                        .anyMatch(input -> OreRoute.whole(input.prefix()).equals(OreRoute.whole(feed.prefix()))));
        if (allFeeds && !tinyOnly && branch.inputs.equals(output.sources)) return notes;
        notes.add(MaterialAtlas.label("input_source"));
        var machines = new LinkedHashMap<gregtech.engine.recipe.RecipeMap, List<Component>>();
        for (var source : output.sources.entrySet()) {
            var input = source.getKey();
            var name = MaterialAtlas.stage(input.prefix()).equals("ore")
                    ? MaterialAtlas.label("source." + input.prefix())
                    : page.entry().forms.stream()
                            .filter(f -> f.prefix().equals(input.prefix()))
                            .findFirst()
                            .orElseThrow()
                            .stack()
                            .getHoverName();
            if (!source.getValue().equals(branch.inputs.get(input))) name = MaterialAtlas.label("source.some", name);
            machines.computeIfAbsent(input.machine(), ignored -> new ArrayList<>())
                    .add(name);
        }
        machines.forEach((machine, names) -> {
            var line = Component.translatableWithFallback(machine.internalName, machine.displayName)
                    .append(" · ");
            for (int i = 0; i < names.size(); i++) {
                if (i > 0) line.append(" / ");
                line.append(names.get(i));
            }
            notes.add(line);
        });
        return notes;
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
        return cell != null && cell.kind == CellKind.MACHINE ? (MachineRow) cell.preview : null;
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
            symbols.clear();
            height = 0;
            oreChart();
            position(scroll);
        }
        item(g, e.icon(), 2, 3);
        if (hit(mouseX, mouseY) == header) g.fill(2, 3, 18, 19, 0x66ffffff);
        text(g, MaterialAtlas.name(e.material), 23, 1, WIDTH - 24);
        var detail = showsToolStats(page)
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
            for (var symbol : symbols) if (visible(symbol.midY - 2, 5)) drawSymbol(g, symbol);
            for (var t : captions) if (visible(t.y, 10)) text(g, t.text, t.x, t.y, t.width);
            for (var cell : cells) {
                if (visible(cell.y, cell.size)) drawCell(g, cell, cell == selected);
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

    private static void drawSymbol(GuiGraphics g, Symbol symbol) {
        if (symbol.plus) drawPlus(g, symbol.x, symbol.midY, RULE);
        else drawArrow(g, symbol.x, symbol.midY, RULE);
    }

    static void drawPlus(GuiGraphics g, int x, int midY, int color) {
        g.fill(x, midY, x + 5, midY + 1, color);
        g.fill(x + 2, midY - 2, x + 3, midY + 3, color);
    }

    static void drawArrow(GuiGraphics g, int x, int midY, int color) {
        int tip = x + 6;
        g.fill(x, midY, tip + 1, midY + 1, color);
        for (int i = 1; i <= 2; i++) {
            g.fill(tip - i, midY - i, tip - i + 1, midY - i + 1, color);
            g.fill(tip - i, midY + i, tip - i + 1, midY + i + 1, color);
        }
    }

    private static void drawCell(GuiGraphics g, Cell cell, boolean selected) {
        if (cell.kind == CellKind.MACHINE) {
            g.pose().pushPose();
            g.pose().translate(cell.x, cell.y, 0);
            float scale = cell.size / 16f;
            g.pose().scale(scale, scale, 1);
            g.renderItem(cell.icon.item(), 0, 0);
            g.pose().popPose();
        } else if (cell.size != 18) {
            GuiTemplates.sprite("slot/item").panel(g, cell.x, cell.y, cell.size, cell.size);
            g.pose().pushPose();
            g.pose().translate(cell.x + 1, cell.y + 1, 0);
            float scale = (cell.size - 2) / 16f;
            g.pose().scale(scale, scale, 1);
            item(g, cell.icon, 0, 0);
            g.pose().popPose();
        } else {
            slot(g, cell.icon, cell.x, cell.y);
        }
        if (selected) g.fill(cell.x + 1, cell.y + 1, cell.x + cell.size - 1, cell.y + cell.size - 1, 0x66ffffff);
    }

    private static void text(GuiGraphics g, Component t, int x, int y, int width) {
        var font = Minecraft.getInstance().font;
        g.drawString(font, font.substrByWidth(t, width).getString(), x, y, INK, false);
    }

    static void item(GuiGraphics g, Icon target, int x, int y) {
        if (target == null || target.isEmpty()) return;
        if (target.isFluid()) {
            renderFluid(g, target.fluid(), x, y);
            return;
        }
        item(g, target.item(), x, y);
    }

    static void item(GuiGraphics g, ItemStack s, int x, int y) {
        if (s.isEmpty()) return;
        g.renderItem(s, x, y);
        g.renderItemDecorations(Minecraft.getInstance().font, s, x, y);
    }

    static void renderFluid(GuiGraphics g, FluidAmount fluid, int x, int y) {
        ResourceLocation stillTex = ClientFluidVisuals.stillTexture(fluid);
        if (stillTex == null) return;
        TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(stillTex);
        int color = ClientFluidVisuals.tintColor(fluid);
        float r = ((color >> 16) & 0xFF) / 255.0F;
        float gCol = ((color >> 8) & 0xFF) / 255.0F;
        float b = (color & 0xFF) / 255.0F;
        g.blit(x, y, 0, 16, 16, sprite, r, gCol, b, 1.0F);
    }

    static void slot(GuiGraphics g, Icon target, int x, int y) {
        GuiTemplates.sprite("slot/item").draw(g, x, y);
        item(g, target, x + 1, y + 1);
    }

    static void slot(GuiGraphics g, ItemStack s, int x, int y) {
        GuiTemplates.sprite("slot/item").draw(g, x, y);
        item(g, s, x + 1, y + 1);
    }

    public Icon hovered(double x, double y) {
        var cell = hit(x, y);
        return cell == null ? Icon.EMPTY : cell.icon;
    }

    public List<Component> notes(double x, double y) {
        var cell = hit(x, y);
        return cell == null ? List.of() : cell.notes;
    }

    public AtlasRecipeCard card(double x, double y) {
        var cell = hit(x, y);
        if (cell == null || cell.kind != CellKind.ITEM) return null;
        var preview = cell.preview != null ? cell.preview : page.entry().preview(cell.icon);
        if (preview == null) return null;
        if (card == null || card.preview() != preview || cardCell != cell) {
            card = new AtlasRecipeCard(preview, page.kind() == Kind.ORE && cell.preview instanceof MachineRow);
            cardCell = cell;
        }
        return card;
    }
}
