package gregtech.engine.fluid;

import static gregtech.engine.fluid.FluidHazard.ACID;
import static gregtech.engine.fluid.FluidHazard.GAS;
import static gregtech.engine.fluid.FluidHazard.MAGIC;
import static gregtech.engine.fluid.FluidHazard.PLASMA;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.registry.GTFluids;
import gregtech.engine.machine.PipeSpec;
import java.util.Set;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

/**
 * Registry-backed fluid hazard queries shared by vessel and pipe callers.
 * Acid comes from the resolved material; plasma and declared gas state come from fluid metadata.
 * Magic also has a material fallback in {@link #isMagic}; individual callers may use narrower rules.
 *
 * <p>Original predicates are FL.acid/gas/plasma/magic and the FluidsGT name sets.
 * Unknown modern fluids use the native lighter-than-air approximation for gas; it does not
 * reproduce the old independent isGaseous flag. These queries depend on the live registry.
 */
public final class FluidHazards {
    /** GT6 {@code FL.simple}: vanilla water/lava plus fluids explicitly carrying {@link RegisteredFluids.FluidFlags#SIMPLE}. */
    public static boolean isSimple(Fluid fluid) {
        if (fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY) return false;
        if (fluid == net.minecraft.world.level.material.Fluids.WATER
                || fluid == net.minecraft.world.level.material.Fluids.FLOWING_WATER
                || fluid == net.minecraft.world.level.material.Fluids.LAVA
                || fluid == net.minecraft.world.level.material.Fluids.FLOWING_LAVA) return true;
        var entry = GTFluids.entryForFluid(fluid);
        return entry != null && entry.hasFlag(RegisteredFluids.FluidFlags.SIMPLE);
    }

    /** GT6 FL.magic: explicit fluid flags plus magical material-derived fluids (FL). */
    public static boolean isMagic(Fluid fluid) {
        if (fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY) return false;
        var entry = GTFluids.entryForFluid(fluid);
        return entry != null
                && (entry.hasFlag(RegisteredFluids.FluidFlags.MAGIC)
                        || FluidVisualPolicy.material(entry).has(MaterialProperty.MAGICAL));
    }

    /** GT6 {@code MultiTileEntityPipeFluid}: {@code applyChemDamage(entity, 2)}. */
    public static final float PIPE_ACID_DAMAGE = 2.0F;
    /** GT6 {@code MultiTileEntityPipeFluid} and {@code MultiTileEntityPipeFluid}:
     *  {@code applyTemperatureDamage(e, T, 2.0F, 10.0F)}. */
    public static final float PIPE_TEMPERATURE_MULTIPLIER = 2.0F;
    /** The damage cap of the same call. */
    public static final float PIPE_TEMPERATURE_CAP = 10.0F;

    private FluidHazards() {}

    /**
     * GT6 {@code FL} {@code FL.acid}: true when the fluid's material is
     * {@code TD.Properties.ACID} ({@code TD}, filled at {@code FL}).
     *
     * <p>Acids are ordinary liquids and gases as far as the state machine is concerned, so this is
     * independent of {@link #isGas}: hydrogen chloride and hydrogen fluoride are both
     * ({@code MT}), which is exactly why GT6 checks the two separately.
     */
    public static boolean isAcid(Fluid fluid) {
        RegisteredFluids.FluidEntry entry = GTFluids.entryForFluid(fluid);
        return entry != null && isAcid(entry);
    }

    /**
     * Declared GT gas state takes precedence. Unknown nonempty fluids fall back to the native
     * lighter-than-air flag, which is an approximation of the original independent gas predicate.
     * Empty fluid is excluded because its native type can report lighter than air.
     */
    public static boolean isGas(Fluid fluid) {
        if (fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY) return false;
        RegisteredFluids.FluidEntry entry = GTFluids.entryForFluid(fluid);
        return entry != null ? entry.gas() : isNativeGas(fluid);
    }

    /**
     * GT6 {@code FL} {@code FL.lighter}: the registered density is below air's.
     *
     * <p>Strictly {@code density < 0} in {@code FluidType} units; the native
     * {@code FluidType.isLighterThanAir()} uses {@code <= 0}, which would also call the three
     * density-0 air fluids lighter than air. Air itself is the reference and must not rise.
     */
    public static boolean isLighterThanAir(Fluid fluid) {
        if (fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY) return false;
        RegisteredFluids.FluidEntry entry = GTFluids.entryForFluid(fluid);
        return entry != null ? FluidPhysicalProperties.density(entry) < 0 : FluidCompat.density(fluid) < 0;
    }

    /**
     * GT6 {@code FL} {@code FL.plasma}: the fluid was created with {@code STATE_PLASMA}
     * ({@code FL}), which the port carries as {@link RegisteredFluids.FluidFlags#PLASMA}.
     */
    public static boolean isPlasma(Fluid fluid) {
        RegisteredFluids.FluidEntry entry = GTFluids.entryForFluid(fluid);
        return entry != null && entry.hasFlag(RegisteredFluids.FluidFlags.PLASMA);
    }

    private static boolean isNativeGas(Fluid fluid) {
        return fluid != null
                && fluid != net.minecraft.world.level.material.Fluids.EMPTY
                && FluidCompat.isLighterThanAir(fluid);
    }

    /** GT6 {@code FL.powerconducting}: fluids carrying {@link RegisteredFluids.FluidFlags#POWER_CONDUCTING}. */
    public static boolean isPowerConducting(Fluid fluid) {
        RegisteredFluids.FluidEntry entry = GTFluids.entryForFluid(fluid);
        return entry != null && entry.hasFlag(RegisteredFluids.FluidFlags.POWER_CONDUCTING);
    }

    /**
     * GT6 {@code FL.temperature}: registered GT6 temperature, only falling back to a native
     * {@code FluidStack} query when the fluid is not in {@link GTFluids}.
     */
    public static long temperature(@Nullable FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return 0L;
        RegisteredFluids.FluidEntry entry = GTFluids.entryForFluid(fluid.fluid());
        return entry == null ? FluidCompat.temperature(fluid) : entry.temperature();
    }

    /** GT6 {@code FL.temperature}: registered GT6 temperature, falling back to the loader FluidType value. */
    public static long temperature(Fluid fluid, long fallbackTemperature) {
        RegisteredFluids.FluidEntry entry = GTFluids.entryForFluid(fluid);
        return entry == null ? fallbackTemperature : entry.temperature();
    }

    /** Whether any of the fluid's independent physical hazards exceeds the vessel's protection. */
    public static boolean hasUnprotectedPhysicalHazard(Fluid fluid, Set<FluidHazard> protections) {
        RegisteredFluids.FluidEntry entry = GTFluids.entryForFluid(fluid);
        if (entry == null) {
            return !protections.contains(GAS) && isNativeGas(fluid);
        }
        return !protections.contains(PLASMA) && entry.hasFlag(RegisteredFluids.FluidFlags.PLASMA)
                || !protections.contains(ACID) && isAcid(entry)
                || !protections.contains(GAS) && entry.gas();
    }

    /** Whether any physical or magical hazard of {@code fluid} exceeds the vessel's protection set. */
    public static boolean hasUnprotectedHazard(Fluid fluid, Set<FluidHazard> protections) {
        return hasUnprotectedPhysicalHazard(fluid, protections) || (!protections.contains(MAGIC) && isMagic(fluid));
    }

    /**
     * GT6 {@code TileEntityBase08Barrel#fill} handheld {@code IFluidContainerItem} acceptance
     * policy. Placed barrels accept incompatible fluids and resolve hazards on their server tick.
     */
    public static boolean acceptsTankFluid(gregtech.engine.machine.TankSpec spec, Fluid fluid, long fluidTemperature) {
        if (fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY) return false;
        if (fluidTemperature >= spec.maxTemperature()) return false;
        if (isPowerConducting(fluid)) return false;
        if (spec.simpleOnly() && !isSimple(fluid)) return false;
        return !hasUnprotectedHazard(fluid, spec.protections());
    }

    public enum PipeFailure {
        MAGIC,
        ACID,
        OVERHEAT
    }

    /** A fatal incompatibility stops the transfer, rather than charging a larger leak. */
    public static @Nullable PipeFailure pipeFailure(Fluid fluid, long kelvin, PipeSpec spec) {
        if (!spec.protections().contains(MAGIC) && isMagic(fluid)) return PipeFailure.MAGIC;
        if (!spec.protections().contains(ACID) && isAcid(fluid)) return PipeFailure.ACID;
        return kelvin > spec.maxTemperature() ? PipeFailure.OVERHEAT : null;
    }

    /** The two non-destructive losses stack once per flowing channel. */
    public static int pipeLeakage(Fluid fluid, Set<FluidHazard> protections) {
        int gas = !protections.contains(GAS) && isGas(fluid) ? 8 : 0;
        int plasma = !protections.contains(PLASMA) && isPlasma(fluid) ? 64 : 0;
        return gas + plasma;
    }

    /**
     * The acid half of the table, against an already-resolved entry so the callers above share one
     * lookup. {@link FluidVisualPolicy#material} is the port's canonical "which material is this
     * fluid?" resolution ({@code materialKey}, then {@code boundMaterial}, then the name prefix), and
     * an unknown material resolves to {@code MaterialSentinels.INVALID} rather than {@code null}.
     */
    private static boolean isAcid(RegisteredFluids.FluidEntry entry) {
        GTMaterial material = FluidVisualPolicy.material(entry);
        return material.isValid() && material.has(MaterialProperty.ACID);
    }
}
