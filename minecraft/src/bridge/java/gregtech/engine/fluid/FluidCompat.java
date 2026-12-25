package gregtech.engine.fluid;

import gregtech.engine.stack.StackCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.minecraft.world.item.alchemy.PotionContents;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.common.SoundActions;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}

/** Thin fluid helpers shared across containers, menus, and packets on 1.20.1 / 1.21.1. */
public final class FluidCompat {
    public static final IFluidHandler.FluidAction SIMULATE = IFluidHandler.FluidAction.SIMULATE;
    public static final IFluidHandler.FluidAction EXECUTE = IFluidHandler.FluidAction.EXECUTE;
    public static final GTFluidHandler.FluidAction GT_SIMULATE = GTFluidHandler.FluidAction.SIMULATE;
    public static final GTFluidHandler.FluidAction GT_EXECUTE = GTFluidHandler.FluidAction.EXECUTE;

    /** Result of a container fluid transfer or world pickup/placement operation. */
    public record TransferResult(boolean success, ItemStack result) {}

    private FluidCompat() {}

    // --- Bridge conversions between FluidAmount/FluidKey and native FluidStack ---

    public static FluidStack toNative(@Nullable FluidAmount amount) {
        return amount == null || amount.isEmpty() ? FluidStack.EMPTY : amount.key().toNative(amount.amountInt());
    }

    public static FluidStack toNative(@Nullable FluidKey key, int amount) {
        return key == null || key.isEmpty() || amount <= 0 ? FluidStack.EMPTY : key.toNative(amount);
    }

    public static FluidAmount fromNative(@Nullable FluidStack stack) {
        if (stack == null || stack.isEmpty()) return FluidAmount.EMPTY;
        return FluidAmount.of(FluidKey.fromNative(stack), stack.getAmount());
    }

    public static FluidKey keyFromNative(@Nullable FluidStack stack) {
        return FluidKey.fromNative(stack);
    }

    // --- Version-neutral FluidAmount helpers ---

    public static FluidAmount of(@Nullable Fluid fluid, long amount) {
        return FluidAmount.of(fluid, amount);
    }

    public static FluidAmount copyWithAmount(@Nullable FluidAmount stack, long amount) {
        return stack == null ? FluidAmount.EMPTY : stack.withAmount(amount);
    }

    public static FluidAmount withFluid(@Nullable FluidAmount stack, @Nullable Fluid fluid) {
        return stack == null ? FluidAmount.EMPTY : stack.withFluid(fluid);
    }

    public static String metadataKey(@Nullable FluidAmount stack) {
        return stack == null ? "" : stack.metadataKey();
    }

    public static @Nullable Object dataKey(@Nullable FluidAmount stack) {
        return stack == null ? null : stack.dataKey();
    }

    public static boolean sameFluid(@Nullable FluidAmount first, @Nullable FluidAmount second) {
        return first != null && first.sameFluid(second);
    }

    public static boolean matches(@Nullable FluidAmount first, @Nullable FluidAmount second) {
        if (first == null || first.isEmpty()) return second == null || second.isEmpty();
        return second != null && first.equals(second);
    }

    public static int hashFluid(@Nullable FluidAmount stack) {
        return stack == null || stack.isEmpty() ? 0 : stack.hashCode();
    }

    // --- FluidType property queries ---

    public static boolean hasFluidType(@Nullable Fluid fluid) {
        return fluid != null && fluid.getFluidType() != null;
    }

    public static int temperature(@Nullable Fluid fluid) {
        return fluid == null ? 0 : fluid.getFluidType().getTemperature();
    }

    public static int temperature(@Nullable FluidAmount stack) {
        if (stack == null || stack.isEmpty()) return 0;
        FluidStack nativeStack = toNative(stack);
        return nativeStack.getFluid().getFluidType().getTemperature(nativeStack);
    }

    public static int density(@Nullable Fluid fluid) {
        return fluid == null ? 0 : fluid.getFluidType().getDensity();
    }

    public static int density(@Nullable FluidAmount stack) {
        if (stack == null || stack.isEmpty()) return 0;
        FluidStack nativeStack = toNative(stack);
        return nativeStack.getFluid().getFluidType().getDensity(nativeStack);
    }

    public static int lightLevel(@Nullable Fluid fluid) {
        return fluid == null ? 0 : fluid.getFluidType().getLightLevel();
    }

    public static int lightLevel(@Nullable FluidAmount stack) {
        if (stack == null || stack.isEmpty()) return 0;
        FluidStack nativeStack = toNative(stack);
        return nativeStack.getFluid().getFluidType().getLightLevel(nativeStack);
    }

    public static int viscosity(@Nullable Fluid fluid) {
        return fluid == null ? 0 : fluid.getFluidType().getViscosity();
    }

    public static int viscosity(@Nullable FluidAmount stack) {
        if (stack == null || stack.isEmpty()) return 0;
        FluidStack nativeStack = toNative(stack);
        return nativeStack.getFluid().getFluidType().getViscosity(nativeStack);
    }

    public static boolean isLighterThanAir(@Nullable Fluid fluid) {
        return fluid != null && fluid.getFluidType().isLighterThanAir();
    }

    public static String descriptionId(@Nullable Fluid fluid) {
        return fluid == null ? "" : fluid.getFluidType().getDescriptionId();
    }

    public static Component displayName(@Nullable Fluid fluid) {
        return fluid == null || fluid == Fluids.EMPTY ? Component.empty() : fluid.getFluidType().getDescription();
    }

    public static Component displayName(@Nullable FluidAmount stack) {
        return stack == null || stack.isEmpty() ? Component.empty() : stack.displayName();
    }

    public static @Nullable SoundEvent bucketSound(@Nullable FluidAmount stack, boolean empty) {
        if (stack == null || stack.isEmpty()) return null;
        return bucketSound(toNative(stack), empty);
    }

    // --- FluidUtil wrappers ---

    public static @Nullable GTFluidHandler worldFluidHandler(Level level, BlockPos pos, @Nullable Direction side) {
//? if >=1.21.1 {
        /*return FluidAdapters.fromNative(FluidUtil.getFluidHandler(level, pos, side).orElse(null));
*///?} else {
        return FluidAdapters.fromNative(FluidUtil.getFluidHandler(level, pos, side).resolve().orElse(null));
//?}
    }

    public static TransferResult tryEmptyContainer(
            ItemStack container,
            @Nullable GTFluidHandler destination,
            int maxAmount,
            @Nullable Player player,
            boolean doDrain) {
        if (destination == null) return new TransferResult(false, container);
        var res = FluidUtil.tryEmptyContainer(
                container, FluidAdapters.toNative(destination), maxAmount, player, doDrain);
        return new TransferResult(res.isSuccess(), res.getResult());
    }

    public static TransferResult tryFillContainer(
            ItemStack container,
            @Nullable GTFluidHandler source,
            int maxAmount,
            @Nullable Player player,
            boolean doFill) {
        if (source == null) return new TransferResult(false, container);
        var res = FluidUtil.tryFillContainer(container, FluidAdapters.toNative(source), maxAmount, player, doFill);
        return new TransferResult(res.isSuccess(), res.getResult());
    }

    public static FluidAmount tryFluidTransfer(
            @Nullable GTFluidHandler destination,
            @Nullable GTFluidHandler source,
            int maxAmount,
            boolean doTransfer) {
        if (destination == null || source == null) return FluidAmount.EMPTY;
        return fromNative(FluidUtil.tryFluidTransfer(
                FluidAdapters.toNative(destination), FluidAdapters.toNative(source), maxAmount, doTransfer));
    }

    public static TransferResult tryPickUpFluid(
            ItemStack emptyContainer, @Nullable Player player, Level level, BlockPos pos, Direction side) {
        var res = FluidUtil.tryPickUpFluid(emptyContainer, player, level, pos, side);
        return new TransferResult(res.isSuccess(), res.getResult());
    }

    public static TransferResult tryPlaceFluid(
            @Nullable Player player,
            Level level,
            InteractionHand hand,
            BlockPos pos,
            ItemStack container,
            @Nullable FluidAmount resource) {
        var res = FluidUtil.tryPlaceFluid(player, level, hand, pos, container, toNative(resource));
        return new TransferResult(res.isSuccess(), res.getResult());
    }

    /** Encodes an optional (possibly empty) {@link FluidAmount} using the identical wire format. */
    public static void writeFluid(FriendlyByteBuf buf, @Nullable FluidAmount stack) {
        writeFluid(buf, toNative(stack));
    }

    /** Encodes an optional (possibly empty) {@link FluidAmount} using the identical wire format. */
    public static void writeFluidAmount(FriendlyByteBuf buf, @Nullable FluidAmount stack) {
        writeFluid(buf, toNative(stack));
    }

    /** Decodes an optional (possibly empty) {@link FluidAmount} using the identical wire format. */
    public static FluidAmount readFluidAmount(FriendlyByteBuf buf) {
        return fromNative(readFluid(buf));
    }

    /** Creates a plain {@link FluidStack} for {@code fluid}, or {@link FluidStack#EMPTY} if null/non-positive. */
    public static FluidStack of(@Nullable Fluid fluid, int amount) {
        return fluid == null || amount <= 0 ? FluidStack.EMPTY : new FluidStack(fluid, amount);
    }

    /** Copies {@code stack} with a new millibucket amount without mutating the source stack. */
    public static FluidStack copyWithAmount(FluidStack stack, int amount) {
        if (stack.isEmpty() || amount <= 0) return FluidStack.EMPTY;
        FluidStack copy = stack.copy();
        copy.setAmount(amount);
        return copy;
    }

    /** Copies {@code stack} with a replacement {@link Fluid}, preserving amount and data components / NBT. */
    public static FluidStack withFluid(FluidStack stack, Fluid fluid) {
        if (stack.isEmpty()) return FluidStack.EMPTY;
//? if >=1.21.1 {
        /*return new FluidStack(fluid.builtInRegistryHolder(), stack.getAmount(), stack.getComponentsPatch());
*///?} else {
        return new FluidStack(fluid, stack.getAmount(), stack.getTag() == null ? null : stack.getTag().copy());
//?}
    }

    /** Stable serialization key and value-equality key for fluid data components / NBT. */
//? if >=1.21.1 {
    /*public static String metadataKey(FluidStack stack) {
        return String.valueOf(stack.getComponentsPatch());
    }

    public static @Nullable Object dataKey(FluidStack stack) {
        return stack.getComponentsPatch();
    }
*///?} else {
    public static String metadataKey(FluidStack stack) {
        return stack.hasTag() ? stack.getTag().toString() : "";
    }

    public static @Nullable Object dataKey(FluidStack stack) {
        return stack.getTag();
    }
//?}

    /** Creates a plain vanilla water bottle item stack. */
    public static ItemStack waterBottle() {
//? if >=1.21.1 {
        /*return PotionContents.createItemStack(Items.POTION, Potions.WATER);
*///?} else {
        return PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WATER);
//?}
    }

    /** Returns true when {@code stack} is a plain vanilla water potion bottle. */
    public static boolean isWaterPotion(ItemStack stack) {
        return stack.is(Items.POTION) && StackCompat.sameItem(stack, waterBottle());
    }

    /** Extracts the fluid carried by a vanilla {@link BucketItem}. */
    public static Fluid bucketFluid(BucketItem bucket) {
//? if >=1.21.1 {
        /*return bucket.content;
*///?} else {
        return bucket.getFluid();
//?}
    }

    /** Resolves the fluid type's bucket empty or fill sound, or {@code null} when unset. */
    public static SoundEvent bucketSound(FluidStack stack, boolean empty) {
        return stack.getFluid().getFluidType().getSound(
                stack, empty ? SoundActions.BUCKET_EMPTY : SoundActions.BUCKET_FILL);
    }

    /** Same fluid and same data components / NBT tag, ignoring stack amount. */
    public static boolean sameFluid(FluidStack first, FluidStack second) {
        return StackCompat.sameFluid(first, second);
    }

    /** Same fluid, same data components / NBT tag, and identical amount. */
    public static boolean matches(FluidStack first, FluidStack second) {
//? if >=1.21.1 {
        /*return FluidStack.matches(first, second);
*///?} else {
        return first.isFluidStackIdentical(second);
//?}
    }

    /** Stable hash matching {@link #matches(FluidStack, FluidStack)} across 1.20.1 / 1.21.1. */
    public static int hashFluid(FluidStack stack) {
//? if >=1.21.1 {
        /*int hash = FluidStack.hashFluidAndComponents(stack);
        return 31 * hash + stack.getAmount();
*///?} else {
        int hash = 31 * stack.getFluid().hashCode()
                + (stack.getTag() == null ? 0 : stack.getTag().hashCode());
        return 31 * hash + stack.getAmount();
//?}
    }

    /** Encodes an optional (possibly empty) {@link FluidStack} onto a menu/packet buffer. */
//? if >=1.21.1 {
    /*public static void writeFluid(FriendlyByteBuf buf, FluidStack stack) {
        if (!(buf instanceof net.minecraft.network.RegistryFriendlyByteBuf registryBuf)) {
            throw new IllegalArgumentException("FluidStack stream codec requires RegistryFriendlyByteBuf");
        }
        FluidStack.OPTIONAL_STREAM_CODEC.encode(registryBuf, stack);
    }

    public static FluidStack readFluid(FriendlyByteBuf buf) {
        if (!(buf instanceof net.minecraft.network.RegistryFriendlyByteBuf registryBuf)) {
            throw new IllegalArgumentException("FluidStack stream codec requires RegistryFriendlyByteBuf");
        }
        return FluidStack.OPTIONAL_STREAM_CODEC.decode(registryBuf);
    }
*///?} else {
    public static void writeFluid(FriendlyByteBuf buf, FluidStack stack) {
        buf.writeFluidStack(stack);
    }

    public static FluidStack readFluid(FriendlyByteBuf buf) {
        return buf.readFluidStack();
    }
//?}
}
