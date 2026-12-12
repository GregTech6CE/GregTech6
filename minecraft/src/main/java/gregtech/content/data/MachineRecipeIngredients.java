package gregtech.content.data;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.BasicMachineCraftingRecipes.*;
import gregtech.content.material.Materials;
import gregtech.content.recipe.ElectricalCraftingRules;
import gregtech.content.registry.GTFluidPipes;
import gregtech.content.transport.pipe.fluid.FluidPipeBlock;
import gregtech.engine.energy.WireMaterialLike;
import gregtech.engine.machine.PipeSpec;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.platform.Mc;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Resolves typed machine ingredients and legacy crafting-key expressions to recipe JSON.
 *
 * <p>Legacy spec grammar:
 * <ul>
 *   <li>{@code item:<id>} — a concrete item id.</li>
 *   <li>{@code tag:<id>} — a tag id (used for vanilla/ore-dictionary references).</li>
 *   <li>{@code container1000:<Fluid>} — a finite 1000 mB fluid container ingredient.</li>
 *   <li>{@code block:<prefix>[@<Material>]} — material casing/storage block of the machine's material.</li>
 *   <li>{@code mat:<prefix>[@<Material>]} — material item form (plate, gear, screw, ...).</li>
 *   <li>{@code pipe:<size>[@<Material>]} — GT6 fluid or item pipe block.</li>
 *   <li>{@code cable:<size>@<Material>} / {@code wire:<size>@<Material>} — GT6 insulated cable or bare wire block item.</li>
 *   <li>{@code cabletier:<n>} — GT6 {@code MT.DATA.CABLES_01[n]} (lead/tin/any_copper/gold/aluminium/platinum).</li>
 *   <li>{@code il:<ARRAY>} — GT6 {@code IL.*} component of the machine's tier
 *       (MOTORS, PUMPS, PISTONS, EMITTERS, CONVEYERS, SENSORS, ROBOT_ARMS, FIELD_GENERATORS).</li>
 *   <li>{@code circuit:<n>} — GT6 {@code OD_CIRCUITS[n]}: tier-n circuit plus every higher tier,
 *       matching GT6's cumulative ore-dictionary re-registration chain.</li>
 * </ul>
 * Every resolved form is checked against the live registry and fails fast if missing or malformed;
 * ingredients are never silently downgraded or replaced with fallback blocks.
 */
public final class MachineRecipeIngredients {
    /** GT6 {@code IL.*[n]} arrays are ULV-first; recipes use index 1..5 for LV..IV. */
    private static final String[] IL_TIER_SUFFIX = {"ulv", "lv", "mv", "hv", "ev", "iv", "luv", "zpm", "uv", "xv"};

    private static Map<MaterialPrefix, Map<GTMaterial, Item>> materialItems;
    private static Map<String, Map<GTMaterial, Item>> pipesBySize;
    private static Map<String, Map<GTMaterial, Item>> wiresBySize;

    private MachineRecipeIngredients() {}

    // ── Resolution ────────────────────────────────────────────────────────────

    /**
     * Resolve one spec into an ingredient JSON value: either
     * {@code {"item": id}}, {@code {"tag": id}} or an array of those (OR).
     *
     * @param spec     spec string from the generated table
     * @param material casing material of the machine (GT6's {@code aMat})
     * @param tier     port tier of the machine (1-based)
     */
    public static Object resolve(String spec, GTMaterial material, int tier) {
        if (spec == null || spec.isBlank()) {
            throw new IllegalArgumentException("Blank machine ingredient spec");
        }
        int colon = spec.indexOf(':');
        if (colon <= 0) {
            throw new IllegalArgumentException("Malformed machine ingredient spec: " + spec);
        }
        String kind = spec.substring(0, colon);
        String argument = spec.substring(colon + 1).trim();
        if (argument.isEmpty()) {
            throw new IllegalArgumentException("Missing argument in machine ingredient spec: " + spec);
        }
        return switch (kind) {
            case "item" -> itemIngredient(argument);
            case "tag" -> Map.of("tag", argument);
            case "container1000" -> Map.of("type", "gt6ce:finite_fluid_container_1000", "fluid", argument);
            case "block" -> {
                String[] parts = splitMaterial(argument);
                GTMaterial target = parts[1] == null ? material : fixedMaterial(parts[1], "block " + parts[0]);
                yield blockIngredient(blockPrefix(parts[0]), parts[0], target);
            }
            case "mat" -> {
                String[] parts = splitMaterial(argument);
                GTMaterial target = parts[1] == null ? material : fixedMaterial(parts[1], "mat " + parts[0]);
                yield materialIngredient(parts[0], target);
            }
            case "pipe" -> {
                String[] parts = splitMaterial(argument);
                GTMaterial target = parts[1] == null ? material : fixedMaterial(parts[1], "pipe " + parts[0]);
                yield pipeIngredient(parts[0], target);
            }
            case "cable" -> {
                String[] parts = splitMaterial(argument);
                GTMaterial target = parts[1] == null ? material : fixedMaterial(parts[1], "cable " + parts[0]);
                yield wireIngredient(Integer.parseInt(parts[0]), target, true);
            }
            case "wire" -> {
                String[] parts = splitMaterial(argument);
                GTMaterial target = parts[1] == null ? material : fixedMaterial(parts[1], "wire " + parts[0]);
                yield wireIngredient(Integer.parseInt(parts[0]), target, false);
            }
            case "cabletier" -> tierWireIngredient(Integer.parseInt(argument), true);
            case "il" -> componentIngredient(componentType(argument), argument, tier);
            case "circuit" -> circuitIngredient(Integer.parseInt(argument));
            default -> throw new IllegalArgumentException("Unsupported machine ingredient spec: " + spec);
        };
    }

    /** All resolved ingredients for one recipe, keyed by pattern symbol, in symbol order. */
    public static Map<Character, Object> resolveAll(Map<Character, String> keys, GTMaterial material, int tier) {
        Map<Character, Object> result = new LinkedHashMap<>();
        for (var entry : new TreeMap<>(keys).entrySet()) {
            result.put(entry.getKey(), resolve(entry.getValue(), material, tier));
        }
        return result;
    }

    /** Resolves a typed GT6 key with the machine's source casing. */
    public static Object resolve(Ingredient key, GTMaterial casing) {
        if (key instanceof Form form) {
            GTMaterial material = form.material() == null ? casing : form.material();
            if (form.group() != null) return groupIngredient(form.prefix(), form.group(), material);
            return materialIngredient(form.prefix(), material);
        }
        if (key instanceof BlockForm block) {
            return blockIngredient(
                    block.prefix(),
                    block.prefix() == null ? "<null>" : block.prefix().getName(),
                    block.material());
        }
        if (key instanceof Casing block) {
            return blockIngredient(
                    block.prefix(),
                    block.prefix() == null ? "<null>" : block.prefix().getName(),
                    casing);
        }
        if (key instanceof Pipe pipe) {
            GTMaterial material = pipe.material() == null ? casing : pipe.material();
            return pipeIngredient(pipe.size().name().toLowerCase(Locale.ROOT), material);
        }
        if (key instanceof Wire wire) return wireIngredient(wire.size(), wire.material(), false);
        if (key instanceof TierWire wire) return tierWireIngredient(wire.tier(), wire.cable());
        if (key instanceof Component component)
            return componentIngredient(component.type(), component.type().name(), component.tier());
        if (key instanceof Circuit circuit) return circuitIngredient(circuit.tier());
        if (key instanceof ItemRef item) return itemIngredient(item.id());
        if (key instanceof RegistryItem item) return itemIngredient(item.id());
        if (key instanceof Tool tool)
            return itemIngredient("gt6ce:tool_" + tool.type().id());
        if (key instanceof Crucible crucible)
            return itemIngredient("gt6ce:" + crucible.spec().id());
        if (key instanceof TagRef tag) return Map.of("tag", tag.id());
        if (key instanceof RegistryTag tag) return Map.of("tag", tag.id());
        if (key instanceof FluidContainer fluid)
            return Map.of("type", "gt6ce:finite_fluid_container_1000", "fluid", fluid.fluidField());
        if (key instanceof Alternatives alternatives)
            return alternatives.options().stream()
                    .map(option -> resolve(option, casing))
                    .toList();
        throw new IllegalArgumentException("Unsupported basic machine ingredient: " + key);
    }

    // ── Kinds ─────────────────────────────────────────────────────────────────

    private static Object blockIngredient(BlockMaterialPrefix prefix, String requestedPrefix, GTMaterial material) {
        if (prefix == null) {
            throw new IllegalArgumentException("Unknown block prefix: " + requestedPrefix);
        }
        if (material == null || !material.isValid()) {
            throw new IllegalArgumentException("Invalid material for block prefix " + prefix.getName());
        }
        var stack = gregtech.content.registry.GTBlocks.getStack(prefix, material);
        if (stack.isEmpty()) {
            throw new IllegalStateException(
                    "Missing block ingredient: " + prefix.getName() + " of " + material.getName());
        }
        ResourceLocation id = Mc.itemId(stack.getItem());
        if (id == null) {
            throw new IllegalStateException(
                    "Unregistered block item: " + prefix.getName() + " of " + material.getName());
        }
        return Map.of("item", id.toString());
    }

    private static Object materialIngredient(String prefixName, GTMaterial target) {
        MaterialPrefix itemPrefix = prefix(prefixName);
        if (itemPrefix == null) {
            throw new IllegalArgumentException("Unknown material prefix: " + prefixName);
        }
        return materialIngredient(itemPrefix, target);
    }

    private static Object materialIngredient(MaterialPrefix prefix, GTMaterial target) {
        if (target == null || !target.isValid()) {
            throw new IllegalArgumentException("Invalid material for prefix " + prefix.getName());
        }
        var ingredient = findMaterialIngredient(prefix, target);
        if (ingredient == null) {
            throw new IllegalStateException(
                    "Missing material ingredient: " + prefix.getName() + " of " + target.getName());
        }
        return ingredient;
    }

    private static Object groupIngredient(MaterialPrefix prefix, GTMaterial group, GTMaterial representative) {
        var members = new LinkedHashSet<GTMaterial>();
        if (representative != null && representative.isValid()) members.add(representative);
        members.addAll(MaterialGroups.members(group));

        var choices = new LinkedHashSet<Object>();
        for (GTMaterial material : members) {
            var choice = findMaterialIngredient(prefix, material);
            if (choice != null) choices.add(choice);
        }
        if (choices.isEmpty()) {
            throw new IllegalStateException(
                    "Missing group material ingredient: " + prefix.getName() + " of " + group.getName());
        }
        return choices.size() == 1 ? choices.iterator().next() : List.copyOf(choices);
    }

    private static Object findMaterialIngredient(MaterialPrefix prefix, GTMaterial target) {
        // Original ore-dictionary aliases for vanilla forms are not generated GT material items.
        if (prefix == MaterialPrefix.plate && target.getName().equals("Glass")) {
            return Map.of("item", "minecraft:glass_pane");
        }
        if (prefix == MaterialPrefix.ingot && target.getName().equals("ClayBrick")) {
            return Map.of("item", "minecraft:brick");
        }
        return registeredFormIngredient(prefix, target);
    }

    private static Object registeredFormIngredient(MaterialPrefix prefix, GTMaterial material) {
        String path = MaterialEquivalence.equivalentTagPath(new MaterialEquivalence.Form(prefix, material));
        // Vanilla diamond has no standalone GT item when it is preferred by unification.
        if (!(prefix == MaterialPrefix.gem && material.resolve() == Materials.Diamond.resolve())
                && (!prefix.isValidFor(material) || !hasMaterialItem(prefix, material))) {
            return null;
        }
        if (path != null) return Map.of("tag", "forge:" + path);
        return Map.of("tag", "gt6ce:" + prefix.getRegistryName() + "/" + MaterialEquivalence.materialName(material));
    }

    private static Object pipeIngredient(String sizeName, GTMaterial target) {
        if (target == null || !target.isValid()) {
            throw new IllegalArgumentException("Invalid material for pipe " + sizeName);
        }
        if (sizeName.startsWith("any_") && target.resolve() == Materials.Copper.resolve()) {
            var choices = new ArrayList<Object>();
            String baseSize = sizeName.substring(4);
            for (var material : MaterialGroups.members(MaterialGroups.Cu)) {
                Item pipe = pipeItem(baseSize, material);
                if (pipe != null) {
                    ResourceLocation id = Mc.itemId(pipe);
                    if (id != null) choices.add(Map.of("item", id.toString()));
                }
            }
            if (choices.isEmpty()) {
                throw new IllegalStateException("Missing pipe ingredient: " + sizeName + " of " + target.getName());
            }
            return choices.size() == 1 ? choices.get(0) : choices;
        }
        Item item = pipeItem(sizeName, target);
        if (item != null) {
            ResourceLocation id = Mc.itemId(item);
            if (id != null) return Map.of("item", id.toString());
        }
        throw new IllegalStateException("Missing pipe ingredient: " + sizeName + " of " + target.getName());
    }

    private static Object wireIngredient(int size, GTMaterial target, boolean insulated) {
        if (target == null || !target.isValid()) {
            throw new IllegalArgumentException("Invalid material for " + (insulated ? "cable " : "wire ") + size);
        }
        Item item = wireItem(size, target, insulated);
        if (item != null) {
            ResourceLocation id = Mc.itemId(item);
            if (id != null) return Map.of("item", id.toString());
        }
        throw new IllegalStateException(
                "Missing " + (insulated ? "cable" : "wire") + " ingredient: " + size + "x of " + target.getName());
    }

    private static Object tierWireIngredient(int tier, boolean cable) {
        String materialName = ElectricalCraftingRules.wireMaterial(tier);
        if (tier == 2) return Map.of("tag", cable ? "gt6ce:cable_01/any_copper" : "gt6ce:wire_04/any_copper");
        GTMaterial target = fixedMaterial(materialName, (cable ? "cable" : "wire") + " tier " + tier);
        return wireIngredient(cable ? 1 : 4, target, cable && ElectricalCraftingRules.insulatedCable(tier));
    }

    private static ComponentType componentType(String arrayName) {
        for (ComponentType type : ComponentType.values()) {
            if (type.name().equals(arrayName)) return type;
        }
        return null;
    }

    private static Object componentIngredient(ComponentType type, String arrayName, int tier) {
        if (type == null) {
            throw new IllegalArgumentException("Unknown component array: " + arrayName);
        }
        if (tier < 0 || tier >= IL_TIER_SUFFIX.length) {
            throw new IllegalArgumentException("Invalid component tier " + tier + " for IL." + arrayName);
        }
        String itemId = "gt6ce:" + type.itemPrefix() + IL_TIER_SUFFIX[tier];
        var ingredient = byItemId(itemId);
        if (ingredient == null) {
            throw new IllegalStateException(
                    "Missing component ingredient: IL." + arrayName + "[" + tier + "] (" + itemId + ")");
        }
        return ingredient;
    }

    private static Object circuitIngredient(int tier) {
        return Map.of("tag", ElectricalCraftingRules.circuitTag(tier));
    }

    private static Object itemIngredient(String id) {
        var ingredient = byItemId(id);
        if (ingredient == null) {
            throw new IllegalStateException("Missing item ingredient: " + id);
        }
        return ingredient;
    }

    private static Object byItemId(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id.trim());
        if (key == null) return null;
        if (key.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)) {
            key = ResourceLocation.fromNamespaceAndPath("gt6ce", key.getPath());
        }
        Item item = Mc.item(key);
        if (item == null || item == Items.AIR) return null;
        return Map.of("item", key.toString());
    }

    // ── Registry indexes ──────────────────────────────────────────────────────

    private static boolean hasMaterialItem(MaterialPrefix prefix, GTMaterial material) {
        if (materialItems == null) indexMaterialItems();
        return materialItems.getOrDefault(prefix, Map.of()).containsKey(material);
    }

    private static synchronized void indexMaterialItems() {
        if (materialItems != null) return;
        Map<MaterialPrefix, Map<GTMaterial, Item>> index = new HashMap<>();
        for (Item item : Mc.items()) {
            if (item instanceof gregtech.engine.material.MaterialFormItem materialItem) {
                GTMaterial material = materialItem.getMaterial();
                if (material != null && material.isValid()) {
                    index.computeIfAbsent(materialItem.getPrefix(), k -> new HashMap<>())
                            .put(material, item);
                }
            }
        }
        materialItems = index;
    }

    private static Item pipeItem(String sizeName, GTMaterial material) {
        if (pipesBySize == null) indexPipes();
        return pipesBySize
                .getOrDefault(sizeName.toLowerCase(Locale.ROOT), Map.of())
                .get(material);
    }

    private static synchronized void indexPipes() {
        if (pipesBySize != null) return;
        Map<String, Map<GTMaterial, Item>> index = new HashMap<>();
        for (var entry : GTFluidPipes.all()) {
            if (!entry.isBound()) continue;
            FluidPipeBlock block = entry.get();
            PipeSpec spec = block.spec();
            index.computeIfAbsent(spec.size().name().toLowerCase(Locale.ROOT), k -> new HashMap<>())
                    .put(spec.material(), block.asItem());
        }
        // OP.pipeMedium/pipeLarge/pipeHuge also names the original item-pipe forms.
        for (var item : BuiltInRegistries.ITEM) {
            if (item instanceof net.minecraft.world.item.BlockItem blockItem
                    && blockItem.getBlock() instanceof gregtech.content.transport.pipe.item.ItemPipeBlock pipe
                    && !pipe.spec().size().restrictive()) {
                index.computeIfAbsent(pipe.spec().size().name().toLowerCase(Locale.ROOT), k -> new HashMap<>())
                        .putIfAbsent(pipe.spec().material(), item);
            }
        }
        pipesBySize = index;
    }

    private static Item wireItem(int size, GTMaterial material, boolean insulated) {
        if (wiresBySize == null) indexWires();
        // GT6 sizes are 1/2/4/8/16; registry ids are zero padded (wire_02_constantan).
        String key = (insulated ? "cable_" : "wire_") + String.format(Locale.ROOT, "%02d", size);
        return wiresBySize.getOrDefault(key, Map.of()).get(material);
    }

    private static synchronized void indexWires() {
        if (wiresBySize != null) return;
        Map<String, Map<GTMaterial, Item>> index = new HashMap<>();
        for (var block : BuiltInRegistries.BLOCK) {
            if (!(block instanceof WireMaterialLike wire)) continue;
            var spec = wire.spec();
            String key = (spec.insulated() ? "cable_" : "wire_") + String.format(Locale.ROOT, "%02d", spec.size());
            index.computeIfAbsent(key, k -> new HashMap<>()).put(spec.material(), block.asItem());
        }
        wiresBySize = index;
    }

    private static MaterialPrefix prefix(String name) {
        gregtech.engine.prefix.PrefixRegistry.ensurePrefixesLoaded();
        for (MaterialPrefix candidate : gregtech.engine.prefix.PrefixRegistry.all()) {
            if (candidate.getName().equals(name)) return candidate;
        }
        return null;
    }

    private static BlockMaterialPrefix blockPrefix(String name) {
        MaterialPrefixes.Entry entry = MaterialPrefixes.all().get(name);
        return entry == null ? null : entry.getBlockDelegate();
    }

    private static GTMaterial material(String name) {
        GTMaterial resolved = GTMaterialRegistry.get(name);
        return resolved != null && resolved.isValid() ? resolved : null;
    }

    /** Fixed material referenced by the original recipe; fails fast if the name is unknown. */
    private static GTMaterial fixedMaterial(String name, String requested) {
        GTMaterial resolved = material(name);
        if (resolved == null) {
            throw new IllegalStateException("Unknown material '" + name + "' for " + requested);
        }
        return resolved;
    }

    private static String[] splitMaterial(String argument) {
        int at = argument.indexOf('@');
        if (at < 0) return new String[] {argument.trim(), null};
        return new String[] {
            argument.substring(0, at).trim(), argument.substring(at + 1).trim()
        };
    }

    /** Test/DI hook: forget cached registry indexes. */
    public static synchronized void resetCaches() {
        materialItems = null;
        pipesBySize = null;
        wiresBySize = null;
    }

    /** Tag key helper for tests. */
    public static TagKey<Item> itemTag(String id) {
        return TagKey.create(Registries.ITEM, ResourceLocation.parse(id));
    }

    /** Convenience for tests: whether an ingredient object accepts the given stack. */
    public static boolean accepts(Object ingredient, ItemStack stack) {
        if (ingredient instanceof Map<?, ?> map) {
            Object item = map.get("item");
            if (item != null) {
                return stack.is(Mc.item(ResourceLocation.parse(item.toString())));
            }
            Object tag = map.get("tag");
            if (tag != null) {
                return stack.is(itemTag(tag.toString()));
            }
            return false;
        }
        if (ingredient instanceof List<?> list) {
            for (Object option : list) {
                if (accepts(option, stack)) return true;
            }
        }
        return false;
    }
}
