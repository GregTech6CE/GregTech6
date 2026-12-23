package gregtech.engine.material;

import gregtech.api.internal.material.MaterialProcessRules;
import gregtech.api.material.MaterialToolProfile;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Auxiliary declarations associated with a material identity.
 *
 * <p>This is an authoring and installation boundary, not the material's canonical identity.
 * Runtime queries read the frozen per-material snapshot owned by {@link MaterialInfoRegistry}.</p>
 */
public record MaterialInfoDefinition(
        Tooling tooling,
        Composition composition,
        Relations relations,
        MaterialProcessRules processes,
        Set<MaterialProcessingFlag> processingFlags) {
    public MaterialInfoDefinition {
        Objects.requireNonNull(tooling, "tooling");
        Objects.requireNonNull(composition, "composition");
        Objects.requireNonNull(relations, "relations");
        Objects.requireNonNull(processes, "processes");
        Objects.requireNonNull(processingFlags, "processingFlags");
        processingFlags = Set.copyOf(processingFlags);
    }

    public MaterialInfoDefinition(
            Tooling tooling, Composition composition, Relations relations, MaterialProcessRules processes) {
        this(tooling, composition, relations, processes, Set.of());
    }

    public static MaterialInfoDefinition empty() {
        return new MaterialInfoDefinition(
                Tooling.none(),
                new Composition(0, List.of(), false),
                new Relations(false, Set.of(), Set.of(), List.of()),
                MaterialProcessRules.EMPTY,
                Set.of());
    }

    public MaterialToolProfile toolProfile() {
        return tooling.profile();
    }

    public MaterialInfoDefinition withProcesses(MaterialProcessRules updated) {
        return new MaterialInfoDefinition(tooling, composition, relations, updated, processingFlags);
    }

    public record Tooling(MaterialToolProfile profile) {
        public Tooling {
            Objects.requireNonNull(profile, "profile");
        }

        public static Tooling none() {
            return new Tooling(new MaterialToolProfile(0, 1F, 0, 0));
        }
    }

    public record Composition(long divider, List<MaterialInfoDefinition.Part> parts, boolean crucible) {
        public Composition {
            parts = List.copyOf(parts);
            if (divider < 0 || (!parts.isEmpty() && divider == 0))
                throw new IllegalArgumentException("Invalid composition divider");
            long total = 0;
            for (MaterialInfoDefinition.Part part : parts) total = Math.addExact(total, part.amount());
        }

        public Composition(long divider, List<MaterialInfoDefinition.Part> parts) {
            this(divider, parts, false);
        }
    }

    public record Part(String material, long amount) {
        public Part {
            if (material == null
                    || material.isBlank()
                    || !gregtech.api.material.GTMaterial.sanitize(material).equals(material))
                throw new IllegalArgumentException("Expected canonical material key: " + material);
            if (amount <= 0) throw new IllegalArgumentException("Component amount must be positive: " + material);
        }
    }

    public record Relations(boolean group, Set<String> forms, Set<String> classifications, List<String> members) {
        public static final String WOOD_FAMILY = "wood_family";

        public Relations {
            forms = Set.copyOf(forms);
            classifications = Set.copyOf(classifications);
            members = List.copyOf(members);
        }
    }
}
