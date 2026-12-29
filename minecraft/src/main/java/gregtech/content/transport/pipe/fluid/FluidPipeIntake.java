package gregtech.content.transport.pipe.fluid;

import gregtech.bridge.stack.NbtCompat;
import gregtech.content.cover.ComponentCoverRuntime;
import gregtech.content.cover.CoverAttachmentBehaviors;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.CoverStackData;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** One collection operation belongs to the attachment, including while detached or dropped. */
final class FluidPipeIntake {
    private static final String CONTENTS = "gt.cover.intake";
    private final FluidTankGT batch;

    FluidPipeIntake(FluidPipeBlockEntity pipe, Direction side, boolean drain) {
        ItemStack stack = pipe.getCover(side);
        var lookup = pipe.getLevel().registryAccess();
        var tag = CoverStackData.readOrEmpty(stack);
        batch = new FluidTankGT(drain ? CoverAttachmentBehaviors.FLUID_BLOCK_AMOUNT : CoverItems.pumpThroughput(stack));
        if (tag.contains(CONTENTS)) NbtCompat.readTank(batch, tag.getCompound(CONTENTS), lookup);
        batch.setOnChanged(() -> {
            var data = CoverStackData.readOrEmpty(stack);
            if (batch.isEmpty()) data.remove(CONTENTS);
            else {
                CompoundTag saved = new CompoundTag();
                NbtCompat.writeTank(batch, saved, lookup);
                data.put(CONTENTS, saved);
            }
            CoverStackData.write(stack, data);
            pipe.setChanged();
        });
    }

    void tick(FluidPipeBlockEntity pipe, Direction side, boolean drain, long ticks) {
        var level = pipe.getLevel();
        boolean network = FluidNetworkSources.isTarget(pipe);
        if (!network && !batch.isEmpty()) {
            // A detached intake or world can move back to LOCAL without losing its last batch.
            batch.remove(pipe.fill(batch.getFluid(), FluidAction.EXECUTE));
            return;
        }
        GTFluidHandler target = network ? batch : pipe;
        if (drain) CoverAttachmentBehaviors.tickDrain(level, pipe.getBlockPos(), side, target, ticks);
        else ComponentCoverRuntime.tick(pipe, side, level.getGameTime(), network ? batch : null);
        if (network && !batch.isEmpty()) FluidPipeTickPhases.sources(level).local(pipe, side, batch);
    }
}
