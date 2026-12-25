package gregtech.engine.fluid;

import net.minecraft.world.item.ItemStack;

/** Version-neutral item fluid capability replacing loader {@code IFluidHandlerItem}. */
public interface GTFluidHandlerItem extends GTFluidHandler {
    ItemStack getContainer();
}
