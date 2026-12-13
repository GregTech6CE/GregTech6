package gregtech.api.material;

import java.util.Optional;

/** Tool profile queries for callers that must not depend on four separate legacy getters. */
public final class MaterialToolHelper {
    private MaterialToolHelper() {}

    /** Frozen indexed query by canonical material key. */
    public static Optional<MaterialToolProfile> profile(MaterialKey material) {
        return GregTechMaterials.tool(material);
    }

}
