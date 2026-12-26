package gregtech.api.platform.machine;

import gregtech.api.addon.platform.internal.AddonPlatform;
import gregtech.api.internal.AddonNames;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Entry point for experimental, host-driven machine composition. No global machine registry is created. */
public final class Machines {
    private Machines() {}

    /**
     * Creates an empty runtime for one real block entity, without accessing its world or invoking callbacks.
     * Keep it private to the host. Assemble during construction and call {@link MachineRuntime#seal()}
     * in the outermost factory. The host supplies all native lifecycle, capability and ticker wiring.
     *
     * @throws IllegalStateException if GregTech has not installed the platform services
     */
    public static MachineRuntime open(BlockEntity owner, MachineEffects effects) {
        return AddonPlatform.get().openMachine(owner, effects);
    }

    static void checkKey(String id, Class<?> type) {
        checkId(id);
        if (type.isPrimitive())
            throw new IllegalArgumentException("Machine key " + id + " requires a reference type, got " + type);
    }

    static void checkId(String id) {
        int colon = id.indexOf(':');
        if (colon < 1 || !AddonNames.matches(AddonNames.RESOURCE_NAMESPACE, id.substring(0, colon))
                || !AddonNames.matches(AddonNames.RESOURCE_PATH, id.substring(colon + 1)))
            throw new IllegalArgumentException("Invalid machine key: " + id);
    }
}
