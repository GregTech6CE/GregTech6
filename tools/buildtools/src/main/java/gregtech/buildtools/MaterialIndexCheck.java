package gregtech.buildtools;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.*;
import java.util.spi.ToolProvider;

/** Verifies compiled material dependencies within core or one loader plus core. */
public final class MaterialIndexCheck {
    private MaterialIndexCheck() {}

    private static final String MATERIAL = "gregtech.engine.material.";

    private enum Role {
        FORM,
        COMPOSITION,
        SHARED,
        COORDINATOR,
        CONSUMER,
        HELPER
    }

    private static Role role(String type) {
        if (!type.startsWith(MATERIAL)) return Role.HELPER;
        String name = type.substring(MATERIAL.length());
        if (name.startsWith("form.")) return Role.FORM;
        if (name.startsWith("composition.")) return Role.COMPOSITION;
        return switch (name) {
            case "FormIdentity",
                    "ItemFormDeclarations",
                    "ItemFormTags",
                    "ItemMaterialForms",
                    "MaterialFormItem",
                    "MaterialTagNames",
                    "PackFormOverrides" -> Role.FORM;
            case "ItemComposition",
                    "ItemCompositionCandidate",
                    "ItemCompositionDecision",
                    "ItemCompositionResolution",
                    "ItemCompositionResolver",
                    "ItemCompositionScaling",
                    "ItemCompositionSource",
                    "ItemMaterialRegistry",
                    "ItemMaterialRuntimeFacts" -> Role.COMPOSITION;
            case "MaterialGeneration", "MaterialFormContent" -> Role.COORDINATOR;
            case "MaterialDisplayBinding", "MaterialEquivalence", "MaterialUnification" -> Role.CONSUMER;
            case "GTMaterialRegistry",
                    "MaterialBlockDefinitions",
                    "MaterialDefinition",
                    "MaterialIconDefinitions",
                    "MaterialInfoDefinition",
                    "MaterialInfoRegistry",
                    "MaterialItemDefinitions",
                    "MaterialLinker",
                    "MaterialMass",
                    "MaterialNameResolver",
                    "MaterialPresentation",
                    "MaterialProcessingFlag",
                    "MaterialPropertyRules",
                    "MaterialPublication",
                    "MaterialRegistryState",
                    "MaterialRoleFlags",
                    "MaterialTagAliases",
                    "MaterialTint",
                    "MaterialViews",
                    "NameExpr",
                    "NameExprEvaluator",
                    "PublishedMaterialFacts",
                    "StoredMaterial",
                    "TagNameTranslations",
                    "VanillaUnificationDefinitions" -> Role.SHARED;
            case "ItemRecoveryPlanner", "MaterialChemistry", "MaterialStackItemHelper", "ReversibleCraftingData" ->
                Role.CONSUMER;
            default -> Role.HELPER;
        };
    }

    // Only the declarations facade inspects these concrete block types. Traversing their gameplay
    // callbacks would enter the entire registry, including legitimate users of both indexes.
    private static final Set<String> BLOCK_TYPES = Set.of(
            "gregtech.content.block.BlackSandBlock",
            "gregtech.content.block.DenseOreBlock",
            "gregtech.content.block.OreBlock",
            "gregtech.content.block.energy.ElectricWireBlock",
            "gregtech.content.block.energy.SignalWireBlock");

    private static boolean boundary(String source, String target) {
        boolean forms = source.equals(MATERIAL + "ItemMaterialForms");
        if (forms && BLOCK_TYPES.contains(target)) return true;
        // Facades stage and read their own index. Neither implementation may call the coordinator.
        return target.equals(MATERIAL + "MaterialGeneration")
                && (forms || source.equals(MATERIAL + "ItemMaterialRegistry"));
    }

    private static String outer(String type) {
        int nested = type.indexOf('$');
        return nested < 0 ? type : type.substring(0, nested);
    }

    public static void main(String[] roots) {
        var args = new ArrayList<>(List.of("-verbose:class", "-filter:none"));
        Collections.addAll(args, roots);
        var output = new StringWriter();
        var jdeps = ToolProvider.findFirst("jdeps").orElseThrow();
        if (jdeps.run(new PrintWriter(output), new PrintWriter(System.err, true), args.toArray(String[]::new)) != 0)
            throw new IllegalStateException("jdeps failed for " + Arrays.toString(roots));
        Map<String, Set<String>> graph = new TreeMap<>();
        output.toString().lines().forEach(line -> {
            var parts = line.trim().split("\\s+", 4);
            if (parts.length < 4 || !parts[1].equals("->")) return;
            var source = outer(parts[0]);
            var target = outer(parts[2]);
            graph.computeIfAbsent(source, ignored -> new TreeSet<>()).add(target);
        });
        for (var family : List.of(Role.FORM, Role.COMPOSITION)) check(graph, family);
        for (var type : graph.keySet()) {
            if (type.startsWith(MATERIAL) && role(type) == Role.HELPER)
                throw new IllegalStateException("Unclassified material type: " + type);
        }
    }

    private static void check(Map<String, Set<String>> graph, Role family) {
        var queue = new ArrayDeque<String>();
        Map<String, String> previous = new HashMap<>();
        for (var type : graph.keySet()) {
            if (role(type) != family) continue;
            queue.add(type);
            previous.put(type, null);
        }
        if (queue.isEmpty()) throw new IllegalStateException("Missing material index: " + family);
        while (!queue.isEmpty()) {
            var source = queue.remove();
            for (var target : graph.get(source)) {
                if (previous.containsKey(target) || boundary(source, target)) continue;
                previous.put(target, source);
                var role = role(target);
                if (role != family && role != Role.SHARED && role != Role.HELPER) {
                    var path = new ArrayDeque<String>();
                    for (var step = target; step != null; step = previous.get(step)) path.addFirst(step);
                    throw new IllegalStateException("Material index boundary violation: " + String.join(" -> ", path));
                }
                if (graph.containsKey(target)) queue.add(target);
            }
        }
    }
}
