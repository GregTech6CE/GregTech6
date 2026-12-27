package gregtech.bridge.registry;

import gregtech.content.registry.GTFluidType;
import gregtech.client.FluidAppearance;
import gregtech.content.data.RegisteredFluids;
import gregtech.engine.fluid.FluidPhysicalProperties;
import gregtech.engine.mod.GregTechIdentity;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.material.Fluid;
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
    private static final Set<FluidType> NON_LIQUID_TYPES = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final ResourceKey<Registry<FluidType>> FLUID_TYPE_KEY = fluidTypeRegistryKey();

    public static final DeferredRegistry<FluidType> FLUID_TYPES =
            DeferredRegistry.create(FLUID_TYPE_KEY, GregTechIdentity.REGISTRY_NAMESPACE);
    private static final Map<String, DeferredRegistry<FluidType>> ADDON_FLUID_TYPES = new LinkedHashMap<>();

    private FluidTypeBridge() {}

    /** Opaque handle for a registered loader {@code FluidType}, keeping loader types inside the bridge. */
    public static final class RegisteredType {
        private final DeferredRegistry.Entry<FluidType, FluidType> entry;

        private RegisteredType(DeferredRegistry.Entry<FluidType, FluidType> entry) {
            this.entry = entry;
        }

        DeferredRegistry.Entry<FluidType, FluidType> entry() {
            return entry;
        }
    }

    /** Registers a GT6 fluid type under {@code namespace:path} and returns an opaque handle. */
    public static RegisteredType register(String namespace, String path, RegisteredFluids.FluidEntry entry) {
        return new RegisteredType(fluidTypes(namespace).register(path, () -> createFluidType(entry)));
    }

    /** Identity-scoped: never infer phase from negative density or affect another mod's fluids. */
    public static boolean isNonLiquidType(@Nullable FluidType type) {
        return type != null && NON_LIQUID_TYPES.contains(type);
    }

    /** The fluid-type register for a namespace; addon namespaces get their own register. */
    public static DeferredRegistry<FluidType> fluidTypes(String namespace) {
        if (GregTechIdentity.REGISTRY_NAMESPACE.equals(namespace)) return FLUID_TYPES;
        return ADDON_FLUID_TYPES.computeIfAbsent(namespace, id -> DeferredRegistry.create(FLUID_TYPE_KEY, id));
    }

    public static void registerAll(DeferredRegistry.Binder binder) {
        binder.register(FLUID_TYPES);
        ADDON_FLUID_TYPES.values().forEach(binder::register);
    }

    public static @Nullable ResourceLocation fluidTypeId(@Nullable Fluid fluid) {
        return fluid == null ? null : fluidTypeId(fluid.getFluidType());
    }

    public static boolean isLighterThanAir(@Nullable Fluid fluid) {
        return fluid != null && fluid.getFluidType().isLighterThanAir();
    }

    /** Creates a GT6 {@link FluidType} with GT6-specific physical properties and client extensions. */
    public static FluidType createFluidType(RegisteredFluids.FluidEntry entry) {
        FluidType.Properties properties = FluidType.Properties.create()
                .density(FluidPhysicalProperties.density(entry))
                .viscosity(FluidPhysicalProperties.viscosity(entry))
                .lightLevel(entry.luminosity())
                .temperature(entry.temperature())
                .canConvertToSource(false)
                .supportsBoating(false)
                .canHydrate(false)
                .canSwim(false)
                .canDrown(false)
                .fallDistanceModifier(0.0F)
                .motionScale(0.007D);
        boolean nonLiquid = FluidPhysicalProperties.nonLiquid(entry);
        if (nonLiquid) {
            properties
                    .canPushEntity(false)
                    .motionScale(0.0D)
                    .fallDistanceModifier(1.0F)
                    .canExtinguish(false)
                    .canSwim(false)
                    .canDrown(false);
        }
        FluidType type = createFluidType(
                properties,
                () -> GTFluidType.describe(entry, RegisteredFluids.sanitizePath(entry.registryName())),
                () -> FluidAppearance.appearance(entry).texture(),
                () -> FluidAppearance.appearance(entry).tint());
        if (nonLiquid) NON_LIQUID_TYPES.add(type);
        return type;
    }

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
