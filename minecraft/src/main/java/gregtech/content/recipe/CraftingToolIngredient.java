package gregtech.content.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gregtech.bridge.recipe.GTCustomIngredient;
import gregtech.bridge.stack.StackData;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.material.Materials;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.tool.GTToolHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

/**
 * Crafting-tool ingredient that preserves exact runtime electric-tool eligibility (head, charge,
 * wear, and monkey-wrench mode) across vanilla RecipeManager matching and AE2/viewer transfers.
 * Encodes only static item IDs and monkey-wrench flags so JSON/network serialization stays compact
 * and independent of dynamic registries during reloads.
 */
public final class CraftingToolIngredient extends GTCustomIngredient {
    public static final Codec<Entry> ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Entry::item),
                    Codec.BOOL.optionalFieldOf("monkey_wrench", false).forGetter(Entry::monkeyWrench))
            .apply(instance, Entry::new));
    public static final MapCodec<CraftingToolIngredient> CODEC = ENTRY_CODEC
            .listOf()
            .xmap(CraftingToolIngredient::fromEntries, ingredient -> ingredient.entries)
            .fieldOf("items");
    public static final Type<CraftingToolIngredient> TYPE = Type.of(
            ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_tool"),
            CODEC,
            CraftingToolIngredient::readNetwork,
            CraftingToolIngredient::writeNetwork);

    public static Ingredient of(List<ItemStack> stacks) {
        return new CraftingToolIngredient(toEntries(stacks)).asIngredient();
    }

    public record Entry(Item item, boolean monkeyWrench) {
        ItemStack displayStack() {
            if (item instanceof ElectricToolItem electric) {
                var assembly = ElectricToolAssembly.byItem(electric);
                if (assembly != null && assembly.supportsMaterial(Materials.Steel)) {
                    var stack = electric.assembledCharged(Materials.Steel, assembly.defaultBattery());
                    if (monkeyWrench) StackData.putBoolean(stack, "gt.monkey_wrench", true);
                    return stack;
                }
                return electric.emptyChassis();
            }
            if (item instanceof GTToolItem tool) {
                var displayed = GTToolHelper.displayTool(tool.toolType());
                return displayed.is(item) ? displayed : new ItemStack(item);
            }
            return new ItemStack(item);
        }
    }

    private final List<Entry> entries;

    private CraftingToolIngredient(List<Entry> entries) {
        var filtered = new ArrayList<Entry>(entries.size());
        for (var entry : entries) {
            if (entry != null && entry.item() != null && entry.item() != Items.AIR) {
                filtered.add(entry);
            }
        }
        this.entries = List.copyOf(filtered);
    }

    private static CraftingToolIngredient fromEntries(List<Entry> entries) {
        return new CraftingToolIngredient(entries);
    }

    private static List<Entry> toEntries(List<ItemStack> stacks) {
        var list = new ArrayList<Entry>(stacks.size());
        for (var stack : stacks) {
            if (stack == null || stack.isEmpty()) continue;
            boolean monkey = stack.getItem() instanceof ElectricToolItem electric && electric.monkeyWrenchMode(stack);
            list.add(new Entry(stack.getItem(), monkey));
        }
        return list;
    }

    private static CraftingToolIngredient readNetwork(FriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        var list = new ArrayList<Entry>(count);
        for (int i = 0; i < count; i++) {
            var item = BuiltInRegistries.ITEM.get(buffer.readResourceLocation());
            boolean monkey = buffer.readBoolean();
            if (item != Items.AIR) list.add(new Entry(item, monkey));
        }
        return new CraftingToolIngredient(list);
    }

    private static void writeNetwork(FriendlyByteBuf buffer, CraftingToolIngredient ingredient) {
        buffer.writeVarInt(ingredient.entries.size());
        for (var entry : ingredient.entries) {
            buffer.writeResourceLocation(BuiltInRegistries.ITEM.getKey(entry.item()));
            buffer.writeBoolean(entry.monkeyWrench());
        }
    }

    @Override
    protected Type<CraftingToolIngredient> ingredientType() {
        return TYPE;
    }

    @Override
    public boolean test(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        for (var entry : entries) {
            if (entry.item() != stack.getItem()) continue;
            if (stack.getItem() instanceof ElectricToolItem electric) {
                if (!electric.canInteract(stack)) continue;
                if (electric.monkeyWrenchMode(stack) != entry.monkeyWrench()) continue;
            }
            return true;
        }
        return false;
    }

    @Override
    protected Stream<ItemStack> displayItems() {
        return entries.stream().map(Entry::displayStack);
    }

    @Override
    protected boolean isDisplayEmpty() {
        return entries.isEmpty();
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof CraftingToolIngredient that && entries.equals(that.entries);
    }

    @Override
    public int hashCode() {
        return entries.hashCode();
    }
}
