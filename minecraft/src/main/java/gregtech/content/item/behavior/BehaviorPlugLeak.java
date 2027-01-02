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
package gregtech.content.item.behavior;

import gregtech.engine.material.ItemMaterialForms;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Original Behavior_Plug_Leak: place expendable mined blocks adjacent to a liquid. */
public final class BehaviorPlugLeak {
    private static final List<TagKey<Block>> VALUABLE_BLOCKS = List.of(
            BlockTags.create(ResourceLocation.parse("forge:ores")),
            BlockTags.create(ResourceLocation.parse("forge:storage_blocks")),
            BlockTags.create(ResourceLocation.parse("c:ores")),
            BlockTags.create(ResourceLocation.parse("c:storage_blocks")));

    private BehaviorPlugLeak() {}

    private static boolean nearLiquid(Level level, BlockPos target) {
        if (!level.getFluidState(target).isEmpty()) return true;
        for (var side : Direction.values()) {
            var neighbor = target.relative(side);
            if (level.hasChunkAt(neighbor) && !level.getFluidState(neighbor).isEmpty()) return true;
        }
        return false;
    }

    private static boolean valuable(BlockState state) {
        // Preserve third-party valuables even when there is no known form for the item.
        for (var tag : VALUABLE_BLOCKS) {
            if (state.is(tag)) return true;
        }
        return false;
    }

    public static InteractionResult use(UseOnContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        if (player == null || !level.hasChunkAt(context.getClickedPos())) return InteractionResult.PASS;
        for (int slot = player.getInventory().items.size() - 1; slot >= 0; slot--) {
            var stock = player.getInventory().items.get(slot);
            if (!(stock.getItem() instanceof BlockItem blockItem) || stock.isEmpty() || protectedMaterial(stock))
                continue;
            var block = blockItem.getBlock();
            var state = block.defaultBlockState();
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (state.hasBlockEntity()
                    || block instanceof InfestedBlock
                    || !state.canOcclude()
                    || state.is(BlockTags.NEEDS_DIAMOND_TOOL)
                    || id.getNamespace().equals("thaumcraft")
                    || valuable(state)
                    || !(state.is(BlockTags.MINEABLE_WITH_PICKAXE) || state.is(BlockTags.MINEABLE_WITH_SHOVEL)))
                continue;

            var copy = stock.copy();
            var hit = new BlockHitResult(
                    context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), context.isInside());
            var placement = new UseOnContext(level, player, context.getHand(), copy, hit);
            // Replaceability depends on the stock block, not the held tool.
            var blockContext = new BlockPlaceContext(placement);
            var target = blockContext.getClickedPos();
            if (!level.hasChunkAt(target)
                    || !ManualToolBehaviorAccess.mayEdit(level, player, target)
                    || !nearLiquid(level, target)) return InteractionResult.PASS;
            if (state.getDestroySpeed(level, target) < 0) continue;
            if (level.isClientSide) return blockContext.canPlace() ? InteractionResult.SUCCESS : InteractionResult.PASS;
            return ManualToolBehaviorAccess.placeFromInventory(stock, placement);
        }
        return InteractionResult.PASS;
    }

    private static boolean protectedMaterial(ItemStack stack) {
        // Protect declared material blocks and ores, but keep vanilla aliases such as gravel expendable.
        var form = ItemMaterialForms.declaredForm(stack.getItem());
        return form != null && (form.blockPrefix() != null || form.prefix() != null || form.hostId() != null);
    }
}
