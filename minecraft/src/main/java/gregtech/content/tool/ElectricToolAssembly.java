package gregtech.content.tool;
import gregtech.engine.mod.GregTechIdentity;

import gregtech.api.material.*;
import gregtech.engine.material.*;
import gregtech.engine.stack.RegistryContext;
import gregtech.engine.stack.StackData;
import gregtech.engine.tool.*;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.ChemicalBatteryItem;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.registry.*;
import java.lang.ref.WeakReference;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.tags.ItemTags;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jetbrains.annotations.Nullable;

/** GT6 Loader_Tools, concrete material/battery rows, like OreProcessing_Tool.
 * LV Drill deliberately uses a rod, unlike the separate Mining Drill's tool head. */
public enum ElectricToolAssembly {
    DRILL("electric_drill"),
    CHAINSAW("electric_chainsaw"),
    WRENCH("electric_wrench"),
    SCREWDRIVER("electric_screwdriver"),
    MINING_DRILL("electric_mining_drill"),
    MIXER("electric_mixer"),
    BUZZSAW("electric_buzzsaw"),
    TRIMMER("electric_trimmer"),
    WRENCH_MV("electric_wrench_mv"),
    MINING_DRILL_MV("electric_mining_drill_mv"),
    CHAINSAW_MV("electric_chainsaw_mv"),
    WRENCH_HV("electric_wrench_hv"),
    MINING_DRILL_HV("electric_mining_drill_hv"),
    CHAINSAW_HV("electric_chainsaw_hv");

    private static final Map<String, ElectricToolAssembly> BY_ID = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(assembly -> assembly.id, Function.identity()));

    public final String id;
    private final ElectricToolCatalog.Definition definition;
    private final MaterialPrefix head;
    private final String[] rows;
    ElectricToolAssembly(String id) {
        this.id = id;
        this.definition = ElectricToolCatalog.get(id);
        this.head = gregtech.engine.prefix.PrefixRegistry.byName(definition.headPrefix());
        this.rows = definition.rows().toArray(String[]::new);
    }
    public ElectricToolCatalog.Definition definition(){return definition;}
    public ElectricToolItem item(){return GTElectricItems.get(id);}

    public static ElectricToolAssembly byId(String id) {
        var assembly = BY_ID.get(id);
        if (assembly == null) throw new IllegalArgumentException("Unknown electric tool " + id);
        return assembly;
    }

    public static boolean validMaterial(GTMaterial material) {
        return ElectricToolCatalog.validMaterial(material);
    }
    public ToolShapedRecipe recipe(GTMaterial material) {
        var battery=GTChemicalBatteries.item(gregtech.content.energy.ChemicalBatterySpec.Chemistry.NICKEL_CADMIUM,definition().tier());
        return recipe(material,new ItemStack(battery),"/"+battery.spec().id());
    }
    public ToolShapedRecipe recipe(GTMaterial material,ItemStack battery,String suffix) {
        var energy = matchingBattery(battery);
        if (energy == null) return null;
        var ingredients = prepareExpandedIngredients(material, battery);
        if (ingredients == null) return null;
        long capacity = energy.getEnergyCapacity(battery, GregTechTags.Energy.EU);
//? if >=1.21.1 {
        /*var result=item().assembled(material,capacity);
        return new gregtech.content.recipe.PoweredToolAssemblyRecipe(new ShapedRecipe("gt6ce.electric_tools",
                CraftingBookCategory.EQUIPMENT,new ShapedRecipePattern(3,3,ingredients,Optional.empty()),result),this,material,battery,false);
*///?} else {
        return forgeRecipe(material, suffix, ingredients, capacity, true);
//?}
    }

    /** Rebuilds one decoded concrete assembly recipe reusing expanded non-battery and battery ingredients. */
    public ToolShapedRecipe decodedRecipe(GTMaterial material, Item batteryItem) {
        return recipe(material, new ItemStack(batteryItem), "");
    }

//? if <1.21.1 {
    private ToolShapedRecipe forgeRecipe(GTMaterial material, String suffix, NonNullList<Ingredient> ingredients,
                                         long capacity, boolean toolsExpanded) {
        var key=ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, ("electric_tools/"+id+"/"+material.getName().toLowerCase(Locale.ROOT)+suffix).toLowerCase());
        var base = new ShapedRecipe(key, "gt6ce.electric_tools", CraftingBookCategory.EQUIPMENT, 3, 3,
                ingredients, item().assembled(material, capacity));
        return toolsExpanded ? ToolShapedRecipe.withExpandedTools(base, false) : new ToolShapedRecipe(base, false);
    }
//?}

    /** Checks one material and tool combination independently of its battery variants. */
    public boolean hasNonBatteryIngredients(GTMaterial material) {
        return prepareIngredients(material, null) != null;
    }

    public boolean acceptsBattery(ItemStack battery) {
        var energy = matchingBattery(battery);
        return energy != null && energy.getEnergyCapacity(battery, GregTechTags.Energy.EU) > 0;
    }

    private @Nullable ChemicalBatteryItem matchingBattery(ItemStack battery) {
        var energy = chemicalBattery(battery);
        return energy != null && energy.spec().tier() == definition().tier() ? energy : null;
    }

    private static @Nullable ChemicalBatteryItem chemicalBattery(ItemStack battery) {
        if (battery.isEmpty() || !(battery.getItem() instanceof ChemicalBatteryItem energy)) return null;
        return energy.spec().energyType() == GregTechTags.Energy.EU ? energy : null;
    }

    private @Nullable NonNullList<Ingredient> prepareIngredients(GTMaterial material, @Nullable ItemStack battery) {
        return prepareIngredients(material, battery, cache());
    }

    private @Nullable NonNullList<Ingredient> prepareIngredients(
            GTMaterial material, @Nullable ItemStack battery, CacheState state) {
        if (!validMaterial(material) || GTItems.getStack(head, material, 1).isEmpty()) return null;
        var ingredients = NonNullList.withSize(9, Ingredient.EMPTY);
        for (int i = 0; i < 9; i++) {
            char symbol = rows[i / 3].charAt(i % 3);
            if (symbol == 'V' && battery == null) continue;
            var ingredient = symbol == 'V' ? Ingredient.of(battery) : ingredient(symbol, material, state);
            if (ingredient.isEmpty()) return null; // Never turn a missing component into an empty slot.
            ingredients.set(i, ingredient);
        }
        return ingredients;
    }

    private record FormKey(MaterialPrefix prefix, GTMaterial material) {}

    private record TemplateKey(ElectricToolAssembly assembly, GTMaterial material) {}

    private record CacheState(
            long revision,
            @Nullable WeakReference<HolderLookup.Provider> lookupRef,
            boolean hasLookup,
            Map<FormKey, Ingredient> forms,
            Map<GTToolType, Ingredient> expandedTools,
            Map<TemplateKey, Ingredient[]> templates,
            Map<Item, Ingredient> batteries) {
        boolean matches(long currentRevision, @Nullable HolderLookup.Provider currentLookup) {
            if (revision != currentRevision) return false;
            if (!hasLookup) return currentLookup == null;
            return currentLookup != null && lookupRef != null && lookupRef.get() == currentLookup;
        }
    }

    private static volatile CacheState cacheState;
    private static final Map<ElectricToolAssembly, Ingredient> ACTUATOR_CACHE = new EnumMap<>(ElectricToolAssembly.class);

    private static CacheState cache() {
        long revision = ItemMaterialRegistry.compositionRevision();
        var lookup = RegistryContext.currentActive();
        var current = cacheState;
        if (current != null && current.matches(revision, lookup)) return current;
        synchronized (ElectricToolAssembly.class) {
            current = cacheState;
            if (current == null || !current.matches(revision, lookup)) {
                current = new CacheState(
                        revision,
                        lookup == null ? null : new WeakReference<>(lookup),
                        lookup != null,
                        new ConcurrentHashMap<>(),
                        new ConcurrentHashMap<>(),
                        new ConcurrentHashMap<>(),
                        new ConcurrentHashMap<>());
                cacheState = current;
            }
            return current;
        }
    }

    private @Nullable Ingredient[] expandedNonBatteryTemplate(GTMaterial material) {
        var state = cache();
        var templates = state.templates();
        var key = new TemplateKey(this, material.resolve());
        var cached = templates.get(key);
        if (cached != null) return cached;
        var template = prepareIngredients(material, null, state);
        if (template == null) return null;
        var slots = template.toArray(Ingredient[]::new);
        var raced = templates.putIfAbsent(key, slots);
        return raced != null ? raced : slots;
    }

    private static Ingredient cachedBatteryIngredient(ItemStack battery) {
        if (!StackData.hasAnyData(battery) && !battery.isDamaged()) {
            return cachedBatteryIngredient(battery.getItem());
        }
        return Ingredient.of(battery);
    }

    private static Ingredient cachedBatteryIngredient(Item batteryItem) {
        var batteries = cache().batteries();
        var cached = batteries.get(batteryItem);
        if (cached != null) return cached;
        var built = Ingredient.of(new ItemStack(batteryItem));
        var raced = batteries.putIfAbsent(batteryItem, built);
        return raced != null ? raced : built;
    }

    private @Nullable NonNullList<Ingredient> prepareExpandedIngredients(GTMaterial material, ItemStack battery) {
        var template = expandedNonBatteryTemplate(material);
        if (template == null) return null;
        var batteryIngredient = cachedBatteryIngredient(battery);
        var slots = template.clone();
        for (int i = 0; i < slots.length; i++) {
            if (rows[i / 3].charAt(i % 3) == 'V') {
                slots[i] = batteryIngredient;
            }
        }
        return NonNullList.of(Ingredient.EMPTY, slots);
    }

    private static Ingredient cachedExpandedTool(GTToolType type, CacheState state) {
        var tools = state.expandedTools();
        var cached = tools.get(type);
        if (cached != null) return cached;
        var built = gregtech.content.recipe.CraftingTools.expand(Ingredient.of(GTToolHelper.displayTool(type)));
        var raced = tools.putIfAbsent(type, built);
        return raced != null ? raced : built;
    }

    private Ingredient cachedActuator() {
        synchronized (ACTUATOR_CACHE) {
            return ACTUATOR_CACHE.computeIfAbsent(
                    this,
                    spec -> Ingredient.of(Objects.requireNonNull(GTTechnological.get("compact_electric_"
                            + (spec.id.equals("electric_trimmer") ? "piston_" : "motor_")
                            + spec.definition().tierName()))));
        }
    }

    private Ingredient ingredient(char symbol, GTMaterial material, CacheState state) {
        return switch (symbol) {
            case 'd' -> cachedExpandedTool(GTToolType.SCREWDRIVER, state);
            case 'h' -> cachedExpandedTool(GTToolType.HARD_HAMMER, state);
            case 'f' -> cachedExpandedTool(GTToolType.FILE, state);
            case 'A' -> form(head, material, state);
            case 'S' -> form(MaterialPrefix.stick, material, state);
            case 'T' -> form(MaterialPrefix.screw, material, state);
            case 'X' -> form(MaterialPrefix.plateCurved, GTMaterialRegistry.get(definition().chassisMaterial()), state);
            case 'Y' -> form(
                    id.equals("electric_buzzsaw") ? MaterialPrefix.plate : MaterialPrefix.ring,
                    GTMaterialRegistry.get(definition().chassisMaterial()),
                    state);
            case 'Z' -> form(
                    id.equals("electric_trimmer") ? MaterialPrefix.stickLong : MaterialPrefix.plate,
                    GTMaterialRegistry.get(definition().chassisMaterial()),
                    state);
            case 'W' -> cachedActuator();
            default -> Ingredient.EMPTY;
        };
    }

    private static Ingredient form(MaterialPrefix prefix, GTMaterial material, CacheState state) {
        var forms = state.forms();
        var key = new FormKey(prefix, material.resolve());
        var cached = forms.get(key);
        if (cached != null) return cached;
        var stack = GTItems.getStack(prefix, material, 1);
        if (stack.isEmpty()) return Ingredient.EMPTY;
        // Include the concrete item and common Forge/NeoForge material forms (rods/screws/rings/plates).
        String common = MaterialEquivalence.tagPath(new MaterialEquivalence.Form(prefix, material));
//? if >=1.21.1 {
        /*var built = common == null
                ? Ingredient.of(stack)
                : Ingredient.fromValues(Stream.of(
                        new Ingredient.ItemValue(stack),
                        new Ingredient.TagValue(ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", common)))));
*///?} else {
        var built = common == null
                ? Ingredient.of(stack)
                : Ingredient.fromValues(Stream.of(
                        new Ingredient.ItemValue(stack),
                        new Ingredient.TagValue(
                                ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", common)))));
//?}
        var raced = forms.putIfAbsent(key, built);
        return raced != null ? raced : built;
    }

    public static List<ToolShapedRecipe> build() {
        List<ToolShapedRecipe> result = new ArrayList<>();
        buildAll((id, recipe) -> result.add(recipe));
        return result;
    }

    /** Builds every valid material/battery assembly reusing the expanded non-battery template per material. */
    public static int buildAll(BiConsumer<ResourceLocation, ToolShapedRecipe> consumer) {
        Map<Integer, List<AssemblyBattery>> batteriesByTier = new HashMap<>();
        for (var entry : GTChemicalBatteries.all()) {
            var block = entry.get();
            var stack = new ItemStack(block.asItem());
            var battery = chemicalBattery(stack);
            if (battery == null || battery.spec().tier() != block.spec().tier()) continue;
            long capacity = battery.getEnergyCapacity(stack, GregTechTags.Energy.EU);
            if (capacity <= 0) continue;
            batteriesByTier
                    .computeIfAbsent(block.spec().tier(), tier -> new ArrayList<>())
                    .add(new AssemblyBattery(
                            stack, cachedBatteryIngredient(block.asItem()), "/" + entry.getId().getPath(), capacity));
        }
        int added = 0;
        var assemblies = values();
        for (var material : GTMaterialRegistry.allMaterials()) {
            String materialSlug = material.getName().toLowerCase(Locale.ROOT);
            for (var assembly : assemblies) {
                var batteries = batteriesByTier.get(assembly.definition().tier());
                if (batteries == null) continue;
                var template = assembly.expandedNonBatteryTemplate(material);
                if (template == null) continue;
                for (var battery : batteries) {
                    // Each recipe owns its slot list. Shared non-battery ingredients retain their lazy tag values.
                    var slots = template.clone();
                    for (int i = 0; i < slots.length; i++) {
                        if (assembly.rows[i / 3].charAt(i % 3) == 'V') {
                            slots[i] = battery.ingredient();
                        }
                    }
                    var id = ResourceLocation.fromNamespaceAndPath(
                            GregTechIdentity.REGISTRY_NAMESPACE,
                            "electric_tools/" + assembly.id + "/" + materialSlug + battery.suffix());
                    var recipe = assembly.buildFromExpandedSlots(
                            material, id, battery, NonNullList.of(Ingredient.EMPTY, slots));
                    consumer.accept(id, recipe);
                    added++;
                }
            }
        }
        return added;
    }

    private ToolShapedRecipe buildFromExpandedSlots(
            GTMaterial material, ResourceLocation key, AssemblyBattery battery, NonNullList<Ingredient> ingredients) {
//? if >=1.21.1 {
        /*var result = item().assembled(material, battery.capacity());
        var base = new ShapedRecipe(
                "gt6ce.electric_tools",
                CraftingBookCategory.EQUIPMENT,
                new ShapedRecipePattern(3, 3, ingredients, Optional.empty()),
                result);
        return new gregtech.content.recipe.PoweredToolAssemblyRecipe(base, this, material, battery.stack(), false);
*///?} else {
        var base = new ShapedRecipe(
                key,
                "gt6ce.electric_tools",
                CraftingBookCategory.EQUIPMENT,
                3,
                3,
                ingredients,
                item().assembled(material, battery.capacity()));
        return ToolShapedRecipe.withExpandedTools(base, false);
//?}
    }

    private record AssemblyBattery(ItemStack stack, Ingredient ingredient, String suffix, long capacity) {}
}
