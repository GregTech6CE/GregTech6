package gregtech.bridge.platform;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.mock;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
//? if >=1.21.1 {
/*import static org.mockito.Mockito.verify;

import net.minecraft.world.level.Level;
*///?} else {
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import gregtech.bridge.blockentity.GTBlockEntity;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.bridge.inventory.ItemHandlerAdapters;
import java.lang.reflect.Method;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
//?}

/** Unit tests for {@link Mc#invalidateCapabilities(net.minecraft.world.level.Level, BlockPos)} on both loaders. */
class McCapabilityInvalidationTest {

    @Test
    void invalidateCapabilitiesDelegatesToLevelOrGTBlockEntity() throws Exception {
        BlockPos pos = new BlockPos(4, 64, 8);

        // Null level is always a safe no-op.
        assertDoesNotThrow(() -> Mc.invalidateCapabilities(null, pos));

//? if >=1.21.1 {
        /*Level level = mock(Level.class);
        Mc.invalidateCapabilities(level, pos);
        verify(level).invalidateCapabilities(pos);
*///?} else {
        assertDoesNotThrow(() -> Mc.invalidateBlockEntityCapabilities(null, pos));

        BlockGetter level = mock(BlockGetter.class);
        // Empty position and non-GTBlockEntity are safe no-ops on 1.20.1 Forge.
        when(level.getBlockEntity(pos)).thenReturn(null);
        assertDoesNotThrow(() -> Mc.invalidateBlockEntityCapabilities(level, pos));

        BlockEntity plainBe = mock(BlockEntity.class);
        when(level.getBlockEntity(pos)).thenReturn(plainBe);
        assertDoesNotThrow(() -> Mc.invalidateBlockEntityCapabilities(level, pos));

        // Live GTBlockEntity has its cached LazyOptional invalidated and lazily recreated.
        GTItemHandler first = mock(GTItemHandler.class);
        GTItemHandler second = mock(GTItemHandler.class);
        GTItemHandler[] current = {first};
        GTBlockEntity gt = new GTBlockEntity(null, pos, null) {
            @Override
            @Nullable
            protected GTItemHandler getItemCapability(@Nullable Direction side) {
                return current[0];
            }
        };

        Method cachedItem = GTBlockEntity.class.getDeclaredMethod("cachedItemCapability", Direction.class);
        cachedItem.setAccessible(true);

        @SuppressWarnings("unchecked")
        LazyOptional<IItemHandler> before = (LazyOptional<IItemHandler>) cachedItem.invoke(gt, Direction.NORTH);
        assertTrue(before.isPresent());
        assertSame(first, ItemHandlerAdapters.fromNative(before.orElseThrow(AssertionError::new)));

        current[0] = second;
        when(level.getBlockEntity(pos)).thenReturn(gt);
        Mc.invalidateBlockEntityCapabilities(level, pos);

        assertFalse(before.isPresent());
        @SuppressWarnings("unchecked")
        LazyOptional<IItemHandler> after = (LazyOptional<IItemHandler>) cachedItem.invoke(gt, Direction.NORTH);
        assertTrue(after.isPresent());
        assertSame(second, ItemHandlerAdapters.fromNative(after.orElseThrow(AssertionError::new)));
//?}
    }
}
