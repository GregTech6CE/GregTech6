package gregtech.content.item.behavior;

import gregtech.content.item.behavior.ItemBehaviors.Consumable;
import gregtech.content.item.behavior.ItemBehaviors.Outcome;
import gregtech.engine.stack.StackData;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * GT6 {@code Behavior_Duct_Tape} ({@code Behavior_Duct_Tape}): the three tape rolls.
 *
 * <h2>What the original does</h2>
 *
 * <ul>
 *   <li>the click is refused outright while the stack is stacked, while the client side runs, or
 *       when the player may not edit the block;</li>
 *   <li>a full roll turns into its used roll and starts at {@code mUses}
 *       — and that conversion sticks even when the click itself does nothing,
 *       because the counter is written back unconditionally at;</li>
 *   <li>the used roll calls {@code tape(...)}; only a finite-item player spends its uses;
 *       at zero uses the stack either turns into the empty item or is consumed;
 *       </li>
 *   <li>{@code tape(...)} refuses an ordinary player's obstructed face
 *       — {@code WD.obstructed}, i.e. the player cannot reach through the block behind it — and
 *       otherwise forwards to {@code IBlockToolable.Util.onToolClick(TOOL_ducttape, aUses, mQuality,
 *       ...)}, which is how a GT6 mass storage gets sealed
 *       ({@code MultiTileEntityMassStorage}: it answers with {@code max(100, stackSize)}
 *       damage, i.e. "this many uses of tape").</li>
 * </ul>
 *
 * <h2>The port's three rolls</h2>
 *
 * <p>The port registers the same six items ({@code GTMultiItemsGen.ENTRIES}: {@code tape} /
 * {@code tape_2}, {@code duct_tape} / {@code duct_tape_2} and the BrainTech roll plus its {@code _2}
 * variant — the registered-first one is the full roll, the {@code _2} one the used roll, matching
 * {@code MultiItemRandomTools}). The qualities and
 * use counts are the original's constructor arguments:
 * {@link #TAPE_QUALITY}/{@link #TAPE_USES},
 * {@link #DUCT_TAPE_QUALITY}/{@link #DUCT_TAPE_USES} and
 * {@link #BRAIN_TAPE_QUALITY}/{@link #BRAIN_TAPE_USES}.</p>
 *
 * <p>{@code TOOL_ducttape} has exactly one implementor in GT6: Mass Storage.
 * The port's {@code MassStorageBlockEntity} implements {@link Tapeable} and
 * keeps contents inside the harvested item only while taped.</p>
 *
 * <p>Current bookkeeping still spends creative tape uses and passes the stored counter
 * instead of the full creative budget (ALIGN-134). A refused operation also skips
 * the original exhausted-roll cleanup (ALIGN-135).</p>
 */
public final class BehaviorDuctTape {

    /** GT6 {@code MultiItemRandomTools}: {@code new Behavior_Duct_Tape(null, Tape_Used, Tape, 0, 10000)}. */
    public static final long TAPE_QUALITY = 0L, TAPE_USES = 10000L;

    /** GT6 {@code MultiItemRandomTools}: {@code (..., Duct_Tape_Used, Duct_Tape, 1, 100000)}. */
    public static final long DUCT_TAPE_QUALITY = 1L, DUCT_TAPE_USES = 100000L;

    /** GT6 {@code MultiItemRandomTools}: {@code (..., Brain_Tape_Used, Brain_Tape, 2, 10000000)}. */
    public static final long BRAIN_TAPE_QUALITY = 2L, BRAIN_TAPE_USES = 10000000L;

    /** Port item ids of the three used rolls (the {@code _2} half of each registration pair). */
    public static final String TAPE_USED_ITEM = "gt6ce:tape_2", TAPE_FULL_ITEM = "gt6ce:tape";

    public static final String DUCT_TAPE_USED_ITEM = "gt6ce:duct_tape_2", DUCT_TAPE_FULL_ITEM = "gt6ce:duct_tape";
    public static final String BRAIN_TAPE_USED_ITEM =
            "gt6ce:braintech_aerospace_advanced_reinforced_duct_tape_fal_84_2";
    public static final String BRAIN_TAPE_FULL_ITEM = "gt6ce:braintech_aerospace_advanced_reinforced_duct_tape_fal_84";

    private BehaviorDuctTape() {}

    /**
     * A block (or block entity) that can be repaired with duct tape — the port's half of GT6's
     * {@code IBlockToolable.onToolClick(TOOL_ducttape, ...)}.
     *
     * <p>GT6 passes the tape's remaining uses and its quality in, and takes the consumed uses back
     * out; the one implementor answers {@code max(100, slot(1).stackSize)}
     * ({@code MultiTileEntityMassStorage}), i.e. "one use per item I have to contain".</p>
     */
    public interface Tapeable {
        /**
         * @param side     the clicked face
         * @param player   the player, or {@code null} for GT6's auto-tool case
         * @param tape     the tape stack that is being spent
         * @param uses     the uses the tape still has
         * @param quality  GT6's {@code mQuality} (0 tape, 1 duct tape, 2 brain tape)
         * @param sneaking whether the player sneaks
         * @return the uses this target consumed, {@code 0} when it cannot be taped
         */
        long onTape(
                Level level,
                BlockPos pos,
                Direction side,
                @Nullable Player player,
                ItemStack tape,
                long uses,
                long quality,
                boolean sneaking,
                float hitX,
                float hitY,
                float hitZ);
    }

    /** The consumable of a roll, chosen by GT6's quality number. */
    @Nullable
    public static Consumable consumable(long quality) {
        if (quality == TAPE_QUALITY) {
            return new Consumable(
                    ItemStack.EMPTY,
                    ItemBehaviors.stack(TAPE_USED_ITEM),
                    ItemBehaviors.stack(TAPE_FULL_ITEM),
                    TAPE_USES);
        }
        if (quality == DUCT_TAPE_QUALITY) {
            return new Consumable(
                    ItemStack.EMPTY,
                    ItemBehaviors.stack(DUCT_TAPE_USED_ITEM),
                    ItemBehaviors.stack(DUCT_TAPE_FULL_ITEM),
                    DUCT_TAPE_USES);
        }
        if (quality == BRAIN_TAPE_QUALITY) {
            return new Consumable(
                    ItemStack.EMPTY,
                    ItemBehaviors.stack(BRAIN_TAPE_USED_ITEM),
                    ItemBehaviors.stack(BRAIN_TAPE_FULL_ITEM),
                    BRAIN_TAPE_USES);
        }
        return null;
    }

    /** The roll a stack is, by item identity, or {@code null} when it is none of the six. */
    @Nullable
    public static Consumable consumableOf(ItemStack stack) {
        for (long quality : new long[] {TAPE_QUALITY, DUCT_TAPE_QUALITY, BRAIN_TAPE_QUALITY}) {
            Consumable can = consumable(quality);
            if (can != null && can.matches(stack)) return can;
        }
        return null;
    }

    /** Whether a registry path is one of the three used rolls, without resolving a {@link Consumable}. */
    public static boolean isUsedItemPath(String path) {
        return switch (path) {
            case "tape_2", "duct_tape_2", "braintech_aerospace_advanced_reinforced_duct_tape_fal_84_2" -> true;
            default -> false;
        };
    }

    /**
     * Whether a used roll still carries a positive {@code gt.remaining} counter. A roll without
     * the tag is the degenerate empty roll the original consumes on its first use, so the catalog
     * cannot hand it out.
     */
    public static boolean hasUses(ItemStack stack) {
        CompoundTag tag = StackData.read(stack);
        return tag != null && tag.getLong(Consumable.USES_KEY) > 0;
    }

    /**
     * GT6 {@code Behavior_Duct_Tape.getAdditionalToolTips}: the "can fix anything" line, the
     * remaining uses ({@code mUses} for a full roll, the {@code gt.remaining} counter otherwise)
     * and the stacking note.
     */
    public static void tooltip(ItemStack stack, Consumable roll, List<Component> lines) {
        lines.add(Component.translatable("gt.behaviour.ducttape.tooltip"));
        lines.add(Component.translatable("gt.behaviour.ducttape.uses").append(" " + roll.remaining(stack)));
        lines.add(Component.translatable("gt.lang.requirement.unstacked"));
    }

    /**
     * GT6 {@code Behavior_Duct_Tape} for one click: the tape roll plus the block it targets.
     *
     * <p>The full-to-used conversion remains visible after a refused operation.
     * The current early return, however, leaves an already exhausted used roll
     * unchanged; the original also performs its empty/consume step after a miss
     * (ALIGN-135).</p>
     *
     * @param player   the clicking player, or {@code null} for a direct automated call
     * @return whether the click did something, plus the stack to store back
     */
    public static Outcome useOn(
            Level level,
            BlockPos pos,
            Direction side,
            @Nullable Player player,
            ItemStack stack,
            float hitX,
            float hitY,
            float hitZ) {
        return useOn(level, pos, side, target(level, pos), player, stack, hitX, hitY, hitZ);
    }

    /**
     * The same click with the target already resolved — GT6's shape, where {@code tape(...)} is handed
     * the coordinates and {@code IBlockToolable.Util.onToolClick} resolves the block itself. Splitting
     * it out keeps the whole chain (conversion, counter, empty step) independently testable.
     */
    public static Outcome useOn(
            Level level,
            BlockPos pos,
            Direction side,
            @Nullable Tapeable target,
            @Nullable Player player,
            ItemStack stack,
            float hitX,
            float hitY,
            float hitZ) {
        if (level.isClientSide) return Outcome.refused(stack);
        if (stack.getCount() != 1) return Outcome.refused(stack);
        if (!ManualToolBehaviorAccess.mayEdit(level, player, pos)) return Outcome.refused(stack);
        Consumable can = consumableOf(stack);
        if (can == null) return Outcome.refused(stack);

        ItemStack prepared = can.prepared(stack);
        boolean sneaking = player != null && player.isShiftKeyDown();
        long spent = tape(
                level,
                pos,
                side,
                target,
                player,
                prepared,
                can.remaining(prepared),
                quality(can),
                sneaking,
                hitX,
                hitY,
                hitZ);
        if (spent <= 0) return Outcome.refused(prepared); // keeps the counter
        return Outcome.acted(can.spent(prepared, spent));
    }

    /**
     * GT6 {@code Behavior_Duct_Tape.tape(...)}: hand the click to the block, but
     * only when the clicked face is not obstructed.
     *
     * <p>The original bypasses the obstruction gate for a null player, an invalid
     * side or a fake player. This helper currently applies that gate to every
     * caller. A native {@link Direction} cannot express the invalid-side case.</p>
     *
     * <p>The target is a parameter rather than a lookup, which is the same shape GT6 has: its
     * {@code tape} receives the already-resolved {@code aPlayer} and hands the coordinates to
     * {@code IBlockToolable.Util.onToolClick}, which resolves the block itself. Passing it in keeps
     * the "obstructed faces are never taped" rule independently testable.</p>
     *
     * @param target the block that would be taped, or {@code null} when none is there
     * @param uses     the uses the tape has left
     * @return the uses the target consumed, {@code 0} when nothing happened
     */
    public static long tape(
            Level level,
            BlockPos pos,
            Direction side,
            @Nullable Tapeable target,
            @Nullable Player player,
            ItemStack stack,
            long uses,
            long quality,
            boolean sneaking,
            float hitX,
            float hitY,
            float hitZ) {
        if (ManualToolBehaviorAccess.obstructed(level, pos, side)) return 0L;
        if (target == null) return 0L;
        return Math.max(0L, target.onTape(level, pos, side, player, stack, uses, quality, sneaking, hitX, hitY, hitZ));
    }

    /** The tapeable block entity at a position, or the block when the entity is not one. */
    @Nullable
    public static Tapeable target(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof Tapeable be) return be;
        return level.getBlockState(pos).getBlock() instanceof Tapeable block ? block : null;
    }

    private static long quality(Consumable can) {
        if (can.uses() == TAPE_USES) return TAPE_QUALITY;
        if (can.uses() == DUCT_TAPE_USES) return DUCT_TAPE_QUALITY;
        return BRAIN_TAPE_QUALITY;
    }
}
