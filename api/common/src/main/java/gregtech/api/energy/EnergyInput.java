package gregtech.api.energy;

import gregtech.api.machine.MachineFace;
import java.util.List;

/**
 * Input for a recipe machine or a condition part. Each declaration checks the
 * packet bounds, faces and capacity required by its role. Faces are stored in
 * {@link MachineFace#index()} order so their declaration order does not affect equality.
 *
 * @param type the energy type
 * @param perTick energy consumed each tick
 * @param rangeMin smallest accepted packet, or 0 when no range was declared
 * @param rangeMax largest accepted packet, or 0 when no range was declared
 * @param facesSpecified true when the declaration named faces
 * @param faces accepted faces in {@link MachineFace#index()} order
 * @param capacity stored-energy cap, or 0 when unspecified
 * @param anyPacket true when packet size is not checked
 */
public record EnergyInput(EnergyType type, long perTick, long rangeMin, long rangeMax,
                          boolean facesSpecified, List<MachineFace> faces, long capacity,
                          boolean anyPacket) {
    public EnergyInput {
        if (type == null) throw new IllegalArgumentException("Missing energy input type");
        if (rangeMin == 0 ? rangeMax != 0 : (rangeMin < 1 || rangeMax < rangeMin))
            throw new IllegalArgumentException("Invalid energy range: " + rangeMin + ".." + rangeMax);
        if (anyPacket && rangeMin != 0)
            throw new IllegalArgumentException("Energy input cannot both limit packets and accept any packet");
        if (capacity < 0)
            throw new IllegalArgumentException("Negative energy capacity");
        faces = MachineFace.canonical(faces, "energy face");
    }

    /** False until {@link Builder#range(long, long)} is called. Both bounds stay 0. */
    public boolean rangeSpecified() { return rangeMin != 0; }

    /** True when a non-zero capacity is stored. A zero capacity is stored as unspecified. */
    public boolean capacitySpecified() { return capacity != 0; }

    /**
     * Returns a copy with {@code resolved} faces. Duplicate or null faces are rejected;
     * every other value, including a zero capacity, is kept as it is.
     */
    public EnergyInput withFaces(List<MachineFace> resolved) {
        return new EnergyInput(type, perTick, rangeMin, rangeMax, facesSpecified, resolved, capacity, anyPacket);
    }

    public static Builder builder(EnergyType type, long perTick) { return new Builder(type, perTick); }

    public static final class Builder {
        private final EnergyType type;
        private final long perTick;
        private boolean rangeDeclared;
        private long rangeMin;
        private long rangeMax;
        private boolean facesSpecified;
        private List<MachineFace> faces = List.of();
        private long capacity;
        private boolean anyPacket;

        private Builder(EnergyType type, long perTick) {
            this.type = type;
            this.perTick = perTick;
        }

        /** Accepted packet size. {@code 1 <= min <= max}. Not calling leaves the range unset. */
        public Builder range(long min, long max) {
            rangeDeclared = true;
            rangeMin = min;
            rangeMax = max;
            return this;
        }

        public Builder faces(MachineFace... faces) {
            facesSpecified = true;
            this.faces = MachineFace.listed(faces);
            return this;
        }

        public Builder faces(List<MachineFace> faces) {
            if (faces == null)
                throw new IllegalArgumentException("Faces must not be null; pass an empty list or omit faces()");
            facesSpecified = true;
            this.faces = MachineFace.listed(faces.toArray(new MachineFace[0]));
            return this;
        }

        /**
         * Zero means the unset default and is stored as unspecified. Only auxiliary inputs and condition
         * parts declare a non-zero capacity.
         */
        public Builder capacity(long value) {
            capacity = value;
            return this;
        }

        /** Accept any packet size for an auxiliary input. Cannot be combined with {@link #range}. */
        public Builder anyPacket() {
            anyPacket = true;
            return this;
        }

        public EnergyInput build() {
            if (type == null) throw new IllegalArgumentException("Missing energy input type");
            if (rangeDeclared && (rangeMin < 1 || rangeMax < rangeMin))
                throw new IllegalArgumentException("Invalid energy range: " + rangeMin + ".." + rangeMax);
            if (anyPacket && rangeDeclared)
                throw new IllegalArgumentException("Energy input cannot both limit packets and accept any packet");
            if (capacity < 0)
                throw new IllegalArgumentException("Negative energy capacity");
            return new EnergyInput(type, perTick, rangeMin, rangeMax, facesSpecified, faces, capacity, anyPacket);
        }
    }
}
