package gregtech.content.block;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import gregtech.api.material.MaterialSentinels;
import gregtech.api.mod.ModData;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link TwigMaterials} without initializing Minecraft {@code Block} or {@code Bootstrap}. */
class TwigMaterialsTest {
    private static final ResourceLocation OVERWORLD = ResourceLocation.parse("minecraft:overworld");
    private static final ResourceLocation ALFHEIM = ResourceLocation.parse("alfheim:alfheim");

    @BeforeAll
    static void initMaterials() {
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another test class in this JVM already bound loader presence.
        }
        gregtech.engine.prefix.PrefixRegistry.initialize();
        gregtech.engine.prefix.BlockPrefixRegistry.initialize();
        GTMaterialRegistry.init();
    }

    @Test
    void materialNameIsDeterministicAndFollowsBiomeAndDimensionRules() {
        BlockPos pos = new BlockPos(12, 64, -34);

        Holder<Biome> desert = mockBiome("minecraft:desert");
        assertEquals("WoodDead", TwigMaterials.materialName(OVERWORLD, desert, pos));
        assertEquals("WoodDead", TwigMaterials.materialName(OVERWORLD, desert, pos));

        assertEquals("WoodMossy", TwigMaterials.materialName(OVERWORLD, mockBiome("minecraft:swamp"), pos));

        Holder<Biome> snowyTaiga = mockBiome("minecraft:snowy_taiga");
        String taigaFirst = TwigMaterials.materialName(OVERWORLD, snowyTaiga, pos);
        assertEquals(taigaFirst, TwigMaterials.materialName(OVERWORLD, snowyTaiga, pos));
        assertTrue(Set.of("WoodSpruce", "WoodDead", "WoodMossy", "WoodRotten").contains(taigaFirst), taigaFirst);

        String alfheimWood = TwigMaterials.materialName(ALFHEIM, mockBiome("minecraft:plains"), pos);
        assertTrue(Set.of("Livingwood", "Dreamwood").contains(alfheimWood), alfheimWood);
    }

    @Test
    void tryMaterialNameGuardsNullUnloadedChunkAndConcurrentFailure() {
        BlockPos pos = new BlockPos(48, 70, -16);
        assertNull(TwigMaterials.tryMaterialName(null, () -> OVERWORLD, pos));

        LevelReader unloaded = mockLevelReader("minecraft:desert", false);
        assertNull(TwigMaterials.tryMaterialName(unloaded, () -> OVERWORLD, pos));
        verify(unloaded, never()).getBiome(any());

        LevelReader tearingDown = mock(LevelReader.class);
        when(tearingDown.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)).thenReturn(true);
        when(tearingDown.getBiome(pos)).thenThrow(new IllegalStateException("ClientLevel unloading"));
        assertNull(TwigMaterials.tryMaterialName(tearingDown, () -> OVERWORLD, pos));

        LevelReader loaded = mockLevelReader("minecraft:desert", true);
        assertEquals("WoodDead", TwigMaterials.tryMaterialName(loaded, () -> OVERWORLD, pos));
    }

    @Test
    void resolveMaterialHandlesDirectLegacyWoodPrefixAndInvalidNames() {
        assertSame(MaterialSentinels.INVALID, TwigMaterials.resolveMaterial(null));
        assertSame(MaterialSentinels.INVALID, TwigMaterials.resolveMaterial("WoodNonexistentSpecies"));

        assertTrue(TwigMaterials.resolveMaterial("PetrifiedWood").isValid());
        assertTrue(TwigMaterials.resolveMaterial("Livingwood").isValid());
        assertTrue(TwigMaterials.resolveMaterial("Dreamwood").isValid());

        // Legacy GT6 Wood* names resolve either directly or by stripping the Wood prefix.
        for (String legacy : Set.of(
                "WoodOak",
                "WoodSpruce",
                "WoodBirch",
                "WoodJungle",
                "WoodAcacia",
                "WoodDarkOak",
                "WoodDead",
                "WoodRotten",
                "WoodMossy",
                "WoodFrozen",
                "WoodMaple",
                "WoodCoconut")) {
            assertTrue(TwigMaterials.resolveMaterial(legacy).isValid(), legacy);
        }
    }

    private static LevelReader mockLevelReader(String biomeId, boolean chunkLoaded) {
        LevelReader level = mock(LevelReader.class);
        Holder<Biome> holder = mockBiome(biomeId);
        lenient().when(level.hasChunk(anyInt(), anyInt())).thenReturn(chunkLoaded);
        lenient().when(level.getBiome(any())).thenReturn(holder);
        return level;
    }

    @SuppressWarnings("unchecked")
    private static Holder<Biome> mockBiome(String biomeId) {
        Holder<Biome> holder = mock(Holder.class);
        ResourceKey<Biome> biomeKey = mock(ResourceKey.class);
        lenient().when(biomeKey.location()).thenReturn(ResourceLocation.parse(biomeId));
        lenient().when(holder.unwrapKey()).thenReturn(Optional.of(biomeKey));
        return holder;
    }
}
