package gregtech.content.item.behavior;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.engine.tool.PlungerTarget;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;

/**
 * GT6 {@code Behavior_Plunger_Fluid} ({@code Behavior_Plunger_Fluid}) — the plunger's
 * "empty the tank" click.
 *
 * <h2>What the original does</h2>
 *
 * <p>One click, on the server only: resolve the block entity,
 * and for each of the six sides in GT6's own order, drain a <em>simulated</em>
 * {@code 1000} mB. The first side that reports any fluid at all is the one that
 * matters: the tool pays {@code mCosts} durability and only then is the drain really
 * executed, followed by GT6's trampoline sound. When the tool cannot pay — broken,
 * or {@code doDamage} refused — the tank keeps its fluid, because the simulated drain never changed
 * anything. When no side has fluid the click does nothing and reports {@code F}.</p>
 *
 * <p>The costs are the plunger tool's own {@code getToolDamagePerDropConversion()}
 * ({@code GT_Tool_Plunger} passes it to the behaviour); the plunger does not override it, so
 * {@code ToolStats} applies and the number is {@link #COSTS}.</p>
 *
 * <h2>Port notes</h2>
 *
 * <ul>
 *   <li>{@code WD.te(aWorld, aX, aY, aZ, T)} is GT6's delegating tile-entity lookup, which is how a
 *       covering multi-block hands the click on. The port resolves the plain block entity, the same
 *       simplification every other behaviour in this package makes.</li>
 *   <li>1.7.10's {@code IFluidHandler.drain(side, maxDrain, doDrain)} returns {@code null} for "no
 *       fluid"; {@link GTFluidHandler#drain(int, GTFluidHandler.FluidAction)} returns an empty
 *       {@link FluidAmount}. The original only ever tests for {@code null}, so a partial drain also
 *       counts as "there is fluid here" — the port keeps that: any non-empty simulate result is
 *       enough, the real drain then takes up to {@code 1000} mB.</li>
 *   <li>GT6's creative bypass lives in {@code MultiItemTool.doDamage} ({@code MultiItemTool}:
 *       {@code hasInfiniteItems(aPlayer)} returns {@code T} without damaging), and a tool that cannot
 *       take the damage is rejected before anything happens. Both are kept:
 *       {@link GTToolHelper#isUsable} is the port's {@code isItemStackUsable}.</li>
 * </ul>
 *
 * <h2>Sibling behaviours</h2>
 *
 * <p>{@code Behavior_Plunger_Item} (item pipes) is entirely commented out in the original
 * ({@code Behavior_Plunger_Item}) and {@code Behavior_Plunger_Essentia}
 * needs Thaumcraft's {@code IEssentiaTransport}; neither is implemented here.</p>
 */
public final class BehaviorPlungerFluid {

    /** GT6 {@code Behavior_Plunger_Fluid}: {@code drain(tDirection, 1000, F)}. */
    public static final int DRAIN_AMOUNT = 1000;

    /** GT6 {@code ToolStats} via {@code GT_Tool_Plunger}: {@code getToolDamagePerDropConversion()}. */
    public static final int COSTS = 100;

    private BehaviorPlungerFluid() {}

    /** A machine's maintenance action is independent of what its automation ports currently expose. */
    public static InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var player = context.getPlayer();
        var tool = context.getItemInHand();
        if (!GTToolHelper.matchesTool(tool, GTToolType.PLUNGER) || !level.hasChunkAt(pos))
            return InteractionResult.PASS;
        if (player != null && (player.isSpectator() || !player.mayBuild() || !level.mayInteract(player, pos)))
            return InteractionResult.FAIL;
        var be = level.getBlockEntity(pos);
        if (be instanceof PlungerTarget target && target.handlesPlunger()) {
            if (player == null) return InteractionResult.PASS;
            var hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), pos, context.isInside());
            return target.usePlunger(player, context.getHand(), hit);
        }
        return !level.isClientSide && be != null && drain(be, player, tool, COSTS)
                ? InteractionResult.SUCCESS
                : InteractionResult.PASS;
    }

    /**
     * GT6 {@code Behavior_Plunger_Fluid}: clear up to {@link #DRAIN_AMOUNT} mB from the first
     * tank face of the block entity that has fluid, paying {@code costs} durability for it.
     *
     * <p>The order of the original is preserved: find a face with fluid (simulate), then check that
     * the tool can pay, then drain for real. That ordering is why a broken plunger leaves the tank
     * untouched.</p>
     *
     * @param level  the level the clicked block stands in
     * @param pos    the clicked block; its block entity has to expose a {@link GTFluidHandler}
     * @param player the plunger's holder, or {@code null} for GT6's auto-tool case
     * @param plunger the plunger stack, damaged by {@code costs} unless the holder is in creative
     * @param costs  GT6's {@code mCosts} — {@link #COSTS} for the port's plunger
     * @return whether fluid was drained, i.e. whether the tool was damaged
     */
    public static boolean plungeFluid(
            Level level, BlockPos pos, @Nullable Player player, ItemStack plunger, int costs) {
        if (level.isClientSide) return false;
        var be = level.getBlockEntity(pos);
        if (be == null || be instanceof PlungerTarget target && target.handlesPlunger()) return false;
        return drain(be, player, plunger, costs);
    }

    private static boolean drain(BlockEntity be, @Nullable Player player, ItemStack plunger, int costs) {
        for (Direction side : Direction.values()) {
            GTFluidHandler handler = BlockCapabilities.fluidHandler(be, side);
            if (handler == null) continue;
            FluidAmount simulated = handler.drain(DRAIN_AMOUNT, GTFluidHandler.FluidAction.SIMULATE);
            if (simulated.isEmpty()) continue;
            if (!pay(plunger, costs, player)) return false;
            FluidAmount drained = handler.drain(DRAIN_AMOUNT, GTFluidHandler.FluidAction.EXECUTE);
            return !drained.isEmpty();
        }
        return false;
    }

    /**
     * GT6's {@code MultiItemTool.doDamage(aStack, mCosts, aPlayer, F)} ({@code MultiItemTool}):
     * creative pays nothing, a tool that is not usable is refused, everything else takes the damage.
     *
     * @return whether the cost could be paid
     */
    public static boolean pay(ItemStack plunger, int costs, @Nullable Player player) {
        if (ManualToolBehaviorAccess.creative(player)) return true;
        if (!usable(plunger)) return false;
        GTToolHelper.damageForUse(plunger, costs, player);
        return true;
    }

    /**
     * GT6 {@code MultiItemTool.isItemStackUsable} in the port's tool model.
     *
     * <p>{@link GTToolHelper#isUsable} demands {@code GT.ToolStats}, which a tool straight out of the
     * creative tab does not have — and such a tool reports a placeholder durability of {@code 1}
     * ({@link GTToolHelper#getMaxDurability}). This uses the same test
     * {@link GTToolHelper#matchesTool} applies to headless tools, so a real assembled plunger and a
     * bare one are treated alike and neither is rejected for the wrong reason.</p>
     */
    public static boolean usable(ItemStack plunger) {
        if (plunger.isEmpty()) return false;
        return !plunger.isDamageableItem() || plunger.getDamageValue() < plunger.getMaxDamage();
    }
}
