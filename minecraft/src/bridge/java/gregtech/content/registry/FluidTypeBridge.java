package gregtech.content.registry;

import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
*///?} else {
import java.util.function.Consumer;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.common.SoundActions;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.registries.ForgeRegistries;
//?}

/** Loader-neutral bridge for {@link FluidType} registry lookups and construction. */
public final class FluidTypeBridge {
    private FluidTypeBridge() {}

    public static ResourceKey<Registry<FluidType>> fluidTypeRegistryKey() {
//? if >=1.21.1 {
        /*return NeoForgeRegistries.Keys.FLUID_TYPES;
*///?} else {
        return ForgeRegistries.Keys.FLUID_TYPES;
//?}
    }

    public static @Nullable ResourceLocation fluidTypeId(@Nullable FluidType type) {
        if (type == null) return null;
//? if >=1.21.1 {
        /*return NeoForgeRegistries.FLUID_TYPES.getKey(type);
*///?} else {
        var registry = ForgeRegistries.FLUID_TYPES.get();
        return registry == null ? null : registry.getKey(type);
//?}
    }

    /**
     * Builds a {@link FluidType} with default bucket fill/empty sounds, lazy localized description,
     * and client texture/tint extensions on 1.20.1.
     */
    public static FluidType createFluidType(
            FluidType.Properties properties,
            Supplier<Component> description,
            Supplier<ResourceLocation> clientTexture,
            IntSupplier clientTint) {
        properties
                .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY);
        return new FluidType(properties) {
//? if <1.21.1 {
            @Override
            public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
                consumer.accept(new IClientFluidTypeExtensions() {
                    @Override
                    public ResourceLocation getStillTexture() {
                        return clientTexture.get();
                    }

                    @Override
                    public ResourceLocation getFlowingTexture() {
                        return getStillTexture();
                    }

                    @Override
                    public int getTintColor() {
                        return clientTint.getAsInt();
                    }
                });
            }
//?}

            @Override
            public Component getDescription() {
                return description.get();
            }

            @Override
            public Component getDescription(FluidStack stack) {
                return getDescription();
            }
        };
    }
}
