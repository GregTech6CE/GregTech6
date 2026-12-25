package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.RegisteredFluids;
import gregtech.engine.addon.AddonMaterials;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidPhysicalProperties;
import gregtech.engine.fluid.FluidVisualPolicy;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.platform.Mc;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;
//?}

/** GT6 fluid registry holder — DeferredRegistries and lookup maps populated by {@code Loader_Fluids}. */
public final class GTFluids {
    private static final java.util.Set<FluidType> NON_LIQUID_TYPES =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** Identity-scoped: never infer phase from negative density or affect another mod's fluids. */
    public static boolean isNonLiquidType(FluidType type) {
        return NON_LIQUID_TYPES.contains(type);
    }

    /**
     * Registry namespace of a generated fluid: the owning addon of the material it was derived
     * from, otherwise {@code gt6ce}. Built-in definitions keep their namespace even when an addon
     * material binds to their existing fluid; that binding supplies metadata, not ownership.
     */
    public static String namespace(RegisteredFluids.FluidEntry entry) {
        if (RegisteredFluids.isBuiltInDefinition(entry)) return GregTechIdentity.MOD_ID;
        String materialKey = entry.materialKey();
        if (materialKey == null) materialKey = RegisteredFluids.boundMaterial(entry.registryName());
        if (materialKey == null) return GregTechIdentity.MOD_ID;
        GTMaterial material = GTMaterialRegistry.get(materialKey);
        if (material == null || !material.isValid()) return GregTechIdentity.MOD_ID;
        return AddonMaterials.namespaceOf(material.resolve());
    }

    private static final ResourceKey<Registry<FluidType>> FLUID_TYPE_KEY = FluidTypeBridge.fluidTypeRegistryKey();

    public static final DeferredRegistry<FluidType> FLUID_TYPES =
            DeferredRegistry.create(FLUID_TYPE_KEY, REGISTRY_NAMESPACE);
    public static final DeferredRegistry<Fluid> FLUIDS =
            DeferredRegistry.create(Registries.FLUID, REGISTRY_NAMESPACE);

    private static final Map<String, DeferredRegistry<FluidType>> ADDON_FLUID_TYPES = new LinkedHashMap<>();
    private static final Map<String, DeferredRegistry<Fluid>> ADDON_FLUIDS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, RegisteredFluids.FluidEntry> ENTRIES = new LinkedHashMap<>();
    private static final Map<String, DeferredRegistry.Entry<Fluid, ? extends Fluid>> STILL = new LinkedHashMap<>();
    private static final Map<String, DeferredRegistry.Entry<Fluid, ? extends Fluid>> FLOWING = new LinkedHashMap<>();

    private GTFluids() {}

    /** The fluid-type register for a namespace; addon namespaces get their own register. */
    public static DeferredRegistry<FluidType> fluidTypes(String namespace) {
        if (REGISTRY_NAMESPACE.equals(namespace)) return FLUID_TYPES;
        return ADDON_FLUID_TYPES.computeIfAbsent(namespace, id -> DeferredRegistry.create(FLUID_TYPE_KEY, id));
    }

    public static DeferredRegistry<Fluid> fluids(String namespace) {
        if (REGISTRY_NAMESPACE.equals(namespace)) return FLUIDS;
        return ADDON_FLUIDS.computeIfAbsent(namespace, id -> DeferredRegistry.create(Registries.FLUID, id));
    }

    public static void register(DeferredRegistry.Binder binder) {
        binder.register(FLUID_TYPES);
        binder.register(FLUIDS);
        ADDON_FLUID_TYPES.values().forEach(binder::register);
        ADDON_FLUIDS.values().forEach(binder::register);
    }

    /** Registry metadata wins over density: some GT6 gases are heavier than air. */
    public static boolean isGas(@Nullable FluidAmount stack) {
        if (stack == null || stack.isEmpty()) return false;
        var entry = entryForFluid(stack.fluid());
        return entry != null ? entry.gas() : FluidTypeBridge.isLighterThanAir(stack.fluid());
    }

    /** Registry metadata wins over density: some GT6 gases are heavier than air. */
    public static boolean isGas(FluidStack stack) {
        if (stack.isEmpty()) return false;
        var entry = entryForFluid(stack.getFluid());
        return entry != null ? entry.gas() : stack.getFluid().getFluidType().isLighterThanAir();
    }

    public static String sanitizePath(String registryName) {
        return RegisteredFluids.sanitizePath(registryName);
    }

    public static RegisteredFluids.FluidEntry entryForTypeId(ResourceLocation typeId) {
        return ENTRIES.get(typeId);
    }

    public static Map<ResourceLocation, RegisteredFluids.FluidEntry> entries() {
        return Map.copyOf(ENTRIES);
    }

    public static int fluidTemperature(RegisteredFluids.FluidEntry entry) {
        return entry.temperature();
    }

    /** Raw color for grayscale templates; client rendering uses FluidAppearance for texture-aware tint. */
    public static int resolveTint(RegisteredFluids.FluidEntry entry) {
        return FluidVisualPolicy.rawTint(entry);
    }

    /**
     * The GT6 {@link RegisteredFluids.FluidEntry} of a registered fluid, still or flowing.
     *
     * <p>Keyed by the <em>fluid's</em> registry id. The ids are the same ones {@link #bindFluid}
     * was called with, so nothing else about the lookup changes; the flowing variant is registered
     * as {@code <path>_flowing} and is resolved through its still fluid. The {@code FluidType}-keyed
     * lookup is kept for callers that only have a type id (for example a synced fluid-type id from
     * a menu packet).
     */
    public static RegisteredFluids.FluidEntry entryForFluid(Fluid fluid) {
        if (fluid == null) return null;
        ResourceLocation fluidId = Mc.fluidId(fluid);
        if (fluidId != null) {
            RegisteredFluids.FluidEntry direct = ENTRIES.get(fluidId);
            if (direct != null) return direct;
            String path = fluidId.getPath();
            if (path.endsWith("_flowing")) {
                RegisteredFluids.FluidEntry still = ENTRIES.get(
                        ResourceLocation.fromNamespaceAndPath(
                                fluidId.getNamespace(),
                                path.substring(0, path.length() - "_flowing".length())));
                if (still != null) return still;
            }
        }
        ResourceLocation typeId = FluidTypeBridge.fluidTypeId(fluid.getFluidType());
        return typeId == null ? null : ENTRIES.get(typeId);
    }

    /**
     * The still fluid registered under {@code field}, or {@code null} when it is unregistered or
     * not bound yet. Version-neutral form of the {@code still(...)} holder lookup.
     */
    public static @Nullable Fluid stillFluid(String field) {
        var holder = still(field);
        return isPresent(holder) ? holder.get() : null;
    }

    /**
     * The flowing fluid registered under {@code field}, or {@code null} when it is unregistered or
     * not bound yet. Version-neutral form of the {@code flowing(...)} holder lookup.
     */
    public static @Nullable Fluid flowingFluid(String field) {
        var holder = flowing(field);
        return isPresent(holder) ? holder.get() : null;
    }

    /** Binds a still/flowing fluid pair into lookup maps during registration. */
    public static void bindFluid(
            String field,
            DeferredRegistry.Entry<Fluid, ? extends Fluid> still,
            DeferredRegistry.Entry<Fluid, ? extends Fluid> flowing,
            ResourceLocation id,
            RegisteredFluids.FluidEntry entry) {
        STILL.put(field, still);
        FLOWING.put(field, flowing);
        ENTRIES.put(id, entry);
    }

    public static DeferredRegistry.Entry<Fluid, ? extends Fluid> still(String field) {
        var direct = STILL.get(field);
        if (direct != null) return direct;
        String canonical = RegisteredFluids.canonicalField(field);
        return canonical.equals(field) ? null : STILL.get(canonical);
    }

    public static DeferredRegistry.Entry<Fluid, ? extends Fluid> flowing(String field) {
        var direct = FLOWING.get(field);
        if (direct != null) return direct;
        String canonical = RegisteredFluids.canonicalField(field);
        return canonical.equals(field) ? null : FLOWING.get(canonical);
    }

    public static boolean isPresent(DeferredRegistry.Entry<Fluid, ?> holder) {
        return holder != null && holder.isPresent();
    }

    /**
     * A registered GT6 fluid as a {@link FluidAmount}, or {@link FluidAmount#EMPTY} when it is not
     * registered or {@code mb <= 0}.
     */
    public static FluidAmount amount(String field, long mb) {
        if (mb <= 0L) return FluidAmount.EMPTY;
        if ("Water".equals(field) || "minecraft:water".equals(field)) {
            return FluidAmount.of(net.minecraft.world.level.material.Fluids.WATER, mb);
        }
        RegisteredFluids.FluidEntry entry = RegisteredFluids.get(field);
        if (entry == null) return FluidAmount.EMPTY;
        if (entry.isVanillaLava()) {
            return FluidAmount.of(net.minecraft.world.level.material.Fluids.LAVA, mb);
        }
        var holder = still(field);
        return !isPresent(holder) ? FluidAmount.EMPTY : FluidAmount.of(holder.get(), mb);
    }

    /**
     * A registered GT6 fluid as a {@link FluidStack}, or {@link FluidStack#EMPTY} when it is not
     * registered or {@code mb <= 0}.
     *
     * <p>{@code Water} is vanilla water and has no catalog entry; {@code Lava} reuses the vanilla
     * fluid, so no GT still/flowing pair is registered for it (by registry identity, not texture
     * mode).
     */
    public static FluidStack stack(String field, int mb) {
        if ("Water".equals(field) || "minecraft:water".equals(field)) {
            return mb <= 0 ? FluidStack.EMPTY : new FluidStack(net.minecraft.world.level.material.Fluids.WATER, mb);
        }
        RegisteredFluids.FluidEntry entry = RegisteredFluids.get(field);
        if (entry == null || mb <= 0) return FluidStack.EMPTY;
        if (entry.isVanillaLava()) {
            return new FluidStack(net.minecraft.world.level.material.Fluids.LAVA, mb);
        }
        var holder = still(field);
        return !isPresent(holder) ? FluidStack.EMPTY : new FluidStack(holder.get(), mb);
    }

    /** Creates a GT6 {@link FluidType} with GT6-specific density, viscosity, luminosity, temperature, and client extensions. */
    public static FluidType createFluidType(RegisteredFluids.FluidEntry entry) {
        // GT6 water-material fluids clear fall distance on entry (golden Material.water);
        // non-liquids override both values below.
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
        FluidType type = FluidTypeBridge.createFluidType(
                properties,
                () -> GTFluidType.describe(entry, sanitizePath(entry.registryName())),
                () -> gregtech.client.FluidAppearance.appearance(entry).texture(),
                () -> gregtech.client.FluidAppearance.appearance(entry).tint());
        if (nonLiquid) NON_LIQUID_TYPES.add(type);
        return type;
    }
}
