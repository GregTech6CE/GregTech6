package gregtech.event;

import gregtech.content.block.machine.VesselInnerFaces;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Piston, placement and fluid events that would otherwise put a block, a fluid or a flame into the
 * hollow of a formed large crucible. The vessel's two cavity layers must stay air for the structure
 * to hold, so every path that bypasses the block's own use handlers is closed here instead.
 */
public final class LargeCrucibleCavityEvents {
    private LargeCrucibleCavityEvents() {}

    public static boolean blocksPistonMove(
            LevelAccessor accessor,
            boolean extending,
            BlockPos faceOffsetPos,
            Direction direction,
            Supplier<PistonStructureResolver> structureHelper) {
        if (!(accessor instanceof Level level)) return false;
        // The piston head itself, and a pushed block, may not enter a cavity layer.
        if (extending && VesselInnerFaces.isFormedLargeCrucibleCavity(level, faceOffsetPos)) {
            return true;
        }
        PistonStructureResolver resolver = structureHelper.get();
        if (resolver == null || !resolver.resolve()) return false;
        Direction moveDir = extending ? direction : direction.getOpposite();
        for (BlockPos pos : resolver.getToPush()) {
            if (VesselInnerFaces.isFormedLargeCrucibleCavity(level, pos.relative(moveDir))) {
                return true;
            }
        }
        return false;
    }

    public static boolean blocksEntityPlace(BlockGetter level, BlockPos pos, BlockState placedBlock) {
        // The level of these events is already a BlockGetter, so the cavity lookup needs no cast.
        return !placedBlock.isAir() && VesselInnerFaces.isFormedLargeCrucibleCavity(level, pos);
    }

    public static boolean blocksFluidPlace(BlockGetter level, BlockPos pos, BlockState newState) {
        return !newState.isAir() && VesselInnerFaces.isFormedLargeCrucibleCavity(level, pos);
    }
}
