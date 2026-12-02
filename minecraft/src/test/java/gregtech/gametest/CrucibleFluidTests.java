package gregtech.gametest;

import gregtech.api.material.GTValues;
import gregtech.content.block.machine.CrucibleFaucetBlock;
import gregtech.content.blockentity.machine.CrucibleFaucetBlockEntity;
import gregtech.content.blockentity.machine.MoldBasinBlockEntity;
import gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity;
import gregtech.content.food.GTFoodItems;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.MoltenFluidHandler;
import gregtech.engine.fluid.PotionBottleHandler;
import gregtech.engine.material.StoredMaterial;
import gregtech.engine.stack.NbtCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * The crucible and the mercury bottle must address the same fluid. GT6 creates mercury as one
 * ordinary liquid, and its bottle holds one material unit (144 mB) rather than a 250 mB drink.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CrucibleFluidTests {
    private static final String BATCH = "crucible_fluid";
    private static final int MERCURY = 144;

    private CrucibleFluidTests() {}

    @GameTest(template = "test_empty", batch = BATCH)
    public static void faucetPaysOnlyTheChargeAcceptedByARealBasin(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 2, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "smelting_crucible_steel"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var crucible = (SmeltingCrucibleBlockEntity) level.getBlockEntity(pos);
        var saved = new CompoundTag();
        saved.putLong("gt.temperature", 1400);
        var charge = new CompoundTag();
        StoredMaterial.writeStack(charge, Materials.Copper, 10L * GTValues.U);
        var entries = new ListTag();
        entries.add(charge);
        saved.put("gt.materials", entries);
        NbtCompat.loadBlockEntity(crucible, saved, level.registryAccess());
        var faucetPos = crucible.getBlockPos().east();
        var faucetBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "crucible_faucet_steel"));
        level.setBlockAndUpdate(faucetPos, faucetBlock.defaultBlockState().setValue(CrucibleFaucetBlock.FACING, Direction.WEST));
        var faucet = (CrucibleFaucetBlockEntity) level.getBlockEntity(faucetPos);
        var basinBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "mold_basin_stainless_steel"));
        level.setBlockAndUpdate(faucetPos.below(), basinBlock.defaultBlockState());
        var basin = (MoldBasinBlockEntity) level.getBlockEntity(faucetPos.below());
        helper.assertTrue(faucet.pullFromCrucible()
                        && basin.getMoldContentMaterial() == Materials.Copper && basin.getMoldContentAmount() == 9L * GTValues.U
                        && crucible.getCrucibleContentAmount() == GTValues.U,
                "the basin receives its nine-unit charge and the crucible retains the tenth unit");
        helper.assertTrue(!faucet.pullFromCrucible() && crucible.getCrucibleContentAmount() == GTValues.U,
                "the full basin cannot charge the crucible again");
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
        helper.assertTrue(MoltenFluidHandler.material(contents) != null, "the crucible accepts the bottle contents");
        helper.succeed();
    }
}
