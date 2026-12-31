package gregtech.compat.emi;

import dev.emi.emi.api.render.EmiRender;
import dev.emi.emi.api.render.EmiTooltipComponents;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.compat.common.dynamic.ViewerCycleClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;

/** Explicit viewer aliases: no attempt to rediscover them by scanning every item tag. */
class MachineEmiIngredient implements EmiIngredient {
    final List<EmiStack> alternatives;
    private List<EmiStack> countedStacks;
    private final LongSupplier clock;
    private long amount;
    private float chance = 1;
    private EmiStack renderedSource, rendered;
    private long renderedAmount;
    private float renderedChance;

    MachineEmiIngredient(List<EmiStack> alternatives, long amount) {
        this(alternatives, amount, ViewerCycleClock.WALL_CLOCK_SECONDS);
    }

    MachineEmiIngredient(List<EmiStack> alternatives, long amount, LongSupplier clock) {
        if (alternatives.isEmpty()) throw new IllegalArgumentException("Empty machine ingredient");
        this.alternatives = List.copyOf(alternatives);
        this.amount = amount;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Reuse the current decorated candidate until rotation or amount/chance actually changes. */
    EmiStack decorated() {
        var source = current();
        if (source != renderedSource || amount != renderedAmount || chance != renderedChance) {
            renderedSource = source;
            renderedAmount = amount;
            renderedChance = chance;
            rendered = EmiSlots.counted(source, amount).setChance(chance);
        }
        return rendered;
    }

    boolean isCycling() {
        return EmiDynamicSupport.shouldShowCyclingBadge(alternatives.size());
    }

    final long currentStep() {
        return clock.getAsLong();
    }

    final LongSupplier clock() {
        return clock;
    }

    @Override
    public List<EmiStack> getEmiStacks() {
        // EMI reads the parent amount for the tree but each stack for inventory availability.
        // Never mutate shared unit stacks when a different recipe requests a different amount.
        if (amount == 1) return alternatives;
        if (countedStacks == null)
            countedStacks = alternatives.stream()
                    .map(stack -> EmiSlots.counted(stack, amount))
                    .toList();
        return countedStacks;
    }

    @Override
    public EmiIngredient copy() {
        return new MachineEmiIngredient(alternatives, amount, clock).setChance(chance);
    }

    @Override
    public long getAmount() {
        return amount;
    }

    @Override
    public EmiIngredient setAmount(long amount) {
        if (this.amount != amount) countedStacks = null;
        this.amount = amount;
        return this;
    }

    @Override
    public float getChance() {
        return chance;
    }

    @Override
    public EmiIngredient setChance(float chance) {
        this.chance = chance;
        return this;
    }

    EmiStack current() {
        return alternatives.get(ViewerCycleClock.indexFor(currentStep(), alternatives.size()));
    }

    @Override
    public void render(GuiGraphics draw, int x, int y, float delta, int flags) {
        decorated().render(draw, x, y, delta, flags & ~RENDER_INGREDIENT);
        if ((flags & RENDER_INGREDIENT) != 0 && isCycling()) {
            EmiRender.renderIngredientIcon(this, draw, x, y);
        }
    }

    @Override
    public List<ClientTooltipComponent> getTooltip() {
        if (!isCycling()) {
            return new ArrayList<>(decorated().getTooltip());
        }
        var tooltip = new ArrayList<ClientTooltipComponent>();
        tooltip.add(EmiTooltipComponents.of(Component.translatable("tooltip.emi.accepts")));
        tooltip.add(EmiTooltipComponents.getIngredientTooltipComponent(getEmiStacks()));
        tooltip.addAll(decorated().getTooltip());
        return tooltip;
    }

    // Identity compares only the immutable alternatives list (matching EMI's EmiStack / TagEmiIngredient
    // contract so mutating amount/chance via EmiIngredient setters never breaks hash-based collections).
    @Override
    public boolean equals(Object other) {
        return this == other || (other instanceof MachineEmiIngredient that && alternatives.equals(that.alternatives));
    }

    @Override
    public int hashCode() {
        return alternatives.hashCode();
    }
}
