package gregtech.content.recipe;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gregtech.api.material.*;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.material.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;

/** Original concrete material/battery recipe, transmitted by stable identities and rebuilt with native components. */
public final class PoweredToolAssemblyRecipe extends ToolShapedRecipe {
    private final ElectricToolAssembly spec;
    private final GTMaterial material;
    private final ResourceLocation battery;

    public PoweredToolAssemblyRecipe(
            ShapedRecipe base, ElectricToolAssembly spec, GTMaterial material, ItemStack battery) {
        this(base, spec, material, battery, true);
    }

    public PoweredToolAssemblyRecipe(
            ShapedRecipe base, ElectricToolAssembly spec, GTMaterial material, ItemStack battery, boolean expandTools) {
        super(base, false, false, true, "", expandTools);
        this.spec = spec;
        this.material = material;
        this.battery = BuiltInRegistries.ITEM.getKey(battery.getItem());
    }

    private static PoweredToolAssemblyRecipe create(String tool, String material, ResourceLocation battery) {
        var spec = ElectricToolAssembly.byId(tool);
        var recipe =
                spec.recipe(GTMaterialRegistry.get(material), new ItemStack(BuiltInRegistries.ITEM.get(battery)), "");
        if (!(recipe instanceof PoweredToolAssemblyRecipe powered))
            throw new IllegalArgumentException("Invalid electric assembly " + tool + "/" + material + "/" + battery);
        return powered;
    }

    public static final MapCodec<PoweredToolAssemblyRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.STRING.fieldOf("tool").forGetter(r -> r.spec.id),
                    Codec.STRING.fieldOf("material").forGetter(r -> r.material.getName()),
                    ResourceLocation.CODEC.fieldOf("battery").forGetter(r -> r.battery))
            .apply(i, PoweredToolAssemblyRecipe::create));
    private static final StreamCodec<RegistryFriendlyByteBuf, PoweredToolAssemblyRecipe> STREAM_CODEC = StreamCodec.of(
            (buffer, recipe) -> {
                buffer.writeUtf(recipe.spec.id);
                buffer.writeUtf(recipe.material.getName());
                ResourceLocation.STREAM_CODEC.encode(buffer, recipe.battery);
            },
            buffer -> create(buffer.readUtf(), buffer.readUtf(), ResourceLocation.STREAM_CODEC.decode(buffer)));
    public static final RecipeSerializer<PoweredToolAssemblyRecipe> SERIALIZER = new RecipeSerializer<>() {
        public MapCodec<PoweredToolAssemblyRecipe> codec() {
            return CODEC;
        }

        public StreamCodec<RegistryFriendlyByteBuf, PoweredToolAssemblyRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    };

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }
}
