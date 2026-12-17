package gregtech.compat.common;

import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.MaterialItem;
import gregtech.content.recipe.GTToolRecipes;
import gregtech.content.recipe.SharpeningRecipes;
import gregtech.content.recipe.ToolAssemblyCatalog;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.GTToolType;
import gregtech.platform.Mc;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ToolAssemblyCatalogTests {
    private ToolAssemblyCatalogTests() {}

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void manualToolRowsMatchRegisteredRecipes(GameTestHelper helper) {
        var rows = ToolAssemblyCatalog.build();
        var ids = new HashSet<ResourceLocation>();
        var chisels = new HashSet<String>();
        var heads = new HashSet<String>();
        var registeredHeads = new HashSet<String>();
        for (var entry : GTToolRecipes.allHeads().entrySet()) {
            for (int i = 0; i < entry.getValue().size(); i++) {
                String path = "tool_heads/" + entry.getKey().id() + (i == 0 ? "" : "_" + i);
                if (helper.getLevel().getRecipeManager().byKey(Mc.gregtechId(path)).isPresent()) registeredHeads.add(path);
            }
        }
        var errors = new ArrayList<String>();
        for (var row : rows) {
            var id = MaterialAtlas.toolId(row);
            if (!ids.add(id)) errors.add("duplicate viewer row " + id);
            if (row.headAssembly()) continue;
            if (row.producesHead() && row.type() == GTToolType.CHISEL)
                chisels.add(MaterialItem.getMaterial(row.output()).getName());
            var path = (row.producesHead() ? "tool_heads/" : "tools/") + row.type().id()
                    + (row.patternIndex() == 0 ? "" : "_" + row.patternIndex());
            if (row.producesHead()) heads.add(path);
            if (!crafts(helper, path, row.grid(), row.output()))
                errors.add(id + " " + row.output() + " from " + row.grid());
        }
        Mc.logger().info("Checked {} viewer rows, {} head patterns, {} chisel materials: {}",
                rows.size(), heads.size(), chisels.size(), heads);
        helper.assertTrue(errors.isEmpty(), errors.size() + " invalid viewer grids: " + errors.stream().limit(32).toList());
        helper.assertTrue(heads.equals(registeredHeads), "displayed " + heads + ", registered " + registeredHeads);
        helper.assertTrue(chisels.containsAll(List.of("Copper", "Lead", "Bronze", "Iron", "WroughtIron", "Steel", "Diamond")),
                "missing chisel materials: " + chisels);
        helper.assertTrue(GTToolRecipes.heads(GTToolType.CHISEL).get(0).letters().equals(List.of('h', 'P', 'f', 'S')),
                "the second row contributes the stick");
        helper.assertTrue(rows.stream().anyMatch(row -> row.type() == GTToolType.SCREWDRIVER && row.producesHead()
                        && MaterialItem.getMaterial(row.output()) == GTMaterialRegistry.get("Bronze")),
                "bronze screwdriver head");
        helper.assertTrue(rows.stream().anyMatch(row -> row.type() == GTToolType.WRENCH && !row.producesHead()
                        && row.patternIndex() == 1), "gem wrench pattern");
        helper.assertTrue(rows.stream().anyMatch(row -> row.type() == GTToolType.PICKAXE && row.headAssembly())
                        && rows.stream().anyMatch(row -> row.type() == GTToolType.PICKAXE && !row.headAssembly()
                                && !row.producesHead()), "pickaxe keeps assembly and early patterns");
        // Check completeness independently of the viewer's candidate filtering, including coated materials.
        var craftable = new HashSet<String>();
        var excluded = new HashSet<String>();
        for (int index = 0; index < 2; index++) {
            boolean gem = index == 1;
            var sample = rows.stream().filter(row -> row.type() == GTToolType.CHISEL && row.producesHead()
                    && row.patternIndex() == (gem ? 1 : 0)).findFirst().orElseThrow();
            var slots = sample.grid();
            for (var material : GTMaterialRegistry.allMaterials()) {
                var head = GTItems.getStack(MaterialPrefix.toolHeadChisel, material);
                if (head.isEmpty()) continue;
                var plate = GTItems.getCreativeStack(gem ? MaterialPrefix.plateGem : MaterialPrefix.plate, material);
                var stick = GTItems.getCreativeStack(MaterialPrefix.stick, material);
                if (plate.isEmpty() || stick.isEmpty()) continue;
                slots.set(gem ? 0 : 1, plate);
                slots.set(gem ? 3 : 4, stick);
                var path = gem ? "tool_heads/chisel_1" : "tool_heads/chisel";
                if (crafts(helper, path, slots, head)) craftable.add(material.getName());
                else excluded.add(material.getName());
            }
        }
        excluded.removeAll(craftable);
        Mc.logger().info("Chisel materials rejected by the crafting grid: {}", excluded);
        helper.assertTrue(excluded.containsAll(List.of("SteelGalvanized", "NetherizedDiamond")),
                "coated materials must be tested and rejected: " + excluded);
        helper.assertTrue(chisels.equals(craftable), "displayed " + chisels + ", craftable " + craftable);
        helper.succeed();
    }

    private static boolean crafts(GameTestHelper helper, String path, List<ItemStack> slots, ItemStack expected) {
        var level = helper.getLevel();
        var registered = level.getRecipeManager().byKey(Mc.gregtechId(path));
        if (registered.isEmpty()) return false;
//? if >=1.21.1 {
        /*var recipe = (net.minecraft.world.item.crafting.CraftingRecipe) registered.get().value();
        var grid = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, slots);
*///?} else {
        var recipe = (net.minecraft.world.item.crafting.CraftingRecipe) registered.get();
        var menu = new net.minecraft.world.inventory.AbstractContainerMenu(null, 0) {
            @Override public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player player, int index) {
                return ItemStack.EMPTY;
            }
            @Override public boolean stillValid(net.minecraft.world.entity.player.Player player) {
                return true;
            }
        };
        var grid = new net.minecraft.world.inventory.TransientCraftingContainer(menu, 3, 3);
        for (int slot = 0; slot < slots.size(); slot++) grid.setItem(slot, slots.get(slot));
//?}
        return recipe.matches(grid, level) == !expected.isEmpty()
                && ItemStack.matches(expected, recipe.assemble(grid, level.registryAccess()));
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void atlasKeepsDirectHeadCraftingAcrossMachineRefresh(GameTestHelper helper) {
        var atlas = new MaterialAtlas(ToolAssemblyCatalog.build(), Map.of(), helper.getLevel());
        var bronze = GTMaterialRegistry.get("Bronze");
        var head = GTItems.getStack(MaterialPrefix.toolHeadChisel, bronze);
        var page = atlas.pages(MaterialAtlas.Kind.MATERIAL).stream()
                .filter(p -> p.entry().material == bronze).findFirst().orElseThrow();
        var sharpening = SharpeningRecipes.entries().stream().filter(e -> e.recipe().itemOutputs.length > 0
                && e.recipe().itemOutputs[0].is(head.getItem())).findFirst().orElseThrow();
        for (int i = 0; i < 2; i++) {
            atlas.accept(sharpening.map(), sharpening.recipe(), 0);
            helper.assertTrue(page.entry().preview(head) instanceof MaterialAtlas.Assembly row
                            && row.tool() != null && row.tool().producesHead()
                            && row.id().equals(MaterialAtlas.toolId(row.tool()))
                            && crafts(helper, "tool_heads/chisel", row.grid(), head),
                    "bronze chisel head must preview direct crafting before and after refresh");
            atlas.clearMachineRecipes();
        }
        helper.succeed();
    }
}
