package gregtech.bridge.tool;

import gregtech.bridge.stack.StackData;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Cross-version facade for shearable-block drop extraction across 1.20.1 Forge
 * ({@code IForgeShearable}) and 1.21.1 NeoForge ({@code IShearable}).
 */
public final class ShearableCompat {
    private ShearableCompat() {}

    public static InteractionResult shearEntity(ItemStack tool, Player player, LivingEntity target, InteractionHand hand) {
//? if <1.21.1 {
        // Forge's ShearsItem reports SUCCESS even when an IForgeShearable isn't ready.
        if (target instanceof net.minecraftforge.common.IForgeShearable shearable
                && !shearable.isShearable(tool, target.level(), target.blockPosition())) return InteractionResult.PASS;
//?}
        // Vanilla charges its own point on the copy; the actual tool pays GT wear only.
        return Items.SHEARS.interactLivingEntity(tool.copy(), player, target, hand);
    }

//? if >=1.21.1 {
    /*private static final ClassValue<Boolean> DEFAULT_SHEARING = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("onSheared", Player.class, ItemStack.class, Level.class, BlockPos.class)
                        .getDeclaringClass() == net.neoforged.neoforge.common.IShearable.class;
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException(e);
            }
        }
    };

    @Nullable
    public static List<ItemStack> shearDrops(
            BlockState state, Block block, ServerLevel level, BlockPos pos, Player player, ItemStack tool) {
        if (!(block instanceof net.neoforged.neoforge.common.IShearable shearable)
                || !shearable.isShearable(player, tool, level, pos)) {
            return null;
        }
        if (DEFAULT_SHEARING.get(block.getClass())) {
            var shears = new ItemStack(Items.SHEARS);
            StackData.copyAll(tool, shears);
            return Block.getDrops(state, level, pos, null, player, shears);
        }
        var sheared = shearable.onSheared(player, tool, level, pos);
        return sheared == null ? List.of() : sheared;
    }
*///?} else {
    private static final ClassValue<Boolean> DEFAULT_SHEARING = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod(
                                "onSheared", Player.class, ItemStack.class, Level.class, BlockPos.class, int.class)
                        .getDeclaringClass() == net.minecraftforge.common.IForgeShearable.class;
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException(e);
            }
        }
    };

    @Nullable
    public static List<ItemStack> shearDrops(
            BlockState state, Block block, ServerLevel level, BlockPos pos, Player player, ItemStack tool) {
        if (!(block instanceof net.minecraftforge.common.IForgeShearable shearable)
                || !shearable.isShearable(tool, level, pos)) {
            return null;
        }
        if (DEFAULT_SHEARING.get(block.getClass())) {
            var shears = new ItemStack(Items.SHEARS);
            StackData.copyAll(tool, shears);
            return Block.getDrops(state, level, pos, null, player, shears);
        }
        var sheared = shearable.onSheared(
                player,
                tool,
                level,
                pos,
                net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(
                        net.minecraft.world.item.enchantment.Enchantments.BLOCK_FORTUNE, tool));
        return sheared == null ? List.of() : sheared;
    }
//?}
}
