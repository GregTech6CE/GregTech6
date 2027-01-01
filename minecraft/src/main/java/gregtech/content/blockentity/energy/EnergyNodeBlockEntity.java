package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.energy.EnergyNodeBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.cover.ComponentCoverRuntime;
import gregtech.content.cover.CoverAdmission;
import gregtech.content.cover.CoverDrops;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.PanelCover;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.content.data.GregTechTags;
import gregtech.content.energy.BatteryBoxEnergy;
import gregtech.content.energy.EnergyNodeSpecProvider;
import gregtech.content.registry.GTEnergyNodes;
import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.energy.EnergyNodeSpec;
import gregtech.engine.energy.EnergyNodeSpec.DeviceType;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import gregtech.engine.inventory.GTItemHandlers;
import gregtech.engine.machine.AdjacentEnergyControl;
import gregtech.engine.tool.PlungerTarget;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Hosts GT6 energy converters, solar panels and battery boxes. The block's specification
 * selects its energy types, packet sizes and device-specific behavior.
 */
public class EnergyNodeBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                PlungerTarget,
                CoverDrops.Machine,
                EnergyNodeSpecProvider,
                AdjacentEnergyControl.Provider,
                BlockContents,
                MachineControl.Provider,
                PanelCoverHost {
    final EnergyDeviceSlot device = new EnergyDeviceSlot(this, context);
    private final EnergyConversionMeter conversionMeter = new EnergyConversionMeter();
    private final PanelCoverRuntime controlPanels = new PanelCoverRuntime(this);
    final ForgeEnergyNodeAdapter forgeEnergy = new ForgeEnergyNodeAdapter(this);
    private final EnumMap<Direction, ItemStack> covers = new EnumMap<>(Direction.class);
    private long lastSyncedBuffer = -1;

    public EnergyNodeBlockEntity(BlockPos pos, BlockState state) {
        this(GTEnergyNodes.ENERGY_NODE.get(), pos, state);
    }

    public EnergyNodeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, StateFormat.FLAT);
        device.bind(((EnergyNodeBlock) state.getBlock()).spec());
        exposeEnergy(this::energyPort);
        exposeItems(this::itemPort);
        exposeFluids(this::fluidPort);
    }

    /** Internal tuning only, not an SDK factory. The installed slot and its declared ports stay fixed. */
    public void retuneDevice(EnergyNodeSpec spec) {
        if (permitsTransfer(true)) device.bind(spec);
    }

    @Override
    public void setBlockState(BlockState state) {
        Direction previousFacing = facing();
        super.setBlockState(state);
        if (facing() != previousFacing) {
            refreshPortAccess();
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        device.current().onLoad();
    }

    @Override
    public EnergyNodeSpec spec() {
        return device.spec();
    }

    @Override
    protected void onInventoryChanged() {
        device.current().onHostChanged();
    }

    Direction facing() {
        BlockState state = getBlockState();
        return state.hasProperty(DirectionalBlock.FACING) ? state.getValue(DirectionalBlock.FACING) : Direction.NORTH;
    }

    public EnergyConversionMeter conversionMeter() {
        return conversionMeter;
    }

    public long lastMeasuredInput() {
        return level == null ? 0 : conversionMeter.input(level.getGameTime());
    }

    public long lastMeasuredOutput() {
        return level == null ? 0 : conversionMeter.output(level.getGameTime());
    }

    public long lastMeasuredAuxOutput() {
        return level == null ? 0 : conversionMeter.auxiliaryOutput(level.getGameTime());
    }

    public long stored() {
        return device.current().stored();
    }

    long capacity() {
        return device.current().capacity();
    }

    // Original converters

    @Nullable
    OriginalConverterNode originalConverter() {
        return device.current() instanceof OriginalConverterNode converter ? converter : null;
    }

    public boolean hasOriginalConverter() {
        return device.current() instanceof OriginalConverterNode;
    }

    public boolean reverseMotor() {
        var converter = originalConverter();
        return converter != null && converter.reverseMotor();
    }

    public boolean motorCounterClockwise() {
        var converter = originalConverter();
        return converter != null && converter.counterClockwise();
    }

    public boolean converterStopped() {
        return device.stopped;
    }

    public boolean converterEmitted() {
        var converter = originalConverter();
        return converter != null && converter.emitted();
    }

    public boolean converterFast() {
        var converter = originalConverter();
        return converter != null && converter.fast();
    }

    public boolean magnetEnabled() {
        return isMagnet() && !device.stopped;
    }

    public boolean toggleMagnetEnabled() {
        if (!isMagnet()) return false;
        return machineControl(null).setEnabled(!magnetEnabled());
    }

    public int magnetMode() {
        return isMagnet() ? device.current().control().mode() : 0;
    }

    // Transformers

    public boolean transformerInverted() {
        return device.inverted();
    }

    /** @return the new mode (true for step-up). */
    public boolean toggleInverted() {
        return device.toggleInverted();
    }

    // Solar panels

    public boolean isSolar() {
        return spec().deviceType() == DeviceType.SOLAR;
    }

    public boolean solarSkyVisible() {
        return device.current().skyVisible();
    }

    public void checkSolarSky() {
        onNeighborChanged();
    }

    public void onNeighborChanged() {
        device.current().onNeighborChanged();
    }

    @Override
    public boolean isRainProof(Direction side) {
        return device.current().weatherproof() || WithMachineEnergy.super.isRainProof(side);
    }

    @Override
    public boolean isThunderProof(Direction side) {
        return device.current().weatherproof() || WithMachineEnergy.super.isThunderProof(side);
    }

    // Steam turbines

    public record SteamStatus(long amount, long capacity) {}

    @Nullable
    public SteamStatus steamStatus() {
        var turbine = device.current().turbine();
        return turbine == null ? null : new SteamStatus(turbine.steamAmount(), turbine.steamCapacity());
    }

    public long turbineSteamAmount() {
        var turbine = device.current().turbine();
        return turbine == null ? 0 : turbine.steamAmount();
    }

    public long turbineSteamCapacity() {
        var turbine = device.current().turbine();
        return turbine == null ? 0 : turbine.steamCapacity();
    }

    public static boolean isRotorItem(ItemStack stack) {
        return SteamTurbineNode.isRotorItem(stack);
    }

    public boolean hasRotor() {
        var turbine = device.current().turbine();
        return turbine != null && turbine.hasRotor();
    }

    /** Turbines consume their rotor in the crafting recipe. */
    public boolean installRotor(ItemStack stack) {
        return false;
    }

    public ItemStack removeRotor() {
        var turbine = device.current().turbine();
        return turbine == null ? ItemStack.EMPTY : turbine.removeRotor();
    }

    public long purgeTurbineSteam() {
        var turbine = device.current().turbine();
        return turbine == null ? 0 : turbine.purge();
    }

    public boolean isSteamConverter() {
        return isTurbine();
    }

    // Battery boxes

    /** A point-in-time reading with item stacks copied from the active inventory. */
    public record BatteryStatus(
            long buffer, long bufferCapacity, long stored, long capacity, long offered, List<ItemStack> items) {}

    @Nullable
    public BatteryStatus batteryStatus() {
        var battery = battery();
        return battery == null ? null : battery.status();
    }

    @Nullable
    private BatteryBoxNode battery() {
        return device.current() instanceof BatteryBoxNode battery ? battery : null;
    }

    public boolean isBatteryBox() {
        return battery() != null;
    }

    @Nullable
    public BatteryBoxEnergy batteryEnergy() {
        var battery = battery();
        return battery == null ? null : battery.energy;
    }

    @Nullable
    private BatteryBoxInventory batterySlots() {
        var battery = battery();
        return battery == null ? null : battery.inventory;
    }

    public static long batteryCapacityOf(ItemStack stack) {
        return batteryCapacityOf(stack, GregTechTags.Energy.EU);
    }

    public static long batteryCapacityOf(ItemStack stack, EnergyType type) {
        return BatteryBoxInventory.capacityOf(stack, type);
    }

    public boolean installBattery(ItemStack stack) {
        var slots = batterySlots();
        return slots != null && slots.install(stack);
    }

    public ItemStack removeBattery() {
        var slots = batterySlots();
        return slots == null ? ItemStack.EMPTY : slots.remove();
    }

    public GTItemHandlerModifiable batteryInventory() {
        var slots = batterySlots();
        return slots == null ? GTItemHandlers.empty() : slots;
    }

    @Nullable
    public MenuProvider batteryMenu() {
        return deviceMenu();
    }

    @Nullable
    public MenuProvider deviceMenu() {
        return device.current().menu();
    }

    // Covers and tool interactions

    public boolean hasControlPanels() {
        return device.current().supportsControlPanels();
    }

    public boolean allowsCovers() {
        return device.current().allowsCovers();
    }

    @Override
    public ItemStack getCover(Direction side) {
        return covers.getOrDefault(side, ItemStack.EMPTY);
    }

    @Override
    public PanelCoverRuntime panels() {
        return controlPanels;
    }

    @Override
    public boolean coverSupportsPossible() {
        return hasControlPanels();
    }

    @Override
    public boolean coverPossible(Direction side) {
        return device.current().coverPossible();
    }

    @Override
    public boolean consumesTool(ItemStack tool) {
        return PanelCoverHost.blockConsumesTool(this, tool) || device.current().toolAction(tool) != null;
    }

    @Override
    public boolean handlesPlunger() {
        return device.current().turbine() != null;
    }

    @Override
    public InteractionResult usePlunger(Player player, InteractionHand hand, BlockHitResult hit) {
        return useDevice(player, player.getItemInHand(hand));
    }

    public InteractionResult useDevice(Player player, ItemStack tool) {
        return device.current().use(player, tool);
    }

    @Override
    public boolean attachCover(Direction side, ItemStack stack) {
        if (!CoverItems.isCover(stack)
                || !getCover(side).isEmpty()
                || !panels().canAttach(side, stack)
                || !CoverAdmission.allowCover(this, side, stack)) {
            return false;
        }
        covers.put(side, stack.copyWithCount(1));
        panels().attached(side);
        return true;
    }

    @Override
    public ItemStack removeCover(Direction side) {
        ItemStack removedCover = covers.remove(side);
        if (removedCover == null) return ItemStack.EMPTY;
        PanelCover panel = PanelCover.of(removedCover);
        if (panel != null && panel.selector()) {
            machineControl(side).setMode(0);
        }
        return panels().removed(side, removedCover);
    }

    @Override
    public void clearCoversOnRemoval(boolean emitDrops) {
        if (covers.isEmpty()) return;
        for (Direction side : Direction.values()) {
            ItemStack cover = covers.remove(side);
            if (emitDrops && cover != null && !cover.isEmpty()) {
                gregtech.content.cover.CoverDrops.dropCover(
                        this, gregtech.content.cover.CoverStackData.detached(cover));
            }
        }
        covers.clear();
    }

    // Server tick

    @Override
    protected void tickServer(ServerLevel level) {
        device.current().tickCoversBeforeDevice(level);
        // A cover can synchronously replace the host or retune its active device.
        if (canMutate()) device.current().tick(level, worldPosition, getBlockState());
    }

    void tickComponentCovers(Level level) {
        if (!covers.isEmpty() && tickCoverComponents(level)) finishPanelTick();
    }

    boolean beginPanelTick() {
        boolean attached = !covers.isEmpty();
        panels().beforeTick();
        return !attached || context.revalidate();
    }

    boolean tickCoverComponents(Level level) {
        if (!beginPanelTick()) return false;
        if (covers.isEmpty()) return true;
        long time = level.getGameTime();
        for (Direction side : Direction.values()) {
            if (!covers.containsKey(side)) continue;
            ComponentCoverRuntime.tick(this, side, time);
            if (!context.revalidate()) return false;
        }
        return true;
    }

    boolean finishPanelTick() {
        boolean attached = !covers.isEmpty();
        panels().afterTick();
        return !attached || context.revalidate();
    }

    void syncBufferedInput(Level level, BlockPos pos, BlockState state) {
        if (level.getGameTime() % 20 == 0 && lastSyncedBuffer != device.input.stored()) {
            lastSyncedBuffer = device.input.stored();
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    // Client synchronization

    /** The charge bar uses the node's saved state. */
    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        saveEntityAdditional(tag, lookup);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        loadFromTag(tag, lookup);
    }

    public int converterOverloads() {
        return device.overloads();
    }

    // IEnergyBlock

    @Override
    public boolean isEnergyType(EnergyType energyType, @Nullable Direction side, boolean emitting) {
        return emitting
                ? device.current().acceptsOutputType(energyType)
                : device.current().acceptsInputType(energyType);
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return device.current().types();
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        return device.current().acceptsInputType(energyType) && device.current().acceptsFrom(side, theoretical);
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        return device.current().acceptsOutputType(energyType)
                && device.current().emitsTo(energyType, side, theoretical);
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType energyType, @Nullable Direction side) {
        return device.current().acceptsInputType(energyType) ? device.current().inputRate() : 0;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType energyType, @Nullable Direction side) {
        return device.current().recommendedOutput(energyType, side);
    }

    @Override
    public long getEnergySizeInputMin(EnergyType energyType, @Nullable Direction side) {
        return device.current().minInput(energyType, side);
    }

    @Override
    public long getEnergySizeInputMax(EnergyType energyType, @Nullable Direction side) {
        return device.current().maxInput(energyType, side);
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType energyType, @Nullable Direction side) {
        return device.current().minOutput(energyType, side);
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType energyType, @Nullable Direction side) {
        return device.current().maxOutput(energyType, side);
    }

    @Override
    public long getEnergyDemanded(EnergyType energyType, @Nullable Direction side, long packetSize) {
        return device.current().demanded(energyType, side, packetSize);
    }

    @Override
    public long getEnergyOffered(EnergyType energyType, @Nullable Direction side, long packetSize) {
        return device.current().offered(energyType, side, packetSize);
    }

    @Override
    public long doInject(
            EnergyType energyType, @Nullable Direction side, long packetSize, long packetCount, boolean execute) {
        return device.current().inject(energyType, side, packetSize, packetCount, execute);
    }

    @Override
    public long doExtract(
            EnergyType energyType, @Nullable Direction side, long packetSize, long packetCount, boolean execute) {
        return device.current().extract(energyType, side, packetSize, packetCount, execute);
    }

    @Override
    public Collection<EnergyType> getEnergyCapacitorTypes(@Nullable Direction side) {
        return device.current().capacitorTypes(side);
    }

    @Override
    public long getEnergyStored(EnergyType energyType, @Nullable Direction side) {
        return device.current().energyStored(energyType);
    }

    @Override
    public long getEnergyCapacity(EnergyType energyType, @Nullable Direction side) {
        return device.current().energyCapacity(energyType);
    }

    // Machine controls

    @Override
    public AdjacentEnergyControl adjacentEnergyControl() {
        connect();
        return device.current().adjacentEnergyControl();
    }

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return device.current().control();
    }

    Collection<EnergyType> defaultCapacitorTypes(@Nullable Direction side) {
        return WithMachineEnergy.super.getEnergyCapacitorTypes(side);
    }

    // Platform capabilities

    private @Nullable GTEnergyStorage energyPort(@Nullable Direction side) {
        return forgeEnergy.exposes(side) ? forgeEnergy.capability(side) : null;
    }

    private @Nullable GTItemHandler itemPort(@Nullable Direction side) {
        var slots = batterySlots();
        return slots == null ? null : slots.capability(side);
    }

    private @Nullable GTFluidHandler fluidPort(@Nullable Direction side) {
        var turbine = device.current().turbine();
        return turbine != null && turbine.exposesInlet(side) ? turbine.capability(side) : null;
    }

    // Saved state

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        covers.forEach(
                (side, stack) -> tag.put("gt.battery_cover_" + side.ordinal(), NbtCompat.saveItem(stack, lookup)));
        device.save(tag, lookup);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        covers.clear();
        for (Direction side : Direction.values()) {
            String coverKey = "gt.battery_cover_" + side.ordinal();
            if (tag.contains(coverKey)) {
                covers.put(side, NbtCompat.readItem(tag.getCompound(coverKey), lookup));
            }
        }
        device.load(tag, lookup);
        lastSyncedBuffer = -1;
        panels().loaded();
    }

    @Override
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        var drops = covers.values().toArray(ItemStack[]::new);
        covers.clear();
        device.current().detach();
        device.current().dropContents();
        for (var cover : drops) BlockContents.drop(this, cover);
    }
}
