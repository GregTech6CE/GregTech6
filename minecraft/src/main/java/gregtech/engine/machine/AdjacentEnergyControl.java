/* Copyright (c) 2019 Gregorius Techneticies; GregTech-6 Team.
 * LGPL-3.0-or-later. Adapted from ITileEntityAdjacentOnOff and BasicMachine source requests. */
package gregtech.engine.machine;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A source-specific adjacent request, distinct from exposing a generic manual machine switch. */
public interface AdjacentEnergyControl {
    boolean setAdjacentEnabled(boolean enabled);

    interface Provider {
        /** Null means the source does not implement the original adjacent switch contract. */
        AdjacentEnergyControl adjacentEnergyControl();
    }

    static boolean update(BlockEntity source, EnergyType type, Direction outputFace, boolean enabled) {
        if (source == null
                || source.isRemoved()
                || !(source instanceof Provider provider)
                || !(source instanceof EnergyBlock energy)
                || !energy.isEnergyEmittingTo(type, outputFace, true)) return false;
        var control = provider.adjacentEnergyControl();
        if (control == null) return false;
        control.setAdjacentEnabled(enabled);
        return true;
    }
}
