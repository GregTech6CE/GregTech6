package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.LinkedPart;
import gregtech.api.platform.machine.PartKey;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.GregTechTags;
import gregtech.content.registry.*;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Original five solid layers plus rod pillar; a strike stores 18000 packets of 32768 EU. */
public class LightningRodControllerBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                CoverDrops.Machine,
                gregtech.engine.multiblock.MultiblockPortOwner,
                TrackedMultiblock {
    public static final long PACKET = gregtech.engine.multiblock.AdvancedControllerRules.LIGHTNING_PACKET,
            ENERGY_CAPACITY = gregtech.engine.multiblock.AdvancedControllerRules.LIGHTNING_CAPACITY;
    private static final Set<LightningRodControllerBlockEntity> LOADED = Collections.newSetFromMap(new WeakHashMap<>());
    private static final PartKey<LinkedPart> STORM_INDEX = new PartKey<>("gt6ce:storm_index", LinkedPart.class);
    private final StructureLink structure = installStructure(this);
    private long energy;
    private int rodLength;

    public LightningRodControllerBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.LIGHTNING_ROD.get(), pos, state, StateFormat.FLAT);
        parts.add(STORM_INDEX, context -> new LinkedPart() {
            @Override
            public void attach() {
                if (level instanceof ServerLevel) LOADED.add(LightningRodControllerBlockEntity.this);
            }

            @Override
            public void detach(DetachReason reason) {
                if (level instanceof ServerLevel) LOADED.remove(LightningRodControllerBlockEntity.this);
            }
        });
    }

    public gregtech.engine.multiblock.tracking.StructureDefinition.Declarative createStructureDefinition() {
        return gregtech.content.multiblock.SpecialStructures.lightning(this);
    }

    @Override
    public boolean applyStructure(PatternMatch match) {
        rodLength = match.counts().getOrDefault("rod", 0);
        // Unlike tank walls, a matching rod is valid even if there is no port entity to claim.
        structure.bindForToolsIncludingPlain(match);
        return true;
    }

    /** Wall and rod cells stay bound while the rod is incomplete so a wand click on a part keeps building. */
    @Override
    public void applyIncompleteStructure(PatternMatch match) {
        structure.bindForToolsIncludingPlain(match);
    }

    @Override
    public void releaseStructureClaims() {
        rodLength = 0;
        structure.releaseClaims();
    }

    /** The shell carries no fluid; stored EU leaves through the controller's bottom face. */
    @Override
    public GTFluidHandler portFluids(gregtech.engine.multiblock.MultiblockLayout.Role role) {
        return null;
    }

    @Override
    public boolean isStructureOk() {
        return structure.formed();
    }

    /** Called by the weather roll; also a deterministic seam for structure/energy regression tests. */
    public boolean captureStrike() {
        if (level == null
                || level.isClientSide
                || energy >= PACKET
                || !isStructureOk()
                || rodLength == 0
                || worldPosition.getY() + rodLength < 100) return false;
        var tip = worldPosition.above(4 + rodLength);
        if (!level.canSeeSky(tip.above())) return false;
        energy = ENERGY_CAPACITY;
        setChanged();
        var lightning = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(level);
        if (lightning != null) {
            lightning.moveTo(tip.getX() + .5, tip.getY(), tip.getZ() + .5);
            lightning.setVisualOnly(true);
            level.addFreshEntity(lightning);
        }
        return true;
    }

    @Override
    protected void tickServer(ServerLevel level) {
        if (!isStructureOk()) {
            if (energy != 0) {
                energy = 0;
                setChanged();
            }
            return;
        }
        if (energy >= PACKET) {
            long sent = gregtech.engine.multiblock.StructureOutputs.energy(
                    this,
                    gregtech.content.multiblock.OriginalMultiblockOutputRules.LIGHTNING_ENERGY,
                    GregTechTags.Energy.EU,
                    PACKET,
                    Math.min(16, energy / PACKET));
            energy -= gregtech.engine.multiblock.AdvancedControllerRules.lightningDrain(energy, sent);
            setChanged();
            return;
        }
        if (rodLength > 0
                && level.random.nextInt(1000000) < Math.min(100, rodLength)
                && (level.isThundering() || level.isRaining() && level.random.nextInt(10) == 0)) {
            int neighbors = 1;
            for (var rod : LOADED)
                if (rod != this
                        && !rod.isRemoved()
                        && rod.level == level
                        && rod.rodLength > 0
                        && Math.abs(rod.worldPosition.getX() - worldPosition.getX()) < 256
                        && Math.abs(rod.worldPosition.getZ() - worldPosition.getZ()) < 256) neighbors++;
            if (level.random.nextInt(neighbors) == 0) captureStrike();
        }
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return emitting && type == GregTechTags.Energy.EU;
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(Direction side) {
        return List.of(GregTechTags.Energy.EU);
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
        return type == GregTechTags.Energy.EU
                && (side == null || side == Direction.DOWN)
                && (theoretical || isStructureOk());
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.EU ? PACKET : 0;
    }

    @Override
    public long getEnergyOffered(EnergyType type, Direction side, long size) {
        return size == PACKET && isEnergyEmittingTo(type, side, false) ? Math.min(16, energy / size) : 0;
    }

    @Override
    public long doExtract(EnergyType type, Direction side, long size, long amount, boolean execute) {
        long packets = Math.max(0, Math.min(amount, getEnergyOffered(type, side, size)));
        if (execute && packets > 0) {
            energy -= packets * size;
            setChanged();
        }
        return packets;
    }

    @Override
    public long getEnergyStored(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.EU ? energy : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.EU ? ENERGY_CAPACITY : 0;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putLong("gt.energy", energy);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        energy = Math.max(0, Math.min(ENERGY_CAPACITY, tag.getLong("gt.energy")));
    }

    public void restorePersistentState(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        loadFromTag(tag, lookup);
    }
}
