package gregtech.content.transport.pipe.fluid;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * A snapshot of one connected, loaded fluid pipe network. Only topology and solver
 * workspace are shared; channel bandwidth is charged to the physical pipes.
 *
 * <p>Any layout change invalidates the whole snapshot; the next operation rebuilds it.</p>
 */
public final class FluidPipeNetwork {
    /** Shared by all members, so invalidation detaches the snapshot without visiting every pipe. */
    static final class Membership {
        private FluidPipeNetwork network;

        FluidPipeNetwork network() {
            return network;
        }
    }

    private final Level level;
    private final FluidPipeTopology topology;
    private final int[] pipeChunks;
    private final BlockPos[] chunkPositions;
    private final long[] checkedChunks;
    private long availabilityEpoch;
    private final Membership membership = new Membership();
    private boolean valid = true;
    private FluidNetworkTransfer transfer;

    private FluidPipeNetwork(Level level, FluidPipeTopology topology, int[] pipeChunks, BlockPos[] chunkPositions) {
        this.level = level;
        this.topology = topology;
        this.pipeChunks = pipeChunks;
        this.chunkPositions = chunkPositions;
        this.checkedChunks = new long[chunkPositions.length];
        membership.network = this;
    }

    /** Breadth-first over connected, loaded pipes from {@code start}. */
    static FluidPipeNetwork build(Level level, FluidPipeBlockEntity start) {
        FluidPipeTopology topology = FluidPipeTopology.scan(level, start);
        Long2IntOpenHashMap chunks = new Long2IntOpenHashMap();
        chunks.defaultReturnValue(-1);
        List<BlockPos> chunkPositions = new ArrayList<>();
        int[] pipeChunks = new int[topology.size()];
        for (int i = 0; i < topology.size(); i++) {
            pipeChunks[i] = chunkIndex(chunks, chunkPositions, topology.pipe(i).getBlockPos());
        }

        FluidPipeNetwork network =
                new FluidPipeNetwork(level, topology, pipeChunks, chunkPositions.toArray(new BlockPos[0]));
        for (int i = 0; i < topology.size(); i++) {
            FluidPipeNetwork previous = topology.pipe(i).network();
            if (previous != null) previous.invalidate();
        }
        for (int i = 0; i < topology.size(); i++) topology.pipe(i).membership(network.membership);
        return network;
    }

    private static int chunkIndex(Long2IntOpenHashMap chunks, List<BlockPos> positions, BlockPos pos) {
        long key = ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
        int chunk = chunks.get(key);
        if (chunk < 0) {
            chunk = positions.size();
            chunks.put(key, chunk);
            positions.add(pos);
        }
        return chunk;
    }

    boolean valid() {
        return valid;
    }

    boolean contains(FluidPipeBlockEntity pipe) {
        return topology.indexOf(pipe) >= 0;
    }

    int size() {
        return topology.size();
    }

    FluidPipeBlockEntity pipe(int index) {
        return topology.pipe(index);
    }

    FluidPipeTopology topology() {
        return topology;
    }

    private boolean routing;

    private FluidNetworkTransfer transfer() {
        if (transfer == null) transfer = new FluidNetworkTransfer(level, this);
        return transfer;
    }

    void route(List<FluidNetworkSources.Inlet> sources) {
        routing = true;
        try {
            transfer().route(sources);
        } finally {
            routing = false;
        }
    }

    int push(FluidPipeBlockEntity pipe, Direction face, FluidAmount fluid, FluidAction action) {
        // Endpoint relays can expose a face of this very component.
        if (routing) return 0;
        routing = true;
        try {
            return transfer().push(topology.indexOf(pipe), face, fluid, action);
        } finally {
            routing = false;
        }
    }

    /** Start one routing pass; chunk liveness is checked once per touched chunk per pass. */
    void beginPass() {
        availabilityEpoch++;
    }

    boolean ticking(int pipe) {
        if (!valid) return false;
        if (topology.pipe(pipe).isRemoved()) {
            invalidate();
            return false;
        }
        int chunk = pipeChunks[pipe];
        if (checkedChunks[chunk] == availabilityEpoch) return true;
        if (checkedChunks[chunk] == -availabilityEpoch) return false;
        if (!level.hasChunkAt(chunkPositions[chunk])) {
            invalidate();
            return false;
        }
        boolean ticking = level.shouldTickBlocksAt(chunkPositions[chunk]);
        checkedChunks[chunk] = ticking ? availabilityEpoch : -availabilityEpoch;
        return ticking;
    }

    void invalidate() {
        if (!valid) return;
        valid = false;
        membership.network = null;
    }
}
