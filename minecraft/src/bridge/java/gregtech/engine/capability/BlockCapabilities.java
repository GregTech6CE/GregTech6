package gregtech.engine.capability;

import gregtech.engine.energy.EnergyAdapters;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.ItemHandlerAdapters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}

/** Consumer-side block and entity capability lookup across Forge 1.20.1 and NeoForge 1.21.1. */
public final class BlockCapabilities {
    private BlockCapabilities() {}

//? if >=1.21.1 {
    /*@Nullable
    public static GTItemHandler itemHandler(Level level, BlockPos pos, @Nullable Direction side) {
        return ItemHandlerAdapters.fromNative(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side));
    }

    @Nullable
    public static GTItemHandler itemHandler(@Nullable BlockEntity entity, @Nullable Direction side) {
        if (entity == null) return null;
        Level level = entity.getLevel();
        return level == null
                ? null
                : ItemHandlerAdapters.fromNative(
                        level.getCapability(Capabilities.ItemHandler.BLOCK, entity.getBlockPos(), side));
    }

    @Nullable
    public static GTItemHandler entityItemHandler(@Nullable Entity entity, @Nullable Direction side) {
        return entity == null
                ? null
                : ItemHandlerAdapters.fromNative(entity.getCapability(Capabilities.ItemHandler.ENTITY));
    }

    @Nullable
    public static IFluidHandler fluidHandler(Level level, BlockPos pos, @Nullable Direction side) {
        return level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
    }

    @Nullable
    public static IFluidHandler fluidHandler(@Nullable BlockEntity entity, @Nullable Direction side) {
        if (entity == null) return null;
        Level level = entity.getLevel();
        return level == null ? null : level.getCapability(Capabilities.FluidHandler.BLOCK, entity.getBlockPos(), side);
    }

    @Nullable
    public static IFluidHandler fluidHandler(
            Level level, BlockPos pos, BlockState state, @Nullable BlockEntity entity, @Nullable Direction side) {
        return level.getCapability(Capabilities.FluidHandler.BLOCK, pos, state, entity, side);
    }

    @Nullable
    public static GTEnergyStorage energyStorage(Level level, BlockPos pos, @Nullable Direction side) {
        return EnergyAdapters.fromNative(level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, side));
    }

    @Nullable
    public static GTEnergyStorage energyStorage(@Nullable BlockEntity entity, @Nullable Direction side) {
        if (entity == null) return null;
        Level level = entity.getLevel();
        return level == null
                ? null
                : EnergyAdapters.fromNative(
                        level.getCapability(Capabilities.EnergyStorage.BLOCK, entity.getBlockPos(), side));
    }
*///?} else {
    @Nullable
    public static GTItemHandler itemHandler(Level level, BlockPos pos, @Nullable Direction side) {
        BlockEntity entity = level.getBlockEntity(pos);
        return entity == null
                ? null
                : ItemHandlerAdapters.fromNative(
                        entity.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElse(null));
    }

    @Nullable
    public static GTItemHandler itemHandler(@Nullable BlockEntity entity, @Nullable Direction side) {
        return entity == null
                ? null
                : ItemHandlerAdapters.fromNative(
                        entity.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElse(null));
    }

    @Nullable
    public static GTItemHandler entityItemHandler(@Nullable Entity entity, @Nullable Direction side) {
        return entity == null
                ? null
                : ItemHandlerAdapters.fromNative(
                        entity.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElse(null));
    }

    @Nullable
    public static IFluidHandler fluidHandler(Level level, BlockPos pos, @Nullable Direction side) {
        BlockEntity entity = level.getBlockEntity(pos);
        return entity == null ? null : entity.getCapability(ForgeCapabilities.FLUID_HANDLER, side).orElse(null);
    }

    @Nullable
    public static IFluidHandler fluidHandler(@Nullable BlockEntity entity, @Nullable Direction side) {
        return entity == null ? null : entity.getCapability(ForgeCapabilities.FLUID_HANDLER, side).orElse(null);
    }

    @Nullable
    public static IFluidHandler fluidHandler(
            Level level, BlockPos pos, BlockState state, @Nullable BlockEntity entity, @Nullable Direction side) {
        return entity == null ? null : entity.getCapability(ForgeCapabilities.FLUID_HANDLER, side).orElse(null);
    }

    @Nullable
    public static GTEnergyStorage energyStorage(Level level, BlockPos pos, @Nullable Direction side) {
        BlockEntity entity = level.getBlockEntity(pos);
        return entity == null
                ? null
                : EnergyAdapters.fromNative(entity.getCapability(ForgeCapabilities.ENERGY, side).orElse(null));
    }

    @Nullable
    public static GTEnergyStorage energyStorage(@Nullable BlockEntity entity, @Nullable Direction side) {
        return entity == null
                ? null
                : EnergyAdapters.fromNative(entity.getCapability(ForgeCapabilities.ENERGY, side).orElse(null));
    }
//?}
}
