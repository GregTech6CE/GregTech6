package gregtech.content.item;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.fluid.GTFluidHandlerItemStack;
import gregtech.bridge.item.GTBlockItem;
import gregtech.bridge.item.TooltipItem;
import gregtech.bridge.stack.StackCompat;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidHazards;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidHandlerItem;
import gregtech.engine.fluid.PortableFluidContainerSpec;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Finite, persistent fluid storage. Both machine interaction and automation use the same handler. */
public final class PortableFluidContainerItem extends GTBlockItem
        implements gregtech.engine.inventory.ContainerShapeLike, TooltipItem {
    private final PortableFluidContainerSpec spec;

    public PortableFluidContainerItem(
            net.minecraft.world.level.block.Block block, PortableFluidContainerSpec spec, Properties properties) {
        super(block, properties);
        this.spec = spec;
    }

    public PortableFluidContainerSpec spec() {
        return spec;
    }

    @Override
    public String shapeId() {
        return spec.shapeId();
    }

    @Override
    public GTFluidHandlerItem createFluidHandler(ItemStack stack) {
        return new VesselFluidHandler(stack);
    }

    public GTFluidHandlerItem handler(ItemStack stack) {
        return createFluidHandler(stack);
    }

    private final class VesselFluidHandler extends GTFluidHandlerItemStack {
        VesselFluidHandler(ItemStack container) {
            super(container, spec.capacity());
        }

        @Override
        public boolean canFillFluidType(FluidAmount fluid) {
            return accepts(fluid);
        }

        @Override
        public int getTankCapacity(int tank) {
            return gregtech.content.tool.PortableContainerLimits.capacity(container, spec);
        }

        @Override
        public int fill(FluidAmount fluid, FluidAction action) {
            int availableCapacity = Math.max(0, getTankCapacity(0) - getFluid().amountInt());
            if (availableCapacity == 0 || fluid == null || fluid.isEmpty()) return 0;
            return super.fill(fluid.withAmount(Math.min(availableCapacity, fluid.amount())), action);
        }
    }

    public boolean accepts(FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return false;
        var target = fluid.fluid();
        if (FluidHazards.isPowerConducting(target)) return false;
        long temperature = FluidHazards.temperature(target, FluidCompat.temperature(fluid));
        return spec.accepts(
                (int) Math.min(Integer.MAX_VALUE, temperature),
                FluidHazards.isGas(target),
                FluidHazards.isAcid(target),
                FluidHazards.isMagic(target),
                FluidHazards.isPlasma(target));
    }

    /** Only GT6 cup, jug and thermos implement the food-vessel interfaces. */
    public boolean drinkVessel() {
        return shapeId().equals("cup") || shapeId().equals("jug") || shapeId().equals("thermos");
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        // Fluid transfer is handled first by block handlers or onItemUseFirst; normal use must remain available to
        // drink and failed fluid interactions must not place non-drink vessels as blocks.
        if (context.getPlayer() != null
                && !context.getPlayer().isShiftKeyDown()
                && (drinkVessel() || PortableFluidItemUse.blocksAccidentalPlacement(context))) {
            return InteractionResult.PASS;
        }
        return super.useOn(context);
    }

    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(
            Level level, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown() && drinkVessel() && stack.getCount() == 1) {
            var hit = getPlayerPOVHitResult(level, player, net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY);
            if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
                var pos = hit.getBlockPos();
                var fluid = level.getFluidState(pos);
                var container = StackCompat.fluidHandler(stack.copyWithCount(1));
                if (fluid.isSource()
                        && container != null
                        && level.mayInteract(player, pos)
                        && player.mayUseItemAt(pos, hit.getDirection(), stack)
                        && container.fill(FluidAmount.of(fluid.getType(), 1000), GTFluidHandler.FluidAction.SIMULATE)
                                == 1000) {
                    if (level.isClientSide) return net.minecraft.world.InteractionResultHolder.success(stack);
                    // The platform transaction removes a source only after the full bucket fits.
                    var pickedUp =
                            FluidCompat.tryPickUpFluid(stack.copyWithCount(1), player, level, pos, hit.getDirection());
                    if (pickedUp.success())
                        return net.minecraft.world.InteractionResultHolder.success(pickedUp.result());
                }
            }
        }
        if (!drinkVessel()
                || stack.getCount() != 1
                || !gregtech.content.food.GTDrinks.canDrink(player, StackCompat.fluidContained(stack)))
            return net.minecraft.world.InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        return net.minecraft.world.InteractionResultHolder.consume(stack);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        var row = gregtech.content.food.GTDrinks.rowFor(StackCompat.fluidContained(stack));
        return row != null && row.useAction().equals("eat") ? UseAnim.EAT : UseAnim.DRINK;
    }

    @Override
    protected int onGetUseDuration(
            ItemStack stack, @javax.annotation.Nullable net.minecraft.world.entity.LivingEntity entity) {
        var row = gregtech.content.food.GTDrinks.rowFor(StackCompat.fluidContained(stack));
        return Math.max(32, row == null ? 32 : row.foodLevel() * 8);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, net.minecraft.world.entity.LivingEntity entity) {
        if (level.isClientSide
                || !drinkVessel()
                || stack.getCount() != 1
                || !(entity instanceof net.minecraft.world.entity.player.Player player)) return stack;
        var tank = StackCompat.fluidHandler(stack);
        if (tank == null) return stack;
        var portion = tank.drain(250, GTFluidHandler.FluidAction.SIMULATE);
        if (gregtech.content.food.GTDrinks.drink(player, portion)) {
            tank.drain(250, GTFluidHandler.FluidAction.EXECUTE);
        }
        return tank.getContainer();
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return PortableFluidItemUse.onItemUseFirst(context);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        var fluid = StackCompat.fluidContained(stack);
        tooltip.add(gregtech.client.TooltipHelper.stat(
                "tooltip.gt6ce.portable_fluid.contents",
                net.minecraft.ChatFormatting.AQUA,
                fluid.isEmpty() ? Component.translatable("tooltip.gt6ce.portable_fluid.empty") : fluid.displayName(),
                fluid.amount(),
                gregtech.content.tool.PortableContainerLimits.capacity(stack, spec)));
        if (gregtech.content.tool.PortableContainerLimits.adjustable(spec))
            tooltip.add(Component.translatable("tooltip.gt6ce.portable_fluid.limit_use")
                    .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        tooltip.add(gregtech.client.TooltipHelper.stat(
                "tooltip.gt6ce.portable_fluid.temperature", net.minecraft.ChatFormatting.GOLD, spec.maxTemperature()));
        tooltip.add(Component.translatable("tooltip.gt6ce.portable_fluid.use")
                .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }
}
