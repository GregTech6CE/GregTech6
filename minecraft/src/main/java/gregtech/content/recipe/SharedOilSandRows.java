package gregtech.content.recipe;

import static gregtech.content.recipe.SharedOreCrushingRows.Candidate;
import static gregtech.content.recipe.SharedOreCrushingRows.NativeKind;
import static gregtech.content.recipe.SourceOilSandRules.*;

import gregtech.api.material.GTMaterial;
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
 * ore-host variants. Captured OPL rows yield to independent static/addon rows on reload.
 */
public final class SharedOilSandRows {
    private SharedOilSandRows() {}

    private static final RecipeMap MAP = MachineRecipeMaps.Centrifuge;
    private static final HostProfile TUFF_PROFILE = new HostProfile("oreTuff", WEIGHT_STANDARD, List.of());

    private static final class Group {
        final Candidate candidate;
        final Recipe original;

        Group(Candidate candidate, Recipe original) {
            this.candidate = candidate;
            this.original = original;
        }
    }

    private static final Map<Item, Group> GROUPS = new LinkedHashMap<>();
    private static final Set<Recipe> OWNED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<Recipe> ORIGINALS = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final List<Deferred> DEFERRED = new ArrayList<>();
    private static boolean begun;
    private static boolean sealed;

    public record Deferred(String kind, String reason) {}

    static void begin() {
        if (begun) throw new IllegalStateException("OilSand capture initialized twice");
        begun = true;
    }

    static Candidate candidate(ItemStack input) {
        if (!begun || sealed) throw new IllegalStateException("OilSand capture not open");
        GTMaterial material = GTMaterialRegistry.get(OIL_SAND);
        if (material == null || !material.isValid() || !isOilSand(material.getName())) return null;
        ItemStack rawStack = GTItems.getStack(MaterialPrefix.oreRaw, material, 1);
        boolean raw = !rawStack.isEmpty() && rawStack.getItem() == input.getItem();
        return SharedOreCrushingRows.detectCandidate(material, input, raw);
    }

    static void capture(Candidate candidate, Recipe accepted) {
        if (candidate == null) return;
        if (sealed) throw new IllegalStateException("OilSand definitions sealed");
        Item item = candidate.input().getItem();
        Group previous = GROUPS.get(item);
        if (previous != null) {
            if (accepted != null && accepted != previous.original)
                throw new IllegalStateException("Duplicate OilSand capture");
            return;
        }
        GROUPS.put(item, new Group(candidate, accepted));
        if (accepted != null) {
            ORIGINALS.add(accepted);
            OWNED.add(accepted);
        }
    }

    static void seal() {
        if (!begun || sealed) throw new IllegalStateException("Invalid OilSand seal");
        GTMaterial material = GTMaterialRegistry.get(OIL_SAND);
        if (material != null && material.isValid()) {
            Candidate block = SharedOreCrushingRows.detectCandidate(
                    material, GTBlocks.getStack(BlockMaterialPrefix.blockRaw, material), false);
            if (block != null && block.kind() == NativeKind.RAW_BLOCK) capture(block, null);
        }
        sealed = true;
    }

    public static Set<Recipe> owned() {
        Set<Recipe> result = Collections.newSetFromMap(new IdentityHashMap<>());
        result.addAll(OWNED);
        return Collections.unmodifiableSet(result);
    }

    public static Set<Recipe> baselineExcluded() {
        Set<Recipe> result = Collections.newSetFromMap(new IdentityHashMap<>());
        result.addAll(ORIGINALS);
        result.addAll(OWNED);
        return Collections.unmodifiableSet(result);
    }

    public static List<Deferred> deferred() {
        return List.copyOf(DEFERRED);
    }

    private static void clearOwned() {
        OWNED.forEach(MAP::unlink);
        OWNED.clear();
    }

    public static void clear() {
        clearOwned();
        DEFERRED.clear();
    }

    public static void rebuild() {
        if (!sealed) return;
        clearOwned();
        DEFERRED.clear();
        Set<Item> independent = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Recipe row : MAP.recipeRows) {
            if (!row.fakeRecipe) {
                for (ItemStack input : row.itemInputs) {
                    if (input != null && !input.isEmpty()) independent.add(input.getItem());
                }
            }
        }
        for (Group group : GROUPS.values()) {
            if (independent.contains(group.candidate.input().getItem())) {
                DEFERRED.add(new Deferred(group.candidate.kind().name(), "independent-same-item-row"));
                continue;
            }
            List<Recipe> planned = definitions(group.candidate);
            if (!admitGroup(planned)) {
                DEFERRED.add(new Deferred(group.candidate.kind().name(), "normal-admission-rollback"));
            }
        }
    }

    private static List<Recipe> definitions(Candidate candidate) {
        var rows = new ArrayList<Recipe>();
        if (candidate.kind() == NativeKind.HOST_ORE) {
            OreBlock block = (OreBlock) ((BlockItem) candidate.input().getItem()).getBlock();
            for (OreHostStone host : OreHostStone.values()) {
                HostProfile profile =
                        host == OreHostStone.TUFF ? TUFF_PROFILE : hostProfile(host.id());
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

    private static boolean admitGroup(List<Recipe> planned) {
        var accepted = new ArrayList<Recipe>();
        try {
            for (Recipe row : planned) {
                Recipe result = MAP.addRecipe(row);
                if (result == null) {
                    accepted.forEach(MAP::unlink);
                    return false;
                }
                accepted.add(result);
            }
            OWNED.addAll(accepted);
            return true;
        } catch (RuntimeException | Error failure) {
            accepted.forEach(MAP::unlink);
            throw failure;
        }
    }
}
