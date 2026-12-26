/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * MultiTileEntityCryoDistillationTower / original controller17111. */
package gregtech.content.blockentity.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Original cold-energy tower: full80-part structure, real recipes and species-based rear outlets. */
public class CryoDistillationControllerBlockEntity extends DistillationTowerControllerBlockEntity {
    public CryoDistillationControllerBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.CRYO_DISTILLATION.get(), pos, state);
        setSpec(gregtech.content.block.machine.CryoDistillationControllerBlock.makeSpec());
    }

    @Override
    protected boolean cryogenic() {
        return true;
    }
}
