package gregtech.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.FusionReactorControllerBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.MachineInspection;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IWailaCommonRegistration;

class BasicMachineJadeProviderTest {
    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void serverRegistrationCoversRecipeHostsAndPortsButNotUnrelatedEntities() {
        var registration = mock(IWailaCommonRegistration.class);
        new GTJadePlugin().register(registration);
        ArgumentCaptor<Class<? extends BlockEntity>> target = ArgumentCaptor.captor();
        verify(registration).registerBlockDataProvider(same(BasicMachineJadeProvider.INSTANCE), target.capture());
        var base = target.getValue();
        assertEquals(MachineBlockEntity.class, base);
        assertTrue(base.isAssignableFrom(BasicMachineBlockEntity.class));
        assertTrue(base.isAssignableFrom(FusionReactorControllerBlockEntity.class));
        assertTrue(base.isAssignableFrom(MultiblockPortBlockEntity.class));
        assertFalse(base.isAssignableFrom(ChestBlockEntity.class));
        assertFalse(base.isAssignableFrom(FurnaceBlockEntity.class));
        var foreign = mock(BlockEntity.class, withSettings().extraInterfaces(MachineInspection.class));
        assertFalse(base.isInstance(foreign));
    }

    @Test
    void inspectionIsOptInAndADirectProviderNeedsNeitherMenuNorControls() {
        var accessor = mock(BlockAccessor.class);
        var ordinary = mock(BlockEntity.class);
        when(accessor.getBlockEntity()).thenReturn(ordinary);
        var tag = new CompoundTag();
        BasicMachineJadeProvider.INSTANCE.appendServerData(tag, accessor);
        assertTrue(tag.isEmpty());
        verifyNoInteractions(ordinary);

        var entity = mock(MachineBlockEntity.class, withSettings().extraInterfaces(MachineInspection.class));
        var host = (MachineInspection) entity;
        var spec = mock(BasicMachineSpec.class);
        var map = mock(RecipeMap.class);
        when(host.spec()).thenReturn(spec);
        when(spec.recipeMap()).thenReturn(map);
        when(spec.energyType()).thenReturn("EU");
        when(host.inspectionStatus()).thenReturn(new MachineInspection.Status(true, false, 21, 98));
        when(host.inspectionItems()).thenReturn(new MachineInspection.Items(2, List.of(), List.of(), List.of()));
        when(accessor.getBlockEntity()).thenReturn(entity);
        BasicMachineJadeProvider.INSTANCE.appendServerData(tag, accessor);
        var data = tag.getCompound(BasicMachineJadeProvider.DATA_KEY);
        assertEquals("EU", data.getString("unit"));
        assertEquals(21, data.getLong("progress"));
        assertEquals(98, data.getLong("work"));
        assertEquals(2, data.getInt("slots"));
        assertEquals(0, data.getInt("occupied"));
        verifyNoInteractions(map);
    }

    @Test
    void fusionAndItsBoundPartPublishTheSameSnapshotThroughTheInspectionSlot() {
        var type = mock(BlockEntityType.class);
        var state = mock(BlockState.class);
        when(type.isValid(state)).thenReturn(true);
        var spec = mock(BasicMachineSpec.class);
        when(spec.recipeMap()).thenReturn(mock(RecipeMap.class));
        when(spec.faceConfig()).thenReturn(FaceConfig.NO_ENERGY);
        when(spec.energyType()).thenReturn("EU");
        var controller =
                MachineDefinition.finish(new FusionReactorControllerBlockEntity(type, BlockPos.ZERO, state, spec));
        assertFalse(MachineInspection.class.isInstance(controller));

        var level = mock(ServerLevel.class);
        var server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server);
        when(server.isSameThread()).thenReturn(true);
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(controller);
        controller.setLevel(level);

        var accessor = mock(BlockAccessor.class);
        when(accessor.getBlockEntity()).thenReturn(controller);
        var tag = new CompoundTag();
        BasicMachineJadeProvider.INSTANCE.appendServerData(tag, accessor);
        var data = tag.getCompound(BasicMachineJadeProvider.DATA_KEY);
        assertEquals("EU", data.getString("unit"));
        assertTrue(data.getBoolean("timed"));
        assertTrue(data.getBoolean("enabled"));

        var part = mock(MultiblockPortBlockEntity.class);
        when(part.sensorTarget()).thenReturn(controller);
        when(accessor.getBlockEntity()).thenReturn(part);
        var viaPart = new CompoundTag();
        BasicMachineJadeProvider.INSTANCE.appendServerData(viaPart, accessor);
        assertEquals(tag, viaPart);
        verify(part).sensorTarget();
        verifyNoMoreInteractions(part);
    }
}
