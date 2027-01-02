package gregtech.content.recipe;

import static gregtech.content.recipe.SharedOreCrushingRows.Candidate;
import static gregtech.content.recipe.SharedOreCrushingRows.NativeKind;
import static gregtech.content.recipe.SharedOreCrushingRows.coveredByIndependent;
import static gregtech.content.recipe.SourceOilSandRules.*;

import gregtech.api.material.GTMaterial;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Dynamic OilSand Centrifuge producer for {@code oreRaw}, {@code blockRaw}, dense ores, and
 * ore-host variants. Yields to independent static/addon rows on reload.
 */
public final class SharedOilSandRows {
    private SharedOilSandRows() {}

    private static final RecipeMap MAP = MachineRecipeMaps.Centrifuge;
    private static final Set<Recipe> OWNED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static boolean initialized;

    static void initialize() {
        if (initialized) throw new IllegalStateException("OilSand rows initialized twice");
        initialized = true;
    }

    public static Set<Recipe> owned() {
        Set<Recipe> result = Collections.newSetFromMap(new IdentityHashMap<>());
        result.addAll(OWNED);
        return Collections.unmodifiableSet(result);
    }

    public static void clear() {
        OWNED.forEach(MAP::unlink);
        OWNED.clear();
    }

    public static void rebuild() {
        if (!initialized) return;
        clear();
        var planned = new ArrayList<Recipe>();
        for (Candidate candidate : candidates()) planned.addAll(definitions(candidate));
        for (Recipe row : planned) {
            Recipe admitted = MAP.addRecipe(row);
            if (admitted != null) OWNED.add(admitted);
        }
    }

    private static Collection<Candidate> candidates() {
        GTMaterial material = GTMaterialRegistry.get(OIL_SAND);
        if (material == null || !material.isValid()) return List.of();
        GTMaterial oilSand = material.resolve();
        var out = new LinkedHashMap<Item, Candidate>();
        if (MaterialPrefix.crushed.isValidFor(oilSand) && MaterialPrefix.oreRaw.isValidFor(oilSand)) {
            ItemStack raw = GTItems.getStack(MaterialPrefix.oreRaw, oilSand, 1);
            if (!raw.isEmpty()) out.putIfAbsent(raw.getItem(), new Candidate(oilSand, raw, NativeKind.RAW_ITEM));
        }
        if (MaterialPrefix.crushed.isValidFor(oilSand)) {
            ItemStack ore = GTBlocks.getStack(BlockMaterialPrefix.ore, oilSand);
            var nativeOre = ItemMaterialForms.nativeBlockForm(ore.getItem());
            if (nativeOre != null
                    && nativeOre.blockPrefix() == BlockMaterialPrefix.ore
                    && nativeOre.material() == oilSand
                    && ((BlockItem) ore.getItem()).getBlock() instanceof OreBlock) {
                out.putIfAbsent(ore.getItem(), new Candidate(oilSand, ore, NativeKind.HOST_ORE));
            }
        }
        for (var dense : SharedOreCrushingRows.denseOreBlocks()) {
            if (dense.material() != oilSand) continue;
            ItemStack stack = new ItemStack(dense.block());
            if (!stack.isEmpty()) out.putIfAbsent(stack.getItem(), new Candidate(oilSand, stack, NativeKind.DENSE));
        }
        ItemStack blockRaw = GTBlocks.getStack(BlockMaterialPrefix.blockRaw, oilSand);
        var physical = ItemMaterialForms.nativeBlockForm(blockRaw.getItem());
        if (physical != null
                && physical.blockPrefix() == BlockMaterialPrefix.blockRaw
                && physical.material() == oilSand) {
            out.putIfAbsent(blockRaw.getItem(), new Candidate(oilSand, blockRaw, NativeKind.RAW_BLOCK));
        }
        return out.values();
    }

    private static List<Recipe> definitions(Candidate candidate) {
        ItemStack input = candidate.input();
        var independent = MAP.admissionCandidates(input);
        if (candidate.kind() == NativeKind.HOST_ORE) return hostRows(input, independent);
        if (coveredByIndependent(independent, input)) return List.of();
        long weight = candidate.kind() == NativeKind.RAW_BLOCK
                ? WEIGHT_RAW_BLOCK
                : candidate.kind() == NativeKind.DENSE ? WEIGHT_DENSE : WEIGHT_STANDARD;
        Recipe row = make(input, new Request(weight, List.of()), stack -> true);
        return row == null ? List.of() : List.of(row);
    }

    static List<Recipe> hostRows(ItemStack input, Collection<Recipe> independent) {
        var rows = new ArrayList<Recipe>();
        OreBlock block = (OreBlock) ((BlockItem) input.getItem()).getBlock();
        for (OreHostStone host : OreHostStone.values()) {
            HostProfile profile = hostProfile(host.id());
            if (profile == null) continue;
            ItemStack ore = OreBlock.withStone(input.copy(), block.stateFor(host));
            if (coveredByIndependent(independent, ore)) continue;
            Recipe row = make(
                    ore, new Request(profile.prefixWeight(), profile.byproducts()), hostMatcher(ore.getItem(), host));
            if (row != null) rows.add(row);
        }
        return rows;
    }

    static Predicate<ItemStack> hostMatcher(Item expectedItem, OreHostStone expectedHost) {
        return stack -> {
            if (expectedHost == null || stack == null || !stack.is(expectedItem)) return false;
            var form = ItemMaterialForms.usableFormOf(stack);
            if (form == null) return false;
            return expectedHost == OreHostStone.find(form.hostId());
        };
    }

    static Recipe make(ItemStack input, Request request, Predicate<ItemStack> predicate) {
        Result result = plan(request, SharedOreCrushingRows::hasDirect);
        if (result.status() != Status.ROW) return null;
        FluidAmount oil = GTFluids.amount("Oil_Normal", result.oilMb());
        if (oil.isEmpty()) return null;
        ItemStack[] outputs = new ItemStack[result.slots().size()];
        long[] chances = new long[outputs.length];
        for (int index = 0; index < outputs.length; index++) {
            var slot = result.slots().get(index);
            chances[index] = slot.chance();
            outputs[index] = SharedOreCrushingRows.resolveOutput(slot);
        }
        Recipe row = RecipeBuilder.of(result.power(), result.ticks())
                .optimize(result.optimize())
                .itemInputs(input)
                .itemOutputs(outputs)
                .fluidOutputs(oil)
                .chances(chances)
                .build();
        return row == null ? null : row.withSameItemInputPredicate(0, predicate);
    }
}
