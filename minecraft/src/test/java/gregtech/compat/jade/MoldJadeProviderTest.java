package gregtech.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gregtech.client.SmelteryCompanionTooltips;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.engine.machine.crucible.MoldShapes;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** Bootstrap-safe unit tests for {@link MoldJadeProvider} multi-cavity and legacy output formatting. */
@ExtendWith(MockitoExtension.class)
class MoldJadeProviderTest {
    private static final int SINGLE_INGOT = bits(0, 1, 2, 5, 6, 7, 10, 11, 12, 15, 16, 17, 20, 21, 22);
    private static final int SINGLE_BILLET = 0b0_00000_00110_01111_01111_00110;
    private static final int THREE_BOLTS = bits(0, 5, 11, 16, 2, 7);
    private static final int STICK_RING_BOLT = bits(0, 1, 2, 3, 4, 10, 11, 12, 15, 17, 20, 21, 22, 14, 19);
    private static final int INGOT_AND_TWO_BOLTS = SINGLE_INGOT | bits(4, 9, 19, 24);
    private static final int SIX_CELL_FALLBACK = bits(0, 1, 5, 6, 10, 11);

    @Mock
    private ITooltip tooltip;

    @Mock
    private BlockAccessor accessor;

    @Mock
    private IPluginConfig config;

    @BeforeAll
    static void initPrefixes() {
        MaterialPrefixes.bootstrap();
    }

    @Test
    void jadeConfigTranslationsExistInBothLocales() throws IOException {
        String key = "config.jade.plugin_"
                + MoldJadeProvider.INSTANCE.getUid().getNamespace()
                + "."
                + MoldJadeProvider.INSTANCE.getUid().getPath();
        assertEquals("config.jade.plugin_gt6ce.mold", key);
        for (String resource : new String[] {"/assets/gt6ce/lang/en_us.json", "/assets/gt6ce/lang/zh_cn.json"}) {
            Map<String, String> entries = loadLocale(resource);
            assertTrue(entries.containsKey(key), "Missing Jade config translation " + key + " in " + resource);
        }
    }

    @Test
    void formatsSingleRepeatedMixedAndFallbackPlansInChinese() throws IOException {
        withLocale("/assets/gt6ce/lang/zh_cn.json", () -> {
            assertEquals("模具产物：锭", formattedPlan(SINGLE_INGOT));
            assertEquals("模具产物：方坯", formattedPlan(SINGLE_BILLET));
            assertEquals("模具产物：3× 螺栓", formattedPlan(THREE_BOLTS));
            assertEquals("模具产物：锭 + 2× 螺栓", formattedPlan(INGOT_AND_TWO_BOLTS));
            assertEquals("模具产物：6× 粒", formattedPlan(SIX_CELL_FALLBACK));
        });
    }

    @Test
    void formatsSingleRepeatedMixedAndFallbackPlansInEnglish() throws IOException {
        withLocale("/assets/gt6ce/lang/en_us.json", () -> {
            assertEquals("Mold output: Ingots", formattedPlan(SINGLE_INGOT));
            assertEquals("Mold output: Billet", formattedPlan(SINGLE_BILLET));
            assertEquals("Mold output: 3× Bolts", formattedPlan(THREE_BOLTS));
            assertEquals("Mold output: Ingots + 2× Bolts", formattedPlan(INGOT_AND_TWO_BOLTS));
            assertEquals("Mold output: 6× Nuggets", formattedPlan(SIX_CELL_FALLBACK));
        });
    }

    @Test
    void fallsBackToLegacySingleOutputTagInBothLocales() throws IOException {
        CompoundTag legacy = new CompoundTag();
        legacy.putString(MoldJadeProvider.NBT_MOLD_OUTPUT, "Ingot");
        legacy.putString(MoldJadeProvider.NBT_MOLD_OUTPUT + "_key", "itemGroup.gt6ce.ingot");

        withLocale("/assets/gt6ce/lang/zh_cn.json", () -> {
            Component rendered = MoldJadeProvider.formatMoldOutputs(legacy);
            assertNotNull(rendered);
            assertEquals("模具产物：锭", rendered.getString());
        });
        withLocale("/assets/gt6ce/lang/en_us.json", () -> {
            Component rendered = MoldJadeProvider.formatMoldOutputs(legacy);
            assertNotNull(rendered);
            assertEquals("Mold output: Ingots", rendered.getString());
        });
    }

    @Test
    void allMoldShapesNuggetAndBlockSolidHaveLocalizedNamesInBothLocales() throws IOException {
        Map<String, String> en = loadLocale("/assets/gt6ce/lang/en_us.json");
        Map<String, String> zh = loadLocale("/assets/gt6ce/lang/zh_cn.json");

        Set<MoldShapes.Recipe> recipes =
                new LinkedHashSet<>(MoldShapes.recipes().values());
        recipes.add(new MoldShapes.Recipe(MaterialPrefix.nugget, false));
        recipes.add(new MoldShapes.Recipe(null, true));

        for (MoldShapes.Recipe recipe : recipes) {
            String key = SmelteryCompanionTooltips.shapeTranslationKey(recipe);
            String rawPrefix = MoldShapes.sourcePrefixName(recipe);
            String enName = en.get(key);
            String zhName = zh.get(key);
            assertNotNull(enName, "Missing en_us translation " + key + " for " + rawPrefix);
            assertNotNull(zhName, "Missing zh_cn translation " + key + " for " + rawPrefix);
            assertFalse(enName.isBlank(), "Blank en_us translation " + key);
            assertFalse(zhName.isBlank(), "Blank zh_cn translation " + key);
            assertNotEquals(rawPrefix, zhName, "Untranslated zh_cn key " + key + " equals raw prefix " + rawPrefix);
            assertNotEquals(enName, zhName, "zh_cn translation " + key + " still matches English " + enName);

            ListTag jadeEntries = MoldJadeProvider.writeMoldOutputs(
                    new MoldShapes.CastingPlan(List.of(new MoldShapes.Entry(recipe, 1)), false, 1L));
            assertEquals(key, jadeEntries.getCompound(0).getString("key"));
        }
    }

    @Test
    void formatsMoldAndBasinItemTooltipsWithLocalizedNamesAndUnitSpacing() throws IOException {
        withLocale("/assets/gt6ce/lang/zh_cn.json", () -> {
            assertEquals(
                    "这个模具生产 杆/棍 + 环 + 螺栓 (0.875 单位)",
                    SmelteryCompanionTooltips.formatMoldSummary(MoldShapes.plan(STICK_RING_BOLT))
                            .getString());
            assertEquals(
                    "这个模具生产 3× 螺栓 (0.375 单位)",
                    SmelteryCompanionTooltips.formatMoldSummary(MoldShapes.plan(THREE_BOLTS))
                            .getString());
            assertEquals(
                    "这个模具生产 方坯 (0.666 单位)",
                    SmelteryCompanionTooltips.formatMoldSummary(MoldShapes.plan(SINGLE_BILLET))
                            .getString());
            assertEquals(
                    "这个模具生产 铸造金属块",
                    SmelteryCompanionTooltips.formatBasinSummary().getString());
        });
        withLocale("/assets/gt6ce/lang/en_us.json", () -> {
            assertEquals(
                    "This Mold produces Sticks/Rods + Rings + Bolts (0.875 Units)",
                    SmelteryCompanionTooltips.formatMoldSummary(MoldShapes.plan(STICK_RING_BOLT))
                            .getString());
            assertEquals(
                    "This Mold produces 3× Bolts (0.375 Units)",
                    SmelteryCompanionTooltips.formatMoldSummary(MoldShapes.plan(THREE_BOLTS))
                            .getString());
            assertEquals(
                    "This Mold produces Billet (0.666 Units)",
                    SmelteryCompanionTooltips.formatMoldSummary(MoldShapes.plan(SINGLE_BILLET))
                            .getString());
            assertEquals(
                    "This Mold produces Blocks of Cast Metal",
                    SmelteryCompanionTooltips.formatBasinSummary().getString());
        });
    }

    @Test
    void emptyDataProducesNoMoldOutputOrTooltipLines() {
        assertNull(MoldJadeProvider.formatMoldOutputs(new CompoundTag()));
        when(accessor.getServerData()).thenReturn(new CompoundTag());
        MoldJadeProvider.INSTANCE.appendTooltip(tooltip, accessor, config);
        verifyNoInteractions(tooltip);
    }

    private static String formattedPlan(int shape) {
        CompoundTag data = new CompoundTag();
        data.put(MoldJadeProvider.NBT_MOLD_OUTPUTS, MoldJadeProvider.writeMoldOutputs(MoldShapes.plan(shape)));
        Component rendered = MoldJadeProvider.formatMoldOutputs(data);
        assertNotNull(rendered);
        return rendered.getString();
    }

    private static int bits(int... indices) {
        int mask = 0;
        for (int index : indices) {
            mask |= 1 << index;
        }
        return mask;
    }

    private static Map<String, String> loadLocale(String resource) throws IOException {
        Map<String, String> entries = new HashMap<>();
        try (InputStream in = MoldJadeProviderTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, resource);
            Language.loadFromJson(in, entries::put);
        }
        return entries;
    }

    private static void withLocale(String resource, Runnable action) throws IOException {
        Map<String, String> entries = loadLocale(resource);
        Language previous = Language.getInstance();
        Language.inject(new Language() {
            @Override
            public String getOrDefault(String key, String defaultValue) {
                return entries.getOrDefault(key, defaultValue);
            }

            @Override
            public boolean has(String key) {
                return entries.containsKey(key);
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
        try {
            action.run();
        } finally {
            Language.inject(previous);
        }
    }
}
