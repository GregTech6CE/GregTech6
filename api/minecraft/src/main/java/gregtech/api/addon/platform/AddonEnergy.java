package gregtech.api.addon.platform;

import gregtech.api.addon.platform.internal.AddonPlatform;
import gregtech.api.energy.EnergyType;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

/** Default packet gate for addon endpoints. For native blocks this dispatches to their own transfer entry point. */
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
