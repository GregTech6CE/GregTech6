package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.Mc;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.MaterialItem;
import gregtech.content.registry.GTItems;
import gregtech.content.tool.OriginalToolMaterials;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

/** Material-specific viewer rows for manual tools, their heads and head + handle assemblies. */
public final class ToolAssemblyCatalog {
    private ToolAssemblyCatalog() {}

    /**
     * One tool's manual recipe.
     *
     * @param type          the tool
     * @param inputs        one entry per required <em>item</em>; each entry lists the choices for
     *                      that slot with the body material fixed.
     *                      For a shaped row the order is the pattern's reading order, spaces skipped;
     *                      for a head + handle row it is head, then handle.
     *                      Inner candidate lists and their {@link ItemStack} elements may be shared
     *                      across rows produced by one {@link #build} call as read-only display
     *                      templates and must not be mutated in place
     * @param output        the assembled tool or the material form of its head
     * @param headAssembly  true only for the shapeless head + handle recipe
     * @param pattern       shaped pattern, or null for head + handle rows
     * @param patternIndex  index in the corresponding head or shaped recipe list
     */
    public record ToolAssemblyInfo(
            GTToolType type,
            List<List<ItemStack>> inputs,
            ItemStack output,
            boolean headAssembly,
            @javax.annotation.Nullable GTToolRecipes.Pattern pattern,
            int patternIndex) {
        public ToolAssemblyInfo(
                GTToolType type,
                List<List<ItemStack>> inputs,
                ItemStack output,
                boolean headAssembly,
                GTToolRecipes.Pattern pattern) {
            this(type, inputs, output, headAssembly, pattern, 0);
        }

        /**
         * Returns a 3x3 display grid populated from {@link #inputs}. Non-empty entries reference
         * the underlying read-only template stacks directly and must not be mutated in place.
         */
        public List<ItemStack> grid() {
            var grid = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
            int slot = 0;
            if (pattern == null) {
                for (var cell : inputs) grid.set(slot++, cell.get(0));
            } else {
                for (int y = 0; y < pattern.height(); y++)
                    for (int x = 0; x < pattern.width(); x++)
                        if (pattern.at(x, y) != ' ')
                            grid.set(y * 3 + x, inputs.get(slot++).get(0));
            }
            return grid;
        }

        public boolean producesHead() {
            return ItemMaterialForms.nativeItemForm(output.getItem()) != null;
        }
    }

    public static ResourceLocation recipeId(ToolAssemblyInfo tool) {
        if (tool.producesHead())
            return Mc.gregtechId("/tool_head/" + tool.type().id() + "/" + tool.patternIndex() + "/"
                    + MaterialItem.getMaterial(tool.output()).getId());
        // Keep existing ids for assemblies and the first one-piece pattern.
        var path = "/tool_assembly/" + tool.type().id() + "/";
        if (!tool.headAssembly() && (tool.patternIndex() != 0 || GTToolRecipes.isHeadAssembly(tool.type())))
            path += "shaped/" + tool.patternIndex() + "/";
        return Mc.gregtechId(path + GTToolHelper.getHead(tool.output()).getId());
    }

    public static List<ToolAssemblyInfo> build() {
        return build(material -> true);
    }

    /**
     * Rows whose body material (the head material of a tool, or the material a head is made of)
     * passes {@code materials}. Lets focus lookups build one material's rows without scanning the
     * whole registry for every other material.
     */
    public static List<ToolAssemblyInfo> build(Predicate<GTMaterial> materials) {
        var handles = new HandleCandidates();
        var expandedTools = new EnumMap<GTToolType, List<ItemStack>>(GTToolType.class);
        List<ToolAssemblyInfo> out = new ArrayList<>();
        for (GTToolType type : GTToolType.values()) {
            if (GTToolRecipes.isHeadAssembly(type)) headAndHandle(out, type, handles, materials);
            if (type == GTToolType.FLINT_AND_TINDER) flintAndTinder(out, materials);
            else shaped(out, type, GTToolRecipes.shaped(type), false, handles, expandedTools, materials);
            shaped(out, type, GTToolRecipes.heads(type), true, handles, expandedTools, materials);
        }
        return out;
    }

    private record AssemblyHandles(GTMaterial defaultMaterial, List<ItemStack> templates) {}

    /** Read-only candidate templates shared across rows in one build to avoid deep-copying per row. */
    private static final class HandleCandidates {
        private List<ItemStack> sticks;
        private final Map<GTMaterial, AssemblyHandles> byHead = new IdentityHashMap<>();
        private AssemblyHandles early;

        private HandleCandidates() {}

        private List<ItemStack> sticks() {
            if (sticks == null) sticks = ToolAssemblyCatalog.sticks();
            return sticks;
        }

        private AssemblyHandles early() {
            if (early == null) {
                var options = new ArrayList<ItemStack>();
                for (var stick : sticks())
                    if (OriginalToolMaterials.earlyHandle(
                            GTToolPatternRecipe.formMaterial(stick, MaterialPrefix.stick))) options.add(stick);
                options.add(new ItemStack(Items.BONE));
                options.add(new ItemStack(Items.BAMBOO));
                var wood = GTMaterialRegistry.get("Wood");
                listsHandle(options, wood);
                early = new AssemblyHandles(wood, List.copyOf(options));
            }
            return early;
        }

        private AssemblyHandles forHead(GTMaterial head) {
            return byHead.computeIfAbsent(head, material -> {
                GTMaterial handle = OriginalToolMaterials.defaultHandle(material);
                if (handle == null) return new AssemblyHandles(null, List.of());
                var accepted = new ArrayList<ItemStack>();
                for (var stick : sticks())
                    if (OriginalToolMaterials.acceptsHandle(
                            material, GTToolPatternRecipe.formMaterial(stick, MaterialPrefix.stick)))
                        accepted.add(stick);
                listsHandle(accepted, handle);
                return new AssemblyHandles(handle, List.copyOf(accepted));
            });
        }
    }

    private static List<ItemStack> expandedToolDisplay(
            GTToolType toolType, Map<GTToolType, List<ItemStack>> expandedTools) {
        return expandedTools.computeIfAbsent(toolType, kind -> {
            var sample = GTToolHelper.displayTool(kind);
            if (sample.isEmpty()) return List.of();
            var expanded = CraftingTools.expand(Ingredient.of(sample)).getItems();
            var display = new ArrayList<ItemStack>(expanded.length);
            for (var candidate : expanded) {
                var usable = CraftingTools.displayStackFor(candidate);
                if (!usable.isEmpty()) display.add(usable);
            }
            return List.copyOf(display);
        });
    }

    private static void headAndHandle(
            List<ToolAssemblyInfo> out, GTToolType type, HandleCandidates candidates, Predicate<GTMaterial> materials) {
        var prefix = type == GTToolType.MAGNIFYING_GLASS ? MaterialPrefix.lens : type.headPrefix();
        if (prefix == null) return;
        for (GTMaterial candidate : GTMaterialRegistry.allMaterials()) {
            if (!candidate.isValid() || !type.canUseHead(candidate) || !materials.test(candidate)) continue;
            var stack = GTItems.getStack(prefix, candidate, 1);
            if (stack.isEmpty()) continue;
            var head = GTToolPatternRecipe.formMaterial(stack, prefix);
            if (!OriginalToolMaterials.acceptsAssemblyHead(type.definition(), head)) continue;
            var handles = candidates.forHead(head);
            if (handles.defaultMaterial() == null) continue;
            var output = GTToolItem.create(type, head, handles.defaultMaterial());
            if (!output.isEmpty())
                out.add(new ToolAssemblyInfo(type, List.of(List.of(stack), handles.templates()), output, true, null));
        }
    }

    private static void shaped(
            List<ToolAssemblyInfo> out,
            GTToolType type,
            List<GTToolRecipes.Pattern> patterns,
            boolean head,
            HandleCandidates candidates,
            Map<GTToolType, List<ItemStack>> expandedTools,
            Predicate<GTMaterial> filter) {
        for (int index = 0; index < patterns.size(); index++) {
            var pattern = patterns.get(index);
            var letters = pattern.letters();
            // Resolve tags, independent material families and catalysts once per pattern.
            var fixed = new HashMap<Character, List<ItemStack>>();
            for (char letter : letters) {
                var special = GTToolPatternRecipe.specialIngredient(type, pattern, letter);
                if (special != null) fixed.put(letter, List.of(special.getItems()));
                else if (pattern.tools().containsKey(letter)) {
                    fixed.put(letter, expandedToolDisplay(pattern.tools().get(letter), expandedTools));
                } else if (pattern.gate().items().containsKey(letter))
                    fixed.put(
                            letter, List.of(new ItemStack(pattern.gate().items().get(letter))));
            }
            if (fixed.values().stream()
                    .anyMatch(items -> items.isEmpty() || items.get(0).isEmpty())) continue;
            var forced = pattern.gate().toolMaterial();
            var materials =
                    forced == null ? GTMaterialRegistry.allMaterials() : List.of(GTMaterialRegistry.get(forced));
            for (var material : materials) {
                if (!filter.test(material)) continue;
                if (!GTToolPatternRecipe.acceptsMaterial(type, pattern, material, head)) continue;
                var slots = new HashMap<>(fixed);
                var handle = material;
                if (pattern.normalHandle() && letters.contains('H')) {
                    var handles = pattern.gate().skipHeadGate() ? candidates.early() : candidates.forHead(material);
                    handle = handles.defaultMaterial();
                    if (handle == null) continue;
                    slots.put('H', handles.templates());
                }
                for (char letter : letters) {
                    if (slots.containsKey(letter)) continue;
                    var prefix = letter == 'H'
                            ? MaterialPrefix.stick
                            : GTToolPatternRecipe.materialPrefix(type, pattern, letter);
                    var stack = matchingForm(prefix, material);
                    if (stack.isEmpty()) break;
                    slots.put(letter, List.of(stack));
                }
                if (slots.size() != letters.size()) continue;
                var output = GTToolPatternRecipe.displayResult(type, pattern, head, material, handle);
                if (output.isEmpty()) continue;
                var inputs = new ArrayList<List<ItemStack>>();
                for (String row : pattern.rows())
                    for (int x = 0; x < row.length(); x++)
                        if (row.charAt(x) != ' ') inputs.add(slots.get(row.charAt(x)));
                out.add(new ToolAssemblyInfo(type, List.copyOf(inputs), output, false, pattern, index));
            }
        }
    }

    // Use the registered GT item when a preferred replacement lacks the requested identity.
    private static ItemStack matchingForm(MaterialPrefix prefix, GTMaterial material) {
        var stack = GTItems.getStack(prefix, material);
        if (stack.isEmpty() || GTToolPatternRecipe.formMaterial(stack, prefix) == material) return stack;
        var registered = GTItems.getCreativeStack(prefix, material);
        return GTToolPatternRecipe.formMaterial(registered, prefix) == material ? registered : ItemStack.EMPTY;
    }

    private static void listsHandle(List<ItemStack> handles, GTMaterial target) {
        var sample = GTItems.getStack(MaterialPrefix.stick, target, 1);
        handles.removeIf(stack -> stack.getItem() == sample.getItem());
        handles.add(0, sample);
    }

    private static void flintAndTinder(List<ToolAssemblyInfo> out, Predicate<GTMaterial> filter) {
        var type = GTToolType.FLINT_AND_TINDER;
        var pattern = GTToolRecipes.shaped(type).get(0);
        var flint = GTMaterialRegistry.get("Flint");
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!filter.test(material)) continue;
            var prefixes = OriginalToolMaterials.flintAndTinderPrefixes(material);
            if (prefixes.isEmpty()) continue;
            var striking = new ArrayList<ItemStack>(prefixes.size());
            for (MaterialPrefix prefix : prefixes) {
                ItemStack stack = matchingForm(prefix, material);
                if (!stack.isEmpty()) striking.add(stack);
            }
            if (striking.isEmpty()) continue;
            var output = GTToolItem.create(type, material, flint);
            out.add(new ToolAssemblyInfo(
                    type, List.of(List.copyOf(striking), List.of(new ItemStack(Items.FLINT))), output, false, pattern));
        }
    }

    /** Every registered item of {@code prefix} whose material may be used as this tool's head. */
    public static List<ItemStack> stacksOf(MaterialPrefix prefix, GTToolType type) {
        if (prefix == null) return List.of();
        List<ItemStack> out = new ArrayList<>();
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!material.isValid() || !type.canUseHead(material)) continue;
            ItemStack stack = GTItems.getStack(prefix, material, 1);
            if (!stack.isEmpty()) out.add(stack);
        }
        return out;
    }

    /** The valid handles: GT6 only accepts sticks of materials with the WOOD or SMITHABLE flag. */
    public static List<ItemStack> sticks() {
        List<ItemStack> out = new ArrayList<>();
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!material.isValid() || !GTToolHelper.isValidStick(material)) continue;
            ItemStack stack = GTItems.getStack(MaterialPrefix.stick, material, 1);
            if (!stack.isEmpty()) out.add(stack);
        }
        return out;
    }
}
