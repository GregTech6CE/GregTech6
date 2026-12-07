package gregtech.content.recipe;

import static gregtech.content.recipe.SourceOreCrushingRules.*;

import gregtech.api.addon.material.MaterialProcessKeys;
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

/**
 * Dynamic Crusher and Hammer ore-crushing producer for GT6 ore blocks, dense ores, raw ores,
 * raw blocks, and vanilla ores. Captures OPL baseline identities so static/addon/tag overrides
 * take precedence cleanly on reload.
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

    private static final class Group {
        final Candidate candidate;
        final RecipeMap map;
        Recipe original;

        Group(Candidate candidate, RecipeMap map) {
            this.candidate = candidate;
            this.map = map;
        }
    }

    private static final class VanillaOres {
        static final Map<Item, String> MATERIALS = Map.ofEntries(
                Map.entry(Items.COAL_ORE, "Coal"),
                Map.entry(Items.DEEPSLATE_COAL_ORE, "Coal"),
                Map.entry(Items.IRON_ORE, "Iron"),
                Map.entry(Items.DEEPSLATE_IRON_ORE, "Iron"),
                Map.entry(Items.COPPER_ORE, "Copper"),
                Map.entry(Items.DEEPSLATE_COPPER_ORE, "Copper"),
                Map.entry(Items.GOLD_ORE, "Gold"),
                Map.entry(Items.DEEPSLATE_GOLD_ORE, "Gold"),
                Map.entry(Items.REDSTONE_ORE, "Redstone"),
                Map.entry(Items.DEEPSLATE_REDSTONE_ORE, "Redstone"),
                Map.entry(Items.EMERALD_ORE, "Emerald"),
                Map.entry(Items.DEEPSLATE_EMERALD_ORE, "Emerald"),
                Map.entry(Items.LAPIS_ORE, "Lapis"),
                Map.entry(Items.DEEPSLATE_LAPIS_ORE, "Lapis"),
                Map.entry(Items.DIAMOND_ORE, "Diamond"),
                Map.entry(Items.DEEPSLATE_DIAMOND_ORE, "Diamond"),
                Map.entry(Items.NETHER_GOLD_ORE, "Gold"),
                Map.entry(Items.NETHER_QUARTZ_ORE, "NetherQuartz"),
                Map.entry(Items.ANCIENT_DEBRIS, "AncientDebris"));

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

    private static final OreHostFacts.HostProfile TUFF_PROFILE =
            new OreHostFacts.HostProfile("oreTuff", null, 0, false);

    private static final Map<Key, Group> GROUPS = new LinkedHashMap<>();
    private static final IdentityHashMap<RecipeMap, Set<Recipe>> OWNED = new IdentityHashMap<>();
    private static final Set<Recipe> ORIGINALS = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final List<Deferred> DEFERRED = new ArrayList<>();
    private static boolean begun;
    private static boolean sealed;

    public record Deferred(String material, String kind, String map, String reason) {}

    static void begin() {
        if (begun) throw new IllegalStateException("Crushing capture initialized twice");
        begun = true;
    }

    static Candidate candidate(GTMaterial material, ItemStack input, boolean raw) {
        if (!begun || sealed) throw new IllegalStateException("Crushing capture is not open");
        return detectCandidate(material, input, raw);
    }

    static Candidate detectCandidate(GTMaterial material, ItemStack input, boolean raw) {
        if (material == null || !material.isValid() || input == null || input.isEmpty() || input.getCount() != 1)
            return null;
        GTMaterial resolved = material.resolve();
        if (!resolved.isValid()
                || resolved.has(MaterialProperty.ANTIMATTER)
                || !MaterialInfoRegistry.hasOreInput(resolved)) return null;
        NativeKind kind = detectKind(resolved, input, raw);
        return kind == null ? null : new Candidate(resolved, input, kind);
    }

    private static NativeKind detectKind(GTMaterial material, ItemStack input, boolean raw) {
        if (raw) {
            ItemStack rawStack = GTItems.getStack(MaterialPrefix.oreRaw, material, 1);
            return !rawStack.isEmpty() && rawStack.getItem() == input.getItem() ? NativeKind.RAW_ITEM : null;
        }
        String vanillaMaterial = VanillaOres.MATERIALS.get(input.getItem());
        if (vanillaMaterial != null) {
            return material.getName().equals(vanillaMaterial) ? NativeKind.FIXED_STONE : null;
        }
        if (!(input.getItem() instanceof BlockItem item)) return null;
        var block = item.getBlock();
        if (block instanceof OreBlock ore
                && ore.prefix() == BlockMaterialPrefix.ore
                && ore.material().resolve() == material) return NativeKind.HOST_ORE;
        if (block instanceof MaterialBlockLike physical
                && physical.prefix() == BlockMaterialPrefix.blockRaw
                && physical.material().resolve() == material) return NativeKind.RAW_BLOCK;
        if (block instanceof DenseOreBlock dense && dense.material().resolve() == material)
            return NativeKind.DENSE;
        return null;
    }

    static void capture(Candidate candidate, RecipeMap map, Recipe accepted) {
        if (candidate == null) return;
        if (sealed) throw new IllegalStateException("Crushing definitions sealed");
        Key key = new Key(map, candidate.input().getItem());
        Group group = GROUPS.computeIfAbsent(key, ignored -> new Group(candidate, map));
        if (accepted != null) {
            if (group.original != null && group.original != accepted)
                throw new IllegalStateException("Duplicate accepted OPL crushing input");
            group.original = accepted;
            ORIGINALS.add(accepted);
            remember(map, accepted);
        }
    }

    static void seal() {
        if (!begun || sealed) throw new IllegalStateException("Invalid crushing seal");
        Set<GTMaterial> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            GTMaterial m = material.resolve();
            if (!seen.add(m)) continue;
            ItemStack block = GTBlocks.getStack(BlockMaterialPrefix.blockRaw, m);
            Candidate candidate = detectCandidate(m, block, false);
            if (candidate == null || candidate.kind() != NativeKind.RAW_BLOCK) continue;
            capture(candidate, MachineRecipeMaps.Crusher, null);
            capture(candidate, MachineRecipeMaps.Hammer, null);
        }
        sealed = true;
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
        return host == null ? "stone" : host;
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

    /** Captured originals remain excluded even while their dynamic replacements are currently live. */
    public static Set<Recipe> baselineExcluded() {
        Set<Recipe> result = Collections.newSetFromMap(new IdentityHashMap<>());
        result.addAll(ORIGINALS);
        result.addAll(owned());
        return Collections.unmodifiableSet(result);
    }

    public static List<Deferred> deferred() {
        return List.copyOf(DEFERRED);
    }

    private static void clearOwned() {
        OWNED.forEach((map, rows) -> rows.forEach(map::unlink));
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
        var independent = independentInputs();
        for (Group group : GROUPS.values()) {
            Key key = new Key(group.map, group.candidate.input().getItem());
            if (independent.contains(key)) {
                defer(group, "independent-same-item-row");
                continue;
            }
            Machine machine = group.map == MachineRecipeMaps.Crusher ? Machine.CRUSHER : Machine.HAMMER;
            List<Recipe> planned = definitions(group.candidate, machine);
            Admission admission = admitGroup(group.map, planned);
            for (Recipe row : admission.accepted()) remember(group.map, row);
            if (!admission.committed()) defer(group, "normal-admission-rollback");
        }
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
                OreHostFacts.HostProfile profile =
                        host == OreHostStone.TUFF ? TUFF_PROFILE : OreHostFacts.hostProfile(host.id());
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

    private static boolean hasByproduct(gregtech.api.addon.material.OreProcessingRule oreRule, String targetName) {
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

    private static void defer(Group group, String reason) {
        DEFERRED.add(new Deferred(
                group.candidate.material().getName(), group.candidate.kind().name(), group.map.internalName, reason));
    }

    record Admission(boolean committed, List<Recipe> accepted) {
        Admission {
            accepted = List.copyOf(accepted);
        }
    }

    static Admission admitGroup(RecipeMap map, List<Recipe> planned) {
        var accepted = new ArrayList<Recipe>();
        try {
            for (Recipe row : planned) {
                Recipe admitted = map.addRecipe(row);
                if (admitted == null) {
                    accepted.forEach(map::unlink);
                    return new Admission(false, List.of());
                }
                accepted.add(admitted);
            }
            return new Admission(true, accepted);
        } catch (RuntimeException | Error failure) {
            accepted.forEach(map::unlink);
            throw failure;
        }
    }
}
