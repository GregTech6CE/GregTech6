package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineParts;
import gregtech.api.platform.machine.PartContext;
import gregtech.api.platform.machine.PartKey;
import gregtech.content.multiblock.OriginalMultiblockOutputRules;
import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.multiblock.StructureOutputs;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import net.minecraft.nbt.CompoundTag;

/** A rear port and its display. The converter decides whether an unaccepted pulse dissipates or stays buffered. */
final class ShaftOutput {
    private static final PartKey<ShaftOutput> SHAFT = new PartKey<>("gt6ce:shaft", ShaftOutput.class);

    private final PartContext context;
    private final TrackedMultiblock controller;
    private final Runnable sync;
    private final EnergyConversionMeter meter = new EnergyConversionMeter();
    private boolean formed, active;

    static ShaftOutput install(MachineParts parts, TrackedMultiblock controller, Runnable sync) {
        return parts.add(SHAFT, context -> new ShaftOutput(context, controller, sync));
    }

    private ShaftOutput(PartContext context, TrackedMultiblock controller, Runnable sync) {
        this.context = context;
        this.controller = controller;
        this.sync = sync;
    }

    EnergyConversionMeter meter() {
        return meter;
    }

    boolean emit(EnergyType type, long size) {
        if (size <= 0 || !context.canMutate()) return false;
        var level = context.owner().getLevel();
        if (StructureOutputs.energy(controller, OriginalMultiblockOutputRules.SHAFT, type, size, 1) <= 0) return false;
        meter.output(level.getGameTime(), size, 1);
        return true;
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
