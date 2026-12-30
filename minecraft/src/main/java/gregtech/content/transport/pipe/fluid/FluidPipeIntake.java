package gregtech.content.transport.pipe.fluid;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.cover.ComponentCoverRules;
import gregtech.content.cover.ComponentCoverRuntime;
import gregtech.content.cover.CoverAttachmentBehaviors;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.CoverStackData;
import gregtech.engine.fluid.FluidKey;
import gregtech.engine.fluid.FluidTankGT;
import java.util.HashSet;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/** Only the Drain collects indivisible world blocks. A pump spends a periodic allowance at the source. */
final class FluidPipeIntake {
    private final ItemStack stack;
    private final FluidTankGT batch;
    private long savedAmount;
    private int remaining;
    private int nextTank;
    private long expires;

    FluidPipeIntake(FluidPipeBlockEntity pipe, Direction side, boolean drain) {
        stack = pipe.getCover(side);
        batch = drain
                ? CoverStackData.intakeBatch(
                        CoverStackData.read(stack), pipe.getLevel().registryAccess())
                : null;
        if (batch != null) savedAmount = batch.getAmount();
    }

    void tick(FluidPipeBlockEntity pipe, Direction side, long ticks) {
        var level = pipe.getLevel();
        if (batch != null) {
            CoverAttachmentBehaviors.tickDrain(level, pipe.getBlockPos(), side, batch, ticks);
            if (!batch.isEmpty()) FluidPipeTickPhases.sources(level).local(pipe, side, batch);
            return;
        }

        long now = level.getGameTime();
        if (ComponentCoverRules.due(ComponentCoverRules.Kind.PUMP, CoverItems.tierIndex(stack), now, false)) {
            remaining = CoverItems.pumpThroughput(stack);
            expires = now + ComponentCoverRules.PUMP_PERIOD;
        }
        if (remaining == 0 || now >= expires || !ComponentCoverRuntime.allowsFluid(stack, true)) return;
        var owner = ComponentCoverRuntime.neighbor(pipe, side);
        if (owner == null) return;
        var source = BlockCapabilities.fluidHandler(owner, side.getOpposite());
        if (source == null) return;
        int tanks = source.getTanks();
        // Each distinct variant would start a network solve. Offer at most one per physical
        // channel, rotating through larger inventories so a blocked variant cannot monopolize it.
        int channels = pipe.spec().tankCount();
        var seen = channels > 1 && tanks > 1 ? new HashSet<FluidKey>() : null;
        for (int i = 0; i < tanks && channels > 0; i++) {
            if (nextTank >= tanks) nextTank = 0;
            var fluid = source.getFluidInTank(nextTank++);
            if (fluid.isEmpty() || seen != null && !seen.add(fluid.key())) continue;
            // Tank metadata identifies a candidate; the sided drain decides the actual availability.
            if (FluidPipeTickPhases.sources(level).pump(pipe, side, owner, source, fluid.withAmount(remaining), this))
                channels--;
        }
    }

    int remaining() {
        return remaining;
    }

    void spend(int amount) {
        remaining -= amount;
    }

    /** Save only the final residue, not the transient amount collected before dispatch. */
    boolean save(FluidPipeBlockEntity pipe) {
        if (batch == null || savedAmount == batch.getAmount()) return false;
        CoverStackData.saveIntakeBatch(stack, batch, pipe.getLevel().registryAccess());
        savedAmount = batch.getAmount();
        return true;
    }
}
