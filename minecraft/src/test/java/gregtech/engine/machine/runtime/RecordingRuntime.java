package gregtech.engine.machine.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Real runtime with no world effects. */
final class RecordingRuntime extends DefaultMachineRuntime {
    final List<Set<Change>> changes = new ArrayList<>();
    private int notices;

    RecordingRuntime(BlockEntity owner) {
        super(owner);
    }

    @Override
    protected void flushChanges(Set<Change> batch) {
        changes.add(batch);
    }

    @Override
    protected void invalidatePorts() {
        notices++;
    }

    @Override
    protected void detached(ServerLevel level) {
        notices++;
    }

    void clearNotices() {
        changes.clear();
        notices = 0;
    }

    void assertSilent() {
        assertTrue(changes.isEmpty());
        assertEquals(0, notices);
    }
}
