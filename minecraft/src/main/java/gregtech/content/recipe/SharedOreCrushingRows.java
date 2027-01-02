package gregtech.content.recipe;

import static gregtech.content.recipe.SourceOreCrushingRules.*;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.content.block.DenseOreBlock;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.block.stone.OreHostFacts;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.PublishedMaterialFacts;
import gregtech.engine.material.VanillaUnificationDefinitions;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/**
 * Dynamic Crusher and Hammer ore-crushing producer for GT6 ore blocks, dense ores, raw ores,
 * raw blocks, and vanilla ores. Yields to independent static/addon/tag rows on reload.
 */
public final class SharedOreCrushingRows {
    private SharedOreCrushingRows() {}

    enum NativeKind {
        HOST_ORE,
        FIXED_STONE,
        DENSE,
        RAW_ITEM,
        RAW_BLOCK
    }

    record Candidate(GTMaterial material, ItemStack input, NativeKind kind) {
        Candidate {
            input = input.copy();
        }

        @Override
        public ItemStack input() {
            return input.copy();
        }
    }

    private static final IdentityHashMap<RecipeMap, Set<Recipe>> OWNED = new IdentityHashMap<>();
    private static boolean initialized;

    static void initialize() {
        if (initialized) throw new IllegalStateException("Crushing rows initialized twice");
        initialized = true;
    }

    record DenseOre(Block block, GTMaterial material) {}

    static List<DenseOre> denseOreBlocks() {
        var out = new ArrayList<DenseOre>();
        for (var entry : gregtech.content.registry.SpecialOreBlocks.all()) {
            if (entry.isPresent() && entry.get() instanceof DenseOreBlock denseOre) {
                out.add(new DenseOre(entry.get(), denseOre.material().resolve()));
            }
        }
        return out;
    }

    static ItemStack directForm(MaterialPrefix prefix, GTMaterial material, int count) {
        if (prefix == null || material == null || !material.isValid() || count < 1) return ItemStack.EMPTY;
        GTMaterial resolved = material.resolve();
        if (MaterialInfoRegistry.isCrushedFormExcluded(resolved, prefix)) return ItemStack.EMPTY;
        return GTItems.getStack(prefix, resolved, count);
    }

    static boolean hasDirect(Form form, String materialName, int count) {
        return !resolveStack(form, materialName, count).isEmpty();
    }

    static ItemStack resolveOutput(Slot slot) {
        var stack = slot.stack();
        return stack == null ? ItemStack.EMPTY : resolveStack(stack.form(), stack.material(), stack.count());
    }

    private static ItemStack resolveStack(Form form, String materialName, int count) {
        GTMaterial mat = GTMaterialRegistry.get(materialName);
        if (mat == null || !mat.isValid() || count < 1) return ItemStack.EMPTY;
        GTMaterial resolved = mat.resolve();
        if (form == Form.BLOCK_DUST)
            return GTBlocks.getStack(BlockMaterialPrefix.blockDust, resolved).copyWithCount(count);
        MaterialPrefix prefix = switch (form) {
            case CRUSHED -> MaterialPrefix.crushed;
            case CRUSHED_TINY -> MaterialPrefix.crushedTiny;
            case DUST -> MaterialPrefix.dust;
            case DUST_SMALL -> MaterialPrefix.dustSmall;
            case DUST_TINY -> MaterialPrefix.dustTiny;
            case DUST_DIV72 -> MaterialPrefix.dustDiv72;
            case GEM -> MaterialPrefix.gem;
            case BLOCK_DUST -> null;
        };
        return directForm(prefix, resolved, count);
    }

    private static void remember(RecipeMap map, Recipe row) {
        OWNED.computeIfAbsent(map, ignored -> Collections.newSetFromMap(new IdentityHashMap<>()))
                .add(row);
    }

    public static Set<Recipe> owned() {
        Set<Recipe> result = Collections.newSetFromMap(new IdentityHashMap<>());
        OWNED.values().forEach(result::addAll);
        return Collections.unmodifiableSet(result);
    }

    public static void clear() {
        OWNED.forEach((map, rows) -> rows.forEach(map::unlink));
        OWNED.clear();
    }

    public static void rebuild() {
        if (!initialized) return;
        clear();
        var inputs = candidates();
        for (RecipeMap map : List.of(MachineRecipeMaps.Crusher, MachineRecipeMaps.Hammer)) {
            Machine machine = map == MachineRecipeMaps.Crusher ? Machine.CRUSHER : Machine.HAMMER;
            // Finish querying the independent rows before any insertion invalidates the admission index.
            var planned = new ArrayList<Recipe>();
            for (Candidate candidate : inputs) {
                planned.addAll(definitions(candidate, machine, map.admissionCandidates(candidate.input())));
            }
            for (Recipe row : planned) {
                Recipe admitted = map.addRecipe(row);
                if (admitted != null) remember(map, admitted);
            }
        }
    }

    /** The crusher, hammer and OilSand centrifuge each have one item input. */
    static boolean coveredByIndependent(Collection<Recipe> rows, ItemStack input) {
        for (Recipe row : rows) {
            if (row.enabled && !row.fakeRecipe && row.matchesItemInput(0, input)) return true;
        }
        return false;
    }

    private static Collection<Candidate> candidates() {
        var out = new LinkedHashMap<Item, Candidate>();
        var materials = SharedOreWashingRows.liveMaterials();
        for (GTMaterial m : materials) {
            if (!eligibleMaterial(m) || !MaterialPrefix.oreRaw.isValidFor(m)) continue;
            ItemStack raw = GTItems.getStack(MaterialPrefix.oreRaw, m, 1);
            if (!raw.isEmpty()) out.putIfAbsent(raw.getItem(), new Candidate(m, raw, NativeKind.RAW_ITEM));
        }
        for (GTMaterial m : materials) {
            if (!eligibleMaterial(m)) continue;
            ItemStack ore = GTBlocks.getStack(BlockMaterialPrefix.ore, m);
            var nativeOre = ItemMaterialForms.nativeBlockForm(ore.getItem());
            if (nativeOre != null
                    && nativeOre.blockPrefix() == BlockMaterialPrefix.ore
                    && nativeOre.material() == m
                    && ((BlockItem) ore.getItem()).getBlock() instanceof OreBlock) {
                out.putIfAbsent(ore.getItem(), new Candidate(m, ore, NativeKind.HOST_ORE));
            }
        }
        for (DenseOre dense : denseOreBlocks()) {
            GTMaterial m = dense.material();
            if (!eligibleMaterial(m)) continue;
            ItemStack stack = new ItemStack(dense.block());
            if (!stack.isEmpty()) out.putIfAbsent(stack.getItem(), new Candidate(m, stack, NativeKind.DENSE));
        }
        for (var entry : VanillaUnificationDefinitions.entries()) {
            if (VanillaUnificationDefinitions.oreInputKind(entry.itemPath())
                    != VanillaUnificationDefinitions.OreInputKind.ORE) continue;
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(entry.itemPath()));
            var stack = new ItemStack(item);
            var form = ItemMaterialForms.usableFormOf(stack);
            if (ItemMaterialForms.origin(item) == ItemMaterialForms.Origin.UNIFICATION
                    && form != null
                    && form.name().equals("ore")
                    && form.hostId() != null
                    && FormConversionRules.allowsHost(form)
                    && eligibleMaterial(form.material()))
                out.putIfAbsent(item, new Candidate(form.material(), stack, NativeKind.FIXED_STONE));
        }
        for (GTMaterial m : materials) {
            if (!eligibleMaterial(m)) continue;
            ItemStack block = GTBlocks.getStack(BlockMaterialPrefix.blockRaw, m);
            var physical = ItemMaterialForms.nativeBlockForm(block.getItem());
            if (physical != null
                    && physical.blockPrefix() == BlockMaterialPrefix.blockRaw
                    && physical.material() == m) {
                out.putIfAbsent(block.getItem(), new Candidate(m, block, NativeKind.RAW_BLOCK));
            }
        }
        return out.values();
    }

    private static boolean eligibleMaterial(GTMaterial m) {
        return m != null && m.isValid() && !m.has(MaterialProperty.ANTIMATTER) && MaterialInfoRegistry.hasOreInput(m);
    }

    static List<Recipe> definitions(Candidate candidate, Machine machine, Collection<Recipe> independent) {
        if (candidate.kind() != NativeKind.HOST_ORE && coveredByIndependent(independent, candidate.input()))
            return List.of();
        GTMaterial m = candidate.material().resolve();
        if (!m.isValid() || m.has(MaterialProperty.ANTIMATTER)) return List.of();
        GTMaterial target = m.getTargetCrushingMaterial().resolve();
        if (!target.isValid() || "PetrifiedWood".equals(target.getName())) return List.of();

        Input input = buildInput(m, target);
        int capacity = machine == Machine.CRUSHER
                ? MachineRecipeMaps.Crusher.itemOutputSlots
                : MachineRecipeMaps.Hammer.itemOutputSlots;

        if (candidate.kind() == NativeKind.HOST_ORE) {
            OreBlock block = (OreBlock) ((BlockItem) candidate.input().getItem()).getBlock();
            var hostsByProfile = new LinkedHashMap<String, List<OreHostStone>>();
            var profilesByPrefix = new LinkedHashMap<String, OreHostFacts.HostProfile>();
            for (OreHostStone host : OreHostStone.values()) {
                OreHostFacts.HostProfile profile = OreHostFacts.hostProfile(host.id());
                if (profile == null) continue;
                if (!independent.isEmpty()
                        && coveredByIndependent(
                                independent, OreBlock.withStone(candidate.input(), block.stateFor(host)))) continue;
                hostsByProfile
                        .computeIfAbsent(profile.sourcePrefix(), ignored -> new ArrayList<>())
                        .add(host);
                profilesByPrefix.putIfAbsent(profile.sourcePrefix(), profile);
            }
            var rows = new ArrayList<Recipe>();
            for (var entry : hostsByProfile.entrySet()) {
                var hosts = entry.getValue();
                var profile = profilesByPrefix.get(entry.getKey());
                List<Gangue> gangue = gangueList(profile);
                Result result = plan(
                        new Request(machine, Kind.STANDARD, input, profile.hexoriumAdjusted(), gangue, capacity),
                        SharedOreCrushingRows::hasDirect);
                if (result.status() != Status.ROW) continue;
                ItemStack representative = OreBlock.withStone(candidate.input(), block.stateFor(hosts.get(0)));
                Predicate<ItemStack> matches = hostMatcher(representative.getItem(), hosts);
                Recipe row = make(machine, representative, result, matches);
                if (row == null) continue;
                if (hosts.size() > 1) {
                    var alternatives = new ArrayList<ItemStack>(hosts.size());
                    for (OreHostStone host : hosts) {
                        alternatives.add(OreBlock.withStone(candidate.input(), block.stateFor(host)));
                    }
                    row.withViewerInputAlternatives(0, alternatives);
                }
                rows.add(row);
            }
            return rows;
        }

        Kind kind = switch (candidate.kind()) {
            case DENSE -> Kind.DENSE;
            case RAW_ITEM -> Kind.RAW_ITEM;
            case RAW_BLOCK -> Kind.RAW_BLOCK;
            default -> Kind.STANDARD;
        };
        var gangue = new ArrayList<Gangue>();
        // Ancient debris is hosted in netherrack but does not yield gangue.
        if (candidate.kind() == NativeKind.FIXED_STONE && !candidate.input().is(Items.ANCIENT_DEBRIS)) {
            var profile = OreHostFacts.hostProfile(
                    ItemMaterialForms.usableFormOf(candidate.input()).hostId());
            if (profile != null) gangue.addAll(gangueList(profile));
        }
        Result result =
                plan(new Request(machine, kind, input, false, gangue, capacity), SharedOreCrushingRows::hasDirect);
        if (result.status() != Status.ROW) return List.of();
        Recipe row = make(machine, candidate.input(), result, stack -> true);
        return row == null ? List.of() : List.of(row);
    }

    private static Input buildInput(GTMaterial m, GTMaterial target) {
        var oreRule = PublishedMaterialFacts.ore(m);
        String name = m.getName();
        var bonus = new Bonus(
                pulverizesCinnabar(name),
                hasByproduct(oreRule, "Mercury"),
                hasByproduct(oreRule, "Cinnabar"),
                hasByproduct(oreRule, "Redstone"));
        return new Input(
                name,
                target.getName(),
                PublishedMaterialFacts.target(m, MaterialProcessKeys.CRUSHING).amount(),
                oreRule.oreMultiplier(),
                oreRule.processingMultiplier(),
                m.getToolQuality(),
                bonus,
                hexoriumKind(name));
    }

    private static boolean hasByproduct(gregtech.api.material.process.OreProcessingRule oreRule, String targetName) {
        return oreRule.byproducts().stream()
                .map(key -> GTMaterialRegistry.get(key.name()))
                .filter(GTMaterial::isValid)
                .map(GTMaterial::resolve)
                .anyMatch(m -> targetName.equals(m.getName()));
    }

    private static List<Gangue> gangueList(OreHostFacts.HostProfile profile) {
        if (profile == null || !profile.hasGangue()) return List.of();
        GTMaterial material = GTMaterialRegistry.get(profile.gangueMaterial());
        if (material == null || !material.isValid()) return List.of();
        GTMaterial resolved = material.resolve();
        GTMaterial target = resolved.getTargetCrushingMaterial().resolve();
        if (!target.isValid()) return List.of();
        return List.of(new Gangue(
                resolved.getName(),
                profile.gangueAmount(),
                resolved.getToolQuality(),
                target.getName(),
                PublishedMaterialFacts.target(resolved, MaterialProcessKeys.CRUSHING)
                        .amount()));
    }

    static Predicate<ItemStack> hostMatcher(Item expectedItem, Collection<OreHostStone> hosts) {
        var allowed = hosts.isEmpty() ? EnumSet.noneOf(OreHostStone.class) : EnumSet.copyOf(hosts);
        return stack -> {
            if (stack == null || !stack.is(expectedItem)) return false;
            var form = ItemMaterialForms.usableFormOf(stack);
            if (form == null) return false;
            var host = OreHostStone.find(form.hostId());
            return host != null && allowed.contains(host);
        };
    }

    private static Recipe make(Machine machine, ItemStack input, Result result, Predicate<ItemStack> predicate) {
        var outputs = new ItemStack[result.slots().size()];
        var chances = new long[outputs.length];
        for (int i = 0; i < outputs.length; i++) {
            Slot slot = result.slots().get(i);
            chances[i] = slot.chance();
            outputs[i] = resolveOutput(slot);
        }
        Recipe row = RecipeBuilder.of(result.power(), result.ticks())
                .optimize(result.optimize())
                .itemInputs(input)
                .itemOutputs(outputs)
                .chances(chances)
                .build();
        if (row == null) return null;
        if (outputs.length == 1 && outputs[0].getCount() > 64 && machine == Machine.HAMMER && !result.optimize()) {
            row = new Recipe(
                    row.itemInputs,
                    copies(outputs),
                    row.outputChances,
                    row.fluidInputs,
                    row.fluidOutputs,
                    row.durationTicks,
                    row.energyPerTick,
                    row.specialValue);
        }
        return row.withSameItemInputPredicate(0, predicate);
    }

    private static ItemStack[] copies(ItemStack[] stacks) {
        return Arrays.stream(stacks)
                .map(s -> s == null ? ItemStack.EMPTY : s.copy())
                .toArray(ItemStack[]::new);
    }
}
