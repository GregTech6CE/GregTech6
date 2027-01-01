package gregtech.content.tool;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.RegistryContext;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.item.ChemicalBatteryItem;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.recipe.CraftingTools;
import gregtech.content.recipe.ElectricToolDirectAssemblyRecipe;
import gregtech.content.recipe.ElectricToolModularRecipe;
import gregtech.content.recipe.GeneratedCraftingSink;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTTechnological;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.jetbrains.annotations.Nullable;

/**
 * Modular electric tool definitions: static empty-chassis crafting rows (dedicated tool chassis
 * plus shared LV/MV/HV power units) and shared matching metadata for dynamic modular
 * assembly/swapping and 3x3 direct assembly.
 */
public enum ElectricToolAssembly {
    DRILL("electric_drill", MaterialPrefix.stick),
    CHAINSAW("electric_chainsaw"),
    WRENCH("electric_wrench"),
    SCREWDRIVER("electric_screwdriver"),
    MINING_DRILL("electric_mining_drill"),
    MIXER("electric_mixer", MaterialPrefix.stick),
    BUZZSAW("electric_buzzsaw"),
    TRIMMER("electric_trimmer"),
    WRENCH_MV("electric_wrench_mv"),
    MINING_DRILL_MV("electric_mining_drill_mv"),
    CHAINSAW_MV("electric_chainsaw_mv"),
    WRENCH_HV("electric_wrench_hv"),
    MINING_DRILL_HV("electric_mining_drill_hv"),
    CHAINSAW_HV("electric_chainsaw_hv"),
    JACKHAMMER_HV(ElectricToolCatalog.JACKHAMMER_HV_ID, MaterialPrefix.stick);

    public static final ResourceLocation MODULAR_RECIPE_ID = Mc.gregtechId("electric_tools/modular_assembly");
    public static final ResourceLocation DIRECT_RECIPE_ID = Mc.gregtechId("electric_tools/direct_assembly");

    private static final Map<String, ElectricToolAssembly> BY_ID =
            Arrays.stream(values()).collect(Collectors.toUnmodifiableMap(assembly -> assembly.id, Function.identity()));

    public final String id;
    private final ElectricToolCatalog.Definition definition;
    private final MaterialPrefix head;
    private final MaterialPrefix inputHeadPrefix;
    private final int headInputCount;
    private final String[] rows;
    private final String[] chassisRows;

    ElectricToolAssembly(String id) {
        this(id, null);
    }

    ElectricToolAssembly(String id, @Nullable MaterialPrefix inputHeadOverride) {
        this.id = id;
        this.definition = ElectricToolCatalog.get(id);
        this.head = PrefixRegistry.byName(definition.headPrefix());
        this.rows = definition.rows().toArray(String[]::new);
        this.inputHeadPrefix = inputHeadOverride != null ? inputHeadOverride : this.head;
        int heads = 0;
        String[] stripped = new String[rows.length];
        for (int y = 0; y < rows.length; y++) {
            StringBuilder row = new StringBuilder(3);
            for (int x = 0; x < rows[y].length(); x++) {
                char c = rows[y].charAt(x);
                if (c == 'A' || c == 'S') {
                    heads++;
                    row.append(' ');
                } else if (c == 'V') {
                    row.append(' ');
                } else {
                    row.append(c);
                }
            }
            stripped[y] = row.toString();
        }
        this.headInputCount = heads;
        this.chassisRows = trimPattern(stripped);
    }

    private static String[] trimPattern(String[] grid) {
        int minY = grid.length;
        int maxY = -1;
        int minX = Integer.MAX_VALUE;
        int maxX = -1;
        for (int y = 0; y < grid.length; y++) {
            for (int x = 0; x < grid[y].length(); x++) {
                if (grid[y].charAt(x) != ' ') {
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                }
            }
        }
        if (maxY < minY || maxX < minX) return grid;
        String[] trimmed = new String[maxY - minY + 1];
        for (int y = minY; y <= maxY; y++) {
            trimmed[y - minY] = grid[y].substring(minX, maxX + 1);
        }
        return trimmed;
    }

    public ElectricToolCatalog.Definition definition() {
        return definition;
    }

    public ElectricToolItem item() {
        return GTElectricItems.get(id);
    }

    public MaterialPrefix headPrefix() {
        return head;
    }

    /** Input form consumed when installing or replacing the tool head (rods for drill/mixer/jackhammer). */
    public MaterialPrefix inputHeadPrefix() {
        return inputHeadPrefix;
    }

    /** Exact number of matching head-part items consumed to install or replace the head. */
    public int headInputCount() {
        return headInputCount;
    }

    /** Original 3x3 direct-assembly pattern (screws {@code 'T'} use {@code chassisMaterial()}). */
    public String[] rows() {
        return rows.clone();
    }

    /** Trimmed static empty-chassis pattern with head, rod, and battery slots cleared. */
    public String[] chassisRows() {
        return chassisRows.clone();
    }

    /** Whether this tool belongs to the shared LV/MV/HV power-unit chassis family (drill/chainsaw/wrench). */
    public boolean isPowerUnit() {
        return switch (this) {
            case CHAINSAW,
                    WRENCH,
                    MINING_DRILL,
                    WRENCH_MV,
                    MINING_DRILL_MV,
                    CHAINSAW_MV,
                    WRENCH_HV,
                    MINING_DRILL_HV,
                    CHAINSAW_HV -> true;
            default -> false;
        };
    }

    /** Canonical carrier item representing this tool's empty chassis in recipes and creative/viewer lists. */
    public ElectricToolItem chassisCarrierItem() {
        return isPowerUnit() ? GTElectricItems.powerUnit(definition.tier()) : item();
    }

    /** Representative enum entry that emits a static empty-chassis recipe. */
    public ElectricToolAssembly chassisCarrier() {
        if (!isPowerUnit()) return this;
        return switch (definition.tier()) {
            case 1 -> MINING_DRILL;
            case 2 -> MINING_DRILL_MV;
            case 3 -> MINING_DRILL_HV;
            default -> this;
        };
    }

    /** Whether this entry emits a static empty-chassis recipe. */
    public boolean isChassisCarrier() {
        return chassisCarrier() == this;
    }

    /** Canonical bare empty-chassis stack used by recipes, creative tabs, and modular viewer pages. */
    public ItemStack canonicalEmptyChassis() {
        return chassisCarrierItem().emptyChassis();
    }

    /** Whether {@code item} is a canonical bare chassis item (shared power unit or dedicated tool chassis). */
    public static boolean isCanonicalChassisItem(ElectricToolItem item) {
        if (item.isPowerUnitItem()) return true;
        var assembly = byItem(item);
        return assembly != null && !assembly.isPowerUnit();
    }

    /** Canonical bare chassis item for any electric tool or power unit. */
    public static ElectricToolItem canonicalChassisItemFor(ElectricToolItem item) {
        if (item.isPowerUnitItem()) return item;
        var assembly = byItem(item);
        return assembly != null ? assembly.chassisCarrierItem() : item;
    }

    /** All tool variants that a chassis or power unit can transform into when installing a compatible head. */
    public static List<ElectricToolAssembly> headTargetsFor(ElectricToolItem item) {
        if (item.isPowerUnitItem()) {
            return switch (item.energyTier()) {
                case 1 -> List.of(MINING_DRILL, CHAINSAW, WRENCH);
                case 2 -> List.of(MINING_DRILL_MV, CHAINSAW_MV, WRENCH_MV);
                case 3 -> List.of(MINING_DRILL_HV, CHAINSAW_HV, WRENCH_HV);
                default -> List.of();
            };
        }
        var assembly = byItem(item);
        return assembly == null ? List.of() : assembly.headTargetFamily();
    }

    /** All tool variants a chassis of this family can transform into when installing a compatible head. */
    public List<ElectricToolAssembly> headTargetFamily() {
        if (!isPowerUnit()) return List.of(this);
        return switch (definition.tier()) {
            case 1 -> List.of(MINING_DRILL, CHAINSAW, WRENCH);
            case 2 -> List.of(MINING_DRILL_MV, CHAINSAW_MV, WRENCH_MV);
            case 3 -> List.of(MINING_DRILL_HV, CHAINSAW_HV, WRENCH_HV);
            default -> List.of(this);
        };
    }

    public ResourceLocation chassisRecipeId() {
        if (isPowerUnit()) {
            return Mc.gregtechId("electric_tools/chassis/power_unit_" + definition.tierName());
        }
        return Mc.gregtechId("electric_tools/chassis/" + id);
    }

    public static ElectricToolAssembly byId(String id) {
        var assembly = BY_ID.get(id);
        if (assembly == null) throw new IllegalArgumentException("Unknown electric tool " + id);
        return assembly;
    }

    public static @Nullable ElectricToolAssembly byItem(Item item) {
        for (var assembly : values()) {
            if (assembly.item() == item) return assembly;
        }
        return null;
    }

    public static boolean validMaterial(GTMaterial material) {
        return ElectricToolCatalog.validMaterial(material);
    }

    /**
     * Exact material eligibility for this tool (drill, mixer, and jackhammer require both their
     * catalog head prefix and {@code stick} to exist on the material).
     */
    public boolean supportsMaterial(GTMaterial material) {
        if (!validMaterial(material)) return false;
        return !GTItems.getStack(head, material, 1).isEmpty()
                && !GTItems.getStack(inputHeadPrefix, material, 1).isEmpty();
    }

    public List<GTMaterial> validMaterials() {
        var materials = new ArrayList<GTMaterial>();
        for (var material : GTMaterialRegistry.sortedMaterials()) {
            if (supportsMaterial(material)) materials.add(material);
        }
        return List.copyOf(materials);
    }

    public List<ChemicalBatteryItem> compatibleBatteries() {
        var batteries = new ArrayList<ChemicalBatteryItem>();
        for (var entry : GTChemicalBatteries.all()) {
            var block = entry.get();
            if (block.asItem() instanceof ChemicalBatteryItem battery
                    && battery.spec().energyType() == GregTechTags.Energy.EU
                    && battery.spec().tier() == definition.tier()
                    && battery.spec().capacity() > 0) {
                batteries.add(battery);
            }
        }
        return List.copyOf(batteries);
    }

    public ChemicalBatteryItem defaultBattery() {
        return GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.NICKEL_CADMIUM, definition.tier());
    }

    public boolean acceptsBattery(ItemStack battery) {
        return matchBattery(battery) != null;
    }

    public @Nullable ChemicalBatteryItem matchBattery(ItemStack stack) {
        return matchBattery(definition.tier(), stack);
    }

    public static @Nullable ChemicalBatteryItem matchBattery(int tier, ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ChemicalBatteryItem battery)) return null;
        return battery.spec().energyType() == GregTechTags.Energy.EU
                        && battery.spec().tier() == tier
                        && battery.spec().capacity() > 0
                ? battery
                : null;
    }

    /** Resolves the valid tool material represented by a candidate head-part item stack. */
    public @Nullable GTMaterial matchHeadInput(ItemStack stack) {
        if (stack.isEmpty()) return null;
        String expectedSource = PrefixRegistry.sourceName(inputHeadPrefix.getName());
        for (var form : ItemMaterialForms.forms(stack)) {
            if (!PrefixRegistry.sourceName(form.prefix()).equals(expectedSource)) continue;
            var material = GTMaterialRegistry.get(form.material()).resolve();
            if (supportsMaterial(material)) return material;
        }
        GTMaterial taggedMatch = null;
        for (var form : ItemMaterialForms.taggedForms(stack)) {
            if (!PrefixRegistry.sourceName(form.prefix()).equals(expectedSource)) continue;
            var material = GTMaterialRegistry.get(form.material()).resolve();
            if (!supportsMaterial(material)) continue;
            if (taggedMatch != null && taggedMatch != material) return null;
            taggedMatch = material;
        }
        return taggedMatch;
    }

    /** Matches one non-variable slot of the 3x3 direct-assembly grid. */
    public boolean matchesFixedSlot(char symbol, ItemStack stack) {
        if (stack.isEmpty()) return symbol == ' ';
        return switch (symbol) {
            case 'd' -> CraftingTools.matches(stack, GTToolType.SCREWDRIVER);
            case 'h' -> CraftingTools.matches(stack, GTToolType.HARD_HAMMER);
            case 'f' -> CraftingTools.matches(stack, GTToolType.FILE);
            case 'T' -> matchesChassisForm(MaterialPrefix.screw, stack);
            case 'X' -> matchesChassisForm(MaterialPrefix.plateCurved, stack);
            case 'Y' -> matchesChassisForm(ySlotPrefix(), stack);
            case 'Z' -> matchesChassisForm(zSlotPrefix(), stack);
            case 'W' -> stack.is(motorOrPistonItem());
            default -> false;
        };
    }

    private MaterialPrefix ySlotPrefix() {
        return switch (this) {
            case BUZZSAW -> MaterialPrefix.plate;
            case JACKHAMMER_HV -> MaterialPrefix.spring;
            default -> MaterialPrefix.ring;
        };
    }

    private MaterialPrefix zSlotPrefix() {
        return this == TRIMMER ? MaterialPrefix.stickLong : MaterialPrefix.plate;
    }

    public boolean isCraftingToolSymbol(char symbol) {
        return symbol == 'd' || symbol == 'h' || symbol == 'f';
    }

    /** Whether {@code stack} matches any non-variable fixed slot in this tool's 3x3 direct-assembly pattern. */
    public boolean matchesAnyFixedSlot(ItemStack stack) {
        if (stack.isEmpty()) return false;
        for (String row : rows) {
            for (int c = 0; c < row.length(); c++) {
                char symbol = row.charAt(c);
                if (symbol == ' ' || symbol == 'A' || symbol == 'S' || symbol == 'V') continue;
                if (matchesFixedSlot(symbol, stack)) return true;
            }
        }
        return false;
    }

    public Item motorOrPistonItem() {
        boolean piston = this == TRIMMER || this == JACKHAMMER_HV;
        return Objects.requireNonNull(
                GTTechnological.get("compact_electric_" + (piston ? "piston_" : "motor_") + definition.tierName()));
    }

    /** Builds the static empty-chassis recipe for this tool (3x3, or 3x2 when leading/trailing rows are empty). */
    public @Nullable ToolShapedRecipe chassisRecipe() {
        int height = chassisRows.length;
        int width = chassisRows[0].length();
        var ingredients = NonNullList.withSize(width * height, Ingredient.EMPTY);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                char symbol = chassisRows[y].charAt(x);
                if (symbol == ' ') continue;
                var ingredient = fixedIngredient(symbol);
                if (ingredient.isEmpty()) return null;
                ingredients.set(y * width + x, ingredient);
            }
        }
        var base = RecipeLookupCompat.shaped(
                chassisRecipeId(),
                "gt6ce.electric_tools",
                CraftingBookCategory.EQUIPMENT,
                width,
                height,
                ingredients,
                canonicalEmptyChassis());
        return new ToolShapedRecipe(base, false);
    }

    /** Ingredient accepting any compatible EU chemical battery for this tool's voltage tier. */
    public Ingredient batteryIngredient() {
        var batteries = compatibleBatteries();
        if (batteries.isEmpty()) return Ingredient.EMPTY;
        return Ingredient.of(batteries.stream().map(ItemStack::new));
    }

    /** Ingredient accepting the head-part form (or rod for drill/mixer/jackhammer) for {@code material}. */
    public Ingredient headIngredient(GTMaterial material) {
        if (!supportsMaterial(material)) return Ingredient.EMPTY;
        return form(inputHeadPrefix, material);
    }

    /** Display ingredient for one fixed slot symbol, expanding crafting tools ({@code d/h/f}). */
    public Ingredient fixedDisplayIngredient(char symbol) {
        var ingredient = fixedIngredient(symbol);
        return isCraftingToolSymbol(symbol) ? CraftingTools.expand(ingredient) : ingredient;
    }

    public ResourceLocation directSummaryRecipeId() {
        return Mc.gregtechId("electric_tools/direct/" + id);
    }

    public ResourceLocation modularSummaryRecipeId() {
        return Mc.gregtechId("electric_tools/modular/" + id);
    }

    public ResourceLocation directDisplayRecipeId(GTMaterial material) {
        return Mc.gregtechId(
                "electric_tools/direct/" + id + "/" + material.getName().toLowerCase(Locale.ROOT));
    }

    public ResourceLocation modularDisplayRecipeId(GTMaterial material) {
        return Mc.gregtechId(
                "electric_tools/modular/" + id + "/" + material.getName().toLowerCase(Locale.ROOT));
    }

    private record DirectDisplayTemplate(
            ItemMaterialRegistry.CompositionState state,
            boolean tagsBound,
            WeakReference<HolderLookup.Provider> activeLookup,
            Ingredient batteryIngredient,
            ChemicalBatteryItem defaultBattery,
            Ingredient[] fixedSlots) {
        boolean matches(
                ItemMaterialRegistry.CompositionState currentState,
                boolean currentTagsBound,
                @Nullable HolderLookup.Provider currentLookup) {
            return tagsBound == currentTagsBound && state.equals(currentState) && activeLookup.get() == currentLookup;
        }
    }

    private volatile @Nullable DirectDisplayTemplate directDisplayTemplate;

    /** Clears cached fixed-slot display templates across all electric tools. */
    public static void clearDisplayTemplates() {
        for (var assembly : values()) {
            assembly.directDisplayTemplate = null;
        }
    }

    private DirectDisplayTemplate directDisplayTemplate() {
        var state = ItemMaterialRegistry.compositionState();
        boolean tagsBound = Mc.itemTagsBound();
        var activeLookup = RegistryContext.currentActive();
        var cached = directDisplayTemplate;
        if (cached != null && cached.matches(state, tagsBound, activeLookup)) {
            return cached;
        }
        var fixedSlots = new Ingredient[9];
        for (int i = 0; i < 9; i++) {
            char symbol = rows[i / 3].charAt(i % 3);
            if (symbol == ' ' || symbol == 'A' || symbol == 'S' || symbol == 'V') continue;
            fixedSlots[i] = fixedDisplayIngredient(symbol);
        }
        var built = new DirectDisplayTemplate(
                state, tagsBound, new WeakReference<>(activeLookup), batteryIngredient(), defaultBattery(), fixedSlots);
        directDisplayTemplate = built;
        return built;
    }

    /** Builds a concrete 3x3 direct-assembly display recipe for crafting viewers and MaterialAtlas. */
    public @Nullable ShapedRecipe directDisplayRecipe(GTMaterial material) {
        var template = directDisplayTemplate();
        return directDisplayRecipe(
                material, template.batteryIngredient(), template.defaultBattery(), template.fixedSlots());
    }

    /** Builds a concrete 3x3 direct-assembly display recipe for a specific battery ingredient and output battery. */
    public @Nullable ShapedRecipe directDisplayRecipe(
            GTMaterial material, Ingredient batteryIngredient, ChemicalBatteryItem outputBattery) {
        return directDisplayRecipe(
                material,
                batteryIngredient,
                outputBattery,
                directDisplayTemplate().fixedSlots());
    }

    private @Nullable ShapedRecipe directDisplayRecipe(
            GTMaterial material,
            Ingredient batteryIngredient,
            ChemicalBatteryItem outputBattery,
            Ingredient[] fixedSlots) {
        if (!supportsMaterial(material) || batteryIngredient.isEmpty()) {
            return null;
        }
        var headIngredient = form(inputHeadPrefix, material);
        if (headIngredient.isEmpty()) return null;
        var ingredients = NonNullList.withSize(9, Ingredient.EMPTY);
        for (int i = 0; i < 9; i++) {
            char symbol = rows[i / 3].charAt(i % 3);
            if (symbol == ' ') continue;
            Ingredient ingredient = switch (symbol) {
                case 'A', 'S' -> headIngredient;
                case 'V' -> batteryIngredient;
                default -> fixedSlots[i];
            };
            if (ingredient == null || ingredient.isEmpty()) return null;
            ingredients.set(i, ingredient);
        }
        return RecipeLookupCompat.shaped(
                directDisplayRecipeId(material),
                "gt6ce.electric_tools",
                CraftingBookCategory.EQUIPMENT,
                3,
                3,
                ingredients,
                item().assembled(material, outputBattery, 0L));
    }

    /** Builds a concrete shapeless modular-assembly display recipe for crafting viewers and MaterialAtlas. */
    public @Nullable net.minecraft.world.item.crafting.ShapelessRecipe modularDisplayRecipe(GTMaterial material) {
        return modularDisplayRecipe(material, batteryIngredient(), defaultBattery());
    }

    /** Builds a concrete shapeless modular-assembly display recipe for a specific battery ingredient and output battery. */
    public @Nullable net.minecraft.world.item.crafting.ShapelessRecipe modularDisplayRecipe(
            GTMaterial material, Ingredient batteryIngredient, ChemicalBatteryItem outputBattery) {
        if (!supportsMaterial(material) || batteryIngredient.isEmpty()) {
            return null;
        }
        var headIngredient = form(inputHeadPrefix, material);
        if (headIngredient.isEmpty()) return null;
        var ingredients = NonNullList.<Ingredient>create();
        ingredients.add(Ingredient.of(canonicalEmptyChassis()));
        for (int i = 0; i < headInputCount; i++) {
            ingredients.add(headIngredient);
        }
        ingredients.add(batteryIngredient);
        return RecipeLookupCompat.shapeless(
                modularDisplayRecipeId(material),
                "gt6ce.electric_tools",
                CraftingBookCategory.EQUIPMENT,
                item().assembled(material, outputBattery, 0L),
                ingredients);
    }

    private boolean matchesChassisForm(MaterialPrefix prefix, ItemStack stack) {
        String chassisMat = definition.chassisMaterial();
        GTMaterial chassis = GTMaterialRegistry.get(chassisMat);
        var canonicalTag = ItemTags.create(ResourceLocation.parse(
                MaterialEquivalence.canonicalRecipeTag(prefix.getName(), MaterialEquivalence.materialName(chassis))));
        if (stack.is(canonicalTag)) return true;
        if (ItemMaterialForms.matches(prefix.getName(), chassisMat, stack)) return true;
        String source = PrefixRegistry.sourceName(prefix.getName());
        if (!source.equals(prefix.getName()) && ItemMaterialForms.matches(source, chassisMat, stack)) return true;
        String common = MaterialEquivalence.equivalentTagPath(new MaterialEquivalence.Form(prefix, chassis));
        return common != null && MaterialEquivalence.hasForgeTag(stack, common);
    }

    private Ingredient fixedIngredient(char symbol) {
        GTMaterial chassis = GTMaterialRegistry.get(definition.chassisMaterial());
        return switch (symbol) {
            case 'd' -> Ingredient.of(GTToolHelper.displayTool(GTToolType.SCREWDRIVER));
            case 'h' -> Ingredient.of(GTToolHelper.displayTool(GTToolType.HARD_HAMMER));
            case 'f' -> Ingredient.of(GTToolHelper.displayTool(GTToolType.FILE));
            case 'T' -> form(MaterialPrefix.screw, chassis);
            case 'X' -> form(MaterialPrefix.plateCurved, chassis);
            case 'Y' -> form(ySlotPrefix(), chassis);
            case 'Z' -> form(zSlotPrefix(), chassis);
            case 'W' -> Ingredient.of(motorOrPistonItem());
            default -> Ingredient.EMPTY;
        };
    }

    private static Ingredient form(MaterialPrefix prefix, GTMaterial material) {
        if (GTItems.getStack(prefix, material, 1).isEmpty()) return Ingredient.EMPTY;
        String tag =
                MaterialEquivalence.canonicalRecipeTag(prefix.getName(), MaterialEquivalence.materialName(material));
        return Ingredient.of(ItemTags.create(ResourceLocation.parse(tag)));
    }

    /** Registers the static empty-chassis recipes plus the dynamic modular and direct assembly recipes. */
    public static int contribute(GeneratedCraftingSink sink, @Nullable Consumer<ResourceLocation> onAdded) {
        int added = 0;
        for (var assembly : values()) {
            if (!assembly.isChassisCarrier()) continue;
            var chassis = assembly.chassisRecipe();
            if (chassis == null) continue;
            var id = assembly.chassisRecipeId();
            sink.custom(id, chassis);
            if (onAdded != null) onAdded.accept(id);
            added++;
        }
        sink.custom(
                MODULAR_RECIPE_ID, new ElectricToolModularRecipe(MODULAR_RECIPE_ID, CraftingBookCategory.EQUIPMENT));
        if (onAdded != null) onAdded.accept(MODULAR_RECIPE_ID);
        added++;
        sink.custom(
                DIRECT_RECIPE_ID,
                new ElectricToolDirectAssemblyRecipe(DIRECT_RECIPE_ID, CraftingBookCategory.EQUIPMENT));
        if (onAdded != null) onAdded.accept(DIRECT_RECIPE_ID);
        added++;
        return added;
    }
}
