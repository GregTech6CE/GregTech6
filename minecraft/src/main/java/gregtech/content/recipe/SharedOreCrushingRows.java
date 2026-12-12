package gregtech.content.recipe;

import static gregtech.content.recipe.SourceOreCrushingRules.*;

import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.block.DenseOreBlock;
import gregtech.content.block.MaterialBlockLike;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.block.stone.OreHostFacts;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.PublishedMaterialFacts;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.stack.StackData;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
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

    private record Key(RecipeMap map, Item item) {}

    private static final class VanillaOres {
        static final Map<Item, String> MATERIALS = vanillaMaterials();

        private static Map<Item, String> vanillaMaterials() {
            var map = new LinkedHashMap<Item, String>();
            map.put(Items.NETHER_QUARTZ_ORE, "NetherQuartz");
            map.put(Items.NETHER_GOLD_ORE, "Gold");
            map.put(Items.ANCIENT_DEBRIS, "AncientDebris");
            map.put(Items.IRON_ORE, "Iron");
            map.put(Items.DEEPSLATE_IRON_ORE, "Iron");
            map.put(Items.GOLD_ORE, "Gold");
            map.put(Items.DEEPSLATE_GOLD_ORE, "Gold");
            map.put(Items.COPPER_ORE, "Copper");
            map.put(Items.DEEPSLATE_COPPER_ORE, "Copper");
            map.put(Items.COAL_ORE, "Coal");
            map.put(Items.DEEPSLATE_COAL_ORE, "Coal");
            map.put(Items.REDSTONE_ORE, "Redstone");
            map.put(Items.DEEPSLATE_REDSTONE_ORE, "Redstone");
            map.put(Items.LAPIS_ORE, "Lapis");
            map.put(Items.DEEPSLATE_LAPIS_ORE, "Lapis");
            map.put(Items.DIAMOND_ORE, "Diamond");
            map.put(Items.DEEPSLATE_DIAMOND_ORE, "Diamond");
            map.put(Items.EMERALD_ORE, "Emerald");
            map.put(Items.DEEPSLATE_EMERALD_ORE, "Emerald");
            return Collections.unmodifiableMap(map);
        }

        static final Map<Item, String> HOSTS = Map.ofEntries(
                Map.entry(Items.DEEPSLATE_COAL_ORE, "deepslate"),
                Map.entry(Items.DEEPSLATE_IRON_ORE, "deepslate"),
                Map.entry(Items.DEEPSLATE_COPPER_ORE, "deepslate"),
                Map.entry(Items.DEEPSLATE_GOLD_ORE, "deepslate"),
                Map.entry(Items.DEEPSLATE_REDSTONE_ORE, "deepslate"),
                Map.entry(Items.DEEPSLATE_EMERALD_ORE, "deepslate"),
                Map.entry(Items.DEEPSLATE_LAPIS_ORE, "deepslate"),
                Map.entry(Items.DEEPSLATE_DIAMOND_ORE, "deepslate"),
                Map.entry(Items.NETHER_GOLD_ORE, "netherrack"),
                Map.entry(Items.NETHER_QUARTZ_ORE, "netherrack"),
                Map.entry(Items.ANCIENT_DEBRIS, "none"));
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
//? if >=1.21.1 {
        /*for (var entry : gregtech.content.registry.GTSpecialOreBlocks.all()) {
            if (entry.isBound() && entry.get() instanceof DenseOreBlock denseOre) {
                out.add(new DenseOre(entry.get(), denseOre.material().resolve()));
            }
        }
*///?} else {
        for (var entry : gregtech.content.registry.GTIconSetBlocks.all()) {
            if (entry.isPresent() && entry.get() instanceof DenseOreBlock denseOre) {
                out.add(new DenseOre(entry.get(), denseOre.material().resolve()));
            }
        }
//?}
        return out;
    }

    static String hostId(ItemStack stack) {
//? if >=1.21.1 {
        /*var properties = stack.getOrDefault(
                        net.minecraft.core.component.DataComponents.BLOCK_STATE,
                        net.minecraft.world.item.component.BlockItemStateProperties.EMPTY)
                .properties();
        return hostId(properties, StackData.read(stack));
*///?} else {
        return hostId(null, StackData.read(stack));
//?}
    }

    /** Pure host-id extraction; ignores stale {@code broken} keys and returns {@code ""} on malformed tags. */
    static String hostId(Map<String, String> properties, CompoundTag tag) {
        String host = properties == null ? null : properties.get("stone");
        if (host == null && tag != null) host = legacyHost(tag);
        if (host == null) return "stone";
        String retired = gregtech.content.block.stone.RetiredStoneIds.hostTarget(host);
        return retired != null ? retired : host;
    }

    private static String legacyHost(CompoundTag tag) {
        for (String key : List.of("BlockStateTag", "BlockEntityTag")) {
            if (!tag.contains(key)) continue;
            if (!tag.contains(key, Tag.TAG_COMPOUND)) return "";
            CompoundTag part = tag.getCompound(key);
            if (part.contains("stone")) return part.contains("stone", Tag.TAG_STRING) ? part.getString("stone") : "";
        }
        return null;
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

    private static ItemStack resolveStack(Form form, String materialName, int count) {
        GTMaterial mat = GTMaterialRegistry.get(materialName);
        if (mat == null || !mat.isValid() || count < 1) return ItemStack.EMPTY;
        GTMaterial resolved = mat.resolve();
        if (form == Form.BLOCK_DUST) return GTBlocks.getStack(BlockMaterialPrefix.blockDust, resolved);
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
        var independent = independentInputs();
        for (Candidate candidate : candidates()) {
            Item item = candidate.input().getItem();
            for (RecipeMap map : List.of(MachineRecipeMaps.Crusher, MachineRecipeMaps.Hammer)) {
                if (independent.contains(new Key(map, item))) continue;
                Machine machine = map == MachineRecipeMaps.Crusher ? Machine.CRUSHER : Machine.HAMMER;
                for (Recipe row : definitions(candidate, machine)) {
                    Recipe admitted = map.addRecipe(row);
                    if (admitted != null) remember(map, admitted);
                }
            }
        }
    }

    private static Collection<Candidate> candidates() {
        var out = new LinkedHashMap<Item, Candidate>();
        var materials = SharedOreWashingRows.liveMaterials();
        for (GTMaterial m : materials) {
            if (!eligibleMaterial(m)
                    || !MaterialPrefix.crushed.isValidFor(m)
                    || !MaterialPrefix.oreRaw.isValidFor(m)) continue;
            ItemStack raw = GTItems.getStack(MaterialPrefix.oreRaw, m, 1);
            if (!raw.isEmpty()) out.putIfAbsent(raw.getItem(), new Candidate(m, raw, NativeKind.RAW_ITEM));
        }
        for (GTMaterial m : materials) {
            if (!eligibleMaterial(m) || !MaterialPrefix.crushed.isValidFor(m)) continue;
            ItemStack ore = GTBlocks.getStack(BlockMaterialPrefix.ore, m);
            if (!ore.isEmpty()
                    && ore.getItem() instanceof BlockItem bi
                    && bi.getBlock() instanceof OreBlock block
                    && block.prefix() == BlockMaterialPrefix.ore
                    && block.material().resolve() == m) {
                out.putIfAbsent(ore.getItem(), new Candidate(m, ore, NativeKind.HOST_ORE));
            }
        }
        for (DenseOre dense : denseOreBlocks()) {
            GTMaterial m = dense.material();
            if (!eligibleMaterial(m)) continue;
            ItemStack stack = new ItemStack(dense.block());
            if (!stack.isEmpty()) out.putIfAbsent(stack.getItem(), new Candidate(m, stack, NativeKind.DENSE));
        }
        for (var entry : VanillaOres.MATERIALS.entrySet()) {
            GTMaterial m = GTMaterialRegistry.get(entry.getValue());
            if (m == null) continue;
            GTMaterial resolved = m.resolve();
            if (!eligibleMaterial(resolved)) continue;
            ItemStack stack = new ItemStack(entry.getKey());
            if (!stack.isEmpty()) out.putIfAbsent(stack.getItem(), new Candidate(resolved, stack, NativeKind.FIXED_STONE));
        }
        for (GTMaterial m : materials) {
            if (!eligibleMaterial(m)) continue;
            ItemStack block = GTBlocks.getStack(BlockMaterialPrefix.blockRaw, m);
            if (!block.isEmpty()
                    && block.getItem() instanceof BlockItem bi
                    && bi.getBlock() instanceof MaterialBlockLike physical
                    && physical.prefix() == BlockMaterialPrefix.blockRaw
                    && physical.material().resolve() == m) {
                out.putIfAbsent(block.getItem(), new Candidate(m, block, NativeKind.RAW_BLOCK));
            }
        }
        return out.values();
    }

    private static boolean eligibleMaterial(GTMaterial m) {
        return m != null
                && m.isValid()
                && !m.has(MaterialProperty.ANTIMATTER)
                && MaterialInfoRegistry.hasOreInput(m);
    }

    private static List<Recipe> definitions(Candidate candidate, Machine machine) {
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
                var hostIds = new HashSet<String>();
                for (OreHostStone host : hosts) hostIds.add(host.id());
                ItemStack representative = OreBlock.withStone(candidate.input(), block.stateFor(hosts.get(0)));
                Predicate<ItemStack> matches = stack -> hostIds.contains(hostId(stack));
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
        if (candidate.kind() == NativeKind.FIXED_STONE) {
            String host = VanillaOres.HOSTS.getOrDefault(candidate.input().getItem(), "stone");
            if (!"none".equals(host)) {
                var profile = OreHostFacts.hostProfile(host);
                if (profile != null) gangue.addAll(gangueList(profile));
            }
        }
        Result result = plan(
                new Request(machine, kind, input, false, gangue, capacity),
                SharedOreCrushingRows::hasDirect);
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
                PublishedMaterialFacts.target(resolved, MaterialProcessKeys.CRUSHING).amount()));
    }

    private static Recipe make(Machine machine, ItemStack input, Result result, Predicate<ItemStack> predicate) {
        var outputs = new ItemStack[result.slots().size()];
        var chances = new long[outputs.length];
        for (int i = 0; i < outputs.length; i++) {
            Slot slot = result.slots().get(i);
            chances[i] = slot.chance();
            outputs[i] = slot.stack() == null
                    ? ItemStack.EMPTY
                    : resolveStack(slot.stack().form(), slot.stack().material(), slot.stack().count());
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

    private static Set<Key> independentInputs() {
        Set<Key> result = new HashSet<>();
        for (RecipeMap map : List.of(MachineRecipeMaps.Crusher, MachineRecipeMaps.Hammer)) {
            for (Recipe row : map.recipeRows) {
                if (!row.fakeRecipe) {
                    for (ItemStack input : row.itemInputs) {
                        if (input != null && !input.isEmpty()) result.add(new Key(map, input.getItem()));
                    }
                }
            }
        }
        return result;
    }
}
