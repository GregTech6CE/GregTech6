package gregtech.content.blockentity.tool;

import gregtech.content.blockentity.GTBlockEntity;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.FluidContainerInteraction;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidHandlerItem;
import gregtech.engine.stack.NbtCompat;
import gregtech.engine.stack.StackCompat;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Stores one vessel item rather than maintaining a second, divergent fluid tank. */
public final class PortableContainerBlockEntity extends GTBlockEntity {
    private ItemStack vessel = ItemStack.EMPTY;

    public PortableContainerBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.PORTABLE_CONTAINER.get(), pos, state);
    }

    public ItemStack contents() {
        return vessel.isEmpty() ? new ItemStack(getBlockState().getBlock()) : vessel.copyWithCount(1);
    }

    public void setContents(ItemStack stack) {
        vessel =
                stack.isEmpty() || stack.getItem() != getBlockState().getBlock().asItem()
                        ? new ItemStack(getBlockState().getBlock())
                        : stack.copyWithCount(1);
        gregtech.engine.stack.BlockEntityData.remove(vessel);
        invalidateBlockCapabilities();
        setChanged();
    }

    public int adjustLimit(double y, boolean precise) {
        if (vessel.isEmpty()) vessel = new ItemStack(getBlockState().getBlock());
        var spec = ((gregtech.content.block.tool.PortableContainerBlock)
                        getBlockState().getBlock())
                .spec();
        int limit = gregtech.content.tool.PortableContainerLimits.adjust(vessel, spec, y, precise);
        setChanged();
        return limit;
    }

    private GTFluidHandlerItem tank() {
        if (vessel.isEmpty()) vessel = new ItemStack(getBlockState().getBlock());
        var handler = StackCompat.gtFluidHandler(vessel);
        if (handler == null) throw new IllegalStateException("Vessel lacks fluid capability");
        return handler;
    }

    private final GTFluidHandler handler = new GTFluidHandler() {
        public int getTanks() {
            return tank().getTanks();
        }

        public FluidAmount getFluidInTank(int slot) {
            return tank().getFluidInTank(slot);
        }

        public int getTankCapacity(int slot) {
            return tank().getTankCapacity(slot);
        }

        public boolean isFluidValid(int slot, FluidAmount fluid) {
            return tank().isFluidValid(slot, fluid);
        }

        public int fill(FluidAmount fluid, FluidAction action) {
            if (isRemoved()) return 0;
            int moved = tank().fill(fluid, action);
            if (action.execute() && moved > 0) setChanged();
            return moved;
        }

        public FluidAmount drain(FluidAmount fluid, FluidAction action) {
            if (isRemoved()) return FluidAmount.EMPTY;
            FluidAmount moved = tank().drain(fluid, action);
            if (action.execute() && !moved.isEmpty()) setChanged();
            return moved;
        }

        public FluidAmount drain(int amount, FluidAction action) {
            if (isRemoved()) return FluidAmount.EMPTY;
            FluidAmount moved = tank().drain(amount, action);
            if (action.execute() && !moved.isEmpty()) setChanged();
            return moved;
        }
    };

    public boolean interact(Player player, InteractionHand hand, Direction side) {
        if (FluidContainerInteraction.use(player, hand, handler)) return true;
        if (!(contents().getItem() instanceof gregtech.content.item.PortableFluidContainerItem item)
                || !item.drinkVessel()) return false;
        if (item.shapeId().equals("jug") && side != Direction.UP) return false;
        var portion = handler.drain(250, GTFluidHandler.FluidAction.SIMULATE);
        if (!gregtech.content.food.GTDrinks.drink(player, FluidCompat.toNative(portion))) return false;
        handler.drain(250, GTFluidHandler.FluidAction.EXECUTE);
        return true;
    }

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return handler;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level != null && !level.isClientSide && !isRemoved())
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        writeWithoutMetadata(tag, lookup);
    }

    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.put("gt.vessel", NbtCompat.saveItem(contents(), lookup));
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        setContents(NbtCompat.readItem(tag.getCompound("gt.vessel"), lookup));
    }
}
