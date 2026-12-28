package gregtech.compat.emi;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.client.MaterialUnitDisplay;
import gregtech.engine.recipe.Recipe;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

/** Stable unit icon, with real-material aliases retained only for recipe search. */
public final class MaterialUnitEmiIngredient implements EmiIngredient {
    private final EmiStack icon;
    private final List<EmiStack> aliases;
    private final Recipe.MaterialInputDisplay input;
    private final MaterialUnitEmiRecipe page;
    private long amount = 1;
    private float chance = 1;

    MaterialUnitEmiIngredient(
            EmiStack icon, List<EmiStack> aliases, Recipe.MaterialInputDisplay input, MaterialUnitEmiRecipe page) {
        this.icon = icon;
        this.aliases = aliases;
        this.input = input;
        this.page = page;
    }

    @Override
    public List<EmiStack> getEmiStacks() {
        return aliases;
    }

    /** Serializable single-stack icon exposed to EMI's {@code A}/{@code R}/{@code U} handlers. */
    EmiStack displayIcon() {
        return icon.copy().setChance(chance);
    }

    public boolean openSources() {
        if (page == null) return false;
        dev.emi.emi.api.EmiApi.displayRecipe(page);
        return true;
    }

    @Override
    public EmiIngredient copy() {
        return new MaterialUnitEmiIngredient(icon, aliases, input, page)
                .setAmount(amount)
                .setChance(chance);
    }

    @Override
    public long getAmount() {
        return amount;
    }

    @Override
    public EmiIngredient setAmount(long value) {
        amount = value;
        return this;
    }

    @Override
    public float getChance() {
        return chance;
    }

    @Override
    public EmiIngredient setChance(float value) {
        chance = value;
        return this;
    }

    @Override
    public void render(GuiGraphics draw, int x, int y, float delta, int flags) {
        icon.render(draw, x, y, delta, flags & ~RENDER_AMOUNT & ~RENDER_INGREDIENT);
        if ((flags & RENDER_AMOUNT) != 0) MaterialUnitDisplay.draw(draw, x, y, input.amount());
    }

    @Override
    public List<ClientTooltipComponent> getTooltip() {
        var result = new ArrayList<>(icon.getTooltip());
        for (var line : MaterialUnitDisplay.tooltip(input))
            result.add(ClientTooltipComponent.create(line.getVisualOrderText()));
        return result;
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || (other instanceof MaterialUnitEmiIngredient that
                        && icon.equals(that.icon)
                        && aliases.equals(that.aliases)
                        && Objects.equals(input, that.input));
    }

    @Override
    public int hashCode() {
        return Objects.hash(icon, aliases, input);
    }
}
