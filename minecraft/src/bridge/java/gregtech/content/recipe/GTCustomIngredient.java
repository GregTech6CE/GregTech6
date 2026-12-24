package gregtech.content.recipe;

import com.mojang.datafixers.util.Unit;
import com.mojang.serialization.MapCodec;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
*///?} else {
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.mojang.serialization.JsonOps;
import net.minecraftforge.common.crafting.AbstractIngredient;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.IIngredientSerializer;
//?}

/**
 * Shared base for custom crafting ingredients across 1.20.1 Forge ({@code AbstractIngredient})
 * and 1.21.1 NeoForge ({@code ICustomIngredient}), backed by a single DFU {@link MapCodec} and
 * {@link FriendlyByteBuf} wire codec per ingredient type.
 */
//? if >=1.21.1 {
/*public abstract class GTCustomIngredient implements ICustomIngredient {
    protected GTCustomIngredient() {}
*///?} else {
public abstract class GTCustomIngredient extends AbstractIngredient {
    protected GTCustomIngredient() {
        super();
    }
//?}

    protected abstract Type<? extends GTCustomIngredient> ingredientType();

    @Override
    public abstract boolean test(@Nullable ItemStack stack);

    protected abstract Stream<ItemStack> displayItems();

    protected boolean isDisplayEmpty() {
        return displayItems().findAny().isEmpty();
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    public final Ingredient asIngredient() {
//? if >=1.21.1 {
        /*return toVanilla();
*///?} else {
        return this;
//?}
    }

//? if >=1.21.1 {
    /*@Override
    public final Stream<ItemStack> getItems() {
        return displayItems();
    }

    @Override
    public final IngredientType<?> getType() {
        return ingredientType().neoType();
    }
*///?} else {
    @Override
    public final ItemStack[] getItems() {
        return displayItems().toArray(ItemStack[]::new);
    }

    @Override
    public final boolean isEmpty() {
        return isDisplayEmpty();
    }

    @Override
    public final IIngredientSerializer<? extends Ingredient> getSerializer() {
        return ingredientType().forgeSerializer();
    }

    @Override
    public final JsonElement toJson() {
        return ingredientType().encodeJsonUnchecked(this);
    }

    public static void registerAllForge(Type<?>... types) {
        for (var type : types) {
            type.registerForge();
        }
    }
//?}

    /** Descriptor binding one {@link GTCustomIngredient} subtype to JSON and network serialization. */
    public static final class Type<T extends GTCustomIngredient> {
        private final ResourceLocation id;
        private final MapCodec<T> codec;
        private final Function<FriendlyByteBuf, T> networkReader;
        private final BiConsumer<FriendlyByteBuf, T> networkWriter;
//? if >=1.21.1 {
        /*private volatile @Nullable Supplier<? extends IngredientType<T>> neoTypeHolder;
*///?} else {
        private final IIngredientSerializer<T> forgeSerializer;
//?}

        private Type(
                ResourceLocation id,
                MapCodec<T> codec,
                Function<FriendlyByteBuf, T> networkReader,
                BiConsumer<FriendlyByteBuf, T> networkWriter) {
            this.id = Objects.requireNonNull(id, "id");
            this.codec = Objects.requireNonNull(codec, "codec");
            this.networkReader = Objects.requireNonNull(networkReader, "networkReader");
            this.networkWriter = Objects.requireNonNull(networkWriter, "networkWriter");
//? if <1.21.1 {
            this.forgeSerializer = new IIngredientSerializer<>() {
                @Override
                public T parse(FriendlyByteBuf buffer) {
                    return Type.this.networkReader.apply(buffer);
                }

                @Override
                public T parse(JsonObject json) {
                    var parsed = Type.this.codec.codec().parse(JsonOps.INSTANCE, json);
                    var error = parsed.error();
                    if (error.isPresent()) {
                        throw new JsonSyntaxException(
                                "Invalid custom ingredient " + Type.this.id + ": " + error.get().message());
                    }
                    return parsed.result()
                            .orElseThrow(() -> new JsonSyntaxException("Invalid custom ingredient " + Type.this.id));
                }

                @Override
                public void write(FriendlyByteBuf buffer, T ingredient) {
                    Type.this.networkWriter.accept(buffer, ingredient);
                }
            };
//?}
        }

        public static <T extends GTCustomIngredient> Type<T> of(
                ResourceLocation id,
                MapCodec<T> codec,
                Function<FriendlyByteBuf, T> networkReader,
                BiConsumer<FriendlyByteBuf, T> networkWriter) {
            return new Type<>(id, codec, networkReader, networkWriter);
        }

        public static <T extends GTCustomIngredient> Type<T> unit(ResourceLocation id, Supplier<T> singleton) {
            Objects.requireNonNull(singleton, "singleton");
            return of(
                    id,
                    MapCodec.unit(Unit.INSTANCE).xmap(ignored -> singleton.get(), ignored -> Unit.INSTANCE),
                    buffer -> singleton.get(),
                    (buffer, ingredient) -> {});
        }

        public ResourceLocation id() {
            return id;
        }

//? if >=1.21.1 {
        /*public IngredientType<T> createNeoType() {
            return new IngredientType<>(
                    codec, StreamCodec.<FriendlyByteBuf, T>of(networkWriter::accept, networkReader::apply));
        }

        public void bind(Supplier<? extends IngredientType<T>> holder) {
            this.neoTypeHolder = Objects.requireNonNull(holder, "holder");
        }

        IngredientType<T> neoType() {
            var holder = this.neoTypeHolder;
            if (holder == null) {
                throw new IllegalStateException("Unregistered custom ingredient type: " + id);
            }
            return holder.get();
        }
*///?} else {
        public void registerForge() {
            CraftingHelper.register(id, forgeSerializer);
        }

        public static void registerAllForge(Type<?>... types) {
            GTCustomIngredient.registerAllForge(types);
        }

        IIngredientSerializer<T> forgeSerializer() {
            return forgeSerializer;
        }

        @SuppressWarnings("unchecked")
        JsonElement encodeJsonUnchecked(GTCustomIngredient ingredient) {
            return encodeJson((T) ingredient);
        }

        private JsonObject encodeJson(T ingredient) {
            var encoded = codec.codec().encodeStart(JsonOps.INSTANCE, ingredient);
            var error = encoded.error();
            if (error.isPresent()) {
                throw new IllegalStateException(
                        "Failed to encode custom ingredient " + id + ": " + error.get().message());
            }
            var element = encoded.result()
                    .orElseThrow(() -> new IllegalStateException("Failed to encode custom ingredient " + id));
            if (!(element instanceof JsonObject encodedObject)) {
                throw new IllegalStateException(
                        "Expected JSON object encoding for custom ingredient " + id + ", got " + element);
            }
            var json = new JsonObject();
            json.addProperty("type", id.toString());
            for (var entry : encodedObject.entrySet()) {
                json.add(entry.getKey(), entry.getValue());
            }
            return json;
        }
//?}
    }
}
