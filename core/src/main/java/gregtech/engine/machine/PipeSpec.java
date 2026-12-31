package gregtech.engine.machine;

import gregtech.api.material.GTMaterial;
import gregtech.engine.fluid.FluidHazard;
import java.util.Set;

/** GT6 fluid pipe specification — one per material+size combination. */
public record PipeSpec(
        String id,
        GTMaterial material,
        PipeSize size,
        long capacity,
        int tankCount,
        float diameter,
        Set<FluidHazard> protections,
        long maxTemperature,
        int flammability,
        boolean contactDamage) {
    public PipeSpec {
        protections = Set.copyOf(protections);
    }

    public PipeSpec(
            String id,
            GTMaterial material,
            PipeSize size,
            long capacity,
            int tankCount,
            float diameter,
            Set<FluidHazard> protections,
            long maxTemperature,
            int flammability) {
        this(id, material, size, capacity, tankCount, diameter, protections, maxTemperature, flammability, true);
    }

    /** Original MultiTileEntityPipeFluid.addToolTips: per-channel transfer limit in litres/tick. */
    public long bandwidthPerTank() {
        return capacity / 2;
    }

    public enum PipeSize {
        TINY,
        SMALL,
        MEDIUM,
        LARGE,
        HUGE,
        QUADRUPLE,
        NONUPLE;

        public String textureName() {
            return "pipe" + name().toLowerCase();
        }

        public long capacityMultiplier() {
            return switch (this) {
                case TINY -> 1;
                case SMALL -> 2;
                case MEDIUM -> 6;
                case LARGE -> 12;
                case HUGE -> 24;
                case QUADRUPLE -> 6;
                case NONUPLE -> 2;
            };
        }

        public float diameter() {
            return switch (this) {
                case TINY -> 0.250F;
                case SMALL -> 0.375F;
                case MEDIUM -> 0.500F;
                case LARGE -> 0.750F;
                case HUGE, QUADRUPLE, NONUPLE -> 1.000F;
            };
        }

        public int tankCount() {
            return switch (this) {
                case QUADRUPLE -> 4;
                case NONUPLE -> 9;
                default -> 1;
            };
        }
    }

    public int tintRgb() {
        return material.getColor();
    }

    public String materialName() {
        return material.getLocalName();
    }

    /** Blast resistance derived from material tool quality and durability. */
    public float blastResistance() {
        if (material.hasToolStats()) {
            return Math.max(3.0F, material.getToolQuality() * 2.0F + material.getToolDurability() / 400.0F);
        }
        return 6.0F;
    }

    /** Explicit GT6 wood/plastic/rubber limits must survive registration and serialization. */
    public static PipeSpec of(
            String id,
            GTMaterial material,
            PipeSize size,
            long baseCapacity,
            Set<FluidHazard> protections,
            long maxTemperature,
            int flammability) {
        // Addon declarations without a wall rating retain their existing contact damage.
        return of(id, material, size, baseCapacity, protections, maxTemperature, flammability, true);
    }

    public static PipeSpec of(
            String id,
            GTMaterial material,
            PipeSize size,
            long baseCapacity,
            Set<FluidHazard> protections,
            long maxTemperature,
            int flammability,
            boolean contactDamage) {
        return new PipeSpec(
                id,
                material,
                size,
                baseCapacity * size.capacityMultiplier(),
                size.tankCount(),
                size.diameter(),
                protections,
                maxTemperature,
                flammability,
                contactDamage);
    }
}
