/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * MultiTileEntityCryoDistillationTower / original controller17111. */
package gregtech.content.blockentity.machine;

import gregtech.engine.machine.BasicMachineSpec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Original cold-energy tower: full80-part structure, real recipes and species-based rear outlets. */
public class CryoDistillationControllerBlockEntity extends DistillationTowerControllerBlockEntity {
    public CryoDistillationControllerBlockEntity(
            BlockEntityType<?> type, BlockPos pos, BlockState state, BasicMachineSpec spec) {
        super(type, pos, state, spec);
    }

    @Override
    protected boolean cryogenic() {
        return true;
    }
}
