package gregtech.engine.multiblock.tracking;

import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.multiblock.PartBindings;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Applies one evaluation's cells as a per-cell delta: cells whose role is unchanged and whose part
 * still carries this controller's binding are left alone, so a rescan binds and writes nothing.
 */
public final class StructureClaims {
    public enum Result {
        APPLIED,
        UNCHANGED,
        FAILED
    }

    private StructureClaims() {}

    public static Result update(
            BlockEntity controller,
            PartBindings<BlockPos, MultiblockLayout.Role> bindings,
            Map<BlockPos, MultiblockLayout.Role> parts,
            Predicate<BlockPos> canClaim,
            BiConsumer<BlockPos, MultiblockLayout.Role> claim,
            Consumer<BlockPos> release) {
        PartBindings.Outcome outcome =
                bindings.update(parts, canClaim, (pos, role) -> stillBound(controller, pos, role), claim, release);
        if (controller.getLevel() instanceof ServerLevel server)
            WorldStructureClaims.retain(
                    server,
                    controller.getBlockPos(),
                    outcome == PartBindings.Outcome.FAILED ? java.util.Set.of() : parts.keySet());
        return switch (outcome) {
            case APPLIED -> Result.APPLIED;
            case UNCHANGED -> Result.UNCHANGED;
            case FAILED -> Result.FAILED;
        };
    }

    /**
     * Claims every matched port cell, complete or not. The original multipart shell stays bound to its
     * controller while the structure is being built, so a tool click on a placed part still reaches it.
     * {@code plainCells} also binds cells matched by block id, as tank and lightning-rod shells are.
     */
    public static Result bindMatched(
            BlockEntity controller,
            PartBindings<BlockPos, MultiblockLayout.Role> bindings,
            PatternMatch match,
            boolean plainCells,
            Consumer<BlockPos> release) {
        Level level = controller.getLevel();
        if (level == null) return Result.FAILED;
        BlockPos owner = controller.getBlockPos();
        var parts = matchedParts(match, plainCells);
        parts.keySet().removeIf(pos -> available(level, pos, owner) == null);
        return update(
                controller,
                bindings,
                parts,
                pos -> available(level, pos, owner) != null,
                (pos, role) -> ((MultiblockPortBlockEntity) level.getBlockEntity(pos)).bind(owner, role),
                release);
    }

    static Map<BlockPos, MultiblockLayout.Role> matchedParts(PatternMatch match, boolean plainCells) {
        Map<BlockPos, MultiblockLayout.Role> parts = new LinkedHashMap<>();
        for (var fixed : match.fixedCells()) addPart(parts, fixed.pos(), fixed.cell(), plainCells);
        for (var placed : match.repeatPlaced()) addPart(parts, placed.pos(), placed.cell(), plainCells);
        return parts;
    }

    private static void addPart(
            Map<BlockPos, MultiblockLayout.Role> parts,
            BlockPos pos,
            LargeMachineLayouts.Cell cell,
            boolean plainCells) {
        if (cell.role() == MultiblockLayout.Role.AIR || (cell.plainBlock() && !plainCells)) return;
        parts.put(pos, cell.role());
    }

    static MultiblockPortBlockEntity available(Level level, BlockPos pos, BlockPos owner) {
        return level.hasChunkAt(pos)
                        && level.getBlockEntity(pos) instanceof MultiblockPortBlockEntity port
                        && !port.isRemoved()
                        && port.canBind(owner)
                ? port
                : null;
    }

    public static void cleared(BlockEntity controller) {
        if (controller.getLevel() instanceof ServerLevel server)
            WorldStructureClaims.releaseController(server, controller.getBlockPos());
    }

    /** The part entity can be recreated by a chunk reload; its derived cache must agree too. */
    private static boolean stillBound(BlockEntity controller, BlockPos pos, MultiblockLayout.Role role) {
        Level level = controller.getLevel();
        if (level == null) return false;
        return level.getBlockEntity(pos) instanceof MultiblockPortBlockEntity port
                && port.hasBindingCache(controller.getBlockPos(), role);
    }
}
