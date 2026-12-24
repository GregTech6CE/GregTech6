package gregtech.content.item;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Position;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Thin {@link ArrowItem} adapter absorbing 1.20.1 / 1.21.1 arrow creation, dispenser projectile,
 * and tooltip signature differences without holding gameplay fields or state.
 */
public abstract class GTArrowItem extends ArrowItem {
    protected GTArrowItem(Properties properties) {
        super(properties);
    }

//? if >=1.21.1 {
    /*@Override
    public AbstractArrow createArrow(
            Level level, ItemStack ammo, LivingEntity shooter, @Nullable ItemStack weapon) {
        return onCreateArrow(level, ammo, shooter, weapon);
    }

    @Override
    public Projectile asProjectile(Level level, Position pos, ItemStack ammo, Direction direction) {
        return onCreateDispenserProjectile(level, pos, ammo, direction);
    }

    @Override
    public void appendHoverText(
            ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        appendTooltip(stack, context.level(), context.registries(), tooltip, flag);
    }
*///?} else {
    @Override
    public AbstractArrow createArrow(Level level, ItemStack ammo, LivingEntity shooter) {
        return onCreateArrow(level, ammo, shooter, null);
    }

    @Override
    public void appendHoverText(
            ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        appendTooltip(stack, level, null, tooltip, flag);
    }
//?}

    /** Creates the arrow projectile fired by a bow or crossbow across 1.20.1 / 1.21.1. */
    protected abstract AbstractArrow onCreateArrow(
            Level level, ItemStack ammo, LivingEntity shooter, @Nullable ItemStack weapon);

    /** Creates the dispenser projectile on 1.21.1 ({@code ProjectileItem#asProjectile}). */
    protected Projectile onCreateDispenserProjectile(
            Level level, Position pos, ItemStack ammo, Direction direction) {
        throw new UnsupportedOperationException(
                "Dispenser projectile creation is not implemented for " + getClass().getName());
    }

    /** Appends item tooltip lines when registry lookup access may also be required on 1.21.1. */
    protected void appendTooltip(
            ItemStack stack,
            @Nullable Level level,
            @Nullable HolderLookup.Provider registries,
            List<Component> tooltip,
            TooltipFlag flag) {
        appendTooltip(stack, level, tooltip, flag);
    }

    /** Appends item tooltip lines across 1.20.1 / 1.21.1. */
    protected void appendTooltip(
            ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {}
}
