package gregtech.content.blockentity.machine;

import gregtech.content.multiblock.OriginalMultiblockOutputRules;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.MachineAutoIO.Routes;
import gregtech.engine.machine.MachineToolSettings.Transfer;
import gregtech.engine.multiblock.StructureOutputs;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 17101: heat-only base, bottom item/fluid IO, upper fluid outputs. */
public class DistillationTowerControllerBlockEntity extends LargeRecipeMachineBlockEntity {
    public DistillationTowerControllerBlockEntity(
            BlockEntityType<?> type, BlockPos pos, BlockState state, BasicMachineSpec spec) {
        super(type, pos, state, spec);
        routes = routes.withOutputs(
                ioPorts.structureOutput(autoIO.face(
                        Transfer.ITEM_OUTPUT,
                        side -> StructureOutputs.items(
                                this, OriginalMultiblockOutputRules.TOWER_ITEMS, inventory(), inputSlots()))),
                Routes.NONE);
    }

    protected boolean cryogenic() {
        return false;
    }

    @Override
    protected void pushEarlyFluids() {
        // Source onTick2 outputs fluids before doWork, even without energy or while stopped.
        if (faceConfig().fluidAutoOutput() < 0 || !automaticTransferEnabled(Transfer.FLUID_OUTPUT)) return;
        var tanks = getTanksOutput();
        for (int index = 0; index < tanks.length; index++) {
            var tank = tanks[index];
            var offer = tank.getFluid();
            if (offer.isEmpty()) continue;
            if (!canMutate()) return;
            var entry = gregtech.content.registry.GTFluids.entryForFluid(offer.fluid());
            String name = entry == null
                    ? net.minecraft.core.registries.BuiltInRegistries.FLUID
                            .getKey(offer.fluid())
                            .getPath()
                    : entry.registryName();
            StructureOutputs.fluid(
                    this,
                    OriginalMultiblockOutputRules.towerFluid(cryogenic(), name),
                    getTanksInput().length + index,
                    tank,
                    Integer.MAX_VALUE);
        }
    }
}
