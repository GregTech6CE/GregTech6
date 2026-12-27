package gregtech.engine.fluid;

import gregtech.bridge.fluid.FluidAdapters;
import gregtech.bridge.fluid.FluidCompat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.addon.platform.AddonRecipes;
import gregtech.bridge.stack.NbtCompat;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
//? if >=1.21.1 {
/*import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.common.util.flag.FeatureFlagLoader;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.network.NetworkHooks;
//?}

/**
 * Unit tests for dual-node {@link FluidKey}, {@link FluidAmount}, {@link GTFluidTank},
 * {@link FluidAdapters}, and {@link NbtCompat} fluid format parity.
 */
class GTFluidCoreTest {
    private static HolderLookup.Provider lookup;

    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
//? if >=1.21.1 {
        /*try (var ignored = mockStatic(FeatureFlagLoader.class)) {
            Bootstrap.bootStrap();
        }
*///?} else {
        try (var ignored = mockStatic(NetworkHooks.class)) {
            Bootstrap.bootStrap();
        }
//?}
        lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    private static FluidStack taggedNativeFluid(Fluid fluid, int amount, String marker) {
        CompoundTag custom = new CompoundTag();
        custom.putString("marker", marker);
//? if >=1.21.1 {
        /*FluidStack stack = new FluidStack(fluid, amount);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
        return stack;
*///?} else {
        return new FluidStack(fluid, amount, custom);
//?}
    }

    @Test
    void fluidKeyIdentityMetadataImmutabilityAndWithFluid() {
        // EMPTY invariants
        assertTrue(FluidKey.EMPTY.isEmpty());
        assertSame(Fluids.EMPTY, FluidKey.EMPTY.fluid());
        assertTrue(FluidKey.EMPTY.isPlain());
        assertEquals("", FluidKey.EMPTY.metadataKey());
        assertEquals(Component.empty(), FluidKey.EMPTY.displayName());
        assertEquals(0, FluidKey.EMPTY.hashCode());
        assertSame(FluidKey.EMPTY, FluidKey.of(null));
        assertSame(FluidKey.EMPTY, FluidKey.of(Fluids.EMPTY));
        assertSame(FluidKey.EMPTY, FluidKey.EMPTY.withFluid(Fluids.WATER));
        assertSame(FluidKey.EMPTY, FluidCompat.keyFromNative(null));
        assertSame(FluidKey.EMPTY, FluidCompat.keyFromNative(FluidStack.EMPTY));

        // Plain keys
        FluidKey water1 = FluidKey.of(Fluids.WATER);
        FluidKey water2 = FluidKey.of(Fluids.WATER);
        FluidKey lava = FluidKey.of(Fluids.LAVA);

        assertFalse(water1.isEmpty());
        assertSame(Fluids.WATER, water1.fluid());
        assertTrue(water1.isPlain());
        assertEquals(water1, water2);
        assertEquals(water1.hashCode(), water2.hashCode());
        assertNotEquals(water1, lava);
        assertNotEquals(water1, FluidKey.EMPTY);
        assertSame(water1, water1.withFluid(Fluids.WATER));
        assertEquals(lava, water1.withFluid(Fluids.LAVA));
        assertSame(FluidKey.EMPTY, water1.withFluid(null));
        assertSame(FluidKey.EMPTY, water1.withFluid(Fluids.EMPTY));

        // Metadata-carrying keys and immutability
        FluidStack srcA = taggedNativeFluid(Fluids.WATER, 250, "alpha");
        FluidStack srcA2 = taggedNativeFluid(Fluids.WATER, 999, "alpha");
        FluidStack srcB = taggedNativeFluid(Fluids.WATER, 250, "beta");

        FluidKey keyA = FluidCompat.keyFromNative(srcA);
        FluidKey keyA2 = FluidCompat.keyFromNative(srcA2);
        FluidKey keyB = FluidCompat.keyFromNative(srcB);

        // Mutating original FluidStack must not affect FluidKey
        srcA.setAmount(1);
//? if >=1.21.1 {
        /*srcA.remove(DataComponents.CUSTOM_DATA);
*///?} else {
        srcA.setTag(null);
//?}

        assertFalse(keyA.isEmpty());
        assertFalse(keyA.isPlain());
        assertEquals(keyA, keyA2);
        assertEquals(keyA.hashCode(), keyA2.hashCode());
        assertNotEquals(keyA, water1);
        assertNotEquals(keyA, keyB);
        assertEquals(keyA.dataKey(), keyA2.dataKey());
        assertNotEquals(keyA.metadataKey(), keyB.metadataKey());
        assertFalse(keyA.metadataKey().isEmpty());

        // Mutating a FluidStack produced by toNative must not affect FluidKey
        FluidStack emitted = FluidCompat.toNative(keyA, 500);
        assertEquals(500, emitted.getAmount());
        emitted.setAmount(1);
//? if >=1.21.1 {
        /*emitted.remove(DataComponents.CUSTOM_DATA);
*///?} else {
        emitted.setTag(null);
//?}
        assertEquals(keyA2, keyA);
        assertEquals(500, FluidCompat.toNative(keyA, 500).getAmount());

        // withFluid preserves metadata across fluid replacement
        FluidKey lavaWithAlpha = keyA.withFluid(Fluids.LAVA);
        assertSame(Fluids.LAVA, lavaWithAlpha.fluid());
        assertFalse(lavaWithAlpha.isPlain());
        assertEquals(keyA.metadataKey(), lavaWithAlpha.metadataKey());
        assertEquals(keyA.dataKey(), lavaWithAlpha.dataKey());
        assertEquals(keyA, lavaWithAlpha.withFluid(Fluids.WATER));
        assertSame(keyA, keyA.withFluid(Fluids.WATER));
    }

    @Test
    void fluidAmountCanonicalizationArithmeticAndDelegation() {
        FluidKey waterKey = FluidKey.of(Fluids.WATER);

        // Canonical EMPTY normalization
        assertTrue(FluidAmount.EMPTY.isEmpty());
        assertSame(FluidKey.EMPTY, FluidAmount.EMPTY.key());
        assertEquals(0L, FluidAmount.EMPTY.amount());
        assertSame(Fluids.EMPTY, FluidAmount.EMPTY.fluid());
        assertEquals(0, FluidAmount.EMPTY.amountInt());
        assertTrue(FluidAmount.EMPTY.isPlain());

        assertEquals(FluidAmount.EMPTY, new FluidAmount(null, 100L));
        assertEquals(FluidAmount.EMPTY, new FluidAmount(FluidKey.EMPTY, 100L));
        assertEquals(FluidAmount.EMPTY, new FluidAmount(waterKey, 0L));
        assertEquals(FluidAmount.EMPTY, new FluidAmount(waterKey, -50L));
        assertSame(FluidAmount.EMPTY, FluidAmount.of((Fluid) null, 100L));
        assertSame(FluidAmount.EMPTY, FluidAmount.of(Fluids.EMPTY, 100L));
        assertSame(FluidAmount.EMPTY, FluidAmount.of(Fluids.WATER, 0L));
        assertSame(FluidAmount.EMPTY, FluidAmount.of(Fluids.WATER, -1L));
        assertSame(FluidAmount.EMPTY, FluidAmount.of((FluidKey) null, 100L));
        assertSame(FluidAmount.EMPTY, FluidAmount.of(FluidKey.EMPTY, 100L));
        assertSame(FluidAmount.EMPTY, FluidAmount.of(waterKey, 0L));

        // Amount clamping and withAmount
        FluidAmount huge = FluidAmount.of(Fluids.WATER, (long) Integer.MAX_VALUE + 500L);
        assertEquals((long) Integer.MAX_VALUE + 500L, huge.amount());
        assertEquals(Integer.MAX_VALUE, huge.amountInt());

        FluidAmount water = FluidAmount.of(Fluids.WATER, 1000L);
        assertSame(water, water.withAmount(1000L));
        assertEquals(FluidAmount.of(Fluids.WATER, 250L), water.withAmount(250L));
        assertSame(FluidAmount.EMPTY, water.withAmount(0L));
        assertSame(FluidAmount.EMPTY, water.withAmount(-10L));
        assertSame(FluidAmount.EMPTY, FluidAmount.EMPTY.withAmount(500L));

        // Arithmetic: plus & minus (including saturation & depletion)
        assertSame(water, water.plus(0L));
        assertEquals(1500L, water.plus(500L).amount());
        assertEquals(Long.MAX_VALUE, FluidAmount.of(Fluids.WATER, Long.MAX_VALUE - 5L).plus(100L).amount());
        assertEquals(200L, water.plus(-800L).amount());
        assertSame(FluidAmount.EMPTY, water.plus(-1000L));
        assertSame(FluidAmount.EMPTY, water.plus(-5000L));
        assertSame(FluidAmount.EMPTY, FluidAmount.EMPTY.plus(100L));

        assertSame(water, water.minus(0L));
        assertSame(water, water.minus(-50L));
        assertEquals(700L, water.minus(300L).amount());
        assertSame(FluidAmount.EMPTY, water.minus(1000L));
        assertSame(FluidAmount.EMPTY, water.minus(2000L));
        assertSame(FluidAmount.EMPTY, FluidAmount.EMPTY.minus(100L));

        // withFluid preserves metadata and amount
        FluidAmount taggedWater = FluidCompat.fromNative(taggedNativeFluid(Fluids.WATER, 400, "tag1"));
        assertFalse(taggedWater.isPlain());
        assertSame(taggedWater, taggedWater.withFluid(Fluids.WATER));
        FluidAmount taggedLava = taggedWater.withFluid(Fluids.LAVA);
        assertEquals(400L, taggedLava.amount());
        assertSame(Fluids.LAVA, taggedLava.fluid());
        assertEquals(taggedWater.metadataKey(), taggedLava.metadataKey());
        assertSame(FluidAmount.EMPTY, taggedWater.withFluid(null));
        assertSame(FluidAmount.EMPTY, taggedWater.withFluid(Fluids.EMPTY));
        assertSame(FluidAmount.EMPTY, FluidAmount.EMPTY.withFluid(Fluids.LAVA));

        // sameFluid & delegation
        assertTrue(water.sameFluid(FluidAmount.of(Fluids.WATER, 1L)));
        assertFalse(water.sameFluid(taggedWater));
        assertFalse(water.sameFluid(FluidAmount.of(Fluids.LAVA, 1000L)));
        assertFalse(water.sameFluid(FluidAmount.EMPTY));
        assertFalse(water.sameFluid(null));
        assertFalse(FluidAmount.EMPTY.sameFluid(FluidAmount.EMPTY));
        assertEquals(Component.empty(), FluidAmount.EMPTY.displayName());
        assertEquals(water.key().metadataKey(), water.metadataKey());
        assertEquals(water.key().dataKey(), water.dataKey());
        assertTrue(FluidCompat.sameFluid(water, FluidAmount.of(Fluids.WATER, 50L)));
        assertTrue(FluidCompat.matches(water, FluidAmount.of(Fluids.WATER, 1000L)));
        assertFalse(FluidCompat.matches(water, FluidAmount.of(Fluids.WATER, 50L)));
        assertEquals(FluidCompat.hashFluid(water), FluidCompat.hashFluid(FluidAmount.of(Fluids.WATER, 1000L)));
        assertEquals(0, FluidCompat.hashFluid(FluidAmount.EMPTY));
        assertEquals(0, FluidCompat.hashFluid((FluidAmount) null));
    }

    @Test
    void gtFluidTankFillDrainSimulateValidatorAndNbtRoundTrip() {
        AtomicInteger changes = new AtomicInteger();
        GTFluidTank tank = new GTFluidTank(1000, f -> f.fluid() == Fluids.WATER) {
            @Override
            protected void onContentsChanged() {
                changes.incrementAndGet();
            }
        };

        assertEquals(1, tank.getTanks());
        assertEquals(1000, tank.getTankCapacity(0));
        assertEquals(1000L, tank.getTankCapacityLong(0));
        assertTrue(tank.isEmpty());
        assertEquals(1000, tank.getSpace());
        assertEquals(FluidKey.EMPTY, tank.getFluidKeyInTank(0));
        assertEquals(0L, tank.getFluidAmountLong(0));

        // Invalid and empty fills rejected without notification
        assertFalse(tank.isFluidValid(0, FluidAmount.of(Fluids.LAVA, 100)));
        assertEquals(0, tank.fill(FluidAmount.of(Fluids.LAVA, 100), GTFluidHandler.FluidAction.EXECUTE));
        assertEquals(0, tank.fill(FluidAmount.EMPTY, GTFluidHandler.FluidAction.EXECUTE));
        assertEquals(0, changes.get());

        // SIMULATE fill does not mutate or notify
        assertEquals(600, tank.fill(FluidAmount.of(Fluids.WATER, 600), GTFluidHandler.FluidAction.SIMULATE));
        assertTrue(tank.isEmpty());
        assertEquals(0, changes.get());

        // EXECUTE fill up to capacity
        assertEquals(600, tank.fill(FluidAmount.of(Fluids.WATER, 600), GTFluidHandler.FluidAction.EXECUTE));
        assertEquals(600, tank.getFluidAmount());
        assertEquals(400, tank.getSpace());
        assertEquals(1, changes.get());

        // Over-capacity fill clamps at remaining space
        assertEquals(400, tank.fill(FluidAmount.of(Fluids.WATER, 900), GTFluidHandler.FluidAction.EXECUTE));
        assertEquals(1000, tank.getFluidAmount());
        assertEquals(0, tank.getSpace());
        assertEquals(2, changes.get());

        // Full tank rejects further fill without notification
        assertEquals(0, tank.fill(FluidAmount.of(Fluids.WATER, 100), GTFluidHandler.FluidAction.EXECUTE));
        assertEquals(2, changes.get());

        // Different metadata rejected even for same Fluid
        FluidAmount taggedWater = FluidCompat.fromNative(taggedNativeFluid(Fluids.WATER, 200, "pure"));
        assertEquals(0, tank.fill(taggedWater, GTFluidHandler.FluidAction.EXECUTE));

        // SIMULATE drain does not mutate or notify
        assertEquals(
                FluidAmount.of(Fluids.WATER, 250), tank.drain(250, GTFluidHandler.FluidAction.SIMULATE));
        assertEquals(1000, tank.getFluidAmount());
        assertEquals(2, changes.get());

        // EXECUTE drain by FluidAmount (mismatch rejected, matching succeeds)
        assertEquals(
                FluidAmount.EMPTY,
                tank.drain(FluidAmount.of(Fluids.LAVA, 250), GTFluidHandler.FluidAction.EXECUTE));
        assertEquals(
                FluidAmount.of(Fluids.WATER, 250),
                tank.drain(FluidAmount.of(Fluids.WATER, 250), GTFluidHandler.FluidAction.EXECUTE));
        assertEquals(750, tank.getFluidAmount());
        assertEquals(3, changes.get());

        // Zero / negative drain is a no-op
        assertEquals(FluidAmount.EMPTY, tank.drain(0, GTFluidHandler.FluidAction.EXECUTE));
        assertEquals(FluidAmount.EMPTY, tank.drain(-5, GTFluidHandler.FluidAction.EXECUTE));
        assertEquals(3, changes.get());

        // Drain more than present empties the tank
        assertEquals(
                FluidAmount.of(Fluids.WATER, 750), tank.drain(2000, GTFluidHandler.FluidAction.EXECUTE));
        assertTrue(tank.isEmpty());
        assertEquals(4, changes.get());

        // NBT round-trip and exact format parity with native FluidTank
        tank.setValidator(f -> true);
        tank.fill(taggedWater, GTFluidHandler.FluidAction.EXECUTE);
        CompoundTag gtTankTag = NbtCompat.writeTank(tank, new CompoundTag(), lookup);

        FluidTank nativeTank = new FluidTank(1000);
        nativeTank.setFluid(taggedNativeFluid(Fluids.WATER, 200, "pure"));
        CompoundTag nativeTankTag = writeNativeTank(nativeTank, new CompoundTag(), lookup);
        assertEquals(nativeTankTag, gtTankTag, "GTFluidTank NBT must match native FluidTank NBT");

        GTFluidTank restored = new GTFluidTank(1000);
        NbtCompat.readTank(restored, gtTankTag, lookup);
        assertEquals(taggedWater, restored.getFluid());

        // Empty tank round-trip parity
        GTFluidTank emptyGt = new GTFluidTank(1000);
        FluidTank emptyNative = new FluidTank(1000);
        CompoundTag emptyGtTag = NbtCompat.writeTank(emptyGt, new CompoundTag(), lookup);
        CompoundTag emptyNativeTag = writeNativeTank(emptyNative, new CompoundTag(), lookup);
        assertEquals(emptyNativeTag, emptyGtTag);
        NbtCompat.readTank(restored, emptyGtTag, lookup);
        assertTrue(restored.isEmpty());

        // Legacy nested Fluid + Amount clamping
        CompoundTag nested = new CompoundTag();
        nested.put("Fluid", NbtCompat.saveFluid(FluidAmount.of(Fluids.LAVA, 1), lookup));
        nested.putLong("Amount", 5000L);
        GTFluidTank capped = new GTFluidTank(750);
        NbtCompat.readTank(capped, nested, lookup);
        assertEquals(FluidAmount.of(Fluids.LAVA, 750), capped.getFluid());
    }

    @Test
    void decodingIntTankContentsKeepsMetadataAndDoesNotImposeANewCapacity() {
        var water = FluidCompat.fromNative(taggedNativeFluid(Fluids.WATER, 5000, "stored"));
        var original = new GTFluidTank(5000);
        original.setFluid(water);
        var saved = NbtCompat.writeTank(original, new CompoundTag(), lookup);
        assertEquals(water, NbtCompat.readTankContents(saved, lookup));
        var smaller = new GTFluidTank(750);
        NbtCompat.readTank(smaller, saved, lookup);
        // The flat Forge format restores its native amount; nested formats apply the tank capacity.
        assertEquals(saved.contains("Fluid") ? water.withAmount(750) : water, smaller.getFluid());

        var nested = new CompoundTag();
        nested.put("Fluid", NbtCompat.saveFluid(water.withAmount(1), lookup));
        nested.putLong("Amount", 5000);
        assertEquals(water, NbtCompat.readTankContents(nested, lookup));
        nested.putLong("Amount", Long.MAX_VALUE);
        assertEquals(water.withAmount(Integer.MAX_VALUE), NbtCompat.readTankContents(nested, lookup));
        nested.putLong("Amount", -1);
        assertTrue(NbtCompat.readTankContents(nested, lookup).isEmpty());
    }

    @Test
    void fluidAdaptersSymmetricIdentityAndItemHandlerPreservation() {
        assertNull(FluidAdapters.toNative(null));
        assertNull(FluidAdapters.fromNative(null));
        assertNull(FluidAdapters.toNativeItem(null));
        assertNull(FluidAdapters.fromNativeItem(null));

        assertEquals(
                IFluidHandler.FluidAction.EXECUTE,
                FluidAdapters.toNativeAction(GTFluidHandler.FluidAction.EXECUTE));
        assertEquals(
                IFluidHandler.FluidAction.SIMULATE,
                FluidAdapters.toNativeAction(GTFluidHandler.FluidAction.SIMULATE));
        assertEquals(
                GTFluidHandler.FluidAction.EXECUTE,
                FluidAdapters.fromNativeAction(IFluidHandler.FluidAction.EXECUTE));
        assertEquals(
                GTFluidHandler.FluidAction.SIMULATE,
                FluidAdapters.fromNativeAction(IFluidHandler.FluidAction.SIMULATE));

        // 1) Plain GTFluidHandler -> Native -> GT preserves identity and does not expose IFluidHandlerItem
        GTFluidTank gtTank = new GTFluidTank(2000);
        IFluidHandler nativeFromGt = FluidAdapters.toNative(gtTank);
        assertNotNull(nativeFromGt);
        assertFalse(nativeFromGt instanceof IFluidHandlerItem);
        assertSame(gtTank, FluidAdapters.fromNative(nativeFromGt));

        assertEquals(1, nativeFromGt.getTanks());
        assertEquals(2000, nativeFromGt.getTankCapacity(0));
        assertTrue(nativeFromGt.isFluidValid(0, new FluidStack(Fluids.WATER, 500)));
        assertEquals(500, nativeFromGt.fill(new FluidStack(Fluids.WATER, 500), IFluidHandler.FluidAction.SIMULATE));
        assertTrue(gtTank.isEmpty());
        assertEquals(500, nativeFromGt.fill(new FluidStack(Fluids.WATER, 500), IFluidHandler.FluidAction.EXECUTE));
        assertEquals(FluidAmount.of(Fluids.WATER, 500), gtTank.getFluid());
        assertEquals(500, nativeFromGt.getFluidInTank(0).getAmount());
        assertEquals(200, nativeFromGt.drain(200, IFluidHandler.FluidAction.EXECUTE).getAmount());
        assertEquals(300, gtTank.getFluidAmount());
        assertEquals(
                100,
                nativeFromGt
                        .drain(new FluidStack(Fluids.WATER, 100), IFluidHandler.FluidAction.EXECUTE)
                        .getAmount());
        assertEquals(200, gtTank.getFluidAmount());

        // 2) GTFluidHandlerItem -> Native -> GT preserves identity AND IFluidHandlerItem
        ItemStack bucket = new ItemStack(Items.BUCKET);
        GTFluidHandlerItem gtItem = new StubGTFluidHandlerItem(bucket, 1000);
        IFluidHandler nativeFromGtItem = FluidAdapters.toNative(gtItem);
        IFluidHandlerItem nativeItem = assertInstanceOf(IFluidHandlerItem.class, nativeFromGtItem);
        assertSame(gtItem, FluidAdapters.fromNative(nativeItem));
        assertSame(gtItem, FluidAdapters.fromNativeItem(nativeItem));
        assertSame(bucket, nativeItem.getContainer());
        assertEquals(400, nativeItem.fill(new FluidStack(Fluids.LAVA, 400), IFluidHandler.FluidAction.EXECUTE));
        assertEquals(FluidAmount.of(Fluids.LAVA, 400), gtItem.getFluidInTank(0));

        IFluidHandlerItem viaToNativeItem = FluidAdapters.toNativeItem(gtItem);
        assertNotNull(viaToNativeItem);
        assertSame(gtItem, FluidAdapters.fromNative(viaToNativeItem));
        assertSame(gtItem, FluidAdapters.fromNativeItem(viaToNativeItem));

        // 3) Native IFluidHandler -> GT -> Native preserves identity and does not expose GTFluidHandlerItem
        FluidTank extTank = new FluidTank(1500);
        GTFluidHandler gtFromExt = FluidAdapters.fromNative(extTank);
        assertNotNull(gtFromExt);
        assertFalse(gtFromExt instanceof GTFluidHandlerItem);
        assertSame(extTank, FluidAdapters.toNative(gtFromExt));

        assertEquals(1, gtFromExt.getTanks());
        assertEquals(1500, gtFromExt.getTankCapacity(0));
        assertTrue(gtFromExt.isFluidValid(0, FluidAmount.of(Fluids.WATER, 300)));
        assertEquals(300, gtFromExt.fill(FluidAmount.of(Fluids.WATER, 300), GTFluidHandler.FluidAction.EXECUTE));
        assertEquals(300, extTank.getFluidAmount());
        assertEquals(FluidAmount.of(Fluids.WATER, 300), gtFromExt.getFluidInTank(0));
        assertEquals(
                FluidAmount.of(Fluids.WATER, 100),
                gtFromExt.drain(FluidAmount.of(Fluids.WATER, 100), GTFluidHandler.FluidAction.EXECUTE));
        assertEquals(
                FluidAmount.of(Fluids.WATER, 50), gtFromExt.drain(50, GTFluidHandler.FluidAction.EXECUTE));
        assertEquals(150, extTank.getFluidAmount());

        // 4) Native IFluidHandlerItem -> GT -> Native preserves identity AND GTFluidHandlerItem
        IFluidHandlerItem extItem = mock(IFluidHandlerItem.class);
        ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
        when(extItem.getContainer()).thenReturn(bottle);
        when(extItem.getTanks()).thenReturn(1);
        when(extItem.getTankCapacity(0)).thenReturn(250);
        when(extItem.getFluidInTank(0)).thenReturn(new FluidStack(Fluids.WATER, 250));

        GTFluidHandler gtFromExtItem = FluidAdapters.fromNative(extItem);
        GTFluidHandlerItem gtItemView = assertInstanceOf(GTFluidHandlerItem.class, gtFromExtItem);
        assertSame(extItem, FluidAdapters.toNative(gtItemView));
        assertSame(extItem, FluidAdapters.toNativeItem(gtItemView));
        assertSame(bottle, gtItemView.getContainer());
        assertEquals(FluidAmount.of(Fluids.WATER, 250), gtItemView.getFluidInTank(0));

        GTFluidHandlerItem viaFromNativeItem = FluidAdapters.fromNativeItem(extItem);
        assertNotNull(viaFromNativeItem);
        assertSame(extItem, FluidAdapters.toNative(viaFromNativeItem));
        assertSame(extItem, FluidAdapters.toNativeItem(viaFromNativeItem));
    }

    @Test
    void nbtCompatFormatParityAndFluidCompatQueries() {
        // 1) Empty parity
        Tag emptyAmountTag = NbtCompat.saveFluid(FluidAmount.EMPTY, lookup);
        Tag emptyNativeTag = saveNativeFluid(FluidStack.EMPTY, lookup);
        assertEquals(emptyNativeTag, emptyAmountTag);
        assertTrue(NbtCompat.readFluid((CompoundTag) emptyAmountTag, lookup).isEmpty());

        // 2) Plain fluid parity
        FluidAmount waterAmount = FluidAmount.of(Fluids.WATER, 500);
        FluidStack waterNative = new FluidStack(Fluids.WATER, 500);
        Tag waterAmountTag = NbtCompat.saveFluid(waterAmount, lookup);
        Tag waterNativeTag = saveNativeFluid(waterNative, lookup);
        assertEquals(waterNativeTag, waterAmountTag);
        assertEquals(waterAmount, NbtCompat.readFluid((CompoundTag) waterAmountTag, lookup));

        // 3) Metadata fluid parity
        FluidStack taggedNative = taggedNativeFluid(Fluids.LAVA, 250, "hot");
        FluidAmount taggedAmount = FluidCompat.fromNative(taggedNative);
        Tag taggedAmountTag = NbtCompat.saveFluid(taggedAmount, lookup);
        Tag taggedNativeTag = saveNativeFluid(taggedNative, lookup);
        assertEquals(taggedNativeTag, taggedAmountTag);
        assertEquals(taggedAmount, NbtCompat.readFluid((CompoundTag) taggedAmountTag, lookup));

        // 4) Legacy Forge FluidName / Amount / Tag format reads cleanly on BOTH nodes
        CompoundTag legacyTag = new CompoundTag();
        legacyTag.putString("FluidName", "minecraft:lava");
        legacyTag.putInt("Amount", 250);
        CompoundTag inner = new CompoundTag();
        inner.putString("marker", "hot");
        legacyTag.put("Tag", inner);

        FluidAmount legacyLoaded = NbtCompat.readFluid(legacyTag, lookup);
        assertEquals(taggedAmount, legacyLoaded);

        // 5) saveFluidOrNull behavior
        assertEquals(waterNativeTag, NbtCompat.saveFluidOrNull(waterAmount, lookup));
//? if >=1.21.1 {
        /*assertNull(NbtCompat.saveFluidOrNull(waterAmount, null));
*///?} else {
        assertEquals(waterNativeTag, NbtCompat.saveFluidOrNull(waterAmount, null));
//?}

        // 6) FluidCompat FluidType property queries via a real FluidType (vanilla FluidTypes are unbound in unit tests)
        FluidType customType = new FluidType(FluidType.Properties.create()
                .temperature(450)
                .density(-100)
                .lightLevel(9)
                .viscosity(750)
                .descriptionId("fluid.gt6ce.test_gas"));
        Fluid customFluid = mock(Fluid.class);
        when(customFluid.getFluidType()).thenReturn(customType);

        assertTrue(FluidCompat.hasFluidType(customFluid));
        assertFalse(FluidCompat.hasFluidType(null));
        assertEquals(450, FluidCompat.temperature(customFluid));
        assertEquals(-100, FluidCompat.density(customFluid));
        assertEquals(9, FluidCompat.lightLevel(customFluid));
        assertEquals(750, FluidCompat.viscosity(customFluid));
        assertTrue(FluidCompat.isLighterThanAir(customFluid));
        assertEquals("fluid.gt6ce.test_gas", FluidCompat.descriptionId(customFluid));
        assertEquals(Component.translatable("fluid.gt6ce.test_gas"), FluidCompat.displayName(customFluid));
        assertEquals(0, FluidCompat.temperature((FluidAmount) null));
        assertEquals(0, FluidCompat.density(FluidAmount.EMPTY));
        assertEquals(0, FluidCompat.lightLevel(FluidAmount.EMPTY));
        assertEquals(0, FluidCompat.viscosity(FluidAmount.EMPTY));
        assertEquals(Component.empty(), FluidCompat.displayName(FluidAmount.EMPTY));
        assertEquals(Component.empty(), FluidCompat.displayName((Fluid) null));
    }

    @Test
    void addonFluidStackAndRecipeLineValueContracts() {
        assertSame(Fluids.EMPTY, AddonFluidStack.EMPTY.fluid());
        assertSame(AddonFluidStack.EMPTY, AddonFluidStack.of(Fluids.EMPTY, 1000));
        assertSame(AddonFluidStack.EMPTY, AddonFluidStack.of(Fluids.WATER, 0));
        assertSame(AddonFluidStack.EMPTY, AddonFluidStack.of(Fluids.WATER, -25));

        AddonFluidStack water = AddonFluidStack.of(Fluids.WATER, 250);
        assertFalse(water.isEmpty());
        assertSame(Fluids.WATER, water.fluid());
        assertEquals(250, water.amount());
        assertSame(water, water.withAmount(250));
        assertSame(AddonFluidStack.EMPTY, water.withAmount(0));
        assertSame(AddonFluidStack.EMPTY, water.withAmount(-1));

        AddonFluidStack resized = water.withAmount(500);
        assertEquals(250, water.amount());
        assertEquals(500, resized.amount());
        assertSame(Fluids.WATER, resized.fluid());

        AddonFluidStack equal = AddonFluidStack.of(Fluids.WATER, 250);
        assertEquals(water, equal);
        assertEquals(water.hashCode(), equal.hashCode());
        assertNotEquals(water, resized);
        assertNotEquals(water, AddonFluidStack.of(Fluids.LAVA, 250));
        assertNotEquals(water, AddonFluidStack.EMPTY);

        var line1 = AddonRecipes.Line.builder()
                .fluidInputs(water)
                .fluidOutputs(AddonFluidStack.of(Fluids.LAVA, 100))
                .duration(20)
                .energyPerTick(16)
                .build();
        var line2 = AddonRecipes.Line.builder()
                .fluidInputs(AddonFluidStack.of(Fluids.WATER, 250))
                .fluidOutputs(AddonFluidStack.of(Fluids.LAVA, 100))
                .duration(20)
                .energyPerTick(16)
                .build();
        assertEquals(line1, line2);
        assertEquals(line1.hashCode(), line2.hashCode());

        AddonFluidStack[] copy = line1.fluidInputs();
        copy[0] = AddonFluidStack.EMPTY;
        assertEquals(water, line1.fluidInputs()[0]);

        var presence = AddonRecipes.Line.builder()
                .fluidInputs(AddonFluidStack.of(Fluids.WATER, 500))
                .presenceFluidInputs(0)
                .build();
        assertEquals(AddonFluidStack.of(Fluids.WATER, 1), presence.fluidInputs()[0]);
    }

    private static Tag saveNativeFluid(FluidStack stack, HolderLookup.Provider lookup) {
//? if >=1.21.1 {
        /*return stack.saveOptional(lookup);
*///?} else {
        return stack.writeToNBT(new CompoundTag());
//?}
    }

    private static CompoundTag writeNativeTank(
            FluidTank tank, CompoundTag tag, HolderLookup.Provider lookup) {
//? if >=1.21.1 {
        /*return tank.writeToNBT(lookup, tag);
*///?} else {
        return tank.writeToNBT(tag);
//?}
    }

    private static final class StubGTFluidHandlerItem extends GTFluidTank implements GTFluidHandlerItem {
        private final ItemStack container;

        StubGTFluidHandlerItem(ItemStack container, int capacity) {
            super(capacity);
            this.container = container;
        }

        @Override
        public ItemStack getContainer() {
            return container;
        }
    }
}
