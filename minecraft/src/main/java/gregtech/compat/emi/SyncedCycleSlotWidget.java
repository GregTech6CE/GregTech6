package gregtech.compat.emi;

import dev.emi.emi.api.render.EmiTooltipComponents;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.ViewerCycleClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Synchronized cycling EMI slot widget backed by {@link CycleSpec} and {@link ViewerCycleClock}.
 *
 * <p>All correlated input and output slots flip on the exact same 1-second boundary with zero RNG
 * drift, render the multi-option corner badge only when at least two distinct entries cycle, and
 * optionally prepend EMI's accepts-list tooltip grid on correlated input slots while keeping
 * {@code A}/{@code R}/{@code U} bound to the currently displayed frame.</p>
 */
final class SyncedCycleSlotWidget extends BaseEmiSlotWidget {
    private final CycleSpec cycle;
    private final int recipeSeed;
    private final List<EmiIngredient> frames;
    private final List<EmiIngredient> distinctCandidates;
    private final boolean showAcceptsTooltip;
    private final LongSupplier clock;
    private long lastStep = Long.MIN_VALUE;
    private EmiIngredient activeFrame = EmiStack.EMPTY;

    SyncedCycleSlotWidget(
            CycleSpec cycle, int recipeSeed, List<EmiIngredient> frames, boolean showAcceptsTooltip, int x, int y) {
        this(cycle, recipeSeed, frames, showAcceptsTooltip, x, y, ViewerCycleClock.WALL_CLOCK_SECONDS);
    }

    SyncedCycleSlotWidget(
            CycleSpec cycle,
            int recipeSeed,
            List<EmiIngredient> frames,
            boolean showAcceptsTooltip,
            int x,
            int y,
            LongSupplier clock) {
        super(EmiStack.EMPTY, x, y);
        this.cycle = Objects.requireNonNull(cycle, "cycle");
        this.recipeSeed = recipeSeed;
        this.frames = List.copyOf(Objects.requireNonNull(frames, "frames"));
        this.distinctCandidates = EmiDynamicSupport.distinctNonEmpty(
                this.frames, EmiIngredient::isEmpty, SyncedCycleSlotWidget::visualKey);
        this.showAcceptsTooltip = showAcceptsTooltip;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    private static Object visualKey(EmiIngredient ingredient) {
        if (ingredient instanceof EmiStack emiStack) {
            ItemStack itemStack = emiStack.getItemStack();
            if (!itemStack.isEmpty()) {
                return EmiDynamicSupport.itemVisualKey(itemStack, emiStack.getAmount());
            }
            return new EmiDynamicSupport.VisualStackKey(emiStack.getKey(), emiStack, emiStack.getAmount());
        }
        return ingredient;
    }

    @Override
    public EmiIngredient getStack() {
        if (frames.isEmpty()) {
            return EmiStack.EMPTY;
        }
        long step = clock.getAsLong();
        if (step != lastStep) {
            lastStep = step;
            int index = cycle.frameIndex(recipeSeed, step);
            activeFrame = index >= 0 && index < frames.size() ? frames.get(index) : EmiStack.EMPTY;
        }
        return activeFrame;
    }

    @Override
    public void drawOverlay(GuiGraphics draw, int mouseX, int mouseY, float delta) {
        if (EmiDynamicSupport.shouldShowCyclingBadge(distinctCandidates.size())) {
            EmiIngredient current = getStack();
            if (!current.isEmpty()) {
                renderMultiOptionBadge(draw, current);
            }
        }
        super.drawOverlay(draw, mouseX, mouseY, delta);
    }

    @Override
    public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        EmiIngredient current = getStack();
        if (current.isEmpty()) {
            return List.of();
        }
        var list = new ArrayList<ClientTooltipComponent>();
        if (EmiDynamicSupport.shouldShowAcceptsTooltip(showAcceptsTooltip, distinctCandidates.size())) {
            list.add(EmiTooltipComponents.of(Component.translatable("tooltip.emi.accepts")));
            list.add(EmiTooltipComponents.getIngredientTooltipComponent(distinctCandidates));
        }
        list.addAll(current.getTooltip());
        addSlotTooltip(list);
        return list;
    }
}
