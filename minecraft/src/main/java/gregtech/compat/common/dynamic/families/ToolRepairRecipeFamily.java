package gregtech.compat.common.dynamic.families;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.DynamicRecipeFamily;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.item.GTToolItem;
import gregtech.content.recipe.CraftingTools;
import gregtech.content.recipe.GTToolRepairRecipe;
import gregtech.content.registry.GTToolItems;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Dynamic crafting display for optional {@link GTToolRepairRecipe} tool merging.
 *
 * <p>Active solely when the synced {@link RecipeManager} contains {@link GTToolRepairRecipe#RECIPE_ID}
 * as a {@link GTToolRepairRecipe} (server-side {@code ConfiguredRecipeRules} gates loading by
 * {@code recipes.allow_tool_merging}, preventing client/dedicated-server config drift). Preserves
 * each tool's actual {@link GTToolItem#toolType()} on the inputs (including pocket-tool modes),
 * delegates output construction directly to {@link GTToolRepairRecipe#mergePair}, and gates
 * {@code R} vs {@code U} relevance against the real backend result.</p>
 */
public final class ToolRepairRecipeFamily implements DynamicRecipeFamily {
    public static final String FAMILY_ID = "tool_repair";

    private record RepairPair(ItemStack damaged, ItemStack repaired) {}

    public ToolRepairRecipeFamily() {}

    @Override
    public String familyId() {
        return FAMILY_ID;
    }

    @Override
    public boolean hidesNativeRecipe(ResourceLocation id, @Nullable RecipeManager manager) {
        return GTToolRepairRecipe.RECIPE_ID.equals(id) && hasRepairRecipe(manager);
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
        return staticEmiSpecs(manager, DynamicLookupRegistry.nonNullRegistries(null));
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager, HolderLookup.Provider registries) {
        if (!hasRepairRecipe(manager)) {
            return List.of();
        }
        HolderLookup.Provider activeRegistries = DynamicLookupRegistry.nonNullRegistries(registries);
        var toolItems = new ArrayList<GTToolItem>();
        for (var holder : GTToolItems.all().values()) {
            Item item = holder.get();
            if (item instanceof GTToolItem tool) {
                toolItems.add(tool);
            }
        }
        toolItems.sort(Comparator.comparing(t -> t.toolType().id()));

        var frames = new ArrayList<CycleSpec.CorrelatedFrames.Frame>();
        var inputIndexStacks = new ArrayList<ItemStack>();
        var outputIndexStacks = new ArrayList<ItemStack>();
        for (GTToolItem tool : toolItems) {
            ItemStack sample = CraftingTools.displayStackFor(tool);
            RepairPair pair = repairPairFor(sample, activeRegistries);
            if (pair == null) continue;
            inputIndexStacks.add(sample.copy());
            if (ItemStack.isSameItem(pair.repaired(), sample)) {
                outputIndexStacks.add(sample.copy());
            }
            frames.add(new CycleSpec.CorrelatedFrames.Frame(
                    List.of(pair.damaged(), pair.damaged().copy()), pair.repaired()));
        }
        if (frames.isEmpty()) {
            return List.of();
        }
        return List.of(new CraftingDisplaySpec(
                ToolFamilySupport.syntheticId("tool_repair/summary"),
                FAMILY_ID,
                GridShape.shapeless(2),
                List.of(
                        new SlotSpec.Cycled(0, inputIndexStacks, false),
                        new SlotSpec.Cycled(1, inputIndexStacks, false)),
                frames.get(0).output(),
                outputIndexStacks,
                TransferPolicy.DISPLAY_ONLY,
                false,
                !outputIndexStacks.isEmpty(),
                new CycleSpec.CorrelatedFrames(frames),
                null));
    }

    @Override
    public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
        return lookup(query, manager, DynamicLookupRegistry.nonNullRegistries(null));
    }

    @Override
    public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager, HolderLookup.Provider registries) {
        if (!hasRepairRecipe(manager)) {
            return LookupResult.EMPTY;
        }
        ItemStack focus = ToolFamilySupport.singleItemFocus(query);
        if (focus == null || !(focus.getItem() instanceof GTToolItem focusTool)) {
            return LookupResult.EMPTY;
        }
        GTToolType itemType = focusTool.toolType();
        GTMaterial head = GTToolHelper.getHead(focus);
        GTMaterial handle = GTToolHelper.getHandle(focus);
        for (ItemStack candidate : query.candidateItems()) {
            if (candidate.isEmpty()) {
                continue;
            }
            if (!(candidate.getItem() instanceof GTToolItem candidateTool)
                    || candidateTool.toolType() != itemType
                    || GTToolHelper.getHead(candidate) != head
                    || GTToolHelper.getHandle(candidate) != handle) {
                return LookupResult.EMPTY;
            }
        }
        RepairPair pair = repairPairFor(focus, DynamicLookupRegistry.nonNullRegistries(registries));
        if (pair == null) {
            return LookupResult.EMPTY;
        }
        // Output (R) lookup must only show a repair recipe if the backend actually produces the queried tool item.
        if (query.isOutput()
                && (!ItemStack.isSameItem(pair.repaired(), focus)
                        || GTToolHelper.getHead(pair.repaired()) != head
                        || GTToolHelper.getHandle(pair.repaired()) != handle)) {
            return LookupResult.EMPTY;
        }
        String idPath = "tool_repair/"
                + sanitize(itemType.id())
                + "/"
                + sanitize(head.getName())
                + "_"
                + sanitize(handle.getName());
        var spec = new CraftingDisplaySpec(
                ToolFamilySupport.syntheticId(idPath),
                FAMILY_ID,
                GridShape.shapeless(2),
                List.of(
                        SlotSpec.Exact.of(pair.damaged()),
                        SlotSpec.Exact.of(pair.damaged().copy())),
                pair.repaired(),
                List.of(),
                TransferPolicy.DISPLAY_ONLY,
                false,
                ItemStack.isSameItem(pair.repaired(), focus),
                null,
                null);
        return LookupResult.exact(List.of(spec));
    }

    private static boolean hasRepairRecipe(@Nullable RecipeManager manager) {
        return manager != null
                && RecipeLookupCompat.byKey(manager, GTToolRepairRecipe.RECIPE_ID) instanceof GTToolRepairRecipe;
    }

    static @Nullable RepairPair repairPairFor(ItemStack stack, HolderLookup.Provider registries) {
        if (stack.isEmpty() || !(stack.getItem() instanceof GTToolItem toolItem) || !GTToolHelper.isUsable(stack)) {
            return null;
        }
        GTToolType itemType = toolItem.toolType();
        GTMaterial head = GTToolHelper.getHead(stack);
        GTMaterial handle = GTToolHelper.getHandle(stack);
        if (itemType == null || head == null || handle == null) {
            return null;
        }
        ItemStack prototype = GTToolItem.create(itemType, head, handle);
        if (prototype.isEmpty() || !prototype.isDamageableItem()) {
            return null;
        }
        int max = prototype.getMaxDamage();
        if (max < 2) {
            return null;
        }
        int inputDamage = Math.min(max - 1, Math.max(1, (int) ((long) max * 3L / 4L)));
        ItemStack damaged = prototype.copy();
        damaged.setDamageValue(inputDamage);
        ItemStack repaired = GTToolRepairRecipe.mergePair(damaged, damaged.copy(), registries);
        if (repaired.isEmpty()) {
            return null;
        }
        return new RepairPair(damaged, repaired);
    }

    private static String sanitize(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        var builder = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            builder.append((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' ? c : '_');
        }
        return builder.toString();
    }
}
