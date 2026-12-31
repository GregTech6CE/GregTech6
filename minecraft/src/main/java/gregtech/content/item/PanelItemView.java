/* Adapted from Gregorius Techneticies, Copyright (c) 2019; LGPL-3.0-or-later.
 * Original MultiTileEntityPanel / Loader_MultiTileEntities; provenance in panels-source-20261006.json. */
package gregtech.content.item;

import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.tool.ToolInteractions;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;

/** Native item boundary to the shared original panel identity. */
public interface PanelItemView {
    gregtech.content.transport.PanelCatalog.Spec panelSpec();

    /** Shared placement and consumption path for the item and block-item panel forms. */
    static InteractionResult placeOn(UseOnContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        var pos = context.getClickedPos();
        if (player == null || !player.mayBuild() || !level.mayInteract(player, pos)) return InteractionResult.FAIL;
        if (!gregtech.content.cover.CoverPlacement.placing(player)) return InteractionResult.PASS;
        var owner = level.getBlockEntity(pos);
        if (owner == null) return InteractionResult.FAIL;
        if (!(owner instanceof PanelCoverHost host)) return InteractionResult.PASS;
        var stack = context.getItemInHand();
        // The item fallback receives the original hit, even if the cover event rejected an edge cell.
        var side = ToolInteractions.selectedFace(
                new BlockHitResult(context.getClickLocation(), context.getClickedFace(), pos, context.isInside()));
        if (!gregtech.content.cover.CoverAdmission.allowCover(host.coverOwner(), side, stack))
            return InteractionResult.PASS;
        if (!level.isClientSide) {
            if (!host.attachCover(side, stack)) return InteractionResult.FAIL;
            if (!player.getAbilities().instabuild) stack.shrink(1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    default net.minecraft.network.chat.Component panelName(net.minecraft.network.chat.Component baseName) {
        var spec = panelSpec();
        if (spec.kind().equals("wood")) {
            var plank = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                    net.minecraft.resources.ResourceLocation.parse(spec.input()));
            if (plank != net.minecraft.world.item.Items.AIR)
                return net.minecraft.network.chat.Component.translatable(
                        "item.gt6ce.material_panel",
                        baseName,
                        new net.minecraft.world.item.ItemStack(plank).getHoverName());
        }
        return spec.color().isEmpty() ? baseName : coloredPanelName();
    }

    default net.minecraft.network.chat.Component coloredPanelName() {
        var spec = panelSpec();
        var base = net.minecraft.network.chat.Component.translatable("block.gt6ce.panel_" + spec.kind());
        return spec.color().isEmpty()
                ? base
                : net.minecraft.network.chat.Component.translatable(
                        "item.gt6ce.colored_panel",
                        net.minecraft.network.chat.Component.translatable("color.minecraft." + spec.color()),
                        base);
    }
}
