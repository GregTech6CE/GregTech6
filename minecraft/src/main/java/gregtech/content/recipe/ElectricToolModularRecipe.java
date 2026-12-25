package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTCustomCraftingRecipe;
import gregtech.bridge.stack.EnchantmentCompat;
import gregtech.content.data.GregTechTags;
import gregtech.content.item.ChemicalBatteryItem;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.tool.GTToolEnchantments;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Dynamic shapeless recipe for installing or replacing heads and same-tier EU batteries on any
 * {@link ElectricToolItem}.
 *
 * <p>Same-tier power-unit tools (mining drill, chainsaw, wrench) share one chassis family and may
 * switch between one another by installing the corresponding tool head while keeping the battery
 * and remaining charge intact. Single head swaps (up to 4 slots) and single battery swaps (2 slots)
 * fit in a 2x2 inventory grid; installing both at once works in a 3x3 crafting table.</p>
 */
public final class ElectricToolModularRecipe extends GTCustomCraftingRecipe {
    public static final RecipeSerializer<ElectricToolModularRecipe> SERIALIZER =
            CraftingRecipeCompat.simpleCustomSerializer(ElectricToolModularRecipe::new);

    public ElectricToolModularRecipe(@Nullable ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return parse(grid) != null;
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider access) {
        var plan = parse(grid);
        if (plan == null) return ItemStack.EMPTY;
        var sourceElectric = plan.sourceItem;
        var targetElectric = plan.targetItem;
        ItemStack result;
        boolean normalizeHeadless = plan.headMaterial == null
                && !sourceElectric.hasHead(plan.toolStack)
                && sourceElectric != targetElectric;
        if (targetElectric == sourceElectric && !normalizeHeadless) {
            result = plan.toolStack.copyWithCount(1);
        } else {
            result = targetElectric.emptyChassis();
            targetElectric.copyBatteryStateFrom(sourceElectric, plan.toolStack, result);
            Mc.copyCustomName(plan.toolStack, result);
            var carried = plan.toolStack.copyWithCount(1);
            GTToolEnchantments.clear(carried);
            EnchantmentCompat.copyAll(carried, result);
        }
        if (plan.headMaterial != null) {
            targetElectric.installHead(result, plan.headMaterial);
        }
        if (plan.battery != null) {
            targetElectric.installBattery(result, plan.battery, plan.battery.stored(plan.batteryStack));
        }
        GTToolEnchantments.apply(result, access);
        return result;
    }

    @Override
    protected NonNullList<ItemStack> onGetRemainingItems(CraftingGridView grid) {
        var remaining = super.onGetRemainingItems(grid);
        var plan = parse(grid);
        if (plan == null || plan.battery == null) return remaining;
        var sourceElectric = plan.sourceItem;
        var oldBattery = sourceElectric.batteryItem(plan.toolStack);
        if (oldBattery == null) return remaining;
        long previousCharge = sourceElectric.getEnergyStored(plan.toolStack, GregTechTags.Energy.EU);
        var returned = new ItemStack(oldBattery);
        oldBattery.setCharge(returned, Math.min(oldBattery.spec().capacity(), previousCharge));
        remaining.set(plan.batterySlot, returned);
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }

    private record Plan(
            ItemStack toolStack,
            ElectricToolItem sourceItem,
            ElectricToolItem targetItem,
            @Nullable GTMaterial headMaterial,
            int batterySlot,
            ItemStack batteryStack,
            @Nullable ChemicalBatteryItem battery) {}

    private static @Nullable Plan parse(CraftingGridView grid) {
        int toolSlot = -1;
        ItemStack toolStack = ItemStack.EMPTY;
        ElectricToolItem sourceItem = null;
        for (int i = 0; i < grid.size(); i++) {
            var stack = grid.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof ElectricToolItem electric) {
                if (toolSlot >= 0) return null;
                if (ElectricToolAssembly.headTargetsFor(electric).isEmpty()) return null;
                sourceItem = electric;
                toolSlot = i;
                toolStack = stack;
            }
        }
        if (sourceItem == null) return null;

        int batterySlot = -1;
        ItemStack batteryStack = ItemStack.EMPTY;
        ChemicalBatteryItem battery = null;
        ElectricToolAssembly targetAssembly = null;
        GTMaterial headMaterial = null;
        int headCount = 0;

        var candidates = ElectricToolAssembly.headTargetsFor(sourceItem);
        for (int i = 0; i < grid.size(); i++) {
            if (i == toolSlot) continue;
            var stack = grid.getItem(i);
            if (stack.isEmpty()) continue;
            var candidateBattery = ElectricToolAssembly.matchBattery(sourceItem.energyTier(), stack);
            if (candidateBattery != null) {
                if (battery != null) return null;
                batterySlot = i;
                batteryStack = stack;
                battery = candidateBattery;
                continue;
            }
            ElectricToolAssembly matchedTarget = null;
            GTMaterial matchedMaterial = null;
            if (targetAssembly != null) {
                matchedMaterial = targetAssembly.matchHeadInput(stack);
                if (matchedMaterial != null) matchedTarget = targetAssembly;
            } else {
                for (var candidate : candidates) {
                    var mat = candidate.matchHeadInput(stack);
                    if (mat != null) {
                        matchedTarget = candidate;
                        matchedMaterial = mat;
                        break;
                    }
                }
            }
            if (matchedTarget == null || matchedMaterial == null) return null;
            if (headMaterial != null && headMaterial != matchedMaterial) return null;
            targetAssembly = matchedTarget;
            headMaterial = matchedMaterial;
            headCount++;
        }

        if (targetAssembly != null && headCount != targetAssembly.headInputCount()) return null;
        if (headMaterial == null && battery == null) return null;

        ElectricToolItem resolvedTarget;
        if (targetAssembly != null) {
            resolvedTarget = targetAssembly.item();
        } else if (!sourceItem.hasHead(toolStack)) {
            resolvedTarget = ElectricToolAssembly.canonicalChassisItemFor(sourceItem);
        } else {
            resolvedTarget = sourceItem;
        }
        return new Plan(toolStack, sourceItem, resolvedTarget, headMaterial, batterySlot, batteryStack, battery);
    }
}
