package gregtech.content.block.machine;

import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.engine.inventory.BlockContents;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Retained ports must close before item spawns or neighbor notifications can call back into the old machine. */
public final class MachineRemoval {
    private MachineRemoval() {}

    public static <T extends MachineBlockEntity & BlockContents> void drop(
            BlockState state, Level level, BlockPos pos, BlockState next, Class<T> type, Runnable remove) {
        drop(state, level, pos, next, type, null, remove);
    }

    public static <T extends MachineBlockEntity & BlockContents> void drop(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockState next,
            Class<T> type,
            @Nullable Runnable notifyNeighbors,
            Runnable remove) {
        var entity = state.is(next.getBlock()) ? null : level.getBlockEntity(pos);
        if (!type.isInstance(entity)) {
            remove.run();
            return;
        }
        T machine = type.cast(entity);
        if (level.isClientSide) finish(machine::replaced, remove);
        else if (notifyNeighbors == null) finish(machine::replaced, machine::dropContents, remove);
        else finish(machine::replaced, machine::dropContents, notifyNeighbors, remove);
    }

    /** A failing capability listener must not skip drops or native removal. */
    static void finish(Runnable... steps) {
        Throwable failure = null;
        for (var step : steps) {
            try {
                step.run();
            } catch (RuntimeException | Error cause) {
                if (failure == null) failure = cause;
                else if (failure != cause) failure.addSuppressed(cause);
            }
        }
        if (failure instanceof RuntimeException exception) throw exception;
        if (failure instanceof Error error) throw error;
    }
}
