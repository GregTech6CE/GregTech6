package gregtech.content.blockentity.machine;

import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.machine.MachineInfo;
import gregtech.engine.multiblock.MultiblockTools;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;

/** The machine decides when to reveal the tanks; both sizes use the same long-amount readout. */
record TankInspection(FluidTankGT input, FluidTankGT output) {
    private static final MachineInfo<TankInspection> LINES = MachineInfo.<TankInspection>builder()
            .line(tanks -> Component.translatable(
                    "message.gt6ce.tank_inspection.input",
                    MultiblockTools.tankContent(
                            tanks.input(), Component.translatable("message.gt6ce.tank_inspection.empty"))))
            .line(tanks -> Component.translatable(
                    "message.gt6ce.tank_inspection.output",
                    MultiblockTools.tankContent(
                            tanks.output(), Component.translatable("message.gt6ce.tank_inspection.empty"))))
            .build();

    static void append(FluidTankGT input, FluidTankGT output, Consumer<Component> send) {
        LINES.emit(new TankInspection(input, output), send);
    }
}
