package gregtech.engine.tool;

import gregtech.bridge.stack.EnchantmentCompat;
import gregtech.bridge.stack.RegistryContext;
import gregtech.bridge.stack.StackData;
import gregtech.content.tool.MaterialToolEnchantments;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Applies the original material enchantment table to real enchantment data.
 *
 * <p>GT tools reject vanilla external enchanting, while any externally attached non-material
 * enchantments or curses remain untouched when material enchantments are suspended on unpowered
 * electric tools or stripped on head changes. 1.21 enchantments use the active data-pack registry,
 * never detached holders.</p>
 */
public final class GTToolEnchantments {
    private GTToolEnchantments() {}

    private static final String APPLIED = "gt.material_enchantments.v2";
    private static final String SUSPENDED = "gt.material_enchantments.suspended";

    public static void applyCurrent(ItemStack stack) {
        apply(stack, RegistryContext.currentActive());
    }

    /**
     * Strips only the current head's material enchantments and resets application markers before
     * head replacement or stripping, leaving any non-material enchantments and curses intact.
     */
    public static void clear(ItemStack stack) {
        if (stack.isEmpty()) return;
        var data = StackData.read(stack);
        if (data != null && data.contains(GTToolHelper.ROOT) && EnchantmentCompat.hasAny(stack)) {
            EnchantmentCompat.stripSpecific(stack, applicableCanonicalIds(stack, data), MaterialToolEnchantments::id);
        }
        if (hasTrackingMarkers(data)) {
            StackData.update(stack, tag -> {
                tag.remove("gt.material_enchantments.v1");
                tag.remove(APPLIED);
                tag.remove(SUSPENDED);
            });
        }
    }

    /**
     * Suspends active material enchantments on an unpowered electric tool without clearing
     * non-material enchantments, curses, or the one-time {@code APPLIED} marker.
     */
    public static void suspend(ItemStack stack) {
        if (stack.isEmpty()) return;
        var data = StackData.read(stack);
        boolean hasHead =
                !(stack.getItem() instanceof gregtech.content.item.ElectricToolItem electric) || electric.hasHead(data);
        suspendWithData(stack, data, hasHead);
    }

    /**
     * Single-snapshot tick entry point for {@link gregtech.content.item.ElectricToolItem#inventoryTick}
     * to avoid redundant {@link StackData#read(ItemStack)} copies and steady-state allocations.
     */
    public static void applyElectricTick(
            ItemStack stack,
            @Nullable HolderLookup.Provider lookup,
            @Nullable CompoundTag data,
            boolean hasHead,
            boolean poweredUsable) {
        if (stack.isEmpty()) return;
        if (!poweredUsable) {
            suspendWithData(stack, data, hasHead);
            return;
        }
        if (data == null || !data.contains(GTToolHelper.ROOT)) return;
        applyWithData(stack, lookup, data);
    }

    /** Enchantment holders resolve against the active data pack, so a detached lookup is a no-op. */
    public static void apply(ItemStack stack, @Nullable HolderLookup.Provider lookup) {
        if (stack.isEmpty()) return;
        if (stack.getItem() instanceof gregtech.content.item.ElectricToolItem electric) {
            if (!StackData.hasCustomData(stack)) return;
            var data = StackData.read(stack);
            boolean hasHead = electric.hasHead(data);
            boolean poweredUsable = electric.isPoweredUsable(stack, data);
            applyElectricTick(stack, lookup, data, hasHead, poweredUsable);
            return;
        }
        var data = StackData.read(stack);
        if (data == null || !data.contains(GTToolHelper.ROOT)) return;
        applyWithData(stack, lookup, data);
    }

    private static void suspendWithData(ItemStack stack, @Nullable CompoundTag data, boolean hasHead) {
        if (!hasHead) {
            if (data != null && (data.contains(GTToolHelper.ROOT) || hasTrackingMarkers(data))) {
                clear(stack);
            }
            return;
        }
        if (data == null || !data.contains(GTToolHelper.ROOT) || !EnchantmentCompat.hasAny(stack)) return;
        var removed = EnchantmentCompat.stripSpecific(
                stack, applicableCanonicalIds(stack, data), MaterialToolEnchantments::id);
        if (removed.isEmpty()) return;
        StackData.update(stack, tag -> {
            CompoundTag suspended =
                    tag.contains(SUSPENDED, 10) ? tag.getCompound(SUSPENDED).copy() : new CompoundTag();
            for (var entry : removed.entrySet()) {
                int existing = suspended.getInt(entry.getKey());
                suspended.putInt(entry.getKey(), Math.max(existing, entry.getValue()));
            }
            tag.put(SUSPENDED, suspended);
        });
    }

    private static void applyWithData(ItemStack stack, @Nullable HolderLookup.Provider lookup, CompoundTag data) {
        CompoundTag current = data;
        if (current.contains(SUSPENDED, 10)) {
            if (lookup == null) return;
            CompoundTag suspended = current.getCompound(SUSPENDED);
            var restored = new LinkedHashMap<ResourceLocation, Integer>();
            for (String key : suspended.getAllKeys()) {
                int level = suspended.getInt(key);
                if (level <= 0) continue;
                var id = ResourceLocation.tryParse(MaterialToolEnchantments.id(key));
                if (id != null) restored.merge(id, level, Math::max);
            }
            if (!restored.isEmpty()) {
                EnchantmentCompat.upgradeAll(stack, restored, lookup);
            }
            StackData.update(stack, tag -> tag.remove(SUSPENDED));
            current = StackData.readOrEmpty(stack);
        }
        boolean alreadyApplied = current.getBoolean(APPLIED);
        CompoundTag snapshot = current;
        boolean applied = EnchantmentCompat.rebindAndApply(
                stack,
                lookup,
                alreadyApplied,
                MaterialToolEnchantments::id,
                alreadyApplied ? Map::of : () -> applicableEnchantments(stack, snapshot));
        if (applied) {
            StackData.update(stack, tag -> {
                tag.remove("gt.material_enchantments.v1");
                tag.putBoolean(APPLIED, true);
            });
        }
    }

    private static boolean hasTrackingMarkers(@Nullable CompoundTag data) {
        return data != null
                && (data.contains("gt.material_enchantments.v1") || data.contains(APPLIED) || data.contains(SUSPENDED));
    }

    private static Set<String> applicableCanonicalIds(ItemStack stack, CompoundTag data) {
        var ids = new LinkedHashSet<String>();
        for (String raw : applicableEnchantments(stack, data).keySet()) {
            ids.add(MaterialToolEnchantments.id(raw));
        }
        return ids;
    }

    private static Map<String, Integer> applicableEnchantments(ItemStack stack, CompoundTag data) {
        var material = GTToolHelper.getHead(data);
        if (stack.getItem() instanceof gregtech.content.item.ElectricToolItem electric) {
            if (electric.isPowerUnitItem()) return Map.of();
            String original = electric.definition().original();
            var flags = gregtech.content.tool.OriginalToolFlags.of(original);
            return MaterialToolEnchantments.of(flags.mining(), flags.weapon(), flags.ranged(), material);
        }
        return MaterialToolEnchantments.of(GTToolHelper.getType(stack).definition(), material);
    }
}
