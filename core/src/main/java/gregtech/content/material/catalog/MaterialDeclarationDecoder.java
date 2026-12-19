package gregtech.content.material.catalog;

import static gregtech.content.material.catalog.CatalogFields.invalid;

import gregtech.api.internal.AddonNames;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.MaterialTextureSet;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialTarget;
import gregtech.content.data.generated.MaterialForms;
import gregtech.engine.material.MaterialDefinition;
import gregtech.engine.material.MaterialInfoDefinition;
import gregtech.engine.material.MaterialProcessingFlag;
import java.util.List;
import java.util.Map;
import java.util.function.ObjLongConsumer;
import java.util.regex.Pattern;

/** Converts one built-in material to a declaration, leaving defaults and property closure to the builder. */
final class MaterialDeclarationDecoder {
    private static final Pattern COLOR = Pattern.compile("#[0-9A-Fa-f]{6}");
    private static final List<MaterialProcessKey<MaterialTarget>> PROCESSING = List.of(
            MaterialProcessKeys.SOLIDIFYING,
            MaterialProcessKeys.BENDING,
            MaterialProcessKeys.COMPRESSING,
            MaterialProcessKeys.CUTTING,
            MaterialProcessKeys.FORGING,
            MaterialProcessKeys.SMASHING,
            MaterialProcessKeys.WORKING);

    private MaterialDeclarationDecoder() {}

    static MaterialDefinition.Declaration material(Map<String, Object> input) {
        var root = new CatalogFields(input, "");
        String name = materialName(root, "name");
        var builder = MaterialDefinition.builder(root.bounded("id", 1, 9999), name)
                .localName(root.string("localName"))
                .displayName(root.string("displayName", name))
                .aliases(materialNames(root.distinctStrings("aliases", false), "aliases"));

        String color = root.string("color");
        if (!COLOR.matcher(color).matches()) throw invalid("color", "expected #RRGGBB");
        builder.color(Integer.parseInt(color.substring(1), 16))
                .texture(texture(root.nullable("texture")))
                .alpha(root.bounded("alpha", 0, 255, 255));
        Object formula = root.optional("chemicalFormula");
        if (formula != null) {
            if (!(formula instanceof String text)) throw invalid("chemicalFormula", "expected a string");
            builder.chemicalFormula(text);
        }
        var source = root.optionalObject("source");
        if (source != null) builder.source(source.string("id"), source.string("name"));
        physical(root.object("physical"), builder);

        var properties = root.distinctStrings("properties", true);
        for (int i = 0; i < properties.size(); i++) {
            String path = "properties[" + i + "]";
            var property = constant(MaterialProperty.class, properties.get(i), path);
            switch (property) {
                case CENTRIFUGE, ELECTROLYSER, DECOMPOSABLE -> throw invalid(path, "derived property " + property);
                default -> builder.properties(property);
            }
        }
        var flags = root.distinctStrings("processingFlags", false);
        for (int i = 0; i < flags.size(); i++)
            builder.processingFlags(constant(MaterialProcessingFlag.class, flags.get(i), "processingFlags[" + i + "]"));
        var classifications = root.distinctStrings("classifications", false);
        for (int i = 0; i < classifications.size(); i++) {
            if (!classifications.get(i).equals("wood_family"))
                throw invalid("classifications[" + i + "]", "unknown classification " + classifications.get(i));
        }
        builder.classifications(classifications.toArray(String[]::new));
        var forms = root.distinctStrings("forms", true);
        builder.forms(forms.toArray(String[]::new));

        var tools = root.optionalObject("tools");
        if (tools != null)
            builder.tools(
                    tools.bounded("types", 0, Integer.MAX_VALUE),
                    tools.decimal("speed"),
                    tools.atLeast("durability", 0),
                    tools.bounded("quality", 0, Integer.MAX_VALUE));
        var composition = root.optionalObject("composition");
        if (composition != null) composition(composition, builder);
        var processes = root.optionalObject("processes");
        if (processes != null) processes(processes, builder);
        try {
            return builder.build();
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("composition.parts: " + ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            // Only localize individual form failures when the builder rejects the set.
            for (int i = 0; i < forms.size(); i++) {
                try {
                    MaterialForms.validate(name, java.util.Set.of(forms.get(i)));
                } catch (IllegalArgumentException badForm) {
                    throw new IllegalArgumentException("forms[" + i + "]: " + badForm.getMessage(), ex);
                }
            }
            String field = forms.contains("GASES") && forms.contains("LIQUID") ? "forms" : "properties";
            throw new IllegalArgumentException(field + ": " + ex.getMessage(), ex);
        }
    }

    private static <T extends Enum<T>> T constant(Class<T> type, String value, String path) {
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException ex) {
            throw invalid(path, "unknown " + type.getSimpleName() + " " + value);
        }
    }

    private static MaterialTextureSet texture(Object value) {
        if (value == null) return null;
        if (!(value instanceof String text)) throw invalid("texture", "expected a texture name or null");
        var texture = constant(MaterialTextureSet.class, text, "texture");
        if (!MaterialTextureSet.modeled().contains(texture)) throw invalid("texture", "unmodeled texture " + text);
        return texture;
    }

    private static String materialName(CatalogFields fields, String key) {
        String name = fields.string(key);
        if (!AddonNames.matches(AddonNames.MATERIAL, name))
            throw invalid(fields.path(key), "invalid material name " + name);
        return name;
    }

    private static String[] materialNames(List<String> names, String path) {
        for (int i = 0; i < names.size(); i++) {
            if (!AddonNames.matches(AddonNames.MATERIAL, names.get(i)))
                throw invalid(path + "[" + i + "]", "invalid material name " + names.get(i));
        }
        return names.toArray(String[]::new);
    }

    private static void physical(CatalogFields physical, MaterialDefinition.Builder builder) {
        builder.meltingPointKelvin(physical.bounded("meltingPointKelvin", 0, Integer.MAX_VALUE))
                .boilingPointKelvin(physical.bounded("boilingPointKelvin", 0, Integer.MAX_VALUE))
                .density(physical.decimal("density"));
        var atoms = physical.optionalObject("atomicProperties");
        if (atoms == null) return;
        try {
            builder.atomicProperties(
                    atoms.atLeast("protons", 0),
                    atoms.atLeast("electrons", 0),
                    atoms.atLeast("neutrons", 0),
                    atoms.integer("additionalMass"));
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(atoms.path() + ": " + ex.getMessage(), ex);
        }
    }

    private static void composition(CatalogFields composition, MaterialDefinition.Builder builder) {
        long divider = composition.atLeast("divider", 1);
        if (!(composition.required("parts") instanceof List<?> parts) || parts.isEmpty())
            throw invalid(composition.path("parts"), "expected a nonempty array");
        var result = new MaterialInfoDefinition.Part[parts.size()];
        for (int i = 0; i < parts.size(); i++) {
            var part = CatalogFields.object(parts.get(i), composition.path("parts") + "[" + i + "]");
            result[i] = new MaterialInfoDefinition.Part(materialName(part, "material"), part.atLeast("amount", 1));
        }
        builder.composition(divider, result);
    }

    private static void processes(CatalogFields rules, MaterialDefinition.Builder builder) {
        target(rules, "smelting", builder::smelting);
        target(rules, "crushing", builder::crushing);
        target(rules, "pulverizing", builder::pulverizing);
        for (var key : PROCESSING) {
            target(
                    rules,
                    key.id().path(),
                    (name, amount) -> builder.processing(
                            MaterialProcessKeys.legacyTargetName(key).orElseThrow(), name, amount));
        }
        var fuel = rules.optionalObject("fuel");
        if (fuel != null) {
            long ticks = fuel.atLeast("burnTime", 0);
            var residue = fuel.optionalObject("residue");
            if (residue == null) {
                if (ticks == 0) throw invalid(fuel.path(), "expected burn time or residue");
                builder.fuel(ticks, "", 0);
            } else {
                builder.fuel(ticks, materialName(residue, "material"), residue.atLeast("amount", 0));
            }
        }
        var ore = rules.optionalObject("oreProcessing");
        if (ore != null)
            builder.byproducts(materialNames(ore.optionalStrings("byproducts"), ore.path("byproducts")))
                    .multipliers(
                            ore.bounded("oreMultiplier", 1, 127, 1), ore.bounded("processingMultiplier", 1, 127, 1));
    }

    private static void target(CatalogFields rules, String key, ObjLongConsumer<String> add) {
        var target = rules.optionalObject(key);
        if (target != null) add.accept(materialName(target, "material"), target.atLeast("amount", 0));
    }
}
