package gregtech.content.recipe;

import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.material.Materials;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.stack.StackData;
import gregtech.engine.tool.GTToolHelper;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;

// Crafting-tool ingredient that preserves exact runtime electric-tool eligibility (head, charge,
// wear, and monkey-wrench mode) across vanilla RecipeManager matching and AE2/viewer transfers.
// Encodes only static item IDs and monkey-wrench flags so JsonOps serialization never touches
// dynamic registries (such as enchantments) during datapack reloads.
public final class CraftingToolIngredient implements ICustomIngredient {
    public static final Codec<Entry> ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Entry::item),
                    Codec.BOOL.optionalFieldOf("monkey_wrench", false).forGetter(Entry::monkeyWrench))
            .apply(instance, Entry::new));
    public static final MapCodec<CraftingToolIngredient> CODEC = ENTRY_CODEC
            .listOf()
            .xmap(CraftingToolIngredient::fromEntries, ingredient -> ingredient.entries)
            .fieldOf("items");
    public static final StreamCodec<RegistryFriendlyByteBuf, Entry> ENTRY_STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC.map(BuiltInRegistries.ITEM::get, BuiltInRegistries.ITEM::getKey),
            Entry::item,
            ByteBufCodecs.BOOL,
            Entry::monkeyWrench,
            Entry::new);
    public static final StreamCodec<RegistryFriendlyByteBuf, CraftingToolIngredient> STREAM_CODEC =
            ENTRY_STREAM_CODEC
                    .apply(ByteBufCodecs.list())
                    .map(CraftingToolIngredient::fromEntries, ingredient -> ingredient.entries);

    public static Ingredient of(List<ItemStack> stacks) {
        return new CraftingToolIngredient(toEntries(stacks)).toVanilla();
    }
*///?} else {
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.common.crafting.AbstractIngredient;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.IIngredientSerializer;

/**
 * Crafting-tool ingredient that preserves exact runtime electric-tool eligibility (head, charge,
 * wear, and monkey-wrench mode) across vanilla RecipeManager matching and AE2/viewer transfers.
 * Encodes only static item IDs and monkey-wrench flags so JSON/network serialization stays compact
 * and independent of dynamic registries during reloads.
 */
public final class CraftingToolIngredient extends AbstractIngredient {
    private static final IIngredientSerializer<CraftingToolIngredient> SERIALIZER = new IIngredientSerializer<>() {
        @Override
        public CraftingToolIngredient parse(FriendlyByteBuf buffer) {
            int count = buffer.readVarInt();
            var list = new ArrayList<Entry>(count);
            for (int i = 0; i < count; i++) {
                var item = BuiltInRegistries.ITEM.get(buffer.readResourceLocation());
                boolean monkey = buffer.readBoolean();
                if (item != Items.AIR) list.add(new Entry(item, monkey));
            }
            return new CraftingToolIngredient(list);
        }

        @Override
        public CraftingToolIngredient parse(JsonObject json) {
            var array = GsonHelper.getAsJsonArray(json, "items");
            var list = new ArrayList<Entry>(array.size());
            for (var element : array) {
                var obj = element.getAsJsonObject();
                var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(GsonHelper.getAsString(obj, "item")));
                boolean monkey = GsonHelper.getAsBoolean(obj, "monkey_wrench", false);
                if (item != Items.AIR) list.add(new Entry(item, monkey));
            }
            return new CraftingToolIngredient(list);
        }

        @Override
        public void write(FriendlyByteBuf buffer, CraftingToolIngredient ingredient) {
            buffer.writeVarInt(ingredient.entries.size());
            for (var entry : ingredient.entries) {
                buffer.writeResourceLocation(BuiltInRegistries.ITEM.getKey(entry.item()));
                buffer.writeBoolean(entry.monkeyWrench());
            }
        }
    };

    public static void registerIngredient() {
        CraftingHelper.register(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_tool"), SERIALIZER);
    }

    public static Ingredient of(List<ItemStack> stacks) {
        return new CraftingToolIngredient(toEntries(stacks));
    }
//?}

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
    public boolean isSimple() {
        return false;
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof CraftingToolIngredient that && entries.equals(that.entries);
    }

    @Override
    public int hashCode() {
        return entries.hashCode();
    }

//? if >=1.21.1 {
    /*@Override
    public java.util.stream.Stream<ItemStack> getItems() {
        return entries.stream().map(Entry::displayStack);
    }

    @Override
    public IngredientType<?> getType() {
        return NeoRecipeSerializers.CRAFTING_TOOL.get();
    }
*///?} else {
    @Override
    public ItemStack[] getItems() {
        var result = new ItemStack[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            result[i] = entries.get(i).displayStack();
        }
        return result;
    }

    @Override
    public boolean isEmpty() {
        return entries.isEmpty();
    }

    @Override
    public IIngredientSerializer<? extends Ingredient> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public JsonElement toJson() {
        var json = new JsonObject();
        json.addProperty("type", "gt6ce:crafting_tool");
        var array = new JsonArray();
        for (var entry : entries) {
            var obj = new JsonObject();
            obj.addProperty("item", BuiltInRegistries.ITEM.getKey(entry.item()).toString());
            if (entry.monkeyWrench()) obj.addProperty("monkey_wrench", true);
            array.add(obj);
        }
        json.add("items", array);
        return json;
    }
//?}
}
