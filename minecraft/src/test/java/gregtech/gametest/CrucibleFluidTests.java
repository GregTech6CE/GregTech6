package gregtech.gametest;

import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.food.GTFoodItems;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTTanks;
import gregtech.engine.capability.BlockCapabilities;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.FluidContainerInteraction;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.MoltenFluidHandler;
import gregtech.engine.fluid.PotionBottleHandler;
import gregtech.engine.stack.StackCompat;
import gregtech.platform.Mc;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Finite bottles and material-only crucibles must not discard or invent stack data. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CrucibleFluidTests {
    private static final String BATCH = "crucible_fluid";
    private static final int MERCURY = 144;

    private CrucibleFluidTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void onlyPlainWaterBottlesCanBeEmptied(GameTestHelper helper) {
        var plain = FluidCompat.waterBottle();
        var named = plain.copy();
        Mc.setCustomName(named, Component.literal("Sample"));
        var dyed = plain.copy();
        var brew = plain.copy();
        var speed = new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200);
//? if >=1.21.1 {
        /*var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        dyed.set(DataComponents.POTION_CONTENTS,
                new PotionContents(Optional.of(Potions.WATER), Optional.of(0x123456), List.of()));
        brew.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.WATER).withEffectAdded(speed));
*///?} else {
        var player = helper.makeMockPlayer();
        dyed.getOrCreateTag().putInt("CustomPotionColor", 0x123456);
        net.minecraft.world.item.alchemy.PotionUtils.setCustomEffects(brew, List.of(speed));
//?}
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, GTTanks.DRUM_BRONZE.get().defaultBlockState());
        var tank = BlockCapabilities.fluidHandler(level, pos, Direction.UP);
        var hand = InteractionHand.MAIN_HAND;
        var water = new FluidStack(Fluids.WATER, 250);
        for (var bottle : List.of(named, dyed, brew, plain)) {
            boolean allowed = bottle == plain;
            var expected = allowed ? new ItemStack(Items.GLASS_BOTTLE) : bottle;
            var handler = StackCompat.fluidHandlerOrThrow(bottle.copy());
            var preview = handler.drain(250, IFluidHandler.FluidAction.SIMULATE);
            helper.assertTrue(preview.getAmount() == (allowed ? 250 : 0)
                    && StackCompat.sameItem(handler.getContainer(), bottle), "preview preserves " + bottle);
            var drained = handler.drain(water, IFluidHandler.FluidAction.EXECUTE);
            helper.assertTrue((allowed ? FluidCompat.matches(water, drained) : drained.isEmpty())
                    && StackCompat.sameItem(handler.getContainer(), expected), "item capability: " + bottle);
            var row = MachineRecipeMaps.Canner.findRecipe(List.of(bottle), List.of(), false, 1, 1);
            helper.assertTrue((row != null) == allowed, "canner: " + bottle);
            player.setItemInHand(hand, bottle.copy());
            helper.assertTrue(FluidContainerInteraction.use(player, hand, tank) == allowed
                    && StackCompat.sameItem(player.getItemInHand(hand), expected)
                    && tank.getFluidInTank(0).amount() == (allowed ? 250 : 0), "hand pour: " + bottle);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void crucibleDoesNotCopyDrainRequestData(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("smelting_crucible_ceramic")).defaultBlockState());
        var tank = BlockCapabilities.fluidHandler(level, pos, Direction.UP);
        var simulate = GTFluidHandler.FluidAction.SIMULATE;
        var execute = GTFluidHandler.FluidAction.EXECUTE;
        helper.assertTrue(tank.fill(FluidAmount.of(Fluids.WATER, 1000), execute) == 1000, "one unit of water");
        var water = FluidAmount.of(Fluids.WATER, 250);
        var taggedNative = FluidCompat.toNative(water);
//? if >=1.21.1 {
        /*taggedNative.set(DataComponents.CUSTOM_NAME, Component.literal("X"));
*///?} else {
        taggedNative.getOrCreateTag().putString("sample", "X");
//?}
        var tagged = FluidCompat.fromNative(taggedNative);
        helper.assertTrue(tank.drain(tagged, simulate).isEmpty() && tank.drain(tagged, execute).isEmpty(),
                "a material cannot supply the requested data");
        helper.assertTrue(FluidCompat.matches(tank.drain(250, simulate), water)
                && FluidCompat.matches(tank.drain(water, simulate), water)
                && tank.getFluidInTank(0).amount() == 1000, "rejection and simulation leave the crucible intact");
        var flowing = FluidAmount.of(Fluids.FLOWING_WATER, 250);
        helper.assertTrue(FluidCompat.matches(tank.drain(water, execute), water)
                && FluidCompat.matches(tank.drain(flowing, execute), flowing)
                && FluidCompat.matches(tank.drain(250, execute), water)
                && FluidCompat.matches(tank.getFluidInTank(0), water), "three withdrawals leave one plain portion");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void glassBottleFillsFromCrucibleMercury(GameTestHelper helper) {
        Item bottle = GTFoodItems.itemOrNull("mercury_bottle");
        helper.assertTrue(bottle != null, "mercury_bottle is registered");
        var handler = new PotionBottleHandler(new ItemStack(Items.GLASS_BOTTLE));
        helper.assertTrue(
                handler.fill(GTFluids.stack("GenLiquid_Mercury", MERCURY - 1), IFluidHandler.FluidAction.SIMULATE) == 0,
                "a partial material unit does not fill the bottle");
        int filled = handler.fill(GTFluids.stack("GenLiquid_Mercury", MERCURY), IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(filled == MERCURY, "the glass bottle takes one material unit of mercury");
        helper.assertTrue(handler.getContainer().is(bottle), "the filled container is mercury_bottle");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void mercuryBottlePoursBackIntoTheCrucible(GameTestHelper helper) {
        Item bottle = GTFoodItems.itemOrNull("mercury_bottle");
        helper.assertTrue(bottle != null, "mercury_bottle is registered");
        var handler = new PotionBottleHandler(new ItemStack(bottle));
        FluidStack contents = handler.drain(MERCURY, IFluidHandler.FluidAction.SIMULATE);
        helper.assertTrue(contents.getAmount() == MERCURY, "the bottle holds one material unit");
        helper.assertTrue(MoltenFluidHandler.material(FluidCompat.fromNative(contents)) != null, "the crucible accepts the bottle contents");
        helper.succeed();
    }
}
