package gregtech.engine.tool;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.FormIdentity;
import java.util.List;

/** Shared head/handle admission from saltnya's GTToolAssemblyRecipe; stacks stay on the platform. */
public final class ToolAssemblyRules {
    private ToolAssemblyRules() {}

    public record Inputs(GTMaterial head, GTMaterial handle) {}

    /** Each form represents one nonempty crafting slot, regardless of its stack count. */
    public static Inputs match(ToolDefinition type, List<FormIdentity> forms) {
        boolean lens = type == ToolDefinition.MAGNIFYING_GLASS;
        MaterialPrefix wanted = lens ? MaterialPrefix.lens : type.headPrefix();
        if (wanted == null || forms.size() != 2) return null;
        GTMaterial head = null;
        GTMaterial handle = null;
        for (var form : forms) {
            if (form == null || form.prefix() == null || !form.material().isValid()) return null;
            // A gem tip alone cannot stand in for a head with its iron base.
            var parts = form.prefix().fixedComponents();
            if (form.roles().size() != parts.size()) return null;
            for (var part : parts) if (form.roles().get(part.role()) != part.material()) return null;
            GTMaterial material = form.material();
            if (form.prefix() == wanted) {
                if (head != null || (!lens && !type.canUseHead(material))) return null;
                head = material;
            } else if (form.prefix() == MaterialPrefix.stick) {
                if (handle != null || !MaterialPrefix.stick.isValidFor(material)) return null;
                handle = material;
            } else {
                return null;
            }
        }
        return head != null
                        && handle != null
                        && gregtech.content.tool.OriginalToolMaterials.acceptsAssemblyHead(type, head)
                        && gregtech.content.tool.OriginalToolMaterials.acceptsHandle(head, handle)
                ? new Inputs(head, handle)
                : null;
    }
}
