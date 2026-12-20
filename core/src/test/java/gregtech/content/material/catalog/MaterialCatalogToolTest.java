package gregtech.content.material.catalog;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.abort;

import gregtech.engine.recipe.data.JsonMaps;
import gregtech.engine.resource.JsonEscaper;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MaterialCatalogToolTest {
    private static final String BARK = """
            {
              "id":1, "name":"Bark", "localName":"Bark", "color":"#502800", "texture":null,
              "source":{"id":"example","name":"Example"},
              "physical":{"meltingPointKelvin":400,"boilingPointKelvin":500,"density":1.362,
                          "atomicProperties":{"protons":0,"electrons":0,"neutrons":0,"additionalMass":0}},
              "properties":[], "forms":[], "tools":{"types":0,"speed":1,"durability":0,"quality":0},
              "composition":{"divider":2,"parts":[
                {"material":"Carbon","amount":1},{"material":"Carbon","amount":2}]},
              "processes":{
                "smelting":{"material":"Carbon","amount":0},
                "fuel":{"burnTime":100,"residue":{"material":"Carbon","amount":3}},
                "oreProcessing":{"byproducts":["Carbon"]}
              }
            }
            """;
    private static final String CARBON = """
            {
              "id":2, "name":"Carbon", "localName":"C", "aliases":["C"], "color":"#000000", "texture":null,
              "physical":{"meltingPointKelvin":0,"boilingPointKelvin":0,"density":0},
              "properties":[], "forms":[]
            }
            """;
    private static final String INDEX_TEMPLATE = """
            {
              "version": 1,
              "materials": [
                "%s",
                "%s"
              ]
            }
            """;
    private static final String INDEX = INDEX_TEMPLATE.formatted("compounds/bark.json", "elements/carbon.json");

    @TempDir
    Path root;

    private Path bark;
    private Path index;
    private Path groups;

    @BeforeEach
    void setup() throws IOException {
        for (String directory : List.of("elements", "compounds", "ores", "stones", "woods", "special"))
            Files.createDirectory(root.resolve(directory));
        Files.writeString(root.resolve("elements/carbon.json"), CARBON);
        bark = Files.writeString(root.resolve("compounds/bark.json"), BARK);
        groups = Files.writeString(root.resolve("groups.json"), """
                {"AnyCoal/Carbon":{"members":["Carbon"]},"AnyEmpty":[],"AnyFuel":["AnyCoal/Carbon"]}
                """);
        index = root.resolve("index.json");
        MaterialCatalogTool.update(root);
    }

    @Test
    void indexIsCanonicalAndIndependentOfMaterialContents() throws IOException {
        assertEquals(INDEX, Files.readString(index));
        var declarations = MaterialCatalogTool.verify(root);
        assertEquals(
                "Carbon",
                declarations.get(0).info().composition().parts().get(0).material());
        writeBark("physical.meltingPointKelvin", 401);
        MaterialCatalogTool.update(root);
        assertEquals(INDEX, Files.readString(index));
        assertEquals(401, MaterialCatalogTool.verify(root).get(0).material().meltingPointKelvin());
        Files.writeString(index, "broken");
        Files.writeString(bark, "also broken");
        MaterialCatalogTool.update(root);
        assertEquals(INDEX, Files.readString(index));
        assertEquals("also broken", Files.readString(bark));
    }

    @Test
    void checksAreReadOnlyAndIdentifyIndexDifferences() throws IOException {
        Files.writeString(root.resolve("ores/new.json"), "{}");
        reject("index.json: missing [ores/new.json]");
        assertEquals(INDEX, Files.readString(index));
        MaterialCatalogTool.update(root);
        byte[] updated = Files.readAllBytes(index);
        Files.delete(root.resolve("ores/new.json"));
        reject("extra [ores/new.json]");
        assertArrayEquals(updated, Files.readAllBytes(index));
        Files.writeString(index, INDEX.replace("\n", "\r\n"));
        reject("index.json: non-canonical");
        Files.writeString(index, INDEX_TEMPLATE.formatted("elements/carbon.json", "elements/carbon.json"));
        reject("index.json: materials[1]", "elements/carbon.json");
        Files.writeString(index, INDEX_TEMPLATE.formatted("elements/carbon.json", "compounds/bark.json"));
        reject("index.json: materials[0]", "compounds/bark.json", "elements/carbon.json");
    }

    @Test
    void rejectsUnexpectedEntriesAndNestedDirectories() throws IOException {
        for (String path : List.of("readme.txt", "ores/Iron.json", "woods/oak.txt", "special/1.json")) {
            Path file = Files.createFile(root.resolve(path));
            reject(path);
            Files.delete(file);
        }
        Files.createDirectory(root.resolve("special/nested.json"));
        reject("special/nested.json");
        assertThrows(IllegalArgumentException.class, () -> MaterialCatalogTool.update(root));
        assertEquals(INDEX, Files.readString(index));
    }

    @Test
    void rejectsSymlinksEvenForTheOutputFile() throws IOException {
        Path link = root.resolve("ores/link.json");
        try {
            Files.createSymbolicLink(link, bark);
        } catch (UnsupportedOperationException | SecurityException | AccessDeniedException e) {
            abort("Cannot create symbolic links: " + e);
        } catch (FileSystemException e) {
            // Windows reports ERROR_PRIVILEGE_NOT_HELD as a localized reason, not AccessDeniedException.
            String reason = e.getReason();
            if (reason != null
                    && (reason.startsWith("A required privilege is not held by the client")
                            || reason.startsWith("客户端没有所需的特权")
                            || reason.startsWith("The request is not supported")
                            || reason.startsWith("不支持该请求")
                            || reason.equals("Operation not permitted")
                            || reason.equals("Operation not supported"))) {
                abort("Cannot create symbolic links: " + e);
            }
            throw e;
        }
        reject("ores/link.json");
        Files.delete(link);
        Files.delete(index);
        Files.createSymbolicLink(index, bark);
        reject("index.json");
        assertThrows(IllegalArgumentException.class, () -> MaterialCatalogTool.update(root));
        assertEquals(BARK, Files.readString(bark));
    }

    @Test
    void checksOriginalBytesBeforeAnyNormalization() throws IOException {
        Files.write(bark, new byte[] {(byte) 0xFF});
        reject("compounds/bark.json", "UTF-8");
        Files.writeString(bark, BARK.replace("\"id\":1", "\"id\":01"));
        reject("compounds/bark.json", "Leading zero");
        Files.writeString(bark, BARK.replace("Example", "\\u+001"));
        reject("compounds/bark.json", "unicode");
        Files.writeString(bark, BARK.replace("\"texture\":null", "\"texture\":null,\"texture\":null"));
        reject("compounds/bark.json", "Duplicate key texture");
        Files.writeString(bark, BARK.replace("\"amount\":2", "\"amount\":9223372036854775808"));
        reject("compounds/bark.json", "composition.parts[1].amount", "9223372036854775808");
        Files.writeString(bark, BARK + "{}");
        reject("compounds/bark.json", "Trailing JSON");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "alhpa",
                "source.unknown",
                "physical.meltingPiontKelvin",
                "physical.atomicProperties.proton",
                "tools.durablity",
                "composition.divder",
                "composition.parts[1].amunt",
                "processes.smelting.amunt",
                "processes.fuel.burnTme",
                "processes.fuel.residue.amunt",
                "processes.oreProcessing.oreMultipler"
            })
    void spellingUsesTheKeysActuallyQueriedOnEachObject(String path) throws IOException {
        writeBark(path, 0);
        reject("compounds/bark.json (Bark): " + path + ": unknown field");
    }

    @Test
    void suggestsCorrectionsOnlyAfterSuccessfulDecoding() throws IOException {
        String typo = misspell("processes", "smelting", "smelitng");
        Files.writeString(bark, typo);
        reject("processes.smelitng: unknown field; did you mean smelting?");
        assertEquals(typo, Files.readString(bark));
        Files.writeString(bark, misspell("physical", "density", "densit"));
        assertFalse(reject("physical.density", "missing").contains("unknown field"));
    }

    @Test
    void indexAndGroupObjectsAreAuditedToo() throws IOException {
        var document = JsonMaps.object(INDEX);
        document.put("verison", 1);
        Files.writeString(index, json(document));
        reject("index.json: verison: unknown field", "did you mean version?");
        Files.writeString(index, INDEX);
        Files.writeString(groups, """
                {"AnyCoal/Carbon":{"members":[],"membersForm":[]},"AnyEmpty":[]}
                """);
        reject("groups.json: AnyCoal/Carbon.membersForm: unknown field", "did you mean membersFrom?");
        Files.writeString(groups, """
                {"AnyCoal/Carbon":{"members":[],"id":-1}}
                """);
        assertFalse(reject("AnyCoal/Carbon.id: unknown field").contains("did you mean"));
    }

    @Test
    void checksAllIdentitiesAfterCollection() throws IOException {
        writeBark("id", 2);
        reject("elements/carbon.json (Carbon): id", "compounds/bark.json (Bark): id");
        writeBark("name", "Carbon");
        reject("elements/carbon.json (Carbon): name", "compounds/bark.json (Carbon): name");
        writeBark("name", "C");
        reject("elements/carbon.json (Carbon): aliases[0]", "compounds/bark.json (C): name");
        writeBark("aliases", List.of("C"));
        reject("elements/carbon.json (Carbon): aliases[0]", "compounds/bark.json (Bark): aliases[0]");
    }

    @Test
    void checksCanonicalReferencesAfterCollection() throws IOException {
        writeBark("composition.parts[0].material", "C");
        reject("composition.parts[0].material", "canonical");
        writeBark("composition.parts[0].material", "Bark");
        reject("composition.parts[0].material", "self-reference");
        writeBark("processes.smelting.material", "AnyFuel");
        reject("processes.smelting.material", "AnyFuel");
        writeBark("processes.forging", Map.of("material", "Unknown", "amount", 0));
        reject("processes.forging.material", "Unknown");
        writeBark("processes.fuel.residue.material", "Unknown");
        reject("processes.fuel.residue.material", "Unknown");
        writeBark("processes.oreProcessing.byproducts", List.of("Carbon", "C"));
        reject("processes.oreProcessing.byproducts[1]", "canonical");
    }

    @Test
    void groupMembersCanReferenceGroupsButNotAliasesOrCycles() throws IOException {
        Files.writeString(groups, """
                {"AnyOne":{"membersFrom":["AnyTwo"],"members":["C"]},"AnyTwo":["Carbon"]}
                """);
        reject("groups.json: AnyOne.members[0]", "unknown group member C");
        Files.writeString(groups, """
                {"AnyOne":["AnyTwo"],"AnyTwo":["AnyOne"]}
                """);
        reject("groups.json: AnyTwo[0]", "group cycle");
        Files.writeString(groups, """
                {"AnyOne":{"membersFrom":["AnyTwo"],"members":[]},"AnyTwo":["AnyOne"]}
                """);
        reject("groups.json: AnyOne.membersFrom[0]", "group cycle");
    }

    private void writeBark(String path, Object value) throws IOException {
        var input = JsonMaps.object(BARK);
        Object owner = input;
        String[] keys = path.replace("[", ".").replace("]", "").split("\\.");
        for (int i = 0; i < keys.length - 1; i++) {
            owner = owner instanceof List<?> list
                    ? list.get(Integer.parseInt(keys[i]))
                    : ((Map<?, ?>) owner).get(keys[i]);
        }
        CatalogFields.object(owner, path).values().put(keys[keys.length - 1], value);
        Files.writeString(bark, json(input));
    }

    private static String misspell(String object, String key, String typo) {
        var input = new CatalogFields(JsonMaps.object(BARK), "");
        var fields = input.object(object).values();
        fields.put(typo, fields.remove(key));
        return json(input.values());
    }

    private static String json(Object value) {
        if (value instanceof Map<?, ?> map)
            return map.entrySet().stream()
                    .map(e -> JsonEscaper.quote((String) e.getKey()) + ":" + json(e.getValue()))
                    .collect(Collectors.joining(",", "{", "}"));
        if (value instanceof List<?> list)
            return list.stream().map(MaterialCatalogToolTest::json).collect(Collectors.joining(",", "[", "]"));
        return value instanceof String text ? JsonEscaper.quote(text) : String.valueOf(value);
    }

    private String reject(String... expected) {
        String message = assertThrows(IllegalArgumentException.class, () -> MaterialCatalogTool.verify(root))
                .getMessage();
        for (String part : expected) assertTrue(message.contains(part), () -> "Expected " + part + " in " + message);
        return message;
    }
}
