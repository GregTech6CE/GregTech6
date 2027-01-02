package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTFluids;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.content.world.GarbageData;
import gregtech.engine.energy.SteamTurbineConversion;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.machine.FluidDelivery;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Steam enters at the rear, adds energy over two ticks and returns condensate through the lateral faces. */
final class SteamTurbineNode implements MachineControl {
    private static final String PENDING = "gt.turbine_pending";
    private static final String REMAINDER = "gt.steam_remainder";
    private final EnergyNodeBlockEntity host;
    private final FluidTankGT steamTank;
    private boolean detached;
    private long pendingEnergy;
    private long steamRemainder;
    /** Returned to players who installed a rotor in an older version. */
    private ItemStack legacyRotor = ItemStack.EMPTY;

    private final GTFluidHandler unsidedInlet = new SteamInlet(null);
    private final GTFluidHandler[] sidedInlets = new GTFluidHandler[Direction.values().length];

    SteamTurbineNode(EnergyNodeBlockEntity host, long inputRate) {
        this.host = host;
        steamTank = new FluidTankGT(inputRate * 4).setOnChanged(host::setChanged);
    }

    long steamAmount() {
        return steamTank.getAmount();
    }

    long steamCapacity() {
        return steamTank.capacity();
    }

    static boolean isRotorItem(ItemStack stack) {
        var form = ItemMaterialForms.nativeItemForm(stack);
        return form != null && form.prefix() == MaterialPrefix.rotor;
    }

    boolean hasRotor() {
        return !legacyRotor.isEmpty();
    }

    @Nullable
    EnergyDeviceTool toolAction(ItemStack tool) {
        if (GTToolHelper.matchesTool(tool, GTToolType.PLUNGER)) return this::purgeWithTool;
        return hasRotor() && GTToolHelper.matchesTool(tool, GTToolType.CROWBAR) ? this::returnRotor : null;
    }

    private void purgeWithTool(Player player, ItemStack tool) {
        var steam = steamTank.getFluid();
        long removed = purge();
        if (removed > 0) {
            GarbageData.get(player.level()).trash(steam.withAmount(removed));
            GTToolHelper.damageForToolClickReturn(tool, removed, player);
        }
    }

    private void returnRotor(Player player, ItemStack tool) {
        EnergyDeviceTool.returnItem(player, removeRotor());
    }

    ItemStack removeRotor() {
        ItemStack removedRotor = legacyRotor;
        legacyRotor = ItemStack.EMPTY;
        host.setChanged();
        return removedRotor;
    }

    long purge() {
        if (host.getLevel() == null || !host.permitsTransfer(true) || detached) return 0;
        return steamTank.remove(steamTank.getAmount());
    }

    void tick() {
        if (host.spec().inputRate() <= 0) return;
        // Older saves can contain other fluids. Discard them before converting steam into RU.
        if (!steamTank.getFluid().isEmpty() && !isSteam(steamTank.getFluid())) {
            steamTank.remove(steamTank.getAmount());
            host.setChanged();
        }

        var conversion = SteamTurbineConversion.step(
                host.device.input.stored(),
                pendingEnergy,
                steamTank.getAmount(),
                steamRemainder,
                host.spec().inputRate());
        host.device.input.restore(conversion.energy());
        pendingEnergy = conversion.pending();
        steamRemainder = conversion.remainder();
        if (conversion.consumed() > 0) {
            steamTank.remove(conversion.consumed());
        }
        emitCondensate(conversion.condensate());
        if (!detached && host.device.canMutate()) host.setChanged();
    }

    private void emitCondensate(long amount) {
        var distilledWater = GTFluids.still("DistW");
        if (host.getLevel() == null || amount <= 0 || distilledWater == null) return;
        // All lateral outlets draw from this conversion only. Direct receivers take
        // their share now; networks may spend only what is left at level tick end.
        var condensate = new FluidTankGT(amount);
        condensate.setFluid(FluidAmount.of(distilledWater.get(), Math.min(Integer.MAX_VALUE, amount)));
        for (Direction side : Direction.values()) {
            if (side.getAxis() == host.facing().getAxis()) continue;
            var adjacentPos = host.getBlockPos().relative(side);
            var level = host.getLevel();
            if (!level.hasChunkAt(adjacentPos)) continue;
            var neighbor = level.getBlockEntity(adjacentPos);
            if (neighbor == null) continue;
            var open = FluidDelivery.outlet(
                    host,
                    side,
                    condensate,
                    () -> !detached && side.getAxis() != host.facing().getAxis());
            if (!open.getAsBoolean()) continue;
            long available = condensate.getAmount();
            if (FluidNetworkSources.offer(host, neighbor, side.getOpposite(), condensate, available, available, open))
                continue;
            var receiver = BlockCapabilities.fluidHandler(neighbor, side.getOpposite());
            if (!host.revalidateAfterCallback() || detached) break;
            if (receiver != null) {
                FluidDelivery.send(
                        condensate,
                        receiver,
                        condensate.getFluid(),
                        () -> host.revalidateAfterCallback() && open.getAsBoolean());
            }
            if (condensate.isEmpty() || detached || !host.device.canMutate()) break;
        }
        // The turbine discards condensate that no adjacent tank recovers.
    }

    long inject(EnergyType energyType, @Nullable Direction side, long packetSize, long packetCount, boolean execute) {
        if (packetCount <= 0
                || packetSize == 0
                || packetSize == Long.MIN_VALUE
                || !host.isEnergyAcceptingFrom(energyType, side, false)) {
            return 0;
        }
        long magnitude = Math.abs(packetSize);
        if (magnitude > host.spec().inputRate() * 2) {
            if (execute) host.device.handleInputOverload(magnitude);
            return packetCount;
        }
        long freeCapacity = Math.max(0, host.capacity() - host.device.input.stored());
        long packetsToFill = freeCapacity / magnitude + (freeCapacity % magnitude == 0 ? 0 : 1);
        long acceptedPackets = Math.min(packetCount, packetsToFill);
        if (execute && acceptedPackets > 0) {
            long acceptedEnergy = magnitude * acceptedPackets;
            if (host.getLevel() != null)
                host.conversionMeter().input(host.getLevel().getGameTime(), acceptedEnergy);
            host.device.input.add(acceptedEnergy);
            host.setChanged();
        }
        return acceptedPackets;
    }

    boolean exposesInlet(@Nullable Direction side) {
        return !detached && !host.isRemoved() && side != host.facing();
    }

    private GTFluidHandler coveredInlet(Direction side) {
        return ComponentCoverAccess.fluids(host, side, new SteamInlet(side));
    }

    @Nullable
    GTFluidHandler capability(@Nullable Direction side) {
        if (detached) return null;
        if (side == null) return unsidedInlet;
        int index = side.ordinal();
        GTFluidHandler handler = sidedInlets[index];
        if (handler == null) {
            handler = coveredInlet(side);
            sidedInlets[index] = handler;
        }
        return handler;
    }

    void detach() {
        detached = true;
    }

    private static boolean isSteam(FluidAmount fluid) {
        var steam = GTFluids.still("Steam");
        return !fluid.isEmpty() && steam != null && fluid.fluid().isSame(steam.get());
    }

    private final class SteamInlet implements GTFluidHandler {
        @Nullable
        private final Direction side;

        SteamInlet(@Nullable Direction side) {
            this.side = side;
        }

        @Override
        public int getTanks() {
            return exposesInlet(side) ? 1 : 0;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return getTanks() == 0 ? FluidAmount.EMPTY : steamTank.getFluid();
        }

        @Override
        public int getTankCapacity(int tank) {
            return getTanks() == 0 ? 0 : (int) steamTank.capacity();
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount fluid) {
            return exposesInlet(side) && isSteam(fluid);
        }

        @Override
        public int fill(FluidAmount fluid, FluidAction action) {
            if (!exposesInlet(side)) return 0;
            int filled = 0;
            if (!host.device.stopped && (side == null || side == host.facing().getOpposite()) && isSteam(fluid)) {
                filled = steamTank.fill(fluid, action);
            }
            if (action.execute() && host.getLevel() != null) {
                host.conversionMeter().input(host.getLevel().getGameTime(), filled);
            }
            return filled;
        }

        @Override
        public FluidAmount drain(FluidAmount fluid, FluidAction action) {
            return FluidAmount.EMPTY;
        }

        @Override
        public FluidAmount drain(int amount, FluidAction action) {
            return FluidAmount.EMPTY;
        }
    }

    @Override
    public boolean available() {
        return !detached && host.permitsTransfer(false);
    }

    @Override
    public boolean enabled() {
        return !host.device.stopped;
    }

    @Override
    public boolean setEnabled(boolean enabled) {
        if (detached || !host.permitsTransfer(true)) return false;
        host.device.stopped = !enabled;
        host.setChanged();
        return enabled;
    }

    @Override
    public boolean running() {
        return !host.device.stopped && (host.device.input.stored() > 0 || pendingEnergy > 0);
    }

    @Override
    public boolean active() {
        return running();
    }

    @Override
    public long progress() {
        return host.device.input.stored();
    }

    @Override
    public long progressMax() {
        return host.capacity();
    }

    static void saveEmptyConversion(CompoundTag tag) {
        tag.putLong(PENDING, 0);
        tag.putLong(REMAINDER, 0);
    }

    void save(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putLong(PENDING, pendingEnergy);
        tag.putLong(REMAINDER, steamRemainder);
        if (!legacyRotor.isEmpty()) tag.put("gt.rotor", NbtCompat.saveItem(legacyRotor, lookup));
        CompoundTag tankTag = new CompoundTag();
        NbtCompat.writeTank(steamTank, tankTag, lookup);
        tag.put("gt.steam", tankTag);
    }

    void load(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        pendingEnergy = Math.max(0, tag.getLong(PENDING));
        steamRemainder = Math.floorMod(tag.getLong(REMAINDER), SteamTurbineConversion.STEAM_PER_WATER);
        legacyRotor =
                tag.contains("gt.rotor") ? NbtCompat.readItem(tag.getCompound("gt.rotor"), lookup) : ItemStack.EMPTY;
        NbtCompat.readTank(steamTank, tag.getCompound("gt.steam"), lookup);
        steamTank.setCapacity(host.spec().inputRate() * 4);
    }

    void dropContents() {
        var rotor = legacyRotor;
        legacyRotor = ItemStack.EMPTY;
        BlockContents.drop(host, rotor);
    }
}
