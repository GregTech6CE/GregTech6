package gregtech.content.block.machine;

import gregtech.client.TankTooltips;
import gregtech.content.block.GTBlock;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTSounds;
import gregtech.engine.machine.TankSpec;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;

/** GT6 fluid container block — wood barrel, plastic canister, or metal drum. */
public class TankBlock extends GTBlock implements EntityBlock {
    private final TankSpec spec;

    @Override
    protected InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof TankBlockEntity tank)) return InteractionResult.PASS;

        ItemStack held = player.getItemInHand(hand);

        // Wrench / Monkey Wrench: toggle automatic output
        if (!player.isShiftKeyDown() && GTToolHelper.isMachineWrench(held)) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            tank.toggleAutoOutput();
            player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable(
                            tank.isAutoOutput()
                                    ? "tooltip.gt6ce.tank.info.auto_output"
                                    : "tooltip.gt6ce.tank.info.no_auto_output"),
                    true);
            level.playSound(null, pos, GTSounds.WRENCH.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
            GTToolHelper.damageForUse(held, 1, player);
            return InteractionResult.CONSUME;
        }

        // Soft Hammer: toggle states
        if (!player.isShiftKeyDown() && GTToolHelper.matchesTool(held, GTToolType.SOFT_HAMMER)) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            tank.toggleSoftHammerState();
            level.playSound(null, pos, GTSounds.WRENCH.get(), SoundSource.BLOCKS, 0.5F, 1.0F);
            GTToolHelper.damageForUse(held, 1, player);
            return InteractionResult.CONSUME;
        }

        // Magnifying Glass: show details
        if (!player.isShiftKeyDown() && GTToolHelper.matchesTool(held, GTToolType.MAGNIFYING_GLASS)) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            TankTooltips.sendTankInfo(tank, player);
            return InteractionResult.CONSUME;
        }

        return tank.handleUse(player, hand);
    }

    public TankBlock(TankSpec spec, Properties properties) {
        super(properties);
        this.spec = spec;
    }

    public TankSpec spec() {
        return spec;
    }

    public static boolean transferPending(@Nullable BlockEntity owner) {
        return owner instanceof TankBlockEntity tank && tank.getFluidTank().hasPendingTransfer();
    }

    @Override
    public boolean onDestroyedByPlayer(
            BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        return !transferPending(level.getBlockEntity(pos))
                && super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
    }

    @Override
    public void onBlockExploded(BlockState state, Level level, BlockPos pos, Explosion explosion) {
        if (!transferPending(level.getBlockEntity(pos))) super.onBlockExploded(state, level, pos, explosion);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TankBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        if (type != GTBlockEntities.TANK.get()) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<TankBlockEntity>) TankBlockEntity::serverTick;
    }

    @Override
    public java.util.List<ItemStack> getDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        var stack = new ItemStack(this);
        if (builder.getOptionalParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY)
                instanceof TankBlockEntity tank) {
            if (transferPending(tank)) return java.util.List.of();
            var data = tank.saveItemData(builder.getLevel().registryAccess());
            gregtech.engine.stack.BlockEntityData.write(stack, data, tank.getType());
        }
        return java.util.List.of(stack);
    }

    public static Properties defaultProperties(TankSpec spec) {
        return Properties.of().strength(spec.hardness(), spec.blastResistance());
    }

    public static Properties woodProperties(TankSpec spec) {
        return Properties.of().strength(2.0F, 3.0F);
    }

    public static Properties plasticProperties(TankSpec spec) {
        return Properties.of().strength(3.0F, 5.0F);
    }
}
