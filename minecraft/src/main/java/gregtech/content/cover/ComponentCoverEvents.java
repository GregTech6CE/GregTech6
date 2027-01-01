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

import gregtech.platform.BlockRightClickContext;
import net.minecraft.world.InteractionResult;

public final class ComponentCoverEvents {
    private ComponentCoverEvents() {}
    /** A consumed cover action cancels the native block/item callback below this event. */
    public static void use(BlockRightClickContext event) {
        if (event.player().isSpectator()) return;
        var entity = event.level().getBlockEntity(event.pos());
        if (entity == null) return;
        var held = event.player().getItemInHand(event.hand());
        if (event.hand() == net.minecraft.world.InteractionHand.MAIN_HAND
                && entity instanceof gregtech.content.blockentity.tool.ProcessingToolBlockEntity tool
                && tool.handlesHandInput(held)) {
            // Recipe input BlockItems must still feed the vessel while sneaking instead of placing adjacent blocks.
            if (event.isBlockUseDenied()) return;
            event.allowBlockUse();
            return;
        }
        if (entity instanceof gregtech.content.blockentity.misc.PileBlockEntity pile && pile.canAccept(held)) {
            // Allow the normal pile callback while sneaking, without bypassing protection events.
            if (event.isBlockUseDenied()) return;
            event.allowBlockUse();
            return;
        }
        if (!(entity instanceof PanelCoverHost host) || !ComponentCoverFallback.ownClass(host.coverOwner())) return;
        var hit = CoverPlacement.coverHit(event.player(), event.hand(), event.hitVec());
        if (ComponentCoverFallback.uses(host.coverOwner()) && !ComponentCoverFallback.eligible(host.coverOwner()))
            return;
        var result = host instanceof gregtech.content.logistics.LogisticsCoverHost logistics
                ? gregtech.content.logistics.LogisticsCoverInteraction.use(
                        logistics, event.level(), event.player(), event.hand(), hit.getDirection())
                : InteractionResult.PASS;
        if (result == InteractionResult.PASS)
            result = ComponentCoverInteraction.use(host, event.player(), event.hand(), hit);
        if (result == InteractionResult.PASS)
            result = UtilityCoverInteraction.use(host, event.player(), event.hand(), hit);
        if (result == InteractionResult.PASS)
            result = PanelCoverInteraction.use(host, event.player(), event.hand(), hit, true);
        if (result != InteractionResult.PASS) {
            event.cancel(result);
        }
    }
}
