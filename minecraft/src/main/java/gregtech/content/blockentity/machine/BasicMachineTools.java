package gregtech.content.blockentity.machine;

import gregtech.engine.energy.FaceConfig;
import gregtech.engine.machine.MachineInfo;
import gregtech.engine.machine.MachineToolSettings;
import gregtech.engine.machine.MachineToolSettings.Transfer;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** Tool interactions and automatic transfer settings of a basic machine. */
final class BasicMachineTools {
    private record Inspection(MachineToolSettings settings, FaceConfig faces) {}

    private static final MachineInfo<Inspection> INSPECTION = inspection();

    private static MachineInfo<Inspection> inspection() {
        var rows = MachineInfo.<Inspection>builder()
                .include(state -> state.settings().mode(), MachineRecipeTools.MODE);
        for (var transfer : Transfer.values())
            rows.lineWhen(
                    state -> FaceConfig.autoValid(transfer.side(state.faces())),
                    state -> Component.translatable(
                            transfer.message(state.settings().enabled(transfer))));
        return rows.build();
    }

    private final BasicMachineBlockEntity machine;
    private final MachineToolSettings settings = new MachineToolSettings();

    BasicMachineTools(BasicMachineBlockEntity machine) {
        this.machine = machine;
    }

    void save(CompoundTag tag) {
        settings.save(tag);
    }

    void load(CompoundTag tag) {
        settings.load(tag);
    }

    boolean enabled(Transfer transfer) {
        return settings.enabled(transfer);
    }

    MachineToolSettings.Mode mode() {
        return settings.mode();
    }

    long configureTransfers(Direction face, List<Component> messages) {
        var faceConfig = machine.faceConfig();
        long cost = 0;
        for (var transfer : Transfer.values()) {
            int side = transfer.side(faceConfig);
            if (FaceConfig.autoValid(side) && machine.relativeToAbsolute(side) == face) {
                settings.toggle(transfer);
                messages.add(Component.translatable(transfer.message(settings.enabled(transfer))));
                cost += 10000;
            }
        }
        if (cost == 0) messages.add(Component.translatable("message.gt6ce.machine.no_auto_transfer"));
        return cost;
    }

    void appendInspection(List<Component> messages, FaceConfig faceConfig) {
        INSPECTION.emit(new Inspection(settings, faceConfig), messages::add);
    }
}
