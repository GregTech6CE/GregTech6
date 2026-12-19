package gregtech.content.multiblock;

import gregtech.content.block.stone.GTStoneBlock;
import gregtech.content.block.stone.StoneVariant;
import gregtech.content.blockentity.machine.VonDaGraaggControllerBlockEntity;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** NeoForge 1.21 / Forge 1.20 equivalent of GT6's MOB_SPAWN_INHIBITORS list. */
public final class VonDaGraaggSpawnInhibitor {
    private static final WeakHashMap<ServerLevel, Set<BlockPos>> ACTIVE = new WeakHashMap<>();

    private VonDaGraaggSpawnInhibitor() {}

    public static void register(ServerLevel level, BlockPos pos) {
        ACTIVE.computeIfAbsent(level, ignored -> new HashSet<>()).add(pos.immutable());
    }

    public static void unregister(ServerLevel level, BlockPos pos) {
        Set<BlockPos> positions = ACTIVE.get(level);
        if (positions != null) positions.remove(pos);
    }

    /** GT6 checks a square horizontal range and exempts mossy cobblestone within ±5 blocks. */
    public static boolean inhibits(ServerLevel level, BlockPos controller, int range, BlockPos spawn) {
        if (!VonDaGraaggRules.within(spawn.getX() - controller.getX(), spawn.getZ() - controller.getZ(), range))
            return false;
        for (int dy = -5; dy <= 5; dy++) {
            BlockPos nearby = spawn.offset(0, dy, 0);
            if (level.isInWorldBounds(nearby)) {
                var state = level.getBlockState(nearby);
                if (state.is(Blocks.MOSSY_COBBLESTONE)
                        || state.getBlock() instanceof GTStoneBlock gtStone
                                && gtStone.variant() == StoneVariant.COBBLE_MOSSY) return false;
            }
        }
        return true;
    }

    public static boolean inhibitsSpawn(ServerLevel level, double x, double y, double z) {
        Set<BlockPos> positions = ACTIVE.get(level);
        if (positions == null || positions.isEmpty()) return false;
        BlockPos spawn = BlockPos.containing(x, y, z);
        for (BlockPos controller : positions) {
            if (!level.hasChunkAt(controller)) continue;
            if (level.getBlockEntity(controller) instanceof VonDaGraaggControllerBlockEntity machine
                    && inhibits(level, controller, machine.currentRange(), spawn)) {
                return true;
            }
        }
        return false;
    }
}
