package gregtech.api.addon.material;

import gregtech.api.material.GregTechMaterials;
import gregtech.api.material.MaterialKey;
import java.util.*;

/**
 * Pure data for one addon material. GregTech turns it into a generated {@code gt6ce:} material at startup.
 * This is the recommended declaration entry for addons; generated materials are read through
 * {@link GregTechMaterials}.
 *
 * @param features generated forms and processing opt-ins; see {@link Feature}
 * @param oreByproducts ore-processing byproducts in GregTech's order; the first is the wash byproduct
 */
public record MaterialDeclaration(
        MaterialKey key,
        String displayName,
        int color,
        int meltingPoint,
        int boilingPoint,
        float density,
        String formula,
        Set<Feature> features,
        List<MaterialKey> oreByproducts
) {
    /** One generated form or processing opt-in of a material. */
    public enum Feature {
        /** Dust, plus the small and tiny dusts. This is what generates dust items. */
        DUST,
        GAS,
        LIQUID,
        /**
         * Ingots, plates, rods, gears and the other generated metal forms, plus dusts.
         * This is the metal half of a scale check; it does not add a new prefix.
         */
        METAL,
        /**
         * Ore and small-ore blocks, the raw ore item, and the crushed, washed and centrifuged forms.
         * This is GregTech's {@code ORES} form. It does not add a worldgen vein.
         */
        ORES,
        /**
         * Plate and foil requests only. This does not add double plates, dense plates, rods or an ingot.
         * A metal that already generates those forms does not need it.
         */
        POLYMER,
        /** {@code wireFine} requests only. This does not add the electric wire blocks. */
        WIRES
    }

    public MaterialDeclaration {
        String name = Objects.requireNonNull(key, "key").name();
        if (displayName == null || displayName.isBlank() || (color & 0xFF00_0000) != 0)
            throw new IllegalArgumentException("Material requires a display name and RGB color: " + name);
        if (meltingPoint < 0 || boilingPoint < 0 || !Float.isFinite(density) || density < 0)
            throw new IllegalArgumentException("Invalid physical properties for " + name);
        if (features == null) throw new IllegalArgumentException("Missing material features for " + name);
        EnumSet<Feature> copiedFeatures = EnumSet.noneOf(Feature.class);
        for (Feature feature : features) {
            if (feature == null) throw new IllegalArgumentException("Null material feature for " + name);
            copiedFeatures.add(feature);
        }
        features = Collections.unmodifiableSet(copiedFeatures);
        if (features.contains(Feature.GAS) && features.contains(Feature.LIQUID))
            throw new IllegalArgumentException("Declare one ambient fluid phase for " + name);
        if (formula == null)
            throw new IllegalArgumentException("Material formula must not be null for " + name
                    + "; pass an empty string");
        if (oreByproducts == null)
            throw new IllegalArgumentException("Ore byproducts must not be null for " + name + "; pass an empty list");
        for (MaterialKey byproduct : oreByproducts) {
            if (byproduct == null) throw new IllegalArgumentException("Null oreByproducts entry for " + name);
        }
        oreByproducts = List.copyOf(oreByproducts);
        if (!features.contains(Feature.ORES) && !oreByproducts.isEmpty())
            throw new IllegalArgumentException("Ore byproducts require ores: " + name);
        var seenByproducts = new HashSet<MaterialKey>();
        for (MaterialKey byproduct : oreByproducts) {
            if (!seenByproducts.add(byproduct))
                throw new IllegalArgumentException("Repeats an ore byproduct '" + byproduct + "' for " + name);
        }
    }

    /** True when this material declares {@code feature}. */
    public boolean has(Feature feature) {
        Objects.requireNonNull(feature, "feature");
        return features.contains(feature);
    }

    /** Declares a material by name. GregTech assigns the numeric id at startup. */
    public static Builder builder(String name) { return new Builder(name); }

    public static final class Builder {
        private final MaterialKey key;
        private String displayName;
        private int color = 0xFFFFFF;
        private int meltingPoint = 300;
        private int boilingPoint = 1000;
        private float density = 1;
        private String formula = "";
        private final EnumSet<Feature> features = EnumSet.noneOf(Feature.class);
        private List<MaterialKey> oreByproducts = List.of();

        private Builder(String name) {
            this.key = new MaterialKey(name);
            this.displayName = name;
        }

        public Builder displayName(String value) { displayName = Objects.requireNonNull(value, "displayName"); return this; }
        public Builder color(int rgb) { color = rgb; return this; }
        public Builder meltingPointKelvin(int value) { meltingPoint = value; return this; }
        public Builder boilingPointKelvin(int value) { boilingPoint = value; return this; }
        public Builder density(float value) { density = value; return this; }
        public Builder chemicalFormula(String value) { formula = Objects.requireNonNull(value, "formula"); return this; }

        /** @see Feature#DUST */
        public Builder dust() { features.add(Feature.DUST); return this; }

        /** @see Feature#METAL */
        public Builder metal() { features.add(Feature.METAL); return this; }

        public Builder gas() { features.add(Feature.GAS); return this; }

        public Builder liquid() { features.add(Feature.LIQUID); return this; }

        /** @see Feature#ORES */
        public Builder ores() { features.add(Feature.ORES); return this; }

        /** @see Feature#POLYMER */
        public Builder polymer() { features.add(Feature.POLYMER); return this; }

        /** @see Feature#WIRES */
        public Builder wires() { features.add(Feature.WIRES); return this; }

        /**
         * Ore-processing byproducts, in GregTech's order. The first is the wash byproduct.
         * Calling this also turns {@link #ores()} on.
         */
        public Builder oreByproducts(String... materials) {
            if (materials == null || materials.length == 0)
                throw new IllegalArgumentException("Ore byproducts need a material name");
            var byproducts = new ArrayList<MaterialKey>(materials.length);
            for (String material : materials) {
                if (material == null)
                    throw new IllegalArgumentException("Null oreByproducts entry for " + key.name());
                byproducts.add(new MaterialKey(material));
            }
            oreByproducts = byproducts;
            features.add(Feature.ORES);
            return this;
        }

        public MaterialDeclaration build() {
            return new MaterialDeclaration(key, displayName, color, meltingPoint, boilingPoint, density,
                    formula, features, oreByproducts);
        }
    }

    public String name() { return key.name(); }
}
