package gregtech.content.item;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.item.GTBlockItem;
import gregtech.bridge.item.TooltipItem;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.block.energy.ChemicalBatteryBlock;
import gregtech.content.energy.PortableBatterySpec;
import gregtech.engine.energy.item.IItemEnergy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;

/** A passive placed battery and the very same charged inventory item (TileEntityBase08Battery). */
public class ChemicalBatteryItem extends GTBlockItem implements IItemEnergy, TooltipItem {
    public static final String CHARGE = "gt.charge";

    public ChemicalBatteryItem(ChemicalBatteryBlock block) {
        super(block, new Properties().stacksTo(16));
    }

    public PortableBatterySpec spec() {
        return ((ChemicalBatteryBlock) getBlock()).spec();
    }

    public long stored(ItemStack stack) {
        return Math.max(
                0, Math.min(spec().capacity(), StackData.readOrEmpty(stack).getLong(CHARGE)));
    }

    public void setCharge(ItemStack stack, long energy) {
        long charge = Math.max(0, Math.min(spec().capacity(), energy));
        StackData.update(stack, tag -> {
            if (charge == 0) tag.remove(CHARGE);
            else tag.putLong(CHARGE, charge);
        });
        StackCompat.setMaxStackSize(stack, charge > 0 ? 1 : 16);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return stored(stack) > 0 ? 1 : StackCompat.maxStackSizeOr(stack, 16);
    }

    @Override
    protected void onVerifyComponentsAfterLoad(ItemStack stack) {
        setCharge(stack, stored(stack));
    }

    @Override
    public InteractionResult place(BlockPlaceContext ctx) {
        return ctx.getPlayer() != null && ctx.getPlayer().isShiftKeyDown() ? super.place(ctx) : InteractionResult.PASS;
    }

    @Override
    public boolean isEnergyType(ItemStack s, EnergyType type) {
        return type == spec().energyType();
    }

    @Override
    public long getEnergyCapacity(ItemStack s, EnergyType type) {
        return isEnergyType(s, type) ? spec().capacity() : 0;
    }

    @Override
    public long getEnergyStored(ItemStack s, EnergyType type) {
        return isEnergyType(s, type) ? stored(s) : 0;
    }

    @Override
    public boolean canEnergyInjection(ItemStack stack, EnergyType type, long size) {
        return isEnergyType(stack, type)
                && stack.getCount() == 1
                && size >= spec().minimumPacket()
                && size <= spec().maximumPacket();
    }

    @Override
    public boolean canEnergyExtraction(ItemStack stack, EnergyType type, long size) {
        return canEnergyInjection(stack, type, size);
    }

    private long packet(ItemStack s, EnergyType type, long size, long amount) {
        if (!isEnergyType(s, type) || s.getCount() != 1 || amount < 1 || size == Long.MIN_VALUE) return 0;
        size = Math.abs(size);
        return size >= spec().minimumPacket() && size <= spec().maximumPacket() ? size : 0;
    }

    @Override
    public long doEnergyInjection(
            EnergyType type, ItemStack stack, long size, long amount, Level level, BlockPos pos, boolean execute) {
        long packet = packet(stack, type, size, amount), stored = stored(stack);
        if (packet == 0 || stored >= spec().capacity()) return 0;
        // GT6 accepts the final packet even when it does not completely fit; excess is discarded.
        long accepted = gregtech.content.energy.ItemBatteryRules.injectionPackets(
                spec().capacity(), stored, spec().voltage(), packet, amount);
        if (execute) setCharge(stack, stored + accepted * packet);
        return accepted;
    }

    @Override
    public long doEnergyExtraction(
            EnergyType type, ItemStack stack, long size, long amount, Level level, BlockPos pos, boolean execute) {
        long packet = packet(stack, type, size, amount);
        if (packet == 0) return 0;
        long accepted = gregtech.content.energy.ItemBatteryRules.extractionPackets(
                stored(stack), spec().voltage(), packet, amount);
        if (execute && accepted > 0) setCharge(stack, stored(stack) - accepted * packet);
        return accepted;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return stored(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return (int) (13 * stored(stack) / spec().capacity());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return spec().color();
    }

    @Override
    public void appendTooltip(
            ItemStack stack, @javax.annotation.Nullable Level level, List<Component> tip, TooltipFlag flags) {
        gregtech.client.TooltipHelper.appendPortableBattery(
                stored(stack),
                spec().capacity(),
                spec().minimumPacket(),
                spec().maximumPacket(),
                spec().energyType().name(),
                tip);
        tip.add(Component.translatable("tooltip.gt6ce.chemical_battery.place")
                .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }
}
