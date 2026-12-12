package gregtech.api.addon.recipe;

import java.util.List;

/** Early declarations discovered via ServiceLoader. Material references resolve after linking. */
public interface AddonCrucibleContributor {
    /** Owner mod id. Only one provider per owner is allowed for this service. */
    String addonId();

    /** Explicit crucible alloy rows, in addition to composition-derived rows. */
    default List<CrucibleReactionDeclaration> crucibleReactions() {
        return List.of();
    }

    /**
     * Crucible rows to drop, applied after every addon's additions.
     * An empty input list drops every row of that output. A miss warns and does not fail startup.
     */
    default List<CrucibleReactionRemoval> crucibleRemovals() {
        return List.of();
    }
}
