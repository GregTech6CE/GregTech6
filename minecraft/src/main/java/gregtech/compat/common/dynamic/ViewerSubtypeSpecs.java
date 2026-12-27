package gregtech.compat.common.dynamic;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import gregtech.compat.common.ElectricToolModularCatalog;
import gregtech.content.block.OreBlock;
import gregtech.content.item.CannedFoodItem;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.PortableFluidContainerItem;
import gregtech.content.item.WoodenBucketItem;
import gregtech.engine.fluid.FluidDisplayBinding;
import gregtech.engine.recipe.UsbRecipeDisplayBinding;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Single source of truth for EMI comparison keys and JEI subtype keys across all GT6CE item
 * families that require semantic identity rather than raw NBT/component comparison.
 */
public final class ViewerSubtypeSpecs {
    private static final String KEY_HEAD = "head";
    private static final String KEY_HANDLE = "handle";

    private ViewerSubtypeSpecs() {}

    /** Lookup context differentiating recipe-slot matching from ingredient/catalog listing. */
    public enum Context {
        RECIPE,
        INGREDIENT
    }

    @FunctionalInterface
    public interface KeyExtractor {
        String extract(ItemStack stack, Context context);
    }

    /** One registered item paired with its semantic viewer subtype extractor. */
    public record Entry(Item item, KeyExtractor extractor) {
        public Entry {
            Objects.requireNonNull(item, "item");
            Objects.requireNonNull(extractor, "extractor");
        }

        public String key(ItemStack stack, Context context) {
            return extractor.extract(stack, context);
        }

        public String recipeKey(ItemStack stack) {
            return extractor.extract(stack, Context.RECIPE);
        }
    }

    /**
     * Collects all shared item subtype entries for EMI ({@code Comparison.compareData}) and JEI
     * ({@code ISubtypeRegistration}):
     * <ul>
     *   <li>USB data sticks ({@link UsbRecipeDisplayBinding})</li>
     *   <li>Canned food items ({@link CannedFoodItem})</li>
     *   <li>Ore blocks keyed by host rock ({@link OreBlock})</li>
     *   <li>Portable fluid vessels and wooden buckets ({@link PortableFluidContainerItem},
     *       {@link WoodenBucketItem})</li>
     *   <li>Electric tools ({@link ElectricToolItem})</li>
     *   <li>Manual GT tools keyed by tool type, head material, and handle material while ignoring
     *       durability wear ({@link GTToolItem})</li>
     * </ul>
     */
    public static List<Entry> allEntries() {
        var byItem = new LinkedHashMap<Item, Entry>();
        KeyExtractor usb = (stack, context) -> UsbRecipeDisplayBinding.subtype(stack);
        for (Item stick : UsbRecipeDisplayBinding.sticks()) {
            byItem.putIfAbsent(stick, new Entry(stick, usb));
        }
        for (Item item : Mc.items()) {
            KeyExtractor extractor = extractorFor(item);
            if (extractor != null) {
                byItem.putIfAbsent(item, new Entry(item, extractor));
            }
        }
        return List.copyOf(byItem.values());
    }

    /** Returns the shared subtype extractor for {@code item}, or {@code null} if none applies. */
    public static @Nullable KeyExtractor extractorFor(@Nullable Item item) {
        if (item == null) {
            return null;
        }
        if (item instanceof CannedFoodItem) {
            return (stack, context) -> "";
        }
        if (item instanceof BlockItem block && block.getBlock() instanceof OreBlock) {
            return (stack, context) -> OreBlock.viewerSubtype(stack);
        }
        if (item instanceof PortableFluidContainerItem || item instanceof WoodenBucketItem) {
            return (stack, context) -> vesselSubtype(stack);
        }
        if (item instanceof ElectricToolItem) {
            return ViewerSubtypeSpecs::electricToolSubtype;
        }
        if (item instanceof GTToolItem) {
            return (stack, context) -> manualToolSubtype(stack);
        }
        return null;
    }

    /**
     * Semantic identity for a manual {@link GTToolItem}: {@code toolType + headMaterial + handleMaterial},
     * ignoring durability wear, enchantments, custom names, and other transient stack data.
     */
    public static String manualToolSubtype(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        if (!(stack.getItem() instanceof GTToolItem tool)) {
            return "";
        }
        return manualToolSubtype(tool.toolType(), StackData.read(stack));
    }

    /** Pure tag-based extraction for manual tool identity, independent of durability fields. */
    public static String manualToolSubtype(GTToolType toolType, @Nullable CompoundTag customData) {
        Objects.requireNonNull(toolType, "toolType");
        if (customData == null || !customData.contains(GTToolHelper.ROOT, Tag.TAG_COMPOUND)) {
            return formatManualToolKey(toolType.id(), null, null);
        }
        CompoundTag stats = customData.getCompound(GTToolHelper.ROOT);
        return formatManualToolKey(toolType.id(), stats.getString(KEY_HEAD), stats.getString(KEY_HANDLE));
    }

    /** Formats the canonical manual tool subtype key from tool type id, head, and handle names. */
    public static String formatManualToolKey(
            String toolTypeId, @Nullable String headMaterial, @Nullable String handleMaterial) {
        Objects.requireNonNull(toolTypeId, "toolTypeId");
        return toolTypeId + "|" + normalizeMaterialName(headMaterial) + "|" + normalizeMaterialName(handleMaterial);
    }

    /** Semantic identity for modular {@link ElectricToolItem} stacks. */
    public static String electricToolSubtype(@Nullable ItemStack stack, Context context) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        return ElectricToolModularCatalog.viewerSubtype(stack);
    }

    /** Fluid identity, amount, and metadata key for portable fluid containers and wooden buckets. */
    public static String vesselSubtype(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        var contents = StackCompat.fluidContained(stack);
        if (contents.isEmpty()) {
            return "";
        }
        return formatVesselKey(
                BuiltInRegistries.FLUID.getKey(contents.fluid()), contents.amount(), FluidCompat.metadataKey(contents));
    }

    /** Formats the canonical vessel content key from fluid id, millibucket amount, and metadata key. */
    public static String formatVesselKey(
            @Nullable ResourceLocation fluidId, long amount, @Nullable String metadataKey) {
        if (fluidId == null || amount <= 0L) {
            return "";
        }
        return fluidId + "/" + amount + "/" + (metadataKey == null ? "" : metadataKey);
    }

    /** Subtype key for JEI fluid display items ({@code GTFluidItems}). */
    public static String fluidDisplaySubtype(@Nullable ItemStack stack, @Nullable HolderLookup.Provider lookup) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        return FluidDisplayBinding.subtype(stack, lookup);
    }

    private static String normalizeMaterialName(@Nullable String name) {
        if (name == null || name.isBlank() || "NULL".equals(name)) {
            return "";
        }
        return name;
    }
}
