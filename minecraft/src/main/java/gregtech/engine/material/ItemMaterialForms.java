package gregtech.engine.material;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.block.BlackSandBlock;
import gregtech.content.block.DenseOreBlock;
import gregtech.content.block.MaterialBlockLike;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.block.energy.ElectricWireBlock;
import gregtech.content.block.energy.SignalWireBlock;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.BlockPrefixRegistry;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/** Process-static declarations and one replaceable generation of imported form identities. */
public final class ItemMaterialForms {
    private ItemMaterialForms() {}

    public enum Origin {
        EXPLICIT,
        UNIFICATION,
        TAG
    }

    /** A single declaration may have aliases. Every projection keeps the same resolved identities. */
    private record Binding(Origin origin, List<FormIdentity> identities, List<FormIdentity> items) {
        static Binding of(Origin origin, List<FormIdentity> identities) {
            var all = List.copyOf(identities);
            var items = all.stream().filter(form -> form.prefix() != null).toList();
            return new Binding(origin, all, items);
        }

        boolean usable() {
            return identities.get(0).material().isValid();
        }

        FormIdentity primary() {
            return identities.get(0);
        }
    }

    private record Index(
            Map<Item, Binding> entries,
            Map<FormIdentity.Key, List<Item>> aliases,
            Map<Item, List<FormIdentity.Key>> conflicts) {}

    private static final Map<Item, Binding> declarations = new IdentityHashMap<>();
    private static volatile Index nativeIndex;
    private static volatile Index current;
    private static volatile long revision;

    /** Cache invalidation token; even rollback must invalidate work done in a failed generation. */
    public static long revision() {
        return revision;
    }

    private static Map<FormIdentity.Key, Item> preferred = Map.of();

    /** Explicit bindings outside the material item/block catalogs (planks, pipes, food and JSON). */
    public static synchronized void register(Item item, MaterialPrefix prefix, GTMaterial material) {
        declare(item, Origin.EXPLICIT, List.of(FormIdentity.item(prefix, material)));
    }

    private static void declare(Item item, Origin origin, List<FormIdentity> identities) {
        if (nativeIndex != null) throw new IllegalStateException("Item form registration is closed");
        if (item == Items.AIR || identities.isEmpty()) return;
        var previous = declarations.get(item);
        if (previous != null) {
            if (previous.origin() == origin) {
                if (previous.identities().equals(identities)) return;
                throw new IllegalStateException("Conflicting " + origin + " forms for "
                        + BuiltInRegistries.ITEM.getKey(item) + ": " + previous.identities() + " vs " + identities);
            }
            if (previous.origin() == Origin.EXPLICIT) return;
        }
        declarations.put(item, Binding.of(origin, identities));
    }

    /** Bind after the native registries and explicit form producers, before recipe generation. */
    public static synchronized void freeze() {
        if (nativeIndex != null) return;
        var targets = new HashMap<FormIdentity.Key, Item>();
        for (var definition : VanillaUnificationDefinitions.entries()) {
            String path = definition.itemPath();
            var material = GTMaterialRegistry.get(definition.materialName()).resolve();
            if (!material.isValid()) continue;
            var forms = new ArrayList<FormIdentity>();
            if (definition.prefix() != null) {
                forms.add(FormIdentity.item(definition.prefix(), material));
                for (var extra : definition.extraPrefixes()) forms.add(FormIdentity.item(extra, material));
            } else {
                String name = switch (VanillaUnificationDefinitions.oreInputKind(path)) {
                    case ORE -> VanillaUnificationDefinitions.vanillaOreForm(path);
                    case RAW_METAL -> "rawVanilla";
                    case RAW_METAL_BLOCK -> "blockRawVanilla";
                    default -> null;
                };
                if (name != null) {
                    // Host keys on vanilla ores do not grant the corresponding GT processing prefix.
                    var host = switch (name) {
                        case "oreVanillastone" -> OreHostStone.STONE;
                        case "oreDeepslate" -> OreHostStone.DEEPSLATE;
                        case "oreNetherrack" -> OreHostStone.NETHERRACK;
                        default -> null;
                    };
                    forms.add(
                            host == null
                                    ? FormIdentity.named(name, material, Map.of())
                                    : FormIdentity.ore(
                                            name,
                                            material,
                                            null,
                                            host.id(),
                                            GTMaterialRegistry.get(host.materialName())));
                }
            }
            unify(path, forms, targets);
        }
        for (var target : VanillaUnificationDefinitions.blockTargets()) {
            var material = GTMaterialRegistry.get(target.materialName()).resolve();
            if (material.isValid())
                unify(
                        target.itemPath(),
                        List.of(FormIdentity.block(BlockPrefixRegistry.byName(target.blockPrefix()), material)),
                        targets);
        }
        var planks = new ArrayList<Item>();
        for (var item : BuiltInRegistries.ITEM) {
            if (item instanceof MaterialFormItem form) register(item, form.getPrefix(), form.getMaterial());
            if (!(item instanceof BlockItem block)) continue;
            var identity = blockIdentity(block);
            if (identity != null) declare(item, Origin.EXPLICIT, List.of(identity));
            var binding = declarations.get(item);
            if (binding != null && !binding.items().isEmpty()) {
                var form = binding.items().get(0);
                if (form.prefix() == MaterialPrefix.plate && form.material().has(MaterialProperty.WOOD))
                    planks.add(item);
            }
        }
        planks.sort(Comparator.comparing((Item item) ->
                        !BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft"))
                .thenComparing(item -> BuiltInRegistries.ITEM.getKey(item).toString()));
        for (var item : planks)
            targets.putIfAbsent(declarations.get(item).primary().key(), item);
        targets.putIfAbsent(new FormIdentity.Key("plate", "Wood"), Items.OAK_PLANKS);
        preferred = Map.copyOf(targets);
        nativeIndex = index(declarations);
        current = nativeIndex;
        revision++;
        declarations.clear();
    }

    private static void unify(String path, List<FormIdentity> forms, Map<FormIdentity.Key, Item> targets) {
        if (forms.isEmpty()) return;
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(path));
        if (item == Items.AIR) return;
        declare(item, Origin.UNIFICATION, forms);
        for (var identity : forms)
            if (!FormIdentity.STANDARD_ORES.contains(identity.name())) targets.putIfAbsent(identity.key(), item);
    }

    private static FormIdentity blockIdentity(BlockItem item) {
        var block = item.getBlock();
        if (block instanceof DenseOreBlock dense) return FormIdentity.item(MaterialPrefix.oreDense, dense.material());
        if (block instanceof MaterialBlockLike material)
            return FormIdentity.block(material.prefix(), material.material());
        if (block instanceof BlackSandBlock sand)
            return FormIdentity.block(BlockMaterialPrefix.blockDust, sand.material());
        if (block instanceof ElectricWireBlock wire)
            return FormIdentity.named(
                    FormIdentity.wireName(wire.spec().size(), wire.spec().insulated()),
                    wire.spec().material(),
                    Map.of());
        if (block instanceof SignalWireBlock signal)
            return FormIdentity.named(FormIdentity.wireName(1, signal.insulated()), signal.material(), Map.of());
        return null;
    }

    /** Registry order for primary aliases, then secondary aliases (the first item is the output fallback). */
    private static Index index(Map<Item, Binding> entries) {
        var aliases = new HashMap<FormIdentity.Key, List<Item>>();
        var extras = new ArrayList<Item>();
        for (var item : BuiltInRegistries.ITEM) {
            var binding = entries.get(item);
            if (binding == null || !binding.usable()) continue;
            aliases.computeIfAbsent(binding.primary().key(), ignored -> new ArrayList<>())
                    .add(item);
            if (binding.identities().size() > 1) extras.add(item);
        }
        for (var item : extras) {
            var keys = entries.get(item).identities();
            for (int i = 1; i < keys.size(); i++)
                aliases.computeIfAbsent(keys.get(i).key(), ignored -> new ArrayList<>())
                        .add(item);
        }
        aliases.replaceAll((form, values) -> List.copyOf(values));
        return new Index(Map.copyOf(entries), Map.copyOf(aliases), Map.of());
    }

    private static long generation;

    public static final class Checkpoint {
        private final long previousGeneration = generation;
        private final Index previous = current;
        private boolean restored;

        private Checkpoint() {}
    }

    public static synchronized Checkpoint beginTagGeneration() {
        var checkpoint = new Checkpoint();
        generation++;
        current = nativeIndex;
        revision++;
        return checkpoint;
    }

    public static synchronized void restoreTagGeneration(Checkpoint checkpoint) {
        if (checkpoint.restored || generation != checkpoint.previousGeneration + 1)
            throw new IllegalStateException("Form checkpoint has already been restored or is stale");
        checkpoint.restored = true;
        generation = checkpoint.previousGeneration;
        current = checkpoint.previous;
        revision++;
    }

    /** Only affected reverse lists are rebuilt. Primary aliases precede secondary aliases, as in index(). */
    public static synchronized void publishTags(ItemFormTags.Import imported) {
        var entries = new IdentityHashMap<Item, Binding>();
        var changed = new HashMap<FormIdentity.Key, List<Item>>();
        imported.forms().forEach((item, identity) -> {
            if (!identity.material().isValid() || nativeIndex.entries().containsKey(item)) return;
            var key = identity.key();
            if (!ItemFormTags.admitted(key)) return;
            entries.put(item, Binding.of(Origin.TAG, List.of(identity)));
            changed.computeIfAbsent(
                            key, form -> new ArrayList<>(nativeIndex.aliases().getOrDefault(form, List.of())))
                    .add(item);
        });
        var aliases = new HashMap<>(nativeIndex.aliases());
        changed.forEach((key, values) -> {
            values.sort(Comparator.comparing((Item item) -> {
                        var binding = nativeIndex.entries().get(item);
                        return binding != null && !binding.primary().key().equals(key);
                    })
                    .thenComparingInt(BuiltInRegistries.ITEM::getId));
            aliases.put(key, List.copyOf(values));
        });
        current = new Index(Map.copyOf(entries), Map.copyOf(aliases), imported.conflicts());
        revision++;
    }

    static boolean tagsPublished() {
        var index = current;
        return index != null && index != nativeIndex;
    }

    public static List<FormIdentity.Key> conflicts(Item item) {
        var index = current;
        return index == null ? List.of() : index.conflicts().getOrDefault(item, List.of());
    }

    public static Map<FormIdentity.Key, List<Item>> nativeAliases() {
        return nativeIndex.aliases();
    }

    public static Map<FormIdentity.Key, List<Item>> aliases() {
        return current.aliases();
    }

    private static Binding binding(Item item, Index index) {
        if (index != null) {
            var binding = nativeIndex.entries().get(item);
            return binding != null || index == nativeIndex
                    ? binding
                    : index.entries().get(item);
        }
        synchronized (ItemMaterialForms.class) {
            return nativeIndex == null
                    ? declarations.get(item)
                    : nativeIndex.entries().get(item);
        }
    }

    public static Origin origin(Item item) {
        var binding = binding(item, current);
        return binding == null ? null : binding.origin();
    }

    /** Registry-backed items only. An explicit non-native declaration or tag is not a native item. */
    public static FormIdentity nativeItemForm(Item item) {
        if (!(item instanceof MaterialFormItem nativeItem)) return null;
        var binding = binding(item, nativeIndex);
        if (binding != null) return binding.primary();
        // Model and pack construction can run before common setup seals the declarations.
        return nativeIndex == null ? FormIdentity.item(nativeItem.getPrefix(), nativeItem.getMaterial()) : null;
    }

    public static FormIdentity nativeItemForm(ItemStack stack) {
        if (stack.isEmpty() || stack.isDamaged()) return null;
        var form = nativeItemForm(stack.getItem());
        return form != null && form.material().isValid() ? form : null;
    }

    /** Native block policy for consumers that need GT block behavior, not just a vanilla alias. */
    public static FormIdentity nativeBlockForm(Item item) {
        if (!(item instanceof BlockItem block) || !(block.getBlock() instanceof MaterialBlockLike)) return null;
        var binding = binding(item, nativeIndex);
        return binding != null ? binding.primary() : nativeIndex == null ? blockIdentity(block) : null;
    }

    /** Block registration and model stitching can run before the block has an item. */
    public static FormIdentity nativeBlockForm(Block block) {
        if (!(block instanceof MaterialBlockLike material)) return null;
        if (nativeIndex != null) {
            var item = block.asItem();
            if (item != Items.AIR) return nativeBlockForm(item);
        }
        return FormIdentity.block(material.prefix(), material.material());
    }

    /** Static reverse lookup used by generated packs; never includes imported tag members. */
    public static List<Item> registeredItems(String name, GTMaterial material) {
        var index = nativeIndex;
        if (index == null) throw new IllegalStateException("Static forms are not frozen");
        return index.aliases()
                .getOrDefault(new FormIdentity.Key(name, material.resolve().getName()), List.of());
    }

    public static boolean hasRegisteredForm(MaterialPrefix prefix, GTMaterial material) {
        return !registeredItems(prefix.getName(), material).isEmpty();
    }

    public static List<FormIdentity> registeredIdentities(Item item) {
        var binding = binding(item, nativeIndex);
        return binding == null ? List.of() : binding.identities();
    }

    /** Declared item prefixes, including explicit Empty placeholders but never a previous generation's tags. */
    public static List<FormIdentity> registeredForms(Item item) {
        var binding = binding(item, nativeIndex);
        return binding == null ? List.of() : binding.items();
    }

    /** Usable catalog identities; use the stack overload for host-dependent ore variants. */
    public static List<FormIdentity> forms(Item item) {
        var binding = binding(item, current);
        return binding == null || !binding.usable() ? List.of() : binding.identities();
    }

    public static List<FormIdentity> itemForms(Item item) {
        var binding = binding(item, current);
        if (binding == null || !binding.usable()) return List.of();
        return binding.items();
    }

    public static List<FormIdentity> itemForms(ItemStack stack) {
        return stack.isEmpty() || stack.isDamaged() ? List.of() : itemForms(stack.getItem());
    }

    public static FormIdentity itemForm(Item item) {
        var forms = itemForms(item);
        return forms.isEmpty() ? null : forms.get(0);
    }

    public static FormIdentity itemForm(ItemStack stack) {
        var forms = itemForms(stack);
        return forms.isEmpty() ? null : forms.get(0);
    }

    /** Item-level processing discriminator, not proof that a stack is a usable or pure component. */
    public static MaterialPrefix processingPrefix(Item item) {
        var binding = binding(item, current);
        if (binding == null) return null;
        if (!binding.items().isEmpty()) return binding.items().get(0).prefix();
        // Standard GT ore uses the block key "ore" and a two-unit stone-ore processing policy.
        return binding.primary().blockPrefix() == BlockMaterialPrefix.ore ? MaterialPrefix.oreVanillastone : null;
    }

    /** Complete identities, including Empty and host rock, independent of damage and recovery amounts. */
    public static List<FormIdentity> identities(ItemStack stack) {
        if (stack.isEmpty()) return List.of();
        var binding = binding(stack.getItem(), current);
        if (binding == null) return List.of();
        if (stack.getItem() instanceof BlockItem block && block.getBlock() instanceof OreBlock) {
            var host = OreBlock.stoneOfStack(stack);
            var key = host.isBedrock()
                    ? "oreBedrock"
                    : host.isSediment() ? "oreDust" : binding.primary().name();
            var base = binding.primary();
            return List.of(FormIdentity.ore(
                    key, base.material(), base.blockPrefix(), host.id(), GTMaterialRegistry.get(host.materialName())));
        }
        return binding.identities();
    }

    /** Recipe and component queries retain roles, but never admit Empty or a damaged stack. */
    public static List<FormIdentity> forms(ItemStack stack) {
        if (stack.isEmpty() || stack.isDamaged()) return List.of();
        var forms = identities(stack);
        return forms.isEmpty() || !forms.get(0).material().isValid() ? List.of() : forms;
    }

    public static FormIdentity form(ItemStack stack) {
        var forms = forms(stack);
        return forms.isEmpty() ? null : forms.get(0);
    }

    public static boolean matches(String prefix, String material, ItemStack stack) {
        return matches(new FormIdentity.Key(prefix, material), stack);
    }

    public static boolean matches(FormIdentity.Key key, ItemStack stack) {
        for (var form : forms(stack)) if (form.key().equals(key)) return true;
        return false;
    }

    /** Optional source forms supplied by another mod, without manufacturing a GT item for them. */
    public static ItemStack stack(String prefix, GTMaterial material, int count) {
        return stack(aliases(), prefix, material, count);
    }

    public static ItemStack stack(
            Map<FormIdentity.Key, List<Item>> aliases, String prefix, GTMaterial material, int count) {
        var items = aliases.get(new FormIdentity.Key(prefix, material.resolve().getName()));
        return items == null || items.isEmpty() ? ItemStack.EMPTY : new ItemStack(items.get(0), count);
    }

    public static boolean contains(String prefix) {
        return aliases().keySet().stream().anyMatch(form -> form.prefix().equals(prefix));
    }

    static Item preferred(FormIdentity.Key form) {
        return preferred.get(form);
    }
}
