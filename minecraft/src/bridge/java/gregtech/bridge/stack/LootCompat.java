package gregtech.bridge.stack;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
//? if >=1.21.1 {
/*import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.SetComponentsFunction;
*///?} else {
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.loot.functions.SetNbtFunction;
//?}

/** Cross-version server loot table lookup and loot-entry stack data propagation. */
public final class LootCompat {
    private LootCompat() {}

    public static Map<String, Object> silkTouchCondition() {
//? if >=1.21.1 {
        /*var enchantment = Map.of("enchantments", "minecraft:silk_touch", "levels", Map.of("min", 1));
        var predicate = Map.of("predicates", Map.of("minecraft:enchantments", List.of(enchantment)));
*///?} else {
        var enchantment = Map.of("enchantment", "minecraft:silk_touch", "levels", Map.of("min", 1));
        var predicate = Map.of("enchantments", List.of(enchantment));
//?}
        return Map.of("condition", "minecraft:match_tool", "predicate", predicate);
    }

    /** Resolves a loot table by ID and propagates item stack data onto loot-table entries. */
//? if >=1.21.1 {
    /*public static LootTable getLootTable(MinecraftServer server, ResourceLocation id) {
        return server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
    }

    public static void applyStackData(LootPoolSingletonContainer.Builder<?> entry, ItemStack stack) {
        for (var component : stack.getComponents()) {
            entry.apply(copyComponent(component));
        }
    }

    private static <T> LootItemConditionalFunction.Builder<?> copyComponent(TypedDataComponent<T> component) {
        return SetComponentsFunction.setComponent(component.type(), component.value());
    }
*///?} else {
    public static LootTable getLootTable(MinecraftServer server, ResourceLocation id) {
        return server.getLootData().getLootTable(id);
    }

    public static void applyStackData(LootPoolSingletonContainer.Builder<?> entry, ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag != null) entry.apply(SetNbtFunction.setTag(tag));
    }
//?}
}
