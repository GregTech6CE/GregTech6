package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.content.data.*;
import gregtech.content.registry.*;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.multiblock.*;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureDefinition;
import gregtech.engine.multiblock.tracking.StructureLink;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 implosion: 25 dense tungstensteel walls, one air cell, timed explosive recipes. */
public class ImplosionCompressorControllerBlockEntity extends BasicMachineBlockEntity
        implements MultiblockPortOwner, gregtech.engine.multiblock.tracking.TrackedMultiblock {
    private final StructureLink structure = new StructureLink(this);
    private final StructureDefinition.Declarative definition =
            gregtech.engine.multiblock.tracking.FixedStructures.declarative(this, this::structureCells, List.of());
    public static final MultiblockLayout LAYOUT =
            MultiblockLayout.fromShared(gregtech.content.multiblock.SharedImplosionStructure.LAYOUT);

    public ImplosionCompressorControllerBlockEntity(
            net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        setSpec(gregtech.content.machine.BasicMachineDefinitions.from(
                gregtech.content.multiblock.OriginalMultiblockMachineParameters.implosionCompressor()));
    }

    public static void serverTick(
            Level level, BlockPos pos, BlockState state, ImplosionCompressorControllerBlockEntity machine) {
        BasicMachineBlockEntity.serverTick(level, pos, state, machine);
    }

    private boolean structureFormed;

    @Override
    protected boolean structureOk() {
        return structureFormed;
    }

    @Override
    public void structureFormedChanged(boolean formed) {
        structureFormed = formed;
    }

    public StructureDefinition.Declarative createStructureDefinition() {
        return definition;
    }

    private List<gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell> structureCells(Direction front) {
        var cells = new ArrayList<gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell>(
                LAYOUT.cells().size());
        for (var cell : LAYOUT.cells()) {
            int part = cell.role() == MultiblockLayout.Role.AIR ? 0 : 18023;
            var spec = new gregtech.content.multiblock.LargeMachineLayouts.Cell(
                    cell.right(), cell.up(), cell.back(), part, cell.role());
            var offset = spec.at(BlockPos.ZERO, front);
            cells.add(new gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell(
                    offset.getX(), offset.getY(), offset.getZ(), spec));
        }
        return cells;
    }

    @Override
    public boolean applyStructure(PatternMatch match) {
        return structure.bind(match, StructureDefinition.ClaimPolicy.ATOMIC);
    }

    @Override
    public void applyIncompleteStructure(PatternMatch match) {
        structure.bindForTools(match);
    }

    @Override
    public void releaseStructureClaims() {
        structure.releaseClaims();
    }

    @Override
    public void onStructureBroken() {
        structure.broken();
    }

    @Override
    public boolean isStructureOk() {
        return structure.formed();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        structure.attach();
    }

    @Override
    public void onChunkUnloaded() {
        structure.unload();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        structure.remove();
        super.setRemoved();
    }

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        return null;
    }

    @Override
    public GTItemHandler portItems(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.ITEM_IO
                ? gregtech.bridge.capability.BlockCapabilities.itemHandler(this, null)
                : null;
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, Direction side, boolean theoretical) {
        return false;
    }
}
