package gregtech.api.platform.machine;

import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

/** Resolves an external protocol by world face. */
@FunctionalInterface
public interface SidedPort<A> {
    /**
     * Return null for denied faces. A null face is a separate, unsided request, not trusted access.
     * Cached views must recheck {@link PartContext#canMutate()} and permissions on every write.
     */
    @Nullable A view(@Nullable Direction worldFace);
}
