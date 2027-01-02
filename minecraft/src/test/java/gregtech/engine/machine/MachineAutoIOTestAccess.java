package gregtech.engine.machine;

import gregtech.engine.machine.MachineToolSettings.Transfer;
import java.util.function.IntSupplier;
import java.util.function.Predicate;

/** Test bridge to package-private seams in {@code gregtech.engine.machine}. */
public final class MachineAutoIOTestAccess {
    private MachineAutoIOTestAccess() {}

    public interface Peers extends MachineAutoIO.Peers {}

    public static MachineAutoIO create(MachinePorts ports, Predicate<Transfer> enabled, Peers peers) {
        return new MachineAutoIO(ports, enabled, peers);
    }

    public static int pushStructure(MachineTanks tanks, int limit, IntSupplier transfer) {
        return tanks.pushStructure(limit, transfer);
    }
}
