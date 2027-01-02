package gregtech.engine.machine.crucible;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.GregTechConstants;
import gregtech.content.data.generated.MaterialProcessingTargets;
import gregtech.content.material.Materials;
import gregtech.content.recipe.generated.GTMaterialFields;
import gregtech.engine.material.GTMaterialRegistry;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/** Material phase/admission rules from saltnya and original GT6 (Gregorius Techneticies,
 * GregTech-6 Team, LGPL-3.0-or-later).
 * World removal, sound, inventory and temperature storage stay on the platform.
 */
public final class CrucibleProcess {
    private CrucibleProcess() {}

    public record Vapor(GTMaterial material, long amount) {}

    public record PhaseResult(int fizzCount, List<Vapor> vapors, boolean acidDestroyedHull, long explosiveAmount) {
        public PhaseResult {
            vapors = List.copyOf(vapors);
        }

        public int vaporizedStacks() {
            return vapors.size();
        }
    }

    /** Run before the thermal step, preserving the original conversion/reaction order. */
    public static PhaseResult process(List<CrucibleMaterialStack> content, ThermalState thermal, boolean acidProof) {
        long temperature = thermal.temperatureK();
        int fizzCount = 0;
        List<Vapor> vapors = new ArrayList<>();
        // GT6 alloys before discarding gases, so injected air can react with wrought iron.
        CrucibleReactions.react(content, temperature);
        List<CrucibleMaterialStack> pending = new ArrayList<>();
        for (int i = 0; i < content.size(); i++) {
            CrucibleMaterialStack stack = content.get(i);
            if (stack == null
                    || stack.material == Materials.Invalid
                    || stack.material == Materials.Air
                    || stack.amount <= 0) {
                content.remove(i--);
                continue;
            }
            GTMaterial material = stack.material;
            // The source's low-density branch fizzes but has no gas, fire or explosion effects.
            if (isLowDensityGas(material)) {
                content.remove(i--);
                fizzCount++;
                continue;
            }
            if (vaporizesOrBurns(material, temperature)) {
                content.remove(i--);
                fizzCount++;
                vapors.add(new Vapor(material, stack.amount));
                if (material.has(MaterialProperty.EXPLOSIVE)) {
                    content.clear();
                    return new PhaseResult(fizzCount, vapors, false, stack.amount);
                }
                continue;
            }
            if (dissolvesCrucible(material, acidProof)) {
                content.clear();
                return new PhaseResult(fizzCount + 1, vapors, true, 0);
            }
            // Self-target yields (e.g. rubber) apply on melting, not on every change of contents.
            boolean molten = temperature >= material.getMeltingPoint();
            if (molten
                    && thermal.previousTemperatureK() >= material.getMeltingPoint()
                    && material.getTargetSmeltingMaterial().resolve() == material) continue;
            // Also normalize old saves whose contents already cooled without changing material.
            var converted = phaseTarget(stack, molten);
            if (converted != null) {
                content.remove(i--);
                converted.addToList(pending);
            }
        }
        for (CrucibleMaterialStack stack : pending) stack.addToList(content);
        return new PhaseResult(fizzCount, vapors, false, 0);
    }

    /**
     * Whether a queued solid item must unpack into {@code content} at {@code temperature}
     * because a component reached its melting point or triggered a phase/hazard threshold.
     */
    public static boolean shouldUnpackDirectly(List<CrucibleMaterialStack> parts, long temperature, boolean acidProof) {
        for (CrucibleMaterialStack part : parts) {
            if (part == null || part.material == null || !part.material.isValid() || part.amount <= 0) continue;
            GTMaterial material = part.material.resolve();
            if (temperature >= material.getMeltingPoint()
                    || isLowDensityGas(material)
                    || vaporizesOrBurns(material, temperature)
                    || dissolvesCrucible(material, acidProof)) return true;
        }
        return false;
    }

    private static boolean isLowDensityGas(GTMaterial material) {
        return material.getDensity() <= 0.0012F;
    }

    private static boolean vaporizesOrBurns(GTMaterial material, long temperature) {
        return temperature >= material.getBoilingPoint()
                || (temperature > GregTechConstants.C + 40
                        && material.has(MaterialProperty.FLAMMABLE)
                        && !material.hasAny(MaterialProperty.UNBURNABLE, MaterialProperty.MELTING));
    }

    private static boolean dissolvesCrucible(GTMaterial material, boolean acidProof) {
        return !acidProof && material.has(MaterialProperty.ACID);
    }

    /** Whether any component of a queued solid item has reached its melting point at {@code temperature}. */
    public static boolean hasMeltedComponent(List<CrucibleMaterialStack> parts, long temperature) {
        for (CrucibleMaterialStack part : parts) {
            if (part == null || part.material == null || !part.material.isValid() || part.amount <= 0) continue;
            if (temperature >= part.material.resolve().getMeltingPoint()) return true;
        }
        return false;
    }

    /**
     * Unpacks an already-in-crucible solid into {@code content} at the crucible's current temperature
     * without remixing temperature. Settles existing content before syncing {@code previousTemperatureK}
     * so self-target smelting yields apply once.
     */
    public static ThermalState unpackSolid(
            List<CrucibleMaterialStack> content, List<CrucibleMaterialStack> parts, ThermalState thermal) {
        long temperature = thermal.temperatureK();
        List<CrucibleMaterialStack> merged = new ArrayList<>();
        for (CrucibleMaterialStack stack : content) {
            if (stack == null || stack.amount <= 0) continue;
            var converted = selfMelt(stack, thermal, temperature);
            (converted == null ? stack : converted).addToList(merged);
        }
        for (CrucibleMaterialStack part : parts) {
            if (part == null || part.material == null || !part.material.isValid() || part.amount <= 0) continue;
            var converted = temperature >= part.material.resolve().getMeltingPoint() ? phaseTarget(part, true) : null;
            (converted == null ? part : converted).addToList(merged);
        }
        content.clear();
        content.addAll(merged);
        return new ThermalState(temperature, temperature, thermal.energyHU(), thermal.cooldownTicks());
    }

    /** Make the yield visible to molds and pipes as soon as the charge reaches its melting point. */
    public static ThermalState settleHeating(List<CrucibleMaterialStack> content, ThermalState thermal) {
        if (thermal.temperatureK() <= thermal.previousTemperatureK()) return thermal;
        boolean changed = false;
        for (int i = 0; i < content.size(); i++) {
            var converted = selfMelt(content.get(i), thermal, thermal.temperatureK());
            if (converted == null) continue;
            if (converted.amount == 0) content.remove(i--);
            else content.set(i, converted);
            changed = true;
        }
        return changed
                ? new ThermalState(
                        thermal.temperatureK(), thermal.temperatureK(), thermal.energyHU(), thermal.cooldownTicks())
                : thermal;
    }

    private static CrucibleMaterialStack selfMelt(CrucibleMaterialStack stack, ThermalState thermal, long mixed) {
        GTMaterial material = stack.material;
        long melting = material.getMeltingPoint();
        // The heat step and the subsequent mix can cross the threshold in opposite directions.
        boolean melted =
                thermal.temperatureK() >= melting ? thermal.previousTemperatureK() < melting : mixed >= melting;
        return melted && material.getTargetSmeltingMaterial().resolve() == material ? phaseTarget(stack, true) : null;
    }

    /** Returns the mixed thermal state, or null on rejection without changing content. */
    public static ThermalState admit(
            List<CrucibleMaterialStack> content,
            List<CrucibleMaterialStack> incoming,
            long capacity,
            double hullMassKg,
            ThermalState thermal,
            long incomingTemperature) {
        if (incoming.isEmpty()) return null;
        long existing = 0, added = 0;
        try {
            for (CrucibleMaterialStack stack : content) {
                if (stack == null || stack.amount < 0) return null;
                existing = Math.addExact(existing, stack.amount);
            }
            for (CrucibleMaterialStack stack : incoming) {
                if (stack == null || stack.material == null || !stack.material.isValid() || stack.amount <= 0)
                    return null;
                added = Math.addExact(added, stack.amount);
            }
            if (Math.addExact(existing, added) > capacity) return null;
            long mixed = ThermalStep.mixTemperature(
                    thermal.temperatureK(),
                    incomingTemperature,
                    hullMassKg + CrucibleMaterialStack.weight(content),
                    CrucibleMaterialStack.weight(incoming));
            // A heat step can cross the melting point just before the next feed arrives.
            // Settle the old charge separately so it cannot re-melt already converted feed.
            List<CrucibleMaterialStack> merged = new ArrayList<>();
            for (CrucibleMaterialStack stack : content) {
                var converted = selfMelt(stack, thermal, mixed);
                (converted == null ? stack : converted).addToList(merged);
            }
            for (CrucibleMaterialStack stack : incoming) {
                long melting = stack.material.getMeltingPoint();
                var converted = mixed >= melting && incomingTemperature < melting
                        ? phaseTarget(stack, true)
                        : mixed < melting && incomingTemperature >= melting ? phaseTarget(stack, false) : null;
                (converted == null ? stack : converted).addToList(merged);
            }
            content.clear();
            content.addAll(merged);
            return new ThermalState(mixed, mixed, thermal.energyHU(), thermal.cooldownTicks());
        } catch (IllegalArgumentException | ArithmeticException invalidInput) {
            return null;
        }
    }

    /** Resolve the original processing table without introducing platform-specific phase recipes. */
    private static CrucibleMaterialStack phaseTarget(CrucibleMaterialStack stack, boolean molten) {
        GTMaterial material = stack.material.resolve();
        GTMaterial target;
        long amount;
        if (molten) {
            target = material.getTargetSmeltingMaterial().resolve();
            amount = material.getTargetSmeltingAmount();
        } else {
            String[] row = MaterialProcessingTargets.of(material.getName(), "Solidifying");
            if (row == null) return null;
            String name = row[0].isEmpty() ? material.getName() : GTMaterialFields.materialOf(row[0]);
            if (name == null) return null;
            target = GTMaterialRegistry.get(name).resolve();
            amount = Long.parseLong(row[1]);
        }
        if (!target.isValid() || amount <= 0 || (target == material && amount == GTValues.U)) return null;
        return CrucibleMaterialStack.of(
                target,
                BigInteger.valueOf(stack.amount)
                        .multiply(BigInteger.valueOf(amount))
                        .divide(BigInteger.valueOf(GTValues.U))
                        .longValueExact());
    }
}
