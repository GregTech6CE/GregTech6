package gregtech.compat.jei;

import gregtech.client.gui.CreativeFluidTankScreen;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidAmount;
import java.util.List;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.client.renderer.Rect2i;

/** Pure public-API JEI ghost ingredient handler for configuring {@link CreativeFluidTankScreen}. */
final class CreativeTankJeiGhostHandler implements IGhostIngredientHandler<CreativeFluidTankScreen> {
    @Override
    public <I> List<Target<I>> getTargetsTyped(
            CreativeFluidTankScreen gui, ITypedIngredient<I> ingredient, boolean doStart) {
        if (!gui.canEdit()) return List.of();
        FluidAmount fluid = extractFluid(ingredient);
        if (fluid.isEmpty()) return List.of();
        Rect2i area = gui.fluidSlotBounds();
        return List.of(new Target<>() {
            @Override
            public Rect2i getArea() {
                return area;
            }

            @Override
            public void accept(I value) {
                gui.requestSetFluid(fluid);
            }
        });
    }

    @Override
    public void onComplete() {}

    private static FluidAmount extractFluid(ITypedIngredient<?> ingredient) {
        var nativeFluid = JeiBridge.fluidIngredient(ingredient);
        if (nativeFluid.isPresent() && !nativeFluid.get().isEmpty()) {
            return nativeFluid.get();
        }
        var item = ingredient.getIngredient(VanillaTypes.ITEM_STACK);
        if (item.isPresent()) {
            FluidAmount sampled = CreativeFluidTankData.sampleFromItem(item.get());
            if (!sampled.isEmpty()) return sampled;
        }
        return FluidAmount.EMPTY;
    }
}
