package gregtech.api.addon.material;

import gregtech.api.material.MaterialKey;
import gregtech.api.material.property.MaterialMetadata;

/** Side metadata submitted by a contributor for any real material.
 * Tags, properties and flags use the contributor's key namespace.
 * Metadata does not add native forms or grant host processing behaviors. */
public record MaterialMetadataDeclaration(MaterialKey material, MaterialMetadata metadata) {
    public MaterialMetadataDeclaration {
        java.util.Objects.requireNonNull(material, "material");
        java.util.Objects.requireNonNull(metadata, "metadata");
    }

    public MaterialMetadataDeclaration(String name, MaterialMetadata metadata) {
        this(new MaterialKey(name), metadata);
    }

    public String materialName() { return material.name(); }
}
