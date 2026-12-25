package gregtech.content.transport.pipe.fluid;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidKey;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.FluidUnits;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ObjLongConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Contents in physical pipe and channel order, independent of the shared-pool cursor. */
public final class FluidPipeContents {
    private FluidPipeContents() {}

    /** Identifies each distinct stack once, retaining the first sample for display and balancing. */
    static List<FluidAmount> variants(FluidPipeTopology topology) {
        return scanVariants(topology, null);
    }

    private static List<FluidAmount> scanVariants(
            FluidPipeTopology topology, @Nullable ObjLongConsumer<FluidAmount> count) {
        Map<FluidKey, FluidAmount> seen = new HashMap<>();
        List<FluidAmount> order = new ArrayList<>();
        for (int node = 0; node < topology.size(); node++) {
            for (FluidTankGT tank : topology.pipe(node).channelTanks()) {
                if (tank.isEmpty()) continue;
                FluidAmount sample = tank.getFluidLong();
                FluidAmount match = seen.get(sample.key());
                if (match == null) {
                    seen.put(sample.key(), sample);
                    order.add(sample);
                    match = sample;
                }
                if (count != null) count.accept(match, tank.getAmount());
            }
        }
        return order;
    }

    /** The magnifying glass reports local channels followed by totals for each distinct fluid. */
    public static List<Component> describe(FluidPipeBlockEntity pipe) {
        Level level = pipe.getLevel();
        if (level == null) return List.of();
        List<Component> lines = new ArrayList<>();
        for (FluidTankGT tank : pipe.channelTanks()) {
            if (!tank.isEmpty()) lines.add(amountLine(tank.getFluidLong(), BigInteger.valueOf(tank.getAmount())));
        }

        FluidPipeTopology topology = FluidPipeTopology.scan(level, pipe);
        // A legacy tank can hold a long; the sum of several such tanks need not fit another long.
        Map<FluidAmount, BigInteger> totals = new IdentityHashMap<>();
        List<FluidAmount> variants = scanVariants(
                topology, (sample, amount) -> totals.merge(sample, BigInteger.valueOf(amount), BigInteger::add));
        if (variants.isEmpty()) {
            lines.add(Component.literal("=== This Fluid Pipe Network is empty ===")
                    .withStyle(ChatFormatting.WHITE));
        } else {
            lines.add(Component.literal("=== This Fluid Pipe Network contains: ===")
                    .withStyle(ChatFormatting.WHITE));
            for (FluidAmount sample : variants) lines.add(amountLine(sample, totals.get(sample)));
        }
        return lines;
    }

    private static Component amountLine(FluidAmount sample, BigInteger quantity) {
        String amount = String.format(Locale.ROOT, "%,d", quantity);
        if (quantity.compareTo(BigInteger.valueOf(1_000_000)) >= 0) amount = amount.replace(',', '_');
        return Component.empty()
                .append(Component.literal(amount + " " + FluidUnits.unit() + " of ")
                        .withStyle(ChatFormatting.WHITE))
                .append(sample.displayName().copy().withStyle(ChatFormatting.AQUA));
    }
}
