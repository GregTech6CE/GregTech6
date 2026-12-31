package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.content.multiblock.OriginalMultiblockOutputRules;
import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.machine.runtime.PartContext;
import gregtech.engine.multiblock.StructureOutputs;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.function.LongConsumer;
import net.minecraft.nbt.CompoundTag;

/** A rear port and its display. The converter decides whether an unaccepted pulse dissipates or stays buffered. */
final class ShaftOutput {
    private final PartContext context;
    private final TrackedMultiblock controller;
    private final Runnable sync;
    private final EnergyConversionMeter meter = new EnergyConversionMeter();
    private boolean formed, active;

    ShaftOutput(PartContext context, TrackedMultiblock controller, Runnable sync) {
        this.context = context;
        this.controller = controller;
        this.sync = sync;
    }

    EnergyConversionMeter meter() {
        return meter;
    }

    boolean emit(EnergyType type, long size) {
        return emit(type, size, ignored -> {});
    }

    boolean emit(EnergyType type, long size, LongConsumer debit) {
        if (size <= 0 || !context.canMutate()) return false;
        var level = context.owner().getLevel();
        return StructureOutputs.energy(controller, OriginalMultiblockOutputRules.SHAFT, type, size, 1, accepted -> {
                    debit.accept(size);
                    meter.output(level.getGameTime(), size, accepted);
                })
                > 0;
    }

    boolean formed() {
        return formed;
    }

    boolean active() {
        return active;
    }

    void updateRotor(boolean formed, boolean active) {
        active &= formed;
        if (this.formed == formed && this.active == active || !context.canMutate()) return;
        this.formed = formed;
        this.active = active;
        sync.run();
    }

    void save(CompoundTag tag) {
        tag.putBoolean("gt.rotor_formed", formed);
        tag.putBoolean("gt.rotor_active", active);
    }

    void load(CompoundTag tag) {
        formed = tag.getBoolean("gt.rotor_formed");
        active = formed && tag.getBoolean("gt.rotor_active");
    }
}
