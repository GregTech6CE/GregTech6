package gregtech.gametest;

import gregtech.GregTechConfig;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.ComponentCoverRuntime;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.registry.GTTanks;
import gregtech.content.transport.pipe.fluid.FluidPipeBlock;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.content.world.GarbageData;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.FluidEndpoint;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.FluidTransferAccess;
import gregtech.engine.fluid.FluidTransferSource;
import gregtech.engine.fluid.FluidTransfers;
import gregtech.engine.fluid.PendingFluidTransfers;
import gregtech.engine.fluid.PendingFluidTransfers.Port;
import gregtech.engine.machine.MachineAutoIO;
import gregtech.engine.stack.NbtCompat;
import gregtech.engine.stack.StackCompat;
import java.util.Arrays;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class FluidTransferAuditTests {
    private static final String BATCH = "audit_fluid_transfers";

    private FluidTransferAuditTests() {}

    @GameTest(template = "test_empty", batch = BATCH)
    public static void sharedPipePreservesFallbackAcrossOpenAndClosedFaces(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var water = new FluidStack(Fluids.WATER, 250);
        try {
            GregTechConfig.overrideFluidDistributionForTesting(GregTechConfig.FluidDistribution.LOCAL);
            var pipe = placePipe(helper, pos);
            helper.assertTrue(pipe.fill(water, FluidAction.EXECUTE) == 250, "The pipe starts with 250 mB");
            var endpoint = FluidEndpoint.capture(level, pos, Direction.EAST);
            var opened = endpoint.resolve();
            var receiver = new FluidTank(100);
            helper.assertTrue(move(helper, pos, endpoint::resolve, () -> receiver, 250) == 100
                            && pipe.getFluidInTank(0).getAmount() == 150 && receiver.getFluidAmount() == 100,
                    "The open LOCAL port debits the physical tank by the actual receipt");

            GregTechConfig.overrideFluidDistributionForTesting(GregTechConfig.FluidDistribution.SHARED);
            level.setBlock(pos, pipe.getBlockState().setValue(FluidPipeBlock.propFor(Direction.EAST), false), Block.UPDATE_CLIENTS);
            helper.assertTrue(Integer.valueOf(0).equals(FluidTransferAccess.offerReserved(opened, water, FluidStack::getAmount))
                            && pipe.getFluidInTank(0).getAmount() == 150,
                    "A cached closed face refuses the offer without debiting the pipe");
            level.setBlock(pos, pipe.getBlockState().setValue(FluidPipeBlock.propFor(Direction.EAST), true), Block.UPDATE_CLIENTS);
            helper.assertTrue(FluidTransferAccess.offerReserved(endpoint.resolve(), water, FluidStack::getAmount) == null,
                    "An open shared face signals the ordinary-handler fallback");
            var sharedReceiver = new FluidTank(250);
            helper.assertTrue(move(helper, pos, endpoint::resolve, () -> sharedReceiver, 250) == 150
                            && pipe.getFluidInTank(0).isEmpty() && sharedReceiver.getFluidAmount() == 150,
                    "The fallback drains the shared pool through the open face");
        } finally {
            GregTechConfig.overrideFluidDistributionForTesting(null);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void externalPipeOfferSettlesAfterTrueDismantling(GameTestHelper helper) {
        checkPipeRemovalInExecution(helper, true);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void externalPipeOfferRetainsContentsAfterEntityRemoval(GameTestHelper helper) {
        checkPipeRemovalInExecution(helper, false);
        helper.succeed();
    }

    private static void checkPipeRemovalInExecution(GameTestHelper helper, boolean dismantle) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        try {
            GregTechConfig.overrideFluidDistributionForTesting(GregTechConfig.FluidDistribution.LOCAL);
            var pipe = placePipe(helper, pos);
            var water = new FluidStack(Fluids.WATER, 250);
            var garbage = GarbageData.get(level);
            int before = garbageAmount(garbage, water);
            helper.assertTrue(pipe.fill(water, FluidAction.EXECUTE) == 250, "The source starts with 250 mB");
            var endpoint = FluidEndpoint.capture(level, pos, Direction.EAST);
            var receiver = new FluidTank(250) {
                @Override public int fill(FluidStack incoming, FluidAction action) {
                    if (action.simulate()) return super.fill(incoming, action);
                    int accepted = super.fill(FluidCompat.copyWithAmount(incoming, 100), action);
                    if (dismantle) level.removeBlock(pos, false);
                    else level.removeBlockEntity(pos);
                    return accepted;
                }
            };
            int moved = move(helper, pos, endpoint::resolve, () -> receiver, 250);
            helper.assertTrue(moved == 100 && receiver.getFluidAmount() == 100
                            && pipe.isRemoved() && level.isEmptyBlock(pos) == dismantle,
                    "The receiver takes 100 mB and the callback removes the chosen source");
            int remaining = pipe.getFluidInTank(0).getAmount();
            int discarded = garbageAmount(garbage, water) - before;
            helper.assertTrue(remaining == (dismantle ? 0 : 150) && discarded == (dismantle ? 150 : 0),
                    "The 150 mB settle to the live block's tank or garbage after dismantling, remaining="
                            + remaining + ", garbage delta=" + discarded);
        } finally {
            GregTechConfig.overrideFluidDistributionForTesting(null);
        }
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void reservedOfferKeepsShortReceiptsAndIsolatesMissingReceipts(GameTestHelper helper) {
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var water = new FluidStack(Fluids.WATER, 250);
        var source = new FluidTankGT(250);
        source.fill(water, FluidAction.EXECUTE);
        var rejected = new FluidTank(250, fluid -> false);
        helper.assertTrue(move(helper, pos, () -> source, () -> rejected, 250) == 0
                        && source.availableFluid().getAmount() == 250,
                "A refusal releases the full offer");
        var error = new IllegalStateException("fixture receiver failure");
        var failedQuote = new FluidTank(250) {
            @Override public int fill(FluidStack incoming, FluidAction action) { throw error; }
        };
        try {
            move(helper, pos, () -> source, () -> failedQuote, 250);
            helper.fail("The failed quote should throw");
        } catch (IllegalStateException failure) {
            helper.assertTrue(failure == error && source.availableFluid().getAmount() == 250
                            && balance(helper, pos, water, true) == 0,
                    "A simulation failure releases the whole offer without any uncertain balance");
        }
        var written = new FluidTankGT(100).setOnChanged(() -> { throw error; });
        try {
            move(helper, pos, () -> source, () -> written, 250);
            helper.fail("The write should throw after storing the quoted 100 mB");
        } catch (IllegalStateException failure) {
            helper.assertTrue(failure == error && written.getAmount() == 100,
                    "The real receiver wrote the quoted 100 mB and the original failure propagated");
        }
        helper.assertTrue(source.availableFluid().getAmount() == 150 && balance(helper, pos, water, true) == 100,
                "Only the attempted 100 mB are isolated, available=" + source.availableFluid().getAmount());
        var second = new FluidTank(250);
        helper.assertTrue(move(helper, pos, () -> source, () -> second, 250) == 150
                        && source.isEmpty() && second.getFluidAmount() == 150
                        && move(helper, pos, () -> source, () -> second, 250) == 0
                        && balance(helper, pos, water, true) == 100,
                "The pending attempt cannot be replayed, and the 150 mB that stayed in the source remain usable");
        source.fill(water, FluidAction.EXECUTE);
        var shortReceiver = new FluidTank(250) {
            @Override public int fill(FluidStack incoming, FluidAction action) {
                return super.fill(action.execute() ? FluidCompat.copyWithAmount(incoming, 100) : incoming, action);
            }
        };
        helper.assertTrue(move(helper, pos, () -> source, () -> shortReceiver, 250) == 100
                        && source.availableFluid().getAmount() == 150 && shortReceiver.getFluidAmount() == 100,
                "A reported short receipt leaves the actual remainder available in the source");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void failingSourceNotificationStillKeepsMissingReceipt(GameTestHelper helper) {
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var water = new FluidStack(Fluids.WATER, 250);
        var source = new FluidTankGT(250);
        source.fill(water, FluidAction.EXECUTE);
        var receiverFailure = new IllegalStateException("fixture receiver failure");
        var sourceFailure = new IllegalStateException("fixture source notification failure");
        var receiver = new FluidTankGT(100).setOnChanged(() -> { throw receiverFailure; });
        source.setOnChanged(() -> { throw sourceFailure; });
        try {
            move(helper, pos, () -> source, () -> receiver, 250);
            helper.fail("Both fixture notifications should throw");
        } catch (IllegalStateException failure) {
            helper.assertTrue(failure == receiverFailure && receiver.getAmount() == 100,
                    "The receiver failure remains the original exception after storing 100 mB");
        }
        helper.assertTrue(source.availableFluid().getAmount() == 150 && balance(helper, pos, water, true) == 100,
                "The persistent missing receipt remains available for reconciliation");
        helper.assertTrue(java.util.Arrays.asList(receiverFailure.getSuppressed()).contains(sourceFailure),
                "The original failure also reports the failed source notification");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void explicitExecutionIsolatesOfferWhileBareFailureReleasesIt(GameTestHelper helper) {
        var water = new FluidStack(Fluids.WATER, 250);
        var source = new FluidTankGT(250);
        source.fill(water, FluidAction.EXECUTE);
        var preparationFailure = new IllegalStateException("fixture preparation failure");
        try {
            source.transferOut(water, untouched -> { throw preparationFailure; });
            helper.fail("The preparation callback should throw before writing any fluid");
        } catch (IllegalStateException failure) {
            helper.assertTrue(failure == preparationFailure && source.availableFluid().getAmount() == 250,
                    "A bare callback with no execution step releases the original 250 mB");
        }
        var executionFailure = new IllegalStateException("fixture execution failure");
        var written = new FluidTankGT(250).setOnChanged(() -> { throw executionFailure; });
        try {
            MachineAutoIO.pushFluid(source, written, FluidCompat.copyWithAmount(water, 100));
            helper.fail("The receiver callback should throw after writing 100 mB");
        } catch (IllegalStateException failure) {
            helper.assertTrue(failure == executionFailure && written.getAmount() == 100
                            && source.availableFluid().getAmount() == 150,
                    "An ongoing external write can have spent its 100 mB even when the receipt is missing");
            helper.assertTrue(Arrays.stream(failure.getSuppressed()).anyMatch(
                            detail -> detail instanceof FluidTransferSource.UnconfirmedReceipt receipt
                                    && receipt.attempted().getAmount() == 100),
                    "A caller with no server route receives the unconfirmed attempt with the original exception");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void directOutputRecordsAnUnknownReceiptWithoutReplay(GameTestHelper helper) {
        var level = helper.getLevel();
        var state = GTTanks.DRUM_BRONZE.get().defaultBlockState();
        var water = new FluidStack(Fluids.WATER, 250);
        for (int written : new int[] {0, 40}) {
            var pos = helper.absolutePos(new BlockPos(2, 2, written == 0 ? 1 : 3));
            var destination = pos.east();
            level.setBlockAndUpdate(pos, state);
            level.setBlockAndUpdate(destination, state);
            var drum = (TankBlockEntity) level.getBlockEntity(pos);
            var source = drum.getFluidTank();
            source.fill(water, FluidAction.EXECUTE);
            var failure = new IllegalStateException("fixture receipt missing");
            class Receiver extends TankBlockEntity {
                private boolean missingReceipt;

                Receiver() { super(destination, state); }

                @Override public void setChanged() {
                    if (missingReceipt) throw new IllegalStateException("fixture owner notification failure");
                    super.setChanged();
                }

                @Override public int fill(FluidStack incoming, FluidAction action) {
                    if (action.simulate()) return super.fill(incoming, action);
                    if (written > 0) super.fill(FluidCompat.copyWithAmount(incoming, written), action);
                    missingReceipt = true;
                    throw failure;
                }
            }
            var receiver = new Receiver();
            level.removeBlockEntity(destination);
            level.setBlockEntity(receiver);
            var target = FluidEndpoint.capture(level, destination, Direction.WEST);
            try {
                MachineAutoIO.pushFluid(drum, Direction.EAST, target, source, target.resolve(),
                        FluidCompat.copyWithAmount(water, 100));
                helper.fail("External execution should throw");
            } catch (IllegalStateException thrown) {
                helper.assertTrue(thrown == failure, "The original exception reaches the caller");
            } finally {
                receiver.missingReceipt = false;
            }
            helper.assertTrue(source.getAmount() == 150 && receiver.getFluidInTank(0).getAmount() == written
                            && balance(helper, pos, water, true) == 100,
                    "The 100 mB without a receipt are retained for reconciliation, with " + written + " mB observed");
            var saved = PendingFluidTransfers.get(level).write(new CompoundTag(), level.registryAccess());
            level.getDataStorage().set("gt6ce_pending_fluid_transfers",
                    PendingFluidTransfers.load(saved, level.registryAccess()));
            var laterReceiver = new FluidTank(250);
            helper.assertTrue(move(helper, pos, () -> source, () -> laterReceiver, 250) == 150
                            && laterReceiver.getFluidAmount() == 150 && balance(helper, pos, water, true) == 100
                            && move(helper, pos, () -> source, () -> laterReceiver, 250) == 0,
                    "After reload only the 150 mB outside the uncertain attempt are sent");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void sealingSourceDuringNativeTargetLookupRevokesItsOffer(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var state = GTTanks.DRUM_BRONZE.get().defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        level.setBlockAndUpdate(pos.east(), state);
        var drum = (TankBlockEntity) level.getBlockEntity(pos);
        var water = new FluidStack(Fluids.WATER, 250);
        helper.assertTrue(drum.fill(water, FluidAction.EXECUTE) == 250, "The drum starts with 250 mB");
        class Receiver extends TankBlockEntity {
            boolean quoted, sealed;
            int executions;

            Receiver() { super(pos.east(), state); }

            private void closeSourceAfterQuote() {
                if (quoted && !sealed) {
                    sealed = true;
                    drum.toggleSoftHammerState();
                }
            }

//? if >=1.21.1 {
            /*@Override public IFluidHandler capabilityHandler(Direction side) {
                closeSourceAfterQuote();
                return super.capabilityHandler(side);
            }
*///?} else {
            @Override public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
                if (capability == ForgeCapabilities.FLUID_HANDLER) closeSourceAfterQuote();
                return super.getCapability(capability, side);
            }
//?}

            @Override public int fill(FluidStack incoming, FluidAction action) {
                if (action.simulate()) quoted = true;
                if (action.execute()) executions++;
                return super.fill(incoming, action);
            }
        }
        var receiver = new Receiver();
        level.removeBlockEntity(pos.east());
        level.setBlockEntity(receiver);
        var from = FluidEndpoint.capture(level, pos, Direction.EAST);
        var target = FluidEndpoint.capture(level, pos.east(), Direction.WEST);
        int moved = move(helper, pos, from::resolve, target::resolve, 250);
        helper.assertTrue(receiver.quoted && receiver.sealed && drum.getSoftHammerState()
                        && moved == 0 && drum.getFluidTank().getAmount() == 250
                        && receiver.getFluidInTank(0).isEmpty() && receiver.executions == 0,
                "The last capability lookup sealed the drum, moved=" + moved);
        drum.toggleSoftHammerState();
        helper.assertTrue(move(helper, pos, from::resolve, target::resolve, 250) == 250
                        && drum.getFluidTank().isEmpty()
                        && receiver.getFluidInTank(0).getAmount() == 250 && receiver.executions == 1,
                "The same endpoints still fill normally after reopening");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void removingInputPumpDuringNativeSourceLookupCancelsItsDelivery(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var state = GTTanks.DRUM_BRONZE.get().defaultBlockState();
        var side = Direction.EAST;
        var pump = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "compact_electric_pump_ulv"));
        level.setBlockAndUpdate(pos, state);
        level.setBlockAndUpdate(pos.east(), state);
        class Receiver extends TankBlockEntity {
            boolean quoted;
            int executions;

            Receiver() { super(pos, state); }

            @Override public int fill(FluidStack incoming, FluidAction action) {
                if (action.simulate()) quoted = true;
                if (action.execute()) executions++;
                return super.fill(incoming, action);
            }
        }
        var receiver = new Receiver();
        class Source extends TankBlockEntity {
            boolean removedPump;

            Source() { super(pos.east(), state); }

            private void removePumpAfterQuote() {
                if (receiver.quoted && !removedPump) {
                    removedPump = true;
                    helper.assertTrue(receiver.removeCover(side).is(pump), "The source lookup removed the original pump");
                }
            }

//? if >=1.21.1 {
            /*@Override public IFluidHandler capabilityHandler(Direction face) {
                removePumpAfterQuote();
                return super.capabilityHandler(face);
            }
*///?} else {
            @Override public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction face) {
                if (capability == ForgeCapabilities.FLUID_HANDLER) removePumpAfterQuote();
                return super.getCapability(capability, face);
            }
//?}
        }
        var source = new Source();
        level.removeBlockEntity(pos);
        level.setBlockEntity(receiver);
        level.removeBlockEntity(pos.east());
        level.setBlockEntity(source);
        helper.assertTrue(receiver.attachCover(side, new ItemStack(pump)), "The pump attaches to the receiver");
        CoverStackData.putInt(receiver.getCover(side), ComponentCoverRuntime.VISUAL, 1);
        helper.assertTrue(source.fill(new FluidStack(Fluids.WATER, 250), FluidAction.EXECUTE) == 250,
                "The source starts with 250 mB");

        ComponentCoverRuntime.tick(receiver, side, 5);
        helper.assertTrue(source.removedPump && receiver.getCover(side).isEmpty()
                        && level.getBlockEntity(pos) == receiver && level.getBlockEntity(pos.east()) == source,
                "The final source lookup removed only the pump");
        helper.assertTrue(source.getFluidTank().getAmount() == 250
                        && receiver.getFluidTank().isEmpty() && receiver.executions == 0,
                "The removed pump leaves 250 mB at the source without a receiver write");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void removingPressureValveDuringQuoteCancelsItsDelivery(GameTestHelper helper) {
        var level = helper.getLevel();
        var block = (FluidPipeBlock) BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "pipe_tiny_copper"));
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var pipe = (FluidPipeBlockEntity) level.getBlockEntity(pos);
        var valve = new ItemStack(BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", CoverUtilityBehaviors.PRESSURE_VALVE)));
        helper.assertTrue(pipe.attachCover(Direction.EAST, valve), "The empty pipe accepts the valve");
        var drumState = GTTanks.DRUM_BRONZE.get().defaultBlockState();
        level.setBlockAndUpdate(pos.east(), drumState);
        class Receiver extends TankBlockEntity {
            boolean removedValve;
            int executions;

            Receiver() { super(pos.east(), drumState); }

            @Override public int fill(FluidStack incoming, FluidAction action) {
                if (action.simulate() && !removedValve) {
                    removedValve = true;
                    helper.assertTrue(pipe.removeCover(Direction.EAST).is(valve.getItem()),
                            "Only the original valve is removed");
                }
                if (action.execute()) executions++;
                return super.fill(incoming, action);
            }
        }
        var receiver = new Receiver();
        level.removeBlockEntity(pos.east());
        level.setBlockEntity(receiver);
        helper.runAfterDelay(5, () -> {
            level.setBlock(pos, block.defaultBlockState().setValue(FluidPipeBlock.propFor(Direction.WEST), true),
                    Block.UPDATE_CLIENTS);
            var side = FluidEndpoint.capture(level, pos, Direction.WEST).resolve();
            helper.assertTrue(side != null && side.fill(new FluidStack(Fluids.WATER, 100), FluidAction.EXECUTE) == 100,
                    "The pipe is full before the valve runs");
            FluidPipeBlockEntity.serverTick(level, pos, pipe.getBlockState(), pipe);
            helper.assertTrue(receiver.removedValve && pipe.getCover(Direction.EAST).isEmpty()
                            && level.getBlockEntity(pos) == pipe && receiver.executions == 0
                            && pipe.getFluidInTank(0).getAmount() == 100 && receiver.getFluidInTank(0).isEmpty(),
                    "Removing only the valve keeps the 100 mB in the original pipe");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void sealingSourceDuringQuoteRevokesItsOffer(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, GTTanks.DRUM_BRONZE.get().defaultBlockState());
        var drum = (TankBlockEntity) level.getBlockEntity(pos);
        var water = new FluidStack(Fluids.WATER, 250);
        helper.assertTrue(drum.fill(water, FluidAction.EXECUTE) == 250, "The drum starts with 250 mB");
        var endpoint = FluidEndpoint.capture(level, pos, Direction.EAST);
        var receiver = new FluidTank(250) {
            private boolean closeOnQuote = true;

            @Override public int fill(FluidStack incoming, FluidAction action) {
                if (action.simulate() && closeOnQuote) {
                    closeOnQuote = false;
                    drum.toggleSoftHammerState();
                }
                return super.fill(incoming, action);
            }
        };
        int moved = move(helper, pos, endpoint::resolve, () -> receiver, 250);
        helper.assertTrue(drum.getSoftHammerState() && endpoint.resolve() != null && moved == 0
                        && drum.getFluidTank().getAmount() == 250 && receiver.isEmpty(),
                "The still exposed but sealed drum keeps its 250 mB, moved=" + moved);
        drum.toggleSoftHammerState();
        helper.assertTrue(move(helper, pos, endpoint::resolve, () -> receiver, 250) == 250
                        && drum.getFluidTank().isEmpty() && receiver.getFluidAmount() == 250,
                "Reopening the same port allows a fully reserved offer");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void blockedWaterBalanceLetsLavaMoveAndStillRetriesWater(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(pos.east(), Blocks.BARREL.defaultBlockState());
        var water = new FluidStack(Fluids.WATER, 250);
        var source = new FluidTank(250) {
            @Override public int fill(FluidStack fluid, FluidAction action) { return 0; }
        };
        int[] waterLimit = {100};
        var waterReceiver = new FluidTank(250, fluid -> fluid.getFluid() == Fluids.WATER) {
            @Override public int fill(FluidStack incoming, FluidAction action) {
                return super.fill(action.execute()
                        ? FluidCompat.copyWithAmount(incoming, Math.min(waterLimit[0], incoming.getAmount()))
                        : incoming, action);
            }
        };
        source.setFluid(water.copy());
        helper.assertTrue(move(helper, pos, () -> source, () -> waterReceiver, 250) == 100
                        && source.isEmpty() && waterReceiver.getFluidAmount() == 100
                        && balance(helper, pos, water, false) == 150,
                "The output-only source retains its short delivery of 150 mB in the route data");

        source.setFluid(new FluidStack(Fluids.LAVA, 250));
        var lavaReceiver = new FluidTank(250, fluid -> fluid.getFluid() == Fluids.LAVA);
        int moved = move(helper, pos, () -> source, () -> lavaReceiver, 250);
        helper.assertTrue(moved == 250 && source.isEmpty() && lavaReceiver.getFluidAmount() == 250
                        && balance(helper, pos, water, false) == 150,
                "The independent lava transfer spends only its own budget, moved=" + moved);

        waterLimit[0] = 250;
        helper.assertTrue(move(helper, pos, () -> source, () -> waterReceiver, 250) == 150
                        && waterReceiver.getFluidAmount() == 250 && balance(helper, pos, water, false) == 0
                        && move(helper, pos, () -> source, () -> waterReceiver, 250) == 0,
                "The original water receiver can recover the old balance exactly once");
        helper.succeed();
    }

    private static FluidPipeBlockEntity placePipe(GameTestHelper helper, BlockPos pos) {
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "pipe_small_iridium"));
        var state = block.defaultBlockState().setValue(FluidPipeBlock.propFor(Direction.EAST), true);
        var level = helper.getLevel();
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        return (FluidPipeBlockEntity) level.getBlockEntity(pos);
    }

    private static int move(GameTestHelper helper, BlockPos pos, Supplier<IFluidHandler> from, Supplier<IFluidHandler> to, int budget) {
        return FluidTransfers.move(helper.getLevel(), new Port(pos, Direction.EAST), from,
                new Port(pos.east(), Direction.WEST), to, fluid -> true, fluid -> budget, budget, true);
    }

    private static int balance(GameTestHelper helper, BlockPos pos, FluidStack fluid, boolean uncertain) {
        var level = helper.getLevel();
        var saved = PendingFluidTransfers.get(level).write(new CompoundTag(), level.registryAccess());
        int amount = 0;
        for (var tag : saved.getList("Pending", Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag) tag;
            if (entry.getCompound("Source").getLong("Pos") != pos.asLong() || entry.getBoolean("Uncertain") != uncertain) continue;
            var pending = NbtCompat.readFluid(entry.getCompound("Fluid"), level.registryAccess());
            if (StackCompat.sameFluid(pending, fluid)) amount += pending.getAmount();
        }
        return amount;
    }

    private static int garbageAmount(GarbageData garbage, FluidStack fluid) {
        for (int i = 0; i < garbage.fluidCount(); i++) {
            var amount = garbage.viewFluid(i);
            if (StackCompat.sameFluid(amount, fluid)) return amount.getAmount();
        }
        return 0;
    }
}
