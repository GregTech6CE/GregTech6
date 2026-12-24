package gregtech.engine.fluid;

import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;
*///?} else {
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;
//?}

/**
 * Thin {@link FluidHandlerItemStack} adapter absorbing the 1.21.1 {@code VESSEL_CONTENTS}
 * {@code DataComponentType} constructor argument.
 */
public class GTFluidHandlerItemStack extends FluidHandlerItemStack {
    public GTFluidHandlerItemStack(ItemStack container, int capacity) {
//? if >=1.21.1 {
        /*super(gregtech.content.registry.GTFluidComponents.VESSEL_CONTENTS, container, capacity);
*///?} else {
        super(container, capacity);
//?}
    }
}
