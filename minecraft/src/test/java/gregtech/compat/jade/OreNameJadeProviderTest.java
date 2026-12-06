package gregtech.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import gregtech.content.block.OreHostStone;
import gregtech.content.material.MaterialCatalogSupport;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.OreMaterials;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

@ExtendWith(MockitoExtension.class)
class OreNameJadeProviderTest {
    @BeforeAll
    static void initMaterials() {
        MaterialCatalogSupport.ensureInitialized();
    }

    @Mock
    private ITooltip tooltip;

    @Mock
    private BlockAccessor accessor;

    @Mock
    private IPluginConfig config;

    private Language originalLanguage;

    @BeforeEach
    void loadChinese() throws IOException {
        originalLanguage = Language.getInstance();
        var entries = new HashMap<String, String>();
        try (InputStream in = OreNameJadeProviderTest.class.getResourceAsStream("/assets/gt6ce/lang/zh_cn.json")) {
            assertNotNull(in);
            Language.loadFromJson(in, entries::put);
        }
        entries.put("language.code", "zh_cn");
        entries.putAll(Map.of("block.minecraft.stone", "石头"));
        Language.inject(new Language() {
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
        });
    }

    @AfterEach
    void restoreLanguage() {
        Language.inject(originalLanguage);
    }

    @Test
    void oreNameProviderRunsBeforePyriteAndReplacesTitleWithHostPrefix() {
        assertTrue(OreNameJadeProvider.INSTANCE.getDefaultPriority()
                < PyriteOreJadeProvider.INSTANCE.getDefaultPriority());

        Component chromite = OreNameJadeProvider.titleFor(OreMaterials.Chromite, false, OreHostStone.BASALT, true);
        assertNotNull(chromite);
        OreNameJadeProvider.appendTitle(tooltip, chromite);

        verify(tooltip).remove(OreNameJadeProvider.TITLE_KEY);
        var captor = ArgumentCaptor.forClass(Component.class);
        verify(tooltip).add(eq(0), captor.capture(), eq(OreNameJadeProvider.TITLE_KEY));
        assertEquals("玄武岩铬铁矿石", captor.getValue().getString());
        assertEquals(
                ChatFormatting.WHITE.getColor(),
                captor.getValue().getStyle().getColor().getValue());

        Component smallRedstone = OreNameJadeProvider.titleFor(Materials.Redstone, true, OreHostStone.BASALT, true);
        assertNotNull(smallRedstone);
        assertEquals("玄武岩贫瘠红石矿石", smallRedstone.getString());
    }

    @Test
    void pyriteYieldsToDisguiseProviderAndKeepsHostPrefixOnNonStoneHosts() {
        Component oreProviderResult =
                OreNameJadeProvider.titleFor(OreMaterials.Pyrite, false, OreHostStone.BASALT, true);
        assertNull(oreProviderResult);
        OreNameJadeProvider.appendTitle(tooltip, oreProviderResult);
        verifyNoInteractions(tooltip);

        Component stoneDisguise =
                PyriteOreJadeProvider.disguiseName(OreMaterials.Pyrite, false, OreHostStone.STONE, true);
        assertNotNull(stoneDisguise);
        assertEquals("金矿石", stoneDisguise.getString());

        Component basaltDisguise =
                PyriteOreJadeProvider.disguiseName(OreMaterials.Pyrite, false, OreHostStone.BASALT, true);
        assertNotNull(basaltDisguise);
        assertEquals("玄武岩金矿石", basaltDisguise.getString());
        PyriteOreJadeProvider.appendTitle(tooltip, basaltDisguise);
        verify(tooltip).remove(OreNameJadeProvider.TITLE_KEY);

        Component basaltSmallDisguise =
                PyriteOreJadeProvider.disguiseName(OreMaterials.Pyrite, true, OreHostStone.BASALT, true);
        assertNotNull(basaltSmallDisguise);
        assertEquals("玄武岩贫瘠金矿石", basaltSmallDisguise.getString());
    }

    @Test
    void nullBlockStateLeavesTooltipUntouched() {
        OreNameJadeProvider.INSTANCE.appendTooltip(tooltip, accessor, config);
        PyriteOreJadeProvider.INSTANCE.appendTooltip(tooltip, accessor, config);
        verifyNoInteractions(tooltip);
    }

    @Test
    void jadeConfigTranslationsExistInBothLocales() throws IOException {
        String key = "config.jade.plugin_"
                + OreNameJadeProvider.INSTANCE.getUid().getNamespace()
                + "."
                + OreNameJadeProvider.INSTANCE.getUid().getPath();
        assertEquals("config.jade.plugin_gt6ce.ore_name", key);
        for (String resource : new String[] {"/assets/gt6ce/lang/en_us.json", "/assets/gt6ce/lang/zh_cn.json"}) {
            var entries = new HashMap<String, String>();
            try (InputStream in = OreNameJadeProviderTest.class.getResourceAsStream(resource)) {
                assertNotNull(in, resource);
                Language.loadFromJson(in, entries::put);
            }
            assertTrue(entries.containsKey(key), "Missing Jade config translation " + key + " in " + resource);
        }
    }
}
