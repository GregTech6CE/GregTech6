package gregtech.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.RecipeInspection;
import gregtech.engine.recipe.RecipeMap;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.junit.jupiter.api.Test;
import snownee.jade.api.BlockAccessor;

class BasicMachineJadeProviderTest {
    @Test
    void inspectionIsOptInAndAComponentOnlyHostNeedsNeitherMenuNorControls() {
        var accessor = mock(BlockAccessor.class);
        var ordinary = mock(BlockEntity.class);
        when(accessor.getBlockEntity()).thenReturn(ordinary);
        var tag = new CompoundTag();
        BasicMachineJadeProvider.INSTANCE.appendServerData(tag, accessor);
        assertTrue(tag.isEmpty());
        verifyNoInteractions(ordinary);

        var entity = mock(BlockEntity.class, withSettings().extraInterfaces(RecipeInspection.class));
        var host = (RecipeInspection) entity;
        var spec = mock(BasicMachineSpec.class);
        var map = mock(RecipeMap.class);
        when(host.spec()).thenReturn(spec);
        when(spec.recipeMap()).thenReturn(map);
        when(spec.energyType()).thenReturn("EU");
        when(host.inspectionStatus()).thenReturn(new RecipeInspection.Status(true, false, 21, 98));
        when(host.inspectionItems()).thenReturn(new RecipeInspection.Items(2, List.of(), List.of(), List.of()));
        when(accessor.getBlockEntity()).thenReturn(entity);
        BasicMachineJadeProvider.INSTANCE.appendServerData(tag, accessor);
        var data = tag.getCompound(BasicMachineJadeProvider.DATA_KEY);
        assertEquals("EU", data.getString("unit"));
        assertEquals(21, data.getLong("progress"));
        assertEquals(98, data.getLong("work"));
        assertEquals(2, data.getInt("slots"));
        assertEquals(0, data.getInt("occupied"));

        var part = mock(MultiblockPortBlockEntity.class);
        when(part.sensorTarget()).thenReturn(entity);
        when(accessor.getBlockEntity()).thenReturn(part);
        var viaPart = new CompoundTag();
        BasicMachineJadeProvider.INSTANCE.appendServerData(viaPart, accessor);
        assertEquals(tag, viaPart);
        verify(part).sensorTarget();
        verifyNoMoreInteractions(part);
        verifyNoInteractions(map);
    }
}
