package gregtech.gametest;

import gregtech.api.energy.EnergyType;
import gregtech.content.block.energy.EnergyNodeBlock;
import gregtech.content.blockentity.energy.EnergyNodeBlockEntity;
import gregtech.content.blockentity.machine.HeatExchangerBlockEntity;
import gregtech.content.blockentity.machine.KineticDieselEngineBlockEntity;
import gregtech.content.data.FuelRecipeMaps;
import gregtech.content.registry.GTEnergyNodes;
import gregtech.engine.recipe.Recipe;
import java.util.List;
import net.minecraft.world.level.material.Fluids;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.engine.energy.EnergyNodeSpec;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.inventory.NativeItemInventories;
import gregtech.bridge.stack.NbtCompat;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.bridge.platform.Mc;
import gregtech.testcompat.TestGameCompat;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.phys.AABB;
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
public final class EnergyDeviceBehaviorTests {
    private EnergyDeviceBehaviorTests() {}

    private static EnergyNodeBlock energyBlock(String id) {
        return (EnergyNodeBlock) BuiltInRegistries.BLOCK.get(Mc.gregtechId(id));
    }

    private static EnergyNodeBlockEntity placeNode(GameTestHelper helper, String id) {
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = energyBlock(id).defaultBlockState().setValue(DirectionalBlock.FACING, Direction.NORTH);
        helper.getLevel().setBlockAndUpdate(pos, state);
        return (EnergyNodeBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    @Nullable
    private static GTFluidHandler fluidPort(EnergyNodeBlockEntity node, @Nullable Direction side) {
        return BlockCapabilities.fluidHandler(node, side);
    }

    @GameTest(template = "test_empty", batch = "recipe_lookup_table")
    public static void heatExchangerReconsidersAStillRegisteredCharge(GameTestHelper helper) {
        var map = FuelRecipeMaps.Hot;
        var feed = GTFluids.amount("Argon", 1);
        var water = FluidAmount.of(Fluids.WATER, 1);
        var first = new Recipe(null, null, null, new FluidAmount[] {feed}, new FluidAmount[] {water}, 1, -32, 0);
        var better = new Recipe(null, null, null, new FluidAmount[] {feed}, new FluidAmount[] {water}, 2, -32, 0)
                .withPriority(10);
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("heat_exchanger_dense_invar")).defaultBlockState());
        var machine = (HeatExchangerBlockEntity) helper.getLevel().getBlockEntity(pos);
        var port = BlockCapabilities.fluidHandler(machine, Direction.NORTH);
        try {
            helper.assertTrue(map.addRecipe(first) == first && port.fill(feed, GTFluidHandler.FluidAction.EXECUTE) == 1,
                    "first hot charge must enter the actual tank");
            machine.tick();
            helper.assertTrue(machine.heatStored() == 32, "first charge: " + machine.heatStored());
            helper.assertTrue(map.addRecipe(better) == better && port.fill(feed, GTFluidHandler.FluidAction.EXECUTE) == 1,
                    "second charge must enter after publication");
            machine.tick();
            helper.assertTrue(machine.heatStored() == 64 && water.withAmount(2).equals(port.getFluidInTank(1)),
                    "the old charge took precedence after publication: " + machine.heatStored());
        } finally {
            map.removeAll(List.of(first, better));
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "recipe_lookup_table")
    public static void dieselExhaustRejectionIsNotAnExpiredCharge(GameTestHelper helper) {
        var map = FuelRecipeMaps.Engine;
        var feed = FluidAmount.of(Fluids.WATER, 10);
        var waste = FluidAmount.of(Fluids.LAVA, 1);
        var best = new Recipe(null, null, null, new FluidAmount[] {feed}, new FluidAmount[] {feed}, 2, -32, 0)
                .withPriority(10);
        var fallback = new Recipe(null, null, null, new FluidAmount[] {feed}, new FluidAmount[] {waste}, 1, -32, 0);
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("engine_diesel_invar")).defaultBlockState());
        var engine = (KineticDieselEngineBlockEntity) helper.getLevel().getBlockEntity(pos);
        try {
            helper.assertTrue(map.addRecipe(best) == best, "water fixture must register");
            engine.fuelTank().setFluid(feed);
            engine.exhaustTank().setFluid(waste);
            engine.tick();
            helper.assertTrue(feed.equals(engine.fuelTank().getFluid()) && waste.equals(engine.exhaustTank().getFluid()),
                    "a cold diesel engine must retain a full blocked charge");
            helper.assertTrue(map.addRecipe(fallback) == fallback, "compatible charge must register");
            engine.tick();
            helper.assertTrue(engine.fuelTank().isEmpty() && waste.withAmount(2).equals(engine.exhaustTank().getFluid())
                            && engine.getEnergyStored(GregTechTags.Energy.RU, null) == 32,
                    "only the compatible exhaust should run: " + engine.exhaustTank().getFluid());
        } finally {
            map.removeAll(List.of(best, fallback));
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void heatExchangerReservesHeatAndSpendsItAfterDelivery(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var state = BuiltInRegistries.BLOCK.get(Mc.gregtechId("heat_exchanger_dense_invar")).defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var source = (HeatExchangerBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(source.insertHeat(32, false) == 32, "the empty exchanger accepts 32 HU");
        source.onChunkUnloaded();
        source.tick();
        helper.assertTrue(source.heatStored() == 32, "a suspended exchanger cannot emit");
        source.onLoad();
        source.tick();
        helper.assertTrue(source.heatStored() == 0, "heat dissipates even without a receiver");

        var receiver = new AddonEnergyPort(pos.above(), 1) {
            long limit, offered, received, extracted, observed;
            int deliveries;
            boolean replace;

            @Override
            public long doEnergyInjection(EnergyType type, Direction side, long size, long amount, boolean execute) {
                helper.assertTrue(type == EnergyType.HU && side == Direction.DOWN && size == 1 && execute,
                        "the top outlet delivers unit HU packets");
                deliveries++;
                offered = amount;
                observed = source.heatStored();
                received = Math.min(limit, amount);
                if (replace) getLevel().setBlockAndUpdate(source.getBlockPos(), Blocks.STONE.defaultBlockState());
                else if (received == amount) extracted = source.extractHeat(32, false);
                return received;
            }
        };
        level.setBlockAndUpdate(pos.above(), Blocks.BARREL.defaultBlockState());
        level.setBlockEntity(receiver);
        source.insertHeat(80, false);
        source.tick();
        helper.assertTrue(receiver.observed == 80, "the receiver must see 80 HU until delivery returns, got " + receiver.observed);
        helper.assertTrue(receiver.offered == 64 && receiver.received == 0 && source.heatStored() == 16,
                "a rejecting receiver dissipates only the rated output");

        receiver.limit = 8;
        source.insertHeat(16, false);
        source.tick();
        helper.assertTrue(receiver.offered == 32 && receiver.received == 8 && source.heatStored() == 0,
                "only available HU are offered and the unaccepted 24 HU are not refunded");

        receiver.limit = 64;
        source.insertHeat(32, false);
        source.tick();
        helper.assertTrue(receiver.received == 32 && receiver.extracted == 0 && source.heatStored() == 0,
                "GT / nested extraction / remaining HU: " + receiver.received + " / " + receiver.extracted
                        + " / " + source.heatStored());
        source.insertHeat(80, false);
        source.tick();
        helper.assertTrue(receiver.received == 64 && receiver.extracted == 16 && source.heatStored() == 0,
                "only heat beyond the rated output remains available during delivery");

        receiver.replace = true;
        source.insertHeat(32, false);
        source.tick();
        helper.assertTrue(receiver.received == 32 && source.heatStored() == 0 && level.getBlockState(pos).is(Blocks.STONE),
                "replacing the exchanger during delivery cannot leave the spent heat on the old host");
        helper.assertTrue(receiver.deliveries == 5, "each connected tick makes exactly one GT delivery");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void rebindingBatteryBoxReleasesItsInventory(GameTestHelper helper) {
        var node = placeNode(helper, "battery_box_lv");
        var pos = node.getBlockPos();
        var level = helper.getLevel();
        var unsided = NativeItemInventories.at(level, pos, null);
        var rear = NativeItemInventories.at(level, pos, Direction.SOUTH);
        helper.assertTrue(node.batteryEnergy() != null && unsided != null && rear != null,
                "the box exposes its energy state and both inventory ports");
        var cell = new ItemStack(GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LEAD_ACID, 1));
        helper.assertTrue(unsided.insertItem(0, cell, false).isEmpty(), "the inventory accepts a battery");
        var status = node.batteryStatus();
        var menu = node.deviceMenu();
        helper.assertTrue(status != null && status.items().get(0).is(cell.getItem()) && menu != null,
                "the active device exposes battery inspection and a menu");
        status.items().get(0).shrink(1);
        helper.assertTrue(unsided.getStackInSlot(0).is(cell.getItem()),
                "changing an inspection stack does not change the inventory");
        var player = TestGameCompat.mockPlayer(helper);
        var control = node.machineControl(null);
        control.setMode(3);
        node.retuneDevice(node.spec());
        helper.assertTrue(NativeItemInventories.at(level, pos, null) == unsided
                        && unsided.getStackInSlot(0).is(cell.getItem()) && node.machineControl(null).mode() == 3
                        && countDrops(node, cell) == 0,
                "binding the same box spec keeps the inventory, mode and live handler");

        node.retuneDevice(energyBlock("battery_box_mv").spec());
        var current = NativeItemInventories.at(level, pos, null);
        helper.assertTrue(current != null && current != unsided && current.getStackInSlot(0).isEmpty(),
                "changing the battery box tier installs a fresh inventory");
        helper.assertTrue(rear.extractItem(0, 1, false).isEmpty()
                        && unsided.insertItem(1, cell, false).getCount() == 1,
                "retained ports cannot extract or insert into the retired inventory");
        helper.assertTrue(!control.available() && control.setMode(7) == 0 && node.machineControl(null).mode() == 0,
                "a retired battery control cannot change the replacement box");
        helper.assertTrue(node.deviceMenu() != menu && menu.createMenu(1, player.getInventory(), player) == null,
                "a retained menu provider cannot open the retired inventory");
        helper.assertTrue(countDrops(node, cell) == 1, "rebinding releases the installed battery");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void placedNodeRejectsIncompatibleSpecs(GameTestHelper helper) {
        var node = placeNode(helper, "battery_box_lv");
        var box = node.spec();
        var cell = new ItemStack(GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LEAD_ACID, 1));
        helper.assertTrue(node.installBattery(cell), "the box accepts a battery before a rejected binding");
        try {
            helper.assertTrue(rejectsSpec(node, energyBlock("electric_motor_lv").spec()),
                    "a placed box cannot take on motor behavior");
            helper.assertTrue(rejectsSpec(node, energyBlock("energy_storage_lv").spec()),
                    "a four-slot box cannot take a sixteen-slot spec that would lose items on reload");
            helper.assertTrue(node.spec() == box && node.isBatteryBox()
                            && node.batteryInventory().getStackInSlot(0).is(cell.getItem()),
                    "a rejected replacement leaves the original box and its contents intact");
        } finally {
            if (node.spec() != box) {
                helper.getLevel().setBlockAndUpdate(node.getBlockPos(), Blocks.AIR.defaultBlockState());
            }
        }
        EnergyNodeBlockEntity.serverTick(helper.getLevel(), node.getBlockPos(), node.getBlockState(), node);
        helper.succeed();
    }

    private static boolean rejectsSpec(EnergyNodeBlockEntity node, EnergyNodeSpec spec) {
        try {
            node.retuneDevice(spec);
            return false;
        } catch (IllegalArgumentException expected) {
            return true;
        }
    }

    @GameTest(template = "test_empty")
    public static void rebindingSteamTurbineRetiresItsInlets(GameTestHelper helper) {
        var node = placeNode(helper, "steam_turbine_bronze");
        var rear = fluidPort(node, Direction.SOUTH);
        var unsided = fluidPort(node, null);
        var legacyRotor = GTItems.getStack(MaterialPrefix.rotor, Materials.StainlessSteel, 1);
        var tag = new CompoundTag();
        var lookup = helper.getLevel().registryAccess();
        tag.put("gt.rotor", NbtCompat.saveItem(legacyRotor, lookup));
        NbtCompat.loadBlockEntity(node, tag, lookup);
        helper.assertTrue(node.hasRotor(), "the turbine restores its old rotor slot");
        var steam = FluidAmount.of(GTFluids.still("Steam").get(), 1);
        helper.assertTrue(rear != null && rear.fill(steam, GTFluidHandler.FluidAction.SIMULATE) == 1
                        && unsided != null && unsided.fill(steam, GTFluidHandler.FluidAction.SIMULATE) == 1,
                "both turbine inlets accept steam before rebinding");
        node.retuneDevice(energyBlock("steam_turbine_steel").spec());
        var current = fluidPort(node, Direction.SOUTH);
        helper.assertTrue(current != null && current.fill(steam, GTFluidHandler.FluidAction.SIMULATE) == 1,
                "the replacement turbine exposes its own inlet");
        helper.assertTrue(rear.fill(steam, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && unsided.fill(steam, GTFluidHandler.FluidAction.EXECUTE) == 0,
                "retained inlets cannot fill the retired turbine");
        helper.assertTrue(countDrops(node, legacyRotor) == 1, "rebinding releases the old rotor");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void motorAppliesSelectorBeforePublishingConvertedStatus(GameTestHelper helper) {
        var node = placeNode(helper, "electric_motor_lv");
        helper.assertTrue(node.attachCover(Direction.WEST, cover("integrated_circuit_12"))
                        && node.attachCover(Direction.UP, cover("machine_status_display_cover")),
                "the motor accepts a fixed selector and a status panel");
        long rate = node.spec().inputRate();
        helper.assertTrue(node.doEnergyInjection(node.spec().inType(), Direction.SOUTH, rate, 1, true) == 1,
                "the motor receives a rated input packet");
        EnergyNodeBlockEntity.serverTick(helper.getLevel(), node.getBlockPos(), node.getBlockState(), node);
        helper.assertTrue(node.machineControl(null).mode() == 12 && node.stored() == rate / 2,
                "conversion uses the selector mode from the same tick");
        helper.assertTrue((PanelCoverRuntime.value(node.getCover(Direction.UP)) & 2) != 0,
                "the status panel observes the running state produced by that conversion");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void motorToolTakesPrecedenceOverSelectorButtons(GameTestHelper helper) {
        var node = placeNode(helper, "electric_motor_lv");
        var side = Direction.SOUTH;
        helper.assertTrue(node.attachCover(side, cover("button_panel_selector")),
                "the motor accepts a button panel");
        var player = TestGameCompat.mockPlayer(helper);
        var tool = GTToolHelper.displayTool(GTToolType.MONKEY_WRENCH);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var pos = node.getBlockPos();
        var level = helper.getLevel();
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0, .5), side, pos, false);
        var state = node.getBlockState();
        boolean used = TestGameCompat.useItemOn(state, tool, level, player, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(used && node.motorCounterClockwise() && node.machineControl(null).mode() == 0,
                "the monkey wrench reverses the motor while leaving the cover selector unchanged");
        helper.succeed();
    }

    private static ItemStack cover(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId(id)));
    }

    @GameTest(template = "test_empty")
    public static void removingBatteryBoxDropsItsInstalledCellOnce(GameTestHelper helper) {
        var node = placeNode(helper, "battery_box_lv");
        var battery = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LEAD_ACID, 1);
        helper.assertTrue(node.installBattery(new ItemStack(battery)), "the box accepts the cell");
        var slots = node.batteryInventory();
        var level = helper.getLevel();
        var pos = node.getBlockPos();
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.assertTrue(slots.getStackInSlot(0).isEmpty(), "removing the box clears its occupied slot");
        node.dropContents();
        helper.assertTrue(countDrops(node, new ItemStack(battery)) == 1,
                "block removal and repeated cleanup drop exactly one cell");
        helper.succeed();
    }

    private static int countDrops(EnergyNodeBlockEntity node, ItemStack expected) {
        return node.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(node.getBlockPos())).stream()
                .map(ItemEntity::getItem)
                .filter(stack -> stack.is(expected.getItem()))
                .mapToInt(ItemStack::getCount)
                .sum();
    }

    @GameTest(template = "test_empty")
    public static void deviceQueriesFollowTheBoundSpec(GameTestHelper helper) {
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var node = GTEnergyNodes.ENERGY_NODE.get().create(
                pos, energyBlock("electric_cooler_lv").defaultBlockState());
        helper.assertTrue(!node.isTransformer() && !node.isOriginalMotor() && !node.isTurbine(),
                "a plain device is none of the special node kinds");
        helper.assertTrue(node.deviceMenu() == null && node.batteryStatus() == null && node.steamStatus() == null,
                "a plain device has no device-specific view or menu");

        var transformer = (EnergyNodeBlock) BuiltInRegistries.BLOCK.get(Mc.gregtechId("rotation_transformer_wood"));
        node.retuneDevice(transformer.spec());
        helper.assertTrue(transformer.isTransformer() && node.isRotationTransformer() && node.isInvertible(),
                "block and entity recognize the same rotation transformer");

        node.retuneDevice(energyBlock("steam_turbine_bronze").spec());
        helper.assertTrue(node.steamStatus() != null && node.steamStatus().capacity() > 0 && !node.isRainProof(null),
                "a turbine exposes its steam tank");

        node.retuneDevice(energyBlock("solar_panel_silicon").spec());
        helper.assertTrue(node.steamStatus() == null && node.isRainProof(null) && node.isThunderProof(null),
                "rebinding replaces the steam view with the solar weather rules");

        var motor = (EnergyNodeBlock) BuiltInRegistries.BLOCK.get(Mc.gregtechId("electric_motor_lv"));
        node.retuneDevice(motor.spec());
        helper.assertTrue(motor.isOriginalMotor() && node.isOriginalMotor() && !node.isTransformer(),
                "rebinding uses the current spec");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void rotationTransformerWaitsForWorldBeforeEmitting(GameTestHelper helper) {
        var block = BuiltInRegistries.BLOCK.get(Mc.gregtechId("rotation_transformer_wood"));
        var state = block.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.NORTH);
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var node = GTEnergyNodes.ENERGY_NODE.get().create(pos, state);
        var ru = GregTechTags.Energy.RU;
        long size = node.spec().inputRate();
        helper.assertTrue(node.doEnergyInjection(ru, Direction.NORTH, -size, 1, true) == 1,
                "rotation transformer accepts the signed input packet");
        EnergyNodeBlockEntity.serverTick(helper.getLevel(), pos, state, node);
        helper.assertTrue(node.stored() == size, "a detached transformer must keep its input");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void customCoolerUsesDeclaredBehavior(GameTestHelper helper) {
        var level = helper.getLevel();
        var block = BuiltInRegistries.BLOCK.get(Mc.gregtechId("electric_cooler_lv"));
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = block.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, state);
        var node = (EnergyNodeBlockEntity) level.getBlockEntity(pos);
        var oldControl = node.machineControl(null);
        var eu = GregTechTags.Energy.EU;
        var cold = GregTechTags.Energy.CU;
        var heat = GregTechTags.Energy.HU;
        var spec = EnergyNodeSpec.builder("test_conditioner", node.spec().material())
                .deviceType(EnergyNodeSpec.DeviceType.COOLER)
                .texture(node.spec().textureFolder())
                .input(eu, 32)
                .output(cold, 8)
                .capacity(64)
                .name("Test Conditioner")
                .build();
        node.retuneDevice(spec);

        helper.assertTrue(node.isEnergyEmittingTo(cold, Direction.NORTH, false)
                        && node.isEnergyEmittingTo(heat, Direction.SOUTH, false)
                        && !node.isEnergyEmittingTo(heat, Direction.NORTH, false),
                "the cooler has distinct front cold and rear heat outputs");
        oldControl.setMode(4);
        helper.assertTrue(node.machineControl(null).mode() == 4, "the retained control updates the new converter");
        helper.assertTrue(node.doEnergyInjection(eu, Direction.SOUTH, 32, 1, true) == 0
                        && node.doEnergyInjection(eu, Direction.EAST, 32, 1, false) == 1 && node.stored() == 0,
                "only lateral inputs accept simulated packets");
        helper.assertTrue(node.doEnergyInjection(eu, Direction.EAST, 32, 1, true) == 1 && node.stored() == 32,
                "an actual packet fills the converter buffer");
        EnergyNodeBlockEntity.serverTick(level, pos, state, node);
        helper.assertTrue(oldControl.running() && node.stored() == 0,
                "the converter consumes its input even without an output receiver");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void zpmDischargerPlacementDerivesLoadedAndFacingBeforeFirstTick(GameTestHelper helper) {
        var level = helper.getLevel();
        var dischargerBlock = gregtech.content.registry.GTLasers.ZPM_DISCHARGER_BASIC.get();
        var item = (net.minecraft.world.item.BlockItem) dischargerBlock.asItem();

        BlockPos floorA = helper.absolutePos(new BlockPos(1, 0, 1));
        BlockPos posA = floorA.above();
        BlockPos floorB = helper.absolutePos(new BlockPos(3, 0, 1));
        BlockPos posB = floorB.above();
        level.setBlockAndUpdate(floorA, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(floorB, Blocks.STONE.defaultBlockState());

        var player = TestGameCompat.mockPlayer(helper);
        var packedInventory = new GTItemStackHandler(1);
        player.setXRot(0.0F);
        player.setYRot(90.0F);
        player.setYHeadRot(90.0F);

        ItemStack packedStack = new ItemStack(item);
        packedInventory.setStackInSlot(0, gregtech.content.energy.ZpmEnergy.charged());
        CompoundTag packedData = new CompoundTag();
        packedData.put(
                gregtech.content.blockentity.energy.ZpmDischargerBlockEntity.INVENTORY_KEY,
                gregtech.bridge.stack.HandlerNbt.save(packedInventory, level.registryAccess()));
        gregtech.bridge.stack.BlockEntityData.write(
                packedStack, packedData, gregtech.content.registry.GTBlockEntities.ZPM_DISCHARGER.get());

        player.setItemInHand(InteractionHand.MAIN_HAND, packedStack);
        var packedCtx = new net.minecraft.world.item.context.BlockPlaceContext(
                level,
                player,
                InteractionHand.MAIN_HAND,
                packedStack,
                new BlockHitResult(Vec3.atCenterOf(floorA), Direction.UP, floorA, false));
        helper.assertTrue(
                item.place(packedCtx).consumesAction(),
                "placing a packed ZPM discharger succeeds through BlockItem#place");

        var placedPacked = level.getBlockState(posA);
        helper.assertTrue(
                placedPacked.is(dischargerBlock)
                        && placedPacked.getValue(gregtech.content.block.energy.ZpmDischargerBlock.LOADED)
                        && !placedPacked.getValue(gregtech.content.block.energy.ZpmDischargerBlock.ACTIVE)
                        && placedPacked.getValue(DirectionalBlock.FACING) == Direction.EAST,
                "packed discharger sets LOADED=true and inherits facing before the first server tick");

        ItemStack emptyStack = new ItemStack(item);
        player.setItemInHand(InteractionHand.MAIN_HAND, emptyStack);
        var emptyCtx = new net.minecraft.world.item.context.BlockPlaceContext(
                level,
                player,
                InteractionHand.MAIN_HAND,
                emptyStack,
                new BlockHitResult(Vec3.atCenterOf(floorB), Direction.UP, floorB, false));
        helper.assertTrue(
                item.place(emptyCtx).consumesAction(),
                "placing an empty ZPM discharger succeeds through BlockItem#place");

        var placedEmpty = level.getBlockState(posB);
        helper.assertTrue(
                placedEmpty.is(dischargerBlock)
                        && !placedEmpty.getValue(gregtech.content.block.energy.ZpmDischargerBlock.LOADED)
                        && placedEmpty.getValue(DirectionalBlock.FACING) == Direction.EAST,
                "empty discharger keeps LOADED=false and inherits facing on placement");

        level.setBlockAndUpdate(posA, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(posB, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void creativeTabsOrderEnergyDevicesAndEmitChargedStacks(GameTestHelper helper) {
        var voltageTiers = java.util.List.of("ulv", "lv", "mv", "hv", "ev", "iv", "luv", "zpm", "uv", "puv1", "xv");
        var transformerSteps =
                java.util.List.of("ulv_lv", "lv_mv", "mv_hv", "hv_ev", "ev_iv", "iv_luv", "luv_zpm", "zpm_uv", "uv_xv");
        var voltagePattern = java.util.regex.Pattern.compile("^(.+)_(ulv|lv|mv|hv|ev|iv|luv|zpm|uv|puv1|xv)$");
        var txPattern = java.util.regex.Pattern.compile(
                "^(transformer)_(ulv_lv|lv_mv|mv_hv|hv_ev|ev_iv|iv_luv|luv_zpm|zpm_uv|uv_xv)$");
        var trailingNumber = java.util.regex.Pattern.compile("^(.+)_([0-9]+)$");
        var usbPattern = java.util.regex.Pattern.compile("^usb([0-9]+)_(.+)$");

        // Rule scan across every live creative page: voltage-tiered and numeric series must stay strictly ascending.
        for (String family : gregtech.content.creative.CreativeTabCatalog.FAMILIES) {
            var paths = creativePaths(family);
            var lastRank = new java.util.HashMap<String, Integer>();
            var lastPath = new java.util.HashMap<String, String>();
            for (String path : paths) {
                if (path.startsWith("long_dist_transformer_")) continue;
                var tx = txPattern.matcher(path);
                if (tx.matches()) {
                    assertRankNonDecreasing(
                            helper, family, "tx:" + tx.group(1), path, transformerSteps.indexOf(tx.group(2)), lastRank, lastPath);
                    continue;
                }
                var volt = voltagePattern.matcher(path);
                if (volt.matches()) {
                    assertRankNonDecreasing(
                            helper, family, "v:" + volt.group(1), path, voltageTiers.indexOf(volt.group(2)), lastRank, lastPath);
                }
                var num = trailingNumber.matcher(path);
                if (num.matches()
                        && (path.startsWith("integrated_circuit_") || path.startsWith("axle_"))) {
                    assertRankNonDecreasing(
                            helper, family, "n:" + num.group(1), path, Integer.parseInt(num.group(2)), lastRank, lastPath);
                }
                var usb = usbPattern.matcher(path);
                if (usb.matches()) {
                    assertRankNonDecreasing(
                            helper, family, "u:" + usb.group(2), path, Integer.parseInt(usb.group(1)), lastRank, lastPath);
                }
            }
        }

        // Runtime interleaving of battery boxes and crystal chargers per voltage tier.
        var expectedBoxes = new java.util.ArrayList<String>();
        var expectedChargers = new java.util.ArrayList<String>();
        for (String tier : gregtech.content.energy.BatteryBoxDefinitions.TIERS) {
            expectedBoxes.add("battery_box_" + tier);
            expectedBoxes.add("energy_storage_" + tier);
            expectedChargers.add("crystal_charger_" + tier);
            expectedChargers.add("large_crystal_charger_" + tier);
        }
        helper.assertTrue(
                expectedBoxes.equals(creativePaths("battery_boxes")),
                "battery_boxes must interleave regular/large ULV..XV, got " + creativePaths("battery_boxes"));
        helper.assertTrue(
                expectedChargers.equals(creativePaths("crystal_chargers")),
                "crystal_chargers must interleave regular/large ULV..XV, got " + creativePaths("crystal_chargers"));

        // Runtime charged-stack invariants: ZPM and rechargeable scanners must carry full charge.
        var zpmStacks = java.util.List.copyOf(
                gregtech.bootstrap.registration.OriginCreativeContents.contents("zpm"));
        var zpmPaths = zpmStacks.stream()
                .map(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getPath())
                .toList();
        helper.assertTrue(
                java.util.List.of("zpm_discharger_basic", "zpm_discharger_advanced", "zpm").equals(zpmPaths),
                "zpm tab must order dischargers before zpm, got " + zpmPaths);
        helper.assertTrue(
                gregtech.content.energy.ZpmEnergy.stored(zpmStacks.get(2))
                        == gregtech.content.energy.ZpmEnergy.CAPACITY,
                "creative ZPM must carry full charge, got "
                        + gregtech.content.energy.ZpmEnergy.stored(zpmStacks.get(2)));

        boolean sawChargedScanner = false;
        boolean sawChargedCropnalyzer = false;
        for (var stack : gregtech.bootstrap.registration.OriginCreativeContents.contents("equipment")) {
            if (stack.getItem() instanceof gregtech.content.item.ScannerItem scanner && !scanner.spec().debug()) {
                String path = BuiltInRegistries.ITEM.getKey(scanner).getPath();
                long stored = scanner.getEnergyStored(stack, GregTechTags.Energy.EU);
                helper.assertTrue(
                        stored == scanner.spec().capacity(),
                        "creative scanner " + path + " must be fully charged, got " + stored);
                if (path.equals("portable_scanner")) sawChargedScanner = true;
                if (path.equals("portable_cropnalyzer")) sawChargedCropnalyzer = true;
            }
        }
        helper.assertTrue(
                sawChargedScanner && sawChargedCropnalyzer,
                "equipment tab must contain fully charged portable_scanner and portable_cropnalyzer");

        // Runtime family()-routing boundary checks that pure core JUnit cannot exercise.
        helper.assertTrue(
                creativePaths("axles").contains("engine_rotation_wood")
                        && creativePaths("axles").contains("engine_rotation_tungsten_steel")
                        && creativePaths("engines").stream().noneMatch(p -> p.startsWith("engine_rotation_")),
                "engine_rotation_* must route to axles, not engines");
        helper.assertTrue(
                creativePaths("multiblocks").contains("magnalium_steam_turbine_main_housing")
                        && creativePaths("multiblocks").contains("fusion_reactor_main")
                        && creativePaths("multiblocks").contains("heat_exchanger_main")
                        && creativePaths("turbines").stream().noneMatch(p -> p.endsWith("_turbine_main_housing"))
                        && !creativePaths("basic_machines").contains("fusion_reactor_main")
                        && !creativePaths("heat_exchangers").contains("heat_exchanger_main"),
                "multiblock controllers and large turbine housings must route to multiblocks");
        helper.assertTrue(
                creativePaths("technology").contains("pressure_value")
                        && creativePaths("technology").contains("progress_sensor")
                        && creativePaths("technology").contains("usb1_cable")
                        && !creativePaths("basic_machines").contains("pressure_value")
                        && !creativePaths("redstone_wires").contains("usb1_cable"),
                "pressure_value, progress_sensor and usb*_cable must route to technology");
        helper.succeed();
    }

    private static java.util.List<String> creativePaths(String family) {
        return gregtech.bootstrap.registration.OriginCreativeContents.contents(family).stream()
                .map(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getPath())
                .toList();
    }

    private static void assertRankNonDecreasing(
            GameTestHelper helper,
            String family,
            String key,
            String path,
            int rank,
            java.util.Map<String, Integer> lastRank,
            java.util.Map<String, String> lastPath) {
        Integer prev = lastRank.get(key);
        helper.assertTrue(
                prev == null || rank >= prev,
                "out-of-order series in creative tab " + family + ": " + path + " (rank " + rank + ") appeared after "
                        + lastPath.get(key) + " (rank " + prev + ")");
        lastRank.put(key, rank);
        lastPath.put(key, path);
    }
}
