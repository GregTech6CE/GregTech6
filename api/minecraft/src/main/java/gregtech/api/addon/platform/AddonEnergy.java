package gregtech.api.addon.platform;

import gregtech.api.addon.platform.internal.AddonPlatform;
import gregtech.api.energy.EnergyType;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

/** GregTech's packet gate for an {@link EnergyBlock}. Cables call the block; the block calls this for the default rule. */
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
