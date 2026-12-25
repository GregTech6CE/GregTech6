package gregtech.bridge.stack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentTarget;
import net.minecraft.world.item.enchantment.ItemEnchantments;
*///?} else {
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.item.enchantment.Enchantment;
//?}

/** Cross-version enchantment lookup and stack enchantment helpers. */
public final class EnchantmentCompat {
    private EnchantmentCompat() {}

    /** Item enchantment level by registry ID using {@code level}'s registry access. */
    public static int level(ItemStack stack, ResourceLocation id, LevelAccessor level) {
        return level(stack, id, level.registryAccess());
    }

    /** Item enchantment level by short or namespaced ID ({@code "fortune"} defaults to {@code minecraft:}). */
    public static int level(ItemStack stack, String name, LevelAccessor level) {
        return level(stack, ResourceLocation.parse(name.contains(":") ? name : "minecraft:" + name), level);
    }

//? if >=1.21.1 {
    /*public static @Nullable Object activeRegistryIdentity() {
        var lookup = RegistryContext.currentActive();
        return lookup == null ? null : lookup.lookupOrThrow(Registries.ENCHANTMENT);
    }

    public static int level(ItemStack stack, ResourceLocation id, @Nullable HolderLookup.Provider lookup) {
        var registry = Objects.requireNonNull(lookup, "enchantment lookup needs the registry lookup")
                .lookupOrThrow(Registries.ENCHANTMENT);
        return registry.get(ResourceKey.create(Registries.ENCHANTMENT, id))
                .map(holder -> EnchantmentHelper.getItemEnchantmentLevel(holder, stack))
                .orElse(0);
    }

    public static int fortune(ItemStack stack, LevelAccessor level) {
        return EnchantmentHelper.getItemEnchantmentLevel(
                level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), stack);
    }

    public static int silkTouch(ItemStack stack, LevelAccessor level) {
        return EnchantmentHelper.getItemEnchantmentLevel(
                level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), stack);
    }

    public static int looting(LivingEntity attacker) {
        var enchantment = attacker.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.LOOTING);
        return EnchantmentHelper.getEnchantmentLevel(enchantment, attacker);
    }

    public static void enchantFortune(ItemStack stack, int level, LevelAccessor world) {
        stack.enchant(
                world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), level);
    }

    public static boolean hasAny(ItemStack stack) {
        return !stack.isEmpty() && !stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty();
    }

    public static void clear(ItemStack stack) {
        if (!stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty()) {
            stack.set(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        }
    }

    public static Map<String, Integer> stripSpecific(
            ItemStack stack, Set<String> canonicalIds, UnaryOperator<String> idRemapper) {
        if (stack.isEmpty() || canonicalIds.isEmpty()) return Map.of();
        var existing = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (existing.isEmpty()) return Map.of();
        ItemEnchantments.Mutable mutable = null;
        Map<String, Integer> removed = null;
        for (var entry : existing.entrySet()) {
            var key = entry.getKey().unwrapKey();
            if (key.isEmpty()) continue;
            String canonical = idRemapper.apply(key.get().location().toString());
            if (!canonicalIds.contains(canonical)) continue;
            if (mutable == null) mutable = new ItemEnchantments.Mutable(existing);
            if (removed == null) removed = new LinkedHashMap<>();
            removed.merge(canonical, entry.getIntValue(), Math::max);
            mutable.removeIf(holder -> holder.equals(entry.getKey()));
        }
        if (removed != null) {
            var updated = mutable.toImmutable();
            stack.set(DataComponents.ENCHANTMENTS, updated.isEmpty() ? ItemEnchantments.EMPTY : updated);
            return removed;
        }
        return Map.of();
    }

    public static void copyAll(ItemStack from, ItemStack to) {
        var source = from.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (source.isEmpty()) return;
        var target = new ItemEnchantments.Mutable(to.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY));
        for (var entry : source.entrySet()) {
            target.upgrade(entry.getKey(), entry.getIntValue());
        }
        to.set(DataComponents.ENCHANTMENTS, target.toImmutable());
    }

    public static boolean hasCurse(ItemStack stack) {
        return EnchantmentHelper.getEnchantmentsForCrafting(stack).keySet().stream()
                .anyMatch(holder -> holder.is(EnchantmentTags.CURSE));
    }

    public static int minCostSum(ItemStack stack) {
        return EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet().stream()
                .mapToInt(entry -> entry.getKey().value().getMinCost(entry.getIntValue()))
                .sum();
    }

    public static void copyCurses(ItemStack from, ItemStack to) {
        var source = from.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (source.isEmpty()) return;
        var target = new ItemEnchantments.Mutable(to.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY));
        boolean changed = false;
        for (var entry : source.entrySet()) {
            if (entry.getKey().is(EnchantmentTags.CURSE)) {
                target.upgrade(entry.getKey(), entry.getIntValue());
                changed = true;
            }
        }
        if (changed) to.set(DataComponents.ENCHANTMENTS, target.toImmutable());
    }

    public static void upgradeAll(
            ItemStack stack, Map<ResourceLocation, Integer> levels, @Nullable HolderLookup.Provider lookup) {
        if (levels.isEmpty()) return;
        var registry = Objects.requireNonNull(lookup, "enchantment lookup needs the registry lookup")
                .lookupOrThrow(Registries.ENCHANTMENT);
        var enchantments = new ItemEnchantments.Mutable(
                stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY));
        for (var entry : levels.entrySet()) {
            registry.get(ResourceKey.create(Registries.ENCHANTMENT, entry.getKey()))
                    .ifPresent(holder -> enchantments.upgrade(holder, entry.getValue()));
        }
        stack.set(DataComponents.ENCHANTMENTS, enchantments.toImmutable());
    }

    public static boolean rebindAndApply(
            ItemStack stack,
            @Nullable HolderLookup.Provider lookup,
            boolean alreadyApplied,
            UnaryOperator<String> idRemapper,
            Supplier<Map<String, Integer>> applicableSupplier) {
        if (stack.isEmpty() || lookup == null) return false;
        var existing = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (alreadyApplied && existing.isEmpty()) return false;
        var registry = lookup.lookupOrThrow(Registries.ENCHANTMENT);
        ItemEnchantments.Mutable enchantments = null;
        boolean rebound = false;
        // Copies may outlive a world or cross from the integrated server's catalogue to its client.
        // Resolve by key without reapplying the material bonus or losing player levels/tooltip flags.
        for (var entry : existing.entrySet()) {
            var previous = entry.getKey();
            var key = previous.unwrapKey();
            if (key.isEmpty()) continue;
            var rawKey = key.get();
            String rawId = rawKey.location().toString();
            String remapped = idRemapper.apply(rawId);
            var currentKey = remapped.equals(rawId)
                    ? rawKey
                    : ResourceKey.<Enchantment>create(Registries.ENCHANTMENT, ResourceLocation.parse(remapped));
            var current = registry.getOrThrow(currentKey);
            if (current == previous) continue;
            if (enchantments == null) enchantments = new ItemEnchantments.Mutable(existing);
            enchantments.removeIf(holder -> holder == previous);
            enchantments.upgrade(current, entry.getIntValue());
            rebound = true;
        }
        if (alreadyApplied) {
            if (rebound) stack.set(DataComponents.ENCHANTMENTS, enchantments.toImmutable());
            return false;
        }
        var applicable = applicableSupplier.get();
        if (applicable.isEmpty()) {
            if (rebound) stack.set(DataComponents.ENCHANTMENTS, enchantments.toImmutable());
            return true;
        }
        if (enchantments == null) enchantments = new ItemEnchantments.Mutable(existing);
        var target = enchantments;
        for (var entry : applicable.entrySet()) {
            var key = ResourceKey.<Enchantment>create(
                    Registries.ENCHANTMENT, ResourceLocation.parse(idRemapper.apply(entry.getKey())));
            registry.get(key).ifPresent(holder -> target.upgrade(holder, entry.getValue()));
        }
        stack.set(DataComponents.ENCHANTMENTS, target.toImmutable());
        return true;
    }

    public static float damageBonus(ItemStack stack, Entity target, DamageSource source) {
        return target.level() instanceof ServerLevel server
                ? EnchantmentHelper.modifyDamage(server, stack, target, source, 0)
                : 0;
    }

    public static void postAttack(ItemStack stack, Entity target, DamageSource source) {
        if (!(target.level() instanceof ServerLevel server)) return;
        var owner = source.getEntity() instanceof LivingEntity living ? living : null;
        var inUse = new EnchantedItemInUse(stack, null, owner, ignored -> {});
        for (var entry : stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet()) {
            entry.getKey()
                    .value()
                    .doPostAttack(server, entry.getIntValue(), inUse, EnchantmentTarget.ATTACKER, target, source);
        }
    }

    public static void migrateLegacyIds(ItemStack stack, Level level, UnaryOperator<String> idRemapper) {
        var registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for (var component : List.of(DataComponents.ENCHANTMENTS, DataComponents.STORED_ENCHANTMENTS)) {
            var old = stack.getOrDefault(component, ItemEnchantments.EMPTY);
            ItemEnchantments.Mutable changed = null;
            for (var entry : old.entrySet()) {
                var key = entry.getKey().unwrapKey();
                if (key.isEmpty()) continue;
                var id = key.get().location().toString();
                var replacement = idRemapper.apply(id);
                if (replacement.equals(id)) continue;
                var holder = registry.get(
                        ResourceKey.<Enchantment>create(Registries.ENCHANTMENT, ResourceLocation.parse(replacement)));
                if (holder.isEmpty()) continue;
                if (changed == null) changed = new ItemEnchantments.Mutable(old);
                changed.removeIf(value -> value.equals(entry.getKey()));
                changed.upgrade(holder.get(), entry.getIntValue());
            }
            if (changed != null) stack.set(component, changed.toImmutable());
        }
    }
*///?} else {
    public static @Nullable Object activeRegistryIdentity() {
        return null;
    }

    public static int level(ItemStack stack, ResourceLocation id, @Nullable HolderLookup.Provider lookup) {
        var enchantment = BuiltInRegistries.ENCHANTMENT.get(id);
        return enchantment == null ? 0 : EnchantmentHelper.getItemEnchantmentLevel(enchantment, stack);
    }

    public static int fortune(ItemStack stack, LevelAccessor level) {
        return EnchantmentHelper.getItemEnchantmentLevel(Enchantments.BLOCK_FORTUNE, stack);
    }

    public static int silkTouch(ItemStack stack, LevelAccessor level) {
        return EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SILK_TOUCH, stack);
    }

    public static int looting(LivingEntity attacker) {
        return EnchantmentHelper.getMobLooting(attacker);
    }

    public static void enchantFortune(ItemStack stack, int level, LevelAccessor world) {
        stack.enchant(Enchantments.BLOCK_FORTUNE, level);
    }

    public static boolean hasAny(ItemStack stack) {
        return !stack.isEmpty() && stack.hasTag() && !stack.getTag().getList("Enchantments", 10).isEmpty();
    }

    public static void clear(ItemStack stack) {
        if (stack.hasTag() && stack.getTag().contains("Enchantments")) {
            stack.removeTagKey("Enchantments");
        }
    }

    public static Map<String, Integer> stripSpecific(
            ItemStack stack, Set<String> canonicalIds, UnaryOperator<String> idRemapper) {
        if (stack.isEmpty() || canonicalIds.isEmpty() || !hasAny(stack)) {
            return Map.of();
        }
        var enchantments = EnchantmentHelper.getEnchantments(stack);
        if (enchantments.isEmpty()) return Map.of();
        Map<String, Integer> removed = null;
        for (var entry : List.copyOf(enchantments.entrySet())) {
            var id = BuiltInRegistries.ENCHANTMENT.getKey(entry.getKey());
            if (id == null) continue;
            String canonical = idRemapper.apply(id.toString());
            if (!canonicalIds.contains(canonical)) continue;
            if (removed == null) removed = new LinkedHashMap<>();
            removed.merge(canonical, entry.getValue(), Math::max);
            enchantments.remove(entry.getKey());
        }
        if (removed != null) {
            if (enchantments.isEmpty()) stack.removeTagKey("Enchantments");
            else EnchantmentHelper.setEnchantments(enchantments, stack);
            return removed;
        }
        return Map.of();
    }

    public static void copyAll(ItemStack from, ItemStack to) {
        if (!from.hasTag() || !from.getTag().contains("Enchantments")) return;
        var source = EnchantmentHelper.getEnchantments(from);
        if (source.isEmpty()) return;
        var target = EnchantmentHelper.getEnchantments(to);
        for (var entry : source.entrySet()) {
            target.merge(entry.getKey(), entry.getValue(), Math::max);
        }
        EnchantmentHelper.setEnchantments(target, to);
    }

    public static boolean hasCurse(ItemStack stack) {
        return EnchantmentHelper.getEnchantments(stack).keySet().stream().anyMatch(Enchantment::isCurse);
    }

    public static int minCostSum(ItemStack stack) {
        return EnchantmentHelper.getEnchantments(stack).entrySet().stream()
                .mapToInt(entry -> entry.getKey().getMinCost(entry.getValue()))
                .sum();
    }

    public static void copyCurses(ItemStack from, ItemStack to) {
        var source = EnchantmentHelper.getEnchantments(from);
        if (source.isEmpty()) return;
        var target = EnchantmentHelper.getEnchantments(to);
        boolean changed = false;
        for (var entry : source.entrySet()) {
            if (entry.getKey().isCurse()) {
                target.merge(entry.getKey(), entry.getValue(), Math::max);
                changed = true;
            }
        }
        if (changed) EnchantmentHelper.setEnchantments(target, to);
    }

    public static void upgradeAll(
            ItemStack stack, Map<ResourceLocation, Integer> levels, @Nullable HolderLookup.Provider lookup) {
        if (levels.isEmpty()) return;
        var enchantments = EnchantmentHelper.getEnchantments(stack);
        for (var entry : levels.entrySet()) {
            var enchantment = BuiltInRegistries.ENCHANTMENT.get(entry.getKey());
            if (enchantment != null) enchantments.merge(enchantment, entry.getValue(), Math::max);
        }
        EnchantmentHelper.setEnchantments(enchantments, stack);
    }

    public static boolean rebindAndApply(
            ItemStack stack,
            @Nullable HolderLookup.Provider lookup,
            boolean alreadyApplied,
            UnaryOperator<String> idRemapper,
            Supplier<Map<String, Integer>> applicableSupplier) {
        if (stack.isEmpty() || alreadyApplied) return false;
        var enchantments = EnchantmentHelper.getEnchantments(stack);
        for (var entry : List.copyOf(enchantments.entrySet())) {
            var id = BuiltInRegistries.ENCHANTMENT.getKey(entry.getKey());
            var replacement = BuiltInRegistries.ENCHANTMENT.get(ResourceLocation.parse(idRemapper.apply(id.toString())));
            if (replacement != null && replacement != entry.getKey()) {
                enchantments.remove(entry.getKey());
                enchantments.merge(replacement, entry.getValue(), Math::max);
            }
        }
        for (var entry : applicableSupplier.get().entrySet()) {
            var enchantment =
                    BuiltInRegistries.ENCHANTMENT.get(ResourceLocation.parse(idRemapper.apply(entry.getKey())));
            if (enchantment != null) enchantments.merge(enchantment, entry.getValue(), Math::max);
        }
        EnchantmentHelper.setEnchantments(enchantments, stack);
        return true;
    }

    public static float damageBonus(ItemStack stack, Entity target, DamageSource source) {
        return target instanceof LivingEntity living
                ? EnchantmentHelper.getDamageBonus(stack, living.getMobType())
                : 0;
    }

    public static void postAttack(ItemStack stack, Entity target, DamageSource source) {
        if (target.level().isClientSide) return;
        var fallback = target instanceof EnderDragonPart part ? part.parentMob : target;
        var owner = source.getEntity() instanceof LivingEntity living
                ? living
                : fallback instanceof LivingEntity living ? living : null;
        EnchantmentHelper.getEnchantments(stack).forEach((enchantment, value) -> {
            if (owner != null) enchantment.doPostAttack(owner, target, value);
        });
    }

    public static void migrateLegacyIds(ItemStack stack, Level level, UnaryOperator<String> idRemapper) {
        var tag = StackData.read(stack);
        if (tag == null) return;
        boolean rewritten = false;
        for (String key : new String[] {"Enchantments", "StoredEnchantments"}) {
            if (!tag.contains(key, 9)) continue;
            var list = tag.getList(key, 10);
            boolean changed = false;
            var enchants = new LinkedHashMap<String, Integer>();
            for (int i = 0; i < list.size(); i++) {
                var entry = list.getCompound(i);
                String id = entry.getString("id");
                String replacement = idRemapper.apply(id);
                changed |= !id.equals(replacement);
                enchants.merge(replacement, (int) entry.getShort("lvl"), Math::max);
            }
            if (changed) {
                var updated = new ListTag();
                enchants.forEach((id, value) -> {
                    var entry = new CompoundTag();
                    entry.putString("id", id);
                    entry.putShort("lvl", value.shortValue());
                    updated.add(entry);
                });
                tag.put(key, updated);
                rewritten = true;
            }
        }
        if (rewritten) StackData.write(stack, tag);
    }
//?}
}
