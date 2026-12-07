package gregtech.content.recipe;

import static gregtech.content.recipe.SharedOreCrushingRows.Candidate;
import static gregtech.content.recipe.SharedOreCrushingRows.NativeKind;
import static gregtech.content.recipe.SourceOilSandRules.*;

import gregtech.api.material.GTMaterial;
import gregtech.content.block.MaterialBlockLike;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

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
        Set<Item> independent = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Recipe row : MAP.recipeRows) {
            if (!row.fakeRecipe) {
                for (ItemStack input : row.itemInputs) {
                    if (input != null && !input.isEmpty()) independent.add(input.getItem());
                }
            }
        }
        for (Candidate candidate : candidates()) {
            if (independent.contains(candidate.input().getItem())) continue;
            for (Recipe row : definitions(candidate)) {
                Recipe admitted = MAP.addRecipe(row);
                if (admitted != null) OWNED.add(admitted);
            }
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
            if (!ore.isEmpty()
                    && ore.getItem() instanceof BlockItem bi
                    && bi.getBlock() instanceof OreBlock block
                    && block.prefix() == BlockMaterialPrefix.ore
                    && block.material().resolve() == oilSand) {
                out.putIfAbsent(ore.getItem(), new Candidate(oilSand, ore, NativeKind.HOST_ORE));
            }
        }
        for (var dense : SharedOreCrushingRows.denseOreBlocks()) {
            if (dense.material() != oilSand) continue;
            ItemStack stack = new ItemStack(dense.block());
            if (!stack.isEmpty()) out.putIfAbsent(stack.getItem(), new Candidate(oilSand, stack, NativeKind.DENSE));
        }
        ItemStack blockRaw = GTBlocks.getStack(BlockMaterialPrefix.blockRaw, oilSand);
        if (!blockRaw.isEmpty()
                && blockRaw.getItem() instanceof BlockItem bi
                && bi.getBlock() instanceof MaterialBlockLike physical
                && physical.prefix() == BlockMaterialPrefix.blockRaw
                && physical.material().resolve() == oilSand) {
            out.putIfAbsent(blockRaw.getItem(), new Candidate(oilSand, blockRaw, NativeKind.RAW_BLOCK));
        }
        return out.values();
    }

    private static List<Recipe> definitions(Candidate candidate) {
        var rows = new ArrayList<Recipe>();
        if (candidate.kind() == NativeKind.HOST_ORE) {
            OreBlock block = (OreBlock) ((BlockItem) candidate.input().getItem()).getBlock();
            for (OreHostStone host : OreHostStone.values()) {
                HostProfile profile = hostProfile(host.id());
                if (profile == null) continue;
                Result result = plan(
                        new Request(profile.prefixWeight(), profile.byproducts()),
                        SharedOreCrushingRows::hasDirect);
                if (result.status() != Status.ROW) continue;
                FluidStack oil = GTFluids.stack("Oil_Normal", Math.toIntExact(result.oilMb()));
                if (oil == null || oil.isEmpty()) continue;
                ItemStack representative = OreBlock.withStone(candidate.input(), block.stateFor(host));
                Recipe row = make(
                        representative,
                        result,
                        oil,
                        stack -> host.id().equals(SharedOreCrushingRows.hostId(stack)));
                if (row != null) rows.add(row);
            }
            return rows;
        }
        long weight = candidate.kind() == NativeKind.RAW_BLOCK
                ? WEIGHT_RAW_BLOCK
                : candidate.kind() == NativeKind.DENSE ? WEIGHT_DENSE : WEIGHT_STANDARD;
        Result result = plan(new Request(weight, List.of()), SharedOreCrushingRows::hasDirect);
        if (result.status() != Status.ROW) return List.of();
        FluidStack oil = GTFluids.stack("Oil_Normal", Math.toIntExact(result.oilMb()));
        if (oil == null || oil.isEmpty()) return List.of();
        Recipe row = make(candidate.input(), result, oil, stack -> true);
        return row == null ? List.of() : List.of(row);
    }

    private static Recipe make(ItemStack input, Result result, FluidStack oil, Predicate<ItemStack> predicate) {
        ItemStack[] outputs = new ItemStack[result.slots().size()];
        long[] chances = new long[outputs.length];
        for (int index = 0; index < outputs.length; index++) {
            var slot = result.slots().get(index);
            chances[index] = slot.chance();
            outputs[index] = slot.stack() == null
                    ? ItemStack.EMPTY
                    : SharedOreCrushingRows.directForm(
                            MaterialPrefix.dust,
                            GTMaterialRegistry.get(slot.stack().material()),
                            slot.stack().count());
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
