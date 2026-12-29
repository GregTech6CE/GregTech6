package gregtech.engine.fluid;

import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.RegistryContext;
import gregtech.content.block.machine.CreativeFluidTankBlockItem;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTTanks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

/** Canonical serialization and lookup for {@code gt6ce:creative_fluid_tank} item and block entity payloads. */
public final class CreativeFluidTankData {
    public static final String TAG_FLUID = "gt.creative_fluid";
    public static final int CANONICAL_AMOUNT = 1000;

    private CreativeFluidTankData() {}

    /** Normalizes any fluid stack to its source fluid with a canonical 1000 mB amount, preserving fluid data. */
    public static FluidAmount normalize(@Nullable FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return FluidAmount.EMPTY;
        FluidAmount canonical = ContainerFluidIdentity.canonical(fluid);
        if (canonical.isEmpty()) return FluidAmount.EMPTY;
        return canonical.withAmount(CANONICAL_AMOUNT);
    }

    public static boolean isCreativeTank(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof CreativeFluidTankBlockItem;
    }

    public static boolean hasFluid(@Nullable ItemStack stack) {
        if (!isCreativeTank(stack)) return false;
        CompoundTag data = BlockEntityData.read(stack);
        return data != null && data.contains(TAG_FLUID, Tag.TAG_COMPOUND);
    }

    /** Vanilla source fluids exposed alongside the empty creative tank in creative tabs and viewers. */
    public static boolean isDefaultCatalogFluid(@Nullable FluidAmount fluid) {
        return fluid != null
                && !fluid.isEmpty()
                && (fluid.sameFluid(FluidAmount.of(Fluids.WATER, CANONICAL_AMOUNT))
                        || fluid.sameFluid(FluidAmount.of(Fluids.LAVA, CANONICAL_AMOUNT)));
    }

    /** Whether {@code stack} is a pre-filled vanilla water or lava creative fluid tank. */
    public static boolean isDefaultCatalogTank(@Nullable ItemStack stack) {
        return hasFluid(stack) && isDefaultCatalogFluid(readCurrent(stack));
    }

    /** Pre-filled water and lava creative tanks placed directly after the empty tank. */
    public static List<ItemStack> defaultCatalogVariants(@Nullable HolderLookup.Provider lookup) {
        List<ItemStack> variants = new ArrayList<>(2);
        ItemStack water = createStack(FluidAmount.of(Fluids.WATER, CANONICAL_AMOUNT), lookup);
        if (!water.isEmpty()) variants.add(water);
        ItemStack lava = createStack(FluidAmount.of(Fluids.LAVA, CANONICAL_AMOUNT), lookup);
        if (!lava.isEmpty()) variants.add(lava);
        return List.copyOf(variants);
    }

    public static FluidAmount readCurrent(@Nullable ItemStack stack) {
        return read(stack, RegistryContext.current());
    }

    public static FluidAmount read(@Nullable ItemStack stack, @Nullable HolderLookup.Provider lookup) {
        if (!isCreativeTank(stack)) return FluidAmount.EMPTY;
        return readFromTag(BlockEntityData.read(stack), lookup);
    }

    public static FluidAmount readFromTag(@Nullable CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (tag == null || !tag.contains(TAG_FLUID, Tag.TAG_COMPOUND)) return FluidAmount.EMPTY;
        CompoundTag fluidTag = tag.getCompound(TAG_FLUID);
        if (fluidTag.isEmpty()) return FluidAmount.EMPTY;
        FluidAmount decoded = NbtCompat.readFluidOrNull(fluidTag, lookup);
        if (decoded != null) {
            return normalize(decoded);
        }
        return readFluidWithoutLookup(fluidTag);
    }

    /** Writes or removes {@link #TAG_FLUID} on a block entity compound tag. */
    public static void writeToTag(
            CompoundTag tag, @Nullable FluidAmount fluid, @Nullable HolderLookup.Provider lookup) {
        FluidAmount normalized = normalize(fluid);
        if (normalized.isEmpty()) {
            tag.remove(TAG_FLUID);
            return;
        }
        Tag encoded = encodeFluid(normalized, lookup);
        if (encoded != null) {
            tag.put(TAG_FLUID, encoded);
        } else {
            tag.remove(TAG_FLUID);
        }
    }

    /** Creates an empty or pre-filled {@code gt6ce:creative_fluid_tank} item stack. */
    public static ItemStack createStack(@Nullable FluidAmount fluid, @Nullable HolderLookup.Provider lookup) {
        if (GTTanks.CREATIVE_FLUID_TANK == null || !GTTanks.CREATIVE_FLUID_TANK.isPresent()) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(GTTanks.CREATIVE_FLUID_TANK.get());
        FluidAmount normalized = normalize(fluid);
        if (normalized.isEmpty()) return stack;
        Tag encoded = encodeFluid(normalized, lookup);
        if (encoded == null) return ItemStack.EMPTY;
        CompoundTag data = new CompoundTag();
        data.put(TAG_FLUID, encoded);
        BlockEntityData.write(stack, data, GTBlockEntities.CREATIVE_FLUID_TANK.get());
        return stack;
    }

    /** Semantic viewer subtype key (empty vs fluid id + metadata). */
    public static String subtype(@Nullable ItemStack stack, @Nullable HolderLookup.Provider lookup) {
        FluidAmount fluid = read(stack, lookup);
        if (fluid.isEmpty()) return "empty";
        ResourceLocation id = BuiltInRegistries.FLUID.getKey(fluid.fluid());
        return id + "/" + fluid.metadataKey();
    }

    /** Extracts the canonical fluid from a pre-filled creative tank or any fluid-holding container item. */
    public static FluidAmount sampleFromItem(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return FluidAmount.EMPTY;
        if (hasFluid(stack)) {
            FluidAmount stored = readCurrent(stack);
            if (!stored.isEmpty()) return stored;
        }
        return normalize(gregtech.bridge.stack.StackCompat.fluidContained(stack));
    }

    private static @Nullable Tag encodeFluid(FluidAmount normalized, @Nullable HolderLookup.Provider lookup) {
        Tag encoded = NbtCompat.saveFluidOrNull(normalized, lookup);
        if (encoded != null) return encoded;
        // Fallback for 1.21.1 before a registry lookup is available (plain fluids without components).
        if (!normalized.sameFluid(FluidAmount.of(normalized.fluid(), CANONICAL_AMOUNT))) return null;
        ResourceLocation id = BuiltInRegistries.FLUID.getKey(normalized.fluid());
        if (id == null) return null;
        CompoundTag fallback = new CompoundTag();
        fallback.putString("id", id.toString());
        fallback.putInt("amount", CANONICAL_AMOUNT);
        return fallback;
    }

    private static FluidAmount readFluidWithoutLookup(CompoundTag fluidTag) {
        String rawId = fluidTag.contains("id", Tag.TAG_STRING)
                ? fluidTag.getString("id")
                : fluidTag.contains("FluidName", Tag.TAG_STRING) ? fluidTag.getString("FluidName") : "";
        if (rawId.isEmpty()) return FluidAmount.EMPTY;
        ResourceLocation id = ResourceLocation.tryParse(rawId);
        if (id == null || !BuiltInRegistries.FLUID.containsKey(id)) return FluidAmount.EMPTY;
        Fluid fluid = BuiltInRegistries.FLUID.get(id);
        return normalize(FluidAmount.of(fluid, CANONICAL_AMOUNT));
    }
}
