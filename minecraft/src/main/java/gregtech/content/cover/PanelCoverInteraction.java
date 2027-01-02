package gregtech.content.cover;

import gregtech.bridge.stack.StackData;
import gregtech.bridge.tool.ToolDamage;
import gregtech.engine.tool.*;
import net.minecraft.core.Direction;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;

/** Shared attachment, panel buttons and tool configuration for every panel host. */
public final class PanelCoverInteraction {
    private PanelCoverInteraction() {}

    public static InteractionResult use(
            PanelCoverHost host, Player player, InteractionHand hand, BlockHitResult hit, boolean manageAllCovers) {
        var owner = host.coverOwner();
        var level = owner.getLevel();
        var held = player.getItemInHand(hand);
        var side = hit.getDirection();
        if (level == null) return InteractionResult.PASS;
        if (!player.mayBuild() || !level.mayInteract(player, owner.getBlockPos())) return InteractionResult.FAIL;
        if (CoverPlacement.placing(player) && PanelCover.of(held) != null) {
            if (!CoverAdmission.allowCover(owner, side, held)) return InteractionResult.PASS;
            if (!CoverPlacement.canPlace(host, side, held)) return InteractionResult.FAIL;
            if (!level.isClientSide) {
                if (host.attachCover(side, held)) {
                    if (!player.getAbilities().instabuild) held.shrink(1);
                } else
                    player.displayClientMessage(
                            net.minecraft.network.chat.Component.translatable("message.gt6ce.panel.unsupported"), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (manageAllCovers && GTToolHelper.matchesTool(held, GTToolType.CROWBAR)) {
            if (host.getCover(side).isEmpty()) return InteractionResult.PASS;
            if (!level.isClientSide) {
                var removed = host.removeCover(side);
                if (!removed.isEmpty()) {
                    if (!player.addItem(removed)) player.drop(removed, false);
                    GTToolHelper.damageForUse(held, 1, player, ToolDamage.slot(hand));
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        // Controller forwarding is only for tools that haven't already selected a grid cell.
        if (PanelCover.of(CoverAdmission.activeCover(host, side)) == PanelCover.CONTROLLER
                && !CoverPlacement.usesCoverToolGrid(level, owner.getBlockPos(), held)
                && host.consumesTool(held)) side = ToolInteractions.selectedFace(hit);
        if (GTToolHelper.isMagnifyingGlass(held) && !host.getCover(side).isEmpty()) {
            // Generic mode/strength output currently replaces cover-specific diagnostics.
            // This consumed path has no tool-click damage charge.
            if (!level.isClientSide) {
                var stack = host.getCover(side);
                player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable(
                                MachineCoverSpec.inverted(stack)
                                        ? "message.gt6ce.cover.inverted"
                                        : "message.gt6ce.cover.normal"),
                        false);
                if (MachineCoverSpec.of(stack) != null
                                && MachineCoverSpec.of(stack).detector()
                        || PanelCover.of(stack) != null && PanelCover.of(stack).strongConfig())
                    player.displayClientMessage(
                            net.minecraft.network.chat.Component.translatable(
                                    MachineCoverSpec.strong(stack)
                                            ? "message.gt6ce.cover.strong"
                                            : "message.gt6ce.cover.weak"),
                            false);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        boolean cutter = GTToolHelper.isWireCutter(held),
                screw = GTToolHelper.isScrewdriver(held),
                chisel = GTToolHelper.matchesTool(held, GTToolType.CHISEL);
        if ((cutter || screw || chisel) && host.panels().configure(side, cutter, chisel)) {
            // Fixed one-point charge; original cover tool-return costs differ by action.
            if (!level.isClientSide) {
                GTToolHelper.damageForUse(held, 1, player, ToolDamage.slot(hand));
                var stack = host.getCover(side);
                var panel = PanelCover.of(stack);
                String message = chisel
                        ? "message.gt6ce.panel.style"
                        : cutter
                                ? (MachineCoverSpec.strong(stack)
                                        ? "message.gt6ce.cover.strong"
                                        : "message.gt6ce.cover.weak")
                                : panel == PanelCover.BUTTONS
                                        ? (StackData.getBoolean(stack, PanelCoverRuntime.RESET, false)
                                                ? "message.gt6ce.panel.reset"
                                                : "message.gt6ce.panel.latch")
                                        : MachineCoverSpec.inverted(stack)
                                                ? "message.gt6ce.cover.inverted"
                                                : "message.gt6ce.cover.normal";
                player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable(message, PanelCoverRuntime.style(stack) + 1),
                        true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!host.consumesTool(held) && clickPanel(host, hit, side, true))
            return InteractionResult.sidedSuccess(level.isClientSide);
        return InteractionResult.PASS;
    }

    static boolean clickPanel(PanelCoverHost host, BlockHitResult hit, Direction side, boolean apply) {
        if (PanelCover.of(CoverAdmission.activeCover(host, side)) == null) return false;
        var pos = host.coverOwner().getBlockPos();
        var point = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        var uv = CoverFaceCoordinates.from(side, point.x, point.y, point.z);
        return host.panels().click(side, uv.u(), uv.v(), apply);
    }
}
