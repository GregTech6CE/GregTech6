package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.MaterialForm;
import gregtech.api.mod.ModData;
import gregtech.content.data.MaterialPrefixes;
import gregtech.testjunit.VanillaTestBootstrap;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PackFormOverridesTest {
    private static final String STONE = """
        {"bind":{"form":"ore","primary":"Iron","roles":{"gt6ce:host":{"id":"gt6ce:stone"}}}}
        """;
    private static final String DENSE = """
        {"bind":{"form":"oreDense","primary":"Iron"}}
        """;
    private static final String EXCLUDED = """
        {"exclude":true}
        """;

    @BeforeAll
    static void setup() {
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another test may have initialized the catalog in this worker.
        }
        MaterialPrefixes.bootstrap();
        GTMaterialRegistry.init();
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void parsesPathAndResolvesTypedRolesWithoutInferringWeights() throws IOException {
        assertEquals(
                ResourceLocation.parse("sample:ore/iron"),
                PackFormOverrides.target(ResourceLocation.parse("pack:gt6ce_forms/sample/ore/iron.json")));
        assertNull(PackFormOverrides.target(ResourceLocation.parse("pack:gt6ce_forms/item.json")));
        assertEquals("oreDense", parse(DENSE).orElseThrow().name());
        assertTrue(parse(EXCLUDED).isEmpty());
        var small = parse(STONE.replace("ore", "oreSmall").replace("stone", "gravel"))
                .orElseThrow();
        assertEquals("oreSmall", small.name());
        assertEquals("gravel", small.hostId());
        var composite = parse("""
            {"bind":{"form":"toolHeadPickaxeGem","primary":"Jade","roles":{"gt6ce:base":{"material":"Iron"}}}}
            """).orElseThrow();
        assertEquals(
                new MaterialForm.MaterialRef(new MaterialKey("Iron")),
                composite.roles().get(new DataKey("gt6ce", "base")));
    }

    @Test
    void rejectsUnknownHostsInvalidRolesAmbiguousAndOversizedFields() {
        for (var json : List.of(
                STONE.replace("gt6ce:stone", "gt6ce:unknown"),
                STONE.replace("gt6ce:stone", "foreign:stone"),
                STONE.replace("gt6ce:stone", "stone"),
                STONE.replace("gt6ce:stone", "gt6ce:stone_chalk"),
                STONE.replace("ore", "dust"),
                STONE.replace("Iron", "NoSuchMaterial"),
                STONE.replace("Iron", "x".repeat(257)),
                DENSE.replace("oreDense", "oreSmall"),
                DENSE.replace("oreDense", "oreVanillastone"),
                DENSE.replace("oreDense", "noSuchForm"),
                EXCLUDED.replace("true", "false"),
                EXCLUDED.replace("true", "true,\"exclude\":true"),
                """
                {"bind":{"form":"ore","primary":"Iron","roles":{"gt6ce:host":{"material":"Iron"}}}}
                """,
                """
                {"bind":{"form":"ore","primary":"Iron","roles":{
                    "gt6ce:host":{"id":"gt6ce:stone"},"gt6ce:host":{"id":"gt6ce:gravel"}}}}
                """)) {
            assertThrows(RuntimeException.class, () -> parse(json), json);
        }
    }

    @Test
    void malformedTargetAndSameLevelConflictBlockFallbackButCannotReplaceExplicitBindings() throws IOException {
        var resources = mock(ResourceManager.class);
        var files = Map.of(
                path("alpha", "iron_ingot"), file(STONE),
                path("alpha", "flint"), file(DENSE),
                path("beta", "flint"), file(STONE),
                path("alpha", "stick"), file("{"),
                path("alpha", "paper"), file(EXCLUDED),
                path("alpha", "bone"), file(DENSE),
                path("beta", "bone"), file(DENSE));
        when(resources.listResources(eq("gt6ce_forms"), any())).thenReturn(files);
        var before = MaterialGeneration.publishedOverrides();
        try (var forms = mockStatic(ItemMaterialForms.class)) {
            forms.when(() -> ItemMaterialForms.registeredOrigin(Items.IRON_INGOT))
                    .thenReturn(ItemMaterialForms.Origin.UNIFICATION);
            forms.when(() -> ItemMaterialForms.registeredOrigin(Items.PAPER))
                    .thenReturn(ItemMaterialForms.Origin.ADDON);
            var decisions = PackFormOverrides.load(resources).decisions();
            assertEquals(4, decisions.size());
            assertEquals(parse(STONE), decisions.get(Items.IRON_INGOT));
            assertEquals(parse(DENSE), decisions.get(Items.BONE));
            assertEquals(Optional.empty(), decisions.get(Items.FLINT));
            assertEquals(Optional.empty(), decisions.get(Items.STICK));
            assertFalse(decisions.containsKey(Items.PAPER));
            assertTrue(PackFormOverrides.load(ResourceManager.Empty.INSTANCE)
                    .decisions()
                    .isEmpty());
            assertSame(before, MaterialGeneration.publishedOverrides(), "loading inputs must not publish them");
        }
    }

    private static Optional<FormIdentity> parse(String text) throws IOException {
        return PackFormOverrides.parse(new StringReader(text));
    }

    private static ResourceLocation path(String pack, String item) {
        return ResourceLocation.parse(pack + ":gt6ce_forms/minecraft/" + item + ".json");
    }

    private static Resource file(String text) throws IOException {
        var resource = mock(Resource.class);
        when(resource.sourcePackId()).thenReturn("test");
        when(resource.openAsReader()).thenReturn(new BufferedReader(new StringReader(text)));
        return resource;
    }
}
