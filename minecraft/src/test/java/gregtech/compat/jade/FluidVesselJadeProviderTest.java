package gregtech.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.api.machine.BlockFace;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.engine.fluid.FluidUnits;
import gregtech.testjunit.VanillaTestBootstrap;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;

class FluidVesselJadeProviderTest {
    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 300})
    void networkShowsServerThroughputInsteadOfStorage(long flow) {
        var pipe = mock(FluidPipeBlockEntity.class);
        when(pipe.progressValue(BlockFace.NORTH)).thenReturn(flow);
        when(pipe.progressMaximum(BlockFace.NORTH)).thenReturn(600L);
        when(pipe.getFluidInTank(anyInt())).thenThrow(new AssertionError("Pipe Jade data must not query tank storage"));

        var hit = new BlockHitResult(Vec3.ZERO, Direction.NORTH, BlockPos.ZERO, false);
        var server = new CompoundTag();
        FluidVesselJadeProvider.INSTANCE.appendServerData(server, blockAccessor(pipe, hit, new CompoundTag()));

        var data = server.getCompound("gt_vessel");
        assertEquals("network_pipe", data.getString("kind"));
        assertEquals(flow, data.getLong("flow"));
        assertEquals(600L, data.getLong("bandwidth"));
        assertFalse(data.contains("contents"));
        assertFalse(data.contains("fluid"));

        var tooltip = new RecordingTooltip();
        var details = new ArrayList<DetailCall>();
        FluidVesselJadeProvider.INSTANCE.appendTooltip(
                tooltip.proxy(),
                blockAccessor(pipe, hit, server),
                null,
                (key, args) -> details.add(new DetailCall(key, List.of(args))));

        assertEquals(List.of(JadeCompatIds.UNIVERSAL_FLUID_STORAGE), tooltip.removed);
        assertTrue(tooltip.added.isEmpty());
        assertEquals(
                List.of(new DetailCall("tooltip.gt6ce.pipe.flow", List.of(flow, 600L, FluidUnits.unit()))), details);
    }

    @Test
    void unrelatedBlockEntitiesAndEmptyServerDataAreIgnored() {
        var ordinary = new OrdinaryBlockEntity();
        var hit = new BlockHitResult(Vec3.ZERO, Direction.NORTH, BlockPos.ZERO, false);
        var server = new CompoundTag();
        FluidVesselJadeProvider.INSTANCE.appendServerData(server, blockAccessor(ordinary, hit, new CompoundTag()));
        assertTrue(server.isEmpty());

        var tooltip = new RecordingTooltip();
        var details = new ArrayList<DetailCall>();
        FluidVesselJadeProvider.INSTANCE.appendTooltip(
                tooltip.proxy(),
                blockAccessor(ordinary, hit, server),
                null,
                (key, args) -> details.add(new DetailCall(key, List.of(args))));
        assertTrue(tooltip.removed.isEmpty());
        assertTrue(tooltip.added.isEmpty());
        assertTrue(details.isEmpty());
    }

    private static BlockAccessor blockAccessor(BlockEntity entity, BlockHitResult hit, CompoundTag serverData) {
        return (BlockAccessor) Proxy.newProxyInstance(
                BlockAccessor.class.getClassLoader(),
                new Class<?>[] {BlockAccessor.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockEntity" -> entity;
                    case "getHitResult" -> hit;
                    case "getServerData" -> serverData;
                    default -> throw new UnsupportedOperationException("Unexpected BlockAccessor call: " + method);
                });
    }

    private record DetailCall(String key, List<Object> args) {}

    private static final class RecordingTooltip {
        final List<ResourceLocation> removed = new ArrayList<>();
        final List<Object> added = new ArrayList<>();

        ITooltip proxy() {
            return (ITooltip) Proxy.newProxyInstance(
                    ITooltip.class.getClassLoader(),
                    new Class<?>[] {ITooltip.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "remove" -> {
                            removed.add((ResourceLocation) args[0]);
                            yield method.getReturnType() == boolean.class ? Boolean.TRUE : null;
                        }
                        case "add", "addAll", "append" -> {
                            added.add(args);
                            yield null;
                        }
                        default -> throw new UnsupportedOperationException("Unexpected ITooltip call: " + method);
                    });
        }
    }

    private static final class OrdinaryBlockEntity extends BlockEntity {
        OrdinaryBlockEntity() {
            super(BlockEntityType.FURNACE, BlockPos.ZERO, Blocks.FURNACE.defaultBlockState());
        }
    }
}
