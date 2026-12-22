package gregtech.engine.tool;

import gregtech.content.tool.MaterialToolEnchantments;
import gregtech.engine.stack.EnchantmentCompat;
import gregtech.engine.stack.RegistryContext;
import gregtech.engine.stack.StackData;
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
        if (data != null && data.contains(GTToolHelper.ROOT)) {
            EnchantmentCompat.stripSpecific(stack, applicableCanonicalIds(stack), MaterialToolEnchantments::id);
        }
        if (data != null
                && (data.contains("gt.material_enchantments.v1")
                        || data.contains(APPLIED)
                        || data.contains(SUSPENDED))) {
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
        if (stack.getItem() instanceof gregtech.content.item.ElectricToolItem electric && !electric.hasHead(stack)) {
            clear(stack);
            return;
        }
        var data = StackData.read(stack);
        if (data == null || !data.contains(GTToolHelper.ROOT)) return;
        var removed =
                EnchantmentCompat.stripSpecific(stack, applicableCanonicalIds(stack), MaterialToolEnchantments::id);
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

    /** Enchantment holders resolve against the active data pack, so a detached lookup is a no-op. */
    public static void apply(ItemStack stack, @Nullable HolderLookup.Provider lookup) {
        if (stack.isEmpty()) return;
        if (stack.getItem() instanceof gregtech.content.item.ElectricToolItem electric
                && !electric.isPoweredUsable(stack)) {
            suspend(stack);
            return;
        }
        var data = StackData.readOrEmpty(stack);
        if (!data.contains(GTToolHelper.ROOT)) return;
        if (data.contains(SUSPENDED, 10)) {
            if (lookup == null) return;
            CompoundTag suspended = data.getCompound(SUSPENDED);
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
            data = StackData.readOrEmpty(stack);
        }
        boolean applied = EnchantmentCompat.rebindAndApply(
                stack,
                lookup,
                data.getBoolean(APPLIED),
                MaterialToolEnchantments::id,
                () -> applicableEnchantments(stack));
        if (applied) {
            StackData.update(stack, tag -> {
                tag.remove("gt.material_enchantments.v1");
                tag.putBoolean(APPLIED, true);
            });
        }
    }

    private static Set<String> applicableCanonicalIds(ItemStack stack) {
        var ids = new LinkedHashSet<String>();
        for (String raw : applicableEnchantments(stack).keySet()) {
            ids.add(MaterialToolEnchantments.id(raw));
        }
        return ids;
    }

    private static Map<String, Integer> applicableEnchantments(ItemStack stack) {
        var material = GTToolHelper.getHead(stack);
        if (stack.getItem() instanceof gregtech.content.item.ElectricToolItem electric) {
            if (electric.isPowerUnitItem()) return Map.of();
            String original = electric.definition().original();
            var flags = gregtech.content.tool.OriginalToolFlags.of(original);
            return MaterialToolEnchantments.of(flags.mining(), flags.weapon(), flags.ranged(), material);
        }
        return MaterialToolEnchantments.of(GTToolHelper.getType(stack).definition(), material);
    }
}
