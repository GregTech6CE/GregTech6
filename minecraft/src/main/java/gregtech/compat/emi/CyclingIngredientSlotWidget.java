package gregtech.compat.emi;

import dev.emi.emi.api.render.EmiRender;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

/**
 * {@link SlotWidget} base/wrapper whose {@link #getStack()} resolves {@link MachineEmiIngredient}
 * slots to the currently displayed {@link EmiStack}.
 *
 * <p>EMI's {@code A} (favorite), {@code R} (recipes), and {@code U} (uses) handlers require a
 * single {@link EmiStack}, a {@code TagEmiIngredient}, or an internal {@code ListEmiIngredient};
 * custom multi-stack {@link EmiIngredient} implementations are silently ignored. Exposing the live
 * cycled stack from {@link #getStack()} restores full slot interaction on the currently displayed
 * item while keeping the accepts-list tooltip and multi-option corner badge intact. Non-cycling
 * ingredients pass through to {@link SlotWidget} unchanged so scaled subclasses such as
 * {@code MachineEmiRecipe.FittedSlot} can extend this class directly.</p>
 */
class CyclingIngredientSlotWidget extends SlotWidget {
    CyclingIngredientSlotWidget(EmiIngredient ingredient, int x, int y) {
        super(ingredient, x, y);
    }

    static SlotWidget of(EmiIngredient ingredient, int x, int y) {
        return ingredient instanceof MachineEmiIngredient
                ? new CyclingIngredientSlotWidget(ingredient, x, y)
                : new SlotWidget(ingredient, x, y);
    }

    @Override
    public EmiIngredient getStack() {
        return stack instanceof MachineEmiIngredient cycling ? cycling.decorated() : super.getStack();
    }

    @Override
    public void drawOverlay(GuiGraphics draw, int mouseX, int mouseY, float delta) {
        if (stack instanceof MachineEmiIngredient cycling
                && cycling.getEmiStacks().size() > 1) {
            int offset = output ? 5 : 1;
            EmiRender.renderIngredientIcon(cycling, draw, x + offset, y + offset);
        }
        super.drawOverlay(draw, mouseX, mouseY, delta);
    }

    @Override
    public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        if (stack instanceof MachineEmiIngredient cycling) {
            var list = new ArrayList<ClientTooltipComponent>();
            if (!cycling.isEmpty()) {
                list.addAll(cycling.getTooltip());
                addSlotTooltip(list);
            }
            return list;
        }
        return super.getTooltip(mouseX, mouseY);
    }
}
