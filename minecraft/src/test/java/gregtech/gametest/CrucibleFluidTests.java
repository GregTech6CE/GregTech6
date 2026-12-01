package gregtech.gametest;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.content.block.machine.CrucibleFaucetBlock;
import gregtech.content.blockentity.machine.CrucibleFaucetBlockEntity;
import gregtech.content.blockentity.machine.MoldBasinBlockEntity;
import gregtech.content.food.GTFoodItems;
import gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.MoltenFluidHandler;
import gregtech.engine.fluid.MoltenMaterialUnits;
import gregtech.engine.fluid.PotionBottleHandler;
import gregtech.engine.machine.ITileEntityMold;
import gregtech.engine.machine.crucible.CrucibleContainerInteraction;
import gregtech.engine.machine.crucible.CrucibleMaterialStack;
import gregtech.engine.material.StoredMaterial;
import gregtech.engine.stack.NbtCompat;
import java.util.List;
import java.util.function.LongUnaryOperator;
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
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.templates.FluidTank;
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

    private static class TestContainer extends FluidTank implements IFluidHandlerItem {
        TestContainer() { super(1000); }
        @Override public ItemStack getContainer() { return new ItemStack(Items.BUCKET); }
    }

    private record TestMold(LongUnaryOperator receive) implements ITileEntityMold {
        @Override public boolean isMoldInputSide(int side) { return true; }
        @Override public long getMoldMaxTemperature() { return Long.MAX_VALUE; }
        @Override public long getMoldRequiredMaterialUnits() { return GTValues.U; }
        @Override public long fillMold(GTMaterial material, long amount, long temperature, int side) {
            return receive.applyAsLong(amount);
        }
        @Override public long getMoldContentAmount() { return 0; }
        @Override public GTMaterial getMoldContentMaterial() { return null; }
    }

    private static SmeltingCrucibleBlockEntity crucible(GameTestHelper helper) {
        var pos = helper.absolutePos(new BlockPos(1, 2, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "smelting_crucible_steel"));
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        return (SmeltingCrucibleBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void castingReservesMaterialAndSpaceUntilTheMoldSettles(GameTestHelper helper) {
        var crucible = crucible(helper);
        long initial = SmeltingCrucibleBlockEntity.MAX_AMOUNT;
        helper.assertTrue(crucible.addMaterialStacks(List.of(CrucibleMaterialStack.of(Materials.Mercury, initial)), 300),
                "the source starts full of liquid mercury");
        var handler = new MoltenFluidHandler(crucible);
        var mercury = GTFluids.stack("GenLiquid_Mercury", 1);
        long[] nestedReceipt = {0};
        var nestedMold = new TestMold(available -> nestedReceipt[0] += available);
        var outerMold = new TestMold(available -> {
            helper.assertTrue(available == initial, "the first mold may choose from the whole molten stack");
            helper.assertTrue(!crucible.fillMoldAtSide(nestedMold, 0, 0) && nestedReceipt[0] == 0,
                    "a mold callback cannot cast the reserved material again");
            helper.assertTrue(handler.drain(mercury, IFluidHandler.FluidAction.EXECUTE).isEmpty(),
                    "a fluid drain inside the callback cannot extract the reserved material");
            helper.assertTrue(handler.fill(mercury, IFluidHandler.FluidAction.EXECUTE) == 0
                            && !crucible.addMaterialStacks(List.of(CrucibleMaterialStack.of(Materials.Mercury, 1)), 300),
                    "the offer still occupies its space until the mold actually accepts it");
            return GTValues.U;
        });
        helper.assertTrue(crucible.fillMoldAtSide(outerMold, 0, 0)
                        && crucible.getCrucibleContentAmount() == initial - GTValues.U,
                "the crucible must pay only the one unit accepted by the mold");
        helper.assertTrue(!crucible.fillMoldAtSide(new TestMold(available -> 0), 0, 0)
                        && crucible.getCrucibleContentAmount() == initial - GTValues.U,
                "a refused offer returns in full");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void faucetPaysOnlyTheChargeAcceptedByARealBasin(GameTestHelper helper) {
        var crucible = crucible(helper);
        var level = helper.getLevel();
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

    @GameTest(template = "test_empty", batch = BATCH)
    public static void crucibleContainerChargesOnlyActuallyFilledWater(GameTestHelper helper) {
        var crucible = crucible(helper);
        var ratio = MoltenMaterialUnits.BUCKET;
        crucible.addMaterialStacks(List.of(CrucibleMaterialStack.of(Materials.Water, ratio.toUnits(100) + 1)), 300);
        var item = new TestContainer() {
            @Override public int fill(FluidStack fluid, FluidAction action) {
                return super.fill(action.execute() ? FluidCompat.copyWithAmount(fluid, 25) : fluid, action);
            }
        };
        int[] published = {0};
        var moved = CrucibleContainerInteraction.exchangeOne(crucible, item, false, () -> true, result -> published[0]++);
        helper.assertTrue(moved.getAmount() == 25 && item.getFluidAmount() == 25 && published[0] == 1,
                "the container accepts and publishes 25 of its simulated 100 mB");
        helper.assertTrue(crucible.getCrucibleContentAmount() == ratio.toUnits(75) + 1,
                "75 mB and the original sub-mB remainder stay in the crucible");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void crucibleRejectsStagedContainerAfterNestedDrain(GameTestHelper helper) {
        var crucible = crucible(helper);
        var molten = new MoltenFluidHandler(crucible);
        molten.fill(new FluidStack(Fluids.WATER, 100), FluidCompat.EXECUTE);
        var item = new TestContainer() {
            @Override public int fill(FluidStack fluid, FluidAction action) {
                if (action.execute()) molten.drain(90, FluidCompat.EXECUTE);
                return super.fill(fluid, action);
            }
        };
        int[] published = {0};
        var moved = CrucibleContainerInteraction.exchangeOne(crucible, item, false, () -> true, result -> published[0]++);
        helper.assertTrue(moved.isEmpty() && published[0] == 0 && molten.getFluidInTank(0).getAmount() == 10,
                "only the nested 90 mB left; the staged 100 mB item was never delivered");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void crucibleContainerPoursOnlyActualLavaAndMixesItsHeat(GameTestHelper helper) {
        var crucible = crucible(helper);
        var item = new TestContainer() {
            @Override public FluidStack drain(FluidStack request, FluidAction action) {
                return super.drain(action.execute() ? FluidCompat.copyWithAmount(request, 25) : request, action);
            }
        };
        item.fill(new FluidStack(Fluids.LAVA, 100), FluidCompat.EXECUTE);
        int[] published = {0};
        var moved = CrucibleContainerInteraction.exchangeOne(crucible, item, true, () -> true, result -> published[0]++);
        helper.assertTrue(moved.getAmount() == 25 && item.getFluidAmount() == 75 && published[0] == 1,
                "the supplier delivers 25 mB of its 100 mB offer");
        helper.assertTrue(crucible.getCrucibleContentAmount() == MoltenMaterialUnits.LAVA.toUnits(25),
                "the accepted lava uses its nine-material-units-per-bucket ratio");
        var pos = crucible.getBlockPos().east();
        helper.getLevel().setBlockAndUpdate(pos, crucible.getBlockState());
        var reference = (SmeltingCrucibleBlockEntity) helper.getLevel().getBlockEntity(pos);
        new MoltenFluidHandler(reference).fill(new FluidStack(Fluids.LAVA, 25), FluidCompat.EXECUTE);
        helper.assertTrue(crucible.getTemperature() == reference.getTemperature(), "only the delivered lava contributes heat");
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
