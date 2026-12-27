package gregtech.compat.common.dynamic.families;

import gregtech.GregTechConfig;
import gregtech.api.material.GTMaterial;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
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
import java.util.Objects;
import java.util.function.BooleanSupplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Dynamic crafting display for optional {@link GTToolRepairRecipe} tool merging.
 *
 * <p>Active only when both {@link GregTechConfig.Rule#TOOL_MERGING} is enabled and
 * {@link GTToolRepairRecipe#RECIPE_ID} is present as a {@link GTToolRepairRecipe} in the active
 * {@link RecipeManager}. Produces {@link TransferPolicy#DISPLAY_ONLY} specs (never craft-transfer
 * or BoM tree entries) showing two damaged same-head/same-handle tools combined with the exact
 * {@code +5%} durability bonus computed by {@link GTToolRepairRecipe}.</p>
 */
public final class ToolRepairRecipeFamily implements DynamicRecipeFamily {
    public static final String FAMILY_ID = "tool_repair";

    private record RepairPair(ItemStack damaged, ItemStack repaired) {}

    private final BooleanSupplier mergingEnabled;

    public ToolRepairRecipeFamily() {
        this(GregTechConfig.Rule.TOOL_MERGING::enabled);
    }

    ToolRepairRecipeFamily(BooleanSupplier mergingEnabled) {
        this.mergingEnabled = Objects.requireNonNull(mergingEnabled, "mergingEnabled");
    }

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
        if (!isActive(manager)) {
            return List.of();
        }
        var toolItems = new ArrayList<GTToolItem>();
        for (var holder : GTToolItems.all().values()) {
            Item item = holder.get();
            if (item instanceof GTToolItem tool) {
                toolItems.add(tool);
            }
        }
        toolItems.sort(Comparator.comparing(t -> t.toolType().id()));

        var frames = new ArrayList<CycleSpec.CorrelatedFrames.Frame>();
        var indexStacks = new ArrayList<ItemStack>();
        for (GTToolItem tool : toolItems) {
            ItemStack sample = CraftingTools.displayStackFor(tool);
            RepairPair pair = repairPairFor(sample);
            if (pair == null) continue;
            indexStacks.add(sample.copy());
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
                List.of(new SlotSpec.Cycled(0, indexStacks, false), new SlotSpec.Cycled(1, indexStacks, false)),
                frames.get(0).output(),
                indexStacks,
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                new CycleSpec.CorrelatedFrames(frames),
                null));
    }

    @Override
    public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
        if (!isActive(manager)) {
            return LookupResult.EMPTY;
        }
        ItemStack focus = ToolFamilySupport.singleItemFocus(query);
        if (focus == null || !(focus.getItem() instanceof GTToolItem)) {
            return LookupResult.EMPTY;
        }
        RepairPair pair = repairPairFor(focus);
        if (pair == null) {
            return LookupResult.EMPTY;
        }
        GTToolType type = GTToolHelper.getType(focus);
        GTMaterial head = GTToolHelper.getHead(focus);
        GTMaterial handle = GTToolHelper.getHandle(focus);
        for (ItemStack candidate : query.candidateItems()) {
            if (candidate.isEmpty()) {
                continue;
            }
            if (GTToolHelper.getType(candidate) != type
                    || GTToolHelper.getHead(candidate) != head
                    || GTToolHelper.getHandle(candidate) != handle) {
                return LookupResult.EMPTY;
            }
        }
        String idPath = "tool_repair/"
                + sanitize(type.id())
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
                true,
                null,
                null);
        return LookupResult.exact(List.of(spec));
    }

    boolean isActive(@Nullable RecipeManager manager) {
        return mergingEnabled.getAsBoolean() && hasRepairRecipe(manager);
    }

    private static boolean hasRepairRecipe(@Nullable RecipeManager manager) {
        return manager != null
                && RecipeLookupCompat.byKey(manager, GTToolRepairRecipe.RECIPE_ID) instanceof GTToolRepairRecipe;
    }

    static @Nullable RepairPair repairPairFor(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof GTToolItem) || !GTToolHelper.isUsable(stack)) {
            return null;
        }
        GTToolType type = GTToolHelper.getType(stack);
        GTMaterial head = GTToolHelper.getHead(stack);
        GTMaterial handle = GTToolHelper.getHandle(stack);
        if (type == null || head == null || handle == null) {
            return null;
        }
        ItemStack prototype = GTToolItem.create(type, head, handle);
        if (prototype.isEmpty() || !prototype.isDamageableItem()) {
            return null;
        }
        int max = prototype.getMaxDamage();
        if (max < 2) {
            return null;
        }
        int inputDamage = Math.min(max - 1, Math.max(1, (int) ((long) max * 3L / 4L)));
        long remaining = (long) (max - inputDamage) * 2L + (long) max * 5L / 100L;
        int outputDamage = (int) Math.max(0L, max - remaining);

        ItemStack damaged = prototype.copy();
        damaged.setDamageValue(inputDamage);
        ItemStack repaired = prototype.copy();
        repaired.setDamageValue(outputDamage);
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
