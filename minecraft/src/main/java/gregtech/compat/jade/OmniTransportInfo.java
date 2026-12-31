package gregtech.compat.jade;

import gregtech.content.cover.*;
import gregtech.content.logistics.LogisticsCoverHost;
import gregtech.content.transport.pipe.item.ItemPipeBlockEntity;
import gregtech.engine.tool.ToolInteractions;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import snownee.jade.api.BlockAccessor;

/** Inspect local pipes and face attachments without traversing or changing the network. */
final class OmniTransportInfo {
    private OmniTransportInfo() {}

    static void append(JadeInspection info, BlockEntity entity, BlockAccessor accessor) {
        var hit = accessor.getHitResult();
        var player = accessor.getPlayer();
        var side = ToolInteractions.selectedFace(hit);
        Direction viewed = player != null && CoverPlacement.coverGrid(entity.getLevel(), entity.getBlockPos(), player)
                ? side
                : hit.getDirection();
        if (gregtech.GregTechConfig.Rule.COVER_SNEAK.enabled()
                && player != null
                && player.mayBuild()
                && entity instanceof PanelCoverHost host
                && entity.getLevel() != null
                && entity.getLevel().mayInteract(player, entity.getBlockPos())) {
            var held = CoverPlacement.held(player);
            if (CoverItems.isCover(held)
                    && CoverAdmission.allowCover(entity, side, held)
                    && host.getCover(side).isEmpty()
                    && (!(host instanceof CoverStore.Hooks hooks) || hooks.canAttach(side, held))
                    && host.panels().canAttach(side, held)) info.line("sneak_attach_cover");
        }
        if (entity instanceof ItemPipeBlockEntity pipe) {
            info.groupedInventory();
            info.inventory("contents", pipe, 0, pipe.getSlots());
        }
        // Put the pointed face first; name every installed cover, with settings for the pointed one.
        appendCover(info, entity, viewed, true);
        for (Direction face : Direction.values()) if (face != viewed) appendCover(info, entity, face, false);
    }

    private static void appendCover(JadeInspection info, BlockEntity entity, Direction face, boolean details) {
        ItemStack cover = entity instanceof PanelCoverHost host ? host.getCover(face) : ItemStack.EMPTY;
        if (cover.isEmpty() && entity instanceof LogisticsCoverHost host)
            cover = host.logisticsCovers().get(face);
        if (cover.isEmpty()) return;
        info.line("cover_face", side(face), cover);
        if (!details) return;
        for (var line : CoverDisplayInfo.describe(cover, entity.getLevel()))
            info.translated(line.key(), line.arguments());
        if (entity instanceof PanelCoverHost host) {
            info.flag("covers_enabled", !host.panels().stopped());
            if (PanelCover.of(cover) != null || MachineCoverSpec.of(cover) != null)
                info.line("redstone_signal", host.panels().signal(face));
        }
    }

    static JadeInspection.Label side(Direction face) {
        return new JadeInspection.Label("jade.gt6ce.direction." + face.getSerializedName());
    }
}
