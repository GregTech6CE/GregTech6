package gregtech.content.block;

import gregtech.bridge.block.TooltipBlock;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.blockentity.FluidSpringBlockEntity;
import gregtech.content.cover.CoveredBlock;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * GT6's fluid spring block ({@code MultiTileEntityFluidSpring}).
 *
 * <p>GT6 places one of these at bedrock where {@code WorldgenFluidSpring} carved a crater; the
 * {@link FluidSpringBlockEntity} then pushes its fluid upwards. Player placed springs work the same
 * way, so a spring head plus a pump is a real (if slow) infinite fluid source.
 */
public class FluidSpringBlock extends CoveredBlock implements EntityBlock, TooltipBlock {
    private final gregtech.content.worldgen.FluidSprings.Spring spring;

    public FluidSpringBlock(Properties properties) {
        this(null, properties);
    }

    public FluidSpringBlock(gregtech.content.worldgen.FluidSprings.Spring spring, Properties properties) {
        super(properties);
        this.spring = spring;
    }

    public gregtech.content.worldgen.FluidSprings.Spring spring() {
        return spring;
    }

    @Override
    public void appendTooltip(
            ItemStack stack,
            @Nullable BlockGetter level,
            List<net.minecraft.network.chat.Component> lines,
            net.minecraft.world.item.TooltipFlag flag) {
        lines.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.ui.spring"));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluidSpringBlockEntity(pos, state);
    }

    /** A spring's output and rate are part of its registered block identity. */
    private ItemStack packed(ItemStack stack, @Nullable BlockEntity entity) {
        if (spring == null && entity instanceof FluidSpringBlockEntity be) {
            var variant = gregtech.content.registry.GTFluidSprings.byFluid(be.fluidId());
            if (variant != null) return StackCompat.transmuteCopy(stack, variant);
            if (!be.fluidId().isEmpty()) {
                // An unmapped legacy/external output still needs its explicit fluid and rate.
                BlockEntityData.update(stack, be.getType(), data -> {
                    data.putString("spring", be.fluidId());
                    data.putInt("amount", be.amount());
                });
            }
        }
        return stack;
    }

    @Override
    protected List<ItemStack> baseDrops(BlockState state, LootParams.Builder builder) {
        var drops = super.baseDrops(state, builder);
        if (spring == null) {
            var entity = builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
            drops.replaceAll(drop -> drop.is(asItem()) ? packed(drop, entity) : drop);
        }
        return drops;
    }

    @Override
    public boolean isHostDrop(ItemStack stack) {
        return Block.byItem(stack.getItem()) instanceof FluidSpringBlock;
    }

    @Override
    protected ItemStack onGetCloneItemStack(
            BlockState state, @Nullable HitResult target, BlockGetter level, BlockPos pos, @Nullable Player player) {
        return packed(new ItemStack(this), level.getBlockEntity(pos));
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (spring != null) return;
        CompoundTag data = BlockEntityData.read(stack);
        if (data == null || !data.contains("spring", Tag.TAG_STRING) || !data.contains("amount", Tag.TAG_INT)) return;
        ResourceLocation fluidId = ResourceLocation.tryParse(data.getString("spring"));
        if (fluidId == null || data.getInt("amount") <= 0) return;
        if (!Mc.hasFluid(fluidId)) return;
        if (level.getBlockEntity(pos) instanceof FluidSpringBlockEntity spring)
            spring.setSpring(fluidId.toString(), data.getInt("amount"));
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide
                ? null
                : (l, p, s, be) -> {
                    if (be instanceof FluidSpringBlockEntity spring) spring.tick();
                };
    }
}
