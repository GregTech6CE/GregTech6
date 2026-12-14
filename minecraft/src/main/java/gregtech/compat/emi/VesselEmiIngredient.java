package gregtech.compat.emi;

import dev.emi.emi.api.stack.EmiStack;
import gregtech.content.item.PortableFluidContainerItem;
import gregtech.content.item.WoodenBucketItem;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

final class VesselEmiIngredient extends MachineEmiIngredient {
    private final List<List<EmiStack>> shapes;

    VesselEmiIngredient(List<EmiStack> stacks, long amount) {
        super(stacks, amount);
        var groups = new LinkedHashMap<Object, List<EmiStack>>();
        for (var stack : stacks) {
            var item = stack.getItemStack().getItem();
            Object shape = item instanceof PortableFluidContainerItem vessel
                    ? vessel.shapeId()
                    : item instanceof WoodenBucketItem ? WoodenBucketItem.class : item;
            groups.computeIfAbsent(shape, ignored -> new ArrayList<>()).add(stack);
        }
        shapes = List.copyOf(groups.values());
    }

    @Override
    public VesselEmiIngredient copy() {
        var copy = new VesselEmiIngredient(getEmiStacks(), getAmount());
        copy.setChance(getChance());
        return copy;
    }

    @Override
    EmiStack current() {
        long second = System.currentTimeMillis() / 1000;
        var group = shapes.get((int) (second % shapes.size()));
        return group.get((int) (second / shapes.size() % group.size()));
    }

    @Override
    public List<ClientTooltipComponent> getTooltip() {
        var tooltip = super.getTooltip();
        long round = System.currentTimeMillis() / 1000 / shapes.size();
        tooltip.add(
                1,
                new Row(shapes.stream()
                        .map(group -> group.get((int) (round % group.size())))
                        .toList()));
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
