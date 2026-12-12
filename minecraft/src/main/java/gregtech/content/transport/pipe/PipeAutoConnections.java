package gregtech.content.transport.pipe;

import gregtech.content.cover.CoverConnections;
import gregtech.content.transport.PipeConnectionRules;
import gregtech.content.transport.PipeConnectionRules.Action;
import gregtech.content.transport.PipeConnectionRules.Neighbor;
import java.util.function.BiPredicate;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jetbrains.annotations.Nullable;

/** Observes loaded neighbors and applies automatic connections using each pipe family's own ports. */
public record PipeAutoConnections<T extends BlockEntity>(
        Class<T> pipeType,
        Function<Direction, BooleanProperty> property,
        BiPredicate<T, Direction> manuallyDisconnected,
        BiPredicate<T, Direction> declaredEndpoint,
        BiPredicate<T, Direction> capabilityEndpoint) {

    interface PlacementWorld<P> {
        boolean isClientSide();

        boolean hasChunkAt(BlockPos pos);

        boolean canConnect(BlockPos pos, Direction side);

        @Nullable
        P pipeAt(BlockPos pos);

        boolean isConnected(BlockPos pos, Direction side);

        boolean open(BlockPos pos, Direction side);

        boolean isDeclaredEndpoint(P pipe, Direction side);

        boolean isCapabilityEndpoint(P pipe, Direction side);
    }

    public int connectionMask(BlockState state) {
        int mask = 0;
        for (Direction side : Direction.values()) {
            BooleanProperty bit = property.apply(side);
            if (state.hasProperty(bit) && state.getValue(bit)) mask |= 1 << side.ordinal();
        }
        return mask;
    }

    public void onPlace(T pipe, @Nullable Direction clickedFace) {
        Level level = pipe.getLevel();
        if (level == null) return;
        onPlace(levelWorld(level), manuallyDisconnected, pipe, pipe.getBlockPos(), clickedFace);
    }

    public boolean tryConnect(T pipe, Direction side) {
        Level level = pipe.getLevel();
        if (level == null) return false;
        return tryConnect(levelWorld(level), manuallyDisconnected, pipe, pipe.getBlockPos(), side);
    }

    static <P> void onPlace(
            PlacementWorld<P> world,
            BiPredicate<P, Direction> manuallyDisconnected,
            P pipe,
            BlockPos pos,
            @Nullable Direction clickedFace) {
        if (clickedFace != null) connect(world, manuallyDisconnected, pipe, pos, clickedFace.getOpposite(), true);
        for (Direction side : Direction.values()) connect(world, manuallyDisconnected, pipe, pos, side, false);
    }

    static <P> boolean tryConnect(
            PlacementWorld<P> world,
            BiPredicate<P, Direction> manuallyDisconnected,
            P pipe,
            BlockPos pos,
            Direction side) {
        return !world.isClientSide() && connect(world, manuallyDisconnected, pipe, pos, side, false);
    }

    private static <P> boolean connect(
            PlacementWorld<P> world,
            BiPredicate<P, Direction> manuallyDisconnected,
            P pipe,
            BlockPos pos,
            Direction side,
            boolean clickedSide) {
        BlockPos adjacent = pos.relative(side);
        if (manuallyDisconnected.test(pipe, side) || !world.hasChunkAt(adjacent) || !world.canConnect(pos, side))
            return false;

        Neighbor neighbor = neighbor(world, manuallyDisconnected, pipe, adjacent, side, clickedSide);
        Action action = PipeConnectionRules.decide(clickedSide, neighbor);
        if (action == Action.NONE) return false;

        boolean changed = world.open(pos, side);
        if (action == Action.OPEN_BOTH && world.pipeAt(adjacent) != null) {
            world.open(adjacent, side.getOpposite());
        }
        return changed;
    }

    private static <P> Neighbor neighbor(
            PlacementWorld<P> world,
            BiPredicate<P, Direction> manuallyDisconnected,
            P pipe,
            BlockPos adjacent,
            Direction side,
            boolean clickedSide) {
        P neighborPipe = world.pipeAt(adjacent);
        if (neighborPipe != null) {
            Direction otherSide = side.getOpposite();
            if (manuallyDisconnected.test(neighborPipe, otherSide)) return Neighbor.LOCKED_PIPE;
            return world.isConnected(adjacent, otherSide) ? Neighbor.OPEN_PIPE : Neighbor.CLOSED_PIPE;
        }
        if (world.isDeclaredEndpoint(pipe, side)) return Neighbor.DECLARED_ENDPOINT;
        // A capability can initialize a third-party handler. Probe it only on a placement click.
        if (clickedSide && world.isCapabilityEndpoint(pipe, side)) return Neighbor.CAPABILITY_ENDPOINT;
        return Neighbor.NONE;
    }

    private PlacementWorld<T> levelWorld(Level level) {
        return new PlacementWorld<>() {
            @Override
            public boolean isClientSide() {
                return level.isClientSide;
            }

            @Override
            public boolean hasChunkAt(BlockPos pos) {
                return level.hasChunkAt(pos);
            }

            @Override
            public boolean canConnect(BlockPos pos, Direction side) {
                return CoverConnections.canConnect(level, pos, side);
            }

            @Override
            public @Nullable T pipeAt(BlockPos pos) {
                BlockEntity entity = level.getBlockEntity(pos);
                return pipeType.isInstance(entity) ? pipeType.cast(entity) : null;
            }

            @Override
            public boolean isConnected(BlockPos pos, Direction side) {
                return level.getBlockState(pos).getValue(property.apply(side));
            }

            @Override
            public boolean open(BlockPos pos, Direction side) {
                BlockState state = level.getBlockState(pos);
                BooleanProperty bit = property.apply(side);
                if (state.getValue(bit)) return false;
                level.setBlockAndUpdate(pos, state.setValue(bit, true));
                return true;
            }

            @Override
            public boolean isDeclaredEndpoint(T pipe, Direction side) {
                return declaredEndpoint.test(pipe, side);
            }

            @Override
            public boolean isCapabilityEndpoint(T pipe, Direction side) {
                return capabilityEndpoint.test(pipe, side);
            }
        };
    }
}
