package gregtech.engine.material;

import gregtech.api.material.*;
import gregtech.api.material.GTValues;
import gregtech.content.data.MaterialPrefix;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds GT6-style tooltip chemical formulas from material composition trees.
 */
public final class MaterialChemistry {
    private static final String SUBSCRIPTS = "\u2080\u2081\u2082\u2083\u2084\u2085\u2086\u2087\u2088\u2089";

    private MaterialChemistry() {}

    public static void rebuildAll() {
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (material.hasComposition()) {
                material.setTooltipChemical(buildFormula(material));
            }
        }
    }

    public static String buildFormula(GTMaterial material) {
        if (!material.hasComposition()) {
            return material.getTooltipChemical();
        }
        List<MaterialComponent> components = material.getCompositionComponents();
        if (components.isEmpty()) {
            return material.getTooltipChemical();
        }
        if (components.size() == 1 && components.get(0).amount() == GTValues.U) {
            return chemicalPart(components.get(0).material());
        }

        StringBuilder out = new StringBuilder();
        long divider = Math.max(1L, material.getCompositionDivider());
        for (MaterialComponent component : components) {
            String part = chemicalPart(component.material());
            if (part.isEmpty()) {
                continue;
            }
            out.append(part);
            appendSubscript(out, component.amount(), divider, component.material());
        }
        return out.toString();
    }

    /** F3+H rows: primary material only (matches GT6 {@code getAllMaterialWeights}). */
    public static List<MaterialComponent> materialWeights(GTMaterial material, long prefixWeight) {
        if (!material.isValid()) {
            return List.of();
        }
        return List.of(new MaterialComponent(material, prefixWeight));
    }

    public static boolean hasCompositeComponents(MaterialPrefix prefix) {
        return prefix != null && !prefix.fixedComponents().isEmpty();
    }

    /** Default physical composition produced from a declared form, not a test for form identity. */
    public static List<MaterialComponent> prefixMaterialWeights(GTMaterial material, MaterialPrefix prefix) {
        if (prefix == null || material == null) return List.of();
        var fixedComponents = prefix.fixedComponents(material);
        if (fixedComponents.isEmpty()) return materialWeights(material, prefix.getMaterialWeight());
        var parts = new ArrayList<MaterialComponent>(fixedComponents.size() + 1);
        if (material.isValid()) parts.add(MaterialComponent.of(material, prefix.getMaterialWeight()));
        for (var fixed : fixedComponents) {
            parts.add(MaterialComponent.of(fixed.material(), fixed.amount()));
        }
        return ItemComposition.normalizeComponents(parts, material.resolve());
    }

    private static String chemicalPart(GTMaterial material) {
        if (!material.isValid()) {
            return "";
        }
        if (material.hasComposition()) {
            String nested = buildFormula(material);
            if (material.isElementLike()) {
                return nested;
            }
            return "(" + nested + ")";
        }
        String chemical = material.getTooltipChemical();
        if (chemical != null && !chemical.isEmpty()) {
            return chemical;
        }
        return material.getLocalName();
    }

    private static void appendSubscript(StringBuilder out, long amount, long divider, GTMaterial componentMaterial) {
        long units = amount / GTValues.U;
        if (units <= 1 && amount == GTValues.U) {
            return;
        }
        long componentDivider = componentMaterial.getCompositionDivider();
        if (componentMaterial.hasComposition()
                && divider > 0
                && componentDivider > 0
                && units % componentDivider == 0) {
            long normalized = units / componentDivider;
            if (normalized > 1) {
                out.append(subscript(normalized));
            }
            return;
        }
        if (units > 1) {
            out.append(subscript(units));
        }
    }

    public static String subscript(long value) {
        if (value < 0) {
            return "";
        }
        if (value < 10) {
            return String.valueOf(SUBSCRIPTS.charAt((int) value));
        }
        StringBuilder sb = new StringBuilder();
        String digits = Long.toString(value);
        for (int i = 0; i < digits.length(); i++) {
            char c = digits.charAt(i);
            if (c >= '0' && c <= '9') {
                sb.append(SUBSCRIPTS.charAt(c - '0'));
            }
        }
        return sb.toString();
    }
}
