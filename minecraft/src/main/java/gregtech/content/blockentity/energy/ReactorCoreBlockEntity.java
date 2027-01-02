package gregtech.content.blockentity.energy;

import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.nuclear.*;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.FluidDelivery;
import gregtech.engine.machine.NativeMachinePorts;
import gregtech.engine.machine.runtime.Change;
import java.util.*;
import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;

/** Original one/four-rod cores. Heat is converted into hot coolant, never emitted as free HU. */
public class ReactorCoreBlockEntity extends MachineBlockEntity
        implements BlockContents,
                gregtech.engine.fluid.FluidToolTarget,
                gregtech.api.platform.machine.MachineControl.Provider {
    public final ItemStack[] rods;
    public final int[] neutrons;
    private final List<ItemStack> legacyOverflow = new ArrayList<>();
    public final FluidTankGT input = new FluidTankGT(64000).setOnChanged(this::coolantChanged);
    public final FluidTankGT output = new FluidTankGT(64000) {

        @Override
        public long capacity() {
            return capacity(getFluid());
        }

        @Override
        public long capacity(FluidAmount stack) {
            var steam = gregtech.content.registry.GTFluids.still("Steam");
            return !stack.isEmpty() && steam != null && stack.fluid() == steam.get()
                    ? Math.max(getAmount(), 10240000L)
                    : super.capacity(stack);
        }
    }.setOnChanged(this::setChanged);
    public long storedHeat, lastHeat;
    public boolean stopped = true, failed;
    private boolean pushing;
    private FluidAmount displayedCoolant = FluidAmount.EMPTY;
    private int disabledSlots;
    private final gregtech.api.platform.machine.MachineControl control =
            gregtech.engine.machine.ControlPanel.switchable(
                    context,
                    () -> !this.stopped,
                    value -> setStopped(!value),
                    () -> this.lastHeat > 0,
                    () -> this.lastHeat > 0,
                    this::disabledSlots,
                    this::setDisabledSlots);

    @Override
    public gregtech.api.platform.machine.MachineControl machineControl(Direction side) {
        connect();
        return control;
    }

    public ReactorCoreBlockEntity(BlockPos pos, BlockState state) {
        this(gregtech.content.registry.GTBlockEntities.REACTOR_CORE.get(), pos, state, 1);
    }

    protected ReactorCoreBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int count) {
        super(type, pos, state, StateFormat.FLAT);
        rods = new ItemStack[count];
        Arrays.fill(rods, ItemStack.EMPTY);
        neutrons = new int[count];
        exposeItems(side -> items);
        exposeFluids(side -> fluids);
    }

    public static boolean isFuelRod(ItemStack stack) {
        return RodPhysics.definition(stack) != null;
    }

    public int rodCount() {
        return (int) Arrays.stream(rods).filter(s -> !s.isEmpty()).count();
    }

    public int overflowCount() {
        return legacyOverflow.size();
    }

    public boolean insertRod(ItemStack stack) {
        for (int i = 0; i < rods.length; i++) if (insertRod(i, stack)) return true;
        return false;
    }

    public boolean insertRod(int slot, ItemStack stack) {
        if (slot < 0 || slot >= rods.length || !isFuelRod(stack) || !rods[slot].isEmpty()) return false;
        rods[slot] = stack.copyWithCount(1);
        changed();
        return true;
    }

    public boolean insertHandRod(int slot, ItemStack stack) {
        if (!insertRod(slot, stack)) return false;
        setStopped(true);
        return true;
    }

    public ItemStack removeRod() {
        if (!legacyOverflow.isEmpty()) {
            var stack = legacyOverflow.remove(legacyOverflow.size() - 1);
            changed();
            return stack;
        }
        for (int i = rods.length - 1; i >= 0; i--) if (!rods[i].isEmpty()) return removeRod(i);
        return ItemStack.EMPTY;
    }

    public ItemStack removeRod(int slot) {
        if (slot < 0 || slot >= rods.length) return ItemStack.EMPTY;
        var stack = rods[slot];
        rods[slot] = ItemStack.EMPTY;
        neutrons[slot] = 0;
        changed();
        return stack;
    }

    public void setStopped(boolean value) {
        stopped = value;
        if (value) Arrays.fill(neutrons, 0);
        if (!value) failed = false;
        changed();
    }

    public int disabledSlots() {
        return disabledSlots;
    }

    public void setDisabledSlots(int mask) {
        disabledSlots = mask & ((1 << rods.length) - 1);
        changed();
    }

    public boolean slotActive(int slot) {
        return !stopped && (rods.length == 1 || (disabledSlots & (1 << slot)) == 0);
    }

    public long neutronTotal() {
        long total = 0;
        for (int n : neutrons) total += n;
        return total;
    }

    /** Source GeigerCounter sums the installed nuclear rods, including coolant modifiers. */
    public long neutronMaximum() {
        long total = 0;
        var coolant = coolant();
        for (var stack : rods) {
            var rod = RodPhysics.definition(stack);
            if (rod != null && rod.kind() == gregtech.content.nuclear.ReactorRodCatalog.Kind.NUCLEAR)
                total += coolant == null ? rod.maximum() : coolant.maximum(rod);
        }
        return Math.min(Integer.MAX_VALUE, total);
    }

    public ReactorCoolants coolant() {
        return ReactorCoolants.of(input.getFluid());
    }

    /** The original coolant surface has a fixed height: only identity/empty transitions need a visual update. */
    private void coolantChanged() {
        setChanged();
        var current = input.getFluid();
        boolean same = StackCompat.sameFluid(current, displayedCoolant);
        if (current.isEmpty() && displayedCoolant.isEmpty()
                || !current.isEmpty() && !displayedCoolant.isEmpty() && same) return;
        displayedCoolant = current.isEmpty() ? FluidAmount.EMPTY : current.withAmount(1L);
        changed();
    }

    @Override
    protected void tickServer(ServerLevel level) {
        // Source ordinary tick exports old contents before the world-end reaction/cooling phases.
        pushFluids();
        if (canMutate()) ReactorNetwork.enqueue(this);
    }

    @Override
    protected void onServerDetached(ServerLevel level) {
        ReactorNetwork.cancel(level, this);
    }

    public boolean participating(ServerLevel server) {
        return level == server && canMutate() && context.revalidate();
    }

    public void react(ServerLevel server) {
        networkStep(server, this::reactInBatch);
    }

    private void reactInBatch(ServerLevel level) {
        var coolant = coolant();
        lastHeat = 0;
        for (int i = 0; i < rods.length; i++)
            if (slotActive(i)) {
                var reaction = RodPhysics.react(rods[i], neutrons[i], coolant);
                rods[i] = reaction.stack();
                lastHeat += reaction.heat();
            }
        if (coolant != null) lastHeat = RodPhysics.ceil(lastHeat, coolant.heatDivider);
        storedHeat = Math.min(Long.MAX_VALUE - lastHeat, storedHeat) + lastHeat;
        if (!coolHeat() && rodCount() > 0) fail();
        if (!canMutate()) return;
        if (level.getGameTime() % 20 == 10 && neutronTotal() > 0) irradiate(1);
        if (!canMutate()) return;
        setChanged();
        if (level.getGameTime() % 20 == 0) changed();
    }

    /** Whole-batch simulation before mutation: blocked output never consumes coolant. */
    public boolean coolHeat() {
        if (storedHeat <= 0) return true;
        var coolant = coolant();
        if (coolant == null) return lastHeat == 0;
        long units = storedHeat / coolant.heat;
        if (units == 0) return true;
        if (coolant.outputFluid() == null || units > input.getAmount() || units > Integer.MAX_VALUE / coolant.expansion)
            return false;
        var result = FluidAmount.of(coolant.outputFluid(), units * coolant.expansion);
        if (output.fill(result, GTFluidHandler.FluidAction.SIMULATE) != result.amountInt()) return false;
        input.remove(units);
        output.fill(result, GTFluidHandler.FluidAction.EXECUTE);
        storedHeat -= units * coolant.heat;
        return true;
    }

    private void fail() {
        failed = true;
        stopped = true;
        irradiate(2);
        if (!canMutate()) return;
        Arrays.fill(rods, ItemStack.EMPTY);
        Arrays.fill(neutrons, 0);
        level.playSound(
                null,
                worldPosition,
                gregtech.bridge.platform.Mc.sound(net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE),
                net.minecraft.sounds.SoundSource.BLOCKS,
                1,
                1);
        // GT6 source deliberately leaves terrain explosions disabled; only installed rods are destroyed.
        if (context.revalidate()) changed();
    }

    private void irradiate(int multiplier) {
        long exposure = RodPhysics.ceil(neutronTotal(), 256) * multiplier;
        if (exposure <= 0) return;
        int range = multiplier == 1 ? 200 : 500;
        var bounds = new net.minecraft.world.phys.AABB(
                worldPosition.getX() - range,
                level.getMinBuildHeight(),
                worldPosition.getZ() - range,
                worldPosition.getX() + range + 1,
                level.getMaxBuildHeight(),
                worldPosition.getZ() + range + 1);
        for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, bounds)) {
            int strength = RodPhysics.bound((long)
                    (exposure - entity.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(worldPosition))));
            if (strength > 0) {
                ReactorRadiation.apply(entity, (int) RodPhysics.ceil(strength, 10), strength);
                if (!context.revalidate()) return;
            }
        }
    }

    public Direction outputSide() {
        return getBlockState().getValue(ReactorPorts.HOT);
    }

    public Direction coldOutputSide() {
        return getBlockState().getValue(ReactorPorts.COLD);
    }

    public void pushFluids() {
        connect();
        if (pushing || !canMutate()) return;
        // Both pipes and hand tools can drain synchronously before a receiver returns its receipt.
        pushing = true;
        try {
            if (coldOutputSide() != outputSide())
                pushTank(input, coldOutputSide(), Math.max(0, input.getAmount() - input.capacity() / 2));
            if (canMutate()) pushTank(output, outputSide(), output.getAmount());
        } finally {
            pushing = false;
        }
    }

    private void pushTank(FluidTankGT tank, Direction side, long limit) {
        if (tank.isEmpty() || limit <= 0) return;
        var pos = worldPosition.relative(side);
        if (!level.hasChunkAt(pos)) return;
        BooleanSupplier routeOpen = FluidDelivery.outlet(
                this,
                side,
                tank,
                () -> tank == input ? side == coldOutputSide() && side != outputSide() : side == outputSide());
        if (!routeOpen.getAsBoolean()) return;
        var receiver = level.getBlockEntity(pos);
        if (FluidNetworkSources.offer(this, receiver, side.getOpposite(), tank, limit, limit, routeOpen)) return;
        FluidDelivery.pushUpTo(
                context,
                tank,
                (int) Math.min(Integer.MAX_VALUE, limit),
                pos,
                () -> gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, pos, side.getOpposite()),
                routeOpen);
    }

    /** Automation may only touch stopped slots; direct player insertion stops the whole core. */
    public final GTItemHandler items = new GTItemHandler() {
        public int getSlots() {
            return rods.length;
        }

        public ItemStack getStackInSlot(int slot) {
            return slot >= 0 && slot < rods.length ? rods[slot].copy() : ItemStack.EMPTY;
        }

        public int getSlotLimit(int slot) {
            return 1;
        }

        public boolean isItemValid(int slot, ItemStack stack) {
            return !isRemoved() && slot >= 0 && slot < rods.length && !slotActive(slot) && isFuelRod(stack);
        }

        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!isItemValid(slot, stack) || !rods[slot].isEmpty()) return stack;
            if (!simulate) insertRod(slot, stack);
            return stack.getCount() == 1 ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - 1);
        }

        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (isRemoved() || slot < 0 || slot >= rods.length || amount <= 0 || slotActive(slot))
                return ItemStack.EMPTY;
            return simulate ? rods[slot].copy() : removeRod(slot);
        }
    };

    public final GTFluidHandler fluids = new GTFluidHandler() {

        public int getTanks() {
            return 2;
        }

        public FluidAmount getFluidInTank(int n) {
            return (n == 0 ? input : output).getFluid();
        }

        public int getTankCapacity(int n) {
            return (int) (n == 0 ? input : output).capacity();
        }

        public boolean isFluidValid(int n, FluidAmount s) {
            return n == 0 && ReactorCoolants.of(s) != null;
        }

        public int fill(FluidAmount s, FluidAction a) {
            return !isRemoved() && isFluidValid(0, s) ? input.fill(s, a) : 0;
        }

        public FluidAmount drain(FluidAmount s, FluidAction a) {
            return pushing ? FluidAmount.EMPTY : output.drain(s, a);
        }

        public FluidAmount drain(int n, FluidAction a) {
            return pushing ? FluidAmount.EMPTY : output.drain(n, a);
        }
    };

    /** Hand containers can also recover unused coolant; automation drains output only. */
    public final GTFluidHandler handFluids = new GTFluidHandler() {

        public int getTanks() {
            return 2;
        }

        public FluidAmount getFluidInTank(int n) {
            return fluids.getFluidInTank(n);
        }

        public int getTankCapacity(int n) {
            return fluids.getTankCapacity(n);
        }

        public boolean isFluidValid(int n, FluidAmount s) {
            return fluids.isFluidValid(n, s);
        }

        public int fill(FluidAmount s, FluidAction a) {
            return fluids.fill(s, a);
        }

        public FluidAmount drain(int n, FluidAction a) {
            return pushing ? FluidAmount.EMPTY : (output.isEmpty() ? input : output).drain(n, a);
        }

        public FluidAmount drain(FluidAmount s, FluidAction a) {
            return pushing ? FluidAmount.EMPTY : (output.isEmpty() ? input : output).drain(s, a);
        }
    };

    /** Funnels fill coolant into the input tank; taps and nozzles drain output first, then input. */
    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        connect();
        if (!canRead()) return null;
        var port = filling ? new gregtech.engine.fluid.FluidPort(fluids, true, false) : handFluids;
        return NativeMachinePorts.tool(context, port);
    }

    public void restorePersistentState(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        loadData(tag, lookup);
    }

    private void changed() {
        setChanged();
        changed(Change.TRACKING);
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putInt("gt.disabled_slots", disabledSlots);
        tag.putInt("gt.reactor_version", 1);
        tag.putBoolean("gt.stopped", stopped);
        tag.putBoolean("gt.failed", failed);
        tag.putLong("gt.heat", storedHeat);
        tag.putLong("gt.last_heat", lastHeat);
        tag.putIntArray("gt.neutrons", neutrons);
        var list = new ListTag();
        for (var rod : rods) list.add(NbtCompat.saveItem(rod, lookup));
        tag.put("gt.rods", list);
        var excess = new ListTag();
        for (var rod : legacyOverflow) excess.add(NbtCompat.saveItem(rod, lookup));
        tag.put("gt.overflow", excess);
        var in = new CompoundTag();
        NbtCompat.writeTank(input, in, lookup);
        tag.put("gt.input", in);
        var out = new CompoundTag();
        NbtCompat.writeTank(output, out, lookup);
        tag.put("gt.output", out);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        Arrays.fill(rods, ItemStack.EMPTY);
        Arrays.fill(neutrons, 0);
        legacyOverflow.clear();
        input.setEmpty();
        output.setEmpty();
        disabledSlots = tag.getInt("gt.disabled_slots") & ((1 << rods.length) - 1);
        boolean current = tag.contains("gt.reactor_version");
        stopped = !current || tag.getBoolean("gt.stopped");
        failed = tag.getBoolean("gt.failed");
        storedHeat = Math.max(0, tag.getLong("gt.heat"));
        lastHeat = Math.max(0, tag.getLong("gt.last_heat"));
        if (current) {
            var counts = tag.getIntArray("gt.neutrons");
            for (int i = 0; i < Math.min(counts.length, neutrons.length); i++) neutrons[i] = Math.max(0, counts[i]);
        }
        var list = tag.getList("gt.rods", 10);
        for (int i = 0; i < list.size(); i++) {
            var entry = list.getCompound(i);
            var rod = NbtCompat.readItem(entry.contains("rod") ? entry.getCompound("rod") : entry, lookup);
            if (i < rods.length) rods[i] = rod;
            else if (!rod.isEmpty()) legacyOverflow.add(rod);
        }
        for (var raw : tag.getList("gt.overflow", 10)) {
            var rod = NbtCompat.readItem((CompoundTag) raw, lookup);
            if (!rod.isEmpty()) legacyOverflow.add(rod);
        }
        if (tag.contains("gt.input")) NbtCompat.readTank(input, tag.getCompound("gt.input"), lookup);
        else if (tag.contains("gt.coolant")) NbtCompat.readTank(input, tag.getCompound("gt.coolant"), lookup);
        else if (tag.contains("gt.water")) NbtCompat.readTank(input, tag.getCompound("gt.water"), lookup);
        if (tag.contains("gt.output")) NbtCompat.readTank(output, tag.getCompound("gt.output"), lookup);
        if (!current) input.setCapacity(Math.max(64000, input.getAmount()));
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        writeWithoutMetadata(tag, lookup);
    }

    @Override
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        var drops = new ArrayList<>(Arrays.asList(rods));
        Arrays.fill(rods, ItemStack.EMPTY);
        drops.addAll(legacyOverflow);
        legacyOverflow.clear();
        for (var rod : drops) BlockContents.drop(this, rod);
        setChanged();
    }
}
