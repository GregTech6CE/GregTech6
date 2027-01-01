package gregtech.engine.multiblock.tracking;

import gregtech.content.multiblock.ControllerStructureLayouts;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Formed state carried in the block-entity update tag and nowhere in the saved chunk. */
public final class ClientFormedSync {
    public static final String KEY = "gt.formed_sync";
    private static final String LAYERS = "gt.formed_layers";
    private static final Map<BlockEntity, Formed> CLIENT = new WeakHashMap<>();

    // Keep offsets only: compiled matchers may capture the weak key's controller and world.
    private static final class Formed {
        final int[] layers;
        Direction front;
        long version;
        Set<BlockPos> offsets;

        Formed(int[] layers) {
            this.layers = layers;
        }
    }

    private ClientFormedSync() {}

    public static boolean get(BlockEntity entity) {
        return CLIENT.containsKey(entity);
    }

    static StructurePlan.Location locate(TrackedMultiblock machine, BlockPos pos) {
        var entity = machine.trackedEntity();
        var formed = CLIENT.get(entity);
        if (formed == null) return StructurePlan.Location.UNFORMED;
        var front = LayoutStructures.facing(entity);
        var version = ControllerStructureLayouts.version();
        if (formed.front != front || formed.version != version) {
            var offsets = new HashSet<BlockPos>();
            offsets.add(BlockPos.ZERO);
            for (var cell : StructurePlan.matched(StructurePlan.compile(machine), formed.layers))
                offsets.add(cell.offset());
            formed.offsets = offsets;
            formed.front = front;
            formed.version = version;
        }
        return formed.offsets.contains(pos.subtract(entity.getBlockPos()))
                ? StructurePlan.Location.INSIDE
                : StructurePlan.Location.OUTSIDE;
    }

    public static void write(BlockEntity entity, CompoundTag tag) {
        if (!(entity instanceof TrackedMultiblock)) return;
        Level level = entity.getLevel();
        if (level != null && level.isClientSide) return;
        StructureTracker tracker = StructureTracking.tracker(entity);
        boolean formed = tracker != null && tracker.formed();
        tag.putBoolean(KEY, formed);
        int[] layers = formed ? tracker.matchedLayers() : null;
        if (layers != null && layers.length > 0) tag.putIntArray(LAYERS, layers);
    }

    public static void read(BlockEntity entity, CompoundTag tag) {
        if (tag == null || !tag.contains(KEY)) return;
        if (!tag.getBoolean(KEY)) {
            CLIENT.remove(entity);
            return;
        }
        var layers = tag.getIntArray(LAYERS);
        var previous = CLIENT.get(entity);
        if (previous == null || !Arrays.equals(previous.layers, layers)) CLIENT.put(entity, new Formed(layers));
    }

    /** Pushes the update packet without marking the chunk for save. */
    public static void send(BlockEntity entity) {
        Level level = entity.getLevel();
        if (level == null || level.isClientSide) return;
        BlockState state = entity.getBlockState();
        level.sendBlockUpdated(entity.getBlockPos(), state, state, Block.UPDATE_CLIENTS);
    }
}
