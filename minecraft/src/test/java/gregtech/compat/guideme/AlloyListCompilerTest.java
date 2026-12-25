package gregtech.compat.guideme;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.GTMaterial;
import gregtech.api.mod.ModData;
import gregtech.content.book.GuideBookCatalog;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.material.generated.CompoundMaterials;
import gregtech.engine.material.GTMaterialRegistry;
import guideme.document.LytRect;
import guideme.document.block.LytBlock;
import guideme.document.block.LytNode;
import guideme.layout.FontMetrics;
import guideme.layout.LayoutContext;
import guideme.render.RenderContext;
import guideme.style.ResolvedTextStyle;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class AlloyListCompilerTest {
    private static final List<String> REQUIRED_LANG_KEYS = List.of(
            "guideme.gt6ce.alloy.air_blast",
            "guideme.gt6ce.alloy.amount",
            "guideme.gt6ce.alloy.boiling",
            "guideme.gt6ce.alloy.components",
            "guideme.gt6ce.alloy.melting",
            "guideme.gt6ce.alloy.part",
            "guideme.gt6ce.alloy.phase.gas",
            "guideme.gt6ce.alloy.phase.liquid",
            "guideme.gt6ce.alloy.route_count");

    private static final FontMetrics FIXED_FONT_METRICS = new FontMetrics() {
        @Override
        public float getAdvance(int codePoint, ResolvedTextStyle style) {
            float base = codePoint > 0x2E7F ? 9.0f : 6.0f;
            return base * style.fontScale();
        }

        @Override
        public int getLineHeight(ResolvedTextStyle style) {
            return Math.max(9, Math.round(9 * style.fontScale()));
        }
    };

    @BeforeAll
    static void initMaterials() {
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
    void alloyTranslationKeysExistInEnZhAndJaLocales() throws IOException {
        for (String resource : new String[] {
            "/assets/gt6ce/lang/en_us.json", "/assets/gt6ce/lang/zh_cn.json", "/assets/gt6ce/lang/ja_jp.json"
        }) {
            Map<String, String> entries = loadLang(resource);
            for (String key : REQUIRED_LANG_KEYS) {
                String value = entries.get(key);
                assertNotNull(value, "Missing key " + key + " in " + resource);
                assertFalse(value.isBlank(), "Blank key " + key + " in " + resource);
            }
        }
    }

    @Test
    void fluidTooltipLinesCoverAirBlastAndLavaInEnglishAndChinese() throws IOException {
        withLocale("/assets/gt6ce/lang/en_us.json", () -> {
            List<Component> airLines = AlloyListCompiler.fluidTooltipLines(CompoundMaterials.Air, true, true);
            List<String> airText = airLines.stream().map(Component::getString).toList();
            assertEquals("Air", airText.get(0));
            assertTrue(airText.stream().anyMatch(s -> s.contains("State: Gas")));
            assertTrue(airText.stream().anyMatch(s -> s.contains("Melting: 100 K") && s.contains("Boiling: 200 K")));
            assertTrue(airText.stream().anyMatch(s -> s.contains("Engine") && s.contains("KU")));

            List<Component> airNoFormula = AlloyListCompiler.fluidTooltipLines(CompoundMaterials.Air, true, false);
            assertEquals(airLines.size() - 1, airNoFormula.size());

            List<Component> lavaLines = AlloyListCompiler.fluidTooltipLines(CompoundMaterials.Lava, false, true);
            List<String> lavaText = lavaLines.stream().map(Component::getString).toList();
            assertEquals("Lava", lavaText.get(0));
            assertTrue(lavaText.stream().anyMatch(s -> s.contains("State: Liquid")));
            assertTrue(lavaText.stream().anyMatch(s -> s.contains("Melting: 1300 K") && s.contains("Boiling: 4000 K")));
            assertTrue(lavaText.stream().noneMatch(s -> s.contains("Engine")));
        });

        withLocale("/assets/gt6ce/lang/zh_cn.json", () -> {
            List<String> airText = AlloyListCompiler.fluidTooltipLines(CompoundMaterials.Air, true, true).stream()
                    .map(Component::getString)
                    .toList();
            assertEquals("空气", airText.get(0));
            assertTrue(airText.stream().anyMatch(s -> s.contains("状态：气体")));
            assertTrue(airText.stream().anyMatch(s -> s.contains("熔点：100 K") && s.contains("沸点：200 K")));
            assertTrue(airText.stream().anyMatch(s -> s.contains("引擎") && s.contains("KU")));

            List<String> lavaText = AlloyListCompiler.fluidTooltipLines(CompoundMaterials.Lava, false, true).stream()
                    .map(Component::getString)
                    .toList();
            assertEquals("岩浆", lavaText.get(0));
            assertTrue(lavaText.stream().anyMatch(s -> s.contains("状态：液体")));
            assertTrue(lavaText.stream().noneMatch(s -> s.contains("引擎")));
        });
    }

    @Test
    void wrappingFlowBoxAndAlloyCardLayOutCleanlyAcrossNarrowAndWideWidths() throws IOException {
        var flow = new AlloyRecipeCard.WrappingFlowBox(6, 4);
        var a = new FixedBlock(90, 18);
        var b = new FixedBlock(90, 22);
        var c = new FixedBlock(90, 18);
        flow.append(a);
        flow.append(b);
        flow.append(c);

        var ctx = new LayoutContext(FIXED_FONT_METRICS);
        LytRect wideRect = flow.layout(ctx, 10, 20, 320);
        assertTrue(wideRect.width() <= 320);
        assertEquals(22, wideRect.height());
        assertEquals(22, a.getBounds().y()); // 20 + (22 - 18) / 2
        assertEquals(20, b.getBounds().y());

        LytRect narrowRect = flow.layout(ctx, 10, 20, 190);
        assertTrue(narrowRect.width() <= 190);
        assertTrue(narrowRect.height() >= 44);
        assertNoSiblingOverlap(List.of(a, b, c));

        List<GuideBookCatalog.AlloyGroup> allGroups = GuideBookCatalog.groupedAlloyReactions();
        assertFalse(allGroups.isEmpty());

        for (String locale : new String[] {"/assets/gt6ce/lang/en_us.json", "/assets/gt6ce/lang/zh_cn.json"}) {
            withLocale(locale, () -> {
                for (GuideBookCatalog.AlloyGroup group : allGroups) {
                    var card = new AlloyRecipeCard(group, AlloyListCompilerTest::stubVisual);
                    LytRect wideCard = card.layout(new LayoutContext(FIXED_FONT_METRICS), 0, 0, 420);
                    assertEquals(
                            420,
                            wideCard.width(),
                            "Wide width mismatch for " + group.alloy().getName());
                    assertNoFlowOverlapInTree(card, 420);

                    LytRect narrowCard = card.layout(new LayoutContext(FIXED_FONT_METRICS), 0, 0, 180);
                    assertEquals(
                            180,
                            narrowCard.width(),
                            "Narrow width mismatch for " + group.alloy().getName());
                    assertTrue(narrowCard.height() >= wideCard.height());
                    assertNoFlowOverlapInTree(card, 180);
                    assertAllChipsHaveTooltips(card);
                }
            });
        }
    }

    private static AlloyRecipeCard.MaterialVisual stubVisual(GTMaterial material) {
        return new AlloyRecipeCard.ColorVisual(
                material.resolve().getColor(), AlloyListCompiler.fluidTooltipLines(material, false, true));
    }

    private static void assertNoFlowOverlapInTree(LytNode node, int maxRight) {
        if (node instanceof AlloyRecipeCard.WrappingFlowBox flow) {
            List<LytBlock> children = flow.getChildren().stream()
                    .filter(LytBlock.class::isInstance)
                    .map(LytBlock.class::cast)
                    .toList();
            assertNoSiblingOverlap(children);
            for (LytBlock child : children) {
                assertTrue(
                        child.getBounds().right() <= maxRight,
                        "Flow child overflowed width " + maxRight + ": " + child.getBounds());
            }
        }
        for (LytNode child : node.getChildren()) {
            assertNoFlowOverlapInTree(child, maxRight);
        }
    }

    private static void assertAllChipsHaveTooltips(LytNode node) {
        if (node instanceof AlloyRecipeCard.ParticipantChip chip) {
            assertTrue(chip.getTooltip(0, 0).isPresent(), "ParticipantChip must expose a hover tooltip");
        }
        for (LytNode child : node.getChildren()) {
            assertAllChipsHaveTooltips(child);
        }
    }

    private static void assertNoSiblingOverlap(List<LytBlock> blocks) {
        for (int i = 0; i < blocks.size(); i++) {
            LytRect a = blocks.get(i).getBounds();
            for (int j = i + 1; j < blocks.size(); j++) {
                LytRect b = blocks.get(j).getBounds();
                boolean separated =
                        a.right() <= b.x() || b.right() <= a.x() || a.bottom() <= b.y() || b.bottom() <= a.y();
                assertTrue(separated, "Sibling blocks overlap: " + a + " vs " + b);
            }
        }
    }

    private static Map<String, String> loadLang(String resource) throws IOException {
        Map<String, String> entries = new HashMap<>();
        try (InputStream in = AlloyListCompilerTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, resource);
            Language.loadFromJson(in, entries::put);
        }
        return entries;
    }

    private static void withLocale(String resource, Runnable action) throws IOException {
        Language previous = Language.getInstance();
        Map<String, String> entries = loadLang(resource);
        Language.inject(new Language() {
            @Override
            public String getOrDefault(String key, String fallback) {
                return entries.getOrDefault(key, fallback);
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
                return sink -> true;
            }
        });
        try {
            action.run();
        } finally {
            Language.inject(previous);
        }
    }

    private static final class FixedBlock extends LytBlock {
        private final int width;
        private final int height;

        private FixedBlock(int width, int height) {
            this.width = width;
            this.height = height;
        }

        @Override
        protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
            return new LytRect(x, y, width, height);
        }

        @Override
        protected void onLayoutMoved(int deltaX, int deltaY) {}

        @Override
        public void renderBatch(RenderContext context, MultiBufferSource buffers) {}

        @Override
        public void render(RenderContext context) {}
    }
}
