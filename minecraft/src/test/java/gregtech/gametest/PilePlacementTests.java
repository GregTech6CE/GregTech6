package gregtech.gametest;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.block.misc.PileBlock;
import gregtech.content.block.misc.PileItemExpireHandler;
import gregtech.content.blockentity.misc.PileBlockEntity;
import gregtech.content.item.SneakPlacementHandler;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.testcompat.TestGameCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class PilePlacementTests {
    private PilePlacementTests() {}

    @GameTest(template = "test_empty", batch = "material_pile", timeoutTicks = 20)
    public static void sneakPlacementPreservesNamedIngotsAndOnlyMergesIdenticalData(GameTestHelper helper) {
        var level = helper.getLevel();
        var floor = helper.absolutePos(new BlockPos(1, 0, 1));
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        var hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
        var player = TestGameCompat.mockPlayer(helper);
        player.setShiftKeyDown(true);
        var named = namedGold();
        helper.assertTrue(MaterialEquivalence.pureForm(named) == null, "renamed ingots are not plain substitutes");

        var packed = named.copy();
        var items = new ListTag();
        items.add(NbtCompat.saveItem(new ItemStack(Items.DIAMOND), level.registryAccess()));
        StackData.update(packed, tag -> tag.put("Items", items));
        player.setItemInHand(InteractionHand.MAIN_HAND, packed);
        helper.assertTrue(!SneakPlacementHandler.tryPlace(level, player, InteractionHand.MAIN_HAND, hit).consumesAction()
                        && level.isEmptyBlock(floor.above()) && packed.getCount() == 4,
                "stored contents must prevent piling, without consuming the stack");

        player.setItemInHand(InteractionHand.MAIN_HAND, named.copy());
        helper.assertTrue(SneakPlacementHandler.tryPlace(level, player, InteractionHand.MAIN_HAND, hit).consumesAction()
                        && player.getMainHandItem().isEmpty(),
                "sneak placement must consume all four named gold ingots");
        var pile = (PileBlockEntity) level.getBlockEntity(floor.above());
        helper.assertTrue(pile != null && pile.kind() == PileBlock.Kind.INGOT && ItemStack.matches(pile.stored(), named),
                "the placed pile preserves the original item, count and custom name");
        var other = named.copy();
        Mc.setCustomName(other, Component.literal("Unlucky"));
        helper.assertTrue(pile.add(new ItemStack(Items.GOLD_INGOT)) == 0 && pile.add(other) == 0 && pile.count() == 4,
                "unnamed and differently named gold must not merge into a named pile");
        helper.assertTrue(pile.add(named.copyWithCount(1)) == 1 && ItemStack.matches(pile.take(5), named.copyWithCount(5)),
                "identically named gold can merge and be taken back intact");
        level.removeBlock(floor.above(), false);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_pile", timeoutTicks = 20)
    public static void expiringNamedIngotsBecomeAPileWithoutLosingTheirName(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var center = Vec3.atCenterOf(pos);
        var named = namedGold();
        var entity = new ItemEntity(level, center.x, center.y, center.z, named.copy());
        helper.assertTrue(PileItemExpireHandler.onItemExpire(entity) == 0 && entity.isRemoved(),
                "expiry transfers all named ingots and discards the original entity");
        helper.assertTrue(level.getBlockEntity(pos) instanceof PileBlockEntity pile
                        && pile.kind() == PileBlock.Kind.INGOT && ItemStack.matches(pile.take(4), named),
                "the expiry pile returns all four named ingots");
        level.removeBlock(pos, false);
        helper.succeed();
    }

    private static ItemStack namedGold() {
        var named = new ItemStack(Items.GOLD_INGOT, 4);
        Mc.setCustomName(named, Component.literal("Lucky"));
        return named;
    }
}
