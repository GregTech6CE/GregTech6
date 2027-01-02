package gregtech.compat.common;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GregTechMaterials;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.MaterialFormKind;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.block.OreHostStone;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialDataRules;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.MaterialItem;
import gregtech.content.recipe.GTToolRecipes;
import gregtech.content.recipe.ToolAssemblyCatalog;
import gregtech.content.registry.*;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidKey;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.tool.GTToolHelper;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

/** Viewer-local index, populated during the same enumeration that registers machine recipes. */
public final class MaterialAtlas {
    public enum Kind {
        MATERIAL("material_atlas", "guide_book"),
        ORE("ore_processing", "crushed_chalcopyrite");
        public final String id;
        private final String icon;

        Kind(String id, String icon) {
            this.id = id;
            this.icon = icon;
        }

        public ItemStack icon() {
            return RecipeViewerIcons.item(icon);
        }

        public Component title() {
            return label(id);
        }
    }

    public static Component label(String key, Object... args) {
        return Component.translatable("gt6ce.atlas." + key, args);
    }

    public static Component name(GTMaterial material) {
        return gregtech.engine.material.MaterialPresentation.name(material);
    }

    public sealed interface Preview permits MachineRow, Assembly {
        ResourceLocation id();

        ItemStack workstation();
    }

    public record MachineRow(RecipeMap map, Recipe recipe, int index, ItemStack workstation) implements Preview {
        boolean isHostDust(int slot) {
            if (slot == 0
                    || recipe.itemInputs.length == 0
                    || (map != MachineRecipeMaps.Crusher
                            && map != MachineRecipeMaps.Hammer
                            && map != MachineRecipeMaps.Centrifuge)) return false;
            var input = recipe.itemInputs[0];
            var form = ItemMaterialForms.usableFormOf(input);
            if (form == null || form.hostId() == null) return false;
            var host = OreHostStone.find(form.hostId());
            if (host == null) return false;
            var profile = gregtech.content.block.stone.OreHostFacts.hostProfile(host.id());
            String gangue = profile == null
                    ? host.smallOreDustMaterial()
                    : profile.hasGangue() ? profile.gangueMaterial() : null;
            if (gangue == null) return false;
            var target = GTMaterialRegistry.get(gangue).getTargetCrushingMaterial();
            var output = recipe.itemOutputs[slot];
            var dust = ItemMaterialForms.nativeItemForm(output);
            return dust != null
                    && dust.name().startsWith("dust")
                    && (dust.material().getName().equals(gangue)
                            || target != null && dust.material() == target.resolve());
        }

        public Component title() {
            return Component.translatableWithFallback(map.internalName, map.displayName);
        }

        public ResourceLocation id() {
            return machineId(map, index);
        }
    }

    public static ResourceLocation machineId(RecipeMap map, int index) {
        return Mc.gregtechId("/machine/" + map.internalName.toLowerCase(Locale.ROOT) + "/" + index);
    }

    public static ResourceLocation toolId(ToolAssemblyCatalog.ToolAssemblyInfo tool) {
        if (tool.producesHead())
            return Mc.gregtechId("/tool_head/" + tool.type().id() + "/" + tool.patternIndex() + "/"
                    + MaterialItem.getMaterial(tool.output()).getId());
        // Keep existing ids for assemblies and the first one-piece pattern.
        var path = "/tool_assembly/" + tool.type().id() + "/";
        if (!tool.headAssembly() && (tool.patternIndex() != 0 || GTToolRecipes.isHeadAssembly(tool.type())))
            path += "shaped/" + tool.patternIndex() + "/";
        return Mc.gregtechId(path + GTToolHelper.getHead(tool.output()).getId());
    }

    public record Assembly(
            ItemStack output,
            ResourceLocation id,
            ToolAssemblyCatalog.ToolAssemblyInfo tool,
            CraftingRecipe crafting,
            List<ItemStack> manualGrid)
            implements Preview {
        public ItemStack workstation() {
            return new ItemStack(net.minecraft.world.item.Items.CRAFTING_TABLE);
        }

        public List<ItemStack> grid() {
            if (tool != null) return manualGrid;
            int width = crafting instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
            var grid = new ArrayList<ItemStack>(Collections.nCopies(9, ItemStack.EMPTY));
            List<net.minecraft.world.item.crafting.Ingredient> ingredients = crafting.getIngredients();
            if (crafting instanceof gregtech.content.recipe.ToolShapelessRecipe conversion)
                ingredients = gregtech.content.recipe.FormConversionDisplay.layout(conversion)
                        .orElse(ingredients);
            for (int i = 0; i < ingredients.size(); i++) {
                var choices = ingredients.get(i).getItems();
                if (choices.length > 0) grid.set(i / width * 3 + i % width, choices[0]);
            }
            return grid;
        }
    }

    /** One display cell payload in the atlas: either an item stack or an exact native fluid amount. */
    public record Icon(ItemStack item, FluidAmount fluid) {
        public static final Icon EMPTY = new Icon(ItemStack.EMPTY, FluidAmount.EMPTY);

        public static Icon of(ItemStack item) {
            return item == null || item.isEmpty() ? EMPTY : new Icon(item, FluidAmount.EMPTY);
        }

        public static Icon of(FluidAmount fluid) {
            return fluid == null || fluid.isEmpty() ? EMPTY : new Icon(ItemStack.EMPTY, fluid);
        }

        public boolean isEmpty() {
            return item.isEmpty() && fluid.isEmpty();
        }

        public boolean isFluid() {
            return !fluid.isEmpty();
        }
    }

    public record Form(String prefix, Icon icon) {
        public ItemStack stack() {
            return icon.item();
        }

        public FluidAmount fluid() {
            return icon.fluid();
        }
    }

    public record Page(Kind kind, Entry entry) {
        public List<ItemStack> byproducts() {
            return kind == Kind.ORE ? List.copyOf(entry.byproducts) : List.of();
        }

        public List<ItemStack> oreOutputs() {
            if (kind != Kind.ORE) return List.of();
            var out = new ArrayList<ItemStack>();
            var seenItems = Collections.newSetFromMap(new IdentityHashMap<Item, Boolean>());
            for (var stack : entry.byproducts) addOutputItem(out, seenItems, stack);
            for (var route : entry.routes.values()) {
                for (var branch : route.branches.values()) {
                    for (var output : branch.outputs.values()) {
                        if (!output.icon.isFluid()) addOutputItem(out, seenItems, output.icon.item());
                    }
                }
            }
            for (var stack : entry.rawRouteOutputs) addOutputItem(out, seenItems, stack);
            return List.copyOf(out);
        }

        public List<FluidAmount> oreFluidOutputs() {
            if (kind != Kind.ORE) return List.of();
            var out = new ArrayList<FluidAmount>();
            var seenFluids = new HashSet<FluidKey>();
            for (var route : entry.routes.values()) {
                for (var branch : route.branches.values()) {
                    for (var output : branch.outputs.values()) {
                        if (output.icon.isFluid()
                                && seenFluids.add(output.icon.fluid().key())) {
                            out.add(output.icon.fluid());
                        }
                    }
                }
            }
            return List.copyOf(out);
        }

        private void addOutputItem(List<ItemStack> out, Set<Item> seenItems, ItemStack stack) {
            if (stack == null || stack.isEmpty()) return;
            var item = stack.getItem();
            if (!seenItems.add(item)) return;
            out.add(stack);
            var form = entry.oreForms.get(item);
            if (form != null && form.prefix().equals("dust")) {
                var target = entry.catalog.get(form.material());
                if (target != null) {
                    for (var pile : target.dustPiles) {
                        if (seenItems.add(pile.getItem())) out.add(pile);
                    }
                }
            }
        }

        public List<ItemStack> lookup() {
            if (kind == Kind.ORE) {
                var feeds = new LinkedHashMap<Item, ItemStack>();
                for (var form : entry.forms)
                    if (!form.icon().isFluid()
                            && (STAGES.contains(stage(form.prefix())) || LOOKUP_ONLY.contains(form.prefix())))
                        feeds.putIfAbsent(form.stack().getItem(), form.stack());
                for (var ore : entry.vanillaOres) feeds.putIfAbsent(ore.getItem(), ore);
                if (!entry.byproducts.isEmpty()) {
                    for (var form : entry.forms) {
                        if (!form.icon().isFluid() && form.prefix().equals("rockGt"))
                            feeds.putIfAbsent(form.stack().getItem(), form.stack());
                    }
                }
                return List.copyOf(feeds.values());
            }
            var stacks = new ArrayList<ItemStack>();
            for (var form : entry.forms) if (!form.icon().isFluid()) stacks.add(form.stack());
            stacks.addAll(entry.products);
            entry.tools.forEach(t -> stacks.add(t.output()));
            return stacks;
        }

        public List<FluidAmount> fluidLookup() {
            if (kind == Kind.ORE) return List.of();
            var fluids = new ArrayList<FluidAmount>();
            for (var form : entry.forms) if (form.icon().isFluid()) fluids.add(form.fluid());
            return List.copyOf(fluids);
        }
    }

    public static final class Entry {
        public final GTMaterial material;
        public final List<Form> forms = new ArrayList<>();
        public final List<Assembly> tools = new ArrayList<>();
        public final List<ItemStack> products = new ArrayList<>();
        public final List<ItemStack> byproducts = new ArrayList<>();
        final List<ItemStack> vanillaOres = new ArrayList<>();
        final List<ItemStack> dustPiles = new ArrayList<>();
        final List<ItemStack> rawRouteOutputs = new ArrayList<>();
        final Set<Item> rawRouteSeen = Collections.newSetFromMap(new IdentityHashMap<>());
        final Map<OreRoute.Key, OreRoute> routes = new LinkedHashMap<>();
        private final Map<Item, Preview> previews;
        private final Map<FluidKey, MachineRow> fluidPreviews;
        private final Map<GTMaterial, Entry> catalog;
        private final Map<Item, OreRoute.Form> oreForms;
        private Icon icon = Icon.EMPTY;
        int orePriority;
        int recipeRevision;

        Entry(GTMaterial material) {
            this(material, Map.of(), Map.of(), Map.of(), Map.of());
        }

        Entry(GTMaterial material, Map<GTMaterial, Entry> catalog, Icon icon) {
            this(material, Map.of(), Map.of(), catalog, Map.of());
            this.icon = icon == null ? Icon.EMPTY : icon;
        }

        private Entry(
                GTMaterial material,
                Map<Item, Preview> previews,
                Map<FluidKey, MachineRow> fluidPreviews,
                Map<GTMaterial, Entry> catalog,
                Map<Item, OreRoute.Form> oreForms) {
            this.material = material;
            this.previews = previews;
            this.fluidPreviews = fluidPreviews;
            this.catalog = catalog;
            this.oreForms = oreForms;
            var source = material.getSourceMod();
            this.orePriority =
                    material.getCompositionComponents().isEmpty() || source != null && "minecraft".equals(source.id)
                            ? 1
                            : 2;
        }

        public Icon icon() {
            return icon;
        }

        private boolean listed(Kind kind) {
            return !icon.isEmpty() && (kind == Kind.MATERIAL || !routes.isEmpty() || !byproducts.isEmpty());
        }

        public Entry component(GTMaterial part) {
            return catalog.get(part.resolve());
        }

        public Preview preview(Icon target) {
            if (target == null || target.isEmpty()) return null;
            return target.isFluid()
                    ? fluidPreviews.get(target.fluid().key())
                    : previews.get(target.item().getItem());
        }

        public Preview preview(ItemStack stack) {
            return stack == null || stack.isEmpty() ? null : previews.get(stack.getItem());
        }
    }

    public static GTMaterial toolMaterial(ItemStack stack) {
        return gregtech.api.addon.platform.AddonTools.headMaterial(stack)
                .map(key -> GTMaterialRegistry.get(key.name()))
                .orElse(null);
    }

    public Page variantPage(Kind kind, ItemStack stack) {
        GTMaterial material;
        var ore = ItemMaterialForms.usableFormOf(stack);
        if (ore != null && (ore.name().equals("ore") || ore.name().equals("oreSmall"))) material = ore.material();
        else if (kind == Kind.MATERIAL) material = toolMaterial(stack);
        else return null;
        var entry = material == null ? null : entries.get(material.resolve());
        return entry != null && entry.listed(kind) ? new Page(kind, entry) : null;
    }

    private final Map<GTMaterial, Entry> entries = new LinkedHashMap<>();
    private final Map<Item, OreRoute.Form> oreForms = new IdentityHashMap<>();
    private final Map<Item, GTMaterial> vanillaOreOwners = new IdentityHashMap<>();
    private final Set<Item> displayItems = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Item, Preview> previews = new IdentityHashMap<>();
    private final Map<FluidKey, MachineRow> fluidPreviews = new HashMap<>();
    private final Map<Item, Preview> craftingPreviews = new IdentityHashMap<>();
    private final Map<RecipeMap, ItemStack> machines = new IdentityHashMap<>();
    private Map<Item, List<Page>> orePagesByItem;
    private Map<FluidKey, List<Page>> orePagesByFluid;
    private int oreIndexRevision = -1;
    private int routesRevision;
    public static final List<String> STAGES = List.of(
            "ore", "oreRaw", "oreDense", "oreSmall", "rawOreChunk", "crushed", "crushedPurified", "crushedCentrifuged");
    private static final Set<String> LOOKUP_ONLY = Set.of("dustSmall", "dustTiny");
    private static final Set<String> UNIFIED_PREFIXES = Set.of(
            "ingot",
            "nugget",
            "gem",
            "stick",
            "dust",
            "dustTiny",
            "plate",
            "plateGem",
            "blockDust",
            "blockGem",
            "blockIngot",
            "blockSolid");

    public static String stage(String prefix) {
        return prefix.equals("oreRaw") || prefix.equals("oreDense") ? "ore" : OreRoute.whole(prefix);
    }

    private static final List<String> ICONS = List.of("ingot", "gem", "dust", "oreRaw", "liquid", "unit");
    private static final Set<RecipeMap> ORE_MACHINES = Set.of(
            MachineRecipeMaps.Crusher,
            MachineRecipeMaps.Hammer,
            MachineRecipeMaps.Bath,
            MachineRecipeMaps.Sluice,
            MachineRecipeMaps.MagneticSeparator,
            MachineRecipeMaps.Centrifuge,
            MachineRecipeMaps.Sifting,
            MachineRecipeMaps.SteamCracking,
            MachineRecipeMaps.Shredder,
            MachineRecipeMaps.Drying,
            MachineRecipeMaps.Mixer,
            MachineRecipeMaps.Electrolyzer,
            MachineRecipeMaps.Anvil,
            MachineRecipeMaps.Mortar);

    public MaterialAtlas(
            List<ToolAssemblyCatalog.ToolAssemblyInfo> assemblies,
            Map<RecipeMap, List<WorkstationGroup>> workstations) {
        this(assemblies, workstations, Client.level());
    }

    // Keep ClientLevel out of the shared index so it can also be built from a server level.
    private static final class Client {
        static Level level() {
            return Minecraft.getInstance().level;
        }
    }

    public MaterialAtlas(
            List<ToolAssemblyCatalog.ToolAssemblyInfo> assemblies,
            Map<RecipeMap, List<WorkstationGroup>> workstations,
            Level level) {
        workstations.forEach((map, groups) -> groups.stream()
                .map(WorkstationGroup::representative)
                .filter(s -> s.getItem() instanceof net.minecraft.world.item.BlockItem)
                .findFirst()
                .or(() -> groups.stream().findFirst().map(WorkstationGroup::representative))
                .ifPresent(stack -> machines.put(map, stack)));
        var catalog = GregTechMaterials.catalog();
        var bindings = catalog.formBindings();
        for (var m : GTMaterialRegistry.sortedMaterials()) {
            if (!m.isValid() || m.resolve() != m) continue;
            var entry = entry(m);
            boolean ambientGas = MaterialDataRules.ambientPhase(m) == MaterialDataRules.AmbientPhase.GAS;
            int best = Integer.MAX_VALUE;
            var forms = new ArrayList<>(bindings.find(new MaterialKey(m.getName())));
            forms.sort(Comparator.comparing((gregtech.api.material.form.MaterialFormBinding f) ->
                            f.form().name())
                    .thenComparing(gregtech.api.material.form.MaterialFormBinding::id));
            var seenItems = Collections.newSetFromMap(new IdentityHashMap<Item, Boolean>());
            for (var form : forms) {
                String prefix = form.form().name();
                if (ambientGas && prefix.equals("scrapGt")) continue;
                var id = Mc.parseId(form.id());
                Icon icon;
                if (form.kind() == MaterialFormKind.FLUID) {
                    var resolvedFluid = BuiltInRegistries.FLUID.get(id);
                    if (resolvedFluid == net.minecraft.world.level.material.Fluids.EMPTY) continue;
                    icon = Icon.of(FluidAmount.of(resolvedFluid, 1000));
                } else {
                    var stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
                    if (stack.isEmpty()) continue;
                    if (UNIFIED_PREFIXES.contains(prefix) && form.id().startsWith("gt6ce:")) {
                        stack = gregtech.engine.material.MaterialUnification.canonical(stack);
                        if (stack.isEmpty()) continue;
                    }
                    if (!seenItems.add(stack.getItem())) continue;
                    icon = Icon.of(stack);
                    if (LOOKUP_ONLY.contains(prefix)) entry.dustPiles.add(stack);
                    displayItems.add(stack.getItem());
                }
                entry.forms.add(new Form(prefix, icon));
                int rank = ICONS.indexOf(prefix);
                if (rank < 0) rank = ICONS.size();
                if (ambientGas && prefix.equals("gas") && form.kind() == MaterialFormKind.FLUID) rank = -1;
                if (rank < best) {
                    entry.icon = icon;
                    best = rank;
                }
            }
            indexOreForms(entry);
        }
        for (var vanilla : gregtech.engine.material.VanillaUnificationDefinitions.entries()) {
            if (gregtech.engine.material.VanillaUnificationDefinitions.oreInputKind(vanilla.itemPath())
                    == gregtech.engine.material.VanillaUnificationDefinitions.OreInputKind.OTHER) continue;
            var material = GTMaterialRegistry.get(vanilla.materialName());
            if (material == null || !material.isValid()) continue;
            var item = BuiltInRegistries.ITEM.get(Mc.parseId("minecraft:" + vanilla.itemPath()));
            if (item == net.minecraft.world.item.Items.AIR) continue;
            var resolved = material.resolve();
            var entry = entries.get(resolved);
            if (entry != null && entry.vanillaOres.stream().noneMatch(s -> s.getItem() == item)) {
                entry.vanillaOres.add(new ItemStack(item));
                entry.orePriority = 0;
                vanillaOreOwners.putIfAbsent(item, resolved);
            }
        }
        for (var entry : entries.values()) {
            if (entry.forms.stream().noneMatch(form -> form.prefix().equals("crushed"))) continue;
            var process = catalog.find(new MaterialKey(entry.material.getName()))
                    .flatMap(definition -> definition.process(MaterialProcessKeys.ORE_PROCESSING));
            if (process.isEmpty()) continue;
            for (var key : process.get().value().byproducts()) {
                var material = GTMaterialRegistry.get(key.name());
                var stack = gregtech.util.OM.dustOrIngot(material, gregtech.api.material.GTValues.U);
                if (!stack.isEmpty() && entry.byproducts.stream().noneMatch(s -> StackCompat.sameItem(s, stack)))
                    entry.byproducts.add(stack);
            }
        }
        gregtech.api.addon.platform.AddonItems.visitMaterialProducts(
                (key, stack) -> product(GTMaterialRegistry.get(key.name()), stack));
        for (var row : assemblies) {
            var tool = new Assembly(row.output(), toolId(row), row, null, row.grid());
            if (row.producesHead()) previews.putIfAbsent(row.output().getItem(), tool);
            else entry(GTToolHelper.getHead(row.output())).tools.add(tool);
        }
        if (level == null) return;
        record ToolKey(GTMaterial material, Item model) {}
        var electricTools = new LinkedHashMap<ToolKey, Assembly>();
        var previewOrder = new HashMap<Item, ResourceLocation>();
        for (var registered : gregtech.bridge.recipe.RecipeLookupCompat.craftingEntries(level.getRecipeManager())) {
            var recipe = registered.recipe();
            var id = registered.id();
            if (!recipe.canCraftInDimensions(3, 3)
                    || recipe.getIngredients().isEmpty()
                    || recipe.getIngredients().size() > 9) continue;
            var result = recipe.getResultItem(level.registryAccess());
            if (result.isEmpty()) continue;
            var assembly = new Assembly(result, id, null, recipe, List.of());
            if (result.getItem() instanceof ElectricToolItem electric) {
                if (electric.hasHead(result)) {
                    var key = new ToolKey(electric.headMaterial(result).resolve(), electric);
                    electricTools.merge(key, assembly, (a, b) -> a.id().compareTo(b.id()) <= 0 ? a : b);
                }
            } else if (displayItems.contains(result.getItem())) {
                var existing = previews.get(result.getItem());
                var existingOrder = previewOrder.get(result.getItem());
                if (existing == null
                        || (!directHead(existing)
                                && (existingOrder != null ? existingOrder : existing.id()).compareTo(id) > 0)) {
                    previews.put(result.getItem(), assembly);
                    previewOrder.put(result.getItem(), id);
                }
            }
        }
        var manager = level.getRecipeManager();
        boolean directActive = ElectricToolModularCatalog.isDirectActive(manager);
        boolean modularActive = ElectricToolModularCatalog.isModularActive(manager);
        if (directActive || modularActive) {
            for (var spec : gregtech.content.tool.ElectricToolAssembly.values()) {
                var item = spec.item();
                for (var material : spec.validMaterials()) {
                    var key = new ToolKey(material.resolve(), item);
                    if (electricTools.containsKey(key)) continue;
                    CraftingRecipe display =
                            directActive ? spec.directDisplayRecipe(material) : spec.modularDisplayRecipe(material);
                    if (display == null) continue;
                    var previewResult = display.getResultItem(level.registryAccess());
                    var baseId = directActive ? spec.directSummaryRecipeId() : spec.modularSummaryRecipeId();
                    var previewId = gregtech.bridge.platform.Mc.gregtechId("/" + baseId.getPath());
                    electricTools.put(key, new Assembly(previewResult, previewId, null, display, List.of()));
                }
            }
        }
        if (gregtech.content.recipe.FormConversionRules.isActive(manager)) {
            var aliases = gregtech.engine.material.ItemMaterialForms.aliases();
            var inputCache = new HashMap<
                    gregtech.engine.material.FormIdentity.Key, net.minecraft.world.item.crafting.Ingredient>();
            for (var entry : gregtech.content.recipe.FormConversionRules.allEntries()) {
                var result = entry.output();
                if (result.isEmpty() || !displayItems.contains(result.getItem())) continue;
                var existing = previews.get(result.getItem());
                var existingOrder = previewOrder.get(result.getItem());
                if (existing != null
                        && (directHead(existing)
                                || (existingOrder != null ? existingOrder : existing.id()).compareTo(entry.id())
                                        <= 0)) {
                    continue;
                }
                var ingredient = inputCache.computeIfAbsent(
                        entry.inputForm(),
                        ignored -> gregtech.content.recipe.FormConversionRules.inputIngredient(entry, aliases));
                var recipe = gregtech.content.recipe.FormConversionRules.displayRecipe(entry, ingredient);
                if (recipe != null) {
                    previews.put(result.getItem(), new Assembly(result, entry.id(), null, recipe, List.of()));
                    previewOrder.put(result.getItem(), entry.id());
                }
            }
        }
        var activeOriginalTemplates = gregtech.content.recipe.OriginalHandCraftingRules.activeTemplates(manager);
        if (!activeOriginalTemplates.isEmpty()) {
            var toolCache = new HashMap<
                    gregtech.content.recipe.OriginalHandCraftingRules.SlotMatcher.Tool,
                    net.minecraft.world.item.crafting.Ingredient>();
            var tagCache = new HashMap<net.minecraft.tags.TagKey<Item>, net.minecraft.world.item.crafting.Ingredient>();
            for (var templateEntry : activeOriginalTemplates.entrySet()) {
                var templateRecipe = templateEntry.getValue();
                for (var entry :
                        gregtech.content.recipe.OriginalHandCraftingRules.entriesForTemplate(templateEntry.getKey())) {
                    if (templateRecipe.isMaterialDisabled(entry.material())) continue;
                    var result = entry.output();
                    if (result.isEmpty() || !displayItems.contains(result.getItem())) continue;
                    var existing = previews.get(result.getItem());
                    var existingOrder = previewOrder.get(result.getItem());
                    if (existing != null
                            && (directHead(existing)
                                    || (existingOrder != null ? existingOrder : existing.id()).compareTo(entry.id())
                                            <= 0)) {
                        continue;
                    }
                    var recipe =
                            gregtech.content.recipe.OriginalHandCraftingRules.displayRecipe(entry, toolCache, tagCache);
                    if (recipe != null) {
                        var previewId =
                                gregtech.compat.common.dynamic.families.OriginalHandCraftingRecipeFamily.exactRecipeId(
                                        entry);
                        previews.put(result.getItem(), new Assembly(result, previewId, null, recipe, List.of()));
                        previewOrder.put(result.getItem(), entry.id());
                    }
                }
            }
        }
        if (gregtech.content.recipe.HandMaterialRules.isActive(manager)) {
            var toolCache = new HashMap<
                    gregtech.content.recipe.HandMaterialRules.SlotMatcher.Tool,
                    net.minecraft.world.item.crafting.Ingredient>();
            var tagCache = new HashMap<net.minecraft.tags.TagKey<Item>, net.minecraft.world.item.crafting.Ingredient>();
            for (var entry : gregtech.content.recipe.HandMaterialRules.allEntries()) {
                var result = entry.output();
                if (result.isEmpty() || !displayItems.contains(result.getItem())) continue;
                var existing = previews.get(result.getItem());
                var existingOrder = previewOrder.get(result.getItem());
                if (existing != null
                        && (directHead(existing)
                                || (existingOrder != null ? existingOrder : existing.id()).compareTo(entry.id())
                                        <= 0)) {
                    continue;
                }
                var recipe = gregtech.content.recipe.HandMaterialRules.displayRecipe(entry, toolCache, tagCache);
                if (recipe != null) {
                    var previewId =
                            gregtech.compat.common.dynamic.families.HandMaterialRecipeFamily.exactRecipeId(entry);
                    previews.put(result.getItem(), new Assembly(result, previewId, null, recipe, List.of()));
                    previewOrder.put(result.getItem(), entry.id());
                }
            }
        }
        var activeStoneTemplates = gregtech.content.recipe.StoneCraftingRules.activeTemplates(manager);
        if (!activeStoneTemplates.isEmpty()) {
            var toolCache = new HashMap<
                    gregtech.content.recipe.StoneCraftingRules.SlotMatcher.Tool,
                    net.minecraft.world.item.crafting.Ingredient>();
            var tagCache = new HashMap<net.minecraft.tags.TagKey<Item>, net.minecraft.world.item.crafting.Ingredient>();
            for (var templateId : activeStoneTemplates.keySet()) {
                for (var entry : gregtech.content.recipe.StoneCraftingRules.entriesForTemplate(templateId)) {
                    var result = entry.output();
                    if (result.isEmpty() || !displayItems.contains(result.getItem())) continue;
                    var existing = previews.get(result.getItem());
                    var existingOrder = previewOrder.get(result.getItem());
                    if (existing != null
                            && (directHead(existing)
                                    || (existingOrder != null ? existingOrder : existing.id()).compareTo(entry.id())
                                            <= 0)) {
                        continue;
                    }
                    var recipe = gregtech.content.recipe.StoneCraftingRules.displayRecipe(entry, toolCache, tagCache);
                    if (recipe != null) {
                        var previewId =
                                gregtech.compat.common.dynamic.families.StoneCraftingRecipeFamily.exactRecipeId(entry);
                        previews.put(result.getItem(), new Assembly(result, previewId, null, recipe, List.of()));
                        previewOrder.put(result.getItem(), entry.id());
                    }
                }
            }
        }
        electricTools.values().stream()
                .sorted(Comparator.comparing(Assembly::id))
                .forEach(tool -> entry(((ElectricToolItem) tool.output().getItem()).headMaterial(tool.output()))
                        .tools
                        .add(tool));
        craftingPreviews.putAll(previews);
    }

    private static boolean directHead(Preview preview) {
        return preview instanceof Assembly assembly
                && assembly.tool() != null
                && assembly.tool().producesHead();
    }

    private void indexOreForms(Entry entry) {
        var wholeItems = new HashMap<String, Item>();
        for (var form : entry.forms) {
            if (!form.icon().isFluid())
                wholeItems.putIfAbsent(form.prefix(), form.stack().getItem());
        }
        for (var form : entry.forms) {
            if (form.icon().isFluid()) continue;
            var item = form.stack().getItem();
            var prefix = form.prefix();
            String whole = OreRoute.whole(prefix);
            var icon = whole.equals(prefix) ? item : wholeItems.getOrDefault(whole, item);
            oreForms.putIfAbsent(item, new OreRoute.Form(entry.material, prefix, icon));
        }
    }

    private OreRoute.Form oreInput(ItemStack stack) {
        var form = oreForms.get(stack.getItem());
        return form != null && STAGES.contains(stage(form.prefix())) ? form : null;
    }

    public void clearMachineRecipes() {
        fluidPreviews.clear();
        previews.clear();
        previews.putAll(craftingPreviews);
        for (var entry : entries.values()) {
            entry.routes.clear();
            entry.rawRouteOutputs.clear();
            entry.rawRouteSeen.clear();
            entry.recipeRevision++;
        }
        orePagesByItem = null;
        orePagesByFluid = null;
        routesRevision++;
    }

    private Entry entry(GTMaterial m) {
        return entries.computeIfAbsent(m.resolve(), key -> new Entry(key, previews, fluidPreviews, entries, oreForms));
    }

    private void product(GTMaterial m, ItemStack stack) {
        var entry = entry(m);
        entry.products.add(stack);
        if (entry.icon.isEmpty()) entry.icon = Icon.of(stack);
        displayItems.add(stack.getItem());
    }

    public void accept(RecipeMap map, Recipe recipe, int index) {
        if (!recipe.enabled
                || recipe.hidden
                || (recipe.fakeRecipe
                        && (recipe.materialInputDisplay(0) == null
                                || (map != MachineRecipeMaps.Anvil && map != MachineRecipeMaps.Mortar)))
                || map == MachineRecipeMaps.DidYouKnow) return;
        var row = new MachineRow(map, recipe, index, machines.getOrDefault(map, ItemStack.EMPTY));
        if (recipe.itemOutputs.length != 0) {
            var primary = recipe.itemOutputs[0];
            if (!primary.isEmpty() && displayItems.contains(primary.getItem())) {
                var old = previews.get(primary.getItem());
                // Keep the direct head recipe visible even when sharpening is also available.
                if (!directHead(old)
                        && (!(old instanceof MachineRow previous) || priority(map) < priority(previous.map())))
                    previews.put(primary.getItem(), row);
            }
        }
        for (var output : recipe.fluidOutputs) {
            if (output == null || output.isEmpty()) continue;
            fluidPreviews.merge(
                    output.key(),
                    row,
                    (old, candidate) -> fluidPriority(candidate) < fluidPriority(old) ? candidate : old);
        }
        if (recipe.itemInputs.length == 0 || map == MachineRecipeMaps.Boxinator || map == MachineRecipeMaps.Unboxinator)
            return;
        var feed = recipe.itemInputs[0];
        var form = oreInput(feed);
        if (form == null) return;
        if (map == MachineRecipeMaps.Sifting) {
            var identity = ItemMaterialForms.usableFormOf(feed);
            var host = identity == null ? null : OreHostStone.find(identity.hostId());
            if (host != null && host.isSediment()) return;
        }
        // Additional maps belong here when they actually refine an ore into a later intermediate.
        if (!ORE_MACHINES.contains(map)
                && Arrays.stream(recipe.itemOutputs)
                        .noneMatch(s -> !s.isEmpty() && oreInput(s) != null && s.getItem() != feed.getItem())) return;
        var targetEntry = entries.get(form.material());
        var collectedRaw = new ArrayList<ItemStack>(4);
        if (OreRoute.collect(targetEntry.routes, form, row, oreForms, collectedRaw)) {
            for (var stack : collectedRaw) {
                var item = stack.getItem();
                if (!targetEntry.rawRouteSeen.add(item)) continue;
                var canonical = gregtech.engine.material.MaterialUnification.canonical(stack);
                if (canonical.isEmpty()) continue;
                var canonicalItem = canonical.getItem();
                if (canonicalItem == item || targetEntry.rawRouteSeen.add(canonicalItem))
                    targetEntry.rawRouteOutputs.add(canonical.copyWithCount(1));
            }
            routesRevision++;
        }
    }

    private static int priority(RecipeMap map) {
        if (map == MachineRecipeMaps.Lathe || map == MachineRecipeMaps.Wiremill || map == MachineRecipeMaps.RollingMill)
            return 0;
        if (map == MachineRecipeMaps.Extruder) return 1;
        return 2;
    }

    private static int fluidPriority(MachineRow row) {
        if (row.map() == MachineRecipeMaps.Electrolyzer) {
            for (var input : row.recipe().fluidInputs) {
                if (input != null && input.fluid() == net.minecraft.world.level.material.Fluids.WATER) return 0;
            }
            return 1;
        }
        return 2;
    }

    public List<Page> pages(Kind kind) {
        var stream = entries.values().stream().filter(e -> e.listed(kind));
        if (kind == Kind.ORE) stream = stream.sorted(Comparator.comparingInt(e -> e.orePriority));
        return stream.map(e -> new Page(kind, e)).toList();
    }

    /** Returns ore processing pages producing or accepting {@code stack}, with its own material first. */
    public List<Page> orePagesForOutput(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return List.of();
        ensureOreOutputIndex();
        var item = stack.getItem();
        var ore = ItemMaterialForms.nativeBlockForm(item);
        if (ore != null && (ore.name().equals("ore") || ore.name().equals("oreSmall"))) {
            if (ItemMaterialForms.usableFormOf(stack) == null) return List.of();
            var entry = entries.get(ore.material().resolve());
            return entry != null && entry.listed(Kind.ORE) ? List.of(new Page(Kind.ORE, entry)) : List.of();
        }
        return orePagesByItem.getOrDefault(item, List.of());
    }

    /** Returns ore processing pages outputting {@code fluid}. */
    public List<Page> orePagesForFluidOutput(FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return List.of();
        ensureOreOutputIndex();
        return orePagesByFluid.getOrDefault(fluid.key(), List.of());
    }

    private void ensureOreOutputIndex() {
        if (orePagesByItem != null && oreIndexRevision == routesRevision) return;
        var itemSets = new IdentityHashMap<Item, LinkedHashSet<Page>>();
        var fluidSets = new HashMap<FluidKey, LinkedHashSet<Page>>();
        for (var page : pages(Kind.ORE)) {
            for (var stack : page.lookup()) indexOreItemOutput(itemSets, stack, page);
            for (var stack : page.oreOutputs()) indexOreItemOutput(itemSets, stack, page);
            for (var fluid : page.oreFluidOutputs()) indexOreFluidOutput(fluidSets, fluid, page);
        }
        var byItem = new IdentityHashMap<Item, List<Page>>(itemSets.size());
        itemSets.forEach((item, set) -> {
            var owner = ownerMaterial(item);
            if (owner == null || set.size() <= 1) {
                byItem.put(item, List.copyOf(set));
                return;
            }
            var ordered = new ArrayList<Page>(set.size());
            for (var page : set) if (page.entry().material == owner) ordered.add(page);
            for (var page : set) if (page.entry().material != owner) ordered.add(page);
            byItem.put(item, List.copyOf(ordered));
        });
        var byFluid = new HashMap<FluidKey, List<Page>>(fluidSets.size());
        fluidSets.forEach((key, set) -> byFluid.put(key, List.copyOf(set)));
        orePagesByItem = byItem;
        orePagesByFluid = byFluid;
        oreIndexRevision = routesRevision;
    }

    private static void indexOreItemOutput(Map<Item, LinkedHashSet<Page>> itemSets, ItemStack stack, Page page) {
        if (stack == null || stack.isEmpty()) return;
        itemSets.computeIfAbsent(stack.getItem(), ignored -> new LinkedHashSet<>())
                .add(page);
    }

    private static void indexOreFluidOutput(
            Map<FluidKey, LinkedHashSet<Page>> fluidSets, FluidAmount fluid, Page page) {
        if (fluid == null || fluid.isEmpty()) return;
        fluidSets.computeIfAbsent(fluid.key(), ignored -> new LinkedHashSet<>()).add(page);
    }

    private GTMaterial ownerMaterial(Item item) {
        var form = oreForms.get(item);
        if (form != null) return form.material();
        return vanillaOreOwners.get(item);
    }
}
