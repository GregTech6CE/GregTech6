package gregtech.engine.machine;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.LoaderHooks;
import gregtech.content.data.GregTechConstants;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

/**
 * GT6 {@code GameRegistry.getFuelValue} / {@code GT_API_Proxy} furnace fuel lookup.
 * Burn value * {@link CS#EU_PER_FURNACE_TICK} = heat units (HU).
 */
public final class FurnaceFuelValue {
    private FurnaceFuelValue() {}

    public static long getBurnValue(ItemStack stack) {
        if (stack.isEmpty() || ItemMaterialRegistry.hasStoredContents(stack)) {
            return 0;
        }
        var explicit = originalBurnTime(stack);
        if (explicit != null) return explicit;
        if (stack.is(ItemTags.PLANKS)) {
            return 3L * GregTechConstants.TICKS_PER_SMELT / 2;
        }
        if (stack.is(ItemTags.LOGS)) {
            return 6L * GregTechConstants.TICKS_PER_SMELT;
        }

        return ItemMaterialRegistry.get(stack)
                .map(data -> {
                    long sum = 0;
                    for (var c : data.components()) {
                        long value = getBurnValue(
                                c.material(),
                                data.components().size() == 1
                                        ? ItemMaterialForms.processingPrefix(stack.getItem())
                                        : null,
                                c.amount());
                        if (value <= 0) return 0L; // A wooden handle does not make an iron tool furnace fuel.
                        sum += value;
                    }
                    return clampFuelValue(sum);
                })
                .filter(value -> value > 0)
                .orElseGet(() -> (long) Math.max(0, LoaderHooks.vanillaBurnTime(stack, RecipeType.SMELTING)));
    }

    public static long getHeatUnits(ItemStack stack) {
        return getBurnValue(stack) * GregTechConstants.EU_PER_FURNACE_TICK;
    }

    /** Original explicit item values; never calls the loader hook, avoiding fuel-event recursion. */
    public static Integer originalBurnTime(ItemStack stack) {
        if (stack.isEmpty() || ItemMaterialRegistry.hasStoredContents(stack)) return null;
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        Integer time = gregtech.content.recipe.OriginalSingleItemCatalog.burnTime(id.getNamespace(), id.getPath());
        if (time != null) return time;
        var data = ItemMaterialRegistry.get(stack).orElse(null);
        var form = ItemMaterialForms.nativeItemForm(stack.getItem());
        if (form != null) {
            if (data == null) return 0;
            long total = 0;
            for (var part : data.components()) total += getBurnValue(part.material(), form.prefix(), part.amount());
            return (int) clampFuelValue(total);
        }
        var block = ItemMaterialForms.nativeBlockForm(stack.getItem());
        if (block != null) {
            if (data == null || !data.material().isValid()) return 0;
            return (int) MaterialFuelRules.blockBurnValue(data.material(), block.blockPrefix(), data.components());
        }
        // The loader also queries non-form bark items, including half-unit dry bark.
        if (data != null
                && data.components().size() == 1
                && data.material().resolve().getName().equals("Bark"))
            return (int)
                    getBurnValue(data.material(), ItemMaterialForms.processingPrefix(stack.getItem()), data.amount());
        return null;
    }

    public static long getBurnValue(GTMaterial material, @Nullable MaterialPrefix prefix, long amount) {
        return MaterialFuelRules.getBurnValue(material, prefix, amount);
    }

    public static long scaleUnits(long value, long unit, long amount) {
        return MaterialFuelRules.scaleUnits(value, unit, amount);
    }

    public static long clampFuelValue(long value) {
        return MaterialFuelRules.clampFuelValue(value);
    }
}
