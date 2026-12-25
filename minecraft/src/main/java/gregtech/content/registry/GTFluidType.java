package gregtech.content.registry;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.content.data.FuelRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.fluid.OriginalFluidDisplayRules;
import gregtech.content.fluid.OriginalFluidDisplayRules.*;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidHazards;
import gregtech.engine.fluid.FluidVisualPolicy;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialPresentation;
import gregtech.engine.material.MaterialStackItemHelper;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

/** Native language/stack adapter for the shared original fluid display rules. */
public final class GTFluidType {
    private GTFluidType() {}

    public static Component describe(RegisteredFluids.FluidEntry entry, String langPath) {
        String key = "fluid_type.gt6ce." + langPath;
        String originalKey = "fluid." + entry.registryName();
        GTMaterial material = FluidVisualPolicy.material(entry);
        Component fallback;
        if (!material.isValid()) {
            fallback = Component.translatableWithFallback(originalKey, entry.registryName());
        } else {
            Component materialName = MaterialPresentation.name(material);
            Component composed = entry.registryName().startsWith("molten.")
                    ? Component.translatable("fluid_type.gt6ce.molten_material", materialName)
                    : materialName;
            fallback = Component.translatableWithFallback(originalKey, "%s", composed);
        }
        return Component.translatableWithFallback(key, "%s", fallback);
    }

    /** Amount is zero for an unbound creative icon; bound recipe/tank stacks retain their amount. */
    public static List<Component> describeTooltip(FluidAmount stack, long amount, boolean advanced) {
        return describeTooltip(stack, amount, -1, advanced);
    }

    /** A GUI tank supplies capacity; recipe icons continue to describe just their amount. */
    public static List<Component> describeTooltip(FluidAmount stack, long amount, long capacity, boolean advanced) {
        return describeTooltip(stack, amount, capacity, advanced, false);
    }

    public static List<Component> describeTooltip(
            FluidAmount stack, long amount, long capacity, boolean advanced, boolean useRegistryId) {
        if (stack == null || stack.isEmpty())
            return List.of(Component.translatable(OriginalFluidDisplayRules.PREFIX + "missing")
                    .withStyle(ChatFormatting.RED));
        var fluid = stack.fluid();
        var id = BuiltInRegistries.FLUID.getKey(fluid);
        var entry = GTFluids.entryForFluid(fluid);
        var material = entry == null ? GTMaterialRegistry.get("NULL") : FluidVisualPolicy.material(entry);
        long flags = entry == null ? 0 : entry.flags();
        String registry = entry == null ? id.toString() : entry.registryName();
        boolean industrial = "lubricant".equals(registry) || "rc lubricant".equals(registry);
        Owner owner = entry != null
                ? Owner.GT6
                : fluid == net.minecraft.world.level.material.Fluids.WATER
                                || fluid == net.minecraft.world.level.material.Fluids.FLOWING_WATER
                                || fluid == net.minecraft.world.level.material.Fluids.LAVA
                                || fluid == net.minecraft.world.level.material.Fluids.FLOWING_LAVA
                        ? Owner.VANILLA
                        : Owner.OTHER;
        String formula = gregtech.GregTechConfig.chemicalFormulas() && material.isValid()
                ? material.getResolvedTooltipChemical()
                : "";
        var physical = new PhysicalProperties(
                FluidCompat.temperature(stack),
                FluidCompat.density(stack),
                FluidCompat.lightLevel(stack),
                FluidCompat.viscosity(stack),
                FluidCompat.isLighterThanAir(fluid));
        boolean gas = GTFluids.isGas(stack);
        var phase = FluidHazards.isPlasma(fluid) ? Phase.PLASMA : gas ? Phase.GAS : Phase.LIQUID;
        boolean castable = material.isValid()
                && !MaterialStackItemHelper.mat(MaterialPrefix.ingot, material, 1)
                        .isEmpty();
        var traits =
                new Traits(phase, flags, castable, FluidHazards.isAcid(fluid), FluidHazards.isMagic(fluid), industrial);
        var facts =
                new Facts(useRegistryId ? id.toString() : registry, formula, owner, amount, advanced, physical, traits);
        var fuels = new ArrayList<Fuel>();
        if (!industrial)
            for (var map : FuelRecipeMaps.FUEL_MAP_LIST) {
                var recipes = map.recipesForFluid(stack);
                BigInteger maximum = BigInteger.ZERO;
                for (var recipe : recipes) {
                    if (!recipe.enabled || recipe.fluidInputs.length == 0 || recipe.fluidInputs[0] == null) continue;
                    maximum = maximum.max(OriginalFluidDisplayRules.fuelPower(
                            recipe.energyPerTick, recipe.durationTicks, recipe.fluidInputs[0].amountInt()));
                }
                if (maximum.signum() > 0) fuels.add(new Fuel(map.internalName, maximum));
            }
        var result = new ArrayList<Component>();
        for (var line : OriginalFluidDisplayRules.describe(facts, fuels)) {
            var rendered = Component.empty();
            for (var part : line.parts()) {
                if (capacity >= 0 && (OriginalFluidDisplayRules.PREFIX + "amount").equals(part.key())) {
                    rendered.append(gregtech.engine.fluid.FluidUnits.text(
                                    "gui.gt6ce.fluid.amount_capacity",
                                    amount,
                                    capacity == Long.MAX_VALUE ? "∞" : capacity)
                            .withStyle(ChatFormatting.valueOf(part.color().name())));
                    continue;
                }
                var text = part.key() == null
                        ? Component.literal((String) part.arguments().get(0))
                        : gregtech.engine.fluid.FluidUnits.text(
                                part.key(), part.arguments().toArray());
                if (part.color() != Color.DEFAULT)
                    text.withStyle(ChatFormatting.valueOf(part.color().name()));
                rendered.append(text);
            }
            result.add(rendered);
        }
        return result;
    }
}
