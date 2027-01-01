package gregtech.gametest;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.blockentity.machine.ImplosionCompressorControllerBlockEntity;
import gregtech.content.blockentity.machine.LargeDynamoControllerBlockEntity;
import gregtech.content.blockentity.machine.LargeGasTurbineControllerBlockEntity;
import gregtech.content.blockentity.machine.LargeRecipeMachineBlockEntity;
import gregtech.content.blockentity.machine.LargeTurbineControllerBlockEntity;
import gregtech.content.blockentity.machine.LogisticsCoreControllerBlockEntity;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.blockentity.machine.OriginalLargeBoilerControllerBlockEntity;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.CoverAdmission;
import gregtech.content.cover.CoverPlacement;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.multiblock.ControllerDeclarations;
import gregtech.content.multiblock.ControllerStructureLayouts;
import gregtech.content.multiblock.LargeMachineParts;
import gregtech.content.multiblock.OriginalMultiblockPortRules;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTMultiblocks;
import gregtech.content.registry.MultiblockRegistration;
import gregtech.engine.energy.BoilerRules;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import gregtech.engine.multiblock.tracking.*;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Registration, saved-entity factories and previews must describe the same controllers. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MultiblockDeclarationTests {
    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void registeredRecipeLayoutUsesTheDeclaredFactory(GameTestHelper helper) {
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "largecentrifuge_tungsten_steel"));
        var registered = (LargeRecipeMachineBlockEntity) MultiblockRegistration.controllers().get(block);
        var specialized = new LargeRecipeMachineBlockEntity(registered.getType(), BlockPos.ZERO, registered.getBlockState(), registered.spec()) {
            @Override
            public StructureDefinition.Declarative createStructureDefinition() {
                throw new AssertionError("The generic binding must use its declared layout factory");
            }
        };
        specialized.seal();
        var definition = specialized.structureDefinition();
        helper.assertTrue("largecentrifuge".equals(definition.overlayMachine()),
                "the generic recipe binding still resolves the controller's machine type");
        var implosion = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "implosion_compressor_main"));
        var preview = (ImplosionCompressorControllerBlockEntity) MultiblockRegistration.controllers().get(implosion);
        var port = preview.portItems(Role.ITEM_IO);
        helper.assertTrue(preview.getLevel() == null && port != null && port.getSlots() > 0
                        && port.getSlots() == preview.itemView().getSlots()
                        && port.insertItem(0, new ItemStack(Items.IRON_INGOT), false).is(Items.IRON_INGOT)
                        && preview.inventory().getStackInSlot(0).isEmpty(),
                "Detached validation needs the declared slot shape without a world lookup or a writable port");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "controller_layout_epoch", timeoutTicks = 100)
    public static void layoutEpochInvalidatesOnlyTheNamedUntaggedController(GameTestHelper helper) {
        var centrifuge = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "largecentrifuge_tungsten_steel"));
        var recipe = MultiblockRegistration.controllers().get(centrifuge);
        helper.assertTrue(recipe != null && "largecentrifuge".equals(recipe.structureDefinition().overlayMachine()),
                "the recipe controller supplies its machine type as the overlay key");
        helper.assertTrue(StructurePlan.minimum(StructurePlan.compile(recipe)).size() == 17,
                "the registered centrifuge uses both layers of its declared layout");

        var level = helper.getLevel();
        var addonPos = helper.absolutePos(new BlockPos(1, 1, 3));
        var addonBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(addonPos, addonBlock.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var wall = LargeMachineParts.block(18009).defaultBlockState();
        for (var pos : java.util.List.of(addonPos.east(), addonPos.east().above(), addonPos.east(2), addonPos.south()))
            level.setBlockAndUpdate(pos, wall);
        var addon = (TrackedMultiblock) level.getBlockEntity(addonPos);
        helper.assertTrue("ports_api_test".equals(addon.structureDefinition().overlayMachine())
                        && !addon.structureDefinition().usesTags(),
                "the addon recipe controller tracks its untagged ports layout");

        var fuelPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var fuelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "turbine_api_test"));
        level.setBlockAndUpdate(fuelPos, fuelBlock.defaultBlockState());
        level.setBlockAndUpdate(fuelPos.east(), wall);
        var fuel = (TrackedMultiblock) level.getBlockEntity(fuelPos);
        helper.assertTrue("test_fuel_turbine".equals(fuel.structureDefinition().overlayMachine())
                        && !fuel.structureDefinition().usesTags(),
                "the fuel controller uses its declared machine type, distinct from its block and layout template names");

        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(StructureTracking.query(fuel) && StructureTracking.query(addon),
                        "both untagged structures must form before the layout epoch changes"))
                .thenExecute(() -> {
                    StructureEpoch.bump(java.util.Set.of("test_fuel_turbine"));
                    helper.assertFalse(StructureTracking.query(fuel), "the changed fuel machine immediately loses its formed state");
                    helper.assertTrue(StructureTracking.query(addon), "the unaffected recipe machine stays formed");
                })
                .thenWaitUntil(() -> helper.assertTrue(StructureTracking.query(fuel), "the fuel structure reforms on rescan"))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void registeredControllersUseTheSameDeclaration(GameTestHelper helper) {
        var controllers = MultiblockRegistration.controllers();
        int discovered = 0;
        for (var block : BuiltInRegistries.BLOCK) {
            if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("gt6ce")
                    || !(block instanceof EntityBlock source)) continue;
            var placed = source.newBlockEntity(BlockPos.ZERO, block.defaultBlockState());
            if (!(placed instanceof TrackedMultiblock tracked)) continue;
            discovered++;
            String id = BuiltInRegistries.BLOCK.getKey(block).toString();
            helper.assertTrue(controllers.containsKey(block), "Missing declared controller " + id);
            var loaded = placed.getType().create(BlockPos.ZERO, block.defaultBlockState());
            helper.assertTrue(loaded != null && loaded.getClass() == placed.getClass(), "Saved entity factory differs: " + id);
            var pattern = ((StructureDefinition.Declarative) tracked.structureDefinition()).compile(Direction.NORTH);
            var preview = ControllerStructureLayouts.plans().get(block);
            var expected = StructurePlan.preview(pattern).stream()
                    .map(cell -> new StructurePlan.Cell(cell.offset(), cell.specification(), null)).toList();
            helper.assertTrue(expected.equals(preview), "Preview cells or roles differ: " + id);
        }
        helper.assertTrue(discovered > 0, "No built-in multiblocks were checked");
        var lightningBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "lightning_rod_electric_output"));
        var lightningPlan = ControllerStructureLayouts.plans().get(lightningBlock);
        helper.assertTrue(
                lightningPlan != null
                        && lightningPlan.stream()
                                        .filter(cell -> cell.specification().block()
                                                == LargeMachineParts.block(18104))
                                        .count()
                                == 1,
                "Lightning preview lost its single example rod");
        System.out.println("MULTIBLOCK_DECLARATIONS controllers=" + discovered);
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void largeBoilerKeepsFacingAndPortAssignments(GameTestHelper helper) {
        var controller = GTMultiblocks.findPart(17202).get();
        var origin = helper.absolutePos(new BlockPos(3, 1, 2));
        var level = helper.getLevel();
        level.setBlockAndUpdate(origin,
                controller.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        helper.assertTrue(level.getBlockEntity(origin) instanceof OriginalLargeBoilerControllerBlockEntity,
                "Titanium boiler controller has no block entity");
        var boiler = (OriginalLargeBoilerControllerBlockEntity) level.getBlockEntity(origin);
        var definition = boiler.createStructureDefinition();
        var openings = Set.of(new BlockPos(0, 2, 1), new BlockPos(-1, 1, 1), new BlockPos(1, 1, 1),
                new BlockPos(0, 1, 0), new BlockPos(0, 1, 2));
        for (Direction front : Direction.Plane.HORIZONTAL) {
            var cells = StructurePlan.minimum(definition.compile(front));
            helper.assertTrue(cells.size() == 35, "Expected 35 checked boiler cells facing " + front);
            helper.assertTrue(cells.stream().noneMatch(cell -> cell.offset().equals(BlockPos.ZERO)),
                    "The boiler matcher includes the controller position");
            for (var cell : cells) {
                var spec = cell.specification();
                var local = new BlockPos(spec.right(), spec.up(), spec.back());
                helper.assertTrue(cell.offset().equals(spec.at(BlockPos.ZERO, front)),
                        "Wrong boiler offset for " + spec + " facing " + front);
                helper.assertTrue(spec.design() == (openings.contains(local) ? 1 : -1),
                        "Wrong opening design at " + local);
                var role = switch (local.getY()) {
                    case -1 -> Role.HEAT_INPUT;
                    case 0 -> Role.FLUID_INPUT;
                    case 1 -> local.equals(new BlockPos(0, 1, 1)) ? Role.AIR : Role.FLUID_OUTPUT;
                    case 2 -> Role.FLUID_OUTPUT;
                    default -> throw new AssertionError("Unexpected boiler cell " + spec);
                };
                helper.assertTrue(spec.role() == role, "Wrong boiler port role at " + local);
                switch (role) {
                    case HEAT_INPUT -> helper.assertTrue(spec.part() == 18101, "Expected a heat transmitter");
                    case FLUID_INPUT -> helper.assertTrue(spec.part() == 18026
                            && spec.ports().equals(OriginalMultiblockPortRules.BOILER_WATER),
                            "Expected a titanium wall with the boiler water port");
                    case FLUID_OUTPUT -> helper.assertTrue(spec.part() == 18026
                            && spec.ports().equals(OriginalMultiblockPortRules.BOILER_STEAM),
                            "Expected a titanium wall with the boiler steam port");
                    default -> helper.assertTrue(spec.part() == 0, "Expected an empty boiler cavity");
                }
            }
        }
        for (var cell : StructurePlan.minimum(definition.compile(Direction.EAST))) {
            level.setBlockAndUpdate(origin.offset(cell.offset()), cell.specification().block().defaultBlockState());
        }
        var cavity = origin.west().above();
        var water = FluidAmount.of(Fluids.WATER, 1);
        var input = boiler.resolveGTFluidCapability(Direction.EAST);
        helper.assertTrue(input != null, "Missing boiler controller fluid view");
        var lookup = level.registryAccess();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(boiler.isStructureOk(), "Large boiler did not form"))
                .thenExecute(() -> {
                    helper.assertTrue(input.fill(water, FluidAction.SIMULATE) == 1 && boiler.waterAmount() == 0
                                    && boiler.insertHeat(BoilerRules.HU_PER_WATER, true) == BoilerRules.HU_PER_WATER
                                    && boiler.storedHeat() == 0, "Boiler simulation changed stored resources");
                    input.fill(water, FluidAction.EXECUTE);
                    boiler.insertHeat(BoilerRules.HU_PER_WATER, false);
                    var saved = NbtCompat.saveWithoutMetadata(boiler, lookup);
                    helper.assertTrue(!saved.contains("gt.machine") && saved.getCompound("gt.water").getLong("Amount") == 1
                                    && saved.getLong("gt.heat") == BoilerRules.HU_PER_WATER, "Flat boiler save changed");
                    NbtCompat.loadBlockEntity(boiler, new CompoundTag(), lookup);
                    helper.assertTrue(boiler.storedHeat() == 0 && boiler.waterAmount() == 0, "Reload retained missing fields");
                    level.setBlockAndUpdate(cavity, Blocks.DIRT.defaultBlockState());
                    NbtCompat.loadBlockEntity(boiler, saved, lookup);
                })
                .thenWaitUntil(() -> helper.assertFalse(boiler.isStructureOk(), "Boiler formed without a hollow center"))
                .thenExecute(() -> helper.assertTrue(input.fill(water, FluidAction.EXECUTE) == 0
                                && boiler.insertHeat(1, false) == 0, "A saved formed bit reopened an incomplete boiler"))
                .thenWaitUntil(() -> helper.assertTrue(boiler.steamAmount() == BoilerRules.STEAM_PER_WATER
                                && boiler.storedHeat() == 0 && boiler.waterAmount() == 0,
                        "The unformed boiler did not process the retained heat and water exactly once"))
                .thenExecute(() -> level.setBlockAndUpdate(cavity, Blocks.AIR.defaultBlockState()))
                .thenWaitUntil(() -> helper.assertTrue(boiler.isStructureOk(), "Repaired boiler did not reform"))
                .thenExecute(() -> {
                    helper.assertTrue(input.fill(water, FluidAction.EXECUTE) == 1, "Retained view did not reopen");
                    level.removeBlock(origin, false);
                    helper.assertTrue(input.getTanks() == 0 && input.fill(water, FluidAction.EXECUTE) == 0,
                            "Retained boiler view survived replacement");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void invarBoilerCoversFollowTheFormedShell(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(3, 2, 2));
        var controller = GTMultiblocks.findPart(17205).get();
        level.setBlockAndUpdate(origin, controller.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        var boiler = (OriginalLargeBoilerControllerBlockEntity) level.getBlockEntity(origin);
        var shutter = cover("shutter_cover");
        CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
        helper.assertTrue(boiler.attachCover(Direction.WEST, shutter) && boiler.isCoverShuttered(Direction.WEST),
                "A loose controller must not predict the shell");
        for (var cell : StructurePlan.minimum(StructurePlan.compile(boiler)))
            level.setBlockAndUpdate(origin.offset(cell.offset()), cell.specification().block().defaultBlockState());
        var wall = (MultiblockPortBlockEntity) level.getBlockEntity(origin.above());
        var pump = cover("compact_electric_pump_lv");
        var water = FluidAmount.of(Fluids.WATER, 1);
        var cavity = origin.west().above();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(boiler.isStructureOk(), "Invar boiler did not form"))
                .thenExecute(() -> {
                    helper.assertFalse(StructureTracking.tracker(boiler).containsFormedPart(cavity),
                            "Required air must not become an interaction target");
                    // Independent 3 x 4 x 3 envelope, including the heat layer and the required air cell.
                    for (var cell : BlockPos.betweenClosed(origin.offset(-2, -1, -1), origin.offset(0, 2, 1))) {
                        if (cell.equals(cavity)) continue;
                        var host = level.getBlockEntity(cell);
                        for (Direction side : Direction.values()) {
                            var to = cell.relative(side).subtract(origin);
                            boolean outside = to.getX() < -2 || to.getX() > 0 || to.getY() < -1 || to.getY() > 2
                                    || Math.abs(to.getZ()) > 1;
                            helper.assertTrue(CoverAdmission.allowCovers(host, side) == outside,
                                    "Wrong boiler face at " + cell.subtract(origin) + " toward " + side);
                        }
                    }
                    helper.assertTrue(!boiler.isCoverShuttered(Direction.WEST) && boiler.getCover(Direction.WEST).is(shutter.getItem())
                                    && BlockCapabilities.fluidHandler(boiler, Direction.WEST).fill(water, FluidAction.SIMULATE) == 1,
                            "The preinstalled shutter still gates water or was deleted");
                    helper.assertTrue(!boiler.attachCover(Direction.UP, shutter) && !wall.attachCover(Direction.DOWN, shutter),
                            "The controller/wall seam accepted a shutter");
                    helper.assertTrue(!CoverPlacement.canPlace(level, origin.above(), Direction.WEST, pump)
                                    && !wall.attachCover(Direction.WEST, pump)
                                    && CoverPlacement.canPlace(level, origin.above(), Direction.EAST, pump)
                                    && wall.attachCover(Direction.EAST, pump),
                            "The steam outlet must accept a pump only on its outer face");
                    // Recreate a saved inner pump from the same wall's valid external stack.
                    var lookup = level.registryAccess();
                    var tag = NbtCompat.saveWithoutMetadata(wall, lookup);
                    tag.put("gt_cover_" + Direction.WEST.ordinal(), NbtCompat.saveItem(pump, lookup));
                    NbtCompat.loadBlockEntity(wall, tag, lookup);
                    helper.assertTrue(ComponentCoverAccess.allowsFluid(wall, Direction.WEST, water, true)
                                    && !ComponentCoverAccess.allowsFluid(wall, Direction.EAST, water, true),
                            "Only the outward pump should restrict insertion");
                    level.setBlockAndUpdate(cavity, Blocks.STONE.defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertFalse(boiler.isStructureOk(), "Filled cavity did not break the boiler"))
                .thenExecute(() -> {
                    helper.assertTrue(boiler.isCoverShuttered(Direction.WEST)
                                    && !ComponentCoverAccess.allowsFluid(wall, Direction.WEST, water, true),
                            "Breaking the shell did not restore the shutter and old pump");
                    level.setBlockAndUpdate(cavity, Blocks.AIR.defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertTrue(boiler.isStructureOk(), "Boiler did not reform"))
                .thenExecute(() -> helper.assertTrue(!boiler.isCoverShuttered(Direction.WEST)
                                && wall.removeCover(Direction.WEST).is(pump.getItem())
                                && wall.removeCover(Direction.WEST).isEmpty()
                                && wall.getCover(Direction.EAST).is(pump.getItem()),
                        "A disabled pump must be recoverable exactly once without disturbing the exterior"))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void formedShellDisablesInnerFilterCoversUntilBroken(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var origin = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(
                origin, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var machine = (LargeRecipeMachineBlockEntity) level.getBlockEntity(origin);
        var water = FluidAmount.of(Fluids.WATER, 100);
        var lava = FluidAmount.of(Fluids.LAVA, 100);
        var coal = new ItemStack(Items.COAL);
        var iron = new ItemStack(Items.IRON_INGOT);

        var fluidFilter = cover("fluid_filter");
        helper.assertTrue(
                CoverUtilityBehaviors.setFluidFilter(fluidFilter, lava, lookup), "Fluid filter accepted lava sample");
        var itemFilter = cover("item_filter");
        helper.assertTrue(
                CoverUtilityBehaviors.setItemFilter(itemFilter, coal, lookup), "Item filter accepted coal sample");
        helper.assertTrue(
                machine.attachCover(Direction.EAST, fluidFilter) && machine.attachCover(Direction.SOUTH, itemFilter),
                "Unformed machine refused inner filter covers");
        helper.assertTrue(
                !ComponentCoverAccess.allowsFluid(machine, Direction.EAST, water, true)
                        && ComponentCoverAccess.allowsFluid(machine, Direction.EAST, lava, true)
                        && !ComponentCoverAccess.allowsItem(machine, Direction.SOUTH, iron, true)
                        && ComponentCoverAccess.allowsItem(machine, Direction.SOUTH, coal, true),
                "Unformed inner filters must enforce configured samples");

        for (var cell : StructurePlan.minimum(StructurePlan.compile(machine)))
            level.setBlockAndUpdate(origin.offset(cell.offset()), cell.specification().block().defaultBlockState());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk(), "Ports test multiblock did not form"))
                .thenExecute(() -> {
                    helper.assertTrue(
                            ComponentCoverAccess.allowsFluid(machine, Direction.EAST, water, true)
                                    && BlockCapabilities.fluidHandler(machine, Direction.EAST)
                                                    .fill(water, FluidAction.SIMULATE)
                                            == 100
                                    && ComponentCoverAccess.allowsItem(machine, Direction.SOUTH, iron, true)
                                    && BlockCapabilities.itemHandler(machine, Direction.SOUTH)
                                            .insertItem(0, iron, true)
                                            .isEmpty(),
                            "Formed shell must disable inner fluid and item filter covers");
                    helper.assertTrue(
                            machine.getCover(Direction.EAST).is(fluidFilter.getItem())
                                    && CoverUtilityBehaviors.fluidFilter(machine.getCover(Direction.EAST), lookup)
                                                    .fluid()
                                            == Fluids.LAVA
                                    && machine.getCover(Direction.SOUTH).is(itemFilter.getItem())
                                    && CoverUtilityBehaviors.itemFilter(machine.getCover(Direction.SOUTH), lookup)
                                            .is(Items.COAL),
                            "Formation must preserve inner filter covers and their samples");
                    level.removeBlock(origin.east(2), false);
                })
                .thenWaitUntil(
                        () -> helper.assertFalse(machine.isStructureOk(), "Removing a wall did not break multiblock"))
                .thenExecute(() -> helper.assertTrue(
                        !ComponentCoverAccess.allowsFluid(machine, Direction.EAST, water, true)
                                && ComponentCoverAccess.allowsFluid(machine, Direction.EAST, lava, true)
                                && !ComponentCoverAccess.allowsItem(machine, Direction.SOUTH, iron, true)
                                && ComponentCoverAccess.allowsItem(machine, Direction.SOUTH, coal, true),
                        "Breaking the shell must restore inner fluid and item filter samples"))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void removingDisabledSwitchLeavesOuterSwitchInControl(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var machine = (LargeRecipeMachineBlockEntity) level.getBlockEntity(origin);
        var internal = cover("redstone_machine_switch");
        CoverStackData.putBoolean(internal, "gt.cover.inverted", true);
        helper.assertTrue(machine.attachCover(Direction.UP, cover("redstone_machine_switch"))
                        && machine.attachCover(Direction.EAST, internal),
                "Unformed machine refused its switches");
        for (var cell : StructurePlan.minimum(StructurePlan.compile(machine)))
            level.setBlockAndUpdate(origin.offset(cell.offset()), cell.specification().block().defaultBlockState());
        var control = machine.machineControl(null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk() && control.available() && !control.enabled(),
                        "The internal switch overrode the unpowered external switch"))
                .thenExecute(() -> helper.assertTrue(machine.removeCover(Direction.EAST).is(internal.getItem())
                                && !control.enabled(),
                        "Removing a disabled switch reset the active outside switch"))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void verticalLogisticsCoreChecksBothCoverStores(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 5, 2));
        level.setBlockAndUpdate(origin, GTMultiblocks.LOGISTICS_CORE.get().defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.UP));
        var core = (LogisticsCoreControllerBlockEntity) level.getBlockEntity(origin);
        var covers = core.logisticsCovers();
        var bus = cover("filtered_logistics_import_bus_item");
        helper.assertTrue(covers.attach(Direction.DOWN, cover("logistics_display_cpu_logic"))
                        && core.attachCover(Direction.WEST, cover("cover_controller")) && core.panels().stopped(),
                "Unformed controller rejected logistics or panel covers");
        covers.setDisplay(Direction.DOWN, 1, 1);
        helper.assertTrue(covers.displaySignal(Direction.DOWN) == 15, "CPU display did not emit before formation");
        for (var cell : StructurePlan.minimum(StructurePlan.compile(core)))
            level.setBlockAndUpdate(origin.offset(cell.offset()), cell.specification().block().defaultBlockState());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(core.isStructureOk() && !core.panels().stopped(),
                        "Internal controller cover stopped the formed core's external covers"))
                .thenExecute(() -> {
                    var vent = (MultiblockPortBlockEntity) level.getBlockEntity(origin.east());
                    helper.assertTrue(covers.displaySignal(Direction.DOWN) == 0
                                    && !CoverPlacement.canPlace(level, origin, Direction.EAST, bus)
                                    && !covers.attach(Direction.EAST, bus) && covers.attach(Direction.UP, bus)
                                    && !vent.logisticsCovers().attach(Direction.WEST, bus)
                                    && vent.logisticsCovers().attach(Direction.UP, bus),
                            "CPU display or logistics bus bypassed the formed shell");
                    level.removeBlock(origin.below(4), false);
                })
                .thenWaitUntil(() -> helper.assertTrue(!core.isStructureOk() && core.panels().stopped()
                                && covers.displaySignal(Direction.DOWN) == 15,
                        "Breaking the core failed to restore the original display and controller"))
                .thenSucceed();
    }

    private static ItemStack cover(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", id)));
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void largeBoilerReservesHalfItsSteamAtEveryOutlet(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(3, 1, 2));
        var controller = GTMultiblocks.findPart(17204).get();
        level.setBlockAndUpdate(origin,
                controller.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        var boiler = (OriginalLargeBoilerControllerBlockEntity) level.getBlockEntity(origin);
        for (var cell : StructurePlan.minimum(StructurePlan.compile(boiler))) {
            level.setBlockAndUpdate(origin.offset(cell.offset()), cell.specification().block().defaultBlockState());
        }
        var receiver = origin.above().east();
        var turbine = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "steam_turbine_steel"));
        level.setBlockAndUpdate(receiver, turbine.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(boiler.isStructureOk(), "Large boiler did not form"))
                .thenExecute(() -> {
                    var lookup = level.registryAccess();
                    var steam = GTFluids.amount("Steam", 1000);
                    long reserve = boiler.variant().steamCapacity() / 2;
                    var saved = NbtCompat.saveWithoutMetadata(boiler, lookup);
                    var tank = saved.getCompound("gt.steam");
                    tank.put("Fluid", NbtCompat.saveFluid(steam.withAmount(1), lookup));
                    tank.putLong("Amount", reserve + 500);
                    NbtCompat.loadBlockEntity(boiler, saved, lookup);
                    var main = BlockCapabilities.fluidHandler(boiler, Direction.EAST);
                    var wall = BlockCapabilities.fluidHandler(level, origin.above(), Direction.EAST);
                    helper.assertTrue(main != null && wall != null, "Missing boiler steam outlet");
                    helper.assertTrue(main.drain(Integer.MAX_VALUE, FluidAction.SIMULATE).amount() == 500
                                    && wall.drain(steam, FluidAction.SIMULATE).amount() == 500
                                    && main.drain(FluidAmount.of(Fluids.WATER, 1), FluidAction.EXECUTE).isEmpty()
                                    && boiler.steamAmount() == reserve + 500, "Incorrect steam quote or fluid filter");
                    helper.assertTrue(main.drain(125, FluidAction.EXECUTE).amount() == 125
                                    && wall.drain(steam, FluidAction.EXECUTE).amount() == 375
                                    && boiler.steamAmount() == reserve
                                    && main.drain(steam, FluidAction.EXECUTE).isEmpty()
                                    && wall.drain(1, FluidAction.EXECUTE).isEmpty(),
                            "Passive drains spent the reserve");
                    NbtCompat.loadBlockEntity(boiler, saved, lookup);
                    var inlet = BlockCapabilities.fluidHandler(level, receiver, Direction.WEST);
                    helper.assertTrue(inlet != null && inlet.fill(steam.withAmount(500), FluidAction.SIMULATE) == 500,
                            "The turbine must accept the available steam from its rear");
                    boiler.tick();
                    helper.assertTrue(inlet.getFluidAmountLong(0) == 500 && boiler.steamAmount() == reserve,
                            "Active output did not preserve half pressure");
                    tank.putLong("Amount", reserve - 1);
                    NbtCompat.loadBlockEntity(boiler, saved, lookup);
                    helper.assertTrue(main.drain(1, FluidAction.SIMULATE).isEmpty()
                                    && wall.drain(steam, FluidAction.EXECUTE).isEmpty(),
                            "Low pressure allowed extraction");
                    tank.putLong("Amount", reserve + 500);
                    NbtCompat.loadBlockEntity(boiler, saved, lookup);
                    level.setBlockAndUpdate(origin.west().above(), Blocks.DIRT.defaultBlockState());
                    helper.assertTrue(!boiler.isStructureOk() && main.drain(1, FluidAction.EXECUTE).isEmpty()
                                    && wall.drain(steam, FluidAction.EXECUTE).isEmpty(),
                            "Broken boiler still exposed steam");
                    level.removeBlock(origin, false);
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void steamTurbineMetersOnlyAcceptedSteamFromBothInlets(GameTestHelper helper) {
        var turbine = (LargeTurbineControllerBlockEntity) buildShaftHousing(helper, 17211, 1);
        var level = helper.getLevel();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(turbine.isStructureOk(), "Steam turbine did not form"))
                .thenExecute(() -> {
                    var controller = BlockCapabilities.fluidHandler(turbine, Direction.NORTH);
                    var wall = BlockCapabilities.fluidHandler(level, turbine.getBlockPos().above(), Direction.NORTH);
                    helper.assertTrue(controller != null && wall != null, "Missing steam inlet");
                    var steam = FluidAmount.of(GTFluids.still("Steam").get(), 100);
                    int capacity = controller.getTankCapacity(0);
                    long nextTick = level.getGameTime() + 1;
                    helper.assertTrue(controller.fill(steam, FluidAction.SIMULATE) == 100
                                    && wall.fill(steam, FluidAction.SIMULATE) == 100
                                    && controller.getFluidInTank(0).isEmpty()
                                    && turbine.conversionMeter().input(nextTick) == 0,
                            "Simulating steam input changed the tank or meter");
                    helper.assertTrue(controller.fill(steam, FluidAction.EXECUTE) == 100
                                    && turbine.conversionMeter().input(nextTick) == 100,
                            "Controller steam was not metered exactly once");
                    helper.assertTrue(wall.fill(steam.withAmount(capacity), FluidAction.EXECUTE) == capacity - 100
                                    && controller.getFluidAmountLong(0) == capacity
                                    && turbine.conversionMeter().input(nextTick) == capacity,
                            "Wall inlet did not meter exactly the steam that fit");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void blockedRearShaftKeepsEachConvertersAccounting(GameTestHelper helper) {
        var dynamo = (LargeDynamoControllerBlockEntity) buildShaftHousing(helper, 17221, 1);
        var turbine = (LargeGasTurbineControllerBlockEntity) buildShaftHousing(helper, 17231, 4);
        var lookup = helper.getLevel().registryAccess();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(dynamo.isStructureOk() && turbine.isStructureOk(),
                        "Dynamo and gas turbine did not form"))
                .thenExecute(() -> {
                    helper.assertFalse(CoverAdmission.allowCovers(turbine, Direction.NORTH),
                            "The turbine's exposed front must still refuse covers");
                    long packet = dynamo.grade().input();
                    helper.assertTrue(dynamo.doEnergyInjection(EnergyType.RU, Direction.NORTH, -packet, 1, false) == 1
                                    && dynamo.getEnergyStored(EnergyType.RU, null) == 0,
                            "Dynamo simulation spent a packet");
                    helper.assertTrue(dynamo.doEnergyInjection(EnergyType.RU, Direction.NORTH, -packet, 1, true) == 1
                                    && dynamo.getEnergyStored(EnergyType.RU, null) == packet
                                    && NbtCompat.saveWithoutMetadata(dynamo, lookup).getLong("gt.axial.energy") == packet,
                            "Dynamo did not store its front input");
                    var legacy = new CompoundTag();
                    legacy.putLong("gt.ru", turbine.grade().output());
                    legacy.putLong("gt.fuel", turbine.grade().input());
                    NbtCompat.loadBlockEntity(turbine, legacy, lookup);
                })
                .thenWaitUntil(() -> helper.assertTrue(dynamo.getEnergyStored(EnergyType.RU, null) == 0
                                && turbine.isRotorFormed(), "Unconnected shafts did not tick"))
                .thenExecute(() -> {
                    var saved = NbtCompat.saveWithoutMetadata(turbine, lookup);
                    helper.assertTrue(saved.getLong("gt.ru") == turbine.grade().output()
                                    && saved.getLong("gt.fuel") == turbine.grade().input()
                                    && !saved.getBoolean("gt.rotor_active") && !saved.contains("gt.machine"),
                            "Blocked gas turbine discarded RU or consumed its next fuel batch");
                    saved.putLong("gt.ru", Long.MAX_VALUE);
                    saved.putLong("gt.fuel", Long.MAX_VALUE);
                    NbtCompat.loadBlockEntity(turbine, saved, lookup);
                    helper.assertTrue(turbine.getEnergyStored(EnergyType.RU, null) == turbine.grade().outputMaximum()
                                    && turbine.getEnergyStored(EnergyType.HU, null) == Long.MAX_VALUE,
                            "Only the shaft has a hard cap; the fuel store retains whole batches");
                })
                .thenSucceed();
    }

    private static TrackedMultiblock buildShaftHousing(GameTestHelper helper, int id, int x) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(x, 2, 0));
        var controller = GTMultiblocks.findPart(id).get();
        level.setBlockAndUpdate(pos, controller.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH));
        var machine = (TrackedMultiblock) level.getBlockEntity(pos);
        for (var cell : StructurePlan.minimum(StructurePlan.compile(machine))) {
            level.setBlockAndUpdate(pos.offset(cell.offset()), cell.specification().block().defaultBlockState());
        }
        return machine;
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void incorrectControllerClassIsRejected(GameTestHelper helper) {
        var furnace = new net.minecraft.world.level.block.entity.FurnaceBlockEntity(
                BlockPos.ZERO, net.minecraft.world.level.block.Blocks.FURNACE.defaultBlockState());
        try {
            ControllerDeclarations.COKE_OVEN.bind(furnace);
            throw new AssertionError("A furnace was accepted as a coke-oven controller");
        } catch (IllegalStateException expected) {
            helper.assertTrue(expected.getMessage().contains("cokeoven"), "Error must identify the structure");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void savedEntityTypeRejectsAnotherControllersBlock(GameTestHelper helper) {
        try {
            GTBlockEntities.COKE_OVEN.get().create(
                    BlockPos.ZERO, GTMultiblocks.CRYO_DISTILLATION_MAIN.get().defaultBlockState());
            throw new AssertionError("A coke-oven entity type accepted a cryogenic distillation controller");
        } catch (IllegalStateException expected) {
            helper.assertTrue(expected.getMessage().contains("gt6ce:coke_oven"), "Error must identify the saved entity type");
            helper.assertTrue(expected.getMessage().contains("gt6ce:cryo_distillation_main"), "Error must identify the block");
        }
        helper.succeed();
    }
}
