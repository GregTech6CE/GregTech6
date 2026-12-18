package gregtech.content.data;

import java.util.List;

/** Molecular scanner/replicator work and material-form preference. Units remain at the platform boundary. */
public final class MaterialDataRules {

    private MaterialDataRules() {}

    public static final long SCANNER_POWER = 512;

    /** RecipeMapReplicator: duration per nucleon, at one QU per tick. */
    public static final long REPLICATOR_TICKS_PER_NUCLEON = 256, REPLICATOR_POWER = 1;

    /** GT6's data tooltip figure in {@code UT.NBT} (distinct from raw recipe work). */
    public static final long DATA_ENERGY_PER_NUCLEON = 65536;

    public static final int ENVIRONMENT_KELVIN = 293;

    public enum AmbientPhase {
        SOLID,
        LIQUID,
        GAS
    }

    public static AmbientPhase ambientPhase(gregtech.api.material.GTMaterial material) {
        if (material.getMeltingPoint() > ENVIRONMENT_KELVIN) return AmbientPhase.SOLID;
        return material.getBoilingPoint() <= ENVIRONMENT_KELVIN ? AmbientPhase.GAS : AmbientPhase.LIQUID;
    }

    public static final List<MaterialPrefix> FORMS = List.of(
            MaterialPrefix.gem,
            MaterialPrefix.plateGem,
            MaterialPrefix.ingot,
            MaterialPrefix.plate,
            MaterialPrefix.nugget,
            MaterialPrefix.chunkGt,
            MaterialPrefix.dust,
            MaterialPrefix.dustTiny,
            MaterialPrefix.dustSmall,
            MaterialPrefix.stick);

    public static long units(MaterialPrefix form) {
        return form == MaterialPrefix.nugget || form == MaterialPrefix.dustTiny
                ? 9
                : form == MaterialPrefix.chunkGt || form == MaterialPrefix.dustSmall
                        ? 4
                        : form == MaterialPrefix.stick ? 2 : 1;
    }
}
