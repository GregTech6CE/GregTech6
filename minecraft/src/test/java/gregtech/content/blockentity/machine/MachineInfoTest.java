package gregtech.content.blockentity.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.machine.MachineInfo;
import gregtech.engine.machine.MachineToolSettings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

class MachineInfoTest {
    @Test
    void definitionsFreezeInOrderAndOnlyReadVisibleRowsOnDemand() {
        var reads = new ArrayList<Integer>();
        var shared = MachineInfo.<Integer>builder()
                .lineWhen(n -> n > 0, n -> {
                    reads.add(n);
                    return Component.literal(n.toString());
                })
                .build();
        var builder = MachineInfo.<String>builder()
                .line(Component::literal)
                .include(String::length, shared)
                .line(s -> Component.literal("end"));
        var info = builder.build();
        builder.line(s -> fail("a built report cannot change"));
        assertEquals(List.of(), reads);
        var output = new ArrayList<String>();
        info.emit("", line -> output.add(line.getString()));
        assertEquals(List.of("", "end"), output);
        assertEquals(List.of(), reads);
        output.clear();
        info.emit("abc", line -> output.add(line.getString()));
        assertEquals(List.of("abc", "3", "end"), output);
        assertEquals(List.of(3), reads);
    }

    @Test
    void magnifierReadsCurrentSettingsAndOnlyConfiguredTransfersWithoutTouchingMachine() {
        var owner = mock(BasicMachineBlockEntity.class);
        var tools = new BasicMachineTools(owner);
        var messages = new ArrayList<Component>();
        tools.appendInspection(messages, FaceConfig.ALL_SIDES);
        assertEquals(List.of("message.gt6ce.machine.output_space", "message.gt6ce.machine.input_all"), keys(messages));

        var settings = new MachineToolSettings();
        settings.mode().cycle();
        settings.toggle(MachineToolSettings.Transfer.FLUID_OUTPUT);
        var saved = new CompoundTag();
        settings.save(saved);
        tools.load(saved);
        messages.clear();
        var faces = FaceConfig.builder()
                .itemAutoIn(FaceConfig.TOP)
                .fluidAutoOut(FaceConfig.BOTTOM)
                .build();
        tools.appendInspection(messages, faces);
        assertEquals(
                List.of(
                        "message.gt6ce.machine.output_empty",
                        "message.gt6ce.machine.input_all",
                        "message.gt6ce.machine.auto_item_input_enabled",
                        "message.gt6ce.machine.auto_fluid_output_disabled"),
                keys(messages));
        var after = new CompoundTag();
        tools.save(after);
        assertEquals(saved, after);
        verifyNoInteractions(owner);
    }

    @Test
    void emptyExchangerReportsBothTanksWithoutProbingOrDrainingFluid() {
        var hot = mock(FluidTankGT.class);
        var cold = mock(FluidTankGT.class);
        when(hot.isEmpty()).thenReturn(true);
        when(cold.isEmpty()).thenReturn(true);
        var lines = new ArrayList<Component>();
        TankInspection.append(hot, cold, lines::add);
        assertEquals(
                List.of("message.gt6ce.tank_inspection.input", "message.gt6ce.tank_inspection.output"), keys(lines));
        for (var line : lines) {
            var contents = (TranslatableContents) line.getContents();
            assertEquals(1, contents.getArgs().length);
            var arg = (Component) contents.getArgs()[0];
            assertEquals("message.gt6ce.tank_inspection.empty", ((TranslatableContents) arg.getContents()).getKey());
        }
        verify(hot).isEmpty();
        verify(cold).isEmpty();
        verifyNoMoreInteractions(hot, cold);
    }

    private static List<String> keys(List<Component> messages) {
        return messages.stream()
                .map(line -> ((TranslatableContents) line.getContents()).getKey())
                .toList();
    }
}
