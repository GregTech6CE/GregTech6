package gregtech.api.contracts;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.platform.machine.MachineControl;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/** Compiled against the two API jars, without a GT host, service binding or game bootstrap. */
class MachineConsumerTest {
    private static final class Switch implements MachineControl {
        private boolean enabled;

        @Override public boolean enabled() { return enabled; }
        @Override public boolean setEnabled(boolean enabled) {
            this.enabled = enabled;
            return enabled;
        }
        @Override public boolean running() { return enabled; }
        @Override public boolean active() { return false; }
        @Override public boolean supportsProgress() { return false; }
        @Override public long progress() { return 0; }
        @Override public long progressMax() { return 0; }
    }

    @Test
    void controlsAreOptionalPerFaceAndNeedNoHostBinding() {
        var control = new Switch();
        MachineControl.Provider provider = face -> face == Direction.NORTH ? control : null;
        assertNull(provider.machineControl(Direction.SOUTH));
        var front = provider.machineControl(Direction.NORTH);
        assertSame(control, front);
        assertTrue(front.available() && front.supportsSwitch());
        assertFalse(front.supportsProgress() || front.supportsMode());
        front.setEnabled(true);
        assertTrue(control.running());
        assertFalse(front.active());
    }
}
