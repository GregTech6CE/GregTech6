package gregtech.gametest;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.BlockEntityData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class BlockLootModifierTests {
    private BlockLootModifierTests() {}

    @GameTest(template = "test_empty", batch = "block_loot")
    public static void globalModifierAddsOneUnmodifiedByproduct(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = Mc.block(Mc.gregtechId("heat_exchanger_main"));
        var state = block.defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var owner = level.getBlockEntity(pos);
        var normal = Block.getDrops(state, level, pos, owner);
        // NeoForge's built-in add_table rolls the test receiver's wooden-hoe branch.
        var modified = Block.getDrops(state, level, pos, owner, null, new ItemStack(Items.WOODEN_HOE));
        helper.assertTrue(
                normal.size() == 1
                        && modified.size() == 2
                        && modified.stream()
                                .anyMatch(drop -> drop.is(block.asItem())
                                        && BlockEntityData.readOrEmpty(drop).contains("gt.eff"))
                        && modified.stream().anyMatch(drop -> drop.is(Items.APPLE) && !BlockEntityData.has(drop)),
                "modifier result lost, repeated or contaminated with block data: " + modified);
        helper.succeed();
    }
}
