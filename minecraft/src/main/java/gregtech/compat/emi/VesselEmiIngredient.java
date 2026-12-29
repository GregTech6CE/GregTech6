package gregtech.compat.emi;

import dev.emi.emi.api.render.EmiTooltipComponents;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.compat.common.dynamic.ViewerCycleClock;
import gregtech.content.item.PortableFluidContainerItem;
import gregtech.content.item.WoodenBucketItem;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;

final class VesselEmiIngredient extends MachineEmiIngredient {
    private final List<List<EmiStack>> shapes;

    VesselEmiIngredient(List<EmiStack> stacks, long amount) {
        this(stacks, amount, ViewerCycleClock.WALL_CLOCK_SECONDS);
    }

    VesselEmiIngredient(List<EmiStack> stacks, long amount, LongSupplier clock) {
        super(stacks, amount, clock);
        this.shapes = EmiDynamicSupport.groupByKey(stacks, VesselEmiIngredient::shapeKey);
    }

    private static Object shapeKey(EmiStack stack) {
        var item = stack.getItemStack().getItem();
        if (item instanceof PortableFluidContainerItem vessel) {
            return vessel.shapeId();
        }
        return item instanceof WoodenBucketItem ? WoodenBucketItem.class : item;
    }

    @Override
    public VesselEmiIngredient copy() {
        var copy = new VesselEmiIngredient(getEmiStacks(), getAmount(), clock());
        copy.setChance(getChance());
        return copy;
    }

    @Override
    EmiStack current() {
        return EmiDynamicSupport.pickGrouped(shapes, currentStep());
    }

    @Override
    public List<ClientTooltipComponent> getTooltip() {
        if (!isCycling()) {
            return new ArrayList<>(decorated().getTooltip());
        }
        var tooltip = new ArrayList<ClientTooltipComponent>();
        tooltip.add(EmiTooltipComponents.of(Component.translatable("tooltip.emi.accepts")));
        tooltip.add(new Row(EmiDynamicSupport.currentGroupRound(shapes, currentStep())));
        tooltip.addAll(decorated().getTooltip());
        return tooltip;
    }

    private record Row(List<EmiStack> icons) implements ClientTooltipComponent {
        @Override
        public int getWidth(Font font) {
            return icons.size() * 18;
        }

        @Override
        public int getHeight() {
            return 18;
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            for (var icon : icons) {
                icon.render(graphics, x, y, 0, RENDER_ICON);
                x += 18;
            }
        }
    }
}
