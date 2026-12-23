package gregtech.content.material.catalog;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.MaterialProperty;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.engine.material.MaterialDefinition;
import gregtech.engine.material.MaterialInfoDefinition;
import gregtech.engine.recipe.data.JsonMaps;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class BuiltinMaterialCatalogTest {
    private static final String INDEX = """
            {"version":1,"materials":["elements/sample.json"]}
            """;
    private static final String MATERIAL = """
            {"id":260,"name":"Iron","localName":"Fe","color":"#c8C8c8","texture":null,
             "physical":{"meltingPointKelvin":1811,"boilingPointKelvin":3134,"density":7.874},
             "properties":["METAL"],"forms":[]}
            """;

    private static List<MaterialDefinition.Declaration> load(String index, String material, String groups) {
        return BuiltinMaterialCatalog.load(path -> JsonMaps.object(
                switch (path) {
                    case "index.json" -> index;
                    case "elements/sample.json" -> material;
                    case "groups.json" -> groups;
                    default -> throw new AssertionError("unexpected resource access: " + path);
                }));
    }

    @Test
    void bundledDeclarationsPreserveExceptionalValuesAndDirectMemberOrder() {
        var entries = BuiltinMaterialCatalog.load().stream()
                .collect(Collectors.toMap(MaterialDefinition.Declaration::name, Function.identity()));
        var iron = entries.get("Iron");
        assertEquals(260, iron.id());
        assertEquals("Fe", iron.material().localName());
        assertEquals(
                3,
                iron.info()
                        .processes()
                        .findSingle(MaterialProcessKeys.ORE_PROCESSING)
                        .orElseThrow()
                        .value()
                        .oreMultiplier());
        assertEquals(-1, entries.get("Magic").material().atomicProperties().additionalMass());
        assertEquals(
                new MaterialInfoDefinition.Composition(
                        18,
                        List.of(
                                new MaterialInfoDefinition.Part("SodiumHydroxide", 648648000L),
                                new MaterialInfoDefinition.Part("Clay", 11675664000L))),
                entries.get("Bentonite").info().composition());
        assertEquals(
                0,
                entries.get("Almandine")
                        .info()
                        .processes()
                        .findSingle(MaterialProcessKeys.SMELTING)
                        .orElseThrow()
                        .value()
                        .amount());
        assertEquals(
                0,
                entries.get("Porcelain")
                        .info()
                        .processes()
                        .findSingle(MaterialProcessKeys.FORGING)
                        .orElseThrow()
                        .value()
                        .amount());
        var fuel = entries.get("Carbon")
                .info()
                .processes()
                .findSingle(MaterialProcessKeys.FUEL)
                .orElseThrow()
                .value();
        assertEquals(800, fuel.burnTime());
        assertTrue(fuel.residue().isEmpty());

        var wood = new ArrayList<>(
                entries.get("AnyUntreatedWood").info().relations().members());
        wood.addAll(entries.get("AnyTreatedWood").info().relations().members());
        assertEquals(wood, entries.get("AnyWood").info().relations().members());
        wood.addAll(entries.get("AnyPlastic").info().relations().members());
        wood.add("PetrifiedWood");
        assertEquals(wood, entries.get("AnyWoodOrPlastic").info().relations().members());
    }

    @Test
    void onlyTheDeclaredIdentityMattersAndMembersFromCopiesOneLevelInOrder() {
        var declarations = load(INDEX, MATERIAL, """
                {
                  "All": {"displayName":"All Metals","membersFrom":["B","A"],"members":["Last"]},
                  "B": ["AnyCoal/Carbon","Iron"], "A": ["Other"], "AnyCoal/Carbon": []
                }
                """);
        assertEquals(
                MaterialDefinition.builder(260, "Iron")
                        .localName("Fe")
                        .color(0xC8C8C8)
                        .texture(null)
                        .meltingPointKelvin(1811)
                        .boilingPointKelvin(3134)
                        .density(7.874F)
                        .properties(MaterialProperty.METAL)
                        .build(),
                declarations.get(0));
        assertEquals(
                MaterialDefinition.builder(-1, "All")
                        .group()
                        .localName("All Metals")
                        .displayName("All Metals")
                        .texture(null)
                        .properties(MaterialProperty.HIDDEN)
                        .members("AnyCoal/Carbon", "Iron", "Other", "Last")
                        .build(),
                declarations.get(1));
        assertEquals("AnyCoal/Carbon", declarations.get(4).material().localName());
        assertTrue(declarations.get(4).info().relations().members().isEmpty());
    }

    @Test
    void rejectsInvalidPathsAndVersionsBeforeLookingUpAnyMaterial() {
        var empty = assertThrows(
                IllegalArgumentException.class,
                () -> load(INDEX.replace("\"elements/sample.json\"", ""), MATERIAL, "{}"));
        assertTrue(empty.getMessage().contains("index.json: materials"), empty::getMessage);
        for (String path : List.of(
                "../index.json",
                "elements/../iron.json",
                "woods/a/b.json",
                "ores/A.json",
                "/elements/sample.json",
                "woods/1a.json",
                "groups.json",
                "compounds/x.json.bak",
                "stones/a.json\\n")) {
            var error = assertThrows(
                    IllegalArgumentException.class,
                    () -> load(INDEX.replace("elements/sample.json", path), MATERIAL, "{}"));
            assertTrue(error.getMessage().contains("index.json: materials[0]"), error::getMessage);
        }
        for (String version : List.of("1.0", "1e0", "2", "null", "\"1\"")) {
            var error = assertThrows(
                    IllegalArgumentException.class, () -> load(INDEX.replace("1", version), MATERIAL, "{}"));
            assertTrue(error.getMessage().contains("index.json: version"), error::getMessage);
        }
    }

    @Test
    void reportsFileNameMaterialAndOriginalFieldError() {
        var error =
                assertThrows(IllegalArgumentException.class, () -> load(INDEX, MATERIAL.replace("1811", "null"), "{}"));
        assertTrue(
                error.getMessage().contains("elements/sample.json (Iron): physical.meltingPointKelvin"),
                error::getMessage);
        assertInstanceOf(IllegalArgumentException.class, error.getCause());
    }

    @Test
    void rejectsInvalidGroupStructureAndAmbiguousExpansion() {
        badGroup("{\"Bad Name\":[]}", "Bad Name");
        badGroup("{\"A\":null}", "A");
        badGroup("{\"A\":{}}", "A.members");
        badGroup("{\"A\":{\"members\":[],\"displayName\":\" \"}}", "A.displayName");
        badGroup("{\"A\":{\"members\":[null]}}", "A.members[0]");
        badGroup("{\"A\":[\"X\",\"X\"]}", "A[1]");
        badGroup("{\"A\":{\"membersFrom\":[\"B\"],\"members\":[]}}", "A.membersFrom[0]");
        badGroup("{\"A\":{\"membersFrom\":[\"A\"],\"members\":[]}}", "A.membersFrom[0]");
        badGroup("{\"A\":{\"membersFrom\":[\"B\",\"B\"],\"members\":[]},\"B\":[]}", "A.membersFrom[1]");
        badGroup("""
                {"A":{"membersFrom":["B"],"members":[]},"B":{"membersFrom":["C"],"members":[]},"C":[]}
                """, "A.membersFrom[0]");
        badGroup("""
                {"A":{"membersFrom":["B","C"],"members":[]},"B":["X"],"C":["X"]}
                """, "A.membersFrom[1]");
        badGroup("""
                {"A":{"membersFrom":["B"],"members":["X"]},"B":["X"]}
                """, "A.members[0]");
    }

    private static void badGroup(String input, String field) {
        var error = assertThrows(IllegalArgumentException.class, () -> load(INDEX, MATERIAL, input));
        assertTrue(
                error.getMessage().contains("groups.json") && error.getMessage().contains(field), error::getMessage);
    }

    @Test
    void stricterTokensAreOptInAndDoNotChangeExistingRecipeParsing() {
        for (String token : List.of("01", "-00.1", "\"\\u+001\"", "\"\\u１２３４\"")) {
            String json = "{\"key\":" + token + "}";
            assertDoesNotThrow(() -> JsonMaps.object(json));
            assertThrows(IllegalArgumentException.class, () -> JsonMaps.strictObject(json));
        }
        String json = "{\"key\":[-0,0.01,1e01,\"\\u00fF\"]}";
        assertEquals(JsonMaps.object(json), JsonMaps.strictObject(json));
    }
}
