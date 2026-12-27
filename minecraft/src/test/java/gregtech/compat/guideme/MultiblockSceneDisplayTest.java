package gregtech.compat.guideme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.addon.platform.StructureProblem;
import gregtech.api.machine.MachineFace;
import gregtech.api.multiblock.CellMatch;
import gregtech.api.multiblock.PortRule;
import gregtech.api.multiblock.StructureConstraint;
import gregtech.api.multiblock.StructurePorts;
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
import net.minecraft.ChatFormatting;
import net.minecraft.client.StringSplitter;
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
 * Bootstrap-safe unit tests for GuideME multiblock dynamic material grouping, localized whole-structure constraints,
 * manual localized overrides, wrapped 3D cell hover tooltips, registered-block fallbacks, and diagnostic messages.
 */
class MultiblockSceneDisplayTest {
    private static final String EN_US = "/assets/gt6ce/lang/en_us.json";
    private static final String ZH_CN = "/assets/gt6ce/lang/zh_cn.json";
    private static final String JA_JP = "/assets/gt6ce/lang/ja_jp.json";

    private static final ResourceLocation LOGISTICS_CORE_ID =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "logistics_core");
    private static final ResourceLocation MATTER_FAB_ID =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "largemassfab_lead");
    private static final ResourceLocation FUSION_ID =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "fusion_reactor_main");
    private static final ResourceLocation LARGE_OVEN_ID =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "largeoven_invar");

    private static final Function<ResourceLocation, Component> TEST_BLOCK_NAMES =
            StructureDisplayNames::blockTranslation;

    /** Vanilla Minecraft default-font glyph width model for deterministic Bootstrap-safe tooltip wrapping tests. */
    private static final StringSplitter VANILLA_SPLITTER =
            new StringSplitter((codePoint, style) -> vanillaGlyphWidth(codePoint) + (style.isBold() ? 1f : 0f));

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
            "guideme.gt6ce.scene.constraints.fusionreactor",
            "guideme.gt6ce.scene.constraints.largemassfab",
            "guideme.gt6ce.scene.constraints.largeoven",
            "guideme.gt6ce.scene.constraints.logisticscore",
            "guideme.gt6ce.scene.materials.constraints",
            "guideme.gt6ce.scene.materials.fixed",
            "guideme.gt6ce.scene.materials.optional",
            "guideme.gt6ce.scene.materials.optional_with_choices",
            "guideme.gt6ce.scene.tooltip.constraint",
            "guideme.gt6ce.scene.tooltip.constraints_more",
            "guideme.gt6ce.scene.tooltip.constraints_see_materials");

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
    void logisticsCoreSeparatesDynamicCoreAndUsesManualOverrideWithCleanFallback() throws IOException {
        List<CompiledPattern.FixedCell> patternCells = SpecialStructures.logisticsCells(Direction.NORTH);
        List<LargeMachineLayouts.Cell> layoutCells =
                patternCells.stream().map(CompiledPattern.FixedCell::cell).toList();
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
                filter.visibleMaterialSummary(filter.visibility(LayerMode.SINGLE, 0))
                        .optionalGroups()
                        .get(0)
                        .count());
        assertTrue(filter.visibleMaterialSummary(filter.visibility(LayerMode.SINGLE, 2))
                .optionalGroups()
                .isEmpty());

        LargeMachineLayouts.Cell cpuCell = layoutCells.stream()
                .filter(cell -> !cell.alternatives().isEmpty())
                .findFirst()
                .orElseThrow();
        StructureProblem.Count missingLogic =
                new StructureProblem.Count(BlockPos.ZERO, aggregates.get(0).description(), 0, 1, -1);

        assertAllChoicesParseAsBlocks(summary.optionalGroups().get(0));
        withLocale(ZH_CN, () -> {
            assertEquals(
                    "可选槽位（共 27 格）：",
                    formatOptionalCompact(summary.optionalGroups().get(0)));

            // Built-in default uses concise natural localized override under whole-structure heading.
            List<String> materialsNotes =
                    formatMaterialsConstraints(LOGISTICS_CORE_ID, "logisticscore", layoutCells, aggregates, false);
            assertEquals(List.of("整机约束：", "核心 27 格须包含逻辑、控制、存储、转换四核处理器各至少 1 个（多功能四核处理器同时计入四项）。"), materialsNotes);

            // Overlaid/mechanical fallback omits redundant (Casing) suffix and awkward CJK spacing.
            List<String> fallbackNotes =
                    formatMaterialsConstraints(LOGISTICS_CORE_ID, "logisticscore", layoutCells, aggregates, true);
            assertEquals(
                    List.of(
                            "整机约束：",
                            "• 多功能四核处理器 / 逻辑四核处理器至少 1 个",
                            "• 多功能四核处理器 / 控制四核处理器至少 1 个",
                            "• 多功能四核处理器 / 存储四核处理器至少 1 个",
                            "• 多功能四核处理器 / 转换四核处理器至少 1 个"),
                    fallbackNotes);
            fallbackNotes.forEach(MultiblockSceneDisplayTest::assertNoRawInternalTokens);

            List<String> tooltip = formatTooltip(
                    cpuCell, new BlockPos(0, 0, 1), LOGISTICS_CORE_ID, "logisticscore", layoutCells, aggregates, false);
            assertTrue(tooltip.contains("多功能四核处理器"));
            assertTrue(tooltip.contains("可替换：逻辑四核处理器 / 控制四核处理器 / 存储四核处理器 / 转换四核处理器 / 镀锌钢壁板"));
            assertTrue(tooltip.contains("角色：外壳"));
            assertTrue(tooltip.contains("约束：核心 27 格须包含逻辑、控制、存储、转换四核处理器各至少 1 个（多功能四核处理器同时计入四项）。"));
            assertEquals(5, tooltip.size());
            tooltip.forEach(MultiblockSceneDisplayTest::assertNoRawInternalTokens);

            String diagnostic = describe(missingLogic);
            assertEquals("多功能四核处理器 / 逻辑四核处理器（外壳）：已有 0 个，至少需要 1 个，还缺 1 个", diagnostic);
            assertNoRawInternalTokens(diagnostic);
        });

        withLocale(EN_US, () -> {
            assertEquals(
                    "Optional slots (27 total):",
                    formatOptionalCompact(summary.optionalGroups().get(0)));
            assertEquals(
                    List.of(
                            "Whole-structure constraints:",
                            "Core (27 slots): at least 1 each of Logic, Control, Storage, and Conversion processor units (Versatile counts for all four)."),
                    formatMaterialsConstraints(LOGISTICS_CORE_ID, "logisticscore", layoutCells, aggregates, false));
            assertEquals(
                    List.of(
                            "Whole-structure constraints:",
                            "• Versatile Quadcore Processor Unit / Logic Quadcore Processor Unit — at least 1",
                            "• Versatile Quadcore Processor Unit / Control Quadcore Processor Unit — at least 1",
                            "• Versatile Quadcore Processor Unit / Storage Quadcore Processor Unit — at least 1",
                            "• Versatile Quadcore Processor Unit / Conversion Quadcore Processor Unit — at least 1"),
                    formatMaterialsConstraints(LOGISTICS_CORE_ID, "logisticscore", layoutCells, aggregates, true));

            String diagnostic = describe(missingLogic);
            assertEquals(
                    "Versatile Quadcore Processor Unit / Logic Quadcore Processor Unit (Casing): found 0, requires at least 1; missing 1",
                    diagnostic);
            assertNoRawInternalTokens(diagnostic);
        });

        withLocale(JA_JP, () -> {
            assertEquals(
                    "選択スロット（計 27 個）：",
                    formatOptionalCompact(summary.optionalGroups().get(0)));
            assertEquals(
                    List.of("全体構造の制約:", "コア27スロットに論理・制御・ストレージ・変換の各プロセッサが最低1個必要（汎用は4種すべてに計上）。"),
                    formatMaterialsConstraints(LOGISTICS_CORE_ID, "logisticscore", layoutCells, aggregates, false));
            List<String> fallbackJa =
                    formatMaterialsConstraints(LOGISTICS_CORE_ID, "logisticscore", layoutCells, aggregates, true);
            assertFalse(
                    fallbackJa.get(1).contains(" は"), "Unexpected space before Japanese topic particle: " + fallbackJa);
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

        assertAllChoicesParseAsBlocks(summary.optionalGroups().get(0));
        withLocale(ZH_CN, () -> {
            assertEquals(
                    "可选槽位（共 8 格）：",
                    formatOptionalCompact(summary.optionalGroups().get(0)));
            assertEquals(
                    List.of("整机约束：", "顶部 8 格处理器槽位须恰好放置 4 个控制与 4 个转换四核处理器（排列任意）。"),
                    formatMaterialsConstraints(MATTER_FAB_ID, "largemassfab", cells, aggregates, false));
            assertEquals(
                    List.of("整机约束：", "• 控制四核处理器恰好 4 个", "• 转换四核处理器恰好 4 个"),
                    formatMaterialsConstraints(MATTER_FAB_ID, "largemassfab", cells, aggregates, true));
            assertTrue(
                    formatTooltip(
                                    centerVersatile,
                                    new BlockPos(0, 5, 2),
                                    MATTER_FAB_ID,
                                    "largemassfab",
                                    cells,
                                    aggregates,
                                    false)
                            .stream()
                            .noneMatch(line -> line.startsWith("约束：")));
            assertTrue(formatTooltip(
                            dynamicProcessor,
                            new BlockPos(-1, 5, 1),
                            MATTER_FAB_ID,
                            "largemassfab",
                            cells,
                            aggregates,
                            false)
                    .contains("约束：顶部 8 格处理器槽位须恰好放置 4 个控制与 4 个转换四核处理器（排列任意）。"));
            assertEquals(
                    "控制四核处理器：已有 3 个，至少需要 4 个，还缺 1 个",
                    describe(new StructureProblem.Count(
                            BlockPos.ZERO, aggregates.get(0).description(), 3, 4, 4)));
        });

        withLocale(EN_US, () -> {
            assertEquals(
                    "Optional slots (8 total):",
                    formatOptionalCompact(summary.optionalGroups().get(0)));
            assertEquals(
                    List.of(
                            "Whole-structure constraints:",
                            "Top processor ring (8 slots): exactly 4 Control and 4 Conversion Quadcore Processor Units in any arrangement."),
                    formatMaterialsConstraints(MATTER_FAB_ID, "largemassfab", cells, aggregates, false));
            assertEquals(
                    List.of(
                            "Whole-structure constraints:",
                            "• Control Quadcore Processor Unit — exactly 4",
                            "• Conversion Quadcore Processor Unit — exactly 4"),
                    formatMaterialsConstraints(MATTER_FAB_ID, "largemassfab", cells, aggregates, true));
            assertEquals(
                    "Conversion Quadcore Processor Unit: found 5, allows at most 4; excess 1",
                    describe(new StructureProblem.Count(
                            BlockPos.ZERO, aggregates.get(1).description(), 5, 4, 4)));
        });
    }

    @Test
    void fusionReactorMergesCpuPermutationsAndMarksWholeStructureConstraintScopeOnLayerSlice() throws IOException {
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

        // Single-layer slice y=0 shows 9 optional slots (preserving full-structure choice order), while the
        // constraints section explicitly states whole-structure scope for the full 27-slot core (3 / 12 / 12).
        MaterialSummary layerZero = filter.visibleMaterialSummary(filter.visibility(LayerMode.SINGLE, 0));
        assertEquals(List.of(new OptionalGroup(expectedOrder, 9)), layerZero.optionalGroups());

        assertAllChoicesParseAsBlocks(layerZero.optionalGroups().get(0));
        withLocale(ZH_CN, () -> {
            assertEquals(
                    "可选槽位（共 9 格）：",
                    formatOptionalCompact(layerZero.optionalGroups().get(0)));
            assertEquals(
                    List.of("整机约束：", "核心 27 格须恰好放置 3 个多功能、12 个逻辑与 12 个控制四核处理器（排列任意）。"),
                    formatMaterialsConstraints(FUSION_ID, "fusionreactor", cells, aggregates, false));
            assertEquals(
                    List.of("整机约束：", "• 多功能四核处理器恰好 3 个", "• 逻辑四核处理器恰好 12 个", "• 控制四核处理器恰好 12 个"),
                    formatMaterialsConstraints(FUSION_ID, "fusionreactor", cells, aggregates, true));
            assertEquals(
                    "逻辑四核处理器：已有 14 个，最多允许 12 个，超出 2 个",
                    describe(new StructureProblem.Count(
                            BlockPos.ZERO, aggregates.get(1).description(), 14, 12, 12)));
        });

        withLocale(EN_US, () -> {
            assertEquals(
                    "Optional slots (9 total):",
                    formatOptionalCompact(layerZero.optionalGroups().get(0)));
            assertEquals(
                    List.of(
                            "Whole-structure constraints:",
                            "Core (27 slots): exactly 3 Versatile, 12 Logic, and 12 Control Quadcore Processor Units in any arrangement."),
                    formatMaterialsConstraints(FUSION_ID, "fusionreactor", cells, aggregates, false));
            assertEquals(
                    List.of(
                            "Whole-structure constraints:",
                            "• Versatile Quadcore Processor Unit — exactly 3",
                            "• Logic Quadcore Processor Unit — exactly 12",
                            "• Control Quadcore Processor Unit — exactly 12"),
                    formatMaterialsConstraints(FUSION_ID, "fusionreactor", cells, aggregates, true));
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

        assertAllChoicesParseAsBlocks(summary.optionalGroups().get(0));
        withLocale(ZH_CN, () -> {
            assertEquals(
                    "可选槽位（共 8 格）：",
                    formatOptionalCompact(summary.optionalGroups().get(0)));
            assertEquals(
                    List.of("整机约束：", "线圈环 8 格须全部使用同一种线圈。"),
                    formatMaterialsConstraints(LARGE_OVEN_ID, "largeoven", cells, aggregates, false));
            assertEquals(
                    List.of("整机约束：", "• 大型镍铬合金线圈 / 大型碳化硅线圈须使用同一种方块"),
                    formatMaterialsConstraints(LARGE_OVEN_ID, "largeoven", cells, aggregates, true));

            List<String> tooltip = formatTooltip(
                    coilCell, new BlockPos(1, 1, 0), LARGE_OVEN_ID, "largeoven", cells, aggregates, false);
            assertTrue(tooltip.contains("大型镍铬合金线圈"));
            assertTrue(tooltip.contains("可替换：大型碳化硅线圈"));
            assertTrue(tooltip.contains("约束：线圈环 8 格须全部使用同一种线圈。"));
            tooltip.forEach(MultiblockSceneDisplayTest::assertNoRawInternalTokens);

            assertEquals("坐标 1, 2, 3 材料不一致：实际为 大型碳化硅线圈，须与 0, 2, 3 的 大型镍铬合金线圈 相同", describe(mismatch));
        });

        withLocale(EN_US, () -> {
            assertEquals(
                    "Optional slots (8 total):",
                    formatOptionalCompact(summary.optionalGroups().get(0)));
            assertEquals(
                    List.of(
                            "Whole-structure constraints:",
                            "Coil ring (8 slots): all 8 coils must use the same block."),
                    formatMaterialsConstraints(LARGE_OVEN_ID, "largeoven", cells, aggregates, false));
            assertEquals(
                    List.of(
                            "Whole-structure constraints:",
                            "• Large Nichrome Coil / Large Carborundum Coil must use the same block"),
                    formatMaterialsConstraints(LARGE_OVEN_ID, "largeoven", cells, aggregates, true));
            assertEquals(
                    "Material mismatch at 1, 2, 3: Large Carborundum Coil; must match 0, 2, 3 (Large Nichrome Coil)",
                    describe(mismatch));
        });

        withLocale(JA_JP, () -> {
            assertEquals(
                    "選択スロット（計 8 個）：",
                    formatOptionalCompact(summary.optionalGroups().get(0)));
            assertEquals(
                    List.of("全体構造の制約:", "コイル8スロットはすべて同じブロックを使用。"),
                    formatMaterialsConstraints(LARGE_OVEN_ID, "largeoven", cells, aggregates, false));
        });
    }

    @Test
    void hoverTooltipsWrapWithinSafeWidthAndHeightBudgetsAcrossAllFourMultiblocks() throws IOException {
        List<LargeMachineLayouts.Cell> logisticsCells = SpecialStructures.logisticsCells(Direction.NORTH).stream()
                .map(CompiledPattern.FixedCell::cell)
                .toList();
        LargeMachineLayouts.Cell logisticsCpu = logisticsCells.stream()
                .filter(c -> !c.alternatives().isEmpty())
                .findFirst()
                .orElseThrow();
        List<Aggregate> logisticsAggs = StructureConstraints.compile(LogisticsCoreLayout.CONSTRAINTS);

        List<LargeMachineLayouts.Cell> matterCells =
                LargeMachineLayouts.fromShared(SharedMatterFabricatorStructure.LAYOUT.cells());
        LargeMachineLayouts.Cell matterProc = matterCells.stream()
                .filter(c -> !c.alternatives().isEmpty())
                .findFirst()
                .orElseThrow();
        List<Aggregate> matterAggs = StructureConstraints.compile(SharedMatterFabricatorStructure.LAYOUT.constraints());

        List<LargeMachineLayouts.Cell> fusionCells =
                LargeMachineLayouts.fromShared(SharedFusionStructure.LAYOUT.cells());
        LargeMachineLayouts.Cell fusionCpu = fusionCells.stream()
                .filter(c -> !c.alternatives().isEmpty())
                .findFirst()
                .orElseThrow();
        List<Aggregate> fusionAggs = StructureConstraints.compile(SharedFusionStructure.LAYOUT.constraints());

        SharedLargeMachineLayouts.Layout ovenLayout = SharedLargeMachineLayouts.layout("largeoven");
        List<LargeMachineLayouts.Cell> ovenCells = LargeMachineLayouts.fromShared(ovenLayout.cells());
        LargeMachineLayouts.Cell ovenCoil = ovenCells.stream()
                .filter(c -> !c.alternatives().isEmpty())
                .findFirst()
                .orElseThrow();
        List<Aggregate> ovenAggs = StructureConstraints.compile(ovenLayout.constraints());

        record Sample(
                String label,
                LargeMachineLayouts.Cell cell,
                ResourceLocation controllerId,
                String structureName,
                List<LargeMachineLayouts.Cell> layoutCells,
                List<Aggregate> aggregates) {}

        List<Sample> samples = List.of(
                new Sample(
                        "logistics", logisticsCpu, LOGISTICS_CORE_ID, "logisticscore", logisticsCells, logisticsAggs),
                new Sample("largemassfab", matterProc, MATTER_FAB_ID, "largemassfab", matterCells, matterAggs),
                new Sample("fusion", fusionCpu, FUSION_ID, "fusionreactor", fusionCells, fusionAggs),
                new Sample("largeoven", ovenCoil, LARGE_OVEN_ID, "largeoven", ovenCells, ovenAggs));

        assertEquals(136, MultiblockSceneTooltip.maxTooltipWidth(320));
        assertEquals(220, MultiblockSceneTooltip.maxTooltipWidth(600));
        assertEquals(220, MultiblockSceneTooltip.maxTooltipWidth(0));

        for (String locale : List.of(EN_US, ZH_CN)) {
            withLocale(locale, () -> {
                for (Sample sample : samples) {
                    for (boolean overlaid : List.of(false, true)) {
                        List<Component> raw = MultiblockSceneTooltip.buildCellTooltip(
                                null,
                                new BlockPos(0, 1, 1),
                                false,
                                sample.cell(),
                                null,
                                sample.controllerId(),
                                sample.structureName(),
                                sample.layoutCells(),
                                sample.aggregates(),
                                overlaid,
                                TEST_BLOCK_NAMES);

                        for (int screenWidth : List.of(320, 600)) {
                            int maxW = MultiblockSceneTooltip.maxTooltipWidth(screenWidth);
                            List<Component> wrapped = GuideMeTooltips.wrapTooltipLines(raw, VANILLA_SPLITTER, maxW);
                            assertFalse(wrapped.isEmpty(), sample.label() + " wrapped empty");

                            float widest = 0f;
                            for (Component line : wrapped) {
                                float w = VANILLA_SPLITTER.stringWidth(line);
                                assertTrue(
                                        w <= maxW,
                                        locale + " " + sample.label() + " (overlaid=" + overlaid + ", screen="
                                                + screenWidth + ") exceeded " + maxW + "px (" + w + "px): "
                                                + line.getString());
                                widest = Math.max(widest, w);
                            }

                            // Verify GuideME DocumentScreen#renderTooltip positioning at center cursor fits inside
                            // [4, screenWidth - 4] without clipping on either side.
                            int centerMouseX = screenWidth / 2;
                            int tooltipX = centerMouseX + 12;
                            int tooltipW = (int) Math.ceil(widest);
                            if (tooltipX + tooltipW > screenWidth) tooltipX -= 28 + tooltipW;
                            assertTrue(
                                    tooltipX >= 4 && tooltipX + tooltipW <= screenWidth - 4,
                                    locale + " " + sample.label() + " clipped at screenWidth=" + screenWidth
                                            + ": tooltipX=" + tooltipX + ", tooltipW=" + tooltipW);

                            if (!overlaid) {
                                int maxLines = screenWidth == 320 ? 18 : 13;
                                assertTrue(
                                        wrapped.size() <= maxLines,
                                        locale + " " + sample.label() + " too tall at screenWidth=" + screenWidth + ": "
                                                + wrapped.size() + " lines");

                                // Built-in tooltips that already fit within 240 px height must NOT be truncated.
                                List<Component> bounded = MultiblockSceneTooltip.buildWrappedCellTooltip(
                                        null,
                                        new BlockPos(0, 1, 1),
                                        false,
                                        sample.cell(),
                                        null,
                                        sample.controllerId(),
                                        sample.structureName(),
                                        sample.layoutCells(),
                                        sample.aggregates(),
                                        false,
                                        TEST_BLOCK_NAMES,
                                        VANILLA_SPLITTER,
                                        screenWidth,
                                        240);
                                assertEquals(
                                        wrapped.stream()
                                                .map(Component::getString)
                                                .toList(),
                                        bounded.stream()
                                                .map(Component::getString)
                                                .toList(),
                                        locale + " " + sample.label() + " should not truncate when already fitting");
                            }
                        }
                    }
                }

                // Unspaced long registry IDs must also hard-wrap cleanly within the pixel budget.
                Component longLine = Component.literal(
                                "Constraint: very_long_addon_namespace:extremely_long_unspaced_machine_casing_block_identifier")
                        .withStyle(ChatFormatting.LIGHT_PURPLE);
                List<Component> wrappedLong =
                        GuideMeTooltips.wrapTooltipLines(List.of(longLine), VANILLA_SPLITTER, 136);
                assertTrue(wrappedLong.size() >= 3);
                for (Component line : wrappedLong) {
                    assertTrue(VANILLA_SPLITTER.stringWidth(line) <= 136);
                }
            });
        }
    }

    @Test
    void unoverriddenAddonTooltipBoundsHeightAt240PxWhilePreservingHeaderAndMaterialsPointer() throws IOException {
        assertEquals(20, MultiblockSceneTooltip.maxTooltipLines(240));
        assertEquals(20, MultiblockSceneTooltip.maxTooltipLines(0));
        assertEquals(32, MultiblockSceneTooltip.maxTooltipLines(360));
        assertEquals(12, MultiblockSceneTooltip.maxTooltipLines(100));

        List<LargeMachineLayouts.Cell> logisticsCells = SpecialStructures.logisticsCells(Direction.NORTH).stream()
                .map(CompiledPattern.FixedCell::cell)
                .toList();
        LargeMachineLayouts.Cell sixCandidateCell = logisticsCells.stream()
                .filter(c -> !c.alternatives().isEmpty())
                .findFirst()
                .orElseThrow();
        StructurePorts busyPorts = StructurePorts.builder()
                .itemInput(PortRule.faces(MachineFace.TOP).slots(0, 1))
                .fluidOutput(PortRule.faces(MachineFace.BOTTOM))
                .build();
        LargeMachineLayouts.Cell heavyAddonCell = new LargeMachineLayouts.Cell(
                sixCandidateCell.right(),
                sixCandidateCell.up(),
                sixCandidateCell.back(),
                sixCandidateCell.part(),
                sixCandidateCell.role(),
                sixCandidateCell.plain(),
                sixCandidateCell.design(),
                sixCandidateCell.alternatives(),
                busyPorts);
        LytMultiblockScene.RepeatNote repeatNote = new LytMultiblockScene.RepeatNote("core", 1, 4);
        List<Aggregate> fourConstraints = StructureConstraints.compile(LogisticsCoreLayout.CONSTRAINTS);
        List<Aggregate> manyConstraints = new ArrayList<>(fourConstraints);
        manyConstraints.addAll(StructureConstraints.compile(List.of(
                StructureConstraint.count(
                        CellMatch.oneOf(
                                CellMatch.part("versatile_processor_unit"), CellMatch.part("galvanized_steel_wall")),
                        1,
                        20),
                StructureConstraint.count(
                        CellMatch.oneOf(
                                CellMatch.part("logic_processor_unit"), CellMatch.part("control_processor_unit")),
                        1,
                        20),
                StructureConstraint.sameBlock(CellMatch.oneOf(
                        CellMatch.part("storage_quadcore_processor_unit"),
                        CellMatch.part("conversion_processor_unit"))))));
        ResourceLocation addonController = ResourceLocation.fromNamespaceAndPath("addon_mod", "custom_core");

        record LocaleExpectation(
                String locale,
                String blockName,
                String alternativesPrefix,
                String lastCandidate,
                String moreMarker,
                String allMarker) {}

        List<LocaleExpectation> expectations = List.of(
                new LocaleExpectation(
                        EN_US,
                        "Versatile Quadcore Processor Unit",
                        "Alternatives:",
                        "Galvanized Steel Wall",
                        "see Materials",
                        "Constraints: 4 total (see Materials)"),
                new LocaleExpectation(ZH_CN, "多功能四核处理器", "可替换：", "镀锌钢壁板", "详见材料面板", "约束：共 4 条（详见材料面板）"),
                new LocaleExpectation(JA_JP, "汎用クアッドコアプロセッサーユニット", "代替:", "亜鉛めっき鋼の壁", "材料パネル参照", "制約: 計 4 件（材料パネル参照）"));

        for (LocaleExpectation exp : expectations) {
            withLocale(exp.locale(), () -> {
                List<Component> raw = MultiblockSceneTooltip.buildCellTooltip(
                        null,
                        new BlockPos(0, 1, 1),
                        false,
                        sixCandidateCell,
                        null,
                        addonController,
                        "custom_core",
                        logisticsCells,
                        fourConstraints,
                        false,
                        TEST_BLOCK_NAMES);
                List<Component> unbounded = GuideMeTooltips.wrapTooltipLines(
                        raw, VANILLA_SPLITTER, MultiblockSceneTooltip.maxTooltipWidth(320));
                if (EN_US.equals(exp.locale())) {
                    assertTrue(
                            unbounded.size() > 24,
                            "Expected unoverridden English addon tooltip to overflow 240 px before bounding, got "
                                    + unbounded.size()
                                    + " lines");
                }

                List<Component> bounded240 = MultiblockSceneTooltip.buildWrappedCellTooltip(
                        null,
                        new BlockPos(0, 1, 1),
                        false,
                        sixCandidateCell,
                        null,
                        addonController,
                        "custom_core",
                        logisticsCells,
                        fourConstraints,
                        false,
                        TEST_BLOCK_NAMES,
                        VANILLA_SPLITTER,
                        320,
                        240);
                int maxW = MultiblockSceneTooltip.maxTooltipWidth(320);
                assertTrue(
                        bounded240.size() <= 20,
                        exp.locale() + " tooltip exceeded 20-line (200 px) budget at 320x240: " + bounded240.size());
                for (Component line : bounded240) {
                    assertTrue(
                            VANILLA_SPLITTER.stringWidth(line) <= maxW,
                            exp.locale() + " line exceeded width " + maxW + "px: " + line.getString());
                }

                String joined240 = joinWrappedLines(bounded240, exp.locale());
                assertTrue(joined240.contains(exp.alternativesPrefix()), exp.locale() + ": " + joined240);
                assertTrue(joined240.contains(exp.lastCandidate()), exp.locale() + ": " + joined240);
                assertTrue(joined240.contains(exp.blockName()), exp.locale() + ": " + joined240);
                if (unbounded.size() > 20) {
                    assertTrue(joined240.contains(exp.moreMarker()), exp.locale() + ": " + joined240);
                }

                // Materials panel still carries all 4 full constraints untouched.
                List<String> materials = formatMaterialsConstraints(
                        addonController, "custom_core", logisticsCells, fourConstraints, false);
                assertEquals(5, materials.size());

                // With 7 constraints on the same 6-candidate cell, all locales overflow 240 px before bounding and
                // truncate cleanly to <= 20 lines with the Materials summary while preserving header and candidates.
                List<Component> sevenRaw = MultiblockSceneTooltip.buildCellTooltip(
                        null,
                        new BlockPos(0, 1, 1),
                        false,
                        sixCandidateCell,
                        null,
                        addonController,
                        "custom_core",
                        logisticsCells,
                        manyConstraints,
                        false,
                        TEST_BLOCK_NAMES);
                List<Component> sevenUnbounded = GuideMeTooltips.wrapTooltipLines(sevenRaw, VANILLA_SPLITTER, maxW);
                assertTrue(
                        sevenUnbounded.size() > 20,
                        exp.locale() + " 7-constraint tooltip should overflow 20 lines before bounding: "
                                + sevenUnbounded.size());
                List<Component> sevenBounded240 = MultiblockSceneTooltip.buildWrappedCellTooltip(
                        null,
                        new BlockPos(0, 1, 1),
                        false,
                        sixCandidateCell,
                        null,
                        addonController,
                        "custom_core",
                        logisticsCells,
                        manyConstraints,
                        false,
                        TEST_BLOCK_NAMES,
                        VANILLA_SPLITTER,
                        320,
                        240);
                assertTrue(
                        sevenBounded240.size() <= 20,
                        exp.locale() + " 7-constraint tooltip exceeded 20-line budget at 320x240: "
                                + sevenBounded240.size());
                String joinedSeven240 = joinWrappedLines(sevenBounded240, exp.locale());
                assertTrue(joinedSeven240.contains(exp.alternativesPrefix()), exp.locale() + ": " + joinedSeven240);
                assertTrue(joinedSeven240.contains(exp.lastCandidate()), exp.locale() + ": " + joinedSeven240);
                assertTrue(joinedSeven240.contains(exp.moreMarker()), exp.locale() + ": " + joinedSeven240);

                // When height is so tight that not even the first constraint fits alongside a summary,
                // summarize all 4 constraints pointing to Materials without dropping the header or candidates.
                List<Component> veryTight = MultiblockSceneTooltip.buildWrappedCellTooltip(
                        null,
                        new BlockPos(0, 1, 1),
                        false,
                        heavyAddonCell,
                        repeatNote,
                        addonController,
                        "custom_core",
                        logisticsCells,
                        fourConstraints,
                        false,
                        TEST_BLOCK_NAMES,
                        VANILLA_SPLITTER,
                        320,
                        160);
                String joinedTight = joinWrappedLines(veryTight, exp.locale());
                assertTrue(joinedTight.contains(exp.alternativesPrefix()), exp.locale() + ": " + joinedTight);
                assertTrue(joinedTight.contains(exp.lastCandidate()), exp.locale() + ": " + joinedTight);
                assertTrue(
                        normalizeForLocale(joinedTight, exp.locale())
                                .contains(normalizeForLocale(exp.allMarker(), exp.locale())),
                        exp.locale() + ": " + joinedTight);

                // Tall screens that comfortably fit every constraint must NOT truncate.
                List<Component> tallScreen = MultiblockSceneTooltip.buildWrappedCellTooltip(
                        null,
                        new BlockPos(0, 1, 1),
                        false,
                        sixCandidateCell,
                        null,
                        addonController,
                        "custom_core",
                        logisticsCells,
                        fourConstraints,
                        false,
                        TEST_BLOCK_NAMES,
                        VANILLA_SPLITTER,
                        600,
                        540);
                List<Component> tallUnbounded = GuideMeTooltips.wrapTooltipLines(
                        raw, VANILLA_SPLITTER, MultiblockSceneTooltip.maxTooltipWidth(600));
                assertEquals(
                        tallUnbounded.stream().map(Component::getString).toList(),
                        tallScreen.stream().map(Component::getString).toList());
            });
        }
    }

    private static String joinWrappedLines(List<Component> lines, String locale) {
        String separator = EN_US.equals(locale) ? " " : "";
        return String.join(separator, lines.stream().map(Component::getString).toList());
    }

    private static String normalizeForLocale(String text, String locale) {
        return EN_US.equals(locale) ? text : text.replace(" ", "");
    }

    @Test
    void formatsGeneralConstraintBoundsRolesPredicatesTagsAndTightAggregateBoundary() throws IOException {
        List<Aggregate> compiled = StructureConstraints.compile(List.of(
                StructureConstraint.count(CellMatch.block("minecraft:stone"), 2, 2),
                StructureConstraint.count(CellMatch.part("steel_wall"), 0, 6),
                StructureConstraint.count(CellMatch.part("titanium_wall"), 3, 4),
                new StructureConstraint.Count(StructureConstraint.Selection.role(StructureRole.ENERGY_INPUT), 1, -1),
                new StructureConstraint.Count(StructureConstraint.Selection.all(), 1, -1),
                StructureConstraint.sameBlock(CellMatch.tag("gt6ce:mineable/wrench")),
                StructureConstraint.count(CellMatch.anyFluid("minecraft:water"), 1, -1),
                new StructureConstraint.Count(
                        new StructureConstraint.Selection(CellMatch.part("steel_wall"), StructureRole.ENERGY_INPUT),
                        2,
                        -1)));

        // Aggregate derives description() directly from non-null Selection and rejects null selection.
        assertEquals("minecraft:stone", compiled.get(0).description());
        assertEquals("steel_wall [ENERGY_INPUT]", compiled.get(7).description());
        assertThrows(NullPointerException.class, () -> new Aggregate.Count(Aggregate.all(), 1, 1, null));
        assertThrows(NullPointerException.class, () -> new Aggregate.SameBlock(Aggregate.all(), null));

        // When steel_wall appears in both CASING and ENERGY_INPUT cells, the role suffix is informative and kept;
        // when all steel_wall cells share ENERGY_INPUT, the redundant role suffix is omitted.
        List<LargeMachineLayouts.Cell> mixedRoles = List.of(
                new LargeMachineLayouts.Cell(0, 0, 0, 18009, Role.CASING),
                new LargeMachineLayouts.Cell(1, 0, 0, 18009, Role.ENERGY_INPUT));
        List<LargeMachineLayouts.Cell> uniformRole =
                List.of(new LargeMachineLayouts.Cell(0, 0, 0, 18009, Role.ENERGY_INPUT));

        // Built-in structure name with altered constraints must NOT apply stale built-in override copy.
        List<Aggregate> alteredOven =
                StructureConstraints.compile(List.of(StructureConstraint.count(CellMatch.part("steel_wall"), 1, 2)));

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
                    compiled.subList(0, 7).stream()
                            .map(a -> MultiblockSceneTooltip.formatAggregate(a, blockNames)
                                    .getString())
                            .toList());
            assertEquals(
                    "Constraint: Steel Wall (Energy Input) — at least 2",
                    MultiblockSceneTooltip.formatAggregate(compiled.get(7), mixedRoles, blockNames)
                            .getString());
            assertEquals(
                    "Constraint: Steel Wall — at least 2",
                    MultiblockSceneTooltip.formatAggregate(compiled.get(7), uniformRole, blockNames)
                            .getString());
            assertEquals(
                    List.of("Whole-structure constraints:", "• Steel Wall — 1–2"),
                    formatMaterialsConstraints(LARGE_OVEN_ID, "largeoven", List.of(), alteredOven, false));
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
                            "约束：钢壁板至多 6 个",
                            "约束：钛壁板需 3–4 个",
                            "约束：任意能量输入槽位至少 1 个",
                            "约束：任意方块至少 1 个",
                            "约束：流体方块（#minecraft:water）至少 1 个"),
                    List.of(compiled.get(1), compiled.get(2), compiled.get(3), compiled.get(4), compiled.get(6))
                            .stream()
                            .map(a -> MultiblockSceneTooltip.formatAggregate(a, blockNames)
                                    .getString())
                            .toList());
            // Role-qualified Chinese mechanical output has no awkward half-width space after full-width closing paren.
            assertEquals(
                    "约束：钢壁板（能量输入）至少 2 个",
                    MultiblockSceneTooltip.formatAggregate(compiled.get(7), mixedRoles, blockNames)
                            .getString());
        });
    }

    @Test
    void handlesBedrockFloorPartNamespaceBlocksAndNumericPartPlaceholders() throws IOException {
        ResourceLocation partSteelWall = ResourceLocation.fromNamespaceAndPath("part", "steel_wall");
        ResourceLocation gtSteelWall = ResourceLocation.fromNamespaceAndPath("gt6ce", "steel_wall");
        ResourceLocation partNumeric = ResourceLocation.fromNamespaceAndPath("part", "18009");
        Function<ResourceLocation, Component> names = id -> {
            if (id.equals(partSteelWall)) return Component.literal("Addon casing");
            if (id.equals(partNumeric)) return Component.literal("Registered Part 18009");
            return TEST_BLOCK_NAMES.apply(id);
        };

        withLocale(EN_US, () -> {
            // CellMatch.part("bedrockfloor") is a part name, never the plain bedrockfloor terrain predicate.
            assertEquals(
                    "bedrockfloor",
                    StructureDisplayNames.formatMatch(CellMatch.part("bedrockfloor"), TEST_BLOCK_NAMES)
                            .getString());
            // Plain unqualified "bedrockfloor" still formats as the bedrock floor terrain predicate.
            assertEquals(
                    "bedrock or a bedrock ore",
                    StructureDisplayNames.formatPlainOrBlock("bedrockfloor", TEST_BLOCK_NAMES)
                            .getString());

            // Typed ResourceLocation fields in StructureProblem must NEVER be routed through part: placeholder parsing.
            assertEquals(
                    "Wrong block at 0, 0, 0: expected Steel Wall, found Addon casing",
                    StructureDiagnostic.describe(
                                    new StructureProblem.WrongBlock(
                                            BlockPos.ZERO, List.of("gt6ce:steel_wall"), partSteelWall),
                                    names)
                            .getString());
            assertEquals(
                    "Material mismatch at 1, 2, 3: Addon casing; must match 0, 2, 3 (Steel Wall)",
                    StructureDiagnostic.describe(
                                    new StructureProblem.DifferentBlocks(
                                            new BlockPos(1, 2, 3),
                                            "steel_wall",
                                            new BlockPos(0, 2, 3),
                                            gtSteelWall,
                                            partSteelWall),
                                    names)
                            .getString());
            assertEquals(
                    "Material mismatch at 1, 2, 3: Steel Wall; must match 0, 2, 3 (Addon casing)",
                    StructureDiagnostic.describe(
                                    new StructureProblem.DifferentBlocks(
                                            new BlockPos(1, 2, 3),
                                            "part:steel_wall",
                                            new BlockPos(0, 2, 3),
                                            partSteelWall,
                                            gtSteelWall),
                                    names)
                            .getString());

            // Mixed-string expected entries preserve valid part:<non-digits> block IDs instead of aliasing GT parts.
            assertEquals(
                    "Addon casing",
                    StructureDisplayNames.formatPlainOrBlock("part:steel_wall", names)
                            .getString());
            assertEquals(
                    "Wrong block at 0, 0, 0: expected Addon casing, found Steel Wall",
                    StructureDiagnostic.describe(
                                    new StructureProblem.WrongBlock(
                                            BlockPos.ZERO, List.of("part:steel_wall"), gtSteelWall),
                                    names)
                            .getString());

            // Numeric "part:<digits>" resolves to the GT part only when it is NOT a registered block ID.
            assertEquals(
                    "Steel Wall",
                    StructureDisplayNames.formatPlainOrBlock("part:18009", names)
                            .getString());
            assertEquals(
                    "Registered Part 18009",
                    StructureDisplayNames.formatPlainOrBlock("part:18009", names, partNumeric::equals)
                            .getString());
            assertEquals(
                    "Wrong block at 0, 0, 0: expected Registered Part 18009, found Steel Wall",
                    StructureDiagnostic.describe(
                                    new StructureProblem.WrongBlock(BlockPos.ZERO, List.of("part:18009"), gtSteelWall),
                                    names,
                                    partNumeric::equals)
                            .getString());
            assertEquals(
                    "Wrong block at 0, 0, 0: expected Steel Wall, found Registered Part 18009",
                    StructureDiagnostic.describe(
                                    new StructureProblem.WrongBlock(BlockPos.ZERO, List.of("part:18009"), partNumeric),
                                    names)
                            .getString());

            // Layout cell plain values are real block IDs, not numeric part placeholders.
            assertEquals(
                    "Registered Part 18009",
                    StructureDisplayNames.formatChoice(0, "part:18009", names).getString());
            assertEquals(
                    "Steel Wall",
                    StructureDisplayNames.formatChoice(18009, null, names).getString());

            // Unknown numeric "part:<digits>" returns a readable literal fallback without bogus block.part.12345.
            Component unknownNumeric = StructureDisplayNames.formatPlainOrBlock("part:12345", TEST_BLOCK_NAMES);
            assertFalse(
                    unknownNumeric.getContents() instanceof TranslatableContents,
                    "Unknown numeric part placeholder must not construct a fake block.part.* translation key");
            assertEquals("part:12345", unknownNumeric.getString());
        });

        withLocale(ZH_CN, () -> {
            assertEquals(
                    "bedrockfloor",
                    StructureDisplayNames.formatMatch(CellMatch.part("bedrockfloor"), TEST_BLOCK_NAMES)
                            .getString());
            assertEquals(
                    "基岩或基岩矿石",
                    StructureDisplayNames.formatPlainOrBlock("bedrockfloor", TEST_BLOCK_NAMES)
                            .getString());
            assertEquals(
                    "钢壁板",
                    StructureDisplayNames.formatPlainOrBlock("part:18009", TEST_BLOCK_NAMES)
                            .getString());
            assertEquals(
                    "Addon casing",
                    StructureDisplayNames.formatPlainOrBlock("part:steel_wall", names)
                            .getString());
        });
    }

    @Test
    void registeredBlockNameAddsFallbackWhilePreservingTranslationsAndCustomNames() throws IOException {
        ResourceLocation untranslatedId = ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "api_condition");
        ResourceLocation steelWallId = ResourceLocation.fromNamespaceAndPath("gt6ce", "steel_wall");
        ResourceLocation literalId = ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "custom_hull");
        ResourceLocation styledId = ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "styled_part");
        ResourceLocation explicitId = ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "explicit_part");
        ResourceLocation unregisteredId = ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "unregistered_part");

        Map<ResourceLocation, Component> registeredNames = Map.of(
                untranslatedId, Component.translatable("block.gt6ce_api_test.api_condition"),
                steelWallId, Component.translatable("block.gt6ce.steel_wall"),
                literalId, Component.literal("Custom Hull"),
                styledId,
                        Component.translatable("custom.missing.key", "Mk II")
                                .withStyle(ChatFormatting.GOLD)
                                .append(" (Test)"),
                explicitId, Component.translatableWithFallback("custom.missing.key", "Explicit Fallback"));

        withLocale(EN_US, () -> {
            Component untranslated = StructureDisplayNames.blockName(untranslatedId, registeredNames::get);
            assertTrue(untranslated.getContents() instanceof TranslatableContents);
            TranslatableContents tc = (TranslatableContents) untranslated.getContents();
            assertEquals("block.gt6ce_api_test.api_condition", tc.getKey());
            assertEquals("gt6ce_api_test:api_condition", tc.getFallback());
            assertEquals("gt6ce_api_test:api_condition", untranslated.getString());

            Component translated = StructureDisplayNames.blockName(steelWallId, registeredNames::get);
            assertTrue(translated.getContents() instanceof TranslatableContents);
            assertEquals("Steel Wall", translated.getString());

            Component literal = StructureDisplayNames.blockName(literalId, registeredNames::get);
            assertEquals("Custom Hull", literal.getString());

            Component styled = StructureDisplayNames.blockName(styledId, registeredNames::get);
            assertTrue(styled.getContents() instanceof TranslatableContents);
            assertEquals(
                    ChatFormatting.GOLD.getColor(), styled.getStyle().getColor().getValue());
            assertEquals("gt6ce_api_test:styled_part (Test)", styled.getString());

            Component explicit = StructureDisplayNames.blockName(explicitId, registeredNames::get);
            assertEquals("Explicit Fallback", explicit.getString());

            Component unregistered = StructureDisplayNames.blockName(unregisteredId, registeredNames::get);
            assertTrue(unregistered.getContents() instanceof TranslatableContents);
            assertEquals("gt6ce_api_test:unregistered_part", unregistered.getString());
        });

        withLocale(ZH_CN, () -> {
            // Same component shape resolves to Chinese on Chinese clients (not frozen on server).
            Component translated = StructureDisplayNames.blockName(steelWallId, registeredNames::get);
            assertEquals("钢壁板", translated.getString());
        });
    }

    @Test
    void tagsPreserveTranslatableFallbackAndUnregisteredBlocksAvoidRawTranslationKeys() throws IOException {
        withLocale(EN_US, () -> {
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

    @Test
    void optionalGroupFallsBackToInlineChoicesWhenAnyChoiceLacksItemIcon() throws IOException {
        assertNotNull(MultiblockSceneTooltip.parseBlockChoiceId("gt6ce:steel_wall"));
        assertEquals(
                ResourceLocation.fromNamespaceAndPath("part", "steel_wall"),
                MultiblockSceneTooltip.parseBlockChoiceId("part:steel_wall"));
        assertEquals(null, MultiblockSceneTooltip.parseBlockChoiceId("#minecraft:logs"));
        assertEquals(null, MultiblockSceneTooltip.parseBlockChoiceId("anyfluid#minecraft:water"));
        assertEquals(null, MultiblockSceneTooltip.parseBlockChoiceId("anyopaque"));
        assertEquals(null, MultiblockSceneTooltip.parseBlockChoiceId("air"));

        OptionalGroup mixedBlockAndTag = new OptionalGroup(List.of("gt6ce:steel_wall", "#minecraft:logs"), 4);
        OptionalGroup tagAndPredicate = new OptionalGroup(List.of("#gt6ce:mineable/wrench", "anyopaque"), 6);
        OptionalGroup fluidChoice = new OptionalGroup(List.of("gt6ce:tank_wall", "anyfluid#minecraft:water"), 2);

        withLocale(EN_US, () -> {
            assertEquals(
                    "Optional slots (4 total): Steel Wall / #minecraft:logs",
                    formatOptionalWithChoices(mixedBlockAndTag));
            assertEquals(
                    "Optional slots (6 total): Mineable with a Wrench / an opaque block",
                    formatOptionalWithChoices(tagAndPredicate));
            assertEquals(
                    "Optional slots (2 total): Stainless Steel Wall / a fluid block (#minecraft:water)",
                    formatOptionalWithChoices(fluidChoice));
        });

        withLocale(ZH_CN, () -> {
            assertEquals("可选槽位（共 4 格）：钢壁板 / #minecraft:logs", formatOptionalWithChoices(mixedBlockAndTag));
            assertEquals("可选槽位（共 6 格）：可用扳手采集的方块 / 不透明方块", formatOptionalWithChoices(tagAndPredicate));
            assertEquals("可选槽位（共 2 格）：不锈钢壁板 / 流体方块（#minecraft:water）", formatOptionalWithChoices(fluidChoice));
        });

        withLocale(JA_JP, () -> {
            assertEquals(
                    "選択スロット（計 4 個）："
                            + TEST_BLOCK_NAMES
                                    .apply(ResourceLocation.fromNamespaceAndPath("gt6ce", "steel_wall"))
                                    .getString()
                            + " / #minecraft:logs",
                    formatOptionalWithChoices(mixedBlockAndTag));
            assertEquals("選択スロット（計 6 個）：レンチで採掘可能 / 不透明ブロック", formatOptionalWithChoices(tagAndPredicate));
        });
    }

    @Test
    void formatPartIdAndPartNameRespectPassedBlockNamesCallback() {
        Function<ResourceLocation, Component> customNames = id -> Component.literal("custom[" + id + "]");
        assertEquals(
                "custom[gt6ce:steel_wall]",
                StructureDisplayNames.formatChoice(18009, null, customNames).getString());
        assertEquals(
                "custom[gt6ce:steel_wall]",
                StructureDisplayNames.formatPlainOrBlock("part:18009", customNames)
                        .getString());
        assertEquals(
                "custom[gt6ce:steel_wall]",
                StructureDisplayNames.formatMatch(CellMatch.part("steel_wall"), customNames)
                        .getString());
        assertEquals(
                "custom[part:steel_wall]",
                StructureDisplayNames.formatPlainOrBlock("part:steel_wall", customNames)
                        .getString());
        assertEquals(
                "custom[gt6ce:steel_wall]",
                StructureDisplayNames.formatPlainOrBlock("steel_wall", customNames)
                        .getString());
    }

    private static List<String> formatMaterialsConstraints(
            ResourceLocation controllerId,
            String structureName,
            List<LargeMachineLayouts.Cell> layoutCells,
            List<Aggregate> aggregates,
            boolean overlaid) {
        return MultiblockSceneTooltip.buildMaterialsConstraints(
                        controllerId, structureName, layoutCells, aggregates, overlaid, TEST_BLOCK_NAMES)
                .stream()
                .map(Component::getString)
                .toList();
    }

    private static void assertAllChoicesParseAsBlocks(OptionalGroup group) {
        assertFalse(group.choices().isEmpty());
        for (String choice : group.choices()) {
            assertNotNull(
                    MultiblockSceneTooltip.parseBlockChoiceId(choice),
                    "Expected concrete block choice for grid icon: " + choice);
        }
    }

    private static String formatOptionalCompact(OptionalGroup group) {
        return MultiblockSceneTooltip.formatOptionalGroup(group, true, TEST_BLOCK_NAMES)
                .getString();
    }

    private static String formatOptionalWithChoices(OptionalGroup group) {
        return MultiblockSceneTooltip.formatOptionalGroup(group, false, TEST_BLOCK_NAMES)
                .getString();
    }

    private static List<String> formatTooltip(
            LargeMachineLayouts.Cell cell,
            BlockPos offset,
            ResourceLocation controllerId,
            String structureName,
            List<LargeMachineLayouts.Cell> layoutCells,
            List<Aggregate> aggregates,
            boolean overlaid) {
        return MultiblockSceneTooltip.buildCellTooltip(
                        null,
                        offset,
                        false,
                        cell,
                        null,
                        controllerId,
                        structureName,
                        layoutCells,
                        aggregates,
                        overlaid,
                        TEST_BLOCK_NAMES)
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

    private static float vanillaGlyphWidth(int codePoint) {
        if (codePoint == ' ') return 4f;
        if (codePoint == 'i'
                || codePoint == '!'
                || codePoint == ':'
                || codePoint == '.'
                || codePoint == ','
                || codePoint == ';'
                || codePoint == '|') {
            return 2f;
        }
        if (codePoint == 'l' || codePoint == '\'' || codePoint == '`') return 3f;
        if (codePoint == 'I'
                || codePoint == 't'
                || codePoint == '['
                || codePoint == ']'
                || codePoint == '('
                || codePoint == ')') {
            return 4f;
        }
        if (codePoint == 'f'
                || codePoint == 'k'
                || codePoint == '<'
                || codePoint == '>'
                || codePoint == '{'
                || codePoint == '}') {
            return 5f;
        }
        if (codePoint < 0x80) return 6f;
        if (codePoint == '—' || codePoint == '–' || codePoint == '•') return 6f;
        return 9f;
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
