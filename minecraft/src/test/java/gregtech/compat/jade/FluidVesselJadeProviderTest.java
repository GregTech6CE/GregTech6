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

import gregtech.GregTechConfig;
import gregtech.GregTechConfig.FluidDistribution;
import gregtech.api.machine.BlockFace;
import gregtech.compat.common.dynamic.DynamicTestBootstrap;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidUnits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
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

    @AfterEach
    void restoreMode() {
        GregTechConfig.overrideFluidDistributionForTesting(null);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 300})
    void networkShowsServerThroughputInsteadOfStorage(long flow) {
        GregTechConfig.overrideFluidDistributionForTesting(FluidDistribution.NETWORK);
        when(accessor.getBlockEntity()).thenReturn(pipe);
        when(accessor.getHitResult()).thenReturn(new BlockHitResult(Vec3.ZERO, Direction.NORTH, BlockPos.ZERO, false));
        when(pipe.progressValue(BlockFace.NORTH)).thenReturn(flow);
        when(pipe.progressMaximum(BlockFace.NORTH)).thenReturn(600L);
        var server = new CompoundTag();
        FluidVesselJadeProvider.INSTANCE.appendServerData(server, accessor);
        assertFalse(server.getCompound("gt_vessel").contains("contents"));
        verify(pipe, never()).getFluidInTank(anyInt());

        // The viewing client may have a different local config.
        GregTechConfig.overrideFluidDistributionForTesting(FluidDistribution.LOCAL);
        when(accessor.getServerData()).thenReturn(server);
        var tooltip = mock(ITooltip.class);
        try (var text = mockStatic(JadeText.class)) {
            FluidVesselJadeProvider.INSTANCE.appendTooltip(tooltip, accessor, null);
            verify(tooltip).remove(JadeCompatIds.UNIVERSAL_FLUID_STORAGE);
            verifyNoMoreInteractions(tooltip);
            text.verify(() -> JadeText.detail(tooltip, "jade.gt6ce.vessel.flow", flow, 600L, FluidUnits.unit()));
        }
    }

    @Test
    void localStillReportsStoredFluidPerChannel() {
        GregTechConfig.overrideFluidDistributionForTesting(FluidDistribution.LOCAL);
        when(accessor.getBlockEntity()).thenReturn(pipe);
        when(pipe.getTanks()).thenReturn(2);
        when(pipe.getFluidInTank(0)).thenReturn(FluidAmount.of(Fluids.WATER, 250));
        when(pipe.getFluidInTank(1)).thenReturn(FluidAmount.EMPTY);
        when(pipe.getTankCapacity(anyInt())).thenReturn(1200);
        var server = new CompoundTag();
        FluidVesselJadeProvider.INSTANCE.appendServerData(server, accessor);
        var data = server.getCompound("gt_vessel");
        assertFalse(data.contains("flow"));
        var channels = data.getList("contents", CompoundTag.TAG_COMPOUND);
        assertEquals(2, channels.size());
        assertEquals(250, JadeBridge.readFluidAmount(channels.getCompound(0)));
        assertEquals(1200, channels.getCompound(0).getLong("capacity"));
        assertEquals(1200, channels.getCompound(1).getLong("capacity"));
    }
}
