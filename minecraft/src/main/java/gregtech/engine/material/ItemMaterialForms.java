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
import gregtech.engine.material.form.FormIndex;
import gregtech.engine.material.form.FormIndex.Binding;
import gregtech.engine.material.form.FormResolution;
import gregtech.engine.material.form.FormResolution.Declaration;
import gregtech.engine.material.form.FormResolution.Priority;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.BlockPrefixRegistry;
import java.util.*;
import java.util.function.Function;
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
        NATIVE,
        EXPLICIT,
        ADDON,
        UNIFICATION,
        PACK,
        TAG
    }

    private static final Map<Item, List<Declaration<Binding>>> declarations = new IdentityHashMap<>();
    private static volatile FormIndex nativeIndex;

    static FormIndex baseline() {
        return nativeIndex;
    }

    private static FormIndex view() {
        return MaterialGeneration.forms(nativeIndex);
    }

    private static Map<FormIdentity.Key, Item> preferred = Map.of();

    public static long revision() {
        return MaterialGeneration.revision();
    }

    public static synchronized void register(Item item, MaterialPrefix prefix, GTMaterial material) {
        declare(item, Origin.EXPLICIT, FormIdentity.item(prefix, material), null, "builtin");
    }

    public static synchronized void registerAddon(
            Item item, FormIdentity form, Function<ItemStack, FormIdentity> extractor, String source) {
        declare(item, Origin.ADDON, form, extractor, source);
    }

    public static Origin registeredOrigin(Item item) {
        var binding = binding(item, nativeIndex);
        return binding == null ? null : binding.origin();
    }

    private static void declare(
            Item item, Origin origin, FormIdentity form, Function<ItemStack, FormIdentity> extractor, String source) {
        if (nativeIndex != null) throw new IllegalStateException("Item form registration is closed");
        if (item == Items.AIR) return;
        var priority = origin == Origin.UNIFICATION ? Priority.UNIFICATION : Priority.EXPLICIT;
        declarations
                .computeIfAbsent(item, ignored -> new ArrayList<>())
                .add(new Declaration<>(
                        priority,
                        source + ":" + BuiltInRegistries.ITEM.getKey(item),
                        Optional.of(new Binding(origin, form, extractor))));
    }

    public static synchronized void freeze() {
        if (nativeIndex != null) return;
        var targets = new HashMap<FormIdentity.Key, Item>();
        for (var definition : VanillaUnificationDefinitions.entries()) {
            String path = definition.itemPath();
            var material = GTMaterialRegistry.get(definition.materialName()).resolve();
            if (!material.isValid()) continue;
            if (definition.prefix() != null) {
                unify(path, FormIdentity.item(definition.prefix(), material), targets);
                continue;
            }
            if (path.equals("flint")) {
                // A crafting gem, but the vanilla composition declaration has no prefix.
                unify(path, FormIdentity.item(MaterialPrefix.gem, material), targets);
                continue;
            }
            switch (VanillaUnificationDefinitions.oreInputKind(path)) {
                case ORE -> {
                    String host = switch (VanillaUnificationDefinitions.vanillaOreForm(path)) {
                        case "oreDeepslate" -> "deepslate";
                        case "oreNetherrack" -> "netherrack";
                        default -> "stone";
                    };
                    unify(path, FormIdentity.ore("ore", material, null, host), targets);
                }
                case RAW_METAL -> unify(path, FormIdentity.named("rawVanilla", material, Map.of()), targets);
                case RAW_METAL_BLOCK -> unify(path, FormIdentity.named("blockRawVanilla", material, Map.of()), targets);
                default -> {}
            }
        }
        for (var target : VanillaUnificationDefinitions.blockTargets()) {
            var material = GTMaterialRegistry.get(target.materialName()).resolve();
            if (material.isValid())
                unify(
                        target.itemPath(),
                        FormIdentity.block(BlockPrefixRegistry.byName(target.blockPrefix()), material),
                        targets);
        }
        var planks = new ArrayList<Item>();
        for (var item : BuiltInRegistries.ITEM) {
            if (item instanceof MaterialFormItem form) declare(item, Origin.NATIVE, form.declaredForm(), null, "item");
            if (!(item instanceof BlockItem block)) continue;
            var identity = blockIdentity(block);
            if (identity == null) continue;
            if (block.getBlock() instanceof OreBlock) {
                var base = FormIdentity.ore(identity.name(), identity.material(), identity.blockPrefix(), "stone");
                declare(
                        item,
                        Origin.NATIVE,
                        base,
                        stack -> {
                            var host = OreBlock.validHost(stack);
                            if (host == null) return null;
                            return host == OreHostStone.STONE
                                    ? base
                                    : FormIdentity.ore(base.name(), base.material(), base.blockPrefix(), host.id());
                        },
                        "ore");
            } else declare(item, Origin.NATIVE, identity, null, "block");
        }
        var entries = new IdentityHashMap<Item, Binding>();
        declarations.forEach((item, declarations) -> {
            // Keep the native provenance when another contributor repeats the same declaration.
            record Definition(FormIdentity form, Function<ItemStack, FormIdentity> extractor) {}
            declarations.sort(
                    Comparator.comparing(d -> d.binding().orElseThrow().origin()));
            var binding = FormResolution.resolve(declarations, b -> new Definition(b.base(), b.extractor()))
                    .binding()
                    .orElseThrow();
            entries.put(item, binding);
            var form = binding.base();
            if (item instanceof BlockItem
                    && form.prefix() == MaterialPrefix.plate
                    && form.material().has(MaterialProperty.WOOD)) planks.add(item);
        });
        planks.sort(Comparator.comparing((Item item) ->
                        !BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft"))
                .thenComparing(item -> BuiltInRegistries.ITEM.getKey(item).toString()));
        for (var item : planks) targets.putIfAbsent(entries.get(item).base().key(), item);
        targets.putIfAbsent(new FormIdentity.Key("plate", "Wood"), Items.OAK_PLANKS);
        preferred = Map.copyOf(targets);
        nativeIndex = index(entries, Map.of());
        declarations.clear();
    }

    private static void unify(String path, FormIdentity identity, Map<FormIdentity.Key, Item> targets) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(path));
        if (item == Items.AIR) return;
        declare(item, Origin.UNIFICATION, identity, null, "vanilla");
        if (identity.hostId() == null) targets.putIfAbsent(identity.key(), item);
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

    /** Only this concrete, unmodified plate declaration has the additional input use. */
    public static boolean acceptsAlias(Item item, FormIdentity identity, String requested) {
        return item == Items.GLASS_PANE
                && identity != null
                && identity.roles().isEmpty()
                && VanillaUnificationDefinitions.acceptsPane(
                        identity.name(), identity.key().material(), requested);
    }

    private static FormIndex index(Map<Item, Binding> entries, Map<Item, List<FormIdentity.Key>> conflicts) {
        var aliases = new HashMap<FormIdentity.Key, List<Item>>();
        for (var item : BuiltInRegistries.ITEM) {
            var binding = entries.get(item);
            if (binding == null || !binding.base().material().isValid()) continue;
            aliases.computeIfAbsent(binding.base().key(), ignored -> new ArrayList<>())
                    .add(item);
        }
        var pane = entries.get(Items.GLASS_PANE);
        if (pane != null && acceptsAlias(Items.GLASS_PANE, pane.base(), "plateGem"))
            aliases.computeIfAbsent(new FormIdentity.Key("plateGem", "Glass"), ignored -> new ArrayList<>())
                    .add(Items.GLASS_PANE);
        return new FormIndex(entries, aliases, conflicts);
    }

    public static ItemFormTags.Import publishTags() {
        var imported =
                ItemFormTags.collect(MaterialGeneration.overrides().decisions().keySet());
        publishTags(imported);
        return imported;
    }

    public static synchronized void publishTags(ItemFormTags.Import imported) {
        var entries = new IdentityHashMap<>(nativeIndex.entries());
        imported.forms().forEach((item, identity) -> {
            if (identity.material().isValid()) entries.putIfAbsent(item, new Binding(Origin.TAG, identity, null));
        });
        MaterialGeneration.overrides().decisions().forEach((item, decision) -> {
            var registered = registeredOrigin(item);
            if (registered != null && registered != Origin.UNIFICATION) return;
            if (decision.isEmpty()) entries.remove(item);
            else entries.put(item, new Binding(Origin.PACK, decision.get(), null));
        });
        MaterialGeneration.stageForms(index(entries, imported.conflicts()));
    }

    static boolean tagsPublished() {
        var index = view();
        return index != null && index != nativeIndex;
    }

    public static List<FormIdentity.Key> conflicts(Item item) {
        var index = view();
        return index == null ? List.of() : index.conflicts().getOrDefault(item, List.of());
    }

    public static Map<FormIdentity.Key, List<Item>> nativeAliases() {
        return nativeIndex.aliases();
    }

    public static Map<FormIdentity.Key, List<Item>> aliases() {
        return view().aliases();
    }

    private static Binding binding(Item item, FormIndex index) {
        return index == null ? null : index.entries().get(item);
    }

    public static Origin origin(Item item) {
        var binding = binding(item, view());
        return binding == null ? null : binding.origin();
    }

    public static boolean isNative(Item item) {
        return origin(item) == Origin.NATIVE;
    }

    public static boolean dynamic(Item item) {
        var binding = binding(item, view());
        return binding != null && binding.extractor() != null;
    }

    /** Bound identity in this generation, excluding vanilla aliases and inferred tag membership. */
    public static FormIdentity declaredForm(Item item) {
        var binding = binding(item, view());
        if (binding == null || binding.origin() == Origin.UNIFICATION || binding.origin() == Origin.TAG) return null;
        return binding.base();
    }

    public static FormIdentity formOf(Item item) {
        var binding = binding(item, view());
        return binding == null ? null : binding.base();
    }

    public static FormIdentity formOf(ItemStack stack) {
        var index = view();
        return index == null ? null : index.formOf(stack);
    }

    public static FormIdentity usableFormOf(ItemStack stack) {
        var index = view();
        return index == null ? null : index.usableFormOf(stack);
    }

    private static FormIdentity usable(FormIdentity form) {
        return form != null && form.material().isValid() ? form : null;
    }

    private static FormIdentity itemPrefix(FormIdentity form) {
        return form != null && form.prefix() != null ? form : null;
    }

    /** Registry-backed items only. An explicit non-native declaration or tag is not a native item. */
    public static FormIdentity nativeItemForm(Item item) {
        if (!(item instanceof MaterialFormItem nativeItem)) return null;
        var binding = binding(item, nativeIndex);
        if (binding != null) return binding.origin() == Origin.NATIVE ? binding.base() : null;
        // Model and pack construction can run before common setup seals the declarations.
        return nativeIndex == null ? nativeItem.declaredForm() : null;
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
        return binding != null ? binding.base() : nativeIndex == null ? blockIdentity(block) : null;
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

    /** A declaration alone never grants native wire weight, placement or output ownership. */
    public static Item nativeWire(String name, GTMaterial material) {
        for (var item : registeredItems(name, material)) if (registeredOrigin(item) == Origin.NATIVE) return item;
        return null;
    }

    public static boolean hasRegisteredForm(MaterialPrefix prefix, GTMaterial material) {
        return !registeredItems(prefix.getName(), material).isEmpty();
    }

    public static FormIdentity registeredForm(Item item) {
        var binding = binding(item, nativeIndex);
        return binding == null ? null : binding.base();
    }

    public static List<FormIdentity> registeredForms(Item item) {
        var form = itemPrefix(registeredForm(item));
        return form == null ? List.of() : List.of(form);
    }

    public static FormIdentity itemForm(Item item) {
        return itemPrefix(usable(formOf(item)));
    }

    public static FormIdentity itemForm(ItemStack stack) {
        return itemPrefix(usableFormOf(stack));
    }

    public static MaterialPrefix processingPrefix(Item item) {
        var form = formOf(item);
        if (form == null) return null;
        return isNative(item) && form.blockPrefix() == BlockMaterialPrefix.ore
                ? MaterialPrefix.oreVanillastone
                : form.prefix();
    }

    public static boolean matches(String prefix, String material, ItemStack stack) {
        return matches(new FormIdentity.Key(prefix, material), stack);
    }

    public static boolean matches(FormIdentity.Key key, ItemStack stack) {
        var form = usableFormOf(stack);
        return form != null
                && (form.key().equals(key)
                        || key.material().equals(form.key().material())
                                && acceptsAlias(stack.getItem(), form, key.prefix()));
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
