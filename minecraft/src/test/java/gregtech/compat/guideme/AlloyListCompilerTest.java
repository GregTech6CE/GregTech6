package gregtech.compat.guideme;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.GTMaterial;
import gregtech.api.mod.ModData;
import gregtech.content.book.AlloyGuidePlan;
import gregtech.content.book.GuideBookCatalog;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.material.generated.CompoundMaterials;
import gregtech.content.material.generated.ElementMaterials;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialPresentation;
import guideme.document.LytRect;
import guideme.document.block.LytBlock;
import guideme.document.block.LytNode;
import guideme.document.block.LytParagraph;
import guideme.document.flow.LytFlowContent;
import guideme.document.flow.LytFlowSpan;
import guideme.document.flow.LytFlowText;
import guideme.document.interaction.TextTooltip;
import guideme.layout.FontMetrics;
import guideme.layout.LayoutContext;
import guideme.render.RenderContext;
import guideme.style.ResolvedTextStyle;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class AlloyListCompilerTest {
    private static final Set<String> EXPECTED_ALLOY_LANG_KEYS = Set.of(
            "guideme.gt6ce.alloy.air_blast",
            "guideme.gt6ce.alloy.boiling",
            "guideme.gt6ce.alloy.melting",
            "guideme.gt6ce.alloy.min_temp",
            "guideme.gt6ce.alloy.phase.gas",
            "guideme.gt6ce.alloy.phase.liquid");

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

    private static final StringSplitter FIXED_SPLITTER =
            new StringSplitter((codePoint, style) -> codePoint > 0x2E7F ? 9.0f : 6.0f);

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
    void alloyTranslationKeysMatchExactActiveSetInEnZhAndJaLocales() throws IOException {
        for (String resource : new String[] {
            "/assets/gt6ce/lang/en_us.json", "/assets/gt6ce/lang/zh_cn.json", "/assets/gt6ce/lang/ja_jp.json"
        }) {
            Map<String, String> entries = loadLang(resource);
            Set<String> actualAlloyKeys = entries.keySet().stream()
                    .filter(key -> key.startsWith("guideme.gt6ce.alloy."))
                    .collect(Collectors.toSet());
            assertEquals(EXPECTED_ALLOY_LANG_KEYS, actualAlloyKeys, "Unexpected alloy lang key set in " + resource);
            for (String key : EXPECTED_ALLOY_LANG_KEYS) {
                String value = entries.get(key);
                assertNotNull(value, "Missing key " + key + " in " + resource);
                assertFalse(value.isBlank(), "Blank key " + key + " in " + resource);
            }
        }
    }

    @Test
    void fluidAndFallbackTooltipsCoverAirBlastLavaAndOmitPhaseForColorFallback() throws IOException {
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

            // ColorVisual fallback must omit any liquid/gas state assertion.
            List<String> fallbackText = AlloyListCompiler.fallbackTooltipLines(CompoundMaterials.Bronze, true).stream()
                    .map(Component::getString)
                    .toList();
            assertEquals("Bronze", fallbackText.get(0));
            assertTrue(fallbackText.stream().noneMatch(s -> s.contains("State:")));
            assertTrue(fallbackText.stream().anyMatch(s -> s.contains("Melting:") && s.contains("Boiling:")));
        });

        withLocale("/assets/gt6ce/lang/zh_cn.json", () -> {
            List<String> airText = AlloyListCompiler.fluidTooltipLines(CompoundMaterials.Air, true, true).stream()
                    .map(Component::getString)
                    .toList();
            assertEquals("空气", airText.get(0));
            assertTrue(airText.stream().anyMatch(s -> s.contains("状态：气体")));
            assertTrue(airText.stream().anyMatch(s -> s.contains("熔点：100 K") && s.contains("沸点：200 K")));
            assertTrue(airText.stream().anyMatch(s -> s.contains("引擎") && s.contains("KU")));

            List<String> fallbackText = AlloyListCompiler.fallbackTooltipLines(CompoundMaterials.Bronze, true).stream()
                    .map(Component::getString)
                    .toList();
            assertTrue(fallbackText.stream().noneMatch(s -> s.contains("状态：")));
        });
    }

    @Test
    void tooltipsWrapWithinNarrowAndStandardWidthBudgetsAndFollowTwoSecondRotation() throws IOException {
        int narrowBudget = AlloyListCompiler.tooltipMaxWidth(320);
        int standardBudget = AlloyListCompiler.tooltipMaxWidth(640);
        assertEquals(136, narrowBudget, "320px GUI tooltip budget must reserve 24px cursor margin");
        assertEquals(180, standardBudget, "Standard tooltip budget must cap at 180px");
        assertEquals(180, AlloyListCompiler.tooltipMaxWidth(0));
        assertEquals(120, AlloyListCompiler.tooltipMaxWidth(240));

        Map<String, GuideBookCatalog.AlloyGroup> groupsByName = new HashMap<>();
        for (GuideBookCatalog.AlloyGroup group : GuideBookCatalog.groupedAlloyReactions()) {
            groupsByName.put(group.alloy().getName(), group);
        }

        for (String locale : new String[] {
            "/assets/gt6ce/lang/en_us.json", "/assets/gt6ce/lang/zh_cn.json", "/assets/gt6ce/lang/ja_jp.json"
        }) {
            withLocale(locale, () -> {
                // English, Chinese & Japanese Steel/Air blast tooltips must wrap cleanly within narrow (320px GUI)
                // and standard (640px GUI) budgets with reasonable total line count.
                List<Component> rawAir = AlloyListCompiler.fluidTooltipLines(CompoundMaterials.Air, true, true);
                for (int budget : new int[] {narrowBudget, standardBudget}) {
                    List<Component> wrappedAir = GuideMeTooltips.wrapTooltipLines(rawAir, FIXED_SPLITTER, budget);
                    assertTrue(
                            wrappedAir.size() > rawAir.size(),
                            "Air tooltip should wrap across multiple lines at budget " + budget + " (" + locale + ")");
                    assertTrue(
                            wrappedAir.size() <= 10,
                            "Wrapped Air tooltip height should stay compact: " + wrappedAir.size());
                    assertTooltipWidthBudget(wrappedAir, budget, "Air (" + locale + ")");
                    // Every wrapped segment of the air-blast hint preserves its AQUA color style.
                    long aquaLines = wrappedAir.stream()
                            .filter(line -> hasColor(line, ChatFormatting.AQUA))
                            .count();
                    assertTrue(aquaLines >= 2, "Wrapped air-blast line should preserve AQUA color across lines");
                }

                // Dynamic chemicalFormulas toggle on a single compiled card (no page recompile):
                AtomicBoolean formulasEnabled = new AtomicBoolean(true);
                var steelCard = new AlloyRecipeCard(
                        groupsByName.get("Steel"),
                        AlloyListCompilerTest::stubVisual,
                        formulasEnabled::get,
                        lines -> GuideMeTooltips.wrapTooltipLines(lines, FIXED_SPLITTER, narrowBudget));
                AlloyRecipeCard.ParticipantChip airChip = collectChips(steelCard).stream()
                        .filter(chip -> chip.materials().equals(List.of(CompoundMaterials.Air)))
                        .findFirst()
                        .orElseThrow();
                List<Component> withFormula = airChip.resolvedTooltipLines().orElseThrow();
                assertTooltipWidthBudget(withFormula, narrowBudget, "Steel Air chip (" + locale + ")");
                String airFormula = CompoundMaterials.Air.getResolvedTooltipChemical();
                assertTrue(withFormula.stream().anyMatch(c -> c.getString().contains(airFormula)));

                formulasEnabled.set(false);
                List<Component> withoutFormula = airChip.resolvedTooltipLines().orElseThrow();
                assertTrue(withoutFormula.stream().noneMatch(c -> c.getString().contains(airFormula)));

                // Merged substitute chip hover follows the 2-second visual rotation and evaluates chemicalFormulas
                // dynamically for whichever substitute visual is currently displayed:
                formulasEnabled.set(true);
                AtomicLong clock = new AtomicLong(0L);
                var sterlingCard = new AlloyRecipeCard(
                        groupsByName.get("SterlingSilver"),
                        AlloyListCompilerTest::stubVisual,
                        formulasEnabled::get,
                        lines -> GuideMeTooltips.wrapTooltipLines(lines, FIXED_SPLITTER, narrowBudget),
                        clock::get);
                AlloyRecipeCard.ParticipantChip mergedCopperChip = collectChips(sterlingCard).stream()
                        .filter(chip -> chip.materials().size() > 1)
                        .findFirst()
                        .orElseThrow();
                GTMaterial firstMat = mergedCopperChip.materials().get(0);
                GTMaterial secondMat = mergedCopperChip.materials().get(1);
                String firstName = MaterialPresentation.name(firstMat).getString();
                String secondName = MaterialPresentation.name(secondMat).getString();
                assertNotEquals(firstName, secondName);

                clock.set(0L);
                assertEquals(stubVisual(firstMat), mergedCopperChip.activeVisual());
                assertTrue(mergedCopperChip.getTooltip(0, 0).orElseThrow() instanceof TextTooltip);
                List<Component> index0WithFormula =
                        mergedCopperChip.resolvedTooltipLines().orElseThrow();
                assertTooltipWidthBudget(index0WithFormula, narrowBudget, "SterlingSilver index 0 (" + locale + ")");
                assertEquals(firstName, index0WithFormula.get(0).getString());
                assertTrue(
                        index0WithFormula.stream().anyMatch(c -> c.getString().equals("Cu")));

                formulasEnabled.set(false);
                List<Component> index0NoFormula =
                        mergedCopperChip.resolvedTooltipLines().orElseThrow();
                assertEquals(firstName, index0NoFormula.get(0).getString());
                assertTrue(index0NoFormula.stream().noneMatch(c -> c.getString().equals("Cu")));

                formulasEnabled.set(true);
                clock.set(2_000_000_000L);
                assertEquals(stubVisual(secondMat), mergedCopperChip.activeVisual());
                assertTrue(mergedCopperChip.getTooltip(0, 0).orElseThrow() instanceof TextTooltip);
                List<Component> index1WithFormula =
                        mergedCopperChip.resolvedTooltipLines().orElseThrow();
                assertTooltipWidthBudget(index1WithFormula, narrowBudget, "SterlingSilver index 1 (" + locale + ")");
                assertEquals(secondName, index1WithFormula.get(0).getString());
                assertTrue(
                        index1WithFormula.stream().anyMatch(c -> c.getString().equals("Cu")));

                clock.set(4_000_000_000L);
                assertEquals(stubVisual(firstMat), mergedCopperChip.activeVisual());
                assertEquals(
                        firstName,
                        mergedCopperChip
                                .resolvedTooltipLines()
                                .orElseThrow()
                                .get(0)
                                .getString());
            });
        }

        // Mixed-type merged slot (FluidVisual + ColorVisual) swaps between full fluid and fallback tooltips.
        withLocale("/assets/gt6ce/lang/en_us.json", () -> {
            AtomicLong clock = new AtomicLong(0L);
            AtomicBoolean formulasEnabled = new AtomicBoolean(true);
            var mixedChip = new AlloyRecipeCard.ParticipantChip(
                    List.of(stubVisual(CompoundMaterials.Air), stubVisual(ElementMaterials.Copper)),
                    List.of(CompoundMaterials.Air, ElementMaterials.Copper),
                    1L,
                    new LytParagraph(),
                    formulasEnabled::get,
                    lines -> GuideMeTooltips.wrapTooltipLines(lines, FIXED_SPLITTER, narrowBudget),
                    clock::get);

            List<String> airSlot = mixedChip.resolvedTooltipLines().orElseThrow().stream()
                    .map(Component::getString)
                    .toList();
            assertEquals("Air", airSlot.get(0));
            assertTrue(airSlot.stream().anyMatch(s -> s.contains("State: Gas")));
            assertTrue(airSlot.stream().anyMatch(s -> s.contains("Engine")));

            clock.set(2_000_000_000L);
            List<String> copperSlot = mixedChip.resolvedTooltipLines().orElseThrow().stream()
                    .map(Component::getString)
                    .toList();
            assertEquals("Copper", copperSlot.get(0));
            assertTrue(copperSlot.stream().noneMatch(s -> s.contains("State:")));
            assertTrue(copperSlot.stream().noneMatch(s -> s.contains("Engine")));
        });
    }

    @Test
    void alloyCardsRenderSlotCountsMergedRoutesTemperaturesAndWrapCleanly() throws IOException {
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

        // Slot cycling must stay non-negative even when System.nanoTime() originates below zero.
        for (long sample : new long[] {Long.MIN_VALUE, -4_000_000_000L, -2_000_000_000L, -1L, 0L, 2_000_000_000L}) {
            int idx = AlloyRecipeCard.MaterialSlotIcon.cycleIndex(sample, 3);
            assertTrue(idx >= 0 && idx < 3, "Out-of-range cycle index " + idx + " for nanoTime=" + sample);
        }
        assertEquals(0, AlloyRecipeCard.MaterialSlotIcon.cycleIndex(Long.MIN_VALUE, 1));

        List<GuideBookCatalog.AlloyGroup> allGroups = GuideBookCatalog.groupedAlloyReactions();
        assertFalse(allGroups.isEmpty());
        int narrowBudget = AlloyListCompiler.tooltipMaxWidth(320);

        for (String locale : new String[] {
            "/assets/gt6ce/lang/en_us.json", "/assets/gt6ce/lang/zh_cn.json", "/assets/gt6ce/lang/ja_jp.json"
        }) {
            withLocale(locale, () -> {
                for (GuideBookCatalog.AlloyGroup group : allGroups) {
                    var card = new AlloyRecipeCard(
                            group,
                            AlloyListCompilerTest::stubVisual,
                            () -> true,
                            lines -> GuideMeTooltips.wrapTooltipLines(lines, FIXED_SPLITTER, narrowBudget));
                    assertEquals(AlloyGuidePlan.mergeRoutes(group.routes()), card.displayRoutes());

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

                    List<AlloyRecipeCard.ParticipantChip> chips = collectChips(card);
                    assertFalse(chips.isEmpty());
                    // Header chip has no count badge; every route participant chip carries its positive ratio/yield.
                    assertEquals(0L, chips.get(0).badgeCount(), "Header icon must not render a count badge");
                    for (int i = 1; i < chips.size(); i++) {
                        assertTrue(chips.get(i).badgeCount() >= 1L, "Route chip must carry a positive count badge");
                    }
                    for (AlloyRecipeCard.ParticipantChip chip : chips) {
                        assertTrue(chip.getTooltip(0, 0).isPresent(), "ParticipantChip must expose a hover tooltip");
                        chip.resolvedTooltipLines()
                                .ifPresent(lines -> assertTooltipWidthBudget(
                                        lines, narrowBudget, group.alloy().getName() + " (" + locale + ")"));
                    }

                    // Rendered card text must never include legacy "%s× " prefix or redundant route count badge.
                    String cardText = collectParagraphText(card);
                    assertFalse(cardText.contains("× "), "Card should not render inline '%s× ' labels: " + cardText);
                    assertFalse(cardText.contains("routes") || cardText.contains("条配方"));

                    String alloyName = group.alloy().getName();
                    if ("Alumite".equals(alloyName)) {
                        assertTrue(cardText.contains("1565 K") && cardText.contains("2011 K"), cardText);
                    } else if ("Constantan".equals(alloyName)) {
                        assertTrue(cardText.contains("1542 K") && cardText.contains("1728 K"), cardText);
                    } else if ("YttriumBariumCuprate".equals(alloyName)) {
                        assertTrue(cardText.contains("1357 K") && cardText.contains("1799 K"), cardText);
                    } else if ("TungstenCarbide".equals(alloyName)) {
                        assertTrue(cardText.contains("3695 K"), cardText);
                    } else if ("Bronze".equals(alloyName)) {
                        assertFalse(
                                cardText.contains("Min.") || cardText.contains("最低"),
                                "Single normal-temp Bronze route should not repeat min_temp: " + cardText);
                    }
                }
            });
        }
    }

    private static AlloyRecipeCard.MaterialVisual stubVisual(GTMaterial material) {
        GTMaterial resolved = material.resolve();
        if (AlloyGuidePlan.isAirBlastMaterial(resolved) || "Lava".equals(resolved.getName())) {
            return new AlloyRecipeCard.FluidVisual(null, resolved, AlloyGuidePlan.isAirBlastMaterial(resolved));
        }
        return new AlloyRecipeCard.ColorVisual(resolved.getColor(), resolved);
    }

    private static void assertTooltipWidthBudget(List<Component> lines, int maxWidth, String label) {
        assertFalse(lines.isEmpty(), "Empty tooltip for " + label);
        for (Component line : lines) {
            float width = FIXED_SPLITTER.stringWidth(line);
            assertTrue(
                    width <= maxWidth + 0.01f,
                    label + " tooltip line exceeded " + maxWidth + "px (" + width + "px): \"" + line.getString()
                            + "\"");
        }
    }

    private static boolean hasColor(Component component, ChatFormatting color) {
        var expected = net.minecraft.network.chat.TextColor.fromLegacyFormat(color);
        if (expected.equals(component.getStyle().getColor())) {
            return true;
        }
        for (Component sibling : component.getSiblings()) {
            if (hasColor(sibling, color)) {
                return true;
            }
        }
        return false;
    }

    private static List<AlloyRecipeCard.ParticipantChip> collectChips(LytNode node) {
        List<AlloyRecipeCard.ParticipantChip> result = new ArrayList<>();
        collectChipsInto(node, result);
        return result;
    }

    private static void collectChipsInto(LytNode node, List<AlloyRecipeCard.ParticipantChip> sink) {
        if (node instanceof AlloyRecipeCard.ParticipantChip chip) {
            sink.add(chip);
        }
        for (LytNode child : node.getChildren()) {
            collectChipsInto(child, sink);
        }
    }

    private static String collectParagraphText(LytNode node) {
        StringBuilder out = new StringBuilder();
        collectParagraphTextInto(node, out);
        return out.toString();
    }

    private static void collectParagraphTextInto(LytNode node, StringBuilder out) {
        if (node instanceof LytParagraph paragraph) {
            for (LytFlowContent content : paragraph.getContent()) {
                appendFlowText(content, out);
            }
            out.append('\n');
        }
        for (LytNode child : node.getChildren()) {
            collectParagraphTextInto(child, out);
        }
    }

    private static void appendFlowText(LytFlowContent content, StringBuilder out) {
        if (content instanceof LytFlowText text) {
            out.append(text.getText());
        } else if (content instanceof LytFlowSpan span) {
            for (LytFlowContent child : span.getChildren()) {
                appendFlowText(child, out);
            }
        }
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
