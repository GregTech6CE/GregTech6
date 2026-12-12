package gregtech.engine.transport;

import java.util.ArrayDeque;
import java.util.Deque;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;

/**
 * Thread-scoped clicked face for connector {@code BlockItem#place} calls.
 *
 * <p>Replaces mutable singleton {@code Block} fields so integrated-server client and server threads
 * cannot clobber each other, and a failed or throwing placement always pops its frame.</p>
 */
public final class PlacementClickContext {
    private static final ThreadLocal<Deque<Entry>> STACK = new ThreadLocal<>();

    private PlacementClickContext() {}

    public static Scope open(BlockPlaceContext context) {
        return open(context.getLevel(), context.getClickedPos(), context.getClickedFace());
    }

    public static Scope open(LevelAccessor level, BlockPos pos, Direction clickedFace) {
        Deque<Entry> deque = STACK.get();
        if (deque == null) {
            deque = new ArrayDeque<>(2);
            STACK.set(deque);
        }
        Entry entry = new Entry(level, pos.immutable(), clickedFace);
        deque.push(entry);
        Deque<Entry> target = deque;
        return () -> {
            if (!target.isEmpty() && target.peek() == entry) {
                target.pop();
            } else {
                target.removeFirstOccurrence(entry);
            }
            if (target.isEmpty()) STACK.remove();
        };
    }

    public static boolean isPlacing(LevelAccessor level, BlockPos pos) {
        Deque<Entry> deque = STACK.get();
        Entry entry = deque == null ? null : deque.peek();
        return entry != null && entry.level == level && entry.pos.equals(pos);
    }

    public static @Nullable Direction clickedFace(LevelAccessor level, BlockPos pos) {
        Deque<Entry> deque = STACK.get();
        Entry entry = deque == null ? null : deque.peek();
        return entry != null && entry.level == level && entry.pos.equals(pos) ? entry.clickedFace : null;
    }

    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }

    private record Entry(LevelAccessor level, BlockPos pos, Direction clickedFace) {}
}
