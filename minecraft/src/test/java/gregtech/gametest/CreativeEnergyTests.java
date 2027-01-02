package gregtech.gametest;

import gregtech.GregTechConfig;
import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.content.block.energy.CreativeEnergyBlock;
import gregtech.content.block.machine.EngineBlock;
import gregtech.content.blockentity.energy.CreativeEnergyBlockEntity;
import gregtech.content.blockentity.energy.EnergyNodeBlockEntity;
import gregtech.content.blockentity.machine.KineticRotationEngineBlockEntity;
import gregtech.content.cover.CoverStackData;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTCreativeEnergy;
import gregtech.engine.energy.CreativeEnergyData;
import gregtech.engine.energy.CreativeEnergySpec;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.MachineOverload;
import gregtech.engine.inventory.menu.CreativeEnergyMenu;
import gregtech.network.PacketUpdateCreativeEnergy;
import gregtech.testcompat.TestGameCompat;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CreativeEnergyTests {
    private static final String COVER_INVERTED_KEY = "gt.cover.inverted";

    private CreativeEnergyTests() {}

    private record Delivery(EnergyType type, Direction intoFace, long size, long amount) {}

    /** Universal recording receiver that captures exact packet type, face, size, and count. */
    private static class RecordingEnergyReceiver extends BarrelBlockEntity implements EnergyBlock {
        final List<Delivery> deliveries = new ArrayList<>();
        long maxAccept = Long.MAX_VALUE;

        RecordingEnergyReceiver(BlockPos pos) {
            super(pos, Blocks.BARREL.defaultBlockState());
        }

        void clear() {
            deliveries.clear();
        }

        long totalUnits() {
            long sum = 0L;
            for (Delivery d : deliveries) {
                sum += Math.abs(d.size()) * d.amount();
            }
            return sum;
        }

        @Override
        public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
            return !emitting;
        }

        @Override
        public List<EnergyType> getEnergyTypes(Direction side) {
            return List.of();
        }

        @Override
        public boolean isEnergyAcceptingFrom(EnergyType type, Direction side, boolean theoretical) {
            return true;
        }

        @Override
        public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
            return false;
        }

        @Override
        public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
            return Long.MAX_VALUE;
        }

        @Override
        public long getEnergySizeInputMin(EnergyType type, Direction side) {
            return 1L;
        }

        @Override
        public long getEnergySizeInputMax(EnergyType type, Direction side) {
            return Long.MAX_VALUE;
        }

        @Override
        public long getEnergySizeOutputRecommended(EnergyType type, Direction side) {
            return 0L;
        }

        @Override
        public long getEnergyOffered(EnergyType type, Direction side, long size) {
            return 0L;
        }

        @Override
        public long getEnergyDemanded(EnergyType type, Direction side, long size) {
            return maxAccept;
        }

        @Override
        public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
            long accepted = Math.min(amount, maxAccept);
            if (execute && accepted > 0L) {
                deliveries.add(new Delivery(type, side, size, accepted));
            }
            return accepted;
        }
    }

    private static RecordingEnergyReceiver placeReceiver(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        var receiver = new RecordingEnergyReceiver(pos);
        level.setBlockEntity(receiver);
        return receiver;
    }

    private static CreativeEnergyBlockEntity placeProducer(
            ServerLevel level, BlockPos pos, CreativeEnergySpec spec, Direction facing) {
        CreativeEnergyBlock block = GTCreativeEnergy.get(spec).get();
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(CreativeEnergyBlock.FACING, facing));
        return (CreativeEnergyBlockEntity) level.getBlockEntity(pos);
    }

    private static void tick(CreativeEnergyBlockEntity producer) {
        var level = producer.getLevel();
        var state = producer.getBlockState();
        var block = (CreativeEnergyBlock) state.getBlock();
        block.getTicker(level, state, GTBlockEntities.CREATIVE_ENERGY.get())
                .tick(level, producer.getBlockPos(), state, producer);
    }

    private static void mirrorMenu(CreativeEnergyMenu serverMenu, CreativeEnergyMenu clientView) {
        serverMenu.addSlotListener(new ContainerListener() {
            @Override
            public void slotChanged(AbstractContainerMenu source, int slot, ItemStack stack) {}

            @Override
            public void dataChanged(AbstractContainerMenu source, int key, int value) {
                clientView.setData(key, (short) value);
            }
        });
    }

    @GameTest(template = "test_empty", batch = "creative_energy")
    public static void allNineCreativeProducersDeliverNativePacketsAndStopCleanly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos frontPos = origin.relative(Direction.NORTH);
        BlockPos backPos = origin.relative(Direction.SOUTH);

        RecordingEnergyReceiver frontRecv = placeReceiver(level, frontPos);
        RecordingEnergyReceiver backRecv = placeReceiver(level, backPos);

        for (CreativeEnergySpec spec : CreativeEnergySpec.values()) {
            CreativeEnergyBlock block = GTCreativeEnergy.get(spec).get();
            level.setBlockAndUpdate(origin, block.defaultBlockState());
            var be = level.getBlockEntity(origin);
            helper.assertTrue(be instanceof CreativeEnergyBlockEntity, spec.id() + " creates CreativeEnergyBlockEntity");
            var creative = (CreativeEnergyBlockEntity) be;
            if (spec.defaultFacingUp()) {
                helper.assertTrue(creative.facing() == Direction.UP, "HU defaults to facing UP");
            }
            if (spec.is3dEngine()) {
                var state = block.defaultBlockState().setValue(CreativeEnergyBlock.FACING, Direction.NORTH);
                helper.assertTrue(
                        block.getShape(state, level, origin, CollisionContext.empty())
                                .equals(EngineBlock.engineShape(Direction.NORTH)),
                        spec.id() + " shares EngineBlock outline shape");
                helper.assertTrue(
                        block.getCollisionShape(state, level, origin, CollisionContext.empty())
                                .equals(EngineBlock.engineShape(Direction.NORTH)),
                        spec.id() + " shares EngineBlock collision shape");
            }

            if (spec == CreativeEnergySpec.KU) continue; // Verified across consecutive server ticks below.

            level.setBlockAndUpdate(origin, block.defaultBlockState().setValue(CreativeEnergyBlock.FACING, Direction.NORTH));
            creative = (CreativeEnergyBlockEntity) level.getBlockEntity(origin);
            long targetRate = spec.defaultRate();
            int targetPackets = spec.dualParam() ? 3 : 1;
            creative.applyConfig(targetRate, targetPackets, true);
            frontRecv.clear();
            backRecv.clear();
            tick(creative);

            helper.assertTrue(
                    frontRecv.deliveries.size() == 1,
                    spec.id() + " should deliver exactly one batch to front, got " + frontRecv.deliveries);
            Delivery frontDel = frontRecv.deliveries.get(0);
            helper.assertTrue(
                    frontDel.type() == spec.energyType() && frontDel.intoFace() == Direction.SOUTH,
                    spec.id() + " delivered wrong type or face: " + frontDel);
            if (spec.isSizeIrrelevant()) {
                helper.assertTrue(
                        frontDel.size() == 1L && frontDel.amount() == targetRate,
                        spec.id() + " bulk delivery mismatch: " + frontDel);
            } else {
                helper.assertTrue(
                        frontDel.size() == targetRate && frontDel.amount() == targetPackets,
                        spec.id() + " fixed packet mismatch: " + frontDel);
            }

            if (spec.isBipolar()) {
                helper.assertTrue(
                        backRecv.deliveries.size() == 1,
                        "MU should also deliver negative pole to back, got " + backRecv.deliveries);
                Delivery backDel = backRecv.deliveries.get(0);
                helper.assertTrue(
                        backDel.type() == spec.energyType()
                                && backDel.intoFace() == Direction.NORTH
                                && backDel.size() == -targetRate
                                && backDel.amount() == 1L,
                        "MU back pole delivery mismatch: " + backDel);
            } else {
                helper.assertTrue(backRecv.deliveries.isEmpty(), spec.id() + " must not emit on rear face");
            }
        }

        // Verify KU consecutive alternating strokes (+rate / -rate) and zero delivery after stopping.
        CreativeEnergyBlockEntity ku = placeProducer(level, origin, CreativeEnergySpec.KU, Direction.NORTH);
        ku.applyConfig(128L, 1, true);
        frontRecv.clear();
        backRecv.clear();

        // Let the server tick KU naturally across 4 consecutive game ticks, then disable and verify zero delivery.
        helper.runAfterDelay(5, () -> {
            int posStrokes = 0;
            int negStrokes = 0;
            for (Delivery d : frontRecv.deliveries) {
                helper.assertTrue(
                        d.type() == CreativeEnergySpec.KU.energyType()
                                && d.intoFace() == Direction.SOUTH
                                && d.amount() == 1L
                                && Math.abs(d.size()) == 128L,
                        "KU stroke packet mismatch: " + d);
                if (d.size() > 0L) posStrokes++;
                else negStrokes++;
            }
            helper.assertTrue(
                    posStrokes > 0 && negStrokes > 0,
                    "KU must alternate both positive and negative strokes across consecutive ticks, got "
                            + frontRecv.deliveries);
            helper.assertTrue(backRecv.deliveries.isEmpty(), "KU must not emit on back face");

            ku.setEnabled(false);
            frontRecv.clear();
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(
                        frontRecv.deliveries.isEmpty(),
                        "Stopped KU engine must deliver zero packets, got " + frontRecv.deliveries);
                helper.assertFalse(
                        level.getBlockState(origin).getValue(CreativeEnergyBlock.ACTIVE),
                        "Stopped KU engine clears ACTIVE blockstate");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "test_empty", batch = "creative_energy")
    public static void pullRequestsRespectPacketSizePolarityAndMotorMinimum(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();

        // EU: 32 EU/p, 2 packets -> pulling 512 / 16 / -32 must fail; pulling 32 yields at most 2 packets per tick.
        BlockPos euPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var eu = placeProducer(level, euPos, CreativeEnergySpec.EU, Direction.NORTH);
        eu.applyConfig(32L, 2, true);
        helper.assertTrue(
                EnergyTransfer.pull(eu, CreativeEnergySpec.EU.energyType(), Direction.NORTH, 512L, () -> 1L) == 0L,
                "EU pull must not escalate 32 EU/p to 512 EU/p");
        helper.assertTrue(
                EnergyTransfer.pull(eu, CreativeEnergySpec.EU.energyType(), Direction.NORTH, 16L, () -> 1L) == 0L,
                "EU pull must not downscale fixed packet size");
        helper.assertTrue(
                EnergyTransfer.pull(eu, CreativeEnergySpec.EU.energyType(), Direction.NORTH, -32L, () -> 1L) == 0L,
                "EU pull must reject negative size");
        helper.assertTrue(
                EnergyTransfer.pull(eu, CreativeEnergySpec.EU.energyType(), Direction.NORTH, 32L, () -> 1L) == 1L,
                "EU pull accepts matching 32 EU/p packet #1");
        helper.assertTrue(
                EnergyTransfer.pull(eu, CreativeEnergySpec.EU.energyType(), Direction.NORTH, 32L, () -> 2L) == 1L,
                "EU pull caps remaining budget to packet #2");
        helper.assertTrue(
                EnergyTransfer.pull(eu, CreativeEnergySpec.EU.energyType(), Direction.NORTH, 32L, () -> 1L) == 0L,
                "EU pull stops once per-tick packet budget is exhausted");

        // RU: 1 RU/p motor facing steel rotation engine (min 64, rated 128) must not start it via push or pull.
        BlockPos ruPos = helper.absolutePos(new BlockPos(3, 1, 2));
        BlockPos rotPos = ruPos.relative(Direction.NORTH);
        var ru = placeProducer(level, ruPos, CreativeEnergySpec.RU, Direction.NORTH);
        ru.applyConfig(1L, 1, true);
        var rotBlock = (EngineBlock) BuiltInRegistries.BLOCK.get(Mc.gregtechId("engine_rotation_steel"));
        level.setBlockAndUpdate(rotPos, rotBlock.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP));
        var rotBe = (KineticRotationEngineBlockEntity) level.getBlockEntity(rotPos);
        tick(ru);
        helper.assertTrue(rotBe.storedRu() == 0L, "1 RU/p push must not charge steel rotation engine (min 64)");
        @SuppressWarnings("unchecked")
        var rotTicker = (net.minecraft.world.level.block.entity.BlockEntityTicker<KineticRotationEngineBlockEntity>)
                rotBlock.getTicker(level, level.getBlockState(rotPos), rotBe.getType());
        rotTicker.tick(level, rotPos, level.getBlockState(rotPos), rotBe);
        helper.assertTrue(
                rotBe.storedRu() == 0L && !level.getBlockState(rotPos).getValue(EngineBlock.LIT),
                "Steel rotation engine polling 1 RU/p motor must not escalate packet size or start");

        // Bulk RF: 128 RF/t converts requested packet size proportionally and rejects oversized / negative sizes.
        BlockPos rfPos = helper.absolutePos(new BlockPos(1, 1, 3));
        var rf = placeProducer(level, rfPos, CreativeEnergySpec.RF, Direction.NORTH);
        rf.applyConfig(128L, 1, true);
        helper.assertTrue(
                EnergyTransfer.pull(rf, CreativeEnergySpec.RF.energyType(), Direction.NORTH, 256L, () -> 1L) == 0L,
                "RF pull requesting packet larger than remaining budget returns 0");
        helper.assertTrue(
                EnergyTransfer.pull(rf, CreativeEnergySpec.RF.energyType(), Direction.NORTH, -32L, () -> 1L) == 0L,
                "RF pull rejects negative size");
        helper.assertTrue(
                EnergyTransfer.pull(rf, CreativeEnergySpec.RF.energyType(), Direction.NORTH, 64L, () -> 10L) == 2L,
                "RF pull scales packet count to remaining 128 units / 64 = 2");
        helper.assertTrue(
                EnergyTransfer.pull(rf, CreativeEnergySpec.RF.energyType(), Direction.NORTH, 1L, () -> 1L) == 0L,
                "RF pull sees 0 after 128 units consumed");

        // MU bipolar: front accepts only +rate, back accepts only -rate.
        BlockPos muPos = helper.absolutePos(new BlockPos(3, 1, 3));
        var mu = placeProducer(level, muPos, CreativeEnergySpec.MU, Direction.NORTH);
        mu.applyConfig(256L, 1, true);
        var muType = CreativeEnergySpec.MU.energyType();
        helper.assertTrue(
                EnergyTransfer.pull(mu, muType, Direction.NORTH, -256L, () -> 1L) == 0L
                        && EnergyTransfer.pull(mu, muType, Direction.NORTH, 512L, () -> 1L) == 0L
                        && EnergyTransfer.pull(mu, muType, Direction.NORTH, 256L, () -> 1L) == 1L
                        && EnergyTransfer.pull(mu, muType, Direction.NORTH, 256L, () -> 1L) == 0L,
                "MU front pole strictly serves one +256 packet per tick");
        helper.assertTrue(
                EnergyTransfer.pull(mu, muType, Direction.SOUTH, 256L, () -> 1L) == 0L
                        && EnergyTransfer.pull(mu, muType, Direction.SOUTH, -256L, () -> 1L) == 1L
                        && EnergyTransfer.pull(mu, muType, Direction.SOUTH, -256L, () -> 1L) == 0L,
                "MU rear pole strictly serves one -256 packet per tick");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "creative_energy")
    public static void sharedPerTickBudgetAcrossPushGtPullFePullAndReentrancy(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();

        // 1) RF: simulate does not consume; FE pull 100 leaves exactly 28 for same-tick push; next tick restores 128.
        BlockPos rfPos = helper.absolutePos(new BlockPos(1, 1, 2));
        BlockPos heaterPos = rfPos.relative(Direction.NORTH);
        var rf = placeProducer(level, rfPos, CreativeEnergySpec.RF, Direction.NORTH);
        var fluxHeater = BuiltInRegistries.BLOCK.get(Mc.gregtechId("flux_heater_lv"));
        level.setBlockAndUpdate(heaterPos, fluxHeater.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP));
        var heater = (EnergyNodeBlockEntity) level.getBlockEntity(heaterPos);
        rf.applyConfig(128L, 1, true);

        var feCap = BlockCapabilities.energyStorage(rf, Direction.NORTH);
        helper.assertTrue(feCap != null && feCap.canExtract(), "RF exposes extractable FE capability on front");
        helper.assertTrue(feCap.extractEnergy(128, true) == 128, "Simulated FE extraction quotes full 128");
        helper.assertTrue(feCap.getEnergyStored() == 128, "Simulated FE extraction does not consume budget");
        helper.assertTrue(feCap.extractEnergy(100, false) == 100, "Real FE extraction takes 100");
        helper.assertTrue(feCap.getEnergyStored() == 28, "Remaining FE budget reflects 28");
        tick(rf);
        helper.assertTrue(
                heater.stored() == 28L,
                "Same-tick push must deliver only remaining 28 RF, got " + heater.stored());
        helper.assertTrue(
                feCap.extractEnergy(10, false) == 0
                        && EnergyTransfer.pull(rf, CreativeEnergySpec.RF.energyType(), Direction.NORTH, 1L, () -> 10L)
                                == 0L,
                "Exhausted RF tick budget rejects further FE and GT pulls in same tick");

        // 2) Push-then-pull in same tick: partial receiver takes 50, leaving 78 for FE pull.
        BlockPos rf2Pos = helper.absolutePos(new BlockPos(3, 1, 2));
        BlockPos recv2Pos = rf2Pos.relative(Direction.NORTH);
        var rf2 = placeProducer(level, rf2Pos, CreativeEnergySpec.RF, Direction.NORTH);
        rf2.applyConfig(128L, 1, true);
        var partialRecv = placeReceiver(level, recv2Pos);
        partialRecv.maxAccept = 50L;
        tick(rf2);
        helper.assertTrue(partialRecv.totalUnits() == 50L, "Partial receiver accepted 50 RF");
        var feCap2 = BlockCapabilities.energyStorage(rf2, Direction.NORTH);
        helper.assertTrue(
                feCap2 != null && feCap2.extractEnergy(100, false) == 78 && feCap2.extractEnergy(1, false) == 0,
                "Same-tick FE pull after partial push gets exact remaining 78 RF");

        // 3) Reentrant callback guard: receiver trying GT + FE pull during push gets 0 extra energy.
        BlockPos euPos = helper.absolutePos(new BlockPos(1, 2, 2));
        BlockPos euRecvPos = euPos.relative(Direction.NORTH);
        var eu = placeProducer(level, euPos, CreativeEnergySpec.EU, Direction.NORTH);
        eu.applyConfig(32L, 1, true);
        var euReentrant = new RecordingEnergyReceiver(euRecvPos) {
            long reentrantPull;

            @Override
            public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
                reentrantPull += eu.doEnergyExtraction(type, Direction.NORTH, size, amount, true);
                return super.doInject(type, side, size, amount, execute);
            }
        };
        level.setBlockAndUpdate(euRecvPos, Blocks.BARREL.defaultBlockState());
        level.setBlockEntity(euReentrant);
        tick(eu);
        helper.assertTrue(
                euReentrant.deliveries.size() == 1 && euReentrant.reentrantPull == 0L,
                "EU receiver cannot reentrantly pull the same packet during push");

        BlockPos rf3Pos = helper.absolutePos(new BlockPos(3, 2, 2));
        BlockPos rf3RecvPos = rf3Pos.relative(Direction.NORTH);
        var rf3 = placeProducer(level, rf3Pos, CreativeEnergySpec.RF, Direction.NORTH);
        rf3.applyConfig(128L, 1, true);
        var feCap3 = BlockCapabilities.energyStorage(rf3, Direction.NORTH);
        var rfReentrant = new RecordingEnergyReceiver(rf3RecvPos) {
            long reentrantGt;
            int reentrantFe;

            @Override
            public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
                reentrantGt += rf3.doEnergyExtraction(type, Direction.NORTH, 1L, 128L, true);
                reentrantFe += feCap3.extractEnergy(128, false);
                return super.doInject(type, side, size, amount, execute);
            }
        };
        level.setBlockAndUpdate(rf3RecvPos, Blocks.BARREL.defaultBlockState());
        level.setBlockEntity(rfReentrant);
        tick(rf3);
        helper.assertTrue(
                rfReentrant.totalUnits() == 128L && rfReentrant.reentrantGt == 0L && rfReentrant.reentrantFe == 0,
                "RF receiver cannot reentrantly pull via GT or FE during push");

        // 4) Next server game tick restores full 128 RF budget (measured cleanly on recording receiver).
        partialRecv.maxAccept = Long.MAX_VALUE;
        partialRecv.clear();
        helper.runAfterDelay(1, () -> {
            helper.assertTrue(
                    partialRecv.totalUnits() == 128L,
                    "Next game tick must deliver fresh 128 RF budget, got " + partialRecv.totalUnits());
            helper.assertTrue(feCap2.extractEnergy(1, false) == 0, "Fresh tick budget is spent after push");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = "creative_energy")
    public static void shutterCoverAndRotationGatePushGtPullAndCachedFePort(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos rfPos = helper.absolutePos(new BlockPos(1, 1, 2));
        BlockPos heaterPos = rfPos.relative(Direction.NORTH);
        var rf = placeProducer(level, rfPos, CreativeEnergySpec.RF, Direction.NORTH);
        rf.applyConfig(128L, 1, true);
        var fluxHeater = BuiltInRegistries.BLOCK.get(Mc.gregtechId("flux_heater_lv"));
        level.setBlockAndUpdate(heaterPos, fluxHeater.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.UP));
        var heater = (EnergyNodeBlockEntity) level.getBlockEntity(heaterPos);

        // Retain FE capability handle BEFORE attaching shutter cover.
        var cachedFe = BlockCapabilities.energyStorage(rf, Direction.NORTH);
        helper.assertTrue(cachedFe != null && cachedFe.canExtract(), "FE handle available before shutter");

        var shutter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("shutter_cover")));
        CoverStackData.putBoolean(shutter, COVER_INVERTED_KEY, true);
        helper.assertTrue(
                rf.attachCover(Direction.NORTH, shutter) && rf.isCoverShuttered(Direction.NORTH),
                "Inverted shutter_cover closes NORTH face");

        tick(rf);
        helper.assertTrue(heater.stored() == 0L, "Shuttered RF front must not push to flux heater");
        helper.assertTrue(
                rf.getEnergyOffered(CreativeEnergySpec.RF.energyType(), Direction.NORTH, 1L) == 0L
                        && rf.doEnergyExtraction(CreativeEnergySpec.RF.energyType(), Direction.NORTH, 1L, 10L, true)
                                == 0L,
                "Shuttered RF front must reject GT pulls");
        helper.assertTrue(
                !cachedFe.canExtract() && cachedFe.getEnergyStored() == 0 && cachedFe.extractEnergy(5, false) == 0,
                "Cached sided FE handle must be blocked while output face is shuttered");

        // Removing shutter restores all three paths.
        rf.removeCover(Direction.NORTH);
        helper.assertTrue(
                cachedFe.canExtract() && cachedFe.extractEnergy(5, false) == 5,
                "Removing shutter restores cached FE handle");
        tick(rf);
        helper.assertTrue(heater.stored() == 123L, "Removing shutter restores remaining 123 RF push");

        // Rotating RF engine away from NORTH invalidates retained NORTH FE handle.
        level.setBlockAndUpdate(
                rfPos, level.getBlockState(rfPos).setValue(CreativeEnergyBlock.FACING, Direction.SOUTH));
        helper.assertTrue(
                BlockCapabilities.energyStorage(rf, Direction.NORTH) == null
                        && !cachedFe.canExtract()
                        && cachedFe.extractEnergy(5, false) == 0,
                "Rotating RF engine closes retained handle on former front face");

        // MU bipolar: shutter on NORTH blocks front +MU while unshuttered SOUTH still emits -MU.
        BlockPos muPos = helper.absolutePos(new BlockPos(3, 1, 2));
        var mu = placeProducer(level, muPos, CreativeEnergySpec.MU, Direction.NORTH);
        mu.applyConfig(256L, 1, true);
        var muFront = placeReceiver(level, muPos.relative(Direction.NORTH));
        var muBack = placeReceiver(level, muPos.relative(Direction.SOUTH));
        var muShutter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("shutter_cover")));
        CoverStackData.putBoolean(muShutter, COVER_INVERTED_KEY, true);
        helper.assertTrue(mu.attachCover(Direction.NORTH, muShutter) && mu.isCoverShuttered(Direction.NORTH), "MU front shuttered");
        tick(mu);
        helper.assertTrue(muFront.deliveries.isEmpty(), "Shuttered MU front must not emit");
        helper.assertTrue(
                muBack.deliveries.size() == 1 && muBack.deliveries.get(0).size() == -256L,
                "Unshuttered MU rear pole still emits -256 MU");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "creative_energy")
    public static void lifecycleHooksInvalidateRetainedGtFeAndControlPorts(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos euPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var eu = placeProducer(level, euPos, CreativeEnergySpec.EU, Direction.NORTH);
        eu.applyConfig(32L, 4, true);
        var euType = CreativeEnergySpec.EU.energyType();
        var control = eu.machineControl(null);

        BlockPos rfPos = helper.absolutePos(new BlockPos(3, 1, 1));
        var rf = placeProducer(level, rfPos, CreativeEnergySpec.RF, Direction.NORTH);
        rf.applyConfig(128L, 1, true);
        var feCap = BlockCapabilities.energyStorage(rf, Direction.NORTH);
        helper.assertTrue(feCap != null && feCap.canExtract() && control.available(), "Ports live while loaded");

        // Suspend via chunk unload hook: retained GT, FE, and MachineControl ports must refuse access.
        eu.onChunkUnloaded();
        rf.onChunkUnloaded();
        helper.assertTrue(
                !eu.isEnergyEmittingTo(euType, Direction.NORTH, false)
                        && eu.getEnergyOffered(euType, Direction.NORTH, 32L) == 0L
                        && eu.doEnergyExtraction(euType, Direction.NORTH, 32L, 1L, true) == 0L,
                "Unloaded EU entity refuses GT offer and extraction");
        helper.assertTrue(
                !control.available() && !control.enabled() && !control.running() && !control.setEnabled(false),
                "Unloaded MachineControl view becomes unavailable and read-only");
        helper.assertTrue(
                !feCap.canExtract() && feCap.getEnergyStored() == 0 && feCap.extractEnergy(10, false) == 0,
                "Unloaded FE handle refuses extraction");

        // Reload restores access without losing configuration.
        eu.onLoad();
        rf.onLoad();
        helper.assertTrue(
                eu.getEnergyOffered(euType, Direction.NORTH, 32L) == 4L
                        && eu.doEnergyExtraction(euType, Direction.NORTH, 32L, 1L, true) == 1L
                        && control.available()
                        && control.enabled(),
                "Reloaded EU entity and control view resume normal operation");
        helper.assertTrue(
                feCap.canExtract() && feCap.extractEnergy(10, false) == 10,
                "Reloaded FE handle resumes extraction");

        // Actual block removal permanently closes retained GT, FE, and MachineControl references.
        level.setBlockAndUpdate(euPos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(rfPos, Blocks.AIR.defaultBlockState());
        helper.assertTrue(
                eu.isRemoved()
                        && eu.getEnergyOffered(euType, Direction.NORTH, 32L) == 0L
                        && eu.doEnergyExtraction(euType, Direction.NORTH, 32L, 1L, true) == 0L
                        && !control.available()
                        && !control.enabled()
                        && !control.setEnabled(true),
                "Removed EU entity permanently rejects retained GT and control references");
        helper.assertTrue(
                rf.isRemoved()
                        && !feCap.canExtract()
                        && feCap.getEnergyStored() == 0
                        && feCap.getMaxEnergyStored() == 0
                        && feCap.extractEnergy(10, false) == 0,
                "Removed RF entity permanently closes retained FE handle");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "creative_energy")
    public static void menuSeparatesParamsFromToggleAndSyncsLargeRatesAndDropsPlace(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var eu = placeProducer(level, pos, CreativeEnergySpec.EU, Direction.NORTH);
        eu.applyConfig(32L, 1, true);

        var survival = TestGameCompat.mockPlayer(helper, GameType.SURVIVAL);
        survival.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        var creative = TestGameCompat.mockPlayer(helper, GameType.CREATIVE);
        creative.getAbilities().instabuild = true;
        creative.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);

        var menuA = new CreativeEnergyMenu(1, creative.getInventory(), eu);
        var menuB = new CreativeEnergyMenu(2, survival.getInventory(), eu);

        // Survival cannot edit rate/packets, but can toggle power.
        helper.assertFalse(menuB.tryUpdateParams(survival, 2048L, 8), "Survival player cannot update params");
        helper.assertTrue(eu.rate() == 32L && eu.packets() == 1, "Params unchanged after rejected survival edit");

        // Interleaving order 1: survival turns machine OFF, then creative confirms 512 EU/p -> stays OFF!
        helper.assertTrue(menuB.trySetEnabled(survival, false), "Survival disables machine");
        helper.assertFalse(eu.isEnabled(), "Machine is now disabled");
        helper.assertTrue(menuA.tryUpdateParams(creative, 512L, 4), "Creative confirms params while disabled");
        helper.assertTrue(
                eu.rate() == 512L && eu.packets() == 4 && !eu.isEnabled(),
                "Confirming params must NOT re-enable a machine turned off by another player");

        // Interleaving order 2: creative changes params, then toggles ON -> preserves latest params.
        helper.assertTrue(menuA.tryUpdateParams(creative, 9_999_999L, 99), "Creative sets max clamped params");
        helper.assertTrue(
                eu.rate() == CreativeEnergySpec.EU.maxRate() && eu.packets() == 16 && !eu.isEnabled(),
                "Clamped params preserved while still OFF");
        helper.assertTrue(menuA.trySetEnabled(creative, true), "Toggle ON preserves configured params");
        helper.assertTrue(
                eu.isEnabled() && eu.rate() == CreativeEnergySpec.EU.maxRate() && eu.packets() == 16,
                "Toggling power must NOT revert rate or packets");

        // External redstone machine switch cover locks toggle while creative params still update.
        var controllerCover = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("redstone_machine_switch")));
        helper.assertTrue(
                eu.attachCover(Direction.WEST, controllerCover) && eu.isExternallyControlled(),
                "Redstone machine switch attached");
        helper.assertFalse(menuA.trySetEnabled(creative, false), "External cover locks toggle");
        helper.assertTrue(menuA.tryUpdateParams(creative, 512L, 1), "Creative param edit still allowed under cover lock");
        eu.removeCover(Direction.WEST);

        // Packet codec round-trip for both actions.
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        var paramsPkt = PacketUpdateCreativeEnergy.updateParams(7, 131_072L, 7);
        PacketUpdateCreativeEnergy.encode(paramsPkt, buf);
        var decodedParams = PacketUpdateCreativeEnergy.decode(buf);
        helper.assertTrue(
                decodedParams.action() == PacketUpdateCreativeEnergy.Action.UPDATE_PARAMS
                        && decodedParams.containerId() == 7
                        && decodedParams.rate() == 131_072L
                        && decodedParams.packets() == 7,
                "UPDATE_PARAMS packet round-trips cleanly");

        buf.clear();
        var togglePkt = PacketUpdateCreativeEnergy.setEnabled(7, false);
        PacketUpdateCreativeEnergy.encode(togglePkt, buf);
        var decodedToggle = PacketUpdateCreativeEnergy.decode(buf);
        helper.assertTrue(
                decodedToggle.action() == PacketUpdateCreativeEnergy.Action.SET_ENABLED
                        && decodedToggle.containerId() == 7
                        && !decodedToggle.enabled(),
                "SET_ENABLED packet round-trips cleanly");

        // ContainerData 16-bit signed short truncation round-trip for 32768, 65536, and maxRate.
        var clientView = new CreativeEnergyMenu(1, creative.getInventory(), (CreativeEnergyBlockEntity) null);
        mirrorMenu(menuA, clientView);
        menuA.broadcastChanges();
        for (long target : new long[] {32_768L, 65_536L, CreativeEnergySpec.EU.maxRate()}) {
            eu.applyParams(target, 7);
            menuA.broadcastChanges();
            helper.assertTrue(
                    clientView.rate() == target && clientView.packets() == 7,
                    "EU ContainerData failed 16-bit round-trip for rate=" + target + ", got " + clientView.rate());
        }

        BlockPos rfPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var rf = placeProducer(level, rfPos, CreativeEnergySpec.RF, Direction.NORTH);
        var rfServerMenu = new CreativeEnergyMenu(3, creative.getInventory(), rf);
        var rfClientView = new CreativeEnergyMenu(3, creative.getInventory(), (CreativeEnergyBlockEntity) null);
        mirrorMenu(rfServerMenu, rfClientView);
        rfServerMenu.broadcastChanges();
        for (long target : new long[] {32_768L, 65_536L, CreativeEnergySpec.RF.maxRate()}) {
            rf.applyParams(target, 1);
            rfServerMenu.broadcastChanges();
            helper.assertTrue(
                    rfClientView.rate() == target,
                    "RF ContainerData failed 16-bit round-trip for rate=" + target + ", got " + rfClientView.rate());
        }

        // Default stack must carry zero block entity payload.
        CreativeEnergyBlock euBlock = GTCreativeEnergy.get(CreativeEnergySpec.EU).get();
        ItemStack defaults = CreativeEnergyData.createStack(
                euBlock, CreativeEnergySpec.EU, CreativeEnergyData.Config.defaults(CreativeEnergySpec.EU));
        helper.assertFalse(BlockEntityData.has(defaults), "Default creative producer stack must not attach NBT/components");

        // Real Block.getDrops -> BlockItem.place round-trip for non-default config (131072 EU/p, 7 p, disabled).
        eu.applyConfig(131_072L, 7, false);
        var drops = Block.getDrops(level.getBlockState(pos), level, pos, eu);
        helper.assertTrue(drops.size() == 1 && drops.get(0).is(euBlock.asItem()), "Expected single block drop: " + drops);
        ItemStack dropped = drops.get(0);
        helper.assertTrue(BlockEntityData.has(dropped), "Configured creative producer drop must carry item data");
        helper.assertTrue(
                eu.configuredTotalOutput() == 131_072L * 7L
                        && CreativeEnergyData.read(dropped, CreativeEnergySpec.EU)
                                        .configuredTotalOutput(CreativeEnergySpec.EU)
                                == 131_072L * 7L,
                "Entity and Config agree on configured nominal total output while disabled");

        BlockPos placePos = helper.absolutePos(new BlockPos(3, 1, 3));
        level.setBlockAndUpdate(placePos.below(), Blocks.STONE.defaultBlockState());
        creative.setItemInHand(InteractionHand.MAIN_HAND, dropped);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(placePos), Direction.UP, placePos.below(), false);
        var placeResult = ((BlockItem) dropped.getItem())
                .place(new BlockPlaceContext(creative, InteractionHand.MAIN_HAND, dropped, hit));
        helper.assertTrue(placeResult.consumesAction(), "BlockItem.place succeeded");
        var restored = (CreativeEnergyBlockEntity) level.getBlockEntity(placePos);
        helper.assertTrue(
                restored != null
                        && restored.rate() == 131_072L
                        && restored.packets() == 7
                        && !restored.isEnabled()
                        && !level.getBlockState(placePos).getValue(CreativeEnergyBlock.ACTIVE),
                "Placed creative producer restored 131072 EU/p, 7 packets, disabled state, and inactive blockstate");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "creative_energy")
    public static void machineOverloadHonorsDisabledBreakOnlyAndExplodeModes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var motorBlock = BuiltInRegistries.BLOCK.get(Mc.gregtechId("electric_motor_lv"));
        var euType = CreativeEnergySpec.EU.energyType();

        try {
            // Mode 1: both breaking and exploding disabled -> machine stays intact.
            GregTechConfig.overrideOverloadRulesForTesting(false, false);
            BlockPos pos1 = helper.absolutePos(new BlockPos(1, 1, 1));
            BlockPos adj1 = pos1.relative(Direction.EAST);
            level.setBlockAndUpdate(pos1, motorBlock.defaultBlockState());
            level.setBlockAndUpdate(adj1, Blocks.GLASS.defaultBlockState());
            var motor1 = level.getBlockEntity(pos1);
            MachineOverload.apply(motor1, 512L, euType);
            helper.assertTrue(
                    !motor1.isRemoved()
                            && level.getBlockState(pos1).is(motorBlock)
                            && level.getBlockState(adj1).is(Blocks.GLASS),
                    "Disabled overload policy leaves machine and neighbor intact");

            // Mode 2: break-only (breaking=true, exploding=false) -> machine removed, adjacent glass untouched.
            GregTechConfig.overrideOverloadRulesForTesting(true, false);
            BlockPos pos2 = helper.absolutePos(new BlockPos(1, 1, 3));
            BlockPos adj2 = pos2.relative(Direction.EAST);
            level.setBlockAndUpdate(pos2, motorBlock.defaultBlockState());
            level.setBlockAndUpdate(adj2, Blocks.GLASS.defaultBlockState());
            var motor2 = level.getBlockEntity(pos2);
            MachineOverload.apply(motor2, 512L, euType);
            helper.assertTrue(
                    level.getBlockState(pos2).isAir() && level.getBlockState(adj2).is(Blocks.GLASS),
                    "Break-only overload policy removes machine without area explosion");

            // Mode 3: explosions enabled (breaking=false, exploding=true) -> machine and adjacent glass destroyed.
            GregTechConfig.overrideOverloadRulesForTesting(false, true);
            BlockPos pos3 = helper.absolutePos(new BlockPos(3, 1, 2));
            BlockPos adj3 = pos3.relative(Direction.NORTH);
            level.setBlockAndUpdate(pos3, motorBlock.defaultBlockState());
            level.setBlockAndUpdate(adj3, Blocks.GLASS.defaultBlockState());
            var motor3 = level.getBlockEntity(pos3);
            MachineOverload.apply(motor3, 512L, euType);
            helper.assertTrue(
                    level.getBlockState(pos3).isAir() && level.getBlockState(adj3).isAir(),
                    "Explode overload policy destroys machine and blasts adjacent fragile block");
        } finally {
            GregTechConfig.overrideOverloadRulesForTesting(null, null);
        }

        helper.succeed();
    }
}
