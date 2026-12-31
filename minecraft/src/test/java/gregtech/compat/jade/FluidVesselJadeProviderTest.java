package gregtech.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import gregtech.api.machine.BlockFace;
import gregtech.compat.common.dynamic.DynamicTestBootstrap;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.engine.fluid.FluidUnits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;

class FluidVesselJadeProviderTest {
    private final FluidPipeBlockEntity pipe = mock(FluidPipeBlockEntity.class);
    private final BlockAccessor accessor = mock(BlockAccessor.class);

    @BeforeAll
    static void bootstrap() {
        DynamicTestBootstrap.ensureBootstrapped();
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 300})
    void networkShowsServerThroughputInsteadOfStorage(long flow) {
        when(accessor.getBlockEntity()).thenReturn(pipe);
        when(accessor.getHitResult()).thenReturn(new BlockHitResult(Vec3.ZERO, Direction.NORTH, BlockPos.ZERO, false));
        when(pipe.progressValue(BlockFace.NORTH)).thenReturn(flow);
        when(pipe.progressMaximum(BlockFace.NORTH)).thenReturn(600L);
        var server = new CompoundTag();
        FluidVesselJadeProvider.INSTANCE.appendServerData(server, accessor);
        var data = server.getCompound("gt_vessel");
        assertEquals(flow, data.getLong("flow"));
        assertEquals(600L, data.getLong("bandwidth"));
        assertFalse(data.contains("contents"));
        verify(pipe, never()).getFluidInTank(anyInt());

        when(accessor.getServerData()).thenReturn(server);
        var tooltip = mock(ITooltip.class);
        try (var text = mockStatic(JadeText.class)) {
            FluidVesselJadeProvider.INSTANCE.appendTooltip(tooltip, accessor, null);
            verify(tooltip).remove(JadeCompatIds.UNIVERSAL_FLUID_STORAGE);
            verifyNoMoreInteractions(tooltip);
            text.verify(() -> JadeText.detail(tooltip, "tooltip.gt6ce.pipe.flow", flow, 600L, FluidUnits.unit()));
        }
    }
}
