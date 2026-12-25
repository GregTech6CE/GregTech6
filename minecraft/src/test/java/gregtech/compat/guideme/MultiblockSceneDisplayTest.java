package gregtech.compat.guideme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.addon.platform.StructureProblem;
import gregtech.api.multiblock.CellMatch;
import gregtech.api.multiblock.StructureConstraint;
import gregtech.api.multiblock.StructureRole;
import gregtech.content.logistics.LogisticsCoreLayout;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.content.multiblock.MultiblockSceneFilter;
import gregtech.content.multiblock.MultiblockSceneFilter.LayerMode;
import gregtech.content.multiblock.MultiblockSceneFilter.MaterialSummary;
import gregtech.content.multiblock.MultiblockSceneFilter.OptionalGroup;
import gregtech.content.multiblock.SharedFusionStructure;
import gregtech.content.multiblock.SharedLargeMachineLayouts;
import gregtech.content.multiblock.SharedLargeMachineParts;
import gregtech.content.multiblock.SharedMatterFabricatorStructure;
import gregtech.content.multiblock.SpecialStructures;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import gregtech.engine.multiblock.tracking.Aggregate;
import gregtech.engine.multiblock.tracking.CompiledPattern;
import gregtech.engine.multiblock.tracking.StructureConstraints;
import gregtech.engine.multiblock.tracking.StructureDiagnostic;
import gregtech.engine.multiblock.tracking.StructureDisplayNames;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;

/**
 * Bootstrap-safe unit tests for GuideME multiblock dynamic material grouping, localized aggregate constraints,
 * 3D cell hover tooltips, and magnifying glass diagnostic messages across all four affected built-in multiblocks.
 */
class MultiblockSceneDisplayTest {
    private static final String EN_US = "/assets/gt6ce/lang/en_us.json";
    private static final String ZH_CN = "/assets/gt6ce/lang/zh_cn.json";
    private static final String JA_JP = "/assets/gt6ce/lang/ja_jp.json";

    private static final Function<ResourceLocation, Component> TEST_BLOCK_NAMES =
            StructureDisplayNames::blockTranslation;

    private static final List<String> REQUIRED_LANG_KEYS = List.of(
            "gt6ce.structure.diagnostic.predicate.anyfluid_tagged",
            "gt6ce.structure.diagnostic.selection.any",
            "gt6ce.structure.diagnostic.selection.role_only",
            "gt6ce.structure.diagnostic.selection.with_role",
            "guideme.gt6ce.scene.aggregate.exact",
            "guideme.gt6ce.scene.aggregate.max",
            "guideme.gt6ce.scene.aggregate.min",
            "guideme.gt6ce.scene.aggregate.range",
            "guideme.gt6ce.scene.aggregate.same",
            "guideme.gt6ce.scene.materials.fixed",
            "guideme.gt6ce.scene.materials.optional");

    @Test
    void requiredLangKeysExistInAllShippedLocales() throws IOException {
        for (String resource : List.of(EN_US, ZH_CN, JA_JP)) {
            Map<String, String> entries = loadLocale(resource);
            for (String key : REQUIRED_LANG_KEYS) {
                String value = entries.get(key);
                assertNotNull(value, "Missing key " + key + " in " + resource);
                assertFalse(value.isBlank(), "Blank key " + key + " in " + resource);
            }
        }
    }

    @Test
    void logisticsCoreSeparatesDynamicCoreAndLocalizesConstraintsAndDiagnostics() throws IOException {
        List<CompiledPattern.FixedCell> patternCells = SpecialStructures.logisticsCells(Direction.NORTH);
        List<Aggregate> aggregates = StructureConstraints.compile(LogisticsCoreLayout.CONSTRAINTS);

        List<MultiblockSceneFilter.Cell> filterCells = new ArrayList<>();
        filterCells.add(new MultiblockSceneFilter.Cell(0, "gt6ce:logistics_core"));
        for (CompiledPattern.FixedCell cell : patternCells) {
            filterCells.add(toTestFilterCell(cell.dy(), cell.cell()));
        }
        MultiblockSceneFilter filter = MultiblockSceneFilter.of(filterCells);
        MaterialSummary summary = filter.allMaterialSummary();

        assertEquals(
                Map.of(
                        "gt6ce:fusion_ventilation_unit", 53,
                        "gt6ce:galvanized_steel_wall", 44,
                        "gt6ce:logistics_core", 1),
                summary.fixedMaterials());
        assertFalse(summary.fixedMaterials().containsKey("gt6ce:versatile_processor_unit"));
        assertEquals(
                List.of(new OptionalGroup(
                        List.of(
                                "gt6ce:versatile_processor_unit",
                                "gt6ce:logic_processor_unit",
                                "gt6ce:control_processor_unit",
                                "gt6ce:storage_quadcore_processor_unit",
                                "gt6ce:conversion_processor_unit",
                                "gt6ce:galvanized_steel_wall"),
                        27)),
                summary.optionalGroups());
        assertEquals(
                9,
                filter.visibleOptionalGroups(filter.visibility(LayerMode.SINGLE, 0))
                        .get(0)
                        .count());
        assertTrue(filter.visibleOptionalGroups(filter.visibility(LayerMode.SINGLE, 2))
                .isEmpty());

        LargeMachineLayouts.Cell cpuCell = patternCells.stream()
                .map(CompiledPattern.FixedCell::cell)
                .filter(cell -> !cell.alternatives().isEmpty())
                .findFirst()
                .orElseThrow();
        StructureProblem.Count missingLogic =
                new StructureProblem.Count(BlockPos.ZERO, aggregates.get(0).description(), 0, 1, -1);

        withLocale(ZH_CN, () -> {
            assertEquals(
                    "可选槽位（共 27 格）：多功能四核处理器 / 逻辑四核处理器 / 控制四核处理器 / 存储四核处理器 / 转换四核处理器 / 镀锌钢壁板",
                    formatOptional(summary.optionalGroups().get(0)));
            List<String> expectedAggs = List.of(
                    "约束：多功能四核处理器 / 逻辑四核处理器（外壳） 至少 1 个",
                    "约束：多功能四核处理器 / 控制四核处理器（外壳） 至少 1 个",
                    "约束：多功能四核处理器 / 存储四核处理器（外壳） 至少 1 个",
                    "约束：多功能四核处理器 / 转换四核处理器（外壳） 至少 1 个");
            List<String> actualAggs = formatAggregates(aggregates);
            assertEquals(expectedAggs, actualAggs);
            actualAggs.forEach(MultiblockSceneDisplayTest::assertNoRawInternalTokens);

            List<String> tooltip = formatTooltip(cpuCell, new BlockPos(0, 0, 1), aggregates);
            assertTrue(tooltip.contains("多功能四核处理器"));
            assertTrue(tooltip.contains("可替换：逻辑四核处理器 / 控制四核处理器 / 存储四核处理器 / 转换四核处理器 / 镀锌钢壁板"));
            assertTrue(tooltip.contains("角色：外壳"));
            assertTrue(tooltip.containsAll(expectedAggs));
            tooltip.forEach(MultiblockSceneDisplayTest::assertNoRawInternalTokens);

            String diagnostic = describe(missingLogic);
            assertEquals("多功能四核处理器 / 逻辑四核处理器（外壳）：已有 0 个，至少需要 1 个，还缺 1 个", diagnostic);
            assertNoRawInternalTokens(diagnostic);
        });

        withLocale(EN_US, () -> {
            assertEquals(
                    "Optional slots (27): Versatile Quadcore Processor Unit / Logic Quadcore Processor Unit"
                            + " / Control Quadcore Processor Unit / Storage Quadcore Processor Unit"
                            + " / Conversion Quadcore Processor Unit / Galvanized Steel Wall",
                    formatOptional(summary.optionalGroups().get(0)));
            List<String> actualAggs = formatAggregates(aggregates);
            assertEquals(
                    List.of(
                            "Constraint: Versatile Quadcore Processor Unit / Logic Quadcore Processor Unit (Casing) — at least 1",
                            "Constraint: Versatile Quadcore Processor Unit / Control Quadcore Processor Unit (Casing) — at least 1",
                            "Constraint: Versatile Quadcore Processor Unit / Storage Quadcore Processor Unit (Casing) — at least 1",
                            "Constraint: Versatile Quadcore Processor Unit / Conversion Quadcore Processor Unit (Casing) — at least 1"),
                    actualAggs);
            actualAggs.forEach(MultiblockSceneDisplayTest::assertNoRawInternalTokens);

            String diagnostic = describe(missingLogic);
            assertEquals(
                    "Versatile Quadcore Processor Unit / Logic Quadcore Processor Unit (Casing): found 0, requires at least 1; missing 1",
                    diagnostic);
            assertNoRawInternalTokens(diagnostic);
        });
    }

    @Test
    void largeMatterFabricatorMergesReorderedProcessorSlotsAndLocalizesConstraints() throws IOException {
        SharedLargeMachineLayouts.Layout layout = SharedMatterFabricatorStructure.LAYOUT;
        List<LargeMachineLayouts.Cell> cells = LargeMachineLayouts.fromShared(layout.cells());
        List<Aggregate> aggregates = StructureConstraints.compile(layout.constraints());

        MaterialSummary summary = buildFilter("gt6ce:largemassfab_lead", cells).allMaterialSummary();
        assertEquals(
                Map.of(
                        "gt6ce:dense_lead_wall", 97,
                        "gt6ce:large_osmium_coil", 26,
                        "gt6ce:fusion_ventilation_unit", 16,
                        "gt6ce:largemassfab_lead", 1,
                        "gt6ce:versatile_processor_unit", 1),
                summary.fixedMaterials());
        assertEquals(
                List.of(new OptionalGroup(
                        List.of("gt6ce:control_processor_unit", "gt6ce:conversion_processor_unit"), 8)),
                summary.optionalGroups());

        LargeMachineLayouts.Cell centerVersatile = cells.stream()
                .filter(c -> c.part() == LogisticsCoreLayout.VERSATILE
                        && c.alternatives().isEmpty())
                .findFirst()
                .orElseThrow();
        LargeMachineLayouts.Cell dynamicProcessor = cells.stream()
                .filter(c -> !c.alternatives().isEmpty())
                .findFirst()
                .orElseThrow();

        withLocale(ZH_CN, () -> {
            assertEquals(
                    "可选槽位（共 8 格）：控制四核处理器 / 转换四核处理器",
                    formatOptional(summary.optionalGroups().get(0)));
            List<String> formatted = formatAggregates(aggregates);
            assertEquals(List.of("约束：控制四核处理器 恰好 4 个", "约束：转换四核处理器 恰好 4 个"), formatted);
            assertTrue(formatTooltip(centerVersatile, new BlockPos(0, 5, 2), aggregates).stream()
                    .noneMatch(line -> line.startsWith("约束：")));
            assertTrue(formatTooltip(dynamicProcessor, new BlockPos(-1, 5, 1), aggregates)
                    .containsAll(formatted));
            assertEquals(
                    "控制四核处理器：已有 3 个，至少需要 4 个，还缺 1 个",
                    describe(new StructureProblem.Count(
                            BlockPos.ZERO, aggregates.get(0).description(), 3, 4, 4)));
        });

        withLocale(EN_US, () -> {
            assertEquals(
                    "Optional slots (8): Control Quadcore Processor Unit / Conversion Quadcore Processor Unit",
                    formatOptional(summary.optionalGroups().get(0)));
            assertEquals(
                    List.of(
                            "Constraint: Control Quadcore Processor Unit — exactly 4",
                            "Constraint: Conversion Quadcore Processor Unit — exactly 4"),
                    formatAggregates(aggregates));
            assertEquals(
                    "Conversion Quadcore Processor Unit: found 5, allows at most 4; excess 1",
                    describe(new StructureProblem.Count(
                            BlockPos.ZERO, aggregates.get(1).description(), 5, 4, 4)));
        });
    }

    @Test
    void fusionReactorMergesAllCpuPermutationsWithStableLayerOrder() throws IOException {
        SharedLargeMachineLayouts.Layout layout = SharedFusionStructure.LAYOUT;
        List<LargeMachineLayouts.Cell> cells = LargeMachineLayouts.fromShared(layout.cells());
        List<Aggregate> aggregates = StructureConstraints.compile(layout.constraints());

        MultiblockSceneFilter filter = buildFilter("gt6ce:fusion_reactor_main", cells);
        MaterialSummary summary = filter.allMaterialSummary();

        assertEquals(
                Map.of(
                        "gt6ce:tungstensteel_wall", 576,
                        "gt6ce:large_iridium_coil", 144,
                        "gt6ce:galvanized_steel_wall", 53,
                        "gt6ce:fusion_ventilation_unit", 50,
                        "gt6ce:tank_wall", 36,
                        "gt6ce:fusion_reactor_main", 1),
                summary.fixedMaterials());
        List<String> expectedOrder =
                List.of("gt6ce:versatile_processor_unit", "gt6ce:logic_processor_unit", "gt6ce:control_processor_unit");
        assertEquals(List.of(new OptionalGroup(expectedOrder, 27)), summary.optionalGroups());
        // Layer y=0 only contains D/E symbols (no C), yet keeps the full structure's display order.
        assertEquals(
                List.of(new OptionalGroup(expectedOrder, 9)),
                filter.visibleOptionalGroups(filter.visibility(LayerMode.SINGLE, 0)));

        withLocale(ZH_CN, () -> {
            assertEquals(
                    "可选槽位（共 27 格）：多功能四核处理器 / 逻辑四核处理器 / 控制四核处理器",
                    formatOptional(summary.optionalGroups().get(0)));
            assertEquals(
                    List.of("约束：多功能四核处理器 恰好 3 个", "约束：逻辑四核处理器 恰好 12 个", "约束：控制四核处理器 恰好 12 个"),
                    formatAggregates(aggregates));
            assertEquals(
                    "逻辑四核处理器：已有 14 个，最多允许 12 个，超出 2 个",
                    describe(new StructureProblem.Count(
                            BlockPos.ZERO, aggregates.get(1).description(), 14, 12, 12)));
        });

        withLocale(EN_US, () -> {
            assertEquals(
                    "Optional slots (27): Versatile Quadcore Processor Unit / Logic Quadcore Processor Unit"
                            + " / Control Quadcore Processor Unit",
                    formatOptional(summary.optionalGroups().get(0)));
            assertEquals(
                    List.of(
                            "Constraint: Versatile Quadcore Processor Unit — exactly 3",
                            "Constraint: Logic Quadcore Processor Unit — exactly 12",
                            "Constraint: Control Quadcore Processor Unit — exactly 12"),
                    formatAggregates(aggregates));
        });
    }

    @Test
    void largeElectricOvenSeparatesCoilsAndLocalizesSameBlockConstraintAndDiagnostic() throws IOException {
        SharedLargeMachineLayouts.Layout layout = SharedLargeMachineLayouts.layout("largeoven");
        List<LargeMachineLayouts.Cell> cells = LargeMachineLayouts.fromShared(layout.cells());
        List<Aggregate> aggregates = StructureConstraints.compile(layout.constraints());

        MaterialSummary summary = buildFilter("gt6ce:largeoven_invar", cells).allMaterialSummary();
        assertEquals(Map.of("gt6ce:invar_wall", 17, "gt6ce:largeoven_invar", 1), summary.fixedMaterials());
        assertFalse(summary.fixedMaterials().containsKey("gt6ce:large_nichrome_coil"));
        assertEquals(
                List.of(new OptionalGroup(List.of("gt6ce:large_nichrome_coil", "gt6ce:large_carborundum_coil"), 8)),
                summary.optionalGroups());

        LargeMachineLayouts.Cell coilCell = cells.stream()
                .filter(c -> !c.alternatives().isEmpty())
                .findFirst()
                .orElseThrow();
        StructureProblem.DifferentBlocks mismatch = new StructureProblem.DifferentBlocks(
                new BlockPos(1, 2, 3),
                aggregates.get(0).description(),
                new BlockPos(0, 2, 3),
                ResourceLocation.fromNamespaceAndPath("gt6ce", "large_nichrome_coil"),
                ResourceLocation.fromNamespaceAndPath("gt6ce", "large_carborundum_coil"));

        withLocale(ZH_CN, () -> {
            assertEquals(
                    "可选槽位（共 8 格）：大型镍铬合金线圈 / 大型碳化硅线圈",
                    formatOptional(summary.optionalGroups().get(0)));
            String constraint = formatAggregates(aggregates).get(0);
            assertEquals("约束：大型镍铬合金线圈 / 大型碳化硅线圈 必须使用同一种方块", constraint);
            assertNoRawInternalTokens(constraint);

            List<String> tooltip = formatTooltip(coilCell, new BlockPos(1, 1, 0), aggregates);
            assertTrue(tooltip.contains("大型镍铬合金线圈"));
            assertTrue(tooltip.contains("可替换：大型碳化硅线圈"));
            assertTrue(tooltip.contains(constraint));
            tooltip.forEach(MultiblockSceneDisplayTest::assertNoRawInternalTokens);

            assertEquals("坐标 1, 2, 3 材料不一致：实际为 大型碳化硅线圈，须与 0, 2, 3 的 大型镍铬合金线圈 相同", describe(mismatch));
        });

        withLocale(EN_US, () -> {
            assertEquals(
                    "Optional slots (8): Large Nichrome Coil / Large Carborundum Coil",
                    formatOptional(summary.optionalGroups().get(0)));
            String constraint = formatAggregates(aggregates).get(0);
            assertEquals(
                    "Constraint: Large Nichrome Coil / Large Carborundum Coil must use the same block", constraint);
            assertNoRawInternalTokens(constraint);
            assertEquals(
                    "Material mismatch at 1, 2, 3: Large Carborundum Coil; must match 0, 2, 3 (Large Nichrome Coil)",
                    describe(mismatch));
        });
    }

    @Test
    void formatsGeneralConstraintBoundsPredicatesTagsAndRawApiCompatibility() throws IOException {
        List<Aggregate> compiled = StructureConstraints.compile(List.of(
                StructureConstraint.count(CellMatch.block("minecraft:stone"), 2, 2),
                StructureConstraint.count(CellMatch.part("steel_wall"), 0, 6),
                StructureConstraint.count(CellMatch.part("titanium_wall"), 3, 4),
                new StructureConstraint.Count(StructureConstraint.Selection.role(StructureRole.ENERGY_INPUT), 1, -1),
                new StructureConstraint.Count(StructureConstraint.Selection.all(), 1, -1),
                StructureConstraint.sameBlock(CellMatch.tag("gt6ce:mineable/wrench")),
                StructureConstraint.count(CellMatch.anyFluid("minecraft:water"), 1, -1)));

        // Public StructureProblem.Count#selection() still receives the raw canonical selector string.
        assertEquals("minecraft:stone", compiled.get(0).description());

        Function<ResourceLocation, Component> blockNames =
                id -> id.toString().equals("minecraft:stone") ? Component.literal("Stone") : TEST_BLOCK_NAMES.apply(id);

        withLocale(EN_US, () -> {
            assertEquals(
                    List.of(
                            "Constraint: Stone — exactly 2",
                            "Constraint: Steel Wall — at most 6",
                            "Constraint: Titanium Wall — 3–4",
                            "Constraint: any Energy Input cell — at least 1",
                            "Constraint: any block — at least 1",
                            "Constraint: Mineable with a Wrench must use the same block",
                            "Constraint: a fluid block (#minecraft:water) — at least 1"),
                    compiled.stream()
                            .map(a -> MultiblockSceneTooltip.formatAggregate(a, blockNames)
                                    .getString())
                            .toList());
            assertEquals(
                    "Custom addon label: found 0, requires at least 1; missing 1",
                    StructureDiagnostic.describe(
                                    new StructureProblem.Count(BlockPos.ZERO, "Custom addon label", 0, 1, 1),
                                    blockNames)
                            .getString());
            assertEquals(
                    "any block",
                    StructureDisplayNames.formatSelectionString("", blockNames).getString());
        });

        withLocale(ZH_CN, () -> {
            assertEquals(
                    List.of(
                            "约束：钢壁板 至多 6 个",
                            "约束：钛壁板 需 3–4 个",
                            "约束：任意能量输入槽位 至少 1 个",
                            "约束：任意方块 至少 1 个",
                            "约束：流体方块（#minecraft:water） 至少 1 个"),
                    List.of(compiled.get(1), compiled.get(2), compiled.get(3), compiled.get(4), compiled.get(6))
                            .stream()
                            .map(a -> MultiblockSceneTooltip.formatAggregate(a, blockNames)
                                    .getString())
                            .toList());
        });
    }

    @Test
    void tagsPreserveTranslatableFallbackAndUnregisteredBlocksAvoidRawTranslationKeys() throws IOException {
        withLocale(EN_US, () -> {
            // Even when the active (server) Language lacks tag.block.minecraft.logs, the component stays translatable
            // with "#minecraft:logs" fallback so clients with resource-pack translations can still localize it.
            Component tagComp = StructureDisplayNames.formatSelectionString("#minecraft:logs", TEST_BLOCK_NAMES);
            assertTrue(tagComp.getContents() instanceof TranslatableContents);
            TranslatableContents tagContents = (TranslatableContents) tagComp.getContents();
            assertEquals("tag.block.minecraft.logs", tagContents.getKey());
            assertEquals("#minecraft:logs", tagContents.getFallback());
            assertEquals("#minecraft:logs", tagComp.getString());

            Component fluidComp =
                    StructureDisplayNames.formatSelectionString("anyfluid#minecraft:water", TEST_BLOCK_NAMES);
            assertTrue(fluidComp.getContents() instanceof TranslatableContents);
            TranslatableContents fluidOuter = (TranslatableContents) fluidComp.getContents();
            Component fluidArg = (Component) fluidOuter.getArgs()[0];
            assertTrue(fluidArg.getContents() instanceof TranslatableContents);
            TranslatableContents fluidTag = (TranslatableContents) fluidArg.getContents();
            assertEquals("tag.fluid.minecraft.water", fluidTag.getKey());
            assertEquals("#minecraft:water", fluidTag.getFallback());
            assertEquals("a fluid block (#minecraft:water)", fluidComp.getString());

            // Unregistered/untranslated ids fall back to the readable id rather than leaking "block.<ns>.<path>".
            String wrongBlock = describe(new StructureProblem.WrongBlock(
                    new BlockPos(1, 2, 3),
                    List.of("part:12345", "unknown_mod:custom_casing"),
                    ResourceLocation.fromNamespaceAndPath("unknown_mod", "other_block")));
            assertEquals(
                    "Wrong block at 1, 2, 3: expected part:12345 / unknown_mod:custom_casing, found unknown_mod:other_block",
                    wrongBlock);
            assertFalse(wrongBlock.contains("block."));

            String missingUnknown =
                    describe(new StructureProblem.Count(BlockPos.ZERO, "unknown_mod:custom_casing", 0, 2, 2));
            assertEquals("unknown_mod:custom_casing: found 0, requires at least 2; missing 2", missingUnknown);
            assertFalse(missingUnknown.contains("block."));
        });
    }

    private static List<String> formatAggregates(List<Aggregate> aggregates) {
        return aggregates.stream()
                .map(a -> MultiblockSceneTooltip.formatAggregate(a, TEST_BLOCK_NAMES)
                        .getString())
                .toList();
    }

    private static String formatOptional(OptionalGroup group) {
        return MultiblockSceneTooltip.formatOptionalGroup(group, TEST_BLOCK_NAMES)
                .getString();
    }

    private static List<String> formatTooltip(
            LargeMachineLayouts.Cell cell, BlockPos offset, List<Aggregate> aggregates) {
        return MultiblockSceneTooltip.buildCellTooltip(null, offset, false, cell, null, aggregates, TEST_BLOCK_NAMES)
                .stream()
                .map(Component::getString)
                .toList();
    }

    private static String describe(StructureProblem problem) {
        return StructureDiagnostic.describe(problem, TEST_BLOCK_NAMES).getString();
    }

    private static MultiblockSceneFilter buildFilter(String controllerId, List<LargeMachineLayouts.Cell> cells) {
        List<MultiblockSceneFilter.Cell> filterCells = new ArrayList<>();
        filterCells.add(new MultiblockSceneFilter.Cell(0, controllerId));
        for (LargeMachineLayouts.Cell cell : cells) {
            if (cell.role() == Role.AIR) continue;
            filterCells.add(toTestFilterCell(cell.up(), cell));
        }
        return MultiblockSceneFilter.of(filterCells);
    }

    private static MultiblockSceneFilter.Cell toTestFilterCell(int y, LargeMachineLayouts.Cell spec) {
        return MultiblockSceneTooltip.toFilterCell(
                y, spec, SharedLargeMachineParts::blockIdForPart, SharedLargeMachineParts::blockIdForPart, plain -> {
                    if (plain.startsWith(SpecialStructures.FIXED_BLOCK)) {
                        return plain.substring(SpecialStructures.FIXED_BLOCK.length());
                    }
                    if (plain.equals("air")
                            || plain.equals("anyopaque")
                            || plain.startsWith("anyfluid")
                            || plain.equals(SpecialStructures.BEDROCK_FLOOR)
                            || plain.startsWith("#")) {
                        return null;
                    }
                    return plain;
                });
    }

    private static void assertNoRawInternalTokens(String text) {
        assertFalse(text.contains("["), "Unexpected bracket '[' in: " + text);
        assertFalse(text.contains("]"), "Unexpected bracket ']' in: " + text);
        assertFalse(text.contains("CASING"), "Unexpected raw role CASING in: " + text);
        assertFalse(text.contains("_processor_unit"), "Unexpected internal part id in: " + text);
        assertFalse(text.contains("large_nichrome_coil"), "Unexpected internal part id in: " + text);
        assertFalse(text.contains("large_carborundum_coil"), "Unexpected internal part id in: " + text);
    }

    private static Map<String, String> loadLocale(String resource) throws IOException {
        Map<String, String> entries = new HashMap<>();
        try (InputStream in = MultiblockSceneDisplayTest.class.getResourceAsStream(resource)) {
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
