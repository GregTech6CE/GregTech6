package gregtech.content.tool;

import gregtech.content.item.ElectricToolItem;
import gregtech.platform.Mc;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.IShearable;
*///?} else {
import net.minecraftforge.common.IForgeShearable;
//?}

/** GT_Tool_Chainsaw_LV target/quality rules and leaf/ice drop conversion. */
public final class ElectricChainsawHarvest {
    private static final net.minecraft.tags.TagKey<Block> SAW = BlockTags.create(
            Mc.gregtechId("mineable/saw"));
    private ElectricChainsawHarvest() {}
    // Forge's vanilla leaves inherit an empty default onSheared; their shearing is a loot-table rule.
    private static final ClassValue<Boolean> DEFAULT_SHEARING = new ClassValue<>() {
        @Override protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("onSheared",Player.class,ItemStack.class,
//? if >=1.21.1 {
                        /*net.minecraft.world.level.Level.class,BlockPos.class).getDeclaringClass()==IShearable.class;
*///?} else {
                        net.minecraft.world.level.Level.class,BlockPos.class,int.class).getDeclaringClass()==IForgeShearable.class;
//?}
            } catch (NoSuchMethodException e) { throw new IllegalStateException(e); }
        }
    };
    public static boolean target(BlockState state) {
        var b=state.getBlock();
        return state.is(BlockTags.MINEABLE_WITH_AXE) || state.is(SAW) || state.is(BlockTags.LEAVES)
                || state.is(BlockTags.CORALS) || state.is(BlockTags.CORAL_BLOCKS)
                || b instanceof BushBlock || b instanceof CactusBlock || b instanceof VineBlock
                || b instanceof GrowingPlantBlock || b instanceof LeavesBlock
                || b instanceof IceBlock || b==Blocks.PACKED_ICE || b==Blocks.MELON || b instanceof PumpkinBlock;
    }
    @Nullable
    static List<ItemStack> shearLeaves(ServerLevel level, BlockPos pos, BlockState state, Player player, ItemStack stack) {
        var block = state.getBlock();
//? if >=1.21.1 {
        /*if ((state.is(BlockTags.LEAVES)||block instanceof LeavesBlock) && block instanceof IShearable shearable
                && shearable.isShearable(player,stack,level,pos)) {
*///?} else {
        if ((state.is(BlockTags.LEAVES)||block instanceof LeavesBlock) && block instanceof IForgeShearable shearable
                && shearable.isShearable(stack,level,pos)) {
//?}
            if (DEFAULT_SHEARING.get(block.getClass())) {
                var shears=new ItemStack(net.minecraft.world.item.Items.SHEARS);
                gregtech.engine.stack.StackData.copyAll(stack, shears);
                return Block.getDrops(state, level, pos, null, player, shears);
            } else {
//? if >=1.21.1 {
                /*return shearable.onSheared(player,stack,level,pos);
*///?} else {
                return shearable.onSheared(player,stack,level,pos,
                        EnchantmentHelper.getItemEnchantmentLevel(Enchantments.BLOCK_FORTUNE,stack));
//?}
            }
        }
        return null;
    }
}
