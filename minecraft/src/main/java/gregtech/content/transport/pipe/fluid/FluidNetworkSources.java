package gregtech.content.transport.pipe.fluid;

import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Offers last one level tick. Inventory and the right to spend it stay with the producer. */
public final class FluidNetworkSources {
    private final Map<GTFluidHandler, Stock> stocks = new IdentityHashMap<>();
    private final List<Inlet> offers = new ArrayList<>();
    private final List<Runnable> checks = new ArrayList<>();

    static final class Stock {
        final BlockEntity owner;
        final GTFluidHandler source;
        final FluidAmount fluid;
        final FluidPipeIntake pump;
        final Consumer<FluidAmount> refund;
        long remaining, floor;
        int group;
        boolean shared;

        Stock(
                BlockEntity owner,
                GTFluidHandler source,
                FluidAmount fluid,
                FluidPipeIntake pump,
                Consumer<FluidAmount> refund) {
            this.owner = owner;
            this.source = source;
            this.fluid = fluid;
            this.pump = pump;
            this.refund = refund;
            remaining = fluid.amount();
        }

        long available() {
            return available(remaining);
        }

        long available(long requested) {
            if (owner.isRemoved() || remaining == 0) return 0;
            long limit = Math.min(requested, remaining);
            if (pump != null) limit = Math.min(limit, pump.remaining());
            else if (source instanceof FluidTankGT tank) {
                if (!tank.getFluidKey().equals(fluid.key())) return 0;
                limit = Math.min(limit, tank.getAmount() - floor);
                return limit <= 0
                        ? 0
                        : tank.drain(FluidTankGT.bindInt(limit), FluidAction.SIMULATE)
                                .amount();
            }
            return limit <= 0
                    ? 0
                    : source.drain(fluid.withAmount(FluidTankGT.bindInt(limit)), FluidAction.SIMULATE)
                            .amount();
        }

        int withdraw(int amount) {
            if (pump == null && source instanceof FluidTankGT tank) return (int) tank.remove(amount);
            return source.drain(fluid.withAmount(amount), FluidAction.EXECUTE).amountInt();
        }

        void settle(int spent, int unused) {
            if (unused > 0) {
                var excess = fluid.withAmount(unused);
                if (refund != null) refund.accept(excess);
                else source.fill(excess, FluidAction.EXECUTE);
            }
            remaining -= spent;
            if (pump != null) pump.spend(spent);
        }
    }

    private static boolean live(BlockEntity owner) {
        return !owner.isRemoved() && (!(owner instanceof MachineBlockEntity machine) || machine.permitsTransfer(true));
    }

    record Inlet(
            FluidPipeBlockEntity pipe,
            Direction face,
            Stock stock,
            ItemStack cover,
            long portLimit,
            BooleanSupplier open) {
        boolean attached() {
            if (pipe.isRemoved() || !live(stock.owner) || !open.getAsBoolean()) return false;
            if (!cover.isEmpty())
                return pipe.getCover(face) == cover && !pipe.panels().stopped();
            return pipe.connected(face) && pipe.permitsFlow(face, true, stock.fluid);
        }
    }

    public static boolean isTarget(BlockEntity target) {
        return target instanceof FluidPipeBlockEntity;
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
        return offer(owner, target, targetFace, tank, maxAmount, portLimit, () -> true);
    }

    /** The machine keeps its stock until routing; recheck the original outlet before spending it. */
    public static boolean offer(
            BlockEntity owner,
            BlockEntity target,
            Direction targetFace,
            FluidTankGT tank,
            long maxAmount,
            long portLimit,
            BooleanSupplier open) {
        if (!isTarget(target)) return false;
        var pipe = (FluidPipeBlockEntity) target;
        if (maxAmount > 0 && !tank.isEmpty() && pipe.connected(targetFace)) {
            FluidPipeTickPhases.sources(pipe.getLevel())
                    .add(owner, pipe, targetFace, tank, maxAmount, ItemStack.EMPTY, portLimit, open);
        }
        return true;
    }

    public static void afterRouting(BlockEntity owner, Runnable check) {
        FluidPipeTickPhases.sources(owner.getLevel()).checks.add(() -> {
            if (live(owner)) check.run();
        });
    }

    /** A live, typed outlet such as an infinite tank or a shared inventory. Recheck the
     * specific fluid on each withdrawal; an earlier endpoint may have emptied the source. */
    public static <T extends BlockEntity & GTFluidHandler> boolean offerFrom(
            T owner, BlockEntity target, Direction face, FluidAmount fluid, Consumer<FluidAmount> refund) {
        return offerFrom(owner, target, face, fluid, refund, () -> true);
    }

    public static <T extends BlockEntity & GTFluidHandler> boolean offerFrom(
            T owner,
            BlockEntity target,
            Direction face,
            FluidAmount fluid,
            Consumer<FluidAmount> refund,
            BooleanSupplier open) {
        if (!isTarget(target)) return false;
        var pipe = (FluidPipeBlockEntity) target;
        if (pipe.connected(face) && !fluid.isEmpty()) {
            var queue = FluidPipeTickPhases.sources(pipe.getLevel());
            var stock = queue.stock(owner, owner, fluid, refund);
            queue.offers.add(new Inlet(pipe, face, stock, ItemStack.EMPTY, fluid.amount(), open));
        }
        return true;
    }

    boolean pump(
            FluidPipeBlockEntity pipe,
            Direction side,
            BlockEntity owner,
            GTFluidHandler source,
            FluidAmount fluid,
            FluidPipeIntake intake) {
        var stock = new Stock(owner, source, fluid, intake, null);
        // Machines also expose input-only slots in their tank list. They cost no channel.
        if (stock.available() == 0) return false;
        offers.add(new Inlet(pipe, side, stock, pipe.getCover(side), intake.remaining(), () -> true));
        return true;
    }

    void drain(FluidPipeBlockEntity pipe, Direction side, FluidTankGT batch) {
        add(pipe, pipe, side, batch, batch.getAmount(), pipe.getCover(side), batch.getAmount(), () -> true);
    }

    private Stock stock(BlockEntity owner, GTFluidHandler source, FluidAmount fluid, Consumer<FluidAmount> refund) {
        Stock stock = stocks.get(source);
        if (stock == null) {
            stock = new Stock(owner, source, fluid, null, refund);
            stocks.put(source, stock);
        } else stock.shared = true;
        return stock;
    }

    private void add(
            BlockEntity owner,
            FluidPipeBlockEntity pipe,
            Direction face,
            FluidTankGT tank,
            long budget,
            ItemStack cover,
            long portLimit,
            BooleanSupplier open) {
        Stock stock = stock(owner, tank, tank.getFluidLong(), null);
        // Each declaration is a limit on the same stock, never permission to undo a
        // previous reservation. Per-face throughput is independent of this ceiling.
        stock.remaining = Math.min(stock.remaining, budget);
        stock.floor = Math.max(stock.floor, tank.getAmount() - budget);
        offers.add(new Inlet(pipe, face, stock, cover, portLimit, open));
    }

    void route() {
        Map<FluidPipeNetwork, List<Inlet>> components = new java.util.LinkedHashMap<>();
        for (Inlet inlet : offers) {
            if (!inlet.attached() || inlet.stock.pump == null && inlet.stock.available() == 0) continue;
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
