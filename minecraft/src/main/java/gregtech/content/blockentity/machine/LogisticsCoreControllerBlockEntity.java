package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.content.block.machine.LogisticsCoreControllerBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.GregTechTags;
import gregtech.content.logistics.LogisticsCoreLayout;
import gregtech.content.logistics.LogisticsCoreLayout.Counts;
import gregtech.content.logistics.LogisticsCoreStructure;
import gregtech.content.logistics.LogisticsCoverHost;
import gregtech.content.logistics.LogisticsCoverType;
import gregtech.content.logistics.LogisticsCovers;
import gregtech.content.logistics.LogisticsCpuDisplay;
import gregtech.content.logistics.LogisticsHost;
import gregtech.content.logistics.LogisticsNetwork;
import gregtech.content.logistics.LogisticsRoutingPass;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.EnergyView;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.multiblock.MultiblockPortOwner;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureDefinition.ClaimPolicy;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 Logistics Core structure, EU input, network discovery and private 108-slot buffers. */
public final class LogisticsCoreControllerBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy.Receiver,
                WithMachineEnergy.Capacitor,
                CoverDrops.Machine,
                MultiblockPortOwner,
                LogisticsCoverHost,
                BlockContents,
                TrackedMultiblock {
    public static final int BUFFER_SLOTS = LogisticsCoreLayout.MAX_STORAGE_CPU_COUNT;
    public static final int TANK_CAPACITY = 16_000;
    private final StructureLink structure = installStructure(this);
    private final GTItemStackHandler items = new GTItemStackHandler(BUFFER_SLOTS) {

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private final FluidTankGT[] tanks = makeTanks();
    private final LogisticsCovers covers = new LogisticsCovers(this, this);
    private Counts processors;
    private LogisticsNetwork.Snapshot network = LogisticsNetwork.Snapshot.empty();

    /** Usage at the latest one-second gate; an unpowered pass resets it. */
    private LogisticsCpuDisplay.Usage usedProcessors = LogisticsCpuDisplay.Usage.ZERO;

    private final EnergyBuffer energy = new EnergyBuffer(context);
    private boolean routing;

    private FluidTankGT[] makeTanks() {
        var result = new FluidTankGT[BUFFER_SLOTS];
        for (int i = 0; i < result.length; i++)
            result[i] = new FluidTankGT(TANK_CAPACITY).setOnChanged(this::setChanged);
        return result;
    }

    public LogisticsCoreControllerBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.LOGISTICS_CORE.get(), pos, state, StateFormat.FLAT);
    }

    public gregtech.engine.multiblock.tracking.StructureDefinition.Declarative createStructureDefinition() {
        return gregtech.content.multiblock.SpecialStructures.logistics(this);
    }

    @Override
    public boolean applyStructure(PatternMatch match) {
        int logic = 0, control = 0, storage = 0, conversion = 0;
        for (var cell : match.fixedCells()) {
            if (cell.cell().role() != MultiblockLayout.Role.CASING) continue;
            var contribution = LogisticsCoreLayout.contribution(cell.cell().part());
            if (contribution == null) continue;
            logic += contribution.logic();
            control += contribution.control();
            storage += contribution.storage();
            conversion += contribution.conversion();
        }
        // An incomplete cube can proxy the builder wand, but processors activate only as a group.
        if (!structure.bind(match, ClaimPolicy.ATOMIC)) {
            resetNetwork();
            return false;
        }
        processors =
                new Counts(logic, control, Math.min(LogisticsCoreLayout.MAX_STORAGE_CPU_COUNT, storage), conversion);
        return true;
    }

    @Override
    public void applyIncompleteStructure(PatternMatch match) {
        structure.bindForTools(match);
    }

    @Override
    public void releaseStructureClaims() {
        structure.releaseClaims();
        resetNetwork();
    }

    @Override
    public boolean isStructureOk() {
        return structure.formed();
    }

    @Override
    public void onStructureBroken() {
        resetNetwork();
    }

    private void resetNetwork() {
        processors = null;
        network = LogisticsNetwork.Snapshot.empty();
    }

    @Override
    protected void tickServer(ServerLevel level) {
        // GT6 routes once per second, but charges standby power on every server tick.
        if (level.getGameTime() % 20 == 0) {
            LogisticsCpuDisplay.Usage previous = usedProcessors;
            usedProcessors = LogisticsCpuDisplay.Usage.ZERO;
            if (processors != null && energy.stored() >= processors.routingThreshold()) {
                scanNetwork();
                updateDisplays(previous);
                routeNetworkOnce(true);
            } else network = LogisticsNetwork.Snapshot.empty();
            if (!previous.equals(usedProcessors)) setChanged();
        }
        long cost = processors == null ? 20 : processors.fixedEnergyPerTick();
        energy.extract(cost, false);
    }

    public Counts processorCounts() {
        return isStructureOk() ? processors : null;
    }

    /** Refresh discovery after validating and binding the structure; also called by the per-second tick. */
    public LogisticsNetwork.Snapshot scanNetwork() {
        if (processors == null) return network;
        network = LogisticsNetwork.scan(
                level,
                worldPosition,
                getBlockState().getValue(LogisticsCoreControllerBlock.FACING),
                LogisticsCoreStructure.range(processors));
        return network;
    }

    /** Runs one shared fluid/item pass; the normal server ticker supplies the one-second cadence. */
    public LogisticsRoutingPass.Result routeNetworkOnce() {
        return routeNetworkOnce(false);
    }

    private LogisticsRoutingPass.Result routeNetworkOnce(boolean networkReady) {
        var active = processors;
        if (routing
                || active == null
                || energy.stored() < active.routingThreshold()
                || !canMutate()
                || !context.revalidate()) return new LogisticsRoutingPass.Result(0, 0, 0, 0);
        routing = true;
        try {
            if (!networkReady) scanNetwork();
            if (processors != active || !context.revalidate()) return new LogisticsRoutingPass.Result(0, 0, 0, 0);
            var result = LogisticsRoutingPass.route(level, network, active.logic(), active.conversion());
            // A recipient may invalidate the shell. Settle completed work against the old core only.
            energy.restore(Math.max(0, energy.stored() - result.energyCost()));
            if (!context.revalidate()) return result;
            if (processors == active) {
                usedProcessors = new LogisticsCpuDisplay.Usage(
                        Math.max(usedProcessors.logic(), result.usedLogic()),
                        Math.max(usedProcessors.control(), controlUsage()),
                        0,
                        Math.max(usedProcessors.conversion(), result.usedConversion()));
            }
            setChanged();
            return result;
        } finally {
            routing = false;
        }
    }

    /** Original scan counts every open face within range, even when no adjacent host is found. */
    private int controlUsage() {
        BlockPos center = worldPosition.relative(
                getBlockState().getValue(LogisticsCoreControllerBlock.FACING).getOpposite(),
                LogisticsCoreLayout.RADIUS);
        int range = LogisticsCoreStructure.range(processors);
        int maximum = 0;
        for (BlockPos pos : network.positions()) {
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof LogisticsHost host)) continue;
            for (Direction side : Direction.values()) {
                if (!host.canLogistics(side)) continue;
                int distance = LogisticsNetwork.chebyshev(center, pos.relative(side));
                if (distance <= range) maximum = Math.max(maximum, distance - LogisticsCoreLayout.RADIUS);
            }
        }
        return maximum;
    }

    private void updateDisplays(LogisticsCpuDisplay.Usage previous) {
        var active = processors;
        if (active == null) return;
        for (BlockPos pos : network.positions()) {
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof LogisticsCoverHost host)) continue;
            for (Direction side : Direction.values()) {
                LogisticsCoverType type =
                        LogisticsCoverType.of(host.logisticsCovers().active(side));
                if (type == null || type.role() != LogisticsCoverType.Role.DISPLAY) continue;
                int total = switch (type) {
                    case CPU_LOGIC -> active.logic();
                    case CPU_CONTROL -> active.control();
                    case CPU_STORAGE -> active.storage();
                    case CPU_CONVERSION -> active.conversion();
                    default -> 0;
                };
                host.logisticsCovers().setDisplay(side, previous.forCover(type), total);
                if (processors != active || !context.revalidate()) return;
            }
        }
    }

    public LogisticsCpuDisplay.Usage usedProcessorCounts() {
        return usedProcessors;
    }

    public LogisticsNetwork.Snapshot networkSnapshot() {
        return network;
    }

    public GTItemStackHandler bufferItems() {
        return items;
    }

    public FluidTankGT bufferTank(int slot) {
        return tanks[slot];
    }

    public int bufferTankCount() {
        return tanks.length;
    }

    @Override
    public boolean canLogistics(Direction side) {
        return permitsTransfer(false);
    }

    @Override
    public LogisticsCovers logisticsCovers() {
        return covers;
    }

    public long storedEU() {
        return energy.stored();
    }

    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        return type == GregTechTags.Energy.EU ? 1024 : 0;
    }

    @Override
    public long getEnergySizeInputMin(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.EU ? 256 : 0;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.EU ? 512 : 0;
    }

    @Override
    public long getEnergySizeInputMax(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.EU ? 1024 : 0;
    }

    @Override
    public EnergyType energyType() {
        return GregTechTags.Energy.EU;
    }

    @Override
    public EnergyView energyStore() {
        return energy;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.EU ? energyCapacity() : 0;
    }

    private long energyCapacity() {
        return processors == null ? 128 : processors.energyCapacity();
    }

    @Override
    public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (type != GregTechTags.Energy.EU) return 0;
        isStructureOk();
        return injectEU(size, amount, execute);
    }

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        return null;
    }

    @Override
    public Collection<EnergyType> portEnergyTypes(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.ENERGY_INPUT ? List.of(GregTechTags.Energy.EU) : List.of();
    }

    @Override
    public long portEnergyInputMin(MultiblockLayout.Role role, EnergyType type) {
        return acceptsEU(role, type) ? 256 : 0;
    }

    @Override
    public long portEnergyInputRecommended(MultiblockLayout.Role role, EnergyType type) {
        return acceptsEU(role, type) ? 512 : 0;
    }

    @Override
    public long portEnergyInputMax(MultiblockLayout.Role role, EnergyType type) {
        return acceptsEU(role, type) ? 1024 : 0;
    }

    @Override
    public long portEnergyStored(MultiblockLayout.Role role, EnergyType type) {
        return acceptsEU(role, type) ? energy.stored() : 0;
    }

    @Override
    public long portEnergyCapacity(MultiblockLayout.Role role, EnergyType type) {
        return acceptsEU(role, type) && processors != null ? processors.energyCapacity() : 0;
    }

    @Override
    public long portEnergyDemanded(MultiblockLayout.Role role, EnergyType type, long size) {
        // GT6 getEnergyDemanded returns the fixed value 1024, even near its nominal capacity.
        return acceptsEU(role, type) && size > 0 && processors != null ? 1024 : 0;
    }

    @Override
    public long injectPortEnergy(MultiblockLayout.Role role, EnergyType type, long size, long amount, boolean execute) {
        if (!acceptsEU(role, type) || !isStructureOk()) return 0;
        return injectEU(size, amount, execute);
    }

    private long injectEU(long size, long amount, boolean execute) {
        if (!permitsTransfer(execute)) return 0;
        var plan = gregtech.engine.logistics.LogisticsCorePowerRules.inject(
                energy.stored(), energyCapacity(), size, amount, execute);
        if (plan.explode()) gregtech.engine.energy.MachineOverload.explode(this, 6);
        else if (execute && plan.accepted() > 0) return energy.receive(size, plan.accepted(), true);
        return plan.accepted();
    }

    private static boolean acceptsEU(MultiblockLayout.Role role, EnergyType type) {
        return role == MultiblockLayout.Role.ENERGY_INPUT && type == GregTechTags.Energy.EU;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        energy.save(tag, "gt.energy");
        tag.put("gt.items", gregtech.bridge.stack.HandlerNbt.save(items, lookup));
        covers.save(tag, lookup);
        for (int i = 0; i < tanks.length; i++) {
            if (tanks[i].isEmpty()) continue;
            var saved = new CompoundTag();
            gregtech.bridge.stack.NbtCompat.writeTank(tanks[i], saved, lookup);
            tag.put("gt.tank." + i, saved);
        }
        if (processors != null) {
            tag.putInt("gt.cpu.logic", processors.logic());
            tag.putInt("gt.cpu.control", processors.control());
            tag.putInt("gt.cpu.storage", processors.storage());
            tag.putInt("gt.cpu.conversion", processors.conversion());
        }
        tag.putInt("gt.cpu.logic.used", usedProcessors.logic());
        tag.putInt("gt.cpu.control.used", usedProcessors.control());
        tag.putInt("gt.cpu.storage.used", usedProcessors.storage());
        tag.putInt("gt.cpu.conversion.used", usedProcessors.conversion());
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        energy.load(tag, "gt.energy");
        usedProcessors = new LogisticsCpuDisplay.Usage(
                Math.max(0, tag.getInt("gt.cpu.logic.used")),
                Math.max(0, tag.getInt("gt.cpu.control.used")),
                Math.max(0, tag.getInt("gt.cpu.storage.used")),
                Math.max(0, tag.getInt("gt.cpu.conversion.used")));
        covers.load(tag, lookup);
        if (tag.contains("gt.items", CompoundTag.TAG_COMPOUND))
            gregtech.bridge.stack.HandlerNbt.load(tag, "gt.items", items, lookup);
        else items.setSize(BUFFER_SLOTS);
        for (int i = 0; i < tanks.length; i++) {
            String key = "gt.tank." + i;
            if (tag.contains(key)) gregtech.bridge.stack.NbtCompat.readTank(tanks[i], tag.getCompound(key), lookup);
            else tanks[i].setEmpty();
            gregtech.engine.fluid.MultiblockTankData.setCapacity(tanks[i], TANK_CAPACITY);
        }
        // CPU counts are derived from placed parts on the next validation, never trusted from NBT.
        resetNetwork();
    }

    @Override
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        BlockContents.drop(this, items);
        covers.dropAll();
    }
}
