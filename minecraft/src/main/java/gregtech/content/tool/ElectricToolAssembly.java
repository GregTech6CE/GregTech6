package gregtech.content.tool;
import gregtech.engine.mod.GregTechIdentity;

import gregtech.api.material.*;
import gregtech.engine.material.*;
import gregtech.engine.tool.*;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.ChemicalBatteryItem;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.registry.*;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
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
        var ingredients = prepareIngredients(material, battery);
        if (ingredients == null) return null;
        long capacity = energy.getEnergyCapacity(battery, GregTechTags.Energy.EU);
//? if >=1.21.1 {
        /*var result=item().assembled(material,capacity);
        return new gregtech.content.recipe.PoweredToolAssemblyRecipe(new ShapedRecipe("gt6ce.electric_tools",
                CraftingBookCategory.EQUIPMENT,new ShapedRecipePattern(3,3,ingredients,Optional.empty()),result),this,material,battery);
*///?} else {
        return forgeRecipe(material, suffix, ingredients, capacity, false);
//?}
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
        if (!validMaterial(material) || GTItems.getStack(head, material, 1).isEmpty()) return null;
        var ingredients = NonNullList.withSize(9, Ingredient.EMPTY);
        for (int i = 0; i < 9; i++) {
            char symbol = rows[i / 3].charAt(i % 3);
            if (symbol == 'V' && battery == null) continue;
            var ingredient = symbol == 'V' ? Ingredient.of(battery) : ingredient(symbol, material);
            if (ingredient.isEmpty()) return null; // Never turn a missing component into an empty slot.
            ingredients.set(i, ingredient);
        }
        return ingredients;
    }

    private Ingredient ingredient(char symbol,GTMaterial material) {
        return switch (symbol) {
            case 'd' -> Ingredient.of(GTToolHelper.displayTool(GTToolType.SCREWDRIVER));
            case 'h' -> Ingredient.of(GTToolHelper.displayTool(GTToolType.HARD_HAMMER));
            case 'f' -> Ingredient.of(GTToolHelper.displayTool(GTToolType.FILE));
            case 'A' -> form(head,material);
            case 'S' -> form(MaterialPrefix.stick,material);
            case 'T' -> form(MaterialPrefix.screw,material);
            case 'X' -> form(MaterialPrefix.plateCurved,GTMaterialRegistry.get(definition().chassisMaterial()));
            case 'Y' -> form(id.equals("electric_buzzsaw")?MaterialPrefix.plate:MaterialPrefix.ring,GTMaterialRegistry.get(definition().chassisMaterial()));
            case 'Z' -> form(id.equals("electric_trimmer")?MaterialPrefix.stickLong:MaterialPrefix.plate,GTMaterialRegistry.get(definition().chassisMaterial()));
            case 'W' -> Ingredient.of(Objects.requireNonNull(GTTechnological.get("compact_electric_"+(id.equals("electric_trimmer")?"piston_":"motor_")+definition().tierName())));
            default -> Ingredient.EMPTY;
        };
    }
    private static Ingredient form(MaterialPrefix prefix,GTMaterial material) {
        var stack=GTItems.getStack(prefix,material,1);
        if (stack.isEmpty()) return Ingredient.EMPTY;
        // Include the concrete item and common Forge material forms (rods/screws/rings/plates).
        String common=MaterialEquivalence.tagPath(new MaterialEquivalence.Form(prefix,material));
        return common == null ? Ingredient.of(stack) : gregtech.content.recipe.CraftingRecipeCompat.unionWithCommonTag(stack, common);
    }
    public static int contribute(
            gregtech.content.recipe.GeneratedCraftingSink sink,
            @Nullable java.util.function.Consumer<ResourceLocation> onAdded) {
        record AssemblyBattery(ItemStack stack, String suffix, long capacity) {}
        Map<Integer, List<AssemblyBattery>> batteriesByTier = new HashMap<>();
        for (var entry : GTChemicalBatteries.all()) {
            var block = entry.get();
            var stack = new ItemStack(block.asItem());
            var battery = chemicalBattery(stack);
            if (battery == null || battery.spec().tier() != block.spec().tier()) continue;
            long capacity = battery.getEnergyCapacity(stack, GregTechTags.Energy.EU);
            if (capacity <= 0) continue;
            var batteryId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
            batteriesByTier
                    .computeIfAbsent(block.spec().tier(), tier -> new ArrayList<>())
                    .add(new AssemblyBattery(stack, "/" + batteryId.getPath(), capacity));
        }
        int added = 0;
        var assemblies = values();
        for (var material : GTMaterialRegistry.allMaterials()) {
            for (var assembly : assemblies) {
                var batteries = batteriesByTier.get(assembly.definition().tier());
                if (batteries == null) continue;
                var template = assembly.prepareIngredients(material, null);
                if (template == null) continue;
//? if >=1.21.1 {
                /*for (var battery : batteries) {
                    var recipe = assembly.recipe(material, battery.stack(), battery.suffix());
                    if (recipe == null) continue;
                    var id = gregtech.platform.Mc.gregtechId(
                            "electric_tools/" + assembly.id + "/"
                                    + material.getName().toLowerCase(Locale.ROOT) + battery.suffix());
                    sink.custom(id, recipe);
                    if (onAdded != null) onAdded.accept(id);
                    added++;
                }
*///?} else {
                template.replaceAll(gregtech.content.recipe.CraftingTools::expand);
                for (var battery : batteries) {
                    // Each recipe owns its slot list. The non-battery ingredients keep their lazy tag values.
                    var slots = template.toArray(Ingredient[]::new);
                    for (int i = 0; i < slots.length; i++) {
                        if (assembly.rows[i / 3].charAt(i % 3) == 'V') {
                            slots[i] = Ingredient.of(battery.stack().copy());
                        }
                    }
                    var recipe = assembly.forgeRecipe(
                            material,
                            battery.suffix(),
                            NonNullList.of(Ingredient.EMPTY, slots),
                            battery.capacity(),
                            true);
                    sink.custom(recipe.getId(), recipe);
                    if (onAdded != null) onAdded.accept(recipe.getId());
                    added++;
                }
//?}
            }
        }
        return added;
    }
}
