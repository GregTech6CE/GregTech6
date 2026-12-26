/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * MultiTileEntityCryoDistillationTower / original controller17111. */
package gregtech.content.blockentity.machine;

import gregtech.engine.machine.BasicMachineSpec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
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

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        // Preserve old fluids verbatim. The former HU buffer is not cold energy or a consumed recipe.
        if (!tag.contains("gt.tanks_input0") && tag.contains("gt.input")) {
            tag = tag.copy();
            tag.put("gt.tanks_input0", tag.getCompound("gt.input").copy());
            for (int i = 0; i < 3; i++)
                if (tag.contains("gt.output" + i))
                    tag.put(
                            "gt.tanks_output" + i,
                            tag.getCompound("gt.output" + i).copy());
            tag.remove("gt.heat");
            tag.remove("gt.progress");
            tag.remove("gt.max_progress");
        }
        super.readMachine(tag, lookup);
    }
}
