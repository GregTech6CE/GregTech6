package gregtech.engine.multiblock.tracking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import gregtech.api.addon.platform.StructureProblem;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Unit tests for concise single-line multiblock magnifier diagnostic summaries and coloring. */
class StructureDiagnosticSummaryTest {
    private static final ResourceLocation AIR = gregtech.bridge.platform.Mc.parseId("minecraft:air");
    private static final ResourceLocation GRASS = gregtech.bridge.platform.Mc.parseId("minecraft:grass_block");

    private static Component fakeBlockName(ResourceLocation id) {
        return Component.literal(id.getPath());
    }

    @Test
    void singleMissingAirBlockUsesColoredCoordinatesAndGoldExpectedName() {
        var problems = List.<StructureProblem>of(
                new StructureProblem.WrongBlock(new BlockPos(-15, -60, 30), List.of("gt6ce:invar_wall"), AIR));
        var lines = StructureDiagnostic.summarize(problems, StructureDiagnosticSummaryTest::fakeBlockName, id -> true);

        assertEquals(1, lines.size());
        var outer = (TranslatableContents) lines.get(0).getContents();
        assertEquals("gt6ce.structure.diagnostic.summary_one", outer.getKey());
        var tc = (TranslatableContents) ((Component) outer.getArgs()[0]).getContents();
        assertEquals("gt6ce.structure.diagnostic.missing", tc.getKey());

        var coords = (Component) tc.getArgs()[0];
        assertEquals(
                TextColor.fromLegacyFormat(ChatFormatting.GREEN),
                coords.getStyle().getColor());
        assertEquals("chat.square_brackets", ((TranslatableContents) coords.getContents()).getKey());

        var expected = (Component) tc.getArgs()[1];
        assertNotNull(expected.getSiblings().get(0).getStyle().getColor());
        assertEquals(
                TextColor.fromLegacyFormat(ChatFormatting.GOLD),
                expected.getSiblings().get(0).getStyle().getColor());
    }

    @Test
    void singleNonAirWrongBlockColorsExpectedGoldAndFoundRed() {
        var problems = List.<StructureProblem>of(
                new StructureProblem.WrongBlock(new BlockPos(-15, -61, 30), List.of("gt6ce:heat_exchanger"), GRASS));
        var lines = StructureDiagnostic.summarize(problems, StructureDiagnosticSummaryTest::fakeBlockName, id -> true);

        assertEquals(1, lines.size());
        var outer = (TranslatableContents) lines.get(0).getContents();
        assertEquals("gt6ce.structure.diagnostic.summary_one", outer.getKey());
        var tc = (TranslatableContents) ((Component) outer.getArgs()[0]).getContents();
        assertEquals("gt6ce.structure.diagnostic.summary_block", tc.getKey());

        var found = (Component) tc.getArgs()[2];
        assertEquals(
                TextColor.fromLegacyFormat(ChatFormatting.RED), found.getStyle().getColor());
    }

    @Test
    void multipleProblemsCollapseToSingleSummaryLineWithTotalCount() {
        var problems = List.<StructureProblem>of(
                new StructureProblem.WrongBlock(new BlockPos(-15, -60, 30), List.of("gt6ce:invar_wall"), AIR),
                new StructureProblem.WrongBlock(new BlockPos(-15, -61, 30), List.of("gt6ce:heat_exchanger"), GRASS),
                new StructureProblem.Rejected(new BlockPos(4, 0, 0)),
                new StructureProblem.Unloaded(new BlockPos(5, 0, 0)));
        var lines = StructureDiagnostic.summarize(problems, StructureDiagnosticSummaryTest::fakeBlockName, id -> true);

        assertEquals(1, lines.size());
        var summary = (TranslatableContents) lines.get(0).getContents();
        assertEquals("gt6ce.structure.diagnostic.summary_more", summary.getKey());

        var first = (Component) summary.getArgs()[0];
        assertEquals("gt6ce.structure.diagnostic.missing", ((TranslatableContents) first.getContents()).getKey());

        var count = (Component) summary.getArgs()[1];
        assertEquals("4", count.getString());
        assertEquals(
                TextColor.fromLegacyFormat(ChatFormatting.YELLOW),
                count.getStyle().getColor());
    }
}
