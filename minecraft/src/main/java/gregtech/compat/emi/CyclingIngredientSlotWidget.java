package gregtech.compat.emi;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

/**
 * Interactive {@link BaseEmiSlotWidget} for {@link MachineEmiIngredient} (including
 * {@link VesselEmiIngredient}) and {@link MaterialUnitEmiIngredient}.
 *
 * <p>EMI's {@code A} (favorite), {@code R} (recipes), and {@code U} (uses) handlers require a
 * single {@link EmiStack}, a {@code TagEmiIngredient}, or an internal {@code ListEmiIngredient};
 * custom multi-stack {@link EmiIngredient} implementations are silently ignored. Exposing the live
 * cycled {@link EmiStack} (or material-unit icon) from {@link #getStack()} restores full slot
 * interaction while preserving custom rendering, accepts-list tooltips, multi-option corner badges,
 * and material-unit source navigation. Non-custom ingredients pass through unchanged.</p>
 */
final class CyclingIngredientSlotWidget extends BaseEmiSlotWidget {
    CyclingIngredientSlotWidget(EmiIngredient ingredient, int x, int y) {
        super(ingredient, x, y);
    }

    @Override
    public EmiIngredient getStack() {
        if (stack instanceof MachineEmiIngredient cycling) {
            return cycling.decorated();
        }
        if (stack instanceof MaterialUnitEmiIngredient unit) {
            return unit.displayIcon();
        }
        return super.getStack();
    }

    @Override
    public void drawStack(GuiGraphics draw, int mouseX, int mouseY, float delta) {
        if (stack instanceof MaterialUnitEmiIngredient unit) {
            Bounds bounds = getBounds();
            int xOff = (bounds.width() - 16) / 2;
            int yOff = (bounds.height() - 16) / 2;
            unit.render(draw, bounds.x() + xOff, bounds.y() + yOff, delta);
            return;
        }
        super.drawStack(draw, mouseX, mouseY, delta);
    }

    @Override
    public void drawOverlay(GuiGraphics draw, int mouseX, int mouseY, float delta) {
        if (stack instanceof MachineEmiIngredient cycling && cycling.isCycling()) {
            renderMultiOptionBadge(draw, cycling);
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
        if (stack instanceof MaterialUnitEmiIngredient unit) {
            var list = new ArrayList<ClientTooltipComponent>();
            if (!unit.isEmpty()) {
                list.addAll(unit.getTooltip());
                addSlotTooltip(list);
            }
            return list;
        }
        return super.getTooltip(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if ((button == 0 || button == 1)
                && getBounds().contains(mouseX, mouseY)
                && stack instanceof MaterialUnitEmiIngredient unit
                && unit.openSources()) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
