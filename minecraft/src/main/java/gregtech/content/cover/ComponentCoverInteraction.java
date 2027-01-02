/**
 * Copyright (c) 2021 GregTech-6 Team
 *
 * This file is part of GregTech.
 *
 * GregTech is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * GregTech is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with GregTech. If not, see <http://www.gnu.org/licenses/>.
 */
package gregtech.content.cover;

import gregtech.bridge.tool.ToolDamage;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/** Called before host tools, so a cover owns the pointed face. */
public final class ComponentCoverInteraction {
    private ComponentCoverInteraction() {}

    static GTToolType action(ComponentCoverRules.Kind kind, ItemStack held) {
        if (kind == null) return null;
        if (GTToolHelper.isScrewdriver(held)) return GTToolType.SCREWDRIVER;
        if (kind == ComponentCoverRules.Kind.ROBOT_ARM) {
            if (GTToolHelper.isMonkeyWrench(held)) return GTToolType.MONKEY_WRENCH;
            if (GTToolHelper.isMagnifyingGlass(held)) return GTToolType.MAGNIFYING_GLASS;
        }
        return null;
    }

    public static InteractionResult use(PanelCoverHost host, Player player, InteractionHand hand, BlockHitResult hit) {
        var owner = host.coverOwner();
        var level = owner.getLevel();
        var side = hit.getDirection();
        if (level == null) return InteractionResult.PASS;
        var held = player.getItemInHand(hand);
        var stack = host.getCover(side);
        var kind = ComponentCoverRuntime.kind(stack);
        if (CoverPlacement.placing(player) && ComponentCoverRuntime.kind(held) != null) {
            if (!CoverAdmission.allowCover(owner, side, held)) return InteractionResult.PASS;
            if (!player.mayBuild() || !level.mayInteract(player, owner.getBlockPos())) return InteractionResult.FAIL;
            if (!CoverPlacement.canPlace(host, side, held)) return InteractionResult.FAIL;
            if (!level.isClientSide) {
                if (!host.attachCover(side, held)) return InteractionResult.FAIL;
                if (!player.getAbilities().instabuild) held.shrink(1);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (kind == null || !CoverAdmission.activeSide(owner, side)) return InteractionResult.PASS;
        var action = action(kind, held);
        // Removal and generic inspection belong to the panel handler. Other tools belong to the host.
        if (action == null) return InteractionResult.PASS;
        if (!player.mayBuild() || !level.mayInteract(player, owner.getBlockPos())) return InteractionResult.FAIL;
        if (level.isClientSide) return InteractionResult.SUCCESS;

        boolean arm = kind == ComponentCoverRules.Kind.ROBOT_ARM;
        int cost;
        if (action == GTToolType.MAGNIFYING_GLASS) {
            cost = 1;
        } else if (arm && action == GTToolType.SCREWDRIVER) {
            CoverStackData.putInt(
                    stack,
                    ComponentCoverRuntime.SLOT,
                    ComponentCoverRules.slotStep(
                            ComponentCoverRuntime.slot(stack), player.isShiftKeyDown(), ComponentCoverRuntime.pipe(host)));
            cost = 2;
        } else {
            boolean pipe = ComponentCoverRuntime.pipe(host);
            CoverStackData.putInt(
                    stack,
                    ComponentCoverRuntime.VISUAL,
                    ComponentCoverRules.toggle(ComponentCoverRuntime.visual(stack), pipe));
            if (arm && pipe && ComponentCoverRuntime.slot(stack) >= 0)
                CoverStackData.putInt(stack, ComponentCoverRuntime.SLOT, -1 - ComponentCoverRuntime.slot(stack));
            cost = 10;
        }
        if (arm && action != GTToolType.MONKEY_WRENCH) {
            int slot = ComponentCoverRuntime.slot(stack);
            player.displayClientMessage(
                    slot < 0
                            ? Component.translatable("message.gt6ce.cover.robot_arm.takes_from_slot", -1 - slot)
                            : Component.translatable("message.gt6ce.cover.robot_arm.puts_into_slot", slot),
                    false);
        }
        GTToolHelper.damageForUse(held, cost, player, ToolDamage.slot(hand));
        host.panels().changed();
        return InteractionResult.CONSUME;
    }
}
