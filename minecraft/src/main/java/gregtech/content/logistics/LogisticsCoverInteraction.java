package gregtech.content.logistics;

import gregtech.bridge.stack.StackData;
import gregtech.content.cover.CoverPlacement;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.cover.UtilityCoverInteraction.FilterSample;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;

/** GT6 logistics-cover placement and the item/fluid filter, priority, and quota controls. */
public final class LogisticsCoverInteraction {
    private static final String VALUE = "gt.logistics.value";
    private static final String ITEM_FILTER = "gt.filter.item";
    private static final String FLUID_FILTER = "gt.filter.fluid";

    private LogisticsCoverInteraction() {}

    public static int value(ItemStack cover) {
        return StackData.getInt(cover, VALUE, 0);
    }

    public static int targetStackSize(ItemStack cover) {
        return (value(cover) >> 2) & 127;
    }

    public static ItemStack itemFilter(ItemStack cover, net.minecraft.core.HolderLookup.Provider lookup) {
        var tag = StackData.read(cover);
        return tag != null && tag.contains(ITEM_FILTER)
                ? gregtech.bridge.stack.NbtCompat.readItem(tag.getCompound(ITEM_FILTER), lookup)
                : ItemStack.EMPTY;
    }

    /** GT6 fluid logistics covers store a sample fluid under {@code gt.filter.fluid}. */
    public static FluidAmount fluidFilter(ItemStack cover, net.minecraft.core.HolderLookup.Provider lookup) {
        if (cover == null) return FluidAmount.EMPTY;
        var tag = StackData.read(cover);
        if (tag == null || !tag.contains(FLUID_FILTER)) return FluidAmount.EMPTY;
        FluidAmount filter = gregtech.bridge.stack.NbtCompat.readFluid(tag.getCompound(FLUID_FILTER), lookup);
        return filter == null ? FluidAmount.EMPTY : filter;
    }

    /** Matches current item and damage only; legacy metadata variants may now live in stack data. */
    public static boolean matches(ItemStack filter, ItemStack candidate) {
        return filter.isEmpty()
                || (!candidate.isEmpty()
                        && filter.is(candidate.getItem())
                        && filter.getDamageValue() == candidate.getDamageValue());
    }

    public static FilterSample filterSample(ItemStack installed, ItemStack held) {
        var type = LogisticsCoverType.of(installed);
        if (type == null || !type.filtered()) return null;
        return switch (type.channel()) {
            case ITEM -> FilterSample.from(installed, held, false);
            case FLUID -> FilterSample.from(installed, held, true);
            default -> null;
        };
    }

    /** A filtered item bus keeps its template until another item replaces it. */
    public static boolean setItemFilter(LogisticsCovers covers, Direction face, ItemStack template) {
        ItemStack cover = covers.active(face);
        var type = LogisticsCoverType.of(cover);
        if (!CoverUtilityBehaviors.acceptsItemSample(cover, template)
                || type == null
                || !type.filtered()
                || type.channel() != LogisticsCoverType.Channel.ITEM) return false;
        ItemStack previous = itemFilter(cover, lookup(covers));
        if (!previous.isEmpty()
                && previous.is(template.getItem())
                && previous.getDamageValue() == template.getDamageValue()) return false;
        StackData.update(
                cover,
                tag -> tag.put(
                        ITEM_FILTER,
                        gregtech.bridge.stack.NbtCompat.saveItem(template.copyWithCount(1), lookup(covers))));
        covers.changed();
        return true;
    }

    public static boolean clearItemFilter(LogisticsCovers covers, Direction face) {
        ItemStack cover = covers.active(face);
        var type = LogisticsCoverType.of(cover);
        if (type == null || !type.filtered() || type.channel() != LogisticsCoverType.Channel.ITEM) return false;
        StackData.remove(cover, ITEM_FILTER);
        covers.changed();
        return true;
    }

    /** A filtered fluid bus keeps its sample until another fluid replaces it. */
    public static boolean setFluidFilter(LogisticsCovers covers, Direction face, FluidAmount sample) {
        ItemStack cover = covers.active(face);
        var type = LogisticsCoverType.of(cover);
        if (sample == null
                || sample.isEmpty()
                || type == null
                || !type.filtered()
                || type.channel() != LogisticsCoverType.Channel.FLUID) return false;
        FluidAmount previous = fluidFilter(cover, lookup(covers));
        if (!previous.isEmpty() && previous.fluid() == sample.fluid()) return false;
        StackData.update(
                cover, tag -> tag.put(FLUID_FILTER, gregtech.bridge.stack.NbtCompat.saveFluid(sample, lookup(covers))));
        covers.changed();
        return true;
    }

    public static boolean clearFluidFilter(LogisticsCovers covers, Direction face) {
        ItemStack cover = covers.active(face);
        var type = LogisticsCoverType.of(cover);
        if (type == null || !type.filtered() || type.channel() != LogisticsCoverType.Channel.FLUID) return false;
        StackData.remove(cover, FLUID_FILTER);
        covers.changed();
        return true;
    }

    public static boolean cyclePriority(LogisticsCovers covers, Direction face) {
        ItemStack cover = covers.active(face);
        var type = LogisticsCoverType.of(cover);
        if (type == null || !type.usesPriority()) return false;
        int previousValue = value(cover);
        StackData.putInt(cover, VALUE, (previousValue & ~3) | ((previousValue + 1) & 3));
        covers.changed();
        return true;
    }

    public static boolean cycleTargetStackSize(LogisticsCovers covers, Direction face) {
        ItemStack cover = covers.active(face);
        var type = LogisticsCoverType.of(cover);
        if (type == null || !type.targetStackSize()) return false;
        int previousValue = value(cover);
        int nextTargetSize = (targetStackSize(cover) + 1) % 65;
        StackData.putInt(cover, VALUE, (previousValue & 3) | (nextTargetSize << 2));
        covers.changed();
        return true;
    }

    private static void describe(Player player, ItemStack cover) {
        var type = LogisticsCoverType.of(cover);
        if (type != null && type.usesPriority())
            player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable(
                            "message.gt6ce.logistics_cover.priority", type.effectivePriority(value(cover))),
                    false);
        if (type != null && type.targetStackSize())
            player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable(
                            "message.gt6ce.logistics_cover.target_stacksize", targetStackSize(cover)),
                    false);
    }

    /** An occupied connector can veto the tool without charging it or changing the bus. */
    public enum ToolAction {
        PASS, BLOCK, REMOVE, INSPECT, PRIORITY, QUOTA, CLEAR
    }

    public static ToolAction toolAction(LogisticsCovers covers, Direction face, ItemStack held) {
        if (GTToolHelper.matchesTool(held, GTToolType.CROWBAR))
            return covers.get(face).isEmpty() ? ToolAction.PASS : ToolAction.REMOVE;
        var type = LogisticsCoverType.of(covers.active(face));
        if (type == null) return ToolAction.PASS;
        if (GTToolHelper.isMagnifyingGlass(held)) return ToolAction.INSPECT;
        if (GTToolHelper.isScrewdriver(held)) return type.usesPriority() ? ToolAction.PRIORITY : ToolAction.BLOCK;
        if (GTToolHelper.isWireCutter(held)) return quotaAction(type);
        if (GTToolHelper.isSoftHammer(held)) return type.filtered() ? ToolAction.CLEAR : ToolAction.BLOCK;
        return ToolAction.PASS;
    }

    private static ToolAction quotaAction(LogisticsCoverType type) {
        return type.targetStackSize() ? ToolAction.QUOTA : ToolAction.BLOCK;
    }

    public static int quotaFaces(LogisticsCovers covers) {
        int faces = 0;
        for (var side : Direction.values()) {
            var type = LogisticsCoverType.of(covers.active(side));
            if (type != null && quotaAction(type) == ToolAction.QUOTA) faces |= 1 << side.ordinal();
        }
        return faces;
    }

    public static InteractionResult use(
            LogisticsCoverHost host, Level level, Player player, InteractionHand hand, BlockHitResult hit) {
        return use(
                host,
                level,
                player,
                hand,
                CoverPlacement.coverHit(player, hand, hit).getDirection());
    }

    public static InteractionResult use(
            LogisticsCoverHost host, Level level, Player player, InteractionHand hand, Direction face) {
        BlockEntity owner = (BlockEntity) host;
        if (!player.mayBuild() || !level.mayInteract(player, owner.getBlockPos())) return InteractionResult.FAIL;
        ItemStack held = player.getItemInHand(hand);
        LogisticsCovers covers = host.logisticsCovers();
        LogisticsCoverType heldType = LogisticsCoverType.of(held);
        if (CoverPlacement.placing(player) && heldType != null) {
            if (!covers.canAttach(face, held)) return InteractionResult.FAIL;
            if (!level.isClientSide && covers.attach(face, held) && !player.getAbilities().instabuild) held.shrink(1);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        var action = toolAction(covers, face, held);
        if (action == ToolAction.BLOCK) return InteractionResult.sidedSuccess(level.isClientSide);
        ItemStack installed = covers.active(face);
        if (action != ToolAction.PASS) {
            if (!level.isClientSide) {
                switch (action) {
                    case REMOVE -> {
                        ItemStack removed = covers.remove(face);
                        if (!player.addItem(removed)) player.drop(removed, false);
                    }
                    case PRIORITY -> cyclePriority(covers, face);
                    case QUOTA -> cycleTargetStackSize(covers, face);
                    case CLEAR -> {
                        if (LogisticsCoverType.of(installed).channel() == LogisticsCoverType.Channel.FLUID)
                            clearFluidFilter(covers, face);
                        else clearItemFilter(covers, face);
                    }
                }
                if (action != ToolAction.REMOVE) describe(player, installed);
                if (action != ToolAction.INSPECT)
                    GTToolHelper.damageForUse(held, 1, player, gregtech.bridge.tool.ToolDamage.slot(hand));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (installed.isEmpty() || hostConsumesTool(owner, held)) return InteractionResult.PASS;
        var sample = filterSample(installed, held);
        if (sample == null) return InteractionResult.PASS;
        if (!level.isClientSide) {
            if (sample.item().isEmpty()) setFluidFilter(covers, face, sample.fluid());
            else setItemFilter(covers, face, sample.item());
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static boolean hostConsumesTool(BlockEntity owner, ItemStack held) {
        if (owner instanceof gregtech.content.cover.PanelCoverHost panelHost) return panelHost.consumesTool(held);
        return gregtech.engine.tool.ToolInteractions.describe(owner.getBlockState(), held) != null;
    }

    private static net.minecraft.core.HolderLookup.Provider lookup(LogisticsCovers covers) {
        return covers.registries();
    }
}
