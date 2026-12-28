package gregtech.content.block.machine;

import gregtech.bridge.item.GTBlockItem;
import gregtech.bridge.item.TooltipItem;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.fluid.OriginalFluidDisplayRules;
import gregtech.content.registry.GTFluidType;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.CreativeFluidTankInteraction;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidUnits;
import gregtech.engine.fluid.GTFluidHandlerItem;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * Handheld creative infinite fluid tank block item.
 *
 * <p>When carrying a locked fluid, right-clicking a GT6CE tank, machine, pipe, crucible, or
 * attachment fills it without consuming the tank; sneaking or clicking a non-fluid block places
 * the pre-filled tank in the world.</p>
 */
public final class CreativeFluidTankBlockItem extends GTBlockItem implements TooltipItem {
    public CreativeFluidTankBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return CreativeFluidTankData.hasFluid(stack) ? 1 : super.getMaxStackSize(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        FluidAmount fluid = CreativeFluidTankData.readCurrent(stack);
        if (fluid.isEmpty()) return super.getName(stack);
        var entry = GTFluids.entryForFluid(fluid.fluid());
        Component fluidName = entry == null
                ? fluid.displayName()
                : GTFluidType.describe(entry, RegisteredFluids.sanitizePath(entry.registryName()));
        return Component.translatable("block.gt6ce.creative_fluid_tank.filled", fluidName);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return CreativeFluidTankInteraction.useFirst(stack, context);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (CreativeFluidTankInteraction.blocksPlacementOnCover(context.getItemInHand(), context)) {
            return InteractionResult.PASS;
        }
        return super.useOn(context);
    }

    @Override
    public void appendTooltip(
            ItemStack stack,
            @Nullable Level level,
            @Nullable HolderLookup.Provider registries,
            List<Component> tooltip,
            TooltipFlag flag) {
        FluidAmount fluid = CreativeFluidTankData.read(stack, registries);
        tooltip.add(Component.translatable("gt.lang.pipe.stats.capacity")
                .append(Component.literal("∞ " + FluidUnits.unit()))
                .withStyle(ChatFormatting.AQUA));
        if (fluid.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.gt6ce.creative_fluid_tank.configure")
                    .withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("gt.lang.use.monkey.wrench.to.toggle.auto.outputs")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.addAll(GTFluidType.describeTooltip(fluid, 0, flag.isAdvanced()));
        tooltip.add(Component.translatable(OriginalFluidDisplayRules.PREFIX + "creative_fill")
                .withStyle(ChatFormatting.AQUA));
    }

    @Override
    public GTFluidHandlerItem createFluidHandler(ItemStack stack) {
        return new InexhaustibleTankItemHandler(stack);
    }

    /** Inexhaustible drain-only item capability matching the placed creative tank's contract. */
    private static final class InexhaustibleTankItemHandler implements GTFluidHandlerItem {
        private final ItemStack container;

        InexhaustibleTankItemHandler(ItemStack container) {
            this.container = container;
        }

        @Override
        public ItemStack getContainer() {
            return container;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            FluidAmount fluid = CreativeFluidTankData.readCurrent(container);
            return fluid.isEmpty() ? FluidAmount.EMPTY : fluid.withAmount(Integer.MAX_VALUE);
        }

        @Override
        public int getTankCapacity(int tank) {
            return Integer.MAX_VALUE;
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            return false;
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            if (resource == null || resource.isEmpty()) return FluidAmount.EMPTY;
            FluidAmount resolved = CreativeFluidTankData.readCurrent(container);
            if (resolved.isEmpty() || !resolved.sameFluid(resource)) return FluidAmount.EMPTY;
            return drain(resource.amountInt(), action);
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            if (maxDrain <= 0) return FluidAmount.EMPTY;
            FluidAmount resolved = CreativeFluidTankData.readCurrent(container);
            return resolved.isEmpty() ? FluidAmount.EMPTY : resolved.withAmount(maxDrain);
        }
    }
}
