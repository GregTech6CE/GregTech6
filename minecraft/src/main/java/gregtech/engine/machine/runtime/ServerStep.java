package gregtech.engine.machine.runtime;

import net.minecraft.server.level.ServerLevel;

/** Explicit server work of the host. Bind a method reference once; parts are never ticked implicitly. */
@FunctionalInterface
public interface ServerStep {
    /** Runs on the server thread. Recheck liveness before further writes after destructive callbacks. */
    void run(ServerLevel level);
}
