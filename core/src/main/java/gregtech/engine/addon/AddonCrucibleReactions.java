package gregtech.engine.addon;

import static gregtech.engine.addon.AddonMaterials.material;

import gregtech.api.addon.recipe.AddonCrucibleContributor;
import gregtech.api.addon.recipe.CrucibleReactionDeclaration;
import gregtech.api.addon.recipe.CrucibleReactionRemoval;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialComposition;
import gregtech.engine.machine.crucible.CrucibleReactions;
import gregtech.engine.material.MaterialInfoRegistry.CompositionSubmission;
import java.util.*;

/** Resolves explicit and composition-derived reactions only after all material links have run. */
public final class AddonCrucibleReactions {
    private record Submission(
            String addonId, List<CrucibleReactionDeclaration> reactions, List<CrucibleReactionRemoval> removals) {}

    private final List<Submission> submissions = new ArrayList<>();

    public AddonCrucibleReactions(EarlyAddonContributors services) {
        services.discover(
                AddonCrucibleContributor.class,
                AddonCrucibleContributor::addonId,
                (id, provider) -> submissions.add(new Submission(
                        id, List.copyOf(provider.crucibleReactions()), List.copyOf(provider.crucibleRemovals()))));
    }

    public void publish(List<CompositionSubmission> compositions) {
        var explicit = new ArrayList<CrucibleReactions.AddonRow>();
        var derived = new ArrayList<CrucibleReactions.AddonRow>();
        var removals = new ArrayList<CrucibleReactions.AddonRemoval>();
        for (var submission : submissions) {
            for (CrucibleReactionDeclaration reaction : submission.reactions) {
                explicit.add(new CrucibleReactions.AddonRow(
                        submission.addonId, resolveReaction(submission.addonId, reaction)));
            }
            for (CrucibleReactionRemoval removal : submission.removals) {
                removals.add(resolveRemoval(submission.addonId, removal));
            }
        }
        var seen = Collections.newSetFromMap(new IdentityHashMap<GTMaterial, Boolean>());
        for (var submission : compositions) {
            var composition = submission.composition();
            if (!composition.crucible()) continue;
            String addonId = submission.addonId();
            var output = material(addonId, composition.material().name(), "composition");
            if (!seen.add(output)) continue;
            var parts = new ArrayList<CrucibleReactions.Part>();
            for (MaterialComposition.Part part : composition.parts()) {
                parts.add(new CrucibleReactions.Part(
                        material(addonId, part.material().name(), "composition"), part.amount() / GTValues.U));
            }
            derived.add(new CrucibleReactions.AddonRow(
                    addonId, new CrucibleReactions.Reaction(output, composition.divider(), List.copyOf(parts))));
        }
        CrucibleReactions.seal(explicit, derived, removals);
    }

    private static CrucibleReactions.Reaction resolveReaction(String addonId, CrucibleReactionDeclaration declaration) {
        GTMaterial output = material(addonId, declaration.output(), "crucible reaction");
        var parts = new ArrayList<CrucibleReactions.Part>();
        for (CrucibleReactionDeclaration.Part part : declaration.parts()) {
            GTMaterial input = material(addonId, part.material(), "crucible reaction");
            if (input == output)
                throw new IllegalStateException(
                        "Addon '" + addonId + "' crucible reaction output '" + output.getName() + "' is also an input");
            parts.add(new CrucibleReactions.Part(input, part.ratio()));
        }
        return new CrucibleReactions.Reaction(output, declaration.yield(), List.copyOf(parts));
    }

    private static CrucibleReactions.AddonRemoval resolveRemoval(String addonId, CrucibleReactionRemoval removal) {
        GTMaterial output = material(addonId, removal.output(), "crucible removal");
        var inputs = new HashSet<GTMaterial>();
        for (String name : removal.inputs()) inputs.add(material(addonId, name, "crucible removal"));
        return new CrucibleReactions.AddonRemoval(addonId, output, inputs);
    }
}
