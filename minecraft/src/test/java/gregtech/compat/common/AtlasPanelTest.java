package gregtech.compat.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.api.mod.ModData;
import gregtech.bridge.platform.Mc;
import gregtech.compat.common.MaterialAtlas.Assembly;
import gregtech.compat.common.MaterialAtlas.Entry;
import gregtech.compat.common.MaterialAtlas.Form;
import gregtech.compat.common.MaterialAtlas.Icon;
import gregtech.compat.common.MaterialAtlas.Kind;
import gregtech.compat.common.MaterialAtlas.Page;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.recipe.ToolAssemblyCatalog;
import gregtech.content.tool.GunRules;
import gregtech.content.tool.MaterialToolEnchantments;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.GTToolType;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for Material Atlas ranged/ammo enchantments, autosmelt annotation, and bullet base damage. */
class AtlasPanelTest {
    @BeforeAll
    static void init() {
        VanillaTestBootstrap.ensureBootstrapped();
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another test class in this JVM already bound loader presence.
        }
        MaterialPrefixes.bootstrap();
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
    }

    @Test
    void rangedAndAmmoEnchantmentsRenderOnlyWhenSupportedAndExcludeFishingAndArmor() {
        GTMaterial steeleaf = GTMaterialRegistry.get("Steeleaf");
        GTMaterial steel = GTMaterialRegistry.get("Steel");
        var steelEntry = new Entry(steel, Map.of(), Icon.of(new ItemStack(Items.IRON_INGOT)));
        var entry = new Entry(steeleaf, Map.of(steel.resolve(), steelEntry), Icon.EMPTY);
        entry.tools.add(manualTool(GTToolType.PICKAXE));
        entry.tools.add(manualTool(GTToolType.SWORD));
        entry.tools.add(manualTool(GTToolType.PISTOL));
        entry.forms.add(new Form("bulletGtSmall", Icon.EMPTY));

        assertTrue(AtlasPanel.showsRangedEnchantments(entry));
        assertTrue(AtlasPanel.showsAmmoEnchantments(entry));

        var panel = new AtlasPanel(new Page(Kind.MATERIAL, entry), 200, row -> {}, () -> {});
        assertEquals(AtlasPanel.MaterialTab.ATLAS, panel.activeTab());
        assertTrue(panel.showsTabButtons());
        assertTrue(hasKey(panel.captionTexts(), "gt6ce.atlas.forms"));
        assertTrue(hasKey(panel.captionTexts(), "gt6ce.atlas.tools"));
        assertFalse(hasKey(panel.captionTexts(), "gt6ce.atlas.tool_enchantments"));

        // Header subtitle always displays chemical formula rather than overwriting it with tool stats.
        assertEquals(
                steeleaf.getTooltipChemical(),
                AtlasPanel.headerSubtitle(new Page(Kind.MATERIAL, entry)).getString());

        // Hovering and clicking the corner tab buttons switches cleanly between Atlas and Material Data.
        assertTrue(hasKey(panel.controlTooltip(145, 5), "gt6ce.atlas.tab.atlas"));
        assertTrue(hasKey(panel.controlTooltip(162, 5), "gt6ce.atlas.tab.data"));
        assertTrue(panel.clickControl(162, 5));
        assertEquals(AtlasPanel.MaterialTab.DATA, panel.activeTab());
        // Scrolling on Material Data (even without a scrollbar or over the header) consumes wheel input so
        // EMI/JEI does not flip/rebuild the page and bounce back to Atlas.
        assertTrue(panel.wheel(5, -1));
        assertTrue(panel.wheel(60, -1));
        assertEquals(AtlasPanel.MaterialTab.DATA, panel.activeTab());

        // Mixed composition fixture: Steel (index 0, resolvable icon) is hoverable; Magic (index 1, virtual)
        // renders as the sole placeholder slot and is not hit-testable.
        assertEquals(1, panel.placeholderCellCount());
        int colWidth = (AtlasPanel.WIDTH - 8 - 4) / 2;
        int firstSlotY = AtlasPanel.TOP + 2 + 11 + 4;
        assertEquals(Items.IRON_INGOT, panel.hovered(3 + 4, firstSlotY).item().getItem());
        assertTrue(panel.hovered(3 + colWidth + 4, firstSlotY).isEmpty());

        var captions = panel.captionTexts();
        assertTrue(hasKey(captions, "gt6ce.atlas.composition_entry"));
        assertTrue(hasKey(captions, "gt6ce.atlas.tool_stats_compact"));
        assertTrue(hasKey(captions, "gt6ce.atlas.enchantments"));
        assertTrue(hasKey(captions, "gt6ce.atlas.enchant_cat.tool"));
        assertTrue(hasKey(captions, "gt6ce.atlas.enchant_cat.weapon"));
        assertTrue(hasKey(captions, "gt6ce.atlas.enchant_cat.ranged"));
        assertTrue(hasKey(captions, "gt6ce.atlas.enchant_cat.ammo"));

        // Steeleaf has Infinity 2 + Power 3 for Ranged, and Looting 4 + Sharpness 3 for Small bullet.
        assertTrue(hasEnchantmentLine(captions, "gt6ce.atlas.enchant_level", "enchantment.minecraft.infinity", 2));
        assertTrue(hasEnchantmentLine(captions, "gt6ce.atlas.enchant_level", "enchantment.minecraft.power", 3));
        assertTrue(hasEnchantmentLine(captions, "gt6ce.atlas.enchant_level", "enchantment.minecraft.looting", 4));
        assertTrue(hasEnchantmentLine(captions, "gt6ce.atlas.enchant_level", "enchantment.minecraft.sharpness", 3));

        // Fishing (luck_of_the_sea) and Armors (protection) remain data-only and must not appear.
        assertFalse(hasKey(captions, "enchantment.minecraft.luck_of_the_sea"));
        assertFalse(hasKey(captions, "enchantment.minecraft.protection"));

        // Switching back to Atlas restores the item-grid view.
        assertTrue(panel.clickControl(145, 5));
        assertEquals(AtlasPanel.MaterialTab.ATLAS, panel.activeTab());
        assertTrue(hasKey(panel.captionTexts(), "gt6ce.atlas.forms"));
        assertFalse(hasKey(panel.captionTexts(), "gt6ce.atlas.enchantments"));

        // Without ranged tools or ammo forms, neither section renders on the Data tab.
        var meleeOnly = new Entry(steeleaf);
        meleeOnly.tools.add(manualTool(GTToolType.SWORD));
        assertFalse(AtlasPanel.showsRangedEnchantments(meleeOnly));
        assertFalse(AtlasPanel.showsAmmoEnchantments(meleeOnly));
        var meleePanel = new AtlasPanel(new Page(Kind.MATERIAL, meleeOnly), 200, row -> {}, () -> {});
        meleePanel.selectTab(AtlasPanel.MaterialTab.DATA);
        var meleeCaptions = meleePanel.captionTexts();
        assertFalse(hasKey(meleeCaptions, "gt6ce.atlas.enchant_cat.ranged"));
        assertFalse(hasKey(meleeCaptions, "gt6ce.atlas.enchant_cat.ammo"));
    }

    @Test
    void ammoEnchantmentsMatchCaliberLootingMultiplierAcrossSmallMediumAndLargeBullets() {
        GTMaterial steeleaf = GTMaterialRegistry.get("Steeleaf");

        // Shared rule matches MaterialEnchantmentStacks.applyAmmo: looting scales 1x / 2x / 3x, sharpness stays 3.
        assertEquals(
                4,
                MaterialToolEnchantments.ammunition(steeleaf, "bulletGtSmall").get("looting"));
        assertEquals(
                8,
                MaterialToolEnchantments.ammunition(steeleaf, "bulletGtMedium").get("looting"));
        assertEquals(
                12,
                MaterialToolEnchantments.ammunition(steeleaf, "bulletGtLarge").get("looting"));
        assertEquals(
                3,
                MaterialToolEnchantments.ammunition(steeleaf, "bulletGtSmall").get("sharpness"));
        assertEquals(
                3,
                MaterialToolEnchantments.ammunition(steeleaf, "bulletGtMedium").get("sharpness"));
        assertEquals(
                3,
                MaterialToolEnchantments.ammunition(steeleaf, "bulletGtLarge").get("sharpness"));

        for (var tc : List.of(
                Map.entry("bulletGtSmall", 4), Map.entry("bulletGtMedium", 8), Map.entry("bulletGtLarge", 12))) {
            var single = new Entry(steeleaf);
            single.forms.add(new Form(tc.getKey(), Icon.EMPTY));
            var panel = new AtlasPanel(new Page(Kind.MATERIAL, single), 200, row -> {}, () -> {});
            panel.selectTab(AtlasPanel.MaterialTab.DATA);
            var captions = panel.captionTexts();
            assertTrue(
                    hasEnchantmentLine(
                            captions, "gt6ce.atlas.enchant_level", "enchantment.minecraft.looting", tc.getValue()),
                    "Expected looting " + tc.getValue() + " for " + tc.getKey());
            assertTrue(
                    hasEnchantmentLine(captions, "gt6ce.atlas.enchant_level", "enchantment.minecraft.sharpness", 3),
                    "Expected sharpness 3 for " + tc.getKey());
        }

        // All three calibers present: looting lists 4/8/12 while sharpness remains a single level 3.
        var allCalibers = new Entry(steeleaf);
        allCalibers.forms.add(new Form("bulletGtSmall", Icon.EMPTY));
        allCalibers.forms.add(new Form("bulletGtMedium", Icon.EMPTY));
        allCalibers.forms.add(new Form("bulletGtLarge", Icon.EMPTY));
        var allPanel = new AtlasPanel(new Page(Kind.MATERIAL, allCalibers), 200, row -> {}, () -> {});
        allPanel.selectTab(AtlasPanel.MaterialTab.DATA);
        var ammoRow = allPanel.captionTexts().stream()
                .filter(c -> containsKey(c, "gt6ce.atlas.enchant_cat.ammo"))
                .findFirst()
                .orElseThrow();
        assertTrue(containsKey(ammoRow, "gt6ce.atlas.enchant_level_sep"));
        assertTrue(containsKey(ammoRow, "enchantment.level.4"));
        assertTrue(containsKey(ammoRow, "enchantment.level.8"));
        assertTrue(containsKey(ammoRow, "enchantment.level.12"));
        assertTrue(hasEnchantmentLine(
                List.of(ammoRow), "gt6ce.atlas.enchant_level", "enchantment.minecraft.sharpness", 3));
    }

    @Test
    void wrappedEnchantmentTooltipRemapsDarkPanelInkToHighContrastColors() {
        var splitter = new net.minecraft.client.StringSplitter((codePoint, style) -> 6.0F);
        GTMaterial steeleaf = GTMaterialRegistry.get("Steeleaf");
        var entry = new Entry(steeleaf);
        entry.tools.add(manualTool(GTToolType.SWORD));
        var panel = new AtlasPanel(new Page(Kind.MATERIAL, entry), 200, row -> {}, () -> {});
        panel.selectTab(AtlasPanel.MaterialTab.DATA);
        var weaponRow = panel.captionTexts().stream()
                .filter(c -> containsKey(c, "gt6ce.atlas.enchant_cat.weapon"))
                .findFirst()
                .orElseThrow();

        var wrapped = AtlasPanel.wrapTooltip(splitter, weaponRow, 40);
        assertFalse(wrapped.isEmpty());
        var colors = new ArrayList<Integer>();
        for (var line : wrapped) collectTextColors(line, colors);
        assertFalse(colors.isEmpty());
        assertFalse(colors.contains(0x555555), "Dark panel MUTED_INK must not bleed into dark tooltip");
        assertFalse(colors.contains(0x3b1f7a), "Dark panel ENCHANT_INK must not bleed into dark tooltip");
        assertTrue(colors.contains(0xaaaaaa) || colors.contains(0xc4a7ff));
    }

    @Test
    void fireAspectAtLeastThreeAnnotatesAutoSmeltOnlyOnToolEnchantments() {
        assertTrue(AtlasPanel.isAutosmeltToolEnchantment("fire_aspect", 3, true));
        assertTrue(AtlasPanel.isAutosmeltToolEnchantment("minecraft:fire_aspect", 4, true));
        assertFalse(AtlasPanel.isAutosmeltToolEnchantment("fire_aspect", 2, true));
        assertFalse(AtlasPanel.isAutosmeltToolEnchantment("fire_aspect", 3, false));
        assertFalse(AtlasPanel.isAutosmeltToolEnchantment("flame", 3, true));

        GTMaterial fiery = GTMaterialRegistry.get("FierySteel");
        var entry = new Entry(fiery);
        entry.tools.add(manualTool(GTToolType.PICKAXE));
        entry.tools.add(manualTool(GTToolType.SWORD));
        entry.tools.add(manualTool(GTToolType.RIFLE));
        entry.forms.add(new Form("arrowGtWood", Icon.EMPTY));

        var panel = new AtlasPanel(new Page(Kind.MATERIAL, entry), 200, row -> {}, () -> {});
        panel.selectTab(AtlasPanel.MaterialTab.DATA);
        var captions = panel.captionTexts();
        // Tool enchantments gets autosmelt annotation; weapon and ammo fire_aspect 3 use normal enchant_level.
        assertEquals(
                1,
                countEnchantmentLines(
                        captions, "gt6ce.atlas.enchant_autosmelt", "enchantment.minecraft.fire_aspect", 3));
        assertEquals(
                2,
                countEnchantmentLines(captions, "gt6ce.atlas.enchant_level", "enchantment.minecraft.fire_aspect", 3));
        assertTrue(hasEnchantmentLine(captions, "gt6ce.atlas.enchant_level", "enchantment.minecraft.flame", 3));
    }

    @Test
    void bulletBaseDamageDisplaysForBulletMaterialsOnlyAndMatchesGunRules() {
        GTMaterial lead = GTMaterialRegistry.get("Lead");
        var leadEntry = new Entry(lead);
        leadEntry.forms.add(new Form("bulletGtSmall", Icon.EMPTY));
        leadEntry.forms.add(new Form("bulletGtMedium", Icon.EMPTY));
        leadEntry.forms.add(new Form("bulletGtLarge", Icon.EMPTY));

        assertTrue(AtlasPanel.showsBulletDamage(leadEntry));
        var leadPanel = new AtlasPanel(new Page(Kind.MATERIAL, leadEntry), 200, row -> {}, () -> {});
        leadPanel.selectTab(AtlasPanel.MaterialTab.DATA);
        var captions = leadPanel.captionTexts();
        assertTrue(hasKey(captions, "gt6ce.atlas.bullet_damage"));

        float small = GunRules.bulletBaseDamage(GunRules.of("pistol"), lead);
        float medium = GunRules.bulletBaseDamage(GunRules.of("carbine"), lead);
        float large = GunRules.bulletBaseDamage(GunRules.of("rifle"), lead);
        assertTrue(hasBulletDamageLine(captions, "gt6ce.atlas.bullet_damage.small", small));
        assertTrue(hasBulletDamageLine(captions, "gt6ce.atlas.bullet_damage.medium", medium));
        assertTrue(hasBulletDamageLine(captions, "gt6ce.atlas.bullet_damage.large", large));

        // Arrows alone and Empty casings must not display bullet base damage.
        var arrowOnly = new Entry(lead);
        arrowOnly.forms.add(new Form("arrowGtWood", Icon.EMPTY));
        assertFalse(AtlasPanel.showsBulletDamage(arrowOnly));

        var empty = new Entry(GTMaterialRegistry.get("Empty"));
        empty.forms.add(new Form("bulletGtSmall", Icon.EMPTY));
        assertFalse(AtlasPanel.showsBulletDamage(empty));
        assertFalse(AtlasPanel.showsAmmoEnchantments(empty));
    }

    @Test
    void longFormulaAndCaptionsEllipsizeAndExposeWrappedFullTooltipOnHover() {
        var splitter = new net.minecraft.client.StringSplitter((codePoint, style) -> 6.0F);
        GTMaterial garnetSand = GTMaterialRegistry.get("GarnetSand");
        var entry = new Entry(garnetSand);
        entry.forms.add(new Form("dust", Icon.EMPTY));
        var panel = new AtlasPanel(new Page(Kind.MATERIAL, entry), 200, row -> {}, () -> {});

        var formula = AtlasPanel.headerSubtitle(new Page(Kind.MATERIAL, entry));
        assertTrue(AtlasPanel.isTruncated(splitter, formula, 114));
        var clipped = AtlasPanel.ellipsize(splitter, formula, 114).getString();
        assertTrue(clipped.endsWith("..."));
        assertTrue(clipped.length() < formula.getString().length());

        // Hovering the truncated header chemical formula yields multi-line wrapped full text.
        var tooltip = panel.controlTooltip(40, 15, splitter);
        assertTrue(tooltip.size() > 1);
        var rejoined = new StringBuilder();
        for (var line : tooltip) rejoined.append(line.getString());
        assertEquals(formula.getString(), rejoined.toString());

        // Short text is not ellipsized and produces no redundant tooltip.
        var shortText = Component.literal("Fe");
        assertFalse(AtlasPanel.isTruncated(splitter, shortText, 114));
        assertEquals("Fe", AtlasPanel.ellipsize(splitter, shortText, 114).getString());
    }

    @Test
    void materialMetadataGatingDistinguishesNonToolIgniterOnlyAndFullToolMaterials() {
        // Non-tool crystal (Redstone): no tool stats, handle material, or enchantments.
        var redstoneEntry = new Entry(GTMaterialRegistry.get("Redstone"));
        var redstonePage = new Page(Kind.MATERIAL, redstoneEntry);
        assertFalse(AtlasPanel.showsToolStats(redstonePage));
        assertFalse(AtlasPanel.showsHandleMaterial(redstoneEntry));
        assertFalse(AtlasPanel.showsEnchantments(redstoneEntry, true));
        assertFalse(AtlasPanel.showsEnchantments(redstoneEntry, false));

        // Igniter-only materials (e.g. Pyrite, Phosphorus): flint-and-tinder does not unlock tool stats,
        // handle material, or weapon enchantments.
        for (String name : List.of("Pyrite", "Hematite", "Phosphorus", "Phosphorite", "Apatite", "Arsenic")) {
            var igniterEntry = new Entry(GTMaterialRegistry.get(name));
            igniterEntry.tools.add(manualTool(GTToolType.FLINT_AND_TINDER));
            var igniterPage = new Page(Kind.MATERIAL, igniterEntry);
            assertFalse(AtlasPanel.showsToolStats(igniterPage), name + " must not show tool stats");
            assertFalse(AtlasPanel.showsHandleMaterial(igniterEntry), name + " must not show handle material");
            assertFalse(AtlasPanel.showsEnchantments(igniterEntry, false), name + " must not show weapon enchants");
        }

        // Full tool materials with head-assembly tools expose tool stats and handle material.
        for (String name : List.of("Steel", "Iron", "Chert", "RedJasper")) {
            var toolEntry = new Entry(GTMaterialRegistry.get(name));
            var headAssemblyInfo = new ToolAssemblyCatalog.ToolAssemblyInfo(
                    GTToolType.PICKAXE, List.of(), ItemStack.EMPTY, true, null);
            toolEntry.tools.add(
                    new Assembly(ItemStack.EMPTY, Mc.gregtechId("test/pickaxe"), headAssemblyInfo, null, List.of()));
            var toolPage = new Page(Kind.MATERIAL, toolEntry);
            assertTrue(AtlasPanel.showsToolStats(toolPage), name + " must show tool stats");
            assertTrue(AtlasPanel.showsHandleMaterial(toolEntry), name + " must show handle material");
        }
    }

    private static Assembly manualTool(GTToolType type) {
        var info = new ToolAssemblyCatalog.ToolAssemblyInfo(type, List.of(), ItemStack.EMPTY, false, null, 0);
        return new Assembly(ItemStack.EMPTY, Mc.gregtechId("test/" + type.id()), info, null, List.of());
    }

    private static boolean hasKey(List<Component> components, String key) {
        for (var component : components) {
            if (containsKey(component, key)) return true;
        }
        return false;
    }

    private static boolean containsKey(Component component, String key) {
        if (component.getContents() instanceof TranslatableContents tc) {
            if (tc.getKey().equals(key)) return true;
            for (Object arg : tc.getArgs()) {
                if (arg instanceof Component child && containsKey(child, key)) return true;
            }
        }
        for (var sibling : component.getSiblings()) {
            if (containsKey(sibling, key)) return true;
        }
        return false;
    }

    private static boolean hasEnchantmentLine(
            List<Component> captions, String templateKey, String enchantLangKey, int level) {
        return countEnchantmentLines(captions, templateKey, enchantLangKey, level) > 0;
    }

    private static long countEnchantmentLines(
            List<Component> captions, String templateKey, String enchantLangKey, int level) {
        long count = 0;
        for (var caption : captions) {
            count += countEnchantmentMatches(caption, templateKey, enchantLangKey, level);
        }
        return count;
    }

    private static long countEnchantmentMatches(
            Component component, String templateKey, String enchantLangKey, int level) {
        long count = 0;
        if (component.getContents() instanceof TranslatableContents tc) {
            if (tc.getKey().equals(templateKey)
                    && tc.getArgs().length == 2
                    && tc.getArgs()[0] instanceof Component name
                    && name.getContents() instanceof TranslatableContents nameTc
                    && nameTc.getKey().equals(enchantLangKey)
                    && tc.getArgs()[1] instanceof Component levelComp
                    && levelComp.getContents() instanceof TranslatableContents levelTc
                    && levelTc.getKey().equals("enchantment.level." + level)) {
                count++;
            }
            for (Object arg : tc.getArgs()) {
                if (arg instanceof Component child) {
                    count += countEnchantmentMatches(child, templateKey, enchantLangKey, level);
                }
            }
        }
        for (var sibling : component.getSiblings()) {
            count += countEnchantmentMatches(sibling, templateKey, enchantLangKey, level);
        }
        return count;
    }

    private static boolean hasBulletDamageLine(List<Component> captions, String key, float damage) {
        String expectedHearts = String.format(Locale.ROOT, "%.1f", damage / 2.0F);
        return captions.stream()
                .anyMatch(c -> c.getContents() instanceof TranslatableContents tc
                        && tc.getKey().equals(key)
                        && tc.getArgs().length == 1
                        && expectedHearts.equals(tc.getArgs()[0]));
    }

    private static void collectTextColors(Component component, List<Integer> out) {
        var color = component.getStyle().getColor();
        if (color != null) out.add(color.getValue() & 0xffffff);
        for (var sibling : component.getSiblings()) collectTextColors(sibling, out);
    }
}
