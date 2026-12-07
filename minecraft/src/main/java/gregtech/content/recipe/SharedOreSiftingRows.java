package gregtech.content.recipe;

import static gregtech.api.material.GTValues.U9;
import static gregtech.content.recipe.SourceOreSiftingRules.*;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.util.OM;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Source fixed purified Sifter calls, generic graded-gem sifting, and sediment ore block sifting. */
public final class SharedOreSiftingRows {
    private SharedOreSiftingRows() {}

    private static final Set<Recipe> OWNED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<MaterialPrefix> ICE_EXCLUDED_GRADES =
            Set.of(MaterialPrefix.gemLegendary, MaterialPrefix.gemExquisite, MaterialPrefix.gemFlawless);
    private static List<GTMaterial> materials = List.of();
    private static Map<GTMaterial, ItemStack[]> startupOutputs = Map.of();
    private static boolean initialized;

    public static Set<Recipe> owned() {
        Set<Recipe> out = Collections.newSetFromMap(new IdentityHashMap<>());
        out.addAll(OWNED);
        return Collections.unmodifiableSet(out);
    }

    public static void initialize() {
        if (initialized) throw new IllegalStateException("Sifting rows initialized twice");
        initialized = true;
        Set<GTMaterial> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        var list = new ArrayList<GTMaterial>();
        for (var m : GTMaterialRegistry.allMaterials()) {
            GTMaterial resolved = m.resolve();
            if (seen.add(resolved)) list.add(resolved);
        }
        materials = List.copyOf(list);
        startupOutputs = captureGeneric(materials);
        rebuild();
    }

    private static void clearOwned() {
        OWNED.forEach(MachineRecipeMaps.Sifting::unlink);
        OWNED.clear();
    }

    public static void clear() {
        clearOwned();
    }

    public static void rebuild() {
        if (!initialized) return;
        var planned = definitions(materials, startupOutputs);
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
            boolean optimize,
            ItemStack input,
            ItemStack[] outputs,
            long[] chances,
            long duration,
            long power,
            boolean special,
            Predicate<ItemStack> inputPredicate) {
        Definition(
                boolean optimize,
                ItemStack input,
                ItemStack[] outputs,
                long[] chances,
                long duration,
                long power,
                boolean special) {
            this(optimize, input, outputs, chances, duration, power, special, null);
        }

        Recipe admit() {
            Recipe row = RecipeBuilder.of(power, duration)
                    .optimize(optimize)
                    .itemInputs(input)
                    .itemOutputs(outputs)
                    .chances(chances)
                    .build();
            if (row == null) return null;
            if (inputPredicate != null) row.withSameItemInputPredicate(0, inputPredicate);
            return MachineRecipeMaps.Sifting.addRecipe(row);
        }
    }

    private static Map<GTMaterial, ItemStack[]> captureGeneric(Collection<GTMaterial> selected) {
        var captured = new IdentityHashMap<GTMaterial, ItemStack[]>();
        for (var material : selected) {
            GTMaterial m = material.resolve();
            ItemStack gem = SharedOreWashingRows.directForm(MaterialPrefix.gem, m, 1);
            ItemStack dust = SharedOreWashingRows.directForm(MaterialPrefix.dust, m, 1);
            if (gem.isEmpty() || dust.isEmpty()) continue;
            var outputs = new ItemStack[genericOutputs().size()];
            for (int index = 0; index < outputs.length; index++) {
                var rule = genericOutputs().get(index);
                if (rule.fallbackGemCount() > 0) {
                    outputs[index] = gradeOrGem(rule.prefix(), m, rule.count(), gem, rule.fallbackGemCount());
                } else {
                    outputs[index] = (rule.prefix() == MaterialPrefix.gem ? gem : dust).copy();
                }
            }
            captured.put(m, outputs);
        }
        return Collections.unmodifiableMap(captured);
    }

    private static ItemStack gradeOrGem(
            MaterialPrefix prefix, GTMaterial m, int count, ItemStack ordinaryGem, int fallbackCount) {
        boolean excluded = MaterialInfoRegistry.hasProcessingFlag(m, MaterialProcessingFlag.NO_GRADED_GEM)
                || ("Ice".equals(m.getName()) && ICE_EXCLUDED_GRADES.contains(prefix));
        if (!excluded) {
            ItemStack graded = GTItems.getStack(prefix, m, count);
            if (!graded.isEmpty()) return graded;
        }
        return ordinaryGem.copyWithCount(fallbackCount);
    }

    static List<Definition> definitions(Collection<GTMaterial> selected, Map<GTMaterial, ItemStack[]> captured) {
        var out = new ArrayList<Definition>();
        for (var row : specialRows()) {
            GTMaterial m = GTMaterialRegistry.get(row.input());
            if (m != null && m.isValid()) special(m.resolve(), row, out);
        }
        for (var material : selected) generic(material.resolve(), captured, out);
        sediment(selected, out);
        return List.copyOf(out);
    }

    /**
     * GT6 Loader_OreProcessing — every DUST_ORE host ore stack gets a Sifter row. The host is a
     * block state in the port, so each sediment host gets one row over the same ore block.
     */
    private static final long[] DUST_ORE_CHANCES = {10000, 10000, 1500, 1000, 500};

    private static final int DUST_ORE_TICKS = 256;

    private static void sediment(Collection<GTMaterial> selected, List<Definition> out) {
        for (var candidate : selected) {
            GTMaterial material = candidate.resolve();
            // Oilsands has its own Centrifuge event instead of the standard ore rows. Stone has no ore
            // stack in GT6 (only the block), so it gets no DUST_ORE rows even though the port registers one.
            if (!material.isValid()
                    || "OilSand".equals(material.getName())
                    || "Stone".equals(material.getName())
                    || !MaterialPrefix.crushed.isValidFor(material)) continue;
            GTMaterial target = material.getTargetCrushingMaterial().resolve();
            if (target == null || !target.isValid()) continue;
            ItemStack oreStack = GTBlocks.getStack(BlockMaterialPrefix.ore, material);
            if (oreStack.isEmpty()
                    || !(oreStack.getItem() instanceof BlockItem item)
                    || !(item.getBlock() instanceof OreBlock ore)) continue;
            int multiplier =
                    Math.max(1, Math.min(64, target.getOreMultiplier() * material.getOreProcessingMultiplier()));
            ItemStack purified = GTItems.getStack(MaterialPrefix.crushedPurified, target, multiplier);
            var byproducts = target.getByProducts();
            ItemStack primary = sedimentTiny(byproducts, 0, OM.dustOrIngot(target, U9));
            ItemStack secondary = sedimentTiny(byproducts, 1, primary);
            ItemStack tertiary = sedimentTiny(byproducts, 2, secondary);
            ItemStack[] outputs = {
                purified,
                purified.isEmpty() ? ItemStack.EMPTY : purified.copy(),
                scaled(primary, multiplier),
                scaled(secondary, multiplier),
                scaled(tertiary, multiplier)
            };
            for (OreHostStone host : OreHostStone.SEDIMENTS) {
                ItemStack input = OreBlock.withStone(oreStack.copy(), ore.stateFor(host));
                out.add(new Definition(
                        OPTIMIZE,
                        input,
                        outputs,
                        DUST_ORE_CHANCES,
                        DUST_ORE_TICKS,
                        POWER,
                        false,
                        stack -> host.id().equals(SharedOreCrushingRows.hostId(stack))));
            }
        }
    }

    /** The source's first three byproducts, falling back to earlier slots (own dust first). */
    private static ItemStack sedimentTiny(List<GTMaterial> byproducts, int index, ItemStack fallback) {
        if (index < byproducts.size()) {
            GTMaterial material = byproducts.get(index);
            if (material != null && material.isValid()) {
                ItemStack stack = OM.dustOrIngot(material.resolve(), U9);
                if (!stack.isEmpty()) return stack;
            }
        }
        return fallback;
    }

    /** Source ST.amount(multiplier, stack): keeps the form, multiplies its count. */
    private static ItemStack scaled(ItemStack stack, int multiplier) {
        if (stack == null || stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack copy = stack.copy();
        copy.setCount(Math.max(1, Math.min(64, copy.getCount() * multiplier)));
        return copy;
    }

    private static void special(GTMaterial m, SpecialRow row, List<Definition> out) {
        ItemStack input = SharedOreWashingRows.directForm(row.size().input(), m, row.inputCount());
        if (input.isEmpty()) return;
        var outputs = new ItemStack[row.outputs().size()];
        for (int index = 0; index < outputs.length; index++) {
            outputs[index] = specialOutput(row.outputs().get(index));
        }
        out.add(new Definition(
                row.optimize(),
                input,
                outputs,
                row.chances().stream().mapToLong(Long::longValue).toArray(),
                row.ticks(),
                row.power(),
                true));
    }

    private static ItemStack specialOutput(Output output) {
        if (output instanceof FormOutput form) {
            return SharedOreWashingRows.directForm(
                    form.prefix(), GTMaterialRegistry.get(form.material()), form.count());
        }
        if (output instanceof VanillaOutput vanilla) {
            var item = switch (vanilla.item()) {
                case SKELETON_SKULL -> Items.SKELETON_SKULL;
                case BONE -> Items.BONE;
            };
            return new ItemStack(item, vanilla.count());
        }
        if (output instanceof FossilOutput fossil) {
            return specialOutput(fossil.fallback());
        }
        throw new IllegalArgumentException("Unsupported source Sifter output: " + output);
    }

    private static void generic(GTMaterial m, Map<GTMaterial, ItemStack[]> captured, List<Definition> out) {
        if (!MaterialInfoRegistry.hasOreInput(m)) return;
        ItemStack dust = SharedOreWashingRows.directForm(MaterialPrefix.dust, m, 1);
        ItemStack gem = SharedOreWashingRows.directForm(MaterialPrefix.gem, m, 1);
        ItemStack whole = SharedOreWashingRows.directForm(MaterialPrefix.crushedPurified, m, 1);
        ItemStack tiny = SharedOreWashingRows.directForm(MaterialPrefix.crushedPurifiedTiny, m, 1);
        if (!eligible(
                m.isValid(),
                m.has(MaterialProperty.ANTIMATTER),
                "Bedrock".equals(m.getName()),
                !dust.isEmpty(),
                !whole.isEmpty(),
                !tiny.isEmpty(),
                !gem.isEmpty())) return;
        ItemStack[] outputs = captured.get(m);
        if (outputs == null) return;
        for (Size size : Size.values()) {
            out.add(new Definition(
                    OPTIMIZE,
                    (size == Size.WHOLE ? whole : tiny).copy(),
                    copies(outputs),
                    size.genericChances().stream().mapToLong(Long::longValue).toArray(),
                    size.ticks(),
                    POWER,
                    false));
        }
    }

    private static ItemStack[] copies(ItemStack[] values) {
        return Arrays.stream(values).map(ItemStack::copy).toArray(ItemStack[]::new);
    }
}
