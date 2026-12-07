package gregtech.engine.fluid;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;

/** Material-U/mB conversion at crucible fluid boundaries; saved values are never rescaled. */
public final class MoltenMaterialUnits {
    private MoltenMaterialUnits() {}

    public static final Ratio STANDARD = new Ratio(144);
    /** GT6 {@code Loader_Fluids}: {@code createMolten(MT.Al2O3, 504)}. */
    public static final Ratio ALUMINA = new Ratio(504);
    /** GT6 {@code Loader_Fluids}: Plastic retains its 1000 mB per material U binding. */
    public static final Ratio PLASTIC = new Ratio(1000);

    public static final Ratio BUCKET = new Ratio(1000);
    /** GT6 {@code MT.Lava}: one vanilla bucket contains nine material units. */
    public static final Ratio LAVA = new Ratio(1000, 9);
    /** GT6 {@code Loader_Fluids}: Blaze retains 1296 mB per material U. */
    public static final Ratio BLAZE = new Ratio(1296);
    /** GT6 {@code Loader_Fluids}: ConstructionFoam retains 100 mB per material U. */
    public static final Ratio CFOAM = new Ratio(100);

    public record Ratio(int millibucketsPerUnit, int materialUnits) {
        public Ratio(int millibucketsPerUnit) {
            this(millibucketsPerUnit, 1);
        }

        public Ratio {
            if (millibucketsPerUnit <= 0
                    || materialUnits <= 0
                    || Math.multiplyExact(GTValues.U, materialUnits) % millibucketsPerUnit != 0)
                throw new IllegalArgumentException("Non-integral molten material ratio: " + millibucketsPerUnit);
        }

        public long unitsPerMillibucket() {
            return Math.multiplyExact(GTValues.U, materialUnits) / millibucketsPerUnit;
        }

        public long toUnits(int millibuckets) {
            return millibuckets <= 0 ? 0 : Math.multiplyExact((long) millibuckets, unitsPerMillibucket());
        }

        /** Whole mB only: retain sub-mB material in its existing U storage. */
        public int millibuckets(long units) {
            return units <= 0 ? 0 : (int) Math.min(Integer.MAX_VALUE, units / unitsPerMillibucket());
        }

        /** A complete casting charge consumes the next whole mB, as in GT6's mold fill. */
        public long castingMillibuckets(long units) {
            if (units <= 0) return 0;
            long scale = unitsPerMillibucket();
            return units / scale + (units % scale == 0 ? 0 : 1);
        }
    }

    /** Canonical molten fluid unit ratio for a material. */
    public static Ratio ratio(GTMaterial material) {
        if (material == null || !material.isValid()) return STANDARD;
        return switch (material.resolve().getName()) {
            case "Alumina" -> ALUMINA;
            case "Plastic" -> PLASTIC;
            case "Lava" -> LAVA;
            case "Water" -> BUCKET;
            case "Blaze" -> BLAZE;
            case "ConstructionFoam" -> CFOAM;
            default -> STANDARD;
        };
    }
}
