package gregtech.content.block.tool;

import gregtech.bridge.block.TooltipBlock;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.machine.MachineRemoval;
import gregtech.content.blockentity.tool.BumbliaryBlockEntity;
import gregtech.content.cover.CoverHostBlock;
import gregtech.content.cover.CoverHostHooks;
import gregtech.content.cover.CoverHostProperties;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.tool.GTToolHelper;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * GT6's bumbliary ({@code MultiTileEntityBumbliary}, GT6 id 32741) and its advanced variant
 * ({@code MultiTileEntityBumbliaryAdvanced}, GT6 id 32007, {@code Loader_MultiTileEntities}):
 * the block around {@link BumbliaryBlockEntity}.
 *
 * <p>GT6 gives both machines one block each with a full-size icon per face; the port keeps the
 * placeholder's own model for the standard machine and ships GT6's {@code bumbliary_adv} art for the
 * advanced one. Both blocks extend {@link ShapedToolBlock} for GT6's cube shape, its wrench rotation
 * and the block state the blockstate files describe.</p>
 *
 * <h2>Interaction ({@code onBlockActivated3})</h2>
 * <p>Only the <b>top</b> face opens the machine ({@code SIDES_TOP[aSide]}); every other side falls
 * through to the shared tool interactions, which keeps the wrench rotation working. GT6 also charges
 * five minutes of breeding countdown for the disturbance (
 * {@code BumbliaryBlockEntity#onOpened}) and lets a living queen sting the player once. A creative player opens GT6's scoop GUI without
 * the penalty. A usable scoop opens that same alternate mode and
 * takes GT6's 10000-unit tool-click cost. The mode is synced as menu data; a live queen
 * remains locked by the common inventory predicate in both modes.</p>
 *
 * <p>The quicksilver thermometer reads temperature and humidity on any face without opening
 * the nest, delaying breeding, or provoking its queen (GT6 onToolClick2).</p>
 */
public class BumbliaryBlock extends ShapedToolBlock implements EntityBlock, TooltipBlock, CoverHostBlock {

    private final boolean advanced;

    /**
     * @param id the registered block id ({@code bumbliary} or {@code advanced_bumbliary}); the shape,
     *           the tint and the wrench rotation always come from GT6's own {@code bumbliary} entry
     * @param advanced whether this is GT6's advanced machine ({@code MultiTileEntityBumbliaryAdvanced})
     */
    public BumbliaryBlock(String id, boolean advanced, Properties properties) {
        super("bumbliary", CoverHostProperties.solid(properties));
        this.advanced = advanced;
    }

    @Override
    public net.minecraft.world.phys.shapes.VoxelShape getShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            net.minecraft.world.phys.shapes.CollisionContext context) {
        if (CoverHostHooks.fullSelection(state, level, pos, context))
            return net.minecraft.world.phys.shapes.Shapes.block();
        return CoverHostHooks.outline(level, pos, toolShape(state));
    }

    @Override
    public net.minecraft.world.phys.shapes.VoxelShape getCollisionShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            net.minecraft.world.phys.shapes.CollisionContext context) {
        return CoverHostHooks.collision(level, pos, super.getCollisionShape(state, level, pos, context));
    }

    @Override
    public net.minecraft.world.phys.shapes.VoxelShape getBlockSupportShape(
            BlockState state, BlockGetter level, BlockPos pos) {
        return CoverHostHooks.support(
                level,
                pos,
                super.getCollisionShape(state, level, pos, net.minecraft.world.phys.shapes.CollisionContext.empty()));
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return CoverHostHooks.weakSignal(level, pos, side, super.getSignal(state, level, pos, side));
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return CoverHostHooks.strongSignal(level, pos, side, super.getDirectSignal(state, level, pos, side));
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.Entity entity) {
        CoverHostHooks.walk(level, pos, entity);
        super.stepOn(level, pos, state, entity);
    }

    /** GT6's advanced bumbliary (id 32007) with its 20 slots and its 3x3x3 tooltip range. */
    public boolean advanced() {
        return advanced;
    }

    /**
     * GT6 registers the standard bumbliary with {@code ANY.Wood} and the advanced one with
     * {@code MT.StainlessSteel} ({@code Loader_MultiTileEntities}), so the shared art is
     * tinted with the machine's material.
     */
    @Override
    public int tintRgb() {
        return advanced ? gregtech.content.material.Materials.StainlessSteel.getColor() : super.tintRgb();
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GTBlockEntities.BUMBLIARY.get().create(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.BUMBLIARY.get());
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // `SIDES_TOP[aSide]`: the bees are only reachable from above.
        var heldId = Mc.itemId(player.getItemInHand(hand).getItem());
        if (Mc.gregtechId("quicksilver_thermometer").equals(heldId)
                && level.getBlockEntity(pos) instanceof BumbliaryBlockEntity machine) {
            if (!level.isClientSide)
                player.displayClientMessage(
                        Component.translatable(
                                "message.gt6ce.bumbliary.climate",
                                machine.temperature(),
                                Float.toString(machine.humidity())),
                        false);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (hit.getDirection() == Direction.UP && level.getBlockEntity(pos) instanceof BumbliaryBlockEntity machine) {
            ItemStack held = player.getItemInHand(hand);
            boolean scoop = GTToolHelper.matchesTool(held, gregtech.engine.tool.GTToolType.SCOOP);
            if (player.isCreative() || scoop || !GTToolHelper.blocksGuiFallback(player, hand)) {
                if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                    // disturbance delays breeding and the queen defends the nest.
                    if (!player.isCreative()) {
                        machine.onOpened();
                        machine.attackEntity(player);
                    }
                    boolean scoopMode = scoop || player.isCreative();
                    serverPlayer.openMenu(new net.minecraft.world.SimpleMenuProvider(
                            (id, inventory, user) -> new gregtech.engine.inventory.menu.BumbliaryContainerMenu(
                                    id, inventory, machine, scoopMode),
                            machine.getDisplayName()));
                    if (scoop)
                        GTToolHelper.damageForToolClickReturn(
                                held,
                                10000,
                                player,
                                hand == InteractionHand.MAIN_HAND
                                        ? net.minecraft.world.entity.EquipmentSlot.MAINHAND
                                        : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return super.useBlock(state, level, pos, player, hand, hit);
    }

    /**
     * GT6's {@code breakDrop} and {@code breakBlock} ({@code TileEntityBase05Inventories}):
     * the machine hands its whole inventory out when it disappears - a player's break, a piston or an
     * explosion alike - and a running machine ({@code mLife > 0}) kills every bee on the way out, so a
     * broken bumbliary never gives a live queen back.
     */
    @Override
    public boolean onDestroyedByPlayer(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            boolean willHarvest,
            net.minecraft.world.level.material.FluidState fluid) {
        return CoverHostHooks.onDestroyedByPlayer(
                level,
                pos,
                player,
                willHarvest,
                () -> super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid));
    }

    @Override
    public boolean canDropFromExplosion(
            BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        return CoverHostHooks.canDropFromExplosion(
                state, level, pos, explosion, () -> super.canDropFromExplosion(state, level, pos, explosion));
    }

    @Override
    public void onBlockExploded(
            BlockState state, Level level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        CoverHostHooks.onBlockExploded(
                state, level, pos, explosion, () -> super.onBlockExploded(state, level, pos, explosion));
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        CoverHostHooks.onRemove(
                state,
                level,
                pos,
                newState,
                () -> MachineRemoval.drop(
                        state,
                        level,
                        pos,
                        newState,
                        BumbliaryBlockEntity.class,
                        () -> super.onRemove(state, level, pos, newState, moved)));
    }

    @Override
    public void playerDestroy(
            Level level,
            Player player,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity,
            ItemStack tool) {
        CoverHostHooks.playerDestroy(
                level,
                player,
                pos,
                blockEntity,
                () -> super.playerDestroy(level, player, pos, state, blockEntity, tool));
    }

    @Override
    public List<ItemStack> getDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        return CoverHostHooks.drops(state, builder, super.getDrops(state, builder));
    }

    /**
     * GT6's three tooltips ({@code addToolTips}): the machine's range, the scoop hint and the
     * thermometer hint. The port reuses its own thermometer key and adds the two missing ones.
     */
    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(gregtech.client.TooltipHelper.stat(
                "tooltip.gt6ce.machine.range", net.minecraft.ChatFormatting.AQUA, advanced ? "3x3x3" : "7x7x7"));
        tooltip.add(Component.translatable("tooltip.gt6ce.machine.tool.scoop")
                .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tooltip.gt6ce.crucible.thermometer")
                .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }
}
