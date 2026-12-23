package gregtech.api.addon.machine;

import gregtech.api.energy.EnergyInput;
import gregtech.api.internal.AddonNames;
import org.jspecify.annotations.Nullable;

/**
 * A structure casing or a condition part. A large recipe machine can run only while
 * each condition part pays its energy cost from its own buffer.
 *
 * @param name the lower-case registry path
 * @param material the part material
 * @param texture the texture path, or empty
 * @param hardness block hardness
 * @param energyInput the energy input, or null for a casing
 * @param conditionPerTick energy removed each tick, or 0 for a casing
 */
public record LayoutPart(String name, String material, String texture, float hardness,
                         @Nullable EnergyInput energyInput, long conditionPerTick) {
    public LayoutPart {
        if (!AddonNames.matches(AddonNames.LOWER_PATH, name))
            throw new IllegalArgumentException("Structure part name must be a lower-case registry path: " + name);
        if (!AddonNames.matches(AddonNames.MATERIAL, material))
            throw new IllegalArgumentException(
                    "Structure part '" + name + "' has an invalid material name: " + material);
        if (texture == null)
            throw new IllegalArgumentException(
                    "Structure part '" + name + "' texture is missing; pass an empty string when there is none");
        if (!texture.isEmpty() && !AddonNames.matches(AddonNames.SEGMENT_PATH, texture))
            throw new IllegalArgumentException(
                    "Structure part '" + name + "' texture must be a path in the addon namespace: " + texture);
        if (Float.isNaN(hardness) || hardness <= 0.0F)
            throw new IllegalArgumentException("Structure part '" + name + "' hardness must be positive");
        if (energyInput == null) {
            if (conditionPerTick != 0)
                throw new IllegalArgumentException("Structure part '" + name + "' condition requires an energy input");
        } else {
            validateInput(name, energyInput, conditionPerTick);
        }
    }

    public boolean condition() { return conditionPerTick > 0; }

    public static Builder builder(String name, String material) { return new Builder(name, material); }

    public static final class Builder {
        private final String name;
        private final String material;
        private String texture = "";
        private float hardness;
        private EnergyInput energyInput;
        private long conditionPerTick;

        private Builder(String name, String material) {
            this.name = name;
            this.material = material;
        }

        public Builder texture(String path) { texture = path; return this; }

        public Builder hardness(float value) { hardness = value; return this; }

        /** Accepts energy into this part. Pair it with {@link #condition(long)}. */
        public Builder energyInput(EnergyInput input) {
            if (input == null) throw new IllegalArgumentException("Missing energy input");
            energyInput = input;
            return this;
        }

        /**
         * Energy removed from the input buffer each tick. The part is satisfied only when the
         * buffer can pay it. Only valid together with {@link #energyInput}.
         */
        public Builder condition(long perTick) {
            conditionPerTick = perTick;
            return this;
        }

        public LayoutPart build() {
            return new LayoutPart(name, material, texture, hardness, energyInput, conditionPerTick);
        }
    }

    private static void validateInput(String name, EnergyInput input, long conditionPerTick) {
        if (input.anyPacket())
            throw new IllegalArgumentException("Structure part '" + name + "' cannot ignore packet size");
        if (!input.rangeSpecified())
            throw new IllegalArgumentException("Structure part '" + name + "' energy input needs a packet range");
        if (!input.facesSpecified() || input.faces().isEmpty())
            throw new IllegalArgumentException("Structure part '" + name + "' energy input needs a face");
        if (!input.capacitySpecified() || input.capacity() < 1)
            throw new IllegalArgumentException("Energy part capacity must be positive: " + input.capacity());
        if (input.perTick() < input.rangeMin() || input.perTick() > input.rangeMax())
            throw new IllegalArgumentException("Structure part '" + name
                    + "' energy input per tick must sit inside the packet range");
        if (conditionPerTick < 1)
            throw new IllegalArgumentException("Structure part '" + name + "' energy input requires a condition");
        if (conditionPerTick > input.capacity())
            throw new IllegalArgumentException("Structure part '" + name
                    + "' condition per tick exceeds the energy capacity");
    }
}
