/* Adapted from Gregorius Techneticies, Copyright (c) 2019; LGPL-3.0-or-later.
 * Original MultiTileEntityPanel / Loader_MultiTileEntities; provenance in panels-source-20261006.json. */
package gregtech.content.item;

import gregtech.content.block.misc.PanelBlock;
import gregtech.content.cover.CoverPlacement;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;

/** MultiTileEntityPanel.canPlace=false; wooden panels expose their source plank name. */
public final class PanelBlockItem extends BlockItem implements PanelItemView {
    public PanelBlockItem(PanelBlock block, Properties properties) {
        super(block, properties.stacksTo(16));
    }

    @Override
    public gregtech.content.transport.PanelCatalog.Spec panelSpec() {
        return ((PanelBlock) getBlock()).spec();
    }

    @Override
    public Component getName(ItemStack stack) {
        return panelName(super.getName(stack));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return CoverPlacement.attachPanel(context);
    }
}
