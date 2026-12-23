package gregtech.content.material.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.MaterialProperty;
import gregtech.api.material.MaterialTextureSet;
import gregtech.engine.material.MaterialDefinition;
import gregtech.engine.material.MaterialInfoDefinition;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.recipe.data.JsonMaps;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MaterialDeclarationDecoderTest {
    private static Map<String, Object> sample() {
        return JsonMaps.object("""
                {
                  "id": 1, "name": "Example", "localName": "Ex", "color": "#01ffA5", "texture": null,
                  "physical": {"meltingPointKelvin": 0, "boilingPointKelvin": 0, "density": 0},
                  "properties": [], "forms": []
                }
                """);
    }

    private static MaterialDefinition.Builder expected() {
        return MaterialDefinition.builder(1, "Example")
                .localName("Ex")
                .color(0x01FFA5)
                .texture(null)
                .meltingPointKelvin(0)
                .boilingPointKelvin(0)
                .density(0);
    }

    @Test
    void missingOptionalFieldsKeepBuilderDefaultsIncludingSelfTargets() {
        assertEquals(expected().build(), MaterialDeclarationDecoder.material(sample()));
        for (var field : sample().keySet()) {
            var input = sample();
            input.remove(field);
            invalid(input, field);
        }
    }

    @Test
    void barkPreservesUnicodeLongAmountsAndResidue() {
        var input = JsonMaps.object("""
                {
                  "id": 8275, "name": "Bark", "localName": "Bark", "color": "#502800", "texture": "ROUGH",
                  "chemicalFormula": "C₆(H₂O)₅", "source": {"id": "BinnieCore", "name": "Binnie's Mods"},
                  "physical": {"meltingPointKelvin": 400, "boilingPointKelvin": 500, "density": 1.362},
                  "properties": ["FLAMMABLE", "MELTING", "UUM"],
                  "processingFlags": ["DATA_PRIORITY_DUST", "MORTAR"], "forms": ["DUSTS", "PLANTS"],
                  "composition": {"divider": 21, "parts": [
                    {"material": "Carbon", "amount": 3891888000}, {"material": "Water", "amount": 9729720000}
                  ]},
                  "processes": {
                    "fuel": {"burnTime": 100, "residue": {"material": "Ashes", "amount": 72072000}},
                    "smelting": {"material": "Ashes", "amount": 162162000}
                  }
                }
                """);
        var bark = MaterialDefinition.builder(8275, "Bark")
                .localName("Bark")
                .color(0x502800)
                .texture(MaterialTextureSet.ROUGH)
                .meltingPointKelvin(400)
                .boilingPointKelvin(500)
                .density(1.362F)
                .chemicalFormula("C₆(H₂O)₅")
                .properties(MaterialProperty.FLAMMABLE, MaterialProperty.MELTING, MaterialProperty.UUM)
                .source("BinnieCore", "Binnie's Mods")
                .fuel(100L, "Ashes", 72072000L)
                .smelting("Ashes", 162162000L)
                .composition(
                        21L,
                        new MaterialInfoDefinition.Part("Carbon", 3891888000L),
                        new MaterialInfoDefinition.Part("Water", 9729720000L))
                .forms("DUSTS", "PLANTS")
                .processingFlags(MaterialProcessingFlag.MORTAR, MaterialProcessingFlag.DATA_PRIORITY_DUST)
                .build();
        assertEquals(bark, MaterialDeclarationDecoder.material(input));
    }

    @Test
    void appliesAllExplicitFieldsWithoutReorderingListsOrInferringForms() {
        var input = JsonMaps.object("""
                {
                  "id": 1, "name": "Example", "localName": "Ex", "displayName": "An example",
                  "aliases": ["Zed", "Ex"], "source": {"id": "BuildCraft|Core", "name": "BuildCraft"},
                  "color": "#01ffA5", "texture": null, "alpha": 0,
                  "physical": {
                    "meltingPointKelvin": 0, "boilingPointKelvin": 0, "density": 0,
                    "atomicProperties": {"protons": 0, "electrons": 0, "neutrons": 0, "additionalMass": -1}
                  },
                  "properties": ["GAS"], "forms": ["lens", "LENSES"], "classifications": ["wood_family"],
                  "tools": {"types": 3, "speed": 4.25, "durability": 4000000000, "quality": 2},
                  "composition": {"divider": 18, "parts": [
                    {"material": "SodiumHydroxide", "amount": 648648000}, {"material": "Clay", "amount": 11675664000}
                  ]},
                  "processes": {
                    "smelting": {"material": "Almandine", "amount": 0},
                    "crushing": {"material": "Clay", "amount": 1},
                    "pulverizing": {"material": "Clay", "amount": 2},
                    "solidifying": {"material": "Porcelain", "amount": 0},
                    "bending": {"material": "Clay", "amount": 3},
                    "compressing": {"material": "Clay", "amount": 4},
                    "cutting": {"material": "Clay", "amount": 5},
                    "forging": {"material": "Clay", "amount": 6},
                    "smashing": {"material": "Clay", "amount": 7},
                    "working": {"material": "Clay", "amount": 8},
                    "fuel": {"burnTime": 800},
                    "oreProcessing": {"byproducts": ["Oxygen", "Carbon"], "processingMultiplier": 127}
                  }
                }
                """);
        var expected = expected()
                .displayName("An example")
                .aliases("Zed", "Ex")
                .source("BuildCraft|Core", "BuildCraft")
                .alpha(0)
                .atomicProperties(0, 0, 0, -1)
                .properties(MaterialProperty.GAS, MaterialProperty.LIQUID)
                .forms("lens", "LENSES")
                .classifications("wood_family")
                .tools(3, 4.25F, 4000000000L, 2)
                .composition(
                        18L,
                        new MaterialInfoDefinition.Part("SodiumHydroxide", 648648000L),
                        new MaterialInfoDefinition.Part("Clay", 11675664000L))
                .smelting("Almandine", 0)
                .crushing("Clay", 1)
                .pulverizing("Clay", 2)
                .processing("Solidifying", "Porcelain", 0)
                .processing("Bending", "Clay", 3)
                .processing("Compressing", "Clay", 4)
                .processing("Cutting", "Clay", 5)
                .processing("Forging", "Clay", 6)
                .processing("Smashing", "Clay", 7)
                .processing("Working", "Clay", 8)
                .fuel(800, "", 0)
                .byproducts("Oxygen", "Carbon")
                .multipliers(1, 127)
                .build();
        assertEquals(expected, MaterialDeclarationDecoder.material(input));
    }

    @Test
    void multiplierAloneDefinesAnOreRule() {
        var input = sample();
        input.put("processes", Map.of("oreProcessing", Map.of("oreMultiplier", 3L)));
        assertEquals(expected().multipliers(3, 1).build(), MaterialDeclarationDecoder.material(input));
    }

    @Test
    void onlyTextureCanBeNull() {
        for (var key : List.of(
                "id",
                "name",
                "localName",
                "displayName",
                "aliases",
                "source",
                "color",
                "chemicalFormula",
                "alpha",
                "physical",
                "properties",
                "processingFlags",
                "forms",
                "classifications",
                "tools",
                "composition",
                "processes")) {
            var input = sample();
            input.put(key, null);
            invalid(input, key);
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            id | "1"
            id | 1.0
            id | 1e0
            id | 0
            id | 10000
            id | 4294967297
            alpha | -1
            alpha | 256
            color | "#ffff"
            color | "FF1234"
            color | "#12345G"
            name | "Bad/Name"
            displayName | "  "
            source.name | {"id":"Source"}
            aliases[0] | ["Bad-Alias"]
            aliases[1] | ["Alias","Alias"]
            texture | "GAS"
            texture | "shiny"
            properties[0] | ["CENTRIFUGE"]
            properties[0] | ["ELECTROLYSER"]
            properties[0] | ["DECOMPOSABLE"]
            properties[0] | ["gas"]
            properties[1] | ["GAS","GAS"]
            forms[1] | ["lens","lens"]
            processingFlags[0] | ["mortar"]
            processingFlags[1] | ["MORTAR","MORTAR"]
            classifications[0] | ["WOOD_FAMILY"]
            classifications[1] | ["wood_family","wood_family"]
            physical.meltingPointKelvin | {"meltingPointKelvin":-1,"boilingPointKelvin":0,"density":0}
            physical.boilingPointKelvin | {"meltingPointKelvin":0,"boilingPointKelvin":2147483648,"density":0}
            physical.density | {"meltingPointKelvin":0,"boilingPointKelvin":0,"density":1e39}
            physical.density | {"meltingPointKelvin":0,"boilingPointKelvin":0,"density":-1}
            physical.density | {"meltingPointKelvin":0,"boilingPointKelvin":0,"density":-0.0}
            tools.speed | {"types":0,"speed":1e400,"durability":1,"quality":0}
            tools.speed | {"types":0,"speed":-0.0,"durability":1,"quality":0}
            tools.quality | {"types":0,"speed":0,"durability":1}
            composition.divider | {"divider":0,"parts":[{"material":"Water","amount":1}]}
            composition.parts | {"divider":1,"parts":[]}
            composition.parts[0].amount | {"divider":1,"parts":[{"material":"Water","amount":0}]}
            processes.fuel | {"fuel":{"burnTime":0}}
            processes.fuel.residue | {"fuel":{"burnTime":1,"residue":null}}
            processes.crushing.amount | {"crushing":{"material":"Water","amount":-1}}
            processes.oreProcessing.byproducts[0] | {"oreProcessing":{"byproducts":[null]}}
            processes.oreProcessing.oreMultiplier | {"oreProcessing":{"oreMultiplier":0}}
            processes.oreProcessing.processingMultiplier | {"oreProcessing":{"processingMultiplier":128}}
            """)
    void rejectsInvalidFieldAtItsOwnPath(String path, String json) {
        var input = sample();
        String key = path.split("[.\\[]", 2)[0];
        input.put(key, JsonMaps.object("{\"value\":" + json + "}").get("value"));
        invalid(input, path);
    }

    @Test
    void catalogPreservesBuilderErrorsEvenWhenMultipleRulesFail() {
        var conflict = List.of(MaterialProperty.FLAMMABLE, MaterialProperty.UNBURNABLE);
        assertBuilderError(conflict);
        assertBuilderError(List.of(), "LENS");
        assertBuilderError(List.of(), "GASES", "LIQUID");
        assertBuilderError(conflict, "GASES", "LIQUID");
    }

    private static void assertBuilderError(List<MaterialProperty> properties, String... forms) {
        var input = sample();
        input.put("properties", properties.stream().map(MaterialProperty::name).toList());
        input.put("forms", List.of(forms));
        var builder = expected()
                .properties(properties.toArray(MaterialProperty[]::new))
                .forms(forms);
        var original = assertThrows(IllegalArgumentException.class, builder::build);
        var error = catalogError(input);
        assertEquals("elements/example.json (Example): " + original.getMessage(), error.getMessage());
    }

    @Test
    void compositionOverflowKeepsTheArithmeticCause() {
        var input = sample();
        input.put("composition", JsonMaps.object("""
                {"divider":1,"parts":[
                  {"material":"Carbon","amount":9223372036854775807},{"material":"Water","amount":1}
                ]}
                """));
        var error = catalogError(input);
        var cause = assertInstanceOf(ArithmeticException.class, error.getCause());
        assertEquals("elements/example.json (Example): " + cause.getMessage(), error.getMessage());
    }

    private static IllegalArgumentException catalogError(Map<String, Object> input) {
        return assertThrows(
                IllegalArgumentException.class,
                () -> BuiltinMaterialCatalog.load(path -> switch (path) {
                    case "index.json" -> Map.of("version", 1L, "materials", List.of("elements/example.json"));
                    case "elements/example.json" -> input;
                    default -> throw new AssertionError("unexpected resource access: " + path);
                }));
    }

    @Test
    void atomicFieldsAreRequiredAndMassMustNotOverflow() {
        var input = sample();
        var physical = new CatalogFields(input, "").object("physical");
        var atoms = JsonMaps.object("""
                {"protons": 9223372036854775807, "electrons": 0, "neutrons": 1, "additionalMass": 0}
                """);
        physical.values().put("atomicProperties", atoms);
        invalid(input, "physical.atomicProperties");
        atoms.put("protons", -1L);
        invalid(input, "physical.atomicProperties.protons");
        atoms.put("protons", 1L);
        atoms.remove("additionalMass");
        invalid(input, "physical.atomicProperties.additionalMass");
    }

    private static void invalid(Map<String, Object> input, String path) {
        var error = assertThrows(IllegalArgumentException.class, () -> MaterialDeclarationDecoder.material(input));
        assertTrue(error.getMessage().startsWith(path + ":"), error::getMessage);
    }
}
