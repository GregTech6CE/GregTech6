package gregtech.engine.machine.crucible;

import gregtech.api.material.GTValues;
import gregtech.content.material.Materials;
import gregtech.engine.fluid.FluidContainerInteraction;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.FluidEndpoint;
import gregtech.engine.fluid.MoltenFluidHandler;
import gregtech.engine.fluid.MoltenMaterialUnits;
import gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity;
import gregtech.content.blockentity.machine.LargeCrucibleControllerBlockEntity;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.item.FluidDisplayItemLike;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
//?}
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluids;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Container transfers are claimed on both sides so BucketItem cannot also place world fluid. */
public final class CrucibleContainerInteraction {
    private CrucibleContainerInteraction() {}

    /** Recognizes real containers as well as creative fluid display carriers. */
    public static boolean handles(ItemStack stack) {
        return stack.getItem() instanceof FluidDisplayItemLike
                || stack.is(Items.WATER_BUCKET) || stack.is(Items.LAVA_BUCKET) || stack.is(Items.BUCKET)
                || stack.is(Items.HONEY_BOTTLE) || stack.is(Items.MILK_BUCKET)
                || stack.is(Items.POWDER_SNOW_BUCKET) || stack.getItem() instanceof MobBucketItem
                || FluidUtil.getFluidHandler(stack).isPresent();
    }

    /** Player-aware variant kept for callers; display carriers pour in both Creative and Survival. */
    public static boolean handles(Player player, ItemStack stack) {
        return handles(stack);
    }

    public static InteractionResult interact(SmeltingCrucibleBlockEntity crucible, Player player,
            InteractionHand hand, BlockPos hitPos) {
        var held = player.getItemInHand(hand);
        if (!handles(player, held)) return InteractionResult.PASS;
        if (player.level().isClientSide) return InteractionResult.SUCCESS;
        var clicked = FluidEndpoint.capture(player.level(), hitPos, null);
        if (clicked == null) return InteractionResult.FAIL;
        var original = held.copy();
        BooleanSupplier selected = () -> (!(crucible instanceof LargeCrucibleControllerBlockEntity large)
                || large.isStructureOk()) && clicked.isCurrent() && !crucible.isRemoved()
                && (!(clicked.owner() instanceof MultiblockPortBlockEntity port) || port.crucibleController() == crucible)
                && player.getItemInHand(hand) == held && ItemStack.matches(held, original);
        boolean honey = held.is(Items.HONEY_BOTTLE), snow = held.is(Items.POWDER_SNOW_BUCKET);
        boolean milk = held.is(Items.MILK_BUCKET);
        boolean mob = held.getItem() instanceof MobBucketItem;
        boolean water = held.is(Items.WATER_BUCKET) || mob;
        boolean lava = held.is(Items.LAVA_BUCKET);
        if (!(honey || snow || milk || water || lava)) {
            boolean display = held.getItem() instanceof FluidDisplayItemLike;
            if (!display && transfer(crucible, player, hand, held, selected, false))
                return InteractionResult.CONSUME;
            return transfer(crucible, player, hand, held, selected, true)
                    ? InteractionResult.CONSUME : InteractionResult.FAIL;
        }
        if (!selected.getAsBoolean()) return InteractionResult.FAIL;
        Runnable exchange = () -> FluidContainerInteraction.applyResult(player, hand, held,
                new ItemStack(honey ? Items.GLASS_BOTTLE : Items.BUCKET), true);
        boolean accepted;
        if (snow) {
            accepted = crucible.addMaterialStacks(
                    List.of(CrucibleMaterialStack.of(Materials.Snow, GTValues.U)), 272, exchange);
        } else if (honey || milk) {
            var material = honey ? Materials.Honey : Materials.Milk;
            int amount = honey ? 250 : 1000;
            var ratio = MoltenMaterialUnits.BUCKET;
            accepted = crucible.exchangeContainerMaterial(material, amount, 300, ratio, true, exchange);
        } else {
            var fluid = new FluidStack(lava ? Fluids.LAVA : Fluids.WATER, 1000);
            var material = MoltenFluidHandler.material(fluid);
            accepted = crucible.exchangeContainerMaterial(material, 1000, fluid.getFluid().getFluidType().getTemperature(fluid),
                    MoltenFluidHandler.ratio(material, fluid), true, exchange);
        }
        if (!accepted) return InteractionResult.FAIL;
        // Preserve vanilla bucket entity data, names and bucket-spawn behavior without placing water.
        if (original.getItem() instanceof MobBucketItem bucket)
            bucket.checkExtraContent(player, player.level(), original, hitPos.above());
        var sound = honey ? SoundEvents.BOTTLE_EMPTY : snow ? SoundEvents.BUCKET_EMPTY_POWDER_SNOW
                : mob ? SoundEvents.BUCKET_EMPTY_FISH : lava ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY;
        player.level().playSound(null, hitPos, sound, SoundSource.BLOCKS, 1, 1);
        player.level().gameEvent(player, GameEvent.FLUID_PLACE, hitPos);
        player.awardStat(Stats.ITEM_USED.get(original.getItem()));
        return InteractionResult.CONSUME;
    }

    /**
     * Real containers exchange like a survival bucket in both game modes. A display item only pours
     * out and stays in hand, so it never turns into the fluid it stands for.
     */
    private static boolean transfer(SmeltingCrucibleBlockEntity crucible, Player player,
            InteractionHand hand, ItemStack held, BooleanSupplier selected, boolean pouring) {
        if (!selected.getAsBoolean()) return false;
        var item = FluidUtil.getFluidHandler(held.copyWithCount(1)).orElse(null);
        if (item == null) return false;
        FluidStack moved = exchangeOne(crucible, item, pouring, selected,
                result -> FluidContainerInteraction.applyResult(player, hand, held, result, pouring));
        if (moved.isEmpty()) return false;
        var sound = FluidCompat.bucketSound(moved, pouring);
        if (sound != null)
            player.level().playSound(null, player.getX(), player.getY() + 0.5, player.getZ(), sound, SoundSource.BLOCKS, 1, 1);
        return true;
    }

    /** Only publish the detached item if the crucible can commit its complete, executed change. */
    public static FluidStack exchangeOne(SmeltingCrucibleBlockEntity crucible, IFluidHandlerItem itemCopy,
            boolean pouring, BooleanSupplier stillSelected, Consumer<ItemStack> publish) {
        FluidStack moved = new MoltenFluidHandler(crucible).stageContainerTransfer(itemCopy, pouring);
        if (moved.isEmpty()) return FluidStack.EMPTY;
        ItemStack result = itemCopy.getContainer();
        var material = MoltenFluidHandler.material(moved);
        var ratio = MoltenFluidHandler.ratio(material, moved);
        long temperature = pouring ? moved.getFluid().getFluidType().getTemperature(moved) : 0;
        return stillSelected.getAsBoolean() && crucible.exchangeContainerMaterial(material, moved.getAmount(),
                temperature, ratio, pouring, () -> publish.accept(result)) ? moved : FluidStack.EMPTY;
    }
}
