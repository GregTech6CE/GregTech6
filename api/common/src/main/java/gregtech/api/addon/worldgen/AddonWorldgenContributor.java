package gregtech.api.addon.worldgen;

import java.util.List;

/** Early declarations discovered via ServiceLoader. Material references resolve after linking. */
public interface AddonWorldgenContributor {
    /** Owner mod id. Only one provider per owner is allowed for this service. */
    String addonId();

    /**
     * Large ore veins. GregTech appends them after the built-in veins of the same dimension.
     * A name that already exists in that dimension fails startup. Return pure data.
     */
    default List<OreVeinDeclaration> oreVeins() {
        return List.of();
    }

    /**
     * Small ores. GregTech appends them after the built-in small ores of the same dimension.
     * A name that already exists in that dimension fails startup. Return pure data.
     */
    default List<SmallOreDeclaration> smallOres() {
        return List.of();
    }

    /**
     * Natural bedrock ore deposits. GregTech appends them after the built-in bedrock ores of the
     * same dimension. A name that already exists in that dimension fails startup. Return pure data.
     */
    default List<BedrockOreDeclaration> bedrockOres() {
        return List.of();
    }
}
