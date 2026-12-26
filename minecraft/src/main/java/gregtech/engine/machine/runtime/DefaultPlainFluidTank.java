package gregtech.engine.machine.runtime;

import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.PartContext;
import gregtech.api.platform.machine.PlainFluidTank;
import gregtech.api.platform.machine.StateReader;
import gregtech.api.platform.machine.StateWriter;
import gregtech.api.platform.machine.TransferMode;
import gregtech.engine.fluid.ContainerFluidIdentity;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.EmptyFluid;
import net.minecraft.world.level.material.Fluid;

/** Plain SDK boundary around the same long storage used by internal tanks. */
public final class DefaultPlainFluidTank implements PlainFluidTank {
    private final PartContext context;
    private final FluidTankGT tank;

    public DefaultPlainFluidTank(PartContext context, long capacity) {
        if (capacity <= 0) throw new IllegalArgumentException("Non-positive tank capacity: " + capacity);
        this.context = Objects.requireNonNull(context, "context");
        tank = new FluidTankGT(capacity);
    }

    @Override
    public long capacity() {
        return tank.baseCapacity();
    }

    @Override
    public long amount() {
        return tank.getAmount();
    }

    @Override
    public AddonFluidStack contents() {
        return snapshot(tank.getFluid());
    }

    private static AddonFluidStack snapshot(FluidAmount value) {
        return value.isEmpty() ? AddonFluidStack.EMPTY : AddonFluidStack.of(value.fluid(), value.amountInt());
    }

    private static boolean supported(Fluid fluid) {
        // FluidTankGT canonicalizes flowing variants. Never silently change an SDK caller's identity.
        return !(fluid instanceof EmptyFluid)
                && BuiltInRegistries.FLUID.getResourceKey(fluid).isPresent()
                && ContainerFluidIdentity.source(fluid) == fluid;
    }

    private static FluidAction action(TransferMode mode) {
        return switch (mode) {
            case SIMULATE -> FluidAction.SIMULATE;
            case EXECUTE -> FluidAction.EXECUTE;
        };
    }

    @Override
    public int fill(AddonFluidStack offered, TransferMode mode) {
        if (!context.canMutate() || offered.isEmpty() || !supported(offered.fluid())) return 0;
        int accepted = tank.fill(FluidAmount.of(offered.fluid(), offered.amount()), action(mode));
        if (accepted > 0 && mode == TransferMode.EXECUTE) context.changed(Change.INVENTORY);
        return accepted;
    }

    @Override
    public AddonFluidStack drain(int requested, TransferMode mode) {
        if (!context.canMutate() || requested <= 0) return AddonFluidStack.EMPTY;
        FluidAmount result = tank.drain(requested, action(mode));
        if (!result.isEmpty() && mode == TransferMode.EXECUTE) context.changed(Change.INVENTORY);
        return snapshot(result);
    }

    @Override
    public void save(StateWriter out) {
        if (tank.isEmpty()) return;
        out.putFluidType("fluid", tank.getFluidKey().fluid());
        out.putLong("amount", amount());
    }

    @Override
    public void load(StateReader in) {
        var keys = in.keys();
        if (keys.isEmpty()) {
            tank.setEmpty();
            return;
        }
        // Reject extra metadata rather than accepting a lossy projection as a plain fluid.
        if (!keys.equals(Set.of("fluid", "amount")))
            throw new IllegalArgumentException("Invalid plain tank fields: " + keys);
        Fluid fluid = in.getFluidType("fluid");
        long amount = in.getLong("amount", 0);
        if (!supported(fluid) || amount <= 0)
            throw new IllegalArgumentException("Invalid plain tank contents: " + fluid + " x " + amount);
        tank.setFluid(FluidAmount.of(fluid, amount));
    }
}
