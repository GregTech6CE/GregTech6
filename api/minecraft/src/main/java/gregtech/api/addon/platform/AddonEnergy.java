package gregtech.api.addon.platform;

import gregtech.api.addon.platform.internal.AddonPlatform;
import gregtech.api.energy.EnergyType;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

/**
 * Once the platform is bound, both operations return zero for a custom or missing energy type.
 * For built-in types, native blocks use their own transfer entry points and addon endpoints use
 * the default packet rules. A null side is an unsided call, not a wildcard energy type.
 */
public final class AddonEnergy {
    private AddonEnergy() {}

    public static long inject(EnergyBlock block, EnergyType energy, @Nullable Direction side, long size, long amount,
                              boolean execute) {
        return AddonPlatform.get().inject(block, energy, side, size, amount, execute);
    }

    public static long extract(EnergyBlock block, EnergyType energy, @Nullable Direction side, long size, long amount,
                               boolean execute) {
        return AddonPlatform.get().extract(block, energy, side, size, amount, execute);
    }
}
