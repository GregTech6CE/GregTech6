package gregtech.content.blockentity.machine;

import gregtech.api.multiblock.PortChannel;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.HandlerNbt;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.blockentity.tool.DustFunnelBlockEntity;
import gregtech.content.blockentity.tool.MaterialAnvilBlockEntity;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTManualStations;
import gregtech.content.registry.GTMultiblocks;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.multiblock.StructureOutputs;
import gregtech.testcompat.TestGameCompat;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MachineItemTransferTests {
    private static final String BATCH = "machine_item_transfer";

    /** Exercise the loader's actual container wrapper, including synchronous callbacks. */
    private static final class CallbackBarrel extends BarrelBlockEntity {
        Runnable onWrite, onTake, onProbe;

        CallbackBarrel(ServerLevel level, BlockPos pos) {
            super(pos, Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(pos, getBlockState());
            level.setBlockEntity(this);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            super.setItem(slot, stack);
            var action = onWrite;
            onWrite = null;
            if (action != null) action.run();
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            var action = onTake;
            onTake = null;
            if (action != null) action.run();
            return super.removeItem(slot, amount);
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            var action = onProbe;
            onProbe = null;
            if (action != null) action.run();
            return true;
        }
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void drillRemovalSettlesOnlyUndeliveredStock(GameTestHelper helper) {
        var level = helper.getLevel();
        int x = 1;
        for (int accepted : new int[] {0, 3, 5}) {
            var pos = helper.absolutePos(new BlockPos(x++, 1, 2));
            level.setBlockAndUpdate(pos, GTMultiblocks.findPart(17999).get().defaultBlockState());
            var drill = (BedrockDrillControllerBlockEntity) level.getBlockEntity(pos);
            var stock = new GTItemStackHandler(1);
            stock.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
            var saved = NbtCompat.saveWithoutMetadata(drill, level.registryAccess());
            saved.put("gt.output", HandlerNbt.save(stock, level.registryAccess()));
            NbtCompat.loadBlockEntity(drill, saved, level.registryAccess());

            var barrel = new CallbackBarrel(level, pos.above());
            int original = accepted == 0 ? 0 : 64 - accepted;
            if (original > 0) barrel.setItem(0, new ItemStack(Items.IRON_INGOT, original));
            var held = drill.getItemCapability(Direction.UP);
            helper.assertTrue(held != null && held.getStackInSlot(0).getCount() == 5, "Missing saved drill stock");
            Runnable remove = () -> {
                helper.assertTrue(held == drill.getItemCapability(Direction.UP) && held.extractItem(0, 5, false).isEmpty(),
                        "A retained output must stay locked during delivery");
                level.removeBlock(pos, false);
                helper.assertTrue(drillDrops(level, pos) == 0, "Removal must wait for the barrel's receipt");
            };
            if (accepted == 0) barrel.onProbe = remove;
            else barrel.onWrite = remove;
            drill.tick();
            helper.assertTrue(drill.isRemoved() && barrel.countItem(Items.IRON_INGOT) - original == accepted,
                    "Unexpected drill receipt, expected " + accepted);
            helper.assertTrue(drillDrops(level, pos) == 5 - accepted,
                    "Missing or duplicate drops after the barrel accepted " + accepted);
            drill.dropContents();
            helper.assertTrue(drillDrops(level, pos) == 5 - accepted, "A second drop must not duplicate the stock");
        }
        helper.succeed();
    }

    private static int drillDrops(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).stream()
                .map(ItemEntity::getItem).filter(stack -> stack.is(Items.IRON_INGOT)).mapToInt(ItemStack::getCount).sum();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void anvilSettlesOnlyAcceptedItemsBeforeDrops(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlockAndUpdate(pos, GTManualStations.ANVILS.get(0).get().defaultBlockState());
        var anvil = (MaterialAnvilBlockEntity) level.getBlockEntity(pos);
        anvil.insertIntoOutput(new ItemStack(Items.DIAMOND, 8));
        breakOnReceipt(helper, anvil, 0);
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void dustFunnelSettlesOnlyAcceptedItemsBeforeDrops(GameTestHelper helper) {
        var funnel = funnel(helper);
        var tag = buffer(helper);
        NbtCompat.loadBlockEntity(funnel, tag, helper.getLevel().registryAccess());
        breakOnReceipt(helper, funnel, 0);
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void queueOutletCannotBePulledDuringPush(GameTestHelper helper) {
        var queue = (QueueHopperBlockEntity) hopper(helper, true);
        queue.setStackInSlot(queue.getSlots() - 1, new ItemStack(Items.DIAMOND, 8));
        breakOnReceipt(helper, queue, 1);
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void hopperOutletCannotBePulledDuringPush(GameTestHelper helper) {
        var hopper = hopper(helper, false);
        ((GTItemHandlerModifiable) hopper).setStackInSlot(0, new ItemStack(Items.DIAMOND, 8));
        breakOnReceipt(helper, hopper, 0);
    }

    private static void breakOnReceipt(GameTestHelper helper, MachineBlockEntity machine, int slot) {
        var level = helper.getLevel();
        var pos = machine.getBlockPos();
        var barrel = new CallbackBarrel(level, pos.below());
        barrel.setItem(0, new ItemStack(Items.DIAMOND, 61));
        var port = BlockCapabilities.itemHandler(machine, Direction.DOWN);
        helper.assertTrue(port != null && port.getStackInSlot(slot).getCount() == 8, "original output is exposed");
        int[] taken = { -1 };
        barrel.onWrite = () -> {
            taken[0] = port.extractItem(slot, 64, false).getCount();
            if (machine instanceof HopperBlockEntity hopper) hopper.setStackInSlot(0, ItemStack.EMPTY);
            if (machine instanceof QueueHopperBlockEntity queue)
                queue.setStackInSlot(queue.getSlots() - 1, ItemStack.EMPTY);
            level.removeBlock(pos, false);
        };
        tick(machine);
        int drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1))
                .stream().map(ItemEntity::getItem).filter(s -> s.is(Items.DIAMOND)).mapToInt(ItemStack::getCount).sum();
        int delivered = barrel.countItem(Items.DIAMOND) - 61;
        helper.assertTrue(taken[0] == 0 && delivered == 3 && drops == 5,
                "reentrant pull=" + taken[0] + ", delivered=" + delivered + ", dropped=" + drops);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void queueManualSortingDoesNotExposeAutomationOutputForInsertion(GameTestHelper helper) {
        var queue = (QueueHopperBlockEntity) hopper(helper, true);
        var input = BlockCapabilities.itemHandler(queue, Direction.UP);
        var outlet = BlockCapabilities.itemHandler(queue, Direction.DOWN);
        var stack = new ItemStack(Items.DIAMOND);
        helper.assertTrue(input != null && input.isItemValid(0, stack) && !input.isItemValid(1, stack)
                        && !input.insertItem(1, stack, true).isEmpty(),
                "sided validity must describe only the queue entry");
        helper.assertTrue(outlet != null && !outlet.isItemValid(0, stack) && !outlet.isItemValid(1, stack),
                "the nozzle is never an inlet");
        var player = TestGameCompat.mockPlayer(helper);
        var menu = queue.createMenu(1, player.getInventory(), player);
        int last = queue.getSlots() - 1;
        helper.assertTrue(menu != null && menu.getSlot(last).mayPlace(stack), "manual slots remain sortable");
        menu.getSlot(last).set(stack);
        helper.assertTrue(input.getStackInSlot(1).is(Items.DIAMOND) && menu.getSlot(last).remove(1).is(Items.DIAMOND),
                "menu and sided handler must address the same physical outlet");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void hopperDoesNotCommitToReplacedTarget(GameTestHelper helper) {
        var hopper = hopper(helper, false);
        var inv = (GTItemHandlerModifiable) hopper;
        inv.setStackInSlot(0, new ItemStack(Items.DIAMOND, 8));
        var level = helper.getLevel();
        var pos = hopper.getBlockPos().below();
        var barrel = new CallbackBarrel(level, pos);
        barrel.onProbe = () -> level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        tick(hopper);
        helper.assertTrue(barrel.isRemoved() && inv.getStackInSlot(0).getCount() == 8 && barrel.isEmpty(),
                "no stale insertion or redirection after the target changed during simulation");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void queueRejectsChangedExtractionWithoutConvertingItems(GameTestHelper helper) {
        var hopper = (QueueHopperBlockEntity) hopper(helper, true);
        helper.getLevel().setBlockAndUpdate(hopper.getBlockPos().below(), Blocks.STONE.defaultBlockState());
        hopper.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        var source = new CallbackBarrel(helper.getLevel(), hopper.getBlockPos().above());
        source.setItem(0, new ItemStack(Items.IRON_INGOT, 4));
        source.onTake = () -> {
            source.setItem(1, source.getItem(0));
            source.setItem(0, new ItemStack(Items.COPPER_INGOT, 4));
        };
        tick(hopper);
        helper.assertTrue(source.countItem(Items.COPPER_INGOT) == 4 && source.countItem(Items.IRON_INGOT) == 4,
                "must refund the unexpected receipt to the original source, not grow the probed item");
        helper.assertTrue(hopper.getStackInSlot(hopper.getSlots() - 1).getCount() == 1, "only initial iron queued");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void funnelRemovedDuringPullReturnsTheRealExtraction(GameTestHelper helper) {
        var funnel = funnel(helper);
        var level = helper.getLevel();
        var source = new CallbackBarrel(level, funnel.getBlockPos().above());
        var dust = GTItems.getStack(MaterialPrefix.dust, Materials.Iron, 2);
        source.setItem(0, dust.copy());
        source.onTake = () -> level.removeBlock(funnel.getBlockPos(), false);
        tick(funnel);
        helper.assertTrue(funnel.isRemoved() && source.countItem(dust.getItem()) == 2 && funnel.retainedAmount() == 0,
                "removed funnel cannot consume the receipt");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void funnelLoadPreservesPhysicalSlotsNotSerializedSize(GameTestHelper helper) {
        var funnel = funnel(helper);
        var lookup = helper.getLevel().registryAccess();
        var tag = buffer(helper);
        tag.getCompound("Buffer").putInt("Size", 0);
        NbtCompat.loadBlockEntity(funnel, tag, lookup);
        helper.assertTrue(funnel.outputForInspection().getCount() == 8, "physical output survives a stale size");
        NbtCompat.loadBlockEntity(funnel, new CompoundTag(), lookup);
        helper.assertTrue(funnel.outputForInspection().isEmpty(), "empty full load must clear previous contents");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void hopperKeepsContentsWhenWorldEjectionIsCancelled(GameTestHelper helper) {
        cancelledEjection(helper, false);
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void queueKeepsContentsWhenWorldEjectionIsCancelled(GameTestHelper helper) {
        cancelledEjection(helper, true);
    }

    private static void cancelledEjection(GameTestHelper helper, boolean queue) {
        var hopper = hopper(helper, queue);
        var level = helper.getLevel();
        var target = hopper.getBlockPos().below();
        level.removeBlock(target, false);
        var inventory = (GTItemHandlerModifiable) hopper;
        int slot = queue ? inventory.getSlots() - 1 : 0;
        inventory.setStackInSlot(slot, new ItemStack(Items.GOLD_INGOT, 5));
        rejectSpawn(helper, target, () -> tick(hopper));
        helper.assertTrue(inventory.getStackInSlot(slot).getCount() == 5, "a rejected world spawn must not consume the batch");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void cancelledRecipeMachineEjectionRetriesOnce(GameTestHelper helper) {
        recipeEjection(helper, false);
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void cancelledStructureEjectionRetriesOnce(GameTestHelper helper) {
        recipeEjection(helper, true);
    }

    private static void recipeEjection(GameTestHelper helper, boolean structured) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 2, 1));
        var id = structured ? Mc.id("gt6ce_api_test", "ports_api_test") : Mc.gregtechId("compressor_bronze");
        level.setBlockAndUpdate(pos, Mc.block(id).defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        machine.connect();
        int slot = machine.visibleInputSlots();
        machine.inventory().setStackInSlot(slot, new ItemStack(Items.GOLD_INGOT, 5));
        int face = machine.faceConfig().itemAutoOutput();
        Direction side = FaceConfig.autoValid(face) ? machine.relativeToAbsolute(face) : Direction.EAST;
        var target = pos.relative(side);
        level.removeBlock(target, false);
        Runnable send = () -> machine.autoIO.outputItems(side);
        if (machine instanceof LargeRecipeMachineBlockEntity controller) {
            var output = StructureOutputs.at(controller, PortChannel.ITEM_OUTPUT, target, side.getOpposite(), true).withAirDrop();
            send = machine.ioPorts.structureOutput(() -> StructureOutputs.items(controller, output, machine.itemView(), slot));
        }
        rejectSpawn(helper, target, send);
        helper.assertTrue(machine.inventory().getStackInSlot(slot).getCount() == 5,
                "a rejected recipe output must wait in its physical slot");
        send.run();
        int dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(target)).stream()
                .map(ItemEntity::getItem).filter(s -> s.is(Items.GOLD_INGOT)).mapToInt(ItemStack::getCount).sum();
        helper.assertTrue(machine.inventory().getStackInSlot(slot).isEmpty() && dropped == 5,
                "retry must deliver the whole batch once");
        helper.succeed();
    }

    private static void rejectSpawn(GameTestHelper helper, BlockPos target, Runnable send) {
        var level = helper.getLevel();
        boolean[] observed = {false};
        Consumer<EntityJoinLevelEvent> cancel = event -> {
            if (event.getLevel() == level && event.getEntity() instanceof ItemEntity item
                    && item.blockPosition().equals(target) && item.getItem().is(Items.GOLD_INGOT)) {
                observed[0] = true;
                event.setCanceled(true);
            }
        };
//? if >=1.21.1 {
        /*var bus = NeoForge.EVENT_BUS;
        bus.addListener(EntityJoinLevelEvent.class, cancel);
*///?} else {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, EntityJoinLevelEvent.class, cancel);
//?}
        try {
            send.run();
        } finally {
            bus.unregister(cancel);
        }
        helper.assertTrue(observed[0], "the loader must have rejected the item spawn");
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void queueDoesNotSpendItsAirEmissionBudgetTwice(GameTestHelper helper) {
        var hopper = (QueueHopperBlockEntity) hopper(helper, true);
        helper.getLevel().removeBlock(hopper.getBlockPos().below(), false);
        var mode = new CompoundTag();
        mode.putByte("gt.mode", (byte) 4);
        NbtCompat.loadBlockEntity(hopper, mode, helper.getLevel().registryAccess());
        int last = hopper.getSlots() - 1;
        hopper.setStackInSlot(last, new ItemStack(Items.IRON_INGOT, 4));
        hopper.setStackInSlot(last - 1, new ItemStack(Items.COPPER_INGOT, 4));
        tick(hopper);
        helper.assertTrue(hopper.getStackInSlot(last).is(Items.COPPER_INGOT)
                        && hopper.getStackInSlot(last).getCount() == 4,
                "after one batch the next stack must remain queued");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void hopperSendsToTheMinecartOnItsRail(GameTestHelper helper) {
        var level = helper.getLevel();
        var hopper = hopper(helper, false);
        var pos = hopper.getBlockPos().below();
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.RAIL.defaultBlockState());
        var cart = EntityType.CHEST_MINECART.create(level);
        cart.setPos(pos.getX() + .5, pos.getY() + .1, pos.getZ() + .5);
        helper.assertTrue(level.addFreshEntity(cart), "chest minecart available");
        var inventory = (GTItemHandlerModifiable) hopper;
        inventory.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 3));
        tick(hopper);
        helper.assertTrue(cart.countItem(Items.GOLD_INGOT) == 3 && inventory.getStackInSlot(0).isEmpty(),
                "a fresh entity capability must resolve to the same cart");
        cart.discard();
        helper.succeed();
    }

    private static CompoundTag buffer(GameTestHelper helper) {
        var inv = new GTItemStackHandler(2);
        inv.setStackInSlot(1, new ItemStack(Items.DIAMOND, 8));
        var tag = new CompoundTag();
        tag.put("Buffer", inv.saveNbt(helper.getLevel().registryAccess()));
        return tag;
    }

    private static DustFunnelBlockEntity funnel(GameTestHelper helper) {
        var pos = helper.absolutePos(new BlockPos(1, 2, 1));
        helper.getLevel().setBlockAndUpdate(pos, GTManualStations.DUST_FUNNEL.get().defaultBlockState());
        return (DustFunnelBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    private static MachineBlockEntity hopper(GameTestHelper helper, boolean queue) {
        var pos = helper.absolutePos(new BlockPos(1, 2, 1));
        var block = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", queue ? "queue_hopper_lead" : "hopper_bronze"));
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.DOWN));
        return (MachineBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    private static void tick(MachineBlockEntity machine) {
        for (int i = 0; i < 4 && !machine.isRemoved(); i++) machine.tick();
    }
}
