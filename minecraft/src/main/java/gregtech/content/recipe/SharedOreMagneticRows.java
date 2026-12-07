package gregtech.content.recipe;

import static gregtech.content.recipe.SourceOreMagneticRules.*;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTBlocks;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import java.util.*;
import net.minecraft.world.item.ItemStack;

/** Original Ores magnetic separator rows resolved from live material properties and item registrations. */
public final class SharedOreMagneticRows {
    private SharedOreMagneticRows() {}

    private static final Set<Recipe> OWNED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static List<GTMaterial> materials = List.of();
    private static boolean initialized;

    public static Set<Recipe> owned() {
        Set<Recipe> out = Collections.newSetFromMap(new IdentityHashMap<>());
        out.addAll(OWNED);
        return Collections.unmodifiableSet(out);
    }

    public static void initialize() {
        if (initialized) throw new IllegalStateException("Magnetic rows initialized twice");
        initialized = true;
        Set<GTMaterial> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        var list = new ArrayList<GTMaterial>();
        for (var m : GTMaterialRegistry.allMaterials()) {
            GTMaterial resolved = m.resolve();
            if (seen.add(resolved)) list.add(resolved);
        }
        materials = List.copyOf(list);
        rebuild();
    }

    private static void clearOwned() {
        OWNED.forEach(MachineRecipeMaps.MagneticSeparator::unlink);
        OWNED.clear();
    }

    public static void clear() {
        clearOwned();
    }

    public static void rebuild() {
        if (!initialized) return;
        var planned = definitions(materials);
        clearOwned();
        try {
            for (var definition : planned) {
                var row = definition.admit();
                if (row != null) OWNED.add(row);
            }
        } catch (RuntimeException | Error failure) {
            clear();
            throw failure;
        }
    }

    record Definition(
            boolean optimize, ItemStack input, ItemStack[] outputs, long[] chances, long duration, long power) {
        Recipe admit() {
            return MachineRecipeMaps.MagneticSeparator.register(RecipeBuilder.of(power, duration)
                    .optimize(optimize)
                    .itemInputs(input)
                    .itemOutputs(outputs)
                    .chances(chances));
        }
    }

    static List<Definition> definitions(Collection<GTMaterial> selected) {
        var out = new ArrayList<Definition>();
        for (var material : selected) {
            GTMaterial m = material.resolve();
            generic(m, out);
            for (var row : blockRows()) {
                if (row.input().equals(m.getName())) physical(m, row, out);
            }
        }
        return List.copyOf(out);
    }

    private static void generic(GTMaterial m, List<Definition> out) {
        ItemStack dust = SharedOreWashingRows.directForm(MaterialPrefix.dust, m, 1);
        ItemStack whole = SharedOreWashingRows.directForm(MaterialPrefix.crushedPurified, m, 1);
        ItemStack tiny = SharedOreWashingRows.directForm(MaterialPrefix.crushedPurifiedTiny, m, 1);
        if (!eligible(
                m.isValid(),
                m.has(MaterialProperty.ANTIMATTER),
                "Bedrock".equals(m.getName()),
                !dust.isEmpty(),
                !whole.isEmpty(),
                !tiny.isEmpty())) return;
        List<GTMaterial> selected = byproducts(m, magneticCandidates(m));
        if (selected.isEmpty()) return;
        for (Size size : Size.values()) {
            ItemStack main = refinedForm(size, m, 1);
            var outputs = new ItemStack[6];
            outputs[0] = main;
            for (int index = 0; index < 5; index++) {
                outputs[index + 1] = refinedForm(Size.TINY, selected.get(index).resolve(), size.byproductCount());
            }
            out.add(new Definition(
                    OPTIMIZE,
                    (size == Size.WHOLE ? whole : tiny).copy(),
                    outputs,
                    CHANCES.stream().mapToLong(Long::longValue).toArray(),
                    size.ticks(),
                    POWER));
        }
    }

    private static List<GTMaterial> magneticCandidates(GTMaterial material) {
        var out = new ArrayList<GTMaterial>();
        boolean magnetic = material.resolve().has(MaterialProperty.MAGNETIC);
        for (var byproduct : material.getByProducts()) {
            if (byproduct != null && byproduct.isValid()) {
                GTMaterial resolved = byproduct.resolve();
                if (resolved.has(MaterialProperty.MAGNETIC) != magnetic) out.add(resolved);
            }
        }
        return out;
    }

    private static ItemStack refinedForm(Size size, GTMaterial material, int count) {
        MaterialPrefix prefix = refinedPrefix(
                size, p -> !SharedOreWashingRows.outputForm(p, material, count).isEmpty());
        return prefix == null ? ItemStack.EMPTY : SharedOreWashingRows.outputForm(prefix, material, count);
    }

    private static void physical(GTMaterial m, BlockRow row, List<Definition> out) {
        ItemStack input = GTBlocks.getStack(BlockMaterialPrefix.blockDust, m);
        if (input.isEmpty()) return;
        input.setCount(row.inputCount());
        var outputs = new ItemStack[row.outputs().size()];
        for (int index = 0; index < outputs.length; index++) {
            var def = row.outputs().get(index);
            GTMaterial material = GTMaterialRegistry.get(def.material());
            outputs[index] = SharedOreWashingRows.directForm(def.prefix(), material, def.count());
        }
        out.add(new Definition(
                row.optimize(),
                input,
                outputs,
                row.chances().stream().mapToLong(Long::longValue).toArray(),
                row.ticks(),
                row.power()));
    }
}
