package gregtech.engine.machine.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gregtech.testjunit.VanillaTestBootstrap;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.machine.HopperBlock;
import gregtech.content.block.machine.QueueHopperBlock;
import gregtech.content.blockentity.machine.HopperBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.QueueHopperBlockEntity;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import gregtech.engine.machine.HopperSpec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class HopperStateTest {
    private static RegistryAccess lookup;

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
        lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    private static MachineBlockEntity hopper(boolean queue) {
        var spec = new HopperSpec("test", null, 3, 1, 1);
        var type = mock(BlockEntityType.class);
        var state = mock(BlockState.class);
        when(type.isValid(state)).thenReturn(true);
        if (queue) {
            var block = mock(QueueHopperBlock.class);
            when(block.spec()).thenReturn(spec);
            when(state.getBlock()).thenReturn(block);
            return new QueueHopperBlockEntity(type, BlockPos.ZERO, state);
        }
        var block = mock(HopperBlock.class);
        when(block.spec()).thenReturn(spec);
        when(state.getBlock()).thenReturn(block);
        return new HopperBlockEntity(type, BlockPos.ZERO, state);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void fullReloadReplacesInventoryEvenWhenItemsAreMissing(boolean queue) {
        var hopper = hopper(queue);
        hopper.seal();
        var inventory = (GTItemHandlerModifiable) hopper;
        var empty = new CompoundTag();
        empty.put("Items", new ListTag());
        inventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8));
        NbtCompat.loadBlockEntity(hopper, empty, lookup);
        assertTrue(inventory.getStackInSlot(0).isEmpty());
        inventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8));
        NbtCompat.loadBlockEntity(hopper, new CompoundTag(), lookup);
        assertTrue(inventory.getStackInSlot(0).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void retainedDirectItemAccessClosesWithTheNativePort(boolean queue) {
        var hopper = hopper(queue);
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(hopper);
        hopper.seal();
        hopper.setLevel(level);
        var inventory = (GTItemHandlerModifiable) hopper;
        var stack = new ItemStack(Items.IRON_INGOT, 3);
        assertTrue(inventory.insertItem(0, stack.copy(), false).isEmpty());
        int output = inventory.getSlots() - 1;
        inventory.setStackInSlot(output, stack.copy());
        assertEquals(1, inventory.extractItem(output, 1, true).getCount());
        hopper.onChunkUnloaded();
        assertEquals(0, inventory.getSlots());
        assertEquals(0, inventory.getSlotLimit(0));
        assertFalse(inventory.isItemValid(0, stack));
        assertTrue(inventory.getStackInSlot(output).isEmpty());
        assertEquals(3, inventory.insertItem(0, stack.copy(), false).getCount());
        assertTrue(inventory.extractItem(output, 1, false).isEmpty());
        inventory.setStackInSlot(output, ItemStack.EMPTY);
        hopper.onLoad();
        assertEquals(3, inventory.getStackInSlot(output).getCount());
        hopper.replaced();
        assertEquals(0, inventory.getSlots());
        assertTrue(inventory.getStackInSlot(output).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void trackingDistinguishesOmittedItemsFromAnEmptyOrSparseSnapshot(boolean queue) {
        var hopper = hopper(queue);
        var inventory = (GTItemHandlerModifiable) hopper;
        var empty = NbtCompat.getUpdateTag(hopper, lookup);
        inventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8));
        var filled = NbtCompat.getUpdateTag(hopper, lookup);
        var modeOnly = new CompoundTag();
        modeOnly.putByte("gt.mode", (byte) 3);
        track(hopper, modeOnly);
        assertEquals(3, NbtCompat.getUpdateTag(hopper, lookup).getByte("gt.mode"));
        assertEquals(8, inventory.getStackInSlot(0).getCount());
        track(hopper, empty);
        assertTrue(inventory.getStackInSlot(0).isEmpty());
        inventory.setStackInSlot(1, new ItemStack(Items.APPLE));
        track(hopper, filled);
        assertEquals(8, inventory.getStackInSlot(0).getCount());
        assertTrue(inventory.getStackInSlot(1).isEmpty());
    }

    private static void track(MachineBlockEntity hopper, CompoundTag tag) {
//? if >=1.21.1 {
        /*hopper.handleUpdateTag(tag, lookup);
*///?} else {
        hopper.handleUpdateTag(tag);
//?}
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void changingModeSavesOnceAndPublishesWithoutAnInventoryNotification(boolean queue) {
        var hopper = hopper(queue);
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(hopper);
        var nearby = mock(ServerPlayer.class);
        nearby.connection = mock(ServerGamePacketListenerImpl.class);
        when(level.players()).thenReturn(List.of(nearby));
        when(level.registryAccess()).thenReturn(lookup);
        hopper.seal();
        hopper.setLevel(level);
        hopper.onLoad();
        if (hopper instanceof HopperBlockEntity regular) regular.cycleMode(false);
        else ((QueueHopperBlockEntity) hopper).cycleMode(false);
        var state = hopper.getBlockState();
        verify(level).blockEntityChanged(BlockPos.ZERO);
        verify(level, never()).updateNeighbourForOutputSignal(BlockPos.ZERO, state.getBlock());
        verify(level).sendBlockUpdated(BlockPos.ZERO, state, state, Block.UPDATE_CLIENTS);
        var packet = ArgumentCaptor.forClass(ClientboundBlockEntityDataPacket.class);
        verify(nearby.connection).send(packet.capture());
        assertEquals(1, packet.getValue().getTag().getByte("gt.mode"));
    }
}
