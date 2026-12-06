package gregtech.content.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import gregtech.api.material.GTMaterial;
import gregtech.content.material.MaterialCatalogSupport;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.OreMaterials;
import gregtech.engine.material.OriginalMaterialNameRules;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OreDisplayNamesTest {
    private Language originalLanguage;

    @BeforeAll
    static void initMaterials() {
        MaterialCatalogSupport.ensureInitialized();
    }

    @BeforeEach
    void saveLanguage() {
        originalLanguage = Language.getInstance();
    }

    @AfterEach
    void restoreLanguage() {
        Language.inject(originalLanguage);
    }

    @Test
    void zhCnPrefersWholeKeysAndComposesMissingHostsAndSmallOres() throws IOException {
        Language.inject(loadLanguage(
                "zh_cn",
                Map.of(
                        "block.minecraft.stone", "石头",
                        "block.minecraft.sandstone", "砂岩",
                        "block.minecraft.gravel", "沙砾")));

        // Plain STONE never carries a rock prefix.
        assertEquals("铁矿石", name(Materials.Iron, false, OreHostStone.STONE));
        assertEquals("贫瘠红石矿石", name(Materials.Redstone, true, OreHostStone.STONE));

        // Existing zh_cn host whole-name keys win over generic composition.
        assertEquals("玄武岩铬铁矿石", name(OreMaterials.Chromite, false, OreHostStone.BASALT));
        assertEquals("铁矿石矿沙", name(Materials.Iron, false, OreHostStone.SAND));
        assertEquals("铁矿石红矿沙", name(Materials.Iron, false, OreHostStone.RED_SAND));
        assertEquals("铁矿石沙砾", name(Materials.Iron, false, OreHostStone.GRAVEL));
        assertEquals("淤泥铁矿石", name(Materials.Iron, false, OreHostStone.MUD));
        assertEquals("基岩铁矿石", name(Materials.Iron, false, OreHostStone.BEDROCK));
        assertEquals("花岗岩铁矿石", name(Materials.Iron, false, OreHostStone.GRANITE));
        assertEquals("花岗岩铁矿石", name(Materials.Iron, false, OreHostStone.GT_GRANITE));

        // Four hosts missing zh_cn oredict keys compose cleanly via block.gt6ce.ore_hosted.
        assertEquals("深板岩铁矿石", name(Materials.Iron, false, OreHostStone.DEEPSLATE));
        assertEquals("凝灰岩明矾石矿石", name(OreMaterials.Alunite, false, OreHostStone.TUFF));
        assertEquals("石膏铁矿石", name(Materials.Iron, false, OreHostStone.GYPSUM));
        assertEquals("盐铁矿石", name(Materials.Iron, false, OreHostStone.SALT));

        // Small ores in non-STONE hosts also carry the host rock/sediment prefix.
        assertEquals("玄武岩贫瘠红石矿石", name(Materials.Redstone, true, OreHostStone.BASALT));
        assertEquals("深板岩贫瘠红石矿石", name(Materials.Redstone, true, OreHostStone.DEEPSLATE));
        assertEquals("红沙贫瘠红石矿石", name(Materials.Redstone, true, OreHostStone.RED_SAND));
    }

    @Test
    void enUsFormatsAllHostsAndDistinguishesRedSand() throws IOException {
        Language.inject(loadLanguage(
                "en_us",
                Map.of(
                        "block.minecraft.stone", "Stone",
                        "block.minecraft.sandstone", "Sandstone",
                        "block.minecraft.gravel", "Gravel")));

        assertEquals("Iron Ore", name(Materials.Iron, false, OreHostStone.STONE));
        assertEquals("Native Gold Ore", name(Materials.Gold, false, OreHostStone.STONE));
        assertEquals("Small Redstone Ore", name(Materials.Redstone, true, OreHostStone.STONE));
        assertEquals("Sand Iron Ore", name(Materials.Iron, false, OreHostStone.SAND));
        assertEquals("Red Sand Iron Ore", name(Materials.Iron, false, OreHostStone.RED_SAND));
        assertEquals("Basalt Chromite Ore", name(OreMaterials.Chromite, false, OreHostStone.BASALT));
        assertEquals("Deepslate Native Gold Ore", name(Materials.Gold, false, OreHostStone.DEEPSLATE));
        assertEquals("Tuff Alunite Ore", name(OreMaterials.Alunite, false, OreHostStone.TUFF));
        assertEquals("Gypsum Iron Ore", name(Materials.Iron, false, OreHostStone.GYPSUM));
        assertEquals("Salt Iron Ore", name(Materials.Iron, false, OreHostStone.SALT));
        assertEquals("Basalt Small Redstone Ore", name(Materials.Redstone, true, OreHostStone.BASALT));
    }

    private static String name(GTMaterial material, boolean small, OreHostStone host) {
        return OreDisplayNames.oreName(material, small, host).getString();
    }

    @Test
    void everyHostHasValidMetadataAndRegisteredEnglishPrefix() {
        assertEquals(33, OreHostStone.values().length);
        for (OreHostStone host : OreHostStone.values()) {
            assertFalse(host.hostTranslationKey().isBlank(), host.id());
            if (host == OreHostStone.STONE) {
                assertNull(host.orePrefix());
            } else {
                assertNotNull(host.orePrefix(), host.id());
                assertNotNull(
                        OriginalMaterialNameRules.name(
                                host.orePrefix(), Materials.Iron, m -> m.getDisplayNameFallback(), false),
                        host.orePrefix());
            }
        }
    }

    static Language loadLanguage(String code, Map<String, String> extras) throws IOException {
        var entries = new HashMap<String, String>();
        try (InputStream in = OreDisplayNamesTest.class.getResourceAsStream("/assets/gt6ce/lang/" + code + ".json")) {
            assertNotNull(in, "Missing lang resource: " + code);
            Language.loadFromJson(in, entries::put);
        }
        entries.put("language.code", code);
        entries.putAll(extras);
        return new Language() {
            @Override
            public String getOrDefault(String id, String fallback) {
                return entries.getOrDefault(id, fallback);
            }

            @Override
            public boolean has(String id) {
                return entries.containsKey(id);
            }

            @Override
            public boolean isDefaultRightToLeft() {
                return false;
            }

            @Override
            public FormattedCharSequence getVisualOrder(FormattedText text) {
                return FormattedCharSequence.EMPTY;
            }
        };
    }
}
