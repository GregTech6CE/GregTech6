package gregtech.gametest;

import gregtech.content.blockentity.FluidSpringBlockEntity;
import gregtech.content.registry.GTFluidSprings;
import gregtech.engine.stack.NbtCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class FluidSpringTests {
    private FluidSpringTests() {}

    @GameTest(template = "test_empty", batch = "fluid_springs")
    public static void lavaSpringReplacesFreeWaterButNotWaterloggedSlabs(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var target = pos.above();
        level.setBlockAndUpdate(pos, GTFluidSprings.byFluid("minecraft:lava").defaultBlockState());
        var spring = (FluidSpringBlockEntity) level.getBlockEntity(pos);
        var slab = Blocks.STONE_SLAB.defaultBlockState();
        var wetSlab = slab.setValue(BlockStateProperties.WATERLOGGED, true);
        level.setBlockAndUpdate(target, wetSlab);
        spring.tick();
        helper.assertFalse(spring.active(), "water in a slab is not open headspace");
        level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
        spring.tick();
        helper.assertTrue(spring.active(), "spring activates under air");
        level.setBlockAndUpdate(target, slab);
        helper.assertTrue(!spring.emit() && level.getBlockState(target).equals(slab), "dry slab remains");
        level.setBlockAndUpdate(target, wetSlab);
        helper.assertTrue(!spring.emit() && level.getBlockState(target).equals(wetSlab), "wet slab remains");
        level.setBlockAndUpdate(target, Blocks.WATER.defaultBlockState());
        helper.assertTrue(spring.emit() && level.getBlockState(target).is(Blocks.LAVA), "free water is replaceable");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "fluid_springs")
    public static void activeSpringKeepsWaterloggedChestAfterReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var target = pos.above();
        var state = GTFluidSprings.FLUID_SPRING.get().defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var spring = (FluidSpringBlockEntity) level.getBlockEntity(pos);
        // The legacy water source can roll every tick, without changing a fixed spring's rate.
        spring.setSpring("minecraft:water", 1);
        spring.tick();
        helper.assertTrue(spring.active() && level.getBlockState(target).is(Blocks.WATER), "spring fills air");
        var saved = NbtCompat.saveWithoutMetadata(spring, level.registryAccess());
        level.removeBlock(pos, false);
        level.setBlockAndUpdate(pos, state);
        var restored = (FluidSpringBlockEntity) level.getBlockEntity(pos);
        NbtCompat.loadBlockEntity(restored, saved, level.registryAccess());
        helper.assertTrue(restored.active() && restored.amount() == 1, "active spring reloads");
        var wetChest = Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        level.setBlockAndUpdate(target, wetChest);
        var chest = (ChestBlockEntity) level.getBlockEntity(target);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 3));
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(level.getBlockState(target).equals(wetChest) && level.getBlockEntity(target) == chest
                            && chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == 3,
                    "server ticks must leave the chest and its inventory in place");
            level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(level.getBlockState(target).is(Blocks.WATER), "server ticks refill the open outlet");
                helper.succeed();
            });
        });
    }
}
