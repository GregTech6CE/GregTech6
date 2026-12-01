package gregtech.gametest;

import gregtech.api.multiblock.StructureRole;
import gregtech.api.addon.platform.AddonStructures;
import gregtech.api.addon.platform.StructureProblem;
import gregtech.api.addon.platform.WorldAccess;
import gregtech.content.block.misc.PileBlock;
import gregtech.content.blockentity.machine.BehaviorMachineBlockEntity;
import gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity;
import gregtech.content.blockentity.misc.BumbleHiveBlockEntity;
import gregtech.content.blockentity.misc.PileBlockEntity;
import gregtech.content.blockentity.misc.SandwichBlockEntity;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.multiblock.LargeMachineParts;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.VisualDocumentData;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTSandwich;
import gregtech.content.registry.GTTanks;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.platform.Mc;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
//? if >=1.21.1 {
/*import net.minecraft.world.entity.ExperienceOrb;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MultiblockBehaviorApiTests {
    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessUsesDropSourceAcrossBlockFaces(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        var neighbor = target.east();
        level.setBlockAndUpdate(target, Blocks.DIRT.defaultBlockState());
        var updates = new AtomicInteger();
        Consumer<BlockEvent.NeighborNotifyEvent> listener = event -> {
            if (event.getLevel() != level || !target.equals(event.getPos()) || !level.isEmptyBlock(target)
                    || updates.getAndIncrement() != 0) return;
            Block.popResourceFromFace(level, target, Direction.EAST, new ItemStack(Items.IRON_INGOT));
            Block.popResourceFromFace(level, target, Direction.EAST, new ItemStack(Items.GOLD_INGOT));
            Block.popResourceFromFace(level, neighbor, Direction.WEST, new ItemStack(Items.COPPER_INGOT));
            level.addFreshEntity(new ItemEntity(level, target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5,
                    new ItemStack(Items.STICK)));
        };
        var result = new AtomicReference<Boolean>();
        behavior.worldAction = world -> {
//? if >=1.21.1 {
/*            NeoForge.EVENT_BUS.addListener(BlockEvent.NeighborNotifyEvent.class, listener);
*///?} else {
            MinecraftForge.EVENT_BUS.addListener(listener);
//?}
            try {
                result.set(world.breakBlock(target));
            } finally {
//? if >=1.21.1 {
/*                NeoForge.EVENT_BUS.unregister(listener);
*///?} else {
                MinecraftForge.EVENT_BUS.unregister(listener);
//?}
            }
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "The machine has not tried to break the dirt"))
                .thenExecute(() -> {
                    helper.assertTrue(result.get() && updates.get() > 0, "The machine runs native neighbor updates during removal");
                    helper.assertTrue(machine.inventory().getStackInSlot(2).is(Items.DIRT)
                                    && machine.inventory().getStackInSlot(3).is(Items.IRON_INGOT),
                            "The machine keeps dirt and the item ejected into the adjacent cell by the target");
                    var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(target).inflate(1));
                    helper.assertTrue(drops.stream().noneMatch(entity -> entity.getItem().is(Items.IRON_INGOT))
                                    && drops.stream().anyMatch(entity -> entity.getItem().is(Items.COPPER_INGOT))
                                    && drops.stream().anyMatch(entity -> entity.getItem().is(Items.STICK)),
                            "A neighbor's drop and an independent spawn inside the target cell stay in the world");
                    helper.assertTrue(drops.stream().anyMatch(entity -> entity.getItem().is(Items.GOLD_INGOT)
                                    && entity.blockPosition().equals(target)),
                            "Owned removal overflow spawns at the broken block");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void behaviorStateKeepsSaveDataAndFiltersClientUpdates(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "structure_api_test"));
        var blockState = block.defaultBlockState();
        level.setBlockAndUpdate(pos, blockState);
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(pos);
        var restored = (BehaviorMachineBlockEntity) machine.getType().create(pos, blockState);
        var client = (BehaviorMachineBlockEntity) machine.getType().create(pos, blockState);

        var state = machine.state();
        state.setInt("shared", 3);
        state.setLong("shared", 1L << 40);
        state.setBoolean("shared", true);
        state.setString("shared", "running");
        state.setInt("server_only", 5);
        state.setItem("shared", new ItemStack(Items.IRON_INGOT, 2));

        var lookup = level.registryAccess();
        var saved = new CompoundTag();
        machine.writeMachine(saved, lookup);
        var savedBehavior = saved.getCompound("gt.behavior");
        helper.assertTrue(savedBehavior.getCompound("i").getInt("server_only") == 5
                        && savedBehavior.getCompound("t").contains("shared"),
                "The saved behavior state changed its NBT layout");
        restored.readMachine(saved, lookup);
        var restoredItem = restored.state().item("shared");
        helper.assertTrue(restored.state().getInt("server_only") == 5
                        && restoredItem.is(Items.IRON_INGOT) && restoredItem.getCount() == 2,
                "The saved state lost a server-only value or stored item");

//? if >=1.21.1 {
        /*var update = restored.getUpdateTag(lookup);
*///?} else {
        var update = restored.getUpdateTag();
//?}
        helper.assertTrue(!update.getCompound("i").contains("server_only") && !update.contains("t"),
                "The client update exposed a server-only value or stored item");
        update.getCompound("i").putInt("server_only", 7);
        update.put("t", savedBehavior.getCompound("t").copy());
//? if >=1.21.1 {
        /*client.handleUpdateTag(update, lookup);
*///?} else {
        client.handleUpdateTag(update);
//?}
        helper.assertTrue(client.getInt("shared") == 3 && client.getLong("shared") == (1L << 40)
                        && client.getBoolean("shared") && client.getString("shared").equals("running"),
                "A declared client value was lost during save, load, or synchronization");
        helper.assertTrue(client.state().getInt("server_only") == 0 && client.state().item("shared").isEmpty(),
                "Reading the update accepted a server-only value or stored item");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessChecksCapacityBeforeTheNativeBreakEvent(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        level.setBlockAndUpdate(target.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(target, PileBlock.Kind.INGOT.block().defaultBlockState());
        var pile = (PileBlockEntity) level.getBlockEntity(target);
        var tin = GTItems.getStack(MaterialPrefix.ingot, GTMaterialRegistry.get("Tin"), 2);
        var copper = GTItems.getStack(MaterialPrefix.ingot, GTMaterialRegistry.get("Copper"), 2);
        helper.assertTrue(pile.add(tin) == 2, "The target pile contains two ingots");
        machine.inventory().setStackInSlot(2, new ItemStack(Items.COAL, 64));
        machine.inventory().setStackInSlot(3, new ItemStack(Items.COAL, 64));

        record Attempts(boolean fullRejectedBeforeEvent, boolean canceledWithoutRemoval, boolean brokeAfterCancel) {}
        var attempts = new AtomicReference<Attempts>();
        var posted = new AtomicInteger();
        var actor = new AtomicReference<Player>();
        Consumer<BlockEvent.BreakEvent> listener = event -> {
            if (event.getLevel() != level || !target.equals(event.getPos())) return;
            actor.set(event.getPlayer());
            if (posted.incrementAndGet() == 1) event.setCanceled(true);
            else {
                // Change the inventory without changing the pile size encoded in its block state.
                pile.clearContents();
                pile.add(copper);
            }
        };
        behavior.worldAction = world -> {
//? if >=1.21.1 {
/*            NeoForge.EVENT_BUS.addListener(BlockEvent.BreakEvent.class, listener);
*///?} else {
            MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, BlockEvent.BreakEvent.class, listener);
//?}
            try {
                boolean fullRejected = !world.breakBlock(target) && posted.get() == 0 && pile.count() == 2;
                machine.inventory().setStackInSlot(2, ItemStack.EMPTY);
                boolean canceled = !world.breakBlock(target) && level.getBlockEntity(target) == pile && pile.count() == 2
                        && machine.inventory().getStackInSlot(2).isEmpty();
                attempts.set(new Attempts(fullRejected, canceled, world.breakBlock(target)));
            } finally {
//? if >=1.21.1 {
/*                NeoForge.EVENT_BUS.unregister(listener);
*///?} else {
                MinecraftForge.EVENT_BUS.unregister(listener);
//?}
            }
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(attempts.get() != null, "World access callback did not run"))
                .thenExecute(() -> helper.assertTrue(attempts.get().equals(new Attempts(true, true, true))
                                && posted.get() == 2 && actor.get() instanceof FakePlayer
                                && level.isEmptyBlock(target) && ItemStack.matches(machine.inventory().getStackInSlot(2), copper)
                                && level.getEntitiesOfClass(ItemEntity.class, new AABB(target)).isEmpty(),
                        "Rejected attempts leave the pile intact and the successful attempt collects its updated contents once"))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void drumCannotBeHarvestedUntilReceiverConfirmsDelivery(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var target = origin.east();
        level.setBlockAndUpdate(target, GTTanks.DRUM_BRONZE.get().defaultBlockState());
        var drum = (gregtech.content.blockentity.machine.TankBlockEntity) level.getBlockEntity(target);
        var source = drum.getFluidTank();
        var water = gregtech.content.registry.GTFluids.stack("Water", 500);
        source.setFluid(water, 1000);
        var receiver = new gregtech.engine.fluid.FluidTankGT(250);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        behavior.worldAction = world -> {
            int delivered = source.transferOut(water, stack -> {
                int accepted = receiver.fill(stack, gregtech.engine.fluid.FluidCompat.EXECUTE);
                helper.assertTrue(source.transferOut(water, nested -> 0) == 0, "Nested receiver rejected the rest");
                helper.assertTrue(!level.destroyBlock(target, true) && !world.breakBlock(target)
                                && !level.setBlockAndUpdate(target, Blocks.STONE.defaultBlockState())
                                && level.getBlockEntity(target) == drum,
                        "Destruction, machine harvest and direct replacement must wait for the receiver");
                return accepted;
            });
            helper.assertTrue(delivered == 250 && source.getAmount() == 750 && receiver.getAmount() == 250,
                    "Only the delivered part leaves the barrel");
            var failure = new IllegalStateException("test receiver failure");
            try {
                source.transferOut(water, unused -> { throw failure; });
            } catch (IllegalStateException expected) {
                if (expected != failure) throw expected;
            }
            helper.assertTrue(world.breakBlock(target), "A receiver exception must release the barrel for harvest");
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(level.isEmptyBlock(target), "Waiting for the settled barrel"))
                .thenExecute(() -> {
                    var item = machine.inventory().getStackInSlot(2);
                    var data = gregtech.engine.stack.BlockEntityData.read(item);
                    helper.assertTrue(item.is(GTTanks.DRUM_BRONZE.get().asItem()) && item.getCount() == 1 && data != null
                                    && data.getCompound("gt.tank").getLong("Amount") == 750
                                    && level.getEntitiesOfClass(ItemEntity.class, new AABB(target)).isEmpty(),
                            "The single harvested barrel must retain exactly the unaccepted fluid");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessReservesOutputSpaceForCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        var tank = GTTanks.DRUM_BRONZE.get();
        var shutter = BuiltInRegistries.ITEM.get(Mc.gregtechId("shutter_cover"));
        level.setBlockAndUpdate(target, tank.defaultBlockState());
        var host = (PanelCoverHost) level.getBlockEntity(target);
        helper.assertTrue(host.attachCover(Direction.UP, new ItemStack(shutter)), "the drum accepts a shutter");
        machine.inventory().setStackInSlot(3, new ItemStack(Items.COAL, 64));

        var result = new AtomicReference<Boolean>();
        behavior.worldAction = world -> {
            boolean rejected = !world.breakBlock(target) && level.getBlockEntity(target) == host
                    && host.getCover(Direction.UP).is(shutter) && machine.inventory().getStackInSlot(2).isEmpty();
            machine.inventory().setStackInSlot(3, ItemStack.EMPTY);
            boolean broken = world.breakBlock(target);
            result.set(rejected && broken);
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "The machine has not tried to break the drum"))
                .thenExecute(() -> helper.assertTrue(result.get() && level.isEmptyBlock(target)
                                && machine.inventory().getStackInSlot(2).is(tank.asItem())
                                && machine.inventory().getStackInSlot(3).is(shutter)
                                && level.getEntitiesOfClass(ItemEntity.class, new AABB(target)).isEmpty(),
                        "The drum and its cover need separate output space and enter the inventory together"))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessReservesCapacityForHiveContents(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        var hiveBlock = BuiltInRegistries.BLOCK.get(Mc.gregtechId("bumble_hive_white"));
        level.setBlockAndUpdate(target, hiveBlock.defaultBlockState());
        var hive = (BumbleHiveBlockEntity) level.getBlockEntity(target);
        hive.inventory().setStackInSlot(0, new ItemStack(Items.HONEYCOMB));
        // Leave room to merge any ordinary hive loot while blocking the separate stack of contents.
        machine.inventory().setStackInSlot(2, new ItemStack(hiveBlock));
        machine.inventory().setStackInSlot(3, new ItemStack(Items.COAL, 64));

        var result = new AtomicReference<Boolean>();
        behavior.worldAction = world -> {
            boolean rejected = !world.breakBlock(target) && level.getBlockEntity(target) == hive
                    && hive.inventory().getStackInSlot(0).is(Items.HONEYCOMB);
            machine.inventory().setStackInSlot(3, ItemStack.EMPTY);
            result.set(rejected && world.breakBlock(target));
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "The machine has not tried to break the hive"))
                .thenExecute(() -> helper.assertTrue(result.get() && level.isEmptyBlock(target)
                                && machine.inventory().getStackInSlot(2).is(hiveBlock.asItem())
                                && machine.inventory().getStackInSlot(3).is(Items.HONEYCOMB)
                                && level.getEntitiesOfClass(ItemEntity.class, new AABB(target)).isEmpty(),
                        "The machine removes the hive only after making room for its contents"))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessRetriesCoveredSandwichWithoutConsumingItsDrop(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        level.setBlockAndUpdate(target, GTSandwich.SANDWICH_BLOCK.get().defaultBlockState());
        var sandwich = (SandwichBlockEntity) level.getBlockEntity(target);
        var expected = sandwich.dropItem();
        var shutter = BuiltInRegistries.ITEM.get(Mc.gregtechId("shutter_cover"));
        var host = (PanelCoverHost) level.getBlockEntity(target);
        helper.assertTrue(host.attachCover(Direction.UP, new ItemStack(shutter)), "The sandwich accepts a shutter");
        machine.inventory().setStackInSlot(3, new ItemStack(Items.COAL, 64));

        var result = new AtomicReference<Boolean>();
        behavior.worldAction = world -> {
            boolean denied = !world.breakBlock(target) && level.getBlockEntity(target) == sandwich;
            machine.inventory().setStackInSlot(3, ItemStack.EMPTY);
            result.set(denied && world.breakBlock(target));
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "Waiting for sandwich harvest"))
                .thenExecute(() -> {
                    var first = machine.inventory().getStackInSlot(2);
                    var second = machine.inventory().getStackInSlot(3);
                    helper.assertTrue(result.get() && level.isEmptyBlock(target)
                                    && (ItemStack.matches(expected, first) && second.is(shutter)
                                            || ItemStack.matches(expected, second) && first.is(shutter))
                                    && level.getEntitiesOfClass(ItemEntity.class, new AABB(target)).isEmpty(),
                            "Retry must deliver the complete sandwich and the shutter once");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "hive_explosion", timeoutTicks = 20)
    public static void playerAttributedExplosionDestroysHiveContents(GameTestHelper helper) {
        var level = helper.getLevel();
        var target = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(Mc.gregtechId("bumble_hive_white"));
        level.setBlockAndUpdate(target, block.defaultBlockState());
        var hive = (BumbleHiveBlockEntity) level.getBlockEntity(target);
        hive.inventory().setStackInSlot(0, new ItemStack(Items.HONEYCOMB, 7));
        var center = target.getCenter();
        level.explode(FakePlayerFactory.getMinecraft(level), center.x, center.y, center.z, 4, false,
                Level.ExplosionInteraction.TNT);
        helper.assertTrue(level.isEmptyBlock(target)
                        && level.getEntitiesOfClass(ItemEntity.class, new AABB(target).inflate(2),
                                entity -> entity.getItem().is(Items.HONEYCOMB)).isEmpty(),
                "An explosion with a player source must destroy the colony");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessCollectsContainerRemovalDrops(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        level.setBlockAndUpdate(target, Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity) level.getBlockEntity(target);
        chest.setItem(0, new ItemStack(Items.IRON_INGOT));

        var result = new AtomicReference<Boolean>();
        behavior.worldAction = world -> result.set(world.breakBlock(target));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "The machine has not tried to break the chest"))
                .thenExecute(() -> helper.assertTrue(result.get()
                                && machine.inventory().getStackInSlot(2).is(Items.CHEST)
                                && machine.inventory().getStackInSlot(2).getCount() == 1
                                && machine.inventory().getStackInSlot(3).is(Items.IRON_INGOT)
                                && machine.inventory().getStackInSlot(3).getCount() == 1
                                && level.getEntitiesOfClass(ItemEntity.class, new AABB(target).inflate(1)).isEmpty(),
                        "The actual chest removal callback delivers contents alongside its block loot"))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessKeepsIndependentChestRemovalAtSamePosition(GameTestHelper helper) {
        checkIndependentChestRemoval(helper, true);
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessKeepsIndependentChestInventoryAfterDirectRemoval(GameTestHelper helper) {
        checkIndependentChestRemoval(helper, false);
    }

    private static void checkIndependentChestRemoval(GameTestHelper helper, boolean destroy) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        level.setBlockAndUpdate(target, Blocks.CHEST.defaultBlockState());
        var first = (ChestBlockEntity) level.getBlockEntity(target);
        if (destroy) first.setItem(0, new ItemStack(Items.IRON_INGOT));

        var replaced = new AtomicBoolean();
        var secondRemoved = new AtomicBoolean();
        Consumer<BlockEvent.NeighborNotifyEvent> listener = event -> {
            if (event.getLevel() != level || !target.equals(event.getPos()) || !level.isEmptyBlock(target)
                    || !replaced.compareAndSet(false, true)) return;
            level.setBlockAndUpdate(target, Blocks.CHEST.defaultBlockState());
            var second = (ChestBlockEntity) level.getBlockEntity(target);
            second.setItem(0, new ItemStack(Items.GOLD_INGOT));
            secondRemoved.set(destroy ? level.destroyBlock(target, true) : level.removeBlock(target, false));
        };
        var firstRemoved = new AtomicReference<Boolean>();
        behavior.worldAction = world -> {
//? if >=1.21.1 {
/*            NeoForge.EVENT_BUS.addListener(BlockEvent.NeighborNotifyEvent.class, listener);
*///?} else {
            MinecraftForge.EVENT_BUS.addListener(listener);
//?}
            try {
                firstRemoved.set(world.breakBlock(target));
            } finally {
//? if >=1.21.1 {
/*                NeoForge.EVENT_BUS.unregister(listener);
*///?} else {
                MinecraftForge.EVENT_BUS.unregister(listener);
//?}
            }
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(firstRemoved.get() != null, "The machine has not tried to break the chest"))
                .thenExecute(() -> {
                    helper.assertTrue(firstRemoved.get() && secondRemoved.get() && level.isEmptyBlock(target),
                            "Both distinct chests are removed");
                    var inventory = machine.inventory();
                    var machineChest = inventory.getStackInSlot(2);
                    var machineContents = inventory.getStackInSlot(3);
                    helper.assertTrue(machineChest.is(Items.CHEST) && machineChest.getCount() == 1
                                    && (destroy ? machineContents.is(Items.IRON_INGOT) && machineContents.getCount() == 1
                                            : machineContents.isEmpty()),
                            "The machine receives only the first chest and its contents. Slot 3: " + machineContents);
                    var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(target).inflate(1));
                    int groundChests = drops.stream().filter(entity -> entity.getItem().is(Items.CHEST))
                            .mapToInt(entity -> entity.getItem().getCount()).sum();
                    int groundGold = drops.stream().filter(entity -> entity.getItem().is(Items.GOLD_INGOT))
                            .mapToInt(entity -> entity.getItem().getCount()).sum();
                    helper.assertTrue(groundChests == (destroy ? 1 : 0) && groundGold == 1
                                    && drops.stream().noneMatch(entity -> entity.getItem().is(Items.IRON_INGOT)),
                            "Expected the second chest and its gold ingot on the ground, got " + groundChests
                                    + " chests and " + groundGold + " gold ingots");
                }).thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessSettlesGTChestContents(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var machineBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, machineBlock.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var chestBlock = gregtech.content.registry.GTMetalChests.WOOD.get(0).get();
        var target = origin.east();
        var inventory = machine.inventory();
        var sequence = helper.startSequence();
        for (boolean enabled : new boolean[] {false, true}) {
            var result = new AtomicReference<Boolean>();
            sequence.thenExecute(() -> {
                inventory.setStackInSlot(2, ItemStack.EMPTY);
                inventory.setStackInSlot(3, new ItemStack(Items.IRON_INGOT, 63));
                level.setBlockAndUpdate(target, chestBlock.defaultBlockState());
                var chest = (gregtech.content.blockentity.inventory.MetalChestBlockEntity) level.getBlockEntity(target);
                chest.inventory().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
                behavior.worldAction = world -> result.set(breakWithTileDrops(world, level, target, enabled));
            }).thenWaitUntil(() -> helper.assertTrue(result.get() != null, "The machine has not tried the GT chest"))
                    .thenExecute(() -> {
                        helper.assertTrue(result.get() && level.isEmptyBlock(target), "The GT chest is removed");
                        helper.assertTrue(enabled ? inventory.getStackInSlot(2).is(chestBlock.asItem())
                                        : inventory.getStackInSlot(2).isEmpty(),
                                "The GT chest shell follows doTileDrops");
                        var ground = level.getEntitiesOfClass(ItemEntity.class, new AABB(target).inflate(.5),
                                entity -> entity.getItem().is(Items.IRON_INGOT));
                        helper.assertTrue(inventory.getStackInSlot(3).is(Items.IRON_INGOT)
                                        && inventory.getStackInSlot(3).getCount() == (enabled ? 64 : 63)
                                        && ground.stream().mapToInt(entity -> entity.getItem().getCount()).sum()
                                                == (enabled ? 4 : 5),
                                "With tile drops on, one iron fits. With tile drops off, all five land by the chest");
                        ground.forEach(ItemEntity::discard);
                    });
        }
        sequence.thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessCollectsEjectedContents(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        var inventory = machine.inventory();
        var sequence = helper.startSequence();
        for (var host : java.util.List.of(Blocks.LECTERN, Blocks.JUKEBOX)) {
            var contents = host == Blocks.LECTERN ? Items.WRITABLE_BOOK : Items.MUSIC_DISC_13;
            for (boolean enabled : new boolean[] {true, false}) {
                var result = new AtomicReference<Boolean>();
                sequence.thenExecute(() -> {
                    inventory.setStackInSlot(2, ItemStack.EMPTY);
                    inventory.setStackInSlot(3, ItemStack.EMPTY);
                    level.setBlockAndUpdate(target, host.defaultBlockState());
                    if (host == Blocks.LECTERN) {
                        net.minecraft.world.level.block.LecternBlock.tryPlaceBook(null, level, target,
                                level.getBlockState(target), new ItemStack(contents));
                    } else {
                        var jukebox = (net.minecraft.world.level.block.entity.JukeboxBlockEntity) level.getBlockEntity(target);
                        jukebox.setItem(0, new ItemStack(contents));
                    }
                    behavior.worldAction = world -> result.set(breakWithTileDrops(world, level, target, enabled));
                }).thenWaitUntil(() -> helper.assertTrue(result.get() != null, "The machine has not run"))
                        .thenExecute(() -> {
                            helper.assertTrue(result.get() && level.isEmptyBlock(target), "The machine removes " + host);
                            helper.assertTrue(enabled ? inventory.getStackInSlot(2).is(host.asItem())
                                            && inventory.getStackInSlot(3).is(contents)
                                            : inventory.getStackInSlot(2).isEmpty() && inventory.getStackInSlot(3).isEmpty(),
                                    "The output receives the block and ejected item only when tile drops are enabled");
                            var ground = level.getEntitiesOfClass(ItemEntity.class, new AABB(target).inflate(1),
                                    entity -> entity.getItem().is(contents));
                            helper.assertTrue(ground.stream().mapToInt(entity -> entity.getItem().getCount()).sum()
                                            == (enabled ? 0 : 1),
                                    "Disabling tile drops leaves the native ejected item by the " + host);
                            ground.forEach(ItemEntity::discard);
                        });
            }
        }
        sequence.thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessSettlesChiseledBookshelfContents(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var inventory = machine.inventory();
        var first = signedBook(helper, "Volume I");
        var second = signedBook(helper, "Volume II");
        var sequence = helper.startSequence();
        record ShelfBreak(boolean removed, java.util.List<ItemStack> ground) {}
        for (boolean enabled : new boolean[] {true, false}) {
            var target = enabled ? origin.east() : origin.west();
            var result = new AtomicReference<ShelfBreak>();
            var loose = new ItemEntity(level, target.getX() + .5, target.getY() + .5, target.getZ() + .5,
                    new ItemStack(Items.BOOK), 0, 0, 0);
            sequence.thenExecute(() -> {
                inventory.setStackInSlot(2, ItemStack.EMPTY);
                inventory.setStackInSlot(3, new ItemStack(Items.COAL, 64));
                level.setBlockAndUpdate(target, Blocks.CHISELED_BOOKSHELF.defaultBlockState());
                var shelf = (ChiseledBookShelfBlockEntity) level.getBlockEntity(target);
                shelf.setItem(0, first.copy());
                shelf.setItem(5, second.copy());
                behavior.worldAction = world -> {
                    level.addFreshEntity(loose);
                    boolean removed = breakWithTileDrops(world, level, target, enabled);
                    var ground = level.getEntitiesOfClass(ItemEntity.class, new AABB(target),
                            entity -> entity.getItem().is(Items.WRITTEN_BOOK)).stream()
                            .map(entity -> entity.getItem().copy()).toList();
                    result.set(new ShelfBreak(removed, ground));
                };
            }).thenWaitUntil(() -> helper.assertTrue(result.get() != null, "The machine has not tried the bookshelf"))
                    .thenExecute(() -> {
                        helper.assertTrue(result.get().removed() && level.isEmptyBlock(target), "The machine breaks the bookshelf");
                        var stored = inventory.getStackInSlot(2);
                        helper.assertTrue(enabled ? ItemStack.matches(stored, first) || ItemStack.matches(stored, second)
                                        : stored.isEmpty(), "One signed book enters the available slot only with tile drops on");
                        helper.assertTrue(inventory.getStackInSlot(3).is(Items.COAL)
                                        && inventory.getStackInSlot(3).getCount() == 64,
                                "The full output slot keeps its coal");
                        var ground = result.get().ground();
                        helper.assertTrue(ground.size() == (enabled ? 1 : 2),
                                "Books outside the output drop at the broken shelf");
                        for (var original : java.util.List.of(first, second)) {
                            long onGround = ground.stream().filter(book -> ItemStack.matches(book, original)).count();
                            helper.assertTrue(onGround == (ItemStack.matches(stored, original) ? 0 : 1),
                                    "Each signed book keeps its author, title and pages exactly once");
                        }
                        helper.assertTrue(level.getEntity(loose.getUUID()) == loose
                                        && ItemStack.matches(loose.getItem(), new ItemStack(Items.BOOK)),
                                "A book already on the ground by the shelf remains there");
                    });
        }
        sequence.thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessReleasesCapturedBooksWhenTileDropsTurnOff(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        level.setBlockAndUpdate(target, Blocks.CHISELED_BOOKSHELF.defaultBlockState());
        var shelf = (ChiseledBookShelfBlockEntity) level.getBlockEntity(target);
        var first = signedBook(helper, "First ledger");
        var second = signedBook(helper, "Second ledger");
        shelf.setItem(0, first.copy());
        shelf.setItem(5, second.copy());
        var heldUntilUpdate = new AtomicReference<Boolean>();
        Consumer<BlockEvent.NeighborNotifyEvent> disableAfterEjection = event -> {
            if (event.getLevel() != level || !event.getPos().equals(target) || !level.isEmptyBlock(target)
                    || !shelf.isEmpty() || heldUntilUpdate.get() != null) return;
            heldUntilUpdate.set(level.getEntitiesOfClass(ItemEntity.class, new AABB(target),
                    entity -> entity.getItem().is(Items.WRITTEN_BOOK)).isEmpty());
            level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS).set(false, level.getServer());
        };
        var result = new AtomicReference<Boolean>();
        behavior.worldAction = world -> {
//? if >=1.21.1 {
/*            NeoForge.EVENT_BUS.addListener(BlockEvent.NeighborNotifyEvent.class, disableAfterEjection);
*///?} else {
            MinecraftForge.EVENT_BUS.addListener(disableAfterEjection);
//?}
            try {
                result.set(breakWithTileDrops(world, level, target, true));
            } finally {
//? if >=1.21.1 {
/*                NeoForge.EVENT_BUS.unregister(disableAfterEjection);
*///?} else {
                MinecraftForge.EVENT_BUS.unregister(disableAfterEjection);
//?}
            }
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "Waiting for the machine to break the shelf"))
                .thenExecute(() -> {
                    helper.assertTrue(result.get() && Boolean.TRUE.equals(heldUntilUpdate.get()),
                            "The listener switched tile drops off after the machine captured both books");
                    helper.assertTrue(machine.inventory().getStackInSlot(2).isEmpty()
                                    && machine.inventory().getStackInSlot(3).isEmpty(),
                            "The machine keeps its outputs empty after tile drops turn off");
                    var ground = level.getEntitiesOfClass(ItemEntity.class, new AABB(target).inflate(.5),
                            entity -> entity.getItem().is(Items.WRITTEN_BOOK));
                    helper.assertTrue(ground.size() == 2
                                    && ground.stream().anyMatch(entity -> ItemStack.matches(first, entity.getItem()))
                                    && ground.stream().anyMatch(entity -> ItemStack.matches(second, entity.getItem())),
                            "Both captured books return to the world by the broken shelf");
                }).thenSucceed();
    }

    private static ItemStack signedBook(GameTestHelper helper, String title) {
        var book = new ItemStack(Items.WRITTEN_BOOK);
        var data = new CompoundTag();
        data.putString("title", title);
        data.putString("author", "Archivist");
        var pages = new ListTag();
        pages.add(StringTag.valueOf("\"" + title + "\""));
        data.put("pages", pages);
        helper.assertTrue(VisualDocumentData.applyBook(helper.getLevel(), book, data), "Failed to write " + title);
        return book;
    }

    private static boolean breakWithTileDrops(WorldAccess world, ServerLevel level, BlockPos target, boolean enabled) {
        var rule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean previous = rule.get();
        try {
            rule.set(enabled, level.getServer());
            return world.breakBlock(target);
        } finally {
            rule.set(previous, level.getServer());
        }
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessCountsMeltdownAgainstTheBreakBudget(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        var next = origin.west();
        var crucibleBlock = BuiltInRegistries.BLOCK.stream()
                .filter(candidate -> candidate instanceof gregtech.content.block.machine.SmeltingCrucibleBlock)
                .findFirst().orElseThrow();
        level.setBlockAndUpdate(target, crucibleBlock.defaultBlockState());
        level.setBlockAndUpdate(next, Blocks.DIRT.defaultBlockState());
        var crucible = (SmeltingCrucibleBlockEntity) level.getBlockEntity(target);

        record Attempts(boolean denied, boolean melted, boolean nextBroken) {}
        var result = new AtomicReference<Attempts>();
        // An addon can permit this demolition after GT's normal empty-hand dismantling veto.
        Consumer<BlockEvent.BreakEvent> allowCrucible = event -> {
            if (event.getLevel() == level && event.getPos().equals(target) && event.getPlayer() instanceof FakePlayer)
                event.setCanceled(false);
        };
        behavior.worldAction = world -> {
            var data = new CompoundTag();
            data.putLong("gt.temperature", gregtech.engine.machine.crucible.CrucibleHazards.BREAK_MELTDOWN_TEMPERATURE_K);
//? if >=1.21.1 {
/*            crucible.loadWithComponents(data, level.registryAccess());
*///?} else {
            crucible.load(data);
//?}
            boolean denied = !world.breakBlock(target) && level.getBlockEntity(target) == crucible;
//? if >=1.21.1 {
/*            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, BlockEvent.BreakEvent.class, allowCrucible);
*///?} else {
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, BlockEvent.BreakEvent.class, allowCrucible);
//?}
            try {
                boolean melted = !world.breakBlock(target) && level.getBlockState(target).is(Blocks.LAVA);
                result.set(new Attempts(denied, melted, world.breakBlock(next)));
            } finally {
//? if >=1.21.1 {
/*                NeoForge.EVENT_BUS.unregister(allowCrucible);
*///?} else {
                MinecraftForge.EVENT_BUS.unregister(allowCrucible);
//?}
            }
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "The machine has not tried to break the crucible"))
                .thenExecute(() -> helper.assertTrue(result.get().equals(new Attempts(true, true, false))
                                && level.getBlockState(next).is(Blocks.DIRT) && machine.inventory().getStackInSlot(2).isEmpty(),
                        "Only the permitted attempt triggers meltdown, consuming the break budget without yielding crucible loot: "
                                + result.get()))
                .thenSucceed();
    }

//? if >=1.21.1 {
/*    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessDropsLootWhenCollectorIsRemoved(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState().setValue(
                gregtech.content.block.machine.BehaviorMachineBlock.RUNNING, true));
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        level.setBlockAndUpdate(target, Blocks.DIRT.defaultBlockState());
        var result = new AtomicReference<Boolean>();
        Consumer<BlockDropsEvent> listener = event -> {
            if (event.getLevel() == level && target.equals(event.getPos()) && event.getBreaker() instanceof FakePlayer)
                level.removeBlock(origin, false);
        };
        behavior.worldAction = world -> {
            NeoForge.EVENT_BUS.addListener(BlockDropsEvent.class, listener);
            try {
                result.set(world.breakBlock(target));
            } finally {
                NeoForge.EVENT_BUS.unregister(listener);
            }
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "The machine has not tried to break the dirt"))
                .thenExecute(() -> helper.assertTrue(result.get() && machine.isRemoved()
                                && level.isEmptyBlock(origin) && level.isEmptyBlock(target)
                                && machine.inventory().getStackInSlot(2).isEmpty()
                                && level.getEntitiesOfClass(ItemEntity.class, new AABB(target).inflate(0.5),
                                        item -> item.getItem().is(Items.DIRT)).stream()
                                        .mapToInt(item -> item.getItem().getCount()).sum() == 1,
                        "The final drop spawns at the target when the event removes its collector"))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessKeepsNestedNeoForgeDropPublicationsIndependent(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        var dirt = Blocks.DIRT.defaultBlockState();
        var clay = Blocks.CLAY.defaultBlockState();
        level.setBlockAndUpdate(target, dirt);

        var dirtEvents = new AtomicInteger();
        var clayEvents = new AtomicInteger();
        Consumer<BlockDropsEvent> listener = event -> {
            if (event.getLevel() != level || !event.getPos().equals(target) || !(event.getBreaker() instanceof FakePlayer))
                return;
            if (event.getState().is(Blocks.DIRT)) {
                dirtEvents.incrementAndGet();
                Block.dropResources(clay, level, target, null, event.getBreaker(), ItemStack.EMPTY);
                event.setCanceled(true);
            } else if (event.getState().is(Blocks.CLAY)) {
                clayEvents.incrementAndGet();
            }
        };
        var result = new AtomicReference<Boolean>();
        behavior.worldAction = world -> {
            NeoForge.EVENT_BUS.addListener(BlockDropsEvent.class, listener);
            try {
                result.set(world.breakBlock(target));
            } finally {
                NeoForge.EVENT_BUS.unregister(listener);
            }
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "The machine has not tried to break the dirt"))
                .thenExecute(() -> {
                    helper.assertTrue(result.get() && level.isEmptyBlock(target)
                                    && dirtEvents.get() == 1 && clayEvents.get() == 1,
                            "The listener publishes an independent event inside the machine's native drop event");
                    helper.assertTrue(machine.inventory().getStackInSlot(2).isEmpty()
                                    && machine.inventory().getStackInSlot(3).isEmpty(),
                            "Cancellation leaves the machine's output empty");
                    var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(target).inflate(1));
                    helper.assertTrue(drops.stream().noneMatch(entity -> entity.getItem().is(Items.DIRT))
                                    && drops.stream().filter(entity -> entity.getItem().is(Items.CLAY_BALL))
                                            .mapToInt(entity -> entity.getItem().getCount()).sum() == 4,
                            "The inner event publishes only its own loot");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessUsesTheFinalNeoForgeDrops(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        var area = new AABB(target).inflate(1);
        level.setBlockAndUpdate(target, Blocks.DIRT.defaultBlockState());
        machine.inventory().setStackInSlot(2, new ItemStack(Items.COAL, 64));
        machine.inventory().setStackInSlot(3, new ItemStack(Items.COAL, 64));

        var replacement = new AtomicReference<Boolean>();
        var cancellation = new AtomicReference<Boolean>();
        var calls = new AtomicInteger();
        var finishedRemovals = new AtomicInteger();
        var overflow = new AtomicReference<ItemEntity>();
        Consumer<BlockDropsEvent> listener = event -> {
            if (event.getLevel() != level || !target.equals(event.getPos()) || !(event.getBreaker() instanceof FakePlayer))
                return;
            calls.incrementAndGet();
            if (level.isEmptyBlock(target)) finishedRemovals.incrementAndGet();
            if (event.getDrops().size() != 1) return;
            var drop = event.getDrops().getFirst();
            if (drop.getItem().is(Items.DIRT)) {
                drop.setItem(new ItemStack(Items.CLAY_BALL));
                var extra = new ItemEntity(level, drop.getX(), drop.getY(), drop.getZ(), new ItemStack(Items.STICK));
                extra.setNoGravity(true);
                overflow.set(extra);
                event.getDrops().add(extra);
                event.setDroppedExperience(7);
            } else if (drop.getItem().is(Items.PEONY)) {
                event.setDroppedExperience(11);
                event.setCanceled(true);
            }
        };
        behavior.worldAction = world -> {
            NeoForge.EVENT_BUS.addListener(BlockDropsEvent.class, listener);
            try {
                boolean rejected = !world.breakBlock(target) && level.getBlockState(target).is(Blocks.DIRT)
                        && calls.get() == 0;
                machine.inventory().setStackInSlot(2, ItemStack.EMPTY);
                boolean broken = world.breakBlock(target);
                replacement.set(rejected && broken && !world.breakBlock(target));
            } finally {
                NeoForge.EVENT_BUS.unregister(listener);
            }
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(replacement.get() != null, "The machine has not tried to break the dirt"))
                .thenExecute(() -> {
                    helper.assertTrue(replacement.get() && level.isEmptyBlock(target)
                                    && calls.get() == 1 && finishedRemovals.get() == 1
                                    && machine.inventory().getStackInSlot(2).is(Items.CLAY_BALL)
                                    && level.getEntitiesOfClass(ItemEntity.class, area).contains(overflow.get())
                                    && overflow.get().isNoGravity()
                                    && level.getEntitiesOfClass(ExperienceOrb.class, area).stream()
                                            .mapToInt(ExperienceOrb::getValue).sum() == 7,
                            "Successful removal publishes one event and keeps added experience and overflow entity data");
                    overflow.get().discard();
                    level.getEntitiesOfClass(ExperienceOrb.class, area).forEach(ExperienceOrb::discard);
                    machine.inventory().setStackInSlot(3, ItemStack.EMPTY);
                    level.setBlockAndUpdate(target.below(), Blocks.DIRT.defaultBlockState());
                    DoublePlantBlock.placeAt(level, Blocks.PEONY.defaultBlockState(), target, Block.UPDATE_ALL);
                    behavior.worldAction = world -> {
                        NeoForge.EVENT_BUS.addListener(BlockDropsEvent.class, listener);
                        try {
                            cancellation.set(world.breakBlock(target));
                        } finally {
                            NeoForge.EVENT_BUS.unregister(listener);
                        }
                    };
                })
                .thenWaitUntil(() -> helper.assertTrue(cancellation.get() != null, "The machine has not tried to break the peony"))
                .thenExecute(() -> helper.assertTrue(cancellation.get() && level.isEmptyBlock(target)
                                && level.isEmptyBlock(target.above()) && calls.get() == 2 && finishedRemovals.get() == 2
                                && machine.inventory().getStackInSlot(3).isEmpty()
                                && level.getEntitiesOfClass(ItemEntity.class, area).isEmpty()
                                && level.getEntitiesOfClass(ExperienceOrb.class, area).isEmpty(),
                        "A cancelled drop event leaves the removal intact and discards both loot and experience"))
                .thenSucceed();
    }
*///?}

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessCollectsDoublePlantLootOnce(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        var area = new AABB(target).expandTowards(0, 1, 0).inflate(0.5);
        var peony = Blocks.PEONY.defaultBlockState();
        level.setBlockAndUpdate(target.below(), Blocks.DIRT.defaultBlockState());
        DoublePlantBlock.placeAt(level, peony, target, Block.UPDATE_ALL);

        var first = new AtomicReference<Boolean>();
        var dropsDisabled = new AtomicReference<Boolean>();
        behavior.worldAction = world -> first.set(world.breakBlock(target));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(first.get() != null, "The machine has not tried to break the plant"))
                .thenExecute(() -> {
                    helper.assertTrue(first.get() && level.isEmptyBlock(target) && level.isEmptyBlock(target.above())
                                    && machine.inventory().getStackInSlot(2).is(Items.PEONY)
                                    && machine.inventory().getStackInSlot(2).getCount() == 1
                                    && level.getEntitiesOfClass(ItemEntity.class, area, item -> item.getItem().is(Items.PEONY)).isEmpty(),
                            "Native removal clears both halves and transfers exactly one peony to the machine");
                    DoublePlantBlock.placeAt(level, peony, target, Block.UPDATE_ALL);
                    behavior.worldAction = world -> {
                        var rule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
                        boolean previous = rule.get();
                        try {
                            rule.set(false, level.getServer());
                            dropsDisabled.set(world.breakBlock(target));
                        } finally {
                            rule.set(previous, level.getServer());
                        }
                    };
                })
                .thenWaitUntil(() -> helper.assertTrue(dropsDisabled.get() != null, "The machine has not retried the plant"))
                .thenExecute(() -> helper.assertTrue(dropsDisabled.get() && level.isEmptyBlock(target)
                                && level.isEmptyBlock(target.above()) && machine.inventory().getStackInSlot(2).getCount() == 1
                                && level.getEntitiesOfClass(ItemEntity.class, area, item -> item.getItem().is(Items.PEONY)).isEmpty(),
                        "Disabling drops removes the plant without adding items to the machine or world"))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void worldAccessLimitsActionsAndKeepsTheirOutputs(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var first = origin.east();
        var second = origin.west();
        var outside = origin.east(2);
        var dirt = Blocks.DIRT.defaultBlockState();
        level.setBlockAndUpdate(first, dirt);
        level.setBlockAndUpdate(second, dirt);
        level.setBlockAndUpdate(outside, dirt);
        for (int index = 0; index < 17; index++) {
            var item = new ItemEntity(level, origin.getX() + 0.5, origin.getY() + 1.5, origin.getZ() + 0.5,
                    new ItemStack(Items.CLAY_BALL), 0, 0, 0);
            item.setNoGravity(true);
            item.setNeverPickUp();
            level.addFreshEntity(item);
        }
        record Attempts(boolean brokeOutside, boolean brokeFirst, boolean brokeSecond,
                int collectedOutside, int collected, int retried) {}
        var attempts = new AtomicReference<Attempts>();
        var nextTick = new AtomicReference<Boolean>();
        var noDropBreak = new AtomicReference<Boolean>();
        behavior.worldAction = world -> attempts.set(new Attempts(world.breakBlock(outside), world.breakBlock(first),
                world.breakBlock(second), world.collectItems(2, false), world.collectItems(1, false),
                world.collectItems(1, false)));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(attempts.get() != null, "World access callback did not run"))
                .thenExecute(() -> {
                    helper.assertTrue(attempts.get().equals(new Attempts(false, true, false, 0, 16, 0)),
                            "Unexpected range or per-tick limits: " + attempts.get());
                    helper.assertTrue(level.isEmptyBlock(first) && level.getBlockState(second).is(Blocks.DIRT),
                            "The first callback did not break exactly one block");
                    behavior.worldAction = world -> nextTick.set(
                            world.breakBlock(second) && world.collectItems(1, false) == 1);
                })
                .thenWaitUntil(() -> helper.assertTrue(nextTick.get() != null, "Second world access callback did not run"))
                .thenExecute(() -> {
                    helper.assertTrue(nextTick.get() && level.isEmptyBlock(second)
                                    && level.getBlockState(outside).is(Blocks.DIRT),
                            "World access budgets did not reset or an out-of-range block changed");
                    var items = machine.inventory();
                    var drops = items.getStackInSlot(2);
                    var pickedUp = items.getStackInSlot(3);
                    helper.assertTrue(items.getStackInSlot(0).isEmpty() && items.getStackInSlot(1).isEmpty()
                                    && drops.is(Items.DIRT) && drops.getCount() == 2
                                    && pickedUp.is(Items.CLAY_BALL) && pickedUp.getCount() == 17,
                            "World access did not put every drop and collected item in the output slots");
                    level.setBlockAndUpdate(first, dirt);
                    behavior.worldAction = world -> {
                        var rule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
                        boolean previous = rule.get();
                        try {
                            rule.set(false, level.getServer());
                            noDropBreak.set(world.breakBlock(first));
                        } finally {
                            rule.set(previous, level.getServer());
                        }
                    };
                })
                .thenWaitUntil(() -> helper.assertTrue(noDropBreak.get() != null, "Third world access callback did not run"))
                .thenExecute(() -> helper.assertTrue(noDropBreak.get() && level.isEmptyBlock(first)
                                && machine.inventory().getStackInSlot(2).getCount() == 2,
                        "Machine breaking must remove the block and respect doTileDrops"))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 180)
    public static void partsOpenTheControllerMenuAndInvalidateWithTheStructure(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "structure_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        for (int y = 0; y < 2; y++) {
            level.setBlockAndUpdate(origin.offset(1, y, 0), LargeMachineParts.block(18009).defaultBlockState());
            level.setBlockAndUpdate(origin.offset(2, y, 0), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(origin.offset(3, y, 0), Blocks.OAK_LOG.defaultBlockState());
        }
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk(), "Menu fixture did not form"))
                .thenExecute(() -> {
                    var player = menuPlayer(helper);
                    try {
                        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
                        for (var part : java.util.List.of(origin.east(), origin.east(2), origin.east(3).above())) {
                            player.setPos(part.getX() + 0.5, part.getY() + 1, part.getZ() + 0.5);
                            var hit = new net.minecraft.world.phys.BlockHitResult(part.getCenter(), Direction.UP, part, false);
                            var result = player.gameMode.useItemOn(player, level, net.minecraft.world.item.ItemStack.EMPTY, hand, hit);
                            helper.assertTrue(result.consumesAction(), "Part click was not handled: " + part);
                            helper.assertTrue(player.containerMenu instanceof gregtech.engine.inventory.menu.BehaviorMachineMenu menu
                                    && menu.machine() == machine && menu.stillValid(player), "Part opened the wrong menu or closed it immediately");
                            player.closeContainer();
                        }
                        var part = origin.east();
                        player.setPos(part.getX() + 0.5, part.getY() + 1, part.getZ() + 0.5);
                        player.setShiftKeyDown(true);
                        helper.assertTrue(gregtech.engine.multiblock.MultiblockMenus.use(player, hand, part)
                                == net.minecraft.world.InteractionResult.PASS, "Sneaking was intercepted");
                        player.setShiftKeyDown(false);
                        player.setItemInHand(hand, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
                        helper.assertTrue(gregtech.engine.multiblock.MultiblockMenus.use(player, hand, part)
                                == net.minecraft.world.InteractionResult.PASS, "Fluid container interaction was intercepted");
                        player.setItemInHand(hand, net.minecraft.world.item.ItemStack.EMPTY);
                        helper.assertTrue(gregtech.engine.multiblock.MultiblockMenus.use(player, hand, part).consumesAction(), "Part menu did not reopen");
                        var menu = player.containerMenu;
                        player.setPos(part.getX() + 8.5, part.getY() + 0.5, part.getZ() + 0.5);
                        helper.assertTrue(menu.stillValid(player), "Part menu closed inside the eight-block range");
                        player.setPos(part.getX() + 8.51, part.getY() + 0.5, part.getZ() + 0.5);
                        helper.assertTrue(!menu.stillValid(player), "Part menu stayed open beyond eight blocks");
                        var direct = new gregtech.engine.inventory.MultiblockMenuAccess(machine);
                        player.setPos(origin.getX() + 8.5, origin.getY() + 0.5, origin.getZ() + 0.5);
                        helper.assertTrue(direct.stillValid(player), "Controller menu range changed");
                        player.setPos(origin.getX() + 8.51, origin.getY() + 0.5, origin.getZ() + 0.5);
                        helper.assertTrue(!direct.stillValid(player), "Controller menu ignored the eight-block boundary");
                        player.setPos(part.getX() + 0.5, part.getY() + 1, part.getZ() + 0.5);
                        level.setBlockAndUpdate(origin.east(3).above(), Blocks.AIR.defaultBlockState());
                        helper.assertTrue(!menu.stillValid(player), "Part menu survived a broken structure");
                        player.closeContainer();
                        helper.assertTrue(gregtech.engine.multiblock.MultiblockMenus.use(player, hand, part)
                                == net.minecraft.world.InteractionResult.PASS, "Incomplete structure opened a menu through its retained binding");
                    } finally {
                        player.closeContainer();
                        player.discard();
                    }
                })
                .thenSucceed();
    }

    /** A real server menu/session without pretending to complete optional mods' client handshakes. */
    public static net.minecraft.server.level.ServerPlayer menuPlayer(GameTestHelper helper) {
        var level = helper.getLevel();
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "menu-test");
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
//? if >=1.21.1 {
        /*var player = new net.minecraft.server.level.ServerPlayer(level.getServer(), level, profile,
                net.minecraft.server.level.ClientInformation.createDefault());
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false)) {
*///?} else {
        var player = new net.minecraft.server.level.ServerPlayer(level.getServer(), level, profile);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, player) {
//?}
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet, net.minecraft.network.PacketSendListener listener) {}
        };
        player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        return player;
    }

    @GameTest(template = "test_empty", timeoutTicks = 180)
    public static void addonRulesCellsAndLifecycleUseTheHostMatcher(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "structure_api_test"));
        helper.assertTrue(block != Blocks.AIR, "Test addon did not register through the public API");
        level.setBlockAndUpdate(origin, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.Behavior) machine.behavior();
        var steel = LargeMachineParts.block(18009).defaultBlockState();
        var titanium = LargeMachineParts.block(18006).defaultBlockState();
        for (int y = 0; y < 2; y++) {
            level.setBlockAndUpdate(origin.offset(1, y, 0), steel);
            level.setBlockAndUpdate(origin.offset(2, y, 0), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(origin.offset(3, y, 0), Blocks.OAK_LOG.defaultBlockState());
        }
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk() && behavior.cells.size() == 6, "API structure did not form"))
                .thenExecute(() -> {
                    helper.assertTrue(behavior.formations == 1 && behavior.losses == 0 && behavior.ordered, "Formation callback order/count");
                    assertDesign(helper, origin.east(), 3);
                    assertDesign(helper, origin.east().above(), 3);
                    helper.assertTrue(behavior.cells.stream().filter(c -> c.role() == StructureRole.ENERGY_INPUT).count() == 2, "Lost ordinary part roles");
                    helper.assertTrue(behavior.cells.stream().filter(c -> c.state().is(Blocks.STONE)).count() == 2, "Plain blocks missing from cell view");
                    level.setBlockAndUpdate(origin.offset(2, 1, 0), Blocks.DIRT.defaultBlockState());
                    behavior.diagnose = true;
                })
                .thenWaitUntil(() -> helper.assertTrue(!machine.isStructureOk() && behavior.losses == 1 && !behavior.diagnose, "Wrong matched alternative count was accepted"))
                .thenExecute(() -> {
                    assertDesign(helper, origin.east(), 0);
                    assertDesign(helper, origin.east().above(), 0);
                    helper.assertTrue(behavior.problems.stream().anyMatch(problem ->
                        problem instanceof StructureProblem.Count count && count.actual() == 1 && count.minimum() == 2
                                && count.maximum() == 2 && count.selection().contains("minecraft:stone")),
                        "Behavior diagnostic did not expose the actual count and constraint");
                })
                .thenExecute(() -> level.setBlockAndUpdate(origin.offset(2, 1, 0), Blocks.STONE.defaultBlockState()))
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk() && behavior.formations == 2, "Count repair did not reform"))
                .thenExecute(() -> level.setBlockAndUpdate(origin.offset(1, 1, 0), titanium))
                .thenWaitUntil(() -> helper.assertTrue(!machine.isStructureOk() && behavior.losses == 2, "Mixed part blocks were accepted"))
                .thenExecute(() -> helper.assertTrue(AddonStructures.diagnose(level, origin).stream().anyMatch(problem ->
                        problem instanceof StructureProblem.DifferentBlocks different
                                && different.position().equals(origin.offset(1, 1, 0))
                                && different.firstPosition().equals(origin.offset(1, 0, 0))
                                && !different.first().equals(different.found())), "Mixed-material diagnostic lost block identities or positions"))
                .thenExecute(() -> level.setBlockAndUpdate(origin.offset(1, 0, 0), titanium))
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk() && behavior.formations == 3, "Uniform alternative parts were rejected"))
                .thenExecute(() -> level.setBlockAndUpdate(origin.offset(3, 1, 0), Blocks.SPRUCE_LOG.defaultBlockState()))
                .thenWaitUntil(() -> helper.assertTrue(!machine.isStructureOk() && behavior.losses == 3, "Same-tag replacement did not invalidate the block-identity rule"))
                .thenExecute(() -> level.setBlockAndUpdate(origin.offset(3, 0, 0), Blocks.SPRUCE_LOG.defaultBlockState()))
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk() && behavior.formations == 4, "Uniform tagged blocks were rejected"))
                .thenExecute(() -> {
                    level.setBlockAndUpdate(origin.offset(1, 2, 0), titanium);
                    level.setBlockAndUpdate(origin.offset(2, 2, 0), Blocks.DIRT.defaultBlockState());
                    level.setBlockAndUpdate(origin.offset(3, 2, 0), Blocks.SPRUCE_LOG.defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk() && behavior.repeats == 2 && behavior.cells.size() == 9, "Repeat cells or constraints were lost"))
                .thenExecute(() -> {
                    helper.assertTrue(AddonStructures.diagnose(level, origin).isEmpty()
                            && AddonStructures.diagnose(level, origin.east()).isEmpty(), "Complete controller/part reported a false failure");
                    assertDesign(helper, origin.east(), 3);
                    assertDesign(helper, origin.east().above(2), 3);
                    int previous = behavior.losses;
                    level.setBlockAndUpdate(origin, Blocks.AIR.defaultBlockState());
                    helper.assertTrue(behavior.losses == previous + 1 && behavior.ordered, "Removal did not invalidate the API exactly once");
                    assertDesign(helper, origin.east(), 0);
                    assertDesign(helper, origin.east().above(2), 0);
                })
                .thenSucceed();
    }

    private static void assertDesign(GameTestHelper helper, BlockPos pos, int expected) {
        var part = (gregtech.content.blockentity.machine.MultiblockPortBlockEntity) helper.getLevel().getBlockEntity(pos);
        helper.assertTrue(part != null && part.structureDesign() == expected,
                "Wrong formed/released part design at " + pos + ", expected " + expected);
//? if >=1.21.1 {
        /*var tag = part.getUpdateTag(helper.getLevel().registryAccess());
*///?} else {
        var tag = part.getUpdateTag();
//?}
        helper.assertTrue((tag.getByte("gt.design") & 255) == expected, "Part appearance missing from client update");
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void diagnosticDetailsDoNotClaimPartsOrLoadChunks(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(1, 1, 1));
        var other = helper.absolutePos(new BlockPos(0, 1, 4));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "structure_api_test"));
        var state = block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        level.setBlockAndUpdate(origin, state);
        level.setBlockAndUpdate(other, state);
        var part = origin.east();
        level.setBlockAndUpdate(part, LargeMachineParts.block(18009).defaultBlockState());
        var claims = gregtech.engine.multiblock.tracking.WorldStructureClaims.table(level);
        helper.assertTrue(gregtech.engine.multiblock.tracking.WorldStructureClaims.claim(level, part, other), "Fixture could not claim part");
        var problems = AddonStructures.diagnose(level, origin);
        helper.assertTrue(problems.stream().anyMatch(problem -> problem instanceof StructureProblem.Occupied occupied
                && occupied.position().equals(part) && occupied.controller().equals(other)), "Missing owner diagnostic");
        helper.assertTrue(problems.stream().anyMatch(problem -> problem instanceof StructureProblem.WrongBlock wrong
                && wrong.position().equals(origin.east(2)) && wrong.expected().containsAll(java.util.List.of("minecraft:stone", "minecraft:dirt"))
                && wrong.found().equals(BuiltInRegistries.BLOCK.getKey(Blocks.AIR))), "Missing alternative block expectations");
        helper.assertTrue(problems.stream().anyMatch(problem -> problem instanceof StructureProblem.Layers layers
                && layers.group().equals("upper") && layers.actual() == 0 && layers.minimum() == 1), "Missing repeat-layer diagnostic");
        helper.assertTrue(claims.owner(part.asLong()) == other.asLong(), "Diagnostic stole or released a part");
        helper.assertTrue(AddonStructures.describe(problems.get(0)).getContents()
                instanceof net.minecraft.network.chat.contents.TranslatableContents, "Diagnostic text was not localizable");
        var far = origin.offset(10000, 0, 10000);
        helper.assertTrue(!level.hasChunkAt(far), "Fixture target was already loaded");
        helper.assertTrue(AddonStructures.diagnose(level, far).get(0) instanceof StructureProblem.Unloaded
                && !level.hasChunkAt(far), "Diagnostic loaded a chunk");
        helper.succeed();
    }
}
