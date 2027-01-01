package gregtech.content.cover;

import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackData;
import gregtech.engine.fluid.FluidTankGT;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Cover/filter item data on top of the shared {@link StackData} boundary. */
public final class CoverStackData {
    private static final String INTAKE_BATCH = "gt.cover.intake";

    private CoverStackData() {}

    /** GT6 AbstractCoverDefault.getCoverItem retains filter NBT without visuals; CE also keeps
     * {@code gt.cover.inverted} on filter covers so blacklist mode survives removal and reattachment. */
    public static ItemStack detached(ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        var result = stack.copyWithCount(1);
        var tag = StackData.readOrEmpty(result);
        CoverUtilityBehaviors.normalizeDetachedItemFilter(result, tag);
        boolean keepInverted = tag.getBoolean("gt.cover.inverted") && CoverUtilityBehaviors.isFilterCover(result);
        for (String key : new String[] {
            ComponentCoverRuntime.VISUAL,
            ComponentCoverRuntime.SLOT,
            "gt.cover.inverted",
            "gt.cover.strong",
            "gt.logistics.value",
            PanelCoverRuntime.VALUE,
            PanelCoverRuntime.STYLE,
            PanelCoverRuntime.RESET,
            PanelCoverRuntime.COUNTDOWN
        }) tag.remove(key);
        if (keepInverted) tag.putBoolean("gt.cover.inverted", true);
        StackData.write(result, tag);
        return result;
    }

    public static boolean has(ItemStack stack) {
        return StackData.hasAnyData(stack);
    }

    public static boolean hasIntakeBatch(@Nullable CompoundTag tag) {
        return tag != null
                && tag.contains(INTAKE_BATCH)
                && tag.getCompound(INTAKE_BATCH).getLong("Amount") > 0;
    }

    public static FluidTankGT intakeBatch(@Nullable CompoundTag tag, HolderLookup.Provider lookup) {
        var tank = new FluidTankGT(CoverAttachmentBehaviors.FLUID_BLOCK_AMOUNT);
        if (hasIntakeBatch(tag)) NbtCompat.readTank(tank, tag.getCompound(INTAKE_BATCH), lookup);
        return tank;
    }

    public static void saveIntakeBatch(ItemStack stack, FluidTankGT tank, HolderLookup.Provider lookup) {
        var tag = readOrEmpty(stack);
        if (tank.isEmpty()) tag.remove(INTAKE_BATCH);
        else {
            var saved = new CompoundTag();
            NbtCompat.writeTank(tank, saved, lookup);
            tag.put(INTAKE_BATCH, saved);
        }
        write(stack, tag);
    }

    public static CompoundTag read(ItemStack stack) {
        return StackData.read(stack);
    }

    public static CompoundTag readOrEmpty(ItemStack stack) {
        return StackData.readOrEmpty(stack);
    }

    public static void write(ItemStack stack, CompoundTag tag) {
        StackData.write(stack, tag);
    }

    public static void putInt(ItemStack stack, String key, int value) {
        StackData.putInt(stack, key, value);
    }

    public static void putBoolean(ItemStack stack, String key, boolean value) {
        StackData.putBoolean(stack, key, value);
    }

    /** Original cover/filter items always store one specimen; legacy custom tags remain opaque. */
    public static ItemStack readItem(
            CompoundTag tag, @org.jetbrains.annotations.Nullable HolderLookup.Provider lookup) {
        return gregtech.bridge.stack.NbtCompat.readItem(tag, lookup);
    }
}
