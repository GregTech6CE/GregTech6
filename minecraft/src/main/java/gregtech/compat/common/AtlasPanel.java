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
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** One viewport and hit map for both viewers. All cells are positioned in document coordinates. */
public final class AtlasPanel {
    public static final int WIDTH = 174, TOP = 24;
    private static final int RIGHT = WIDTH - 8,
            SLOT = 16,
            SYMBOL_GAP = 11,
            INK = 0xff393939,
            MUTED_INK = 0xff555555,
            ENCHANT_INK = 0xff3b1f7a,
            TOOLTIP_INK = 0xffffffff,
            TOOLTIP_MUTED_INK = 0xffaaaaaa,
            TOOLTIP_ENCHANT_INK = 0xffc4a7ff,
            RULE = 0xff888888,
            SUB_RULE = 0xffa0a0a0;
    private static final int TAB_SIZE = 16, TAB_Y = 2, TAB_DATA_X = WIDTH - 17, TAB_ATLAS_X = TAB_DATA_X - TAB_SIZE - 2;
    private static final int TOOLTIP_WRAP_WIDTH = 180;
    private static final String ELLIPSIS = "...";
    private static final List<String> AMMO_FORM_ORDER =
            List.of("arrowGtWood", "arrowGtPlastic", "bulletGtSmall", "bulletGtMedium", "bulletGtLarge");
    private static final Set<String> AMMO_FORMS = Set.copyOf(AMMO_FORM_ORDER);
    private static final Set<String> BULLET_FORMS = Set.of("bulletGtSmall", "bulletGtMedium", "bulletGtLarge");
    private static final String[] MC_HEART_BITMAP = {
        ".BB...BB.",
        "BRRB.BRRB",
        "BRWRBRRRB",
        "BRWRRRRRB",
        "BRRRRRRDB",
        ".BRRRRDB.",
        "..BRRDB..",
        "...BDB...",
        "....B...."
    };
    private final Page page;
    private final Cell header;
    private final MaterialDataSnapshot dataSnapshot;
    private final boolean showsTabButtons;
    private final List<Cell> cells = new ArrayList<>();
    private final List<Caption> captions = new ArrayList<>();
    private final List<Line> lines = new ArrayList<>();
    private final List<Symbol> symbols = new ArrayList<>();
    private final List<HeartBadge> hearts = new ArrayList<>();
    private int height, scroll, recipeRevision;
    private MaterialTab activeTab = MaterialTab.ATLAS;
    private final int bottom;
    private final Consumer<MachineRow> openRecipe;
    private final Runnable openMaterial;
    private AtlasRecipeCard card;
    private Cell cardCell;

    enum MaterialTab {
        ATLAS,
        DATA
    }

    private record CompositionRow(Icon icon, Component label) {}

    private record MaterialDataSnapshot(
            List<CompositionRow> composition,
            boolean hasToolStats,
            gregtech.api.material.GTMaterial handleMaterial,
            List<Component> enchantmentRows,
            List<Component> bulletDamageRows) {
        static final MaterialDataSnapshot EMPTY =
                new MaterialDataSnapshot(List.of(), false, null, List.of(), List.of());

        boolean hasData() {
            return !composition.isEmpty()
                    || hasToolStats
                    || handleMaterial != null
                    || !enchantmentRows.isEmpty()
                    || !bulletDamageRows.isEmpty();
        }
    }

    private record Caption(Component text, int x, int y, int width) {}

    private record HeartBadge(Component text, int x, int y, int width) {}

    private record Line(int x, int y, int right, int bottom, int color) {
        Line(int x, int y, int right, int bottom) {
            this(x, y, right, bottom, RULE);
        }
    }

    private record Symbol(int x, int midY, boolean plus) {}

    private enum CellKind {
        ITEM,
        MACHINE,
        PLACEHOLDER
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
        this.dataSnapshot = page.kind() == Kind.MATERIAL ? buildMaterialData(page.entry()) : MaterialDataSnapshot.EMPTY;
        boolean atlasItems = page.kind() == Kind.MATERIAL && hasAtlasItems(page.entry());
        this.showsTabButtons = atlasItems && dataSnapshot.hasData();
        if (page.kind() == Kind.MATERIAL && !atlasItems && dataSnapshot.hasData()) {
            activeTab = MaterialTab.DATA;
        }
        rebuild();
    }

    private void rebuild() {
        cells.clear();
        captions.clear();
        lines.clear();
        symbols.clear();
        hearts.clear();
        height = 0;
        if (page.kind() == Kind.ORE) oreChart();
        else if (activeTab == MaterialTab.DATA) materialDataChart();
        else materialAtlasChart();
        position(scroll);
    }

    private void section(Component title) {
        captions.add(new Caption(title, 3, height + 2, RIGHT - 5));
        height += 14;
    }

    private void compactSection(Component title) {
        captions.add(new Caption(title.copy().withStyle(Style.EMPTY.withColor(MUTED_INK)), 3, height, RIGHT - 5));
        height += 11;
    }

    private void dataDivider() {
        if (height <= 0) return;
        lines.add(new Line(3, height + 1, RIGHT - 2, height + 2, SUB_RULE));
        height += 5;
    }

    private void grid(List<Icon> icons, List<Assembly> tools) {
        for (int i = 0; i < icons.size(); i++)
            cells.add(new Cell(
                    3 + i % 9 * 18, height + i / 9 * 18, 18, icons.get(i), tools.isEmpty() ? null : tools.get(i)));
        height += (icons.size() + 8) / 9 * 18 + 3;
    }

    private void materialAtlasChart() {
        Entry e = page.entry();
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

    private static MaterialDataSnapshot buildMaterialData(Entry e) {
        var rawComponents = e.material.getCompositionComponents();
        var composition = new ArrayList<CompositionRow>(rawComponents.size());
        for (var part : rawComponents) {
            var ingredient = e.component(part.material());
            var amount = java.math.BigDecimal.valueOf(part.amount())
                    .divide(java.math.BigDecimal.valueOf(GTValues.U), 4, java.math.RoundingMode.HALF_UP)
                    .stripTrailingZeros()
                    .toPlainString();
            var label = MaterialAtlas.label("composition_entry", amount, MaterialAtlas.name(part.material()));
            Icon icon = ingredient != null && !ingredient.icon().isEmpty() ? ingredient.icon() : Icon.EMPTY;
            composition.add(new CompositionRow(icon, label));
        }
        var handle = showsHandleMaterial(e)
                ? gregtech.content.tool.OriginalToolMaterials.requiredHandleMaterial(e.material)
                : null;
        return new MaterialDataSnapshot(
                List.copyOf(composition),
                e.material.hasToolStats(),
                handle,
                collectEnchantmentRows(e),
                bulletDamageRows(e));
    }

    private void materialDataChart() {
        Entry e = page.entry();
        height = 2;
        var components = dataSnapshot.composition();
        if (!components.isEmpty()) {
            compactSection(MaterialAtlas.label("composition"));
            int colWidth = (RIGHT - 4) / 2;
            for (int i = 0; i < components.size(); i++) {
                var part = components.get(i);
                int col = i % 2;
                int row = i / 2;
                int cx = 3 + col * colWidth;
                int cy = height + row * 17;
                if (!part.icon().isEmpty()) {
                    cells.add(new Cell(cx, cy, 16, part.icon(), null));
                } else {
                    cells.add(new Cell(cx, cy, 16, Icon.EMPTY, null, CellKind.PLACEHOLDER, List.of()));
                }
                captions.add(new Caption(part.label(), cx + 18, cy + 4, colWidth - 20));
            }
            height += ((components.size() + 1) / 2) * 17 + 1;
        }
        if (dataSnapshot.hasToolStats() || dataSnapshot.handleMaterial() != null) {
            dataDivider();
            if (dataSnapshot.hasToolStats()) {
                captions.add(new Caption(
                        MaterialAtlas.label(
                                "tool_stats_compact",
                                e.material.getToolQuality(),
                                e.material.getToolSpeed(),
                                e.material.getToolDurability()),
                        3,
                        height,
                        RIGHT - 5));
                height += 11;
            }
            if (dataSnapshot.handleMaterial() != null) {
                captions.add(new Caption(
                        MaterialAtlas.label("handle_material", MaterialAtlas.name(dataSnapshot.handleMaterial())),
                        3,
                        height,
                        RIGHT - 5));
                height += 11;
            }
        }
        var enchantRows = dataSnapshot.enchantmentRows();
        if (!enchantRows.isEmpty()) {
            dataDivider();
            compactSection(MaterialAtlas.label("enchantments"));
            for (var row : enchantRows) {
                captions.add(new Caption(row, 5, height, RIGHT - 7));
                height += 11;
            }
        }
        if (!dataSnapshot.bulletDamageRows().isEmpty()) {
            bulletDamage(dataSnapshot.bulletDamageRows());
        }
    }

    private static List<Component> collectEnchantmentRows(Entry e) {
        var rows = new ArrayList<Component>(4);
        if (showsEnchantments(e, true)) {
            addCompactEnchantmentRow(
                    rows,
                    "tool",
                    gregtech.content.tool.MaterialToolEnchantments.of(true, false, false, e.material),
                    true);
        }
        if (showsEnchantments(e, false)) {
            addCompactEnchantmentRow(
                    rows,
                    "weapon",
                    gregtech.content.tool.MaterialToolEnchantments.of(false, true, false, e.material),
                    false);
        }
        if (showsRangedEnchantments(e)) {
            addCompactEnchantmentRow(
                    rows,
                    "ranged",
                    gregtech.content.tool.MaterialToolEnchantments.of(false, false, true, e.material),
                    false);
        }
        if (showsAmmoEnchantments(e)) {
            addCompactAmmoEnchantmentRow(rows, e);
        }
        return List.copyOf(rows);
    }

    private static void addCompactEnchantmentRow(
            List<Component> rows, String categoryKey, Map<String, Integer> levels, boolean mining) {
        if (levels.isEmpty()) return;
        MutableComponent joined = Component.empty();
        int i = 0;
        for (var level : levels.entrySet()) {
            if (i > 0) joined.append(MaterialAtlas.label("enchant_sep"));
            joined.append(enchantmentCaption(level.getKey(), level.getValue(), mining));
            i++;
        }
        MutableComponent row = MaterialAtlas.label("enchant_cat." + categoryKey)
                .copy()
                .withStyle(Style.EMPTY.withColor(MUTED_INK))
                .append(joined.withStyle(Style.EMPTY.withColor(ENCHANT_INK)));
        rows.add(row);
    }

    private static void addCompactAmmoEnchantmentRow(List<Component> rows, Entry e) {
        var presentPrefixes = presentAmmoPrefixes(e);
        if (presentPrefixes.isEmpty()) return;
        var levelsByEnchant = new LinkedHashMap<String, LinkedHashSet<Integer>>();
        for (String prefix : presentPrefixes) {
            for (var entry : gregtech.content.tool.MaterialToolEnchantments.ammunition(e.material, prefix)
                    .entrySet()) {
                levelsByEnchant
                        .computeIfAbsent(entry.getKey(), ignored -> new LinkedHashSet<>())
                        .add(entry.getValue());
            }
        }
        if (levelsByEnchant.isEmpty()) return;
        MutableComponent joined = Component.empty();
        int i = 0;
        for (var entry : levelsByEnchant.entrySet()) {
            if (i > 0) joined.append(MaterialAtlas.label("enchant_sep"));
            joined.append(multiLevelEnchantmentCaption(entry.getKey(), entry.getValue()));
            i++;
        }
        MutableComponent row = MaterialAtlas.label("enchant_cat.ammo")
                .copy()
                .withStyle(Style.EMPTY.withColor(MUTED_INK))
                .append(joined.withStyle(Style.EMPTY.withColor(ENCHANT_INK)));
        rows.add(row);
    }

    private static List<String> presentAmmoPrefixes(Entry entry) {
        var present = new HashSet<String>();
        for (var form : entry.forms) {
            if (AMMO_FORMS.contains(form.prefix())) present.add(form.prefix());
        }
        if (present.isEmpty()) return List.of();
        var ordered = new ArrayList<String>(present.size());
        for (String prefix : AMMO_FORM_ORDER) {
            if (present.contains(prefix)) ordered.add(prefix);
        }
        return ordered;
    }

    private static Component multiLevelEnchantmentCaption(String enchantmentKey, Set<Integer> levels) {
        if (levels.size() == 1) {
            return enchantmentCaption(enchantmentKey, levels.iterator().next(), false);
        }
        var id = gregtech.bridge.platform.Mc.parseId(gregtech.content.tool.MaterialToolEnchantments.id(enchantmentKey));
        var name = Component.translatable(id.toLanguageKey("enchantment"));
        MutableComponent combinedLevels = Component.empty();
        int i = 0;
        for (int level : levels) {
            if (i > 0) combinedLevels.append(MaterialAtlas.label("enchant_level_sep"));
            combinedLevels.append(enchantmentLevel(level));
            i++;
        }
        return MaterialAtlas.label("enchant_level", name, combinedLevels);
    }

    static boolean hasAtlasItems(Entry entry) {
        return !entry.forms.isEmpty() || !entry.tools.isEmpty() || !entry.products.isEmpty();
    }

    static boolean hasMaterialData(Entry entry) {
        return buildMaterialData(entry).hasData();
    }

    boolean showsTabButtons() {
        return showsTabButtons;
    }

    MaterialTab activeTab() {
        return activeTab;
    }

    void selectTab(MaterialTab tab) {
        if (page.kind() != Kind.MATERIAL || tab == null || tab == activeTab) return;
        activeTab = tab;
        scroll = 0;
        card = null;
        cardCell = null;
        rebuild();
    }

    private MaterialTab hoveredTab(double x, double y) {
        if (!showsTabButtons() || y < TAB_Y || y >= TAB_Y + TAB_SIZE) return null;
        if (x >= TAB_ATLAS_X && x < TAB_ATLAS_X + TAB_SIZE) return MaterialTab.ATLAS;
        if (x >= TAB_DATA_X && x < TAB_DATA_X + TAB_SIZE) return MaterialTab.DATA;
        return null;
    }

    private int headerWidth() {
        return showsTabButtons() ? TAB_ATLAS_X - 25 : WIDTH - 24;
    }

    public List<Component> controlTooltip(double x, double y) {
        var mc = Minecraft.getInstance();
        return controlTooltip(x, y, mc == null || mc.font == null ? null : mc.font.getSplitter());
    }

    List<Component> controlTooltip(double x, double y, StringSplitter splitter) {
        var tab = hoveredTab(x, y);
        if (tab == MaterialTab.ATLAS) return List.of(MaterialAtlas.label("tab.atlas"));
        if (tab == MaterialTab.DATA) return List.of(MaterialAtlas.label("tab.data"));
        if (splitter == null) return List.of();
        int hw = headerWidth();
        if (x >= 23 && x < 23 + hw) {
            if (y >= 1 && y < 11) {
                var title = MaterialAtlas.name(page.entry().material);
                if (isTruncated(splitter, title, hw)) return wrapTooltip(splitter, title, TOOLTIP_WRAP_WIDTH);
            } else if (y >= 12 && y < 22) {
                var subtitle = headerSubtitle(page);
                if (isTruncated(splitter, subtitle, hw)) return wrapTooltip(splitter, subtitle, TOOLTIP_WRAP_WIDTH);
            }
        }
        if (x >= 0 && x < RIGHT && y >= TOP && y < bottom) {
            double localY = y - TOP + scroll;
            for (var c : captions) {
                if (x >= c.x && x < c.x + c.width && localY >= c.y && localY < c.y + 10) {
                    if (isTruncated(splitter, c.text, c.width))
                        return wrapTooltip(splitter, c.text, TOOLTIP_WRAP_WIDTH);
                    break;
                }
            }
        }
        return List.of();
    }

    static boolean isTruncated(StringSplitter splitter, Component text, int maxWidth) {
        return Mth.ceil(splitter.stringWidth(text)) > maxWidth;
    }

    static FormattedText ellipsize(StringSplitter splitter, Component text, int maxWidth) {
        if (!isTruncated(splitter, text, maxWidth)) return text;
        int ellipsisWidth = Mth.ceil(splitter.stringWidth(ELLIPSIS));
        if (maxWidth <= ellipsisWidth) return FormattedText.of(ELLIPSIS);
        return FormattedText.composite(
                splitter.headByWidth(text, maxWidth - ellipsisWidth, Style.EMPTY), FormattedText.of(ELLIPSIS));
    }

    static List<Component> wrapTooltip(StringSplitter splitter, Component text, int maxWidth) {
        var split = splitter.splitLines(text, maxWidth, Style.EMPTY);
        if (split.isEmpty()) return List.of(restyleForDarkTooltip(text));
        var lines = new ArrayList<Component>(split.size());
        for (var part : split) {
            MutableComponent line = Component.empty();
            part.visit(
                    (style, content) -> {
                        line.append(Component.literal(content).withStyle(tooltipStyle(style)));
                        return Optional.empty();
                    },
                    Style.EMPTY);
            lines.add(line);
        }
        return lines;
    }

    private static Component restyleForDarkTooltip(Component text) {
        MutableComponent copy = text.plainCopy().withStyle(tooltipStyle(text.getStyle()));
        for (var sibling : text.getSiblings()) copy.append(restyleForDarkTooltip(sibling));
        return copy;
    }

    private static Style tooltipStyle(Style style) {
        var color = style.getColor();
        if (color == null) return style;
        int rgb = color.getValue() & 0xffffff;
        if (rgb == (MUTED_INK & 0xffffff)) return style.withColor(TOOLTIP_MUTED_INK);
        if (rgb == (ENCHANT_INK & 0xffffff)) return style.withColor(TOOLTIP_ENCHANT_INK);
        if (rgb == (INK & 0xffffff)) return style.withColor(TOOLTIP_INK);
        return style;
    }

    static Component headerSubtitle(Page page) {
        return Component.literal(page.entry().material.getTooltipChemical());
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
        var all = new ArrayList<Component>(captions.size() + hearts.size());
        for (var c : captions) all.add(c.text());
        for (var h : hearts) all.add(h.text());
        return all;
    }

    long placeholderCellCount() {
        return cells.stream().filter(c -> c.kind == CellKind.PLACEHOLDER).count();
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

    static boolean isAutosmeltToolEnchantment(String enchantmentKey, int level, boolean mining) {
        return mining
                && level >= 3
                && "minecraft:fire_aspect".equals(gregtech.content.tool.MaterialToolEnchantments.id(enchantmentKey));
    }

    static Component enchantmentCaption(String enchantmentKey, int level, boolean mining) {
        var id = gregtech.bridge.platform.Mc.parseId(gregtech.content.tool.MaterialToolEnchantments.id(enchantmentKey));
        var name = Component.translatable(id.toLanguageKey("enchantment"));
        Component levelText = enchantmentLevel(level);
        if (isAutosmeltToolEnchantment(enchantmentKey, level, mining)) {
            return MaterialAtlas.label("enchant_autosmelt", name, levelText);
        }
        return MaterialAtlas.label("enchant_level", name, levelText);
    }

    static Component enchantmentLevel(int level) {
        return level >= 1 && level <= 10
                ? Component.translatable("enchantment.level." + level)
                : Component.translatableWithFallback("enchantment.level." + level, Integer.toString(level));
    }

    private void bulletDamage(List<Component> rows) {
        if (rows.isEmpty()) return;
        dataDivider();
        compactSection(MaterialAtlas.label("bullet_damage"));
        int colWidth = (RIGHT - 6) / 3;
        for (int i = 0; i < rows.size(); i++) {
            int col = i % 3;
            int row = i / 3;
            hearts.add(new HeartBadge(rows.get(i), 5 + col * colWidth, height + row * 12, colWidth - 11));
        }
        height += ((rows.size() + 2) / 3) * 12 + 2;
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
        return MaterialAtlas.label("bullet_damage." + caliberKey, String.format(Locale.ROOT, "%.1f", damage / 2.0F));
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
        if (delta == 0) return false;
        if (page.kind() == Kind.MATERIAL && activeTab == MaterialTab.DATA) {
            if (y < 0 || y >= bottom) return false;
            if (limit() > 0) position(scroll - Math.copySign(Math.max(1, Math.abs(delta) * 18), delta));
            return true;
        }
        if (y < TOP || y >= bottom || limit() == 0) return false;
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
        for (var c : cells)
            if (c.kind != CellKind.PLACEHOLDER
                    && x >= c.x
                    && x < c.x + c.size
                    && localY >= c.y
                    && localY < c.y + c.size) return c;
        return null;
    }

    public MachineRow workstationAt(double x, double y) {
        if (page.kind() != Kind.ORE) return null;
        var cell = hit(x, y);
        return cell != null && cell.kind == CellKind.MACHINE ? (MachineRow) cell.preview : null;
    }

    public boolean clickControl(double x, double y) {
        var tab = hoveredTab(x, y);
        if (tab != null) {
            selectTab(tab);
            return true;
        }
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
            rebuild();
        }
        item(g, e.icon(), 2, 3);
        if (hit(mouseX, mouseY) == header) g.fill(2, 3, 18, 19, 0x66ffffff);
        int headerWidth = headerWidth();
        text(g, MaterialAtlas.name(e.material), 23, 1, headerWidth);
        text(g, headerSubtitle(page), 23, 12, headerWidth);
        if (showsTabButtons()) {
            var hovered = hoveredTab(mouseX, mouseY);
            drawTabButton(
                    g,
                    TAB_ATLAS_X,
                    TAB_Y,
                    MaterialTab.ATLAS,
                    activeTab == MaterialTab.ATLAS,
                    hovered == MaterialTab.ATLAS);
            drawTabButton(
                    g, TAB_DATA_X, TAB_Y, MaterialTab.DATA, activeTab == MaterialTab.DATA, hovered == MaterialTab.DATA);
        }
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
                if (visible(line.y, line.bottom - line.y)) g.fill(line.x, line.y, line.right, line.bottom, line.color);
            for (var symbol : symbols) if (visible(symbol.midY - 2, 5)) drawSymbol(g, symbol);
            for (var t : captions) if (visible(t.y, 10)) text(g, t.text, t.x, t.y, t.width);
            for (var badge : hearts) if (visible(badge.y, 10)) drawHeartBadge(g, badge);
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

    private static void drawTabButton(GuiGraphics g, int x, int y, MaterialTab tab, boolean active, boolean hovered) {
        int border = active ? 0xff393939 : 0xff555555;
        int fill = active ? 0xffd2d2d2 : 0xffa4a4a4;
        int hi = active ? 0xffffffff : 0xffcfcfcf;
        int lo = active ? 0xff888888 : 0xff6e6e6e;
        g.fill(x, y, x + TAB_SIZE, y + TAB_SIZE, border);
        g.fill(x + 1, y + 1, x + TAB_SIZE - 1, y + TAB_SIZE - 1, fill);
        g.fill(x + 1, y + 1, x + TAB_SIZE - 1, y + 2, hi);
        g.fill(x + 1, y + 1, x + 2, y + TAB_SIZE - 1, hi);
        g.fill(x + 1, y + TAB_SIZE - 2, x + TAB_SIZE - 1, y + TAB_SIZE - 1, lo);
        g.fill(x + TAB_SIZE - 2, y + 1, x + TAB_SIZE - 1, y + TAB_SIZE - 1, lo);
        var iconStack = new ItemStack(tab == MaterialTab.ATLAS ? Items.CHEST : Items.ENCHANTED_BOOK);
        g.pose().pushPose();
        g.pose().translate(x + 2, y + 2, 0);
        g.pose().scale(12f / 16f, 12f / 16f, 1f);
        g.renderItem(iconStack, 0, 0);
        g.pose().popPose();
        if (hovered) {
            g.fill(x + 1, y + 1, x + TAB_SIZE - 1, y + TAB_SIZE - 1, 0x44ffffff);
        }
    }

    private static void drawHeartBadge(GuiGraphics g, HeartBadge badge) {
        var font = Minecraft.getInstance().font;
        var clipped = font.substrByWidth(badge.text, badge.width);
        g.drawString(font, Language.getInstance().getVisualOrder(clipped), badge.x, badge.y, INK, false);
        int textWidth = font.width(clipped);
        drawMcHeart(g, badge.x + textWidth + 2, badge.y);
    }

    private static void drawMcHeart(GuiGraphics g, int x, int y) {
        for (int row = 0; row < MC_HEART_BITMAP.length; row++) {
            String line = MC_HEART_BITMAP[row];
            for (int col = 0; col < line.length(); col++) {
                int color = switch (line.charAt(col)) {
                    case 'B' -> 0xff000000;
                    case 'R' -> 0xffff1313;
                    case 'D' -> 0xffbb0000;
                    case 'W' -> 0xffffb5b5;
                    default -> 0;
                };
                if (color != 0) g.fill(x + col, y + row, x + col + 1, y + row + 1, color);
            }
        }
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
        } else if (cell.kind == CellKind.PLACEHOLDER) {
            GuiTemplates.sprite("slot/item").panel(g, cell.x, cell.y, cell.size, cell.size);
            var font = Minecraft.getInstance().font;
            int qx = cell.x + (cell.size - font.width("?") + 1) / 2;
            int qy = cell.y + (cell.size - font.lineHeight) / 2 + 1;
            g.drawString(font, "?", qx, qy, INK, false);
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
        g.drawString(
                font, Language.getInstance().getVisualOrder(ellipsize(font.getSplitter(), t, width)), x, y, INK, false);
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
