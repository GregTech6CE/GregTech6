package gregtech.content.entity;

import gregtech.engine.stack.NbtCompat;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Thin {@link AbstractArrow} adapter unifying 1.20.1 / 1.21.1 constructors, pickup-stack storage,
 * and legacy {@code GTAmmo} NBT persistence without holding gameplay logic.
 */
public abstract class GTAbstractArrow extends AbstractArrow {
    private static final String LEGACY_AMMO_KEY = "GTAmmo";
//? if <1.21.1 {
    private ItemStack legacyPickupStack = new ItemStack(Items.ARROW);
//?}

    protected GTAbstractArrow(EntityType<? extends AbstractArrow> type, Level level) {
        super(type, level);
    }

    protected GTAbstractArrow(
            EntityType<? extends AbstractArrow> type,
            LivingEntity shooter,
            Level level,
            ItemStack pickupStack,
            @Nullable ItemStack firedFromWeapon) {
//? if >=1.21.1 {
        /*super(type, shooter, level, normalizedPickup(pickupStack), firedFromWeapon);
*///?} else {
        super(type, shooter, level);
        this.legacyPickupStack = normalizedPickup(pickupStack);
//?}
    }

    protected GTAbstractArrow(
            EntityType<? extends AbstractArrow> type,
            double x,
            double y,
            double z,
            Level level,
            ItemStack pickupStack,
            @Nullable ItemStack firedFromWeapon) {
//? if >=1.21.1 {
        /*super(type, x, y, z, level, normalizedPickup(pickupStack), firedFromWeapon);
*///?} else {
        super(type, x, y, z, level);
        this.legacyPickupStack = normalizedPickup(pickupStack);
//?}
    }

    private static ItemStack normalizedPickup(ItemStack stack) {
        return stack.isEmpty() ? new ItemStack(Items.ARROW) : stack.copyWithCount(1);
    }

    /** Returns the live pickup/ammunition stack backing this arrow across 1.20.1 / 1.21.1. */
    public final ItemStack pickupStackOrigin() {
//? if >=1.21.1 {
        /*return getPickupItemStackOrigin();
*///?} else {
        return legacyPickupStack;
//?}
    }

    protected ItemStack defaultPickupItem() {
        return new ItemStack(Items.ARROW);
    }

//? if >=1.21.1 {
    /*@Override
    protected ItemStack getDefaultPickupItem() {
        return defaultPickupItem();
    }
*///?} else {
    @Override
    protected ItemStack getPickupItem() {
        return legacyPickupStack.copy();
    }
//?}

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
//? if <1.21.1 {
        tag.put(LEGACY_AMMO_KEY, NbtCompat.saveItem(legacyPickupStack, null));
//?}
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
//? if >=1.21.1 {
        /*if (!tag.contains("item", Tag.TAG_COMPOUND) && tag.contains(LEGACY_AMMO_KEY, Tag.TAG_COMPOUND)) {
            ItemStack saved = NbtCompat.readItem(tag.getCompound(LEGACY_AMMO_KEY), registryAccess());
            if (!saved.isEmpty()) setPickupItemStack(saved.copyWithCount(1));
        }
*///?} else {
        if (tag.contains(LEGACY_AMMO_KEY, Tag.TAG_COMPOUND)) {
            ItemStack saved = NbtCompat.readItem(tag.getCompound(LEGACY_AMMO_KEY), null);
            if (!saved.isEmpty()) legacyPickupStack = saved.copyWithCount(1);
        }
//?}
    }
}
