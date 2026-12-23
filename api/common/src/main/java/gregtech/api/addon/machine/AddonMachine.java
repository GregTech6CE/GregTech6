package gregtech.api.addon.machine;

import gregtech.api.machine.MachineCasing;

/** A recipe machine or a fuel generator. */
public interface AddonMachine {
    MachineCasing casing();

    /** Bind a required structure explicitly. */
    default MultiblockMachine withStructure(gregtech.api.multiblock.StructureLayout structure) {
        return new MultiblockMachine(this, structure);
    }
}
