package gregtech.compat.emi;

import dev.emi.emi.api.EmiDragDropHandler;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.client.gui.CreativeFluidTankScreen;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidAmount;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Pure public-API EMI drag-and-drop handler for configuring {@link CreativeFluidTankScreen}. */
final class CreativeTankEmiDragDropHandler implements EmiDragDropHandler<CreativeFluidTankScreen> {
    @Override
    public boolean dropStack(CreativeFluidTankScreen screen, EmiIngredient stack, int x, int y) {
        if (!screen.canEdit() || !screen.isOverFluidSlot(x, y)) return false;
        FluidAmount fluid = extractFluid(stack);
        if (fluid.isEmpty()) return false;
        screen.requestSetFluid(fluid);
        return true;
    }

    @Override
    public void render(
            CreativeFluidTankScreen screen,
            EmiIngredient dragged,
            GuiGraphics draw,
            int mouseX,
            int mouseY,
            float delta) {
        if (!screen.canEdit() || extractFluid(dragged).isEmpty()) return;
        var bounds = screen.fluidSlotBounds();
        draw.fill(
                bounds.getX(),
                bounds.getY(),
                bounds.getX() + bounds.getWidth(),
                bounds.getY() + bounds.getHeight(),
                0x5580D0FF);
    }

    private static FluidAmount extractFluid(EmiIngredient ingredient) {
        if (ingredient == null || ingredient.isEmpty()) return FluidAmount.EMPTY;
        for (EmiStack stack : ingredient.getEmiStacks()) {
            if (stack == null || stack.isEmpty()) continue;
            if (stack.getKey() instanceof Fluid fluid && fluid != Fluids.EMPTY) {
                FluidAmount converted = EmiBridge.toFluidAmount(fluid, CreativeFluidTankData.CANONICAL_AMOUNT, stack);
                if (!converted.isEmpty()) return converted;
            }
            var item = stack.getItemStack();
            if (CreativeFluidTankData.hasFluid(item)) {
                FluidAmount stored = CreativeFluidTankData.readCurrent(item);
                if (!stored.isEmpty()) return stored;
            }
        }
        return FluidAmount.EMPTY;
    }
}
