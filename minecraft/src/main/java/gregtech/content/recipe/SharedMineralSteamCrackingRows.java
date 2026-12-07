package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.MaterialFluidUnits;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.UnitConversion;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

/** Mineral wax cracking from original Loader_Recipes_Ores resolved from live material forms and fluid bindings. */
public final class SharedMineralSteamCrackingRows {
    private static final Set<Recipe> OWNED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final List<String> WAX_NAMES = List.of("Wax", "WaxBee", "WaxParaffin", "WaxPlant");
    private static boolean initialized;

    private SharedMineralSteamCrackingRows() {}

    public static Set<Recipe> owned() {
        var copy = Collections.newSetFromMap(new IdentityHashMap<Recipe, Boolean>());
        copy.addAll(OWNED);
        return Collections.unmodifiableSet(copy);
    }

    public static void initialize() {
        if (initialized) throw new IllegalStateException("Mineral steam cracking initialized twice");
        initialized = true;
        rebuild();
    }

    public static void clear() {
        MachineRecipeMaps.SteamCracking.removeAll(OWNED);
        OWNED.clear();
    }

    public static void rebuild() {
        if (!initialized) return;
        var definitions = new ArrayList<Recipe>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<GTMaterial, Boolean>());
        var waxes = resolveWaxes();
        for (GTMaterial alias : GTMaterialRegistry.allMaterials()) {
            GTMaterial material = alias.resolve();
            if (!seen.add(material)) continue;
            if (!material.isValid()
                    || material.has(MaterialProperty.ANTIMATTER)
                    || "Bedrock".equals(material.getName())) continue;
            if (SharedOreWashingRows.directForm(MaterialPrefix.dust, material, 1).isEmpty()) continue;
            ItemStack whole = SharedOreWashingRows.directForm(MaterialPrefix.crushedCentrifuged, material, 1);
            ItemStack tiny = SharedOreWashingRows.directForm(MaterialPrefix.crushedCentrifugedTiny, material, 1);
            if (whole.isEmpty() || tiny.isEmpty()) continue;

            var byproducts = new GTMaterial[2];
            var baseFluids = new FluidStack[2];
            for (int index = 0; index < 2; index++) {
                byproducts[index] = index < material.getByProducts().size()
                        ? material.getByProducts().get(index).resolve()
                        : material;
                baseFluids[index] = SharedPurifiedCentrifugeRows.ambientFluid(byproducts[index], GTValues.U / 18);
            }
            for (GTMaterial wax : waxes) {
                for (int scale : new int[] {9, 1}) {
                    FluidStack waxFluid = waxLiquid(wax, scale == 9 ? GTValues.U : GTValues.U / 9);
                    if (waxFluid.isEmpty()) continue;
                    FluidStack steam = GTFluids.stack("Steam", 160 * scale);
                    FluidStack water = GTFluids.stack("Water", scale);
                    if (steam == null || steam.isEmpty() || water == null || water.isEmpty()) continue;
                    ItemStack[] outputs = {
                        SharedOreWashingRows.directForm(MaterialPrefix.dustTiny, material, scale),
                        ItemStack.EMPTY,
                        ItemStack.EMPTY
                    };
                    var fluids = new ArrayList<FluidStack>(3);
                    fluids.add(water);
                    for (int index = 0; index < 2; index++) {
                        FluidStack base = baseFluids[index];
                        if (!base.isEmpty()) {
                            FluidStack scaled = base.copy();
                            scaled.setAmount(Math.multiplyExact(base.getAmount(), scale));
                            fluids.add(scaled);
                        } else {
                            outputs[index + 1] =
                                    SharedOreWashingRows.directForm(MaterialPrefix.dustTiny, byproducts[index], scale);
                        }
                    }
                    // Preserve source output slots and aligned 100/40/40 chances, including absent
                    // dust slots and repeated byproducts. Fluid outputs are not chance-rolled.
                    definitions.add(new Recipe(
                            new ItemStack[] {(scale == 9 ? whole : tiny).copy()},
                            outputs,
                            new long[] {10000, 4000, 4000},
                            new FluidStack[] {steam, waxFluid},
                            fluids.toArray(FluidStack[]::new),
                            16L * scale,
                            16,
                            0));
                }
            }
        }
        clear();
        try {
            for (Recipe definition : definitions) {
                Recipe accepted = MachineRecipeMaps.SteamCracking.addRecipe(definition);
                if (accepted == definition) OWNED.add(accepted);
            }
        } catch (RuntimeException | Error failure) {
            clear();
            throw failure;
        }
    }

    private static List<GTMaterial> resolveWaxes() {
        var values = new ArrayList<GTMaterial>(WAX_NAMES.size());
        for (String name : WAX_NAMES) {
            GTMaterial material = GTMaterialRegistry.get(name);
            if (material != null && material.isValid()) values.add(material.resolve());
        }
        return List.copyOf(values);
    }

    private static FluidStack waxLiquid(GTMaterial wax, long sourceAmount) {
        var unit = MaterialFluidUnits.explicit(wax, "liquid").orElse(null);
        if (unit == null) return FluidStack.EMPTY;
        int mb = UnitConversion.fluidAmount(
                unit.referenceUnits(), unit.referenceMillibuckets(), sourceAmount, true);
        if (mb <= 0) return FluidStack.EMPTY;
        FluidStack stack = GTFluids.stack(unit.fluidField(), mb);
        return stack == null || stack.isEmpty() ? FluidStack.EMPTY : stack;
    }
}
