package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.data.MaterialPrefixes;
import gregtech.content.tool.ManualToolRecipeCatalog;
import gregtech.engine.tool.GTToolType;
import gregtech.engine.tool.ToolDefinition;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link ToolAssemblyCatalog.ToolAssemblyInfo} grid projection and manual pattern geometry. */
final class ToolAssemblyCatalogTest {
    @BeforeAll
    static void initBootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        MaterialPrefixes.bootstrap();
    }

    @Test
    void shapedToolAssemblyInfoProjectsReadingOrderOverSpacedNineCellGrid() {
        var pattern = new GTToolRecipes.Pattern(new String[] {"  S", " I ", "S  "}, Map.of(), Map.of(), false, false);
        var stick = new ItemStack(Items.STICK);
        var ingot = new ItemStack(Items.IRON_INGOT);
        var output = new ItemStack(Items.IRON_PICKAXE);

        var info = new ToolAssemblyCatalog.ToolAssemblyInfo(
                GTToolType.ROLLING_PIN,
                List.of(List.of(stick), List.of(ingot), List.of(stick)),
                output,
                false,
                pattern);

        assertEquals(0, info.patternIndex());
        List<ItemStack> grid = info.grid();
        assertEquals(9, grid.size());
        assertEquals(Items.STICK, grid.get(2).getItem());
        assertEquals(Items.IRON_INGOT, grid.get(4).getItem());
        assertEquals(Items.STICK, grid.get(6).getItem());
        for (int emptySlot : new int[] {0, 1, 3, 5, 7, 8}) {
            assertTrue(grid.get(emptySlot).isEmpty(), "slot " + emptySlot + " must remain empty");
        }
    }

    @Test
    void shapelessHeadAssemblyInfoPlacesInputsInLeadingSlots() {
        var head = new ItemStack(Items.IRON_INGOT);
        var handle = new ItemStack(Items.STICK);
        var info = new ToolAssemblyCatalog.ToolAssemblyInfo(
                GTToolType.SWORD, List.of(List.of(head), List.of(handle)), new ItemStack(Items.IRON_SWORD), true, null);

        List<ItemStack> grid = info.grid();
        assertEquals(9, grid.size());
        assertEquals(Items.IRON_INGOT, grid.get(0).getItem());
        assertEquals(Items.STICK, grid.get(1).getItem());
        for (int i = 2; i < 9; i++) {
            assertTrue(grid.get(i).isEmpty(), "trailing slot " + i + " must remain empty");
        }
    }

    @Test
    void chiselHeadPatternContributesStickOnSecondRow() {
        assertEquals(
                List.of('h', 'P', 'f', 'S'),
                ManualToolRecipeCatalog.heads(ToolDefinition.CHISEL).get(0).letters());
    }
}
