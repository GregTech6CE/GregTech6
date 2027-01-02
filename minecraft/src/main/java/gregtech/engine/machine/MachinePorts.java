package gregtech.engine.machine;

import gregtech.api.multiblock.PortChannel;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidToolTarget;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.runtime.PartContext;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import java.util.EnumMap;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Live views of one machine's stores. Cache the world face, never its current input/output rights.
 * A casing uses its role instead of the controller's face; the proxy further restricts each cell.
 */
public final class MachinePorts implements FluidToolTarget {
    /** Recipe hosts may opt into the legacy unsided manual-input view. */
    public enum Access {
        SIDED,
        UNSIDED
    }

    interface CoverFilter {
        CoverFilter DEFAULT = new CoverFilter() {
            @Override
            public boolean allowsItem(PanelCoverHost host, Direction side, ItemStack stack, boolean inserting) {
                return ComponentCoverAccess.allowsItem(host, side, stack, inserting);
            }

            @Override
            public boolean allowsFluid(PanelCoverHost host, Direction side, FluidAmount stack, boolean filling) {
                return ComponentCoverAccess.allowsFluid(host, side, stack, filling);
            }
        };

        boolean allowsItem(PanelCoverHost host, Direction side, ItemStack stack, boolean inserting);

        boolean allowsFluid(PanelCoverHost host, Direction side, FluidAmount stack, boolean filling);
    }

    private final Access access;
    final BlockEntity owner;
    final MachineInventory inventory;
    private final MachineItemStore items;
    private final MachineTanks tanks;
    final FaceConfig faces;
    private final Supplier<Direction> facing;
    private final Predicate<ItemStack> accepts;
    private final BooleanSupplier formed;

    @Nullable
    private final PanelCoverHost covers;

    private final CoverFilter coverFilter;
    private final GTItemHandler[] itemSides = new GTItemHandler[7];
    private final GTFluidHandler[] fluidSides = new GTFluidHandler[7];
    private EnumMap<Role, GTItemHandler> itemRoles;
    private EnumMap<Role, GTFluidHandler> fluidRoles;
    final PartContext context;

    public MachinePorts(
            PartContext context,
            MachineInventory inventory,
            FaceConfig faces,
            Supplier<Direction> facing,
            Predicate<ItemStack> accepts,
            BooleanSupplier formed,
            @Nullable PanelCoverHost covers) {
        this(context, inventory, faces, facing, accepts, formed, covers, Access.SIDED, CoverFilter.DEFAULT);
    }

    public MachinePorts(
            PartContext context,
            MachineInventory inventory,
            FaceConfig faces,
            Supplier<Direction> facing,
            Predicate<ItemStack> accepts,
            BooleanSupplier formed,
            @Nullable PanelCoverHost covers,
            Access access) {
        this(context, inventory, faces, facing, accepts, formed, covers, access, CoverFilter.DEFAULT);
    }

    MachinePorts(
            PartContext context,
            MachineInventory inventory,
            FaceConfig faces,
            Supplier<Direction> facing,
            Predicate<ItemStack> accepts,
            BooleanSupplier formed,
            @Nullable PanelCoverHost covers,
            Access access,
            CoverFilter coverFilter) {
        this.access = access;
        this.context = context;
        this.owner = context.owner();
        this.inventory = inventory;
        this.items = inventory.items();
        this.tanks = inventory.tanks();
        this.faces = faces;
        this.facing = facing;
        this.accepts = accepts;
        this.formed = formed;
        this.covers = covers;
        this.coverFilter = Objects.requireNonNull(coverFilter, "coverFilter");
    }

    private boolean current() {
        // Detached structure validation reads the shape, never the contents through a writable view.
        return owner.getLevel() == null ? !owner.isRemoved() : context.canRead();
    }

    boolean canTransfer() {
        return context.canMutate() && formed.getAsBoolean();
    }

    // An adjacent handler can call our capabilities synchronously between preview and settlement.
    boolean beginTransfer() {
        return writable() && tanks.beginTransfer();
    }

    void endTransfer() {
        tanks.endTransfer();
    }

    /** StructureOutputs checks its own formed/buffered policy. Lock passive writes until settlement. */
    public Runnable structureOutput(Runnable output) {
        if (output == MachineAutoIO.Routes.NONE) return output;
        return () -> {
            if (!context.canMutate() || !tanks.beginTransfer()) return;
            try {
                output.run();
            } finally {
                endTransfer();
            }
        };
    }

    boolean writable() {
        return !tanks.transferring() && canTransfer();
    }

    private boolean canProbe() {
        return !tanks.transferring() && context.canRead() && formed.getAsBoolean();
    }

    private boolean canCommit() {
        return context.canMutate() && context.revalidate();
    }

    Direction absolute(int relative) {
        return MachineDirections.absolute(facing.get(), relative);
    }

    private boolean face(@Nullable Direction side, int mask) {
        return side == null
                ? access == Access.UNSIDED
                : FaceConfig.has(mask, MachineDirections.relative(facing.get(), side));
    }

    boolean shuttered(Direction side) {
        return covers != null && covers.panels().shuttered(side);
    }

    // Active transfers have their own declared directions, but share all passive cover checks.
    boolean allowsItemTraffic(Direction side, ItemStack stack, boolean inserting) {
        return covers == null || coverFilter.allowsItem(covers, side, stack, inserting);
    }

    boolean allowsFluidTraffic(Direction side, FluidAmount stack, boolean filling) {
        return covers == null || coverFilter.allowsFluid(covers, side, stack, filling);
    }

    record OutputOffer(GTFluidHandler tank, FluidAmount sample) {}

    /** Active and passive amount requests choose the same physical output and skip denied fluids. */
    @Nullable
    OutputOffer firstOutput(Direction side, int maximum) {
        for (var tank : tanks.outputs()) {
            var sample = tank.drain(maximum, GTFluidHandler.FluidAction.SIMULATE);
            if (!sample.isEmpty() && allowsFluidTraffic(side, sample, false)) return new OutputOffer(tank, sample);
        }
        return null;
    }

    boolean canInsertAutomatically(int slot, ItemStack stack) {
        return items.acceptsAutomaticInput(slot, stack, accepts);
    }

    @Nullable
    public GTItemHandler itemCapability(@Nullable Direction side) {
        if (!face(side, faces.itemInputs() | faces.itemOutputs())) return null;
        int index = side == null ? 6 : side.ordinal();
        if (itemSides[index] == null) itemSides[index] = new Items(side, null);
        return itemSides[index];
    }

    @Nullable
    public GTFluidHandler fluidCapability(@Nullable Direction side) {
        if (!face(side, faces.fluidInputs() | faces.fluidOutputs())) return null;
        int index = side == null ? 6 : side.ordinal();
        if (fluidSides[index] == null) fluidSides[index] = new Fluids(side, null, -1);
        return fluidSides[index];
    }

    /** Conveyors act on the machine's input and output slots, not its external face masks. */
    public GTItemHandler componentItems() {
        return structureItems(Role.ITEM_IO);
    }

    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        return current() ? tool(filling) : null;
    }

    public GTFluidHandler tool(boolean filling) {
        return NativeMachinePorts.tool(context, () -> !tanks.transferring() && current(), tanks.tool(filling));
    }

    @Nullable
    public GTItemHandler structureItems(@Nullable Role role) {
        if (role == null || !role.allows(PortChannel.ITEM_INPUT) && !role.allows(PortChannel.ITEM_OUTPUT)) return null;
        if (itemRoles == null) itemRoles = new EnumMap<>(Role.class);
        return itemRoles.computeIfAbsent(role, r -> new Items(null, r));
    }

    private static boolean fluidRole(@Nullable Role role) {
        return role != null && (role.allows(PortChannel.FLUID_INPUT) || role.allows(PortChannel.FLUID_OUTPUT));
    }

    @Nullable
    public GTFluidHandler structureFluids(@Nullable Role role) {
        if (!fluidRole(role)) return null;
        if (fluidRoles == null) fluidRoles = new EnumMap<>(Role.class);
        return fluidRoles.computeIfAbsent(role, r -> new Fluids(null, r, -1));
    }

    @Nullable
    public GTFluidHandler structureTank(@Nullable Role role, int tank) {
        if (!fluidRole(role) || tank < 0 || tank >= tanks.port().getTanks()) return null;
        return new Fluids(null, role, tank);
    }

    private final class Items implements GTItemHandler {
        private final Direction side;
        private final Role role;

        Items(@Nullable Direction side, @Nullable Role role) {
            this.side = side;
            this.role = role;
        }

        @Override
        public int getSlots() {
            return current() && (role != null || face(side, faces.itemInputs() | faces.itemOutputs()))
                    ? items.view().getSlots()
                    : 0;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot >= 0 && slot < getSlots() ? items.view().getStackInSlot(slot) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot >= 0 && slot < getSlots() ? items.view().getSlotLimit(slot) : 0;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (!canInput(stack)) return false;
            return side == null && role == null
                    ? items.view().isItemValid(slot, stack)
                    : canInsertAutomatically(slot, stack);
        }

        private boolean canInput(ItemStack stack) {
            return canProbe()
                    && (side == null || allowsItemTraffic(side, stack, true))
                    && (role == null ? face(side, faces.itemInputs()) : role.allows(PortChannel.ITEM_INPUT));
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return insertItem(slot, stack, simulate, () -> true);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate, BooleanSupplier bound) {
            if (!canInput(stack)) return stack;
            // The legacy unsided capability accepts manual inputs, not just recipe ingredients.
            return items.insertFromPort(
                    slot,
                    stack,
                    simulate,
                    side == null && role == null ? null : accepts,
                    () -> bound.getAsBoolean() && canInput(stack) && canCommit());
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (amount <= 0 || !canProbe() || slot < items.inputCount()) return ItemStack.EMPTY;
            if (role != null && !role.allows(PortChannel.ITEM_OUTPUT)) return ItemStack.EMPTY;
            if (side != null
                    && (!face(side, faces.itemOutputs())
                            || !allowsItemTraffic(side, items.view().getStackInSlot(slot), false)))
                return ItemStack.EMPTY;
            if (!simulate && !canCommit()) return ItemStack.EMPTY;
            return items.view().extractItem(slot, amount, simulate);
        }
    }

    private final class Fluids implements GTFluidHandler {
        private final Direction side;
        private final Role role;
        private final int selected;
        private final GTFluidHandler store;

        Fluids(@Nullable Direction side, @Nullable Role role, int selected) {
            this.side = side;
            this.role = role;
            this.selected = selected;
            this.store = selected < 0
                    ? tanks.port()
                    : selected < tanks.inputs().length
                            ? tanks.inputs()[selected]
                            : tanks.outputs()[selected - tanks.inputs().length];
        }

        @Override
        public int getTanks() {
            return current() && (role != null || face(side, faces.fluidInputs() | faces.fluidOutputs()))
                    ? store.getTanks()
                    : 0;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return tank >= 0 && tank < getTanks() ? store.getFluidInTank(tank) : FluidAmount.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank >= 0 && tank < getTanks() ? store.getTankCapacity(tank) : 0;
        }

        @Override
        public long getTankCapacityLong(int tank) {
            return tank >= 0 && tank < getTanks() ? store.getTankCapacityLong(tank) : 0;
        }

        private boolean canInput(FluidAmount stack) {
            return stack != null
                    && !stack.isEmpty()
                    && canProbe()
                    && (side == null || allowsFluidTraffic(side, stack, true))
                    && (role == null ? face(side, faces.fluidInputs()) : role.allows(PortChannel.FLUID_INPUT));
        }

        private boolean accepts(FluidAmount stack) {
            return canInput(stack) && (selected < 0 || tanks.port().isFluidValid(selected, stack));
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            return tank >= 0 && tank < store.getTanks() && accepts(stack) && store.isFluidValid(tank, stack);
        }

        @Override
        public int fill(FluidAmount stack, FluidAction action) {
            return fill(stack, action, () -> true);
        }

        @Override
        public int fill(FluidAmount stack, FluidAction action, BooleanSupplier bound) {
            if (!accepts(stack)) return 0;
            return store.fill(stack, action, () -> bound.getAsBoolean() && canInput(stack) && canCommit());
        }

        private boolean canDrain() {
            return canProbe()
                    && (selected < 0 || selected >= tanks.inputs().length)
                    && (role == null ? face(side, faces.fluidOutputs()) : role.allows(PortChannel.FLUID_OUTPUT));
        }

        @Override
        public FluidAmount drain(FluidAmount stack, FluidAction action) {
            if (stack == null || stack.isEmpty() || !canDrain()) return FluidAmount.EMPTY;
            if (side != null && !allowsFluidTraffic(side, stack, false)) return FluidAmount.EMPTY;
            if (action.execute() && !canCommit()) return FluidAmount.EMPTY;
            return store.drain(stack, action);
        }

        @Override
        public FluidAmount drain(int amount, FluidAction action) {
            if (amount <= 0 || !canDrain()) return FluidAmount.EMPTY;
            if (side == null) {
                if (action.execute() && !canCommit()) return FluidAmount.EMPTY;
                return store.drain(amount, action);
            }
            var offer = firstOutput(side, amount);
            if (offer == null) return FluidAmount.EMPTY;
            if (action.simulate()) return offer.sample();
            return canCommit() ? offer.tank().drain(offer.sample(), action) : FluidAmount.EMPTY;
        }
    }
}
