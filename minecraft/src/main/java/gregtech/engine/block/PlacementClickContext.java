package gregtech.engine.block;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/**
 * Thread-scoped placement context tracking the active {@code BlockItem#place} call on the current
 * thread so connector blocks can read the clicked face without mutable singleton fields.
 */
public final class PlacementClickContext {
    public record Entry(
            @Nullable Object owner,
            @Nullable Object token,
            @Nullable LevelAccessor level,
            @Nullable BlockPos pos,
            @Nullable Direction clickedFace,
            @Nullable Block placedBlock) {
        boolean matches(@Nullable LevelAccessor candidateLevel, @Nullable BlockPos candidatePos) {
            return level == candidateLevel && Objects.equals(pos, candidatePos);
        }

        boolean sameInvocation(@Nullable Object candidateOwner, @Nullable Object candidateToken) {
            return owner == candidateOwner && token == candidateToken;
        }

        public @Nullable Level asLevel() {
            return level instanceof Level l ? l : null;
        }
    }

    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }

    private static final ThreadLocal<Deque<Entry>> STACK = new ThreadLocal<>();

    private PlacementClickContext() {}

    public static Scope open(
            @Nullable Object owner,
            @Nullable Object token,
            @Nullable LevelAccessor level,
            @Nullable BlockPos pos,
            @Nullable Direction clickedFace) {
        push(owner, token, level, pos, clickedFace);
        return new Scope() {
            private boolean closed;

            @Override
            public void close() {
                if (closed) return;
                closed = true;
                pop();
            }
        };
    }

    private static void push(
            @Nullable Object owner,
            @Nullable Object token,
            @Nullable LevelAccessor level,
            @Nullable BlockPos pos,
            @Nullable Direction clickedFace) {
        Deque<Entry> deque = STACK.get();
        if (deque == null) {
            deque = new ArrayDeque<>(2);
            STACK.set(deque);
        }
        deque.push(new Entry(owner, token, level, pos == null ? null : pos.immutable(), clickedFace, null));
    }

    public static void updateTop(
            @Nullable Object owner,
            @Nullable LevelAccessor level,
            @Nullable BlockPos pos,
            @Nullable Direction clickedFace,
            @Nullable Block placedBlock) {
        Deque<Entry> deque = STACK.get();
        if (deque == null || deque.isEmpty()) return;
        Entry previous = deque.peek();
        if (previous.owner() != owner) return;
        deque.pop();
        deque.push(new Entry(
                previous.owner(),
                previous.token(),
                level,
                pos == null ? null : pos.immutable(),
                clickedFace,
                placedBlock));
    }

    private static void pop() {
        Deque<Entry> deque = STACK.get();
        if (deque == null) return;
        if (!deque.isEmpty()) deque.pop();
        if (deque.isEmpty()) STACK.remove();
    }

    public static @Nullable Entry currentFor(@Nullable Object owner, @Nullable Object token) {
        Deque<Entry> deque = STACK.get();
        if (deque == null || deque.isEmpty()) return null;
        Entry entry = deque.peek();
        return entry.sameInvocation(owner, token) ? entry : null;
    }

    public static boolean isExecuting(@Nullable Object owner, @Nullable Object token) {
        return currentFor(owner, token) != null;
    }

    static boolean hasActiveEntry() {
        Deque<Entry> deque = STACK.get();
        return deque != null && !deque.isEmpty();
    }

    public static boolean isPlacing(@Nullable LevelAccessor level, @Nullable BlockPos pos) {
        Deque<Entry> deque = STACK.get();
        if (deque == null || deque.isEmpty()) return false;
        return deque.peek().matches(level, pos);
    }

    public static @Nullable Direction clickedFace(@Nullable LevelAccessor level, @Nullable BlockPos pos) {
        Deque<Entry> deque = STACK.get();
        if (deque == null || deque.isEmpty()) return null;
        Entry entry = deque.peek();
        return entry.matches(level, pos) ? entry.clickedFace() : null;
    }
}
