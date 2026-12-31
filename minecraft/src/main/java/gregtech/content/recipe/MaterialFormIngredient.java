package gregtech.content.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gregtech.bridge.recipe.GTCustomIngredient;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemMaterialForms;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Fixed recipe packs are decoded before tag binding. Resolve only when the slot is actually used. */
public final class MaterialFormIngredient extends GTCustomIngredient {
    private static final MapCodec<MaterialFormIngredient> CODEC =
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                            Codec.STRING
                                    .fieldOf("prefix")
                                    .forGetter((MaterialFormIngredient value) ->
                                            value.requirement.key().prefix()),
                            Codec.STRING
                                    .fieldOf("material")
                                    .forGetter((MaterialFormIngredient value) ->
                                            value.requirement.key().material()))
                    .apply(
                            instance,
                            (prefix, material) ->
                                    new MaterialFormIngredient(new FormIdentity.Key(prefix, material), null)));
    public static final Type<MaterialFormIngredient> TYPE = Type.of(
            ResourceLocation.fromNamespaceAndPath("gt6ce", "material_form"),
            CODEC,
            MaterialFormIngredient::read,
            MaterialFormIngredient::write);

    private final CraftingMaterialForms.Requirement requirement;
    private final @Nullable List<Item> serverItems;

    MaterialFormIngredient(FormIdentity.Key key, @Nullable List<Item> serverItems) {
        this.requirement = new CraftingMaterialForms.Requirement(key, Map.of());
        this.serverItems = serverItems == null ? null : List.copyOf(serverItems);
    }

    private static MaterialFormIngredient read(FriendlyByteBuf buffer) {
        var key = new FormIdentity.Key(buffer.readUtf(), buffer.readUtf());
        return new MaterialFormIngredient(
                key, buffer.readList(buf -> BuiltInRegistries.ITEM.get(buf.readResourceLocation())));
    }

    private static void write(FriendlyByteBuf buffer, MaterialFormIngredient ingredient) {
        var key = ingredient.requirement.key();
        buffer.writeUtf(key.prefix());
        buffer.writeUtf(key.material());
        buffer.writeCollection(
                ingredient.items(), (buf, item) -> buf.writeResourceLocation(BuiltInRegistries.ITEM.getKey(item)));
    }

    @Override
    protected Type<MaterialFormIngredient> ingredientType() {
        return TYPE;
    }

    private List<Item> items() {
        if (serverItems != null) return serverItems;
        return ItemMaterialForms.aliases().getOrDefault(requirement.key(), List.of()).stream()
                .filter(requirement::accepts)
                .toList();
    }

    @Override
    public boolean test(@Nullable ItemStack stack) {
        if (stack == null || !requirement.matches(stack)) return false;
        if (serverItems != null) return serverItems.contains(stack.getItem());
        return ItemMaterialForms.aliases()
                        .getOrDefault(requirement.key(), List.of())
                        .contains(stack.getItem())
                && requirement.accepts(stack.getItem());
    }

    @Override
    protected Stream<ItemStack> displayItems() {
        return items().stream().map(ItemStack::new);
    }

    @Override
    protected boolean isDisplayEmpty() {
        // An unresolved required form must never become a blank shaped slot.
        return false;
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof MaterialFormIngredient that
                        && requirement.equals(that.requirement)
                        && Objects.equals(serverItems, that.serverItems);
    }

    @Override
    public int hashCode() {
        return Objects.hash(requirement, serverItems);
    }
}
