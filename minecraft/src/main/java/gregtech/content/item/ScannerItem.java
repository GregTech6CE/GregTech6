/*
 * Energy behavior adapted from GregTech-6 Team / Gregorius Techneticies,
 * MultiItemRandomTools, EnergyStat and EnergyStatDebug, LGPL-3.0-or-later.
 */
package gregtech.content.item;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.stack.StackData;
import gregtech.content.data.GregTechTags;
import gregtech.content.item.behavior.BehaviorCropnalyzer;
import gregtech.content.item.behavior.BehaviorScanner;
import gregtech.content.item.behavior.ItemBehaviors;
import gregtech.engine.energy.item.IItemEnergy;
import gregtech.engine.tool.ScannerEnergyRules;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Original scanner identities share a charge-only EnergyStat; debug has infinite energy. */
public final class ScannerItem extends TechItem implements IItemEnergy {
    private final ScannerEnergyRules.Spec spec;

    public ScannerItem(String name, ScannerEnergyRules.Spec spec, Properties properties) {
        super(name, properties);
        this.spec = java.util.Objects.requireNonNull(spec);
    }

    public ScannerEnergyRules.Spec spec() {
        return spec;
    }

    /** Full-charge creative stack for rechargeable scanners; debug scanners need no stored NBT. */
    public ItemStack chargedStack() {
        var stack = new ItemStack(this);
        if (!spec.debug() && spec.capacity() > 0) setCharge(stack, spec.capacity());
        return stack;
    }

    private long stored(ItemStack stack) {
        if (spec.debug()) return 4000000000000000000L;
        CompoundTag tag = StackData.read(stack);
        return tag == null ? 0 : Math.max(0, tag.getLong(ScannerEnergyRules.ENERGY_KEY));
    }

    private void setCharge(ItemStack stack, long charge) {
        StackData.update(stack, tag -> {
            if (charge > 0) tag.putLong(ScannerEnergyRules.ENERGY_KEY, charge);
            else tag.remove(ScannerEnergyRules.ENERGY_KEY);
        });
    }

    /** Creative convenience: rechargeable scanners start fully charged; debug scanners are already infinite. */
    public ItemStack charged() {
        var stack = new ItemStack(this);
        if (!spec.debug() && spec.capacity() > 0) setCharge(stack, spec.capacity());
        return stack;
    }

    /** MultiItem: discharged items stack; charged items do not. */
    @Override
    public int getMaxStackSize(ItemStack stack) {
        return !spec.debug() && stored(stack) > 0 ? 1 : 64;
    }

    @Override
    public boolean isEnergyType(ItemStack stack, EnergyType type) {
        return spec.debug() || type == null || type == GregTechTags.Energy.EU;
    }

    @Override
    public long getEnergyCapacity(ItemStack stack, EnergyType type) {
        return isEnergyType(stack, type) ? spec.capacity() : 0;
    }

    @Override
    public long getEnergyStored(ItemStack stack, EnergyType type) {
        return isEnergyType(stack, type) ? stored(stack) : 0;
    }

    @Override
    public boolean canEnergyInjection(ItemStack stack, EnergyType type, long size) {
        return isEnergyType(stack, type) && spec.acceptsPacket(stack.getCount(), size);
    }

    @Override
    public boolean canEnergyExtraction(ItemStack stack, EnergyType type, long size) {
        return spec.debug();
    }

    @Override
    public long doEnergyInjection(
            EnergyType type, ItemStack stack, long size, long amount, Level level, BlockPos pos, boolean execute) {
        if (!isEnergyType(stack, type)) return 0;
        if (spec.debug()) return amount;
        long stored = stored(stack);
        long accepted = spec.injectionPackets(stack.getCount(), stored, size, amount);
        // EnergyStat stores the last oversized partial packet, without clamping it.
        if (execute && accepted > 0) setCharge(stack, stored + accepted * Math.abs(size));
        return accepted;
    }

    @Override
    public long doEnergyExtraction(
            EnergyType type, ItemStack stack, long size, long amount, Level level, BlockPos pos, boolean execute) {
        return spec.debug() ? amount : 0;
    }

    /** Payment happens after gathering the scan, exactly as Behavior_Scanner/Cropnalyzer do. */
    public boolean useEnergy(ItemStack stack, long cost, Player player) {
        boolean free = spec.debug() || player.getAbilities().instabuild;
        var use = ScannerEnergyRules.use(stored(stack), cost, free);
        if (!free) {
            setCharge(stack, use.remaining());
            player.getInventory().setChanged();
        }
        return use.successful();
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (context.getLevel().isClientSide) {
            // Prediction must neither promote crop scan levels nor spend/send results twice.
            return spec.scansBlocks() || BehaviorCropnalyzer.supports(context.getLevel(), context.getClickedPos())
                    ? InteractionResult.SUCCESS
                    : InteractionResult.PASS;
        }
        var outcome = ItemBehaviors.useOn(
                context.getLevel(),
                context.getClickedPos(),
                context.getClickedFace(),
                context.getPlayer(),
                stack,
                0,
                0,
                0);
        return outcome.acted() ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    private void scanEntity(Player player, Entity entity) {
        if (player instanceof ServerPlayer)
            BehaviorScanner.scanEntity(entity, spec.scanLevel())
                    .ifPresent(line -> player.displayClientMessage(Component.literal(line), false));
    }

    @Override
    public InteractionResult interactLivingEntity(
            ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!spec.scansBlocks()) return InteractionResult.PASS;
        scanEntity(player, target);
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity target) {
        if (!spec.scansBlocks()) return false;
        scanEntity(player, target);
        return true;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return !spec.debug() && stored(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        if (spec.debug()) return 0;
        return (int) (Math.min(spec.capacity(), stored(stack)) * 13 / spec.capacity());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x00CC00;
    }

    @Override
    public void appendTooltip(
            ItemStack stack,
            @org.jetbrains.annotations.Nullable Level level,
            List<Component> tooltip,
            TooltipFlag flag) {
        super.appendTooltip(stack, level, tooltip, flag);
        if (spec.debug()) tooltip.add(Component.translatable("tooltip.gt6ce.scanner.infinite"));
        else
            tooltip.add(Component.translatable(
                    "tooltip.gt6ce.scanner.energy",
                    Math.min(spec.capacity(), stored(stack)),
                    spec.capacity(),
                    spec.voltage()));
        if (spec.scansBlocks()) tooltip.add(Component.translatable("tooltip.gt6ce.scanner.blocks"));
        tooltip.add(Component.translatable("tooltip.gt6ce.scanner.crops"));
    }
}
