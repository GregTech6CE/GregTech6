package gregtech.content.material.catalog;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
    private static final String INDEX = """
            {
              "version": 1,
              "materials": [
                "compounds/bark.json",
                "elements/carbon.json"
              ]
            }
            """;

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
                {"AnyCoal/Carbon":{"members":["Carbon"]},"AnyEmpty":[],"AnyFuel":["Bark","AnyCoal/Carbon"]}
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
        Files.writeString(bark, BARK.replace("400", "401"));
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
        Files.writeString(index, INDEX.replace("compounds/bark.json", "elements/carbon.json"));
        reject("index.json: materials[1]", "elements/carbon.json");
        Files.writeString(
                index,
                INDEX.replace("compounds/bark.json", "tmp")
                        .replace("elements/carbon.json", "compounds/bark.json")
                        .replace("tmp", "elements/carbon.json"));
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
        Files.createSymbolicLink(root.resolve("ores/link.json"), bark);
        reject("ores/link.json");
        Files.delete(root.resolve("ores/link.json"));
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

    @Test
    void spellingUsesTheKeysActuallyQueriedOnEachObject() throws IOException {
        var insertions = Map.ofEntries(
                Map.entry("id\":1", "alhpa"),
                Map.entry("name\":\"Example", "source.unknown"),
                Map.entry("meltingPointKelvin", "physical.meltingPiontKelvin"),
                Map.entry("protons", "physical.atomicProperties.proton"),
                Map.entry("durability", "tools.durablity"),
                Map.entry("parts", "composition.divder"),
                Map.entry("amount\":2", "composition.parts[1].amunt"),
                Map.entry("amount\":0", "processes.smelting.amunt"),
                Map.entry("burnTime", "processes.fuel.burnTme"),
                Map.entry("amount\":3", "processes.fuel.residue.amunt"),
                Map.entry("byproducts", "processes.oreProcessing.oreMultipler"));
        for (var entry : insertions.entrySet()) {
            String anchor = "\"" + entry.getKey();
            String path = entry.getValue();
            String typo = path.substring(path.lastIndexOf('.') + 1);
            Files.writeString(bark, BARK.replace(anchor, "\"" + typo + "\":0," + anchor));
            reject("compounds/bark.json (Bark): " + path + ": unknown field");
        }
        String typo = BARK.replace("smelting", "smelitng");
        Files.writeString(bark, typo);
        reject("processes.smelitng: unknown field; did you mean smelting?");
        assertEquals(typo, Files.readString(bark));
        Files.writeString(bark, typo.replace("density", "densit"));
        assertFalse(reject("physical.density", "missing").contains("unknown field"));
    }

    @Test
    void indexAndGroupObjectsAreAuditedToo() throws IOException {
        Files.writeString(index, INDEX.replace("\"version\"", "\"verison\":1,\"version\""));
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
    void checksAllIdentitiesAndCanonicalReferencesAfterCollection() throws IOException {
        Files.writeString(bark, BARK.replace("\"id\":1", "\"id\":2"));
        reject("elements/carbon.json (Carbon): id", "compounds/bark.json (Bark): id");
        Files.writeString(bark, BARK.replace("Bark", "Carbon"));
        reject("elements/carbon.json (Carbon): name", "compounds/bark.json (Carbon): name");
        Files.writeString(bark, BARK.replace("Bark", "C"));
        reject("elements/carbon.json (Carbon): aliases[0]", "compounds/bark.json (C): name");
        Files.writeString(bark, BARK.replace("\"id\":1", "\"aliases\":[\"C\"],\"id\":1"));
        reject("elements/carbon.json (Carbon): aliases[0]", "compounds/bark.json (Bark): aliases[0]");
        Files.writeString(bark, BARK.replace("Carbon", "C"));
        reject("composition.parts[0].material", "canonical");
        Files.writeString(bark, BARK.replace("Carbon", "Bark"));
        reject("composition.parts[0].material", "self-reference");
        Files.writeString(bark, BARK.replace("Carbon\",\"amount\":0", "AnyFuel\",\"amount\":0"));
        reject("processes.smelting.material", "AnyFuel");
        Files.writeString(
                bark, BARK.replace("smelting", "forging").replace("Carbon\",\"amount\":0", "Unknown\",\"amount\":0"));
        reject("processes.forging.material", "Unknown");
        Files.writeString(bark, BARK.replace("Carbon\",\"amount\":3", "Unknown\",\"amount\":3"));
        reject("processes.fuel.residue.material", "Unknown");
        Files.writeString(bark, BARK.replace("[\"Carbon\"]", "[\"Carbon\",\"C\"]"));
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

    private String reject(String... expected) {
        String message = assertThrows(IllegalArgumentException.class, () -> MaterialCatalogTool.verify(root))
                .getMessage();
        for (String part : expected) assertTrue(message.contains(part), () -> "Expected " + part + " in " + message);
        return message;
    }
}
