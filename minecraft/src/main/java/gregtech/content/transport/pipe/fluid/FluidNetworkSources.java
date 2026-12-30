package gregtech.content.transport.pipe.fluid;

import gregtech.GregTechConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Offers last one level tick. Inventory and the right to spend it stay with the producer. */
public final class FluidNetworkSources {
    private final Map<FluidTankGT, Stock> stocks = new IdentityHashMap<>();
    private final List<Inlet> offers = new ArrayList<>();
    private final List<Runnable> checks = new ArrayList<>();

    static final class Stock {
        final BlockEntity owner;
        final FluidTankGT tank;
        final FluidAmount fluid;
        long remaining, floor;
        int group;
        boolean shared;

        Stock(BlockEntity owner, FluidTankGT tank) {
            this.owner = owner;
            this.tank = tank;
            fluid = tank.getFluidLong();
            remaining = fluid.amount();
        }

        long available() {
            if (owner.isRemoved() || remaining == 0 || !tank.getFluidKey().equals(fluid.key())) return 0;
            long spendable = Math.min(remaining, tank.getAmount() - floor);
            return spendable <= 0
                    ? 0
                    : tank.drain(FluidTankGT.bindInt(spendable), FluidAction.SIMULATE)
                            .amount();
        }
    }

    record Inlet(FluidPipeBlockEntity pipe, Direction face, Stock stock, ItemStack cover, long portLimit) {
        boolean attached() {
            if (pipe.isRemoved() || stock.owner.isRemoved()) return false;
            if (face == null) return true; // Only old, already-stored pipe contents.
            if (!cover.isEmpty())
                return pipe.getCover(face) == cover && !pipe.panels().stopped();
            return pipe.connected(face) && pipe.permitsFlow(face, true, stock.fluid);
        }
    }

    public static boolean isTarget(BlockEntity target) {
        return target instanceof FluidPipeBlockEntity
                && GregTechConfig.fluidDistribution() == GregTechConfig.FluidDistribution.NETWORK;
    }

    /**
     * True means the pipe handles this outlet, even when blocked. Multiple openings on the
     * same tank share one withdrawal limit; the boiler's pressure reserve is not drainable.
     * The tank's normal change callback notifies its owner on withdrawal or refund.
     */
    public static boolean offer(
            BlockEntity owner, BlockEntity target, Direction targetFace, FluidTankGT tank, long maxAmount) {
        return offer(owner, target, targetFace, tank, maxAmount, maxAmount);
    }

    public static boolean offer(
            BlockEntity owner,
            BlockEntity target,
            Direction targetFace,
            FluidTankGT tank,
            long maxAmount,
            long portLimit) {
        if (!isTarget(target)) return false;
        var pipe = (FluidPipeBlockEntity) target;
        if (maxAmount > 0 && !tank.isEmpty() && pipe.connected(targetFace)) {
            FluidPipeTickPhases.sources(pipe.getLevel())
                    .add(owner, pipe, targetFace, tank, maxAmount, ItemStack.EMPTY, portLimit);
        }
        return true;
    }

    public static void afterRouting(BlockEntity owner, Runnable check) {
        FluidPipeTickPhases.sources(owner.getLevel()).checks.add(() -> {
            if (!owner.isRemoved()) check.run();
        });
    }

    void local(FluidPipeBlockEntity pipe, Direction side, FluidTankGT tank) {
        if (!tank.isEmpty())
            add(
                    pipe,
                    pipe,
                    side,
                    tank,
                    tank.getAmount(),
                    side == null ? ItemStack.EMPTY : pipe.getCover(side),
                    tank.getAmount());
    }

    private void add(
            BlockEntity owner,
            FluidPipeBlockEntity pipe,
            Direction face,
            FluidTankGT tank,
            long budget,
            ItemStack cover,
            long portLimit) {
        Stock stock = stocks.get(tank);
        if (stock == null) {
            stock = new Stock(owner, tank);
            stocks.put(tank, stock);
        } else stock.shared = true;
        // Each declaration is a limit on the same stock, never permission to undo a
        // previous reservation. Per-face throughput is independent of this ceiling.
        stock.remaining = Math.min(stock.remaining, budget);
        stock.floor = Math.max(stock.floor, tank.getAmount() - budget);
        offers.add(new Inlet(pipe, face, stock, cover, portLimit));
    }

    void route() {
        Map<FluidPipeNetwork, List<Inlet>> components = new java.util.LinkedHashMap<>();
        for (Inlet inlet : offers) {
            if (!inlet.attached() || inlet.stock.available() == 0) continue;
            FluidPipeNetwork network = FluidPipeNetworks.networkOf(inlet.pipe);
            if (network != null)
                components.computeIfAbsent(network, key -> new ArrayList<>()).add(inlet);
        }
        components.forEach((network, sources) -> {
            if (network.valid()) network.route(sources);
        });
        for (Runnable check : checks) check.run();
    }

    boolean pending() {
        return !offers.isEmpty() || !checks.isEmpty();
    }

    void clear() {
        offers.clear();
        stocks.clear();
        checks.clear();
    }
}
