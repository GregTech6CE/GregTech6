package gregtech.content.transport.pipe.fluid;

import gregtech.engine.fluid.FluidUnits;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

public final class FluidPipeContents {
    private FluidPipeContents() {}

    /** Show flow through the inspected pipe, not a sum that counts the same fluid at every hop. */
    public static List<Component> describe(FluidPipeBlockEntity pipe) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(
                "tooltip.gt6ce.pipe.flow", pipe.progressValue(null), pipe.progressMaximum(null), FluidUnits.unit()));
        for (int i = 0; i < pipe.getTanks(); i++) {
            var flow = pipe.channelFlow(i);
            if (flow.isEmpty()) break;
            lines.add(Component.translatable(
                    "tooltip.gt6ce.pipe.channel_flow", i + 1, flow.displayName(), flow.amount(), FluidUnits.unit()));
        }
        return lines;
    }
}
