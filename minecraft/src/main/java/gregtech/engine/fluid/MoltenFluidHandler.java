package gregtech.engine.fluid;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.registry.GTFluids;
import gregtech.engine.material.GTMaterialRegistry;

/** Actual crucible fluid capability: catalog identity, Kelvin and exact GT-unit transfer. */
public final class MoltenFluidHandler implements GTFluidHandler {
    private final MoltenMaterialStorage storage;

    public MoltenFluidHandler(MoltenMaterialStorage storage) {
        this.storage = storage;
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public int getTankCapacity(int tank) {
        if (tank != 0) return 0;
        var displayed = getFluidInTank(0);
        return reportedCapacity(storage.getMoltenCapacityUnits(), material(displayed), displayed);
    }
    /** Empty tanks keep the legacy 144 scale; filled tanks use their displayed phase's dimension.
     * Preserve overfull saved U without reporting an amount larger than capacity.
     */
    public static int reportedCapacity(long units, GTMaterial material, FluidAmount displayed) {
        int rated = MoltenFluidPlans.millibuckets(units, ratio(material, displayed));
        return displayed == null || displayed.isEmpty() ? rated : Math.max(rated, displayed.amountInt());
    }

    public static GTMaterial material(FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return null;
        if (fluid.fluid() == net.minecraft.world.level.material.Fluids.WATER
                || fluid.fluid() == net.minecraft.world.level.material.Fluids.FLOWING_WATER)
            return GTMaterialRegistry.get("Water");
        if (fluid.fluid() == net.minecraft.world.level.material.Fluids.LAVA
                || fluid.fluid() == net.minecraft.world.level.material.Fluids.FLOWING_LAVA)
            return GTMaterialRegistry.get("Lava");
        var entry = GTFluids.entryForFluid(fluid.fluid());
        if (!isMoltenPhase(entry) && !isOrdinaryLiquidPhase(entry)) return null;
        String key = entry.materialKey() != null
                ? entry.materialKey()
                : RegisteredFluids.boundMaterial(entry.registryName());
        if (key == null) key = entry.registryName().replaceFirst("^(molten[._]|liquid[._])", "");
        GTMaterial material = GTMaterialRegistry.get(key).resolve();
        return material.isValid() ? material : null;
    }

    private static boolean isMoltenPhase(RegisteredFluids.FluidEntry entry) {
        return entry != null
                && (entry.textureMode() == RegisteredFluids.FluidTextureMode.GENERIC_MOLTEN
                        || RegisteredFluids.isMoltenFactoryDefinition(entry));
    }

    /**
     * A metal that is liquid at room temperature (mercury) has an ordinary liquid entry instead of a
     * molten one. GT6 keeps one fluid for such a material, so the liquid is the crucible content.
     */
    private static boolean isOrdinaryLiquidPhase(RegisteredFluids.FluidEntry entry) {
        if (entry == null || entry.materialKey() == null) return false;
        GTMaterial material = GTMaterialRegistry.get(entry.materialKey()).resolve();
        if (!material.isValid() || !material.has(MaterialProperty.LIQUID) || !material.has(MaterialProperty.METAL))
            return false;
        var liquid = RegisteredFluids.get("GenLiquid_" + material.getName());
        return liquid != null && liquid.registryName().equals(entry.registryName());
    }

    public static MoltenMaterialUnits.Ratio ratio(GTMaterial material, FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return MoltenMaterialUnits.STANDARD;
        if (fluid.fluid() == net.minecraft.world.level.material.Fluids.WATER
                || fluid.fluid() == net.minecraft.world.level.material.Fluids.FLOWING_WATER)
            return MoltenMaterialUnits.BUCKET;
        if (fluid.fluid() == net.minecraft.world.level.material.Fluids.LAVA
                || fluid.fluid() == net.minecraft.world.level.material.Fluids.FLOWING_LAVA)
            return MoltenMaterialUnits.LAVA;
        var entry = GTFluids.entryForFluid(fluid.fluid());
        if (entry == null
                || material(fluid) != material
                || entry.textureMode() != RegisteredFluids.FluidTextureMode.GENERIC_MOLTEN)
            return MoltenMaterialUnits.STANDARD;
        return MoltenMaterialUnits.ratio(material);
    }

    private static FluidAmount fluid(GTMaterial material, int amount) {
        if (material.resolve() == GTMaterialRegistry.get("Water"))
            return FluidAmount.of(net.minecraft.world.level.material.Fluids.WATER, amount);
        if (material.resolve() == GTMaterialRegistry.get("Lava"))
            return FluidAmount.of(net.minecraft.world.level.material.Fluids.LAVA, amount);
        if (MoltenMaterialUnits.ratio(material).equals(MoltenMaterialUnits.ALUMINA)) {
            var primary = GTFluids.amount("GenMolten_Alumina", amount);
            if (!primary.isEmpty()) return primary;
        }
        if (MoltenMaterialUnits.ratio(material).equals(MoltenMaterialUnits.PLASTIC)) {
            var primary = GTFluids.amount("Plastic", amount);
            if (!primary.isEmpty()) return primary;
        }
        // The original molten salts and room-temperature liquid metals use these established liquid IDs.
        String liquidField = "GenLiquid_" + material.getName();
        var liquidEntry = RegisteredFluids.get(liquidField);
        if (liquidEntry != null
                && (RegisteredFluids.isMoltenFactoryDefinition(liquidEntry) || isOrdinaryLiquidPhase(liquidEntry))) {
            var primary = GTFluids.amount(liquidField, amount);
            if (material(primary) == material.resolve()) return primary;
        }
        for (var entry : RegisteredFluids.all().entrySet()) {
            var definition = entry.getValue();
            if (!isMoltenPhase(definition)) continue;
            var stack = GTFluids.amount(entry.getKey(), amount);
            if (stack != null && !stack.isEmpty() && material(stack) == material.resolve()) return stack;
        }
        return FluidAmount.EMPTY;
    }
    /** The material's canonical molten phase, or empty when the catalog has none. */
    public static FluidAmount moltenFluid(GTMaterial material, int amount) {
        return fluid(material, amount);
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount fluid) {
        return tank == 0 && material(fluid) != null;
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        return tank == 0 ? drain(Integer.MAX_VALUE, FluidAction.SIMULATE) : FluidAmount.EMPTY;
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        var material = material(resource);
        return material == null
                ? 0
                : storage.fillMoltenMaterial(
                        material,
                        resource.amountInt(),
                        FluidCompat.temperature(resource),
                        action.execute(),
                        ratio(material, resource));
    }

    @Override
    public FluidAmount drain(FluidAmount resource, FluidAction action) {
        var material = material(resource);
        if (material == null) return FluidAmount.EMPTY;
        // A material can have several fluid phases, but it stores no per-stack data.
        FluidAmount phase = FluidAmount.of(resource.fluid(), 1);
        if (!resource.sameFluid(phase)) return FluidAmount.EMPTY;
        return drain(material, phase, resource.amountInt(), action);
    }

    @Override
    public FluidAmount drain(int maxDrain, FluidAction action) {
        if (maxDrain <= 0) return FluidAmount.EMPTY;
        var contents = storage.getContentView().stream()
                .filter(stack -> stack.amount > 0 && storage.getTemperature() >= stack.material.getMeltingPoint())
                .sorted(java.util.Comparator.comparingDouble(stack -> stack.material.getDensity()))
                .toList();
        for (var entry : contents) {
            FluidAmount phase = fluid(entry.material, 1);
            if (phase.isEmpty()) continue;
            FluidAmount result = drain(entry.material, phase, maxDrain, action);
            if (!result.isEmpty()) return result;
        }
        return FluidAmount.EMPTY;
    }

    private FluidAmount drain(GTMaterial material, FluidAmount phase, int requested, FluidAction action) {
        int drained = storage.drainMoltenMaterial(material, requested, action.execute(), ratio(material, phase));
        return drained <= 0 ? FluidAmount.EMPTY : phase.withAmount(drained);
    }
}
