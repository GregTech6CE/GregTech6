package example.addon;

import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTMenuTypes;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.menu.HopperContainerMenu;
import gregtech.engine.inventory.menu.SlotOutput;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.machine.MachineItemStore;
import gregtech.engine.machine.MachinePorts;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.multiblock.tracking.LayoutStructures;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureDefinition;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/** Compile-only consumer. The shell is structural; only the controller exposes transport ports. */
public final class SoakingBasin extends MachineBlockEntity implements TrackedMultiblock, MenuProvider {
    private static final Predicate<ItemStack> INGREDIENT = stack -> stack.is(Items.DIRT);
    private static final FaceConfig FACES = FaceConfig.builder()
            .itemIn(FaceConfig.TOP)
            .itemOut(FaceConfig.BOTTOM)
            .fluidIn(FaceConfig.BACK)
            .build();

    private final StructureDefinition.Declarative definition;
    private final StructureLink shell = installStructure(this);
    private final MachineInventory inventory;
    private final FluidTankGT water;

    public static SoakingBasin create(
            BlockEntityType<?> type, BlockPos pos, BlockState state, LargeMachineLayouts.Layout layout) {
        return MachineDefinition.finish(new SoakingBasin(type, pos, state, layout));
    }

    private SoakingBasin(BlockEntityType<?> type, BlockPos pos, BlockState state, LargeMachineLayouts.Layout layout) {
        super(type, pos, state, StateFormat.FLAT_LOCAL);
        Objects.requireNonNull(layout, "layout");
        // Share the layout data, never the definition that tracks this controller's position and facing.
        definition = LayoutStructures.definition(this, () -> layout, () -> null);
        inventory = new MachineInventory(
                new MachineItemStore(1, 1, 0, this::setChanged),
                new MachineTanks(1, 0, 4_000_000_000L, 0, stack -> stack.fluid() == Fluids.WATER, this::setChanged));
        inventory.items().setInputFilter(INGREDIENT);
        water = inventory.tanksInput()[0];
        // Default component covers already filter the native capabilities once.
        var ports = new MachinePorts(
                context, inventory, FACES, () -> LayoutStructures.facing(this), INGREDIENT, shell::formed, null);
        exposeGuardedItems(ports::itemCapability);
        exposeGuardedFluids(ports::fluidCapability);
    }

    @Override
    public StructureDefinition.Declarative structureDefinition() {
        return definition;
    }

    @Override
    public boolean applyStructure(PatternMatch match) {
        return shell.bind(match, definition.claimPolicy());
    }

    @Override
    public void onStructureBroken() {
        shell.broken();
    }

    @Override
    public void releaseStructureClaims() {
        shell.releaseClaims();
    }

    @Override
    protected void tickServer(ServerLevel level) {
        // The inherited cover service already ticks the panels. Only sample their gate here.
        var covers = gregtechComponentStorage(false);
        if (!shell.formed()
                || !shell.conditionsMet()
                || covers != null && covers.panels().stopped()
                || !canMutate()) return;
        var slots = inventory.items();
        if (!INGREDIENT.test(slots.getStackInSlot(0))
                || !slots.getStackInSlot(1).isEmpty()) return;
        if (water.getFluid().fluid() != Fluids.WATER || !water.drainAll(250)) return;
        slots.extractItem(0, 1, false);
        slots.setStackInSlot(1, new ItemStack(Items.MUD));
    }

    @Override
    protected void writeMachine(CompoundTag tag, HolderLookup.Provider lookup) {
        inventory.save(tag, lookup);
    }

    @Override
    protected void readMachine(CompoundTag tag, HolderLookup.Provider lookup) {
        inventory.load(tag, lookup);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.example.soaking_basin");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new HopperContainerMenu(GTMenuTypes.forSlotCount(2), id, playerInventory, inventory.items()) {
            @Override
            protected Slot createInventorySlot(GTItemHandler handler, int index, int x, int y) {
                if (index == 1) return new SlotOutput(handler, index, x, y, () -> inventorySlotChanged(index));
                return super.createInventorySlot(handler, index, x, y);
            }

            @Override
            public ItemStack quickMoveStack(Player viewer, int index) {
                if (index < slotCount()) return super.quickMoveStack(viewer, index);
                var source = slots.get(index);
                var stack = source.getItem();
                if (!slots.get(0).mayPlace(stack)) return ItemStack.EMPTY;
                var original = stack.copy();
                // Merging into an occupied slot can bypass mayPlace. Never include the output.
                if (!moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
                if (stack.isEmpty()) source.set(ItemStack.EMPTY);
                else source.setChanged();
                return original;
            }

            @Override
            protected void inventorySlotChanged(int index) {
                SoakingBasin.this.setChanged();
            }

            @Override
            public boolean stillValid(Player viewer) {
                return canMutate()
                        && context.revalidate()
                        && viewer.level() == level
                        && viewer.distanceToSqr(worldPosition.getCenter()) <= 64;
            }
        };
    }
}
