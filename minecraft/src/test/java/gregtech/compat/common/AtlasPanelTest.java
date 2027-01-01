package gregtech.compat.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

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
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.GTToolType;
import java.util.List;
import java.util.Locale;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.util.flag.FeatureFlagLoader;
*///?} else {
import net.minecraftforge.network.NetworkHooks;
//?}

/** Unit tests for Material Atlas ranged/ammo enchantments, autosmelt annotation, and bullet base damage. */
class AtlasPanelTest {
    private static volatile boolean bootstrapped;

    @BeforeAll
    static void init() {
        if (!bootstrapped) {
            synchronized (AtlasPanelTest.class) {
                if (!bootstrapped) {
                    SharedConstants.tryDetectVersion();
//? if >=1.21.1 {
                    /*try (var ignored = mockStatic(FeatureFlagLoader.class)) {
                        Bootstrap.bootStrap();
                    }
*///?} else {
                    try (var ignored = mockStatic(NetworkHooks.class)) {
                        Bootstrap.bootStrap();
                    }
//?}
                    bootstrapped = true;
                }
            }
        }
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
        var entry = new Entry(steeleaf);
        entry.tools.add(manualTool(GTToolType.PICKAXE));
        entry.tools.add(manualTool(GTToolType.SWORD));
        entry.tools.add(manualTool(GTToolType.PISTOL));
        entry.forms.add(new Form("bulletGtSmall", Icon.EMPTY));

        assertTrue(AtlasPanel.showsRangedEnchantments(entry));
        assertTrue(AtlasPanel.showsAmmoEnchantments(entry));

        var captions = new AtlasPanel(new Page(Kind.MATERIAL, entry), 200, row -> {}, () -> {}).captionTexts();
        assertTrue(hasKey(captions, "gt6ce.atlas.tool_enchantments"));
        assertTrue(hasKey(captions, "gt6ce.atlas.weapon_enchantments"));
        assertTrue(hasKey(captions, "gt6ce.atlas.ranged_enchantments"));
        assertTrue(hasKey(captions, "gt6ce.atlas.ammo_enchantments"));

        // Steeleaf has Infinity 2 + Power 3 for Ranged, and Looting 4 + Sharpness 3 for Ammo (not Weapons' Looting 2).
        assertTrue(hasEnchantmentLine(captions, "gt6ce.atlas.enchant_level", "enchantment.minecraft.infinity", 2));
        assertTrue(hasEnchantmentLine(captions, "gt6ce.atlas.enchant_level", "enchantment.minecraft.power", 3));
        assertTrue(hasEnchantmentLine(captions, "gt6ce.atlas.enchant_level", "enchantment.minecraft.looting", 4));
        assertTrue(hasEnchantmentLine(captions, "gt6ce.atlas.enchant_level", "enchantment.minecraft.sharpness", 3));

        // Fishing (luck_of_the_sea) and Armors (protection) remain data-only and must not appear.
        assertFalse(hasKey(captions, "enchantment.minecraft.luck_of_the_sea"));
        assertFalse(hasKey(captions, "enchantment.minecraft.protection"));

        // Without ranged tools or ammo forms, neither section renders.
        var meleeOnly = new Entry(steeleaf);
        meleeOnly.tools.add(manualTool(GTToolType.SWORD));
        assertFalse(AtlasPanel.showsRangedEnchantments(meleeOnly));
        assertFalse(AtlasPanel.showsAmmoEnchantments(meleeOnly));
        var meleeCaptions =
                new AtlasPanel(new Page(Kind.MATERIAL, meleeOnly), 200, row -> {}, () -> {}).captionTexts();
        assertFalse(hasKey(meleeCaptions, "gt6ce.atlas.ranged_enchantments"));
        assertFalse(hasKey(meleeCaptions, "gt6ce.atlas.ammo_enchantments"));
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

        var captions = new AtlasPanel(new Page(Kind.MATERIAL, entry), 200, row -> {}, () -> {}).captionTexts();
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
        var captions = new AtlasPanel(new Page(Kind.MATERIAL, leadEntry), 200, row -> {}, () -> {}).captionTexts();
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
        return captions.stream()
                .filter(c -> c.getContents() instanceof TranslatableContents tc
                        && tc.getKey().equals(templateKey)
                        && tc.getArgs().length == 2
                        && tc.getArgs()[0] instanceof Component name
                        && name.getContents() instanceof TranslatableContents nameTc
                        && nameTc.getKey().equals(enchantLangKey)
                        && Integer.valueOf(level).equals(tc.getArgs()[1]))
                .count();
    }

    private static boolean hasBulletDamageLine(List<Component> captions, String key, float damage) {
        String expectedDamage = String.format(Locale.ROOT, "%.1f", damage);
        String expectedHearts = String.format(Locale.ROOT, "%.1f", damage / 2.0F);
        return captions.stream()
                .anyMatch(c -> c.getContents() instanceof TranslatableContents tc
                        && tc.getKey().equals(key)
                        && tc.getArgs().length == 2
                        && expectedDamage.equals(tc.getArgs()[0])
                        && expectedHearts.equals(tc.getArgs()[1]));
    }
}
