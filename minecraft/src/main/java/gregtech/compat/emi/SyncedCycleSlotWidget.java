package gregtech.compat.emi;

import dev.emi.emi.api.render.EmiRender;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import gregtech.compat.common.dynamic.CycleSpec;
import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Synchronized cycling EMI slot widget backed by {@link CycleSpec} and a monotonic 1-second clock.
 *
 * <p>All correlated input slots and the output slot of one recipe share the same {@link CycleSpec}
 * and {@code recipeSeed}, guaranteeing lockstep frame playback with zero RNG drift.</p>
 */
final class SyncedCycleSlotWidget extends SlotWidget {
    static final LongSupplier MONOTONIC_SECONDS = () -> Math.floorDiv(System.nanoTime(), 1_000_000_000L);

    private final CycleSpec cycle;
    private final int recipeSeed;
    private final List<EmiIngredient> frames;
    private final LongSupplier clock;
    private long lastStep = Long.MIN_VALUE;
    private EmiIngredient activeFrame = EmiStack.EMPTY;

    SyncedCycleSlotWidget(CycleSpec cycle, int recipeSeed, List<EmiIngredient> frames, int x, int y) {
        this(cycle, recipeSeed, frames, x, y, MONOTONIC_SECONDS);
    }

    SyncedCycleSlotWidget(
            CycleSpec cycle, int recipeSeed, List<EmiIngredient> frames, int x, int y, LongSupplier clock) {
        super(EmiStack.EMPTY, x, y);
        this.cycle = Objects.requireNonNull(cycle, "cycle");
        this.recipeSeed = recipeSeed;
        this.frames = List.copyOf(Objects.requireNonNull(frames, "frames"));
        this.clock = Objects.requireNonNull(clock, "clock");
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
        if (frames.size() > 1) {
            EmiIngredient current = getStack();
            if (!current.isEmpty()) {
                int offset = output ? 5 : 1;
                EmiRender.renderIngredientIcon(current, draw, x + offset, y + offset);
            }
        }
        super.drawOverlay(draw, mouseX, mouseY, delta);
    }
}
