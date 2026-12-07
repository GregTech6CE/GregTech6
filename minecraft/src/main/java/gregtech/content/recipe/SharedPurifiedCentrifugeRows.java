package gregtech.content.recipe;

import static gregtech.content.recipe.SourcePurifiedCentrifugePlan.*;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.MaterialFluidUnits;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.UnitConversion;
import java.util.*;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

/** Shared purified Centrifuge producer resolved from live material registrations and ambient fluid bindings. */
public final class SharedPurifiedCentrifugeRows {
    private SharedPurifiedCentrifugeRows() {}

    private static final Set<Recipe> OWNED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static List<GTMaterial> materials = List.of();
    private static boolean initialized;

    public static Set<Recipe> owned() {
        var out = Collections.newSetFromMap(new IdentityHashMap<Recipe, Boolean>());
        out.addAll(OWNED);
        return Collections.unmodifiableSet(out);
    }

    public static void initialize() {
        if (initialized) throw new IllegalStateException("Centrifuge initialized twice");
        initialized = true;
        var seen = Collections.newSetFromMap(new IdentityHashMap<GTMaterial, Boolean>());
        var list = new ArrayList<GTMaterial>();
        for (var m : GTMaterialRegistry.allMaterials()) {
            GTMaterial resolved = m.resolve();
            if (seen.add(resolved)) list.add(resolved);
        }
        materials = List.copyOf(list);
        rebuild();
    }

    public static void clear() {
        MachineRecipeMaps.Centrifuge.removeAll(OWNED);
        OWNED.clear();
    }

    public static void rebuild() {
        if (!initialized) return;
        var definitions = new ArrayList<RecipeBuilder>();
        long[] chances = CHANCES.stream().mapToLong(Long::longValue).toArray();
        for (var m : materials) {
            if (m.getToolQuality() < 0 || m.getToolQuality() > 15) continue;
            ItemStack dust = SharedOreWashingRows.directForm(MaterialPrefix.dust, m, 1);
            ItemStack whole = SharedOreWashingRows.directForm(MaterialPrefix.crushedPurified, m, 1);
            ItemStack tiny = SharedOreWashingRows.directForm(MaterialPrefix.crushedPurifiedTiny, m, 1);
            if (!eligible(
                    m.isValid(),
                    m.has(MaterialProperty.ANTIMATTER),
                    "Bedrock".equals(m.getName()),
                    !dust.isEmpty(),
                    !whole.isEmpty(),
                    !tiny.isEmpty())) continue;

            List<GTMaterial> chosen = byproducts(
                    m, m.getByProducts().stream().map(GTMaterial::resolve).toList());
            var baseFluids = new FluidStack[3];
            for (int index = 0; index < 3; index++) {
                baseFluids[index] = ambientFluid(chosen.get(index), GTValues.U / 72);
            }
            for (int scale : new int[] {9, 1}) {
                var outputs = new ItemStack[4];
                outputs[0] = centrifugeItem(m, scale);
                var fluids = new ArrayList<FluidStack>(3);
                for (int index = 0; index < 3; index++) {
                    FluidStack base = baseFluids[index];
                    if (!base.isEmpty()) {
                        FluidStack scaled = base.copy();
                        scaled.setAmount(Math.multiplyExact(base.getAmount(), scale));
                        fluids.add(scaled);
                        outputs[index + 1] = ItemStack.EMPTY;
                    } else {
                        outputs[index + 1] = centrifugeItem(chosen.get(index), scale);
                    }
                }
                definitions.add(RecipeBuilder.of(POWER, duration(scale, m.getToolQuality()))
                        .optimize(false)
                        .itemInputs((scale == 9 ? whole : tiny).copy())
                        .itemOutputs(outputs)
                        .fluidOutputs(fluids.toArray(FluidStack[]::new))
                        .chances(chances));
            }
        }
        clear();
        try {
            for (var builder : definitions) {
                Recipe row = MachineRecipeMaps.Centrifuge.register(builder);
                if (row != null) OWNED.add(row);
            }
        } catch (RuntimeException | Error failure) {
            clear();
            throw failure;
        }
    }

    static FluidStack ambientFluid(GTMaterial material, long sourceAmount) {
        if (material == null || !material.isValid()) return FluidStack.EMPTY;
        GTMaterial resolved = material.resolve();
        if (resolved.getBoilingPoint() < resolved.getMeltingPoint() || resolved.getMeltingPoint() < 0) {
            return FluidStack.EMPTY;
        }
        if (resolved.getMeltingPoint() > AMBIENT_K) return FluidStack.EMPTY;
        String phase = AMBIENT_K >= resolved.getBoilingPoint() ? "gas" : "liquid";
        var unit = MaterialFluidUnits.explicit(resolved, phase).orElse(null);
        if (unit == null) return FluidStack.EMPTY;
        int mb = sourceAmount == GTValues.U / 72
                ? tinyFluid(unit.referenceUnits(), unit.referenceMillibuckets())
                : UnitConversion.fluidAmount(
                        unit.referenceUnits(), unit.referenceMillibuckets(), sourceAmount, true);
        if (mb <= 0) return FluidStack.EMPTY;
        FluidStack stack = GTFluids.stack(unit.fluidField(), mb);
        return stack == null || stack.isEmpty() ? FluidStack.EMPTY : stack;
    }

    private static ItemStack centrifugeItem(GTMaterial material, int count) {
        ItemStack refined = SharedOreWashingRows.directForm(MaterialPrefix.crushedCentrifugedTiny, material, count);
        return !refined.isEmpty() ? refined : SharedOreWashingRows.directForm(MaterialPrefix.dustTiny, material, count);
    }
}
