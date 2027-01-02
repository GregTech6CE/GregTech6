package gregtech.content.block.inventory;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.content.block.BlockDrops;
import gregtech.content.blockentity.inventory.MassStorageBlockEntity;
import gregtech.content.cover.CoveredHorizontalDirectionalBlock;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Bulk-storage front interaction, mode tools, tape packing and harvest; remaining tool gap: ALIGN-136. */
public class MassStorageBlock extends CoveredHorizontalDirectionalBlock
        implements EntityBlock,
                gregtech.engine.tool.ToolInteractionTarget,
                TooltipBlock,
                InteractableBlock,
                BlockDrops.Dynamic {
    @Nullable
    private final GTMaterial material;

    public MassStorageBlock(Properties properties) {
        this(null, properties);
    }

    public MassStorageBlock(@Nullable GTMaterial material, Properties properties) {
        super(properties);
        this.material = material;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // both hands fire use(); handling the off hand double-triggers
        // (insert+extract in one click, double withdrawals, armor swap-backs)
        if (hand == InteractionHand.OFF_HAND || !(level.getBlockEntity(pos) instanceof MassStorageBlockEntity store))
            return InteractionResult.PASS;
        if (gregtech.engine.tool.ToolInteractions.use(state, level, pos, player, hand, hit))
            return InteractionResult.sidedSuccess(level.isClientSide);
        ItemStack held = player.getItemInHand(hand);
        if (store.isPacked() && isUnpackingTool(held)) {
            if (!level.isClientSide && store.unseal())
                gregtech.engine.tool.GTToolHelper.damageForToolClickReturn(held, 1000, player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (useStorageModeTool(store, player, held)) return InteractionResult.sidedSuccess(level.isClientSide);
        if (store.isPacked()) return InteractionResult.PASS;
        Direction facing = state.getValue(FACING);
        if (hit.getDirection() != facing || store.hasCoverOn(facing)) return InteractionResult.PASS;
        double x = gregtech.engine.inventory.MassStorageFace.x(
                facing, hit.getLocation().x - pos.getX(), hit.getLocation().z - pos.getZ());
        double y = 16 * (1 - (hit.getLocation().y - pos.getY()));
        if (!gregtech.engine.inventory.MassStorageFace.active(x, y)) return InteractionResult.PASS;
        int requested = gregtech.engine.inventory.MassStorageFace.withdrawal(x, y);
        // The six buttons take priority even if the player is holding an item.
        if (requested > 0 && store.stored() > 0) {
            if (!level.isClientSide) {
                int left = requested;
                while (left > 0) {
                    ItemStack out = store.extractAmount(left);
                    if (out.isEmpty()) break;
                    left -= out.getCount();
                    deliverWithdrawal(player, out);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!held.isEmpty()) {
            if (!level.isClientSide) {
                int count = store.insert(held);
                if (count > 0 && !player.getAbilities().instabuild) held.shrink(count);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable(
                                "message.gt6ce.mass_storage.status",
                                store.stored(),
                                store.template().isEmpty()
                                        ? net.minecraft.network.chat.Component.translatable("gui.gt6ce.empty")
                                        : store.template().getHoverName()),
                        true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide
                && !store.template().isEmpty()
                && gregtech.engine.inventory.MassStorageFace.depositInventory(x, y)) {
            for (ItemStack stack : player.getInventory().items) {
                int inserted = store.insert(stack);
                if (inserted > 0 && !player.getAbilities().instabuild) stack.shrink(inserted);
            }
            player.getInventory().setChanged();
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** GT6 casing material of this variant (drives the tint), null for the legacy block. */
    @Nullable
    public GTMaterial material() {
        return material;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MassStorageBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) return;
        if (level.getBlockEntity(pos) instanceof MassStorageBlockEntity storage) {
            storage.previewClientContents(stack, level.registryAccess());
        }
    }

    private ItemStack packedClone(@Nullable BlockEntity entity, @Nullable HolderLookup.Provider lookup) {
        ItemStack stack = new ItemStack(this);
        if (entity instanceof MassStorageBlockEntity storage) {
            var data = storage.saveItemData(lookup, true);
            BlockEntityData.write(stack, data, storage.getType());
        }
        return stack;
    }

    @Override
    protected List<ItemStack> baseDrops(BlockState state, LootParams.Builder builder) {
        var entity = builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        withBlockDrops(builder, out -> {
            out.accept(new ItemStack(this));
            if (entity instanceof MassStorageBlockEntity storage)
                storage.looseDrops().forEach(out);
        });
        var drops = super.baseDrops(state, builder);
        if (entity instanceof MassStorageBlockEntity storage)
            BlockDrops.updateSelf(
                    this,
                    drops,
                    stack -> BlockEntityData.update(
                            stack,
                            storage.getType(),
                            tag -> tag.merge(
                                    storage.saveItemData(builder.getLevel().registryAccess(), false))));
        return drops;
    }

    /** Source creative pick retains the complete state, including untaped inventory and fractions. */
    @Override
    protected ItemStack onGetCloneItemStack(
            BlockState state, @Nullable HitResult target, BlockGetter level, BlockPos pos, @Nullable Player player) {
        return packedClone(
                level.getBlockEntity(pos), level instanceof LevelReader reader ? reader.registryAccess() : null);
    }

    @Override
    public void appendTooltip(
            ItemStack stack,
            @javax.annotation.Nullable BlockGetter level,
            @javax.annotation.Nullable HolderLookup.Provider registries,
            List<Component> tooltip,
            TooltipFlag flag) {
        gregtech.client.StorageBlockTooltips.massStorage(stack, tooltip, registries);
    }

    public long capacity() {
        return gregtech.content.storage.OriginalStorageTooltipData.MASS_CAPACITY;
    }

    /** GT6 {@code TileEntityBase09FacingSingle}: the wrench re-aims the front on the 3x3 grid. */
    @Override
    public gregtech.engine.tool.ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        return gregtech.engine.tool.GTToolHelper.matchesTool(tool, gregtech.engine.tool.GTToolType.WRENCH)
                ? gregtech.engine.tool.ToolInteractionSpec.facing(
                        FACING, gregtech.engine.tool.MachineRotationType.HORIZONTAL)
                : null;
    }

    /** Direct withdrawals enter the player's inventory; only a full-inventory remainder is dropped. */
    private static void deliverWithdrawal(Player player, ItemStack stack) {
        ItemStack remainder =
                gregtech.bridge.inventory.ItemHandlerCompat.insertPlayerMainInventory(player, stack, false);
        if (remainder.getCount() != stack.getCount()) player.getInventory().setChanged();
        if (!remainder.isEmpty()) {
            var drop = new net.minecraft.world.entity.item.ItemEntity(
                    player.level(), player.getX(), player.getY() + .5, player.getZ(), remainder);
            drop.setNoPickUpDelay();
            drop.setTarget(player.getUUID());
            player.level().addFreshEntity(drop);
        }
    }

    /** Shared rule for storage tools handled by this block outside {@link #toolInteraction}. */
    public static boolean handlesTool(MassStorageBlockEntity store, ItemStack held) {
        return isStorageModeTool(held) || (store.isPacked() && isUnpackingTool(held));
    }

    private static boolean isStorageModeTool(ItemStack held) {
        return gregtech.engine.tool.GTToolHelper.isMonkeyWrench(held)
                || gregtech.engine.tool.GTToolHelper.isWireCutter(held)
                || gregtech.engine.tool.GTToolHelper.isScrewdriver(held);
    }

    private static boolean isUnpackingTool(ItemStack held) {
        return (gregtech.engine.tool.GTToolHelper.matchesTool(held, gregtech.engine.tool.GTToolType.SCISSORS)
                || gregtech.engine.tool.GTToolHelper.matchesTool(held, gregtech.engine.tool.GTToolType.KNIFE));
    }

    private static boolean useStorageModeTool(MassStorageBlockEntity store, Player player, ItemStack held) {
        if (!isStorageModeTool(held)) return false;
        boolean monkey = gregtech.engine.tool.GTToolHelper.isMonkeyWrench(held);
        boolean cutter = gregtech.engine.tool.GTToolHelper.isWireCutter(held);
        if (!player.level().isClientSide) {
            String key;
            if (monkey) {
                store.toggleAutoOutput();
                key = store.autoOutput()
                        ? "message.gt6ce.storage.auto_output_on"
                        : "message.gt6ce.storage.auto_output_off";
            } else if (cutter) {
                store.toggleOverflow();
                key = store.emitsOverflow()
                        ? "message.gt6ce.storage.overflow_on"
                        : "message.gt6ce.storage.overflow_off";
            } else {
                store.toggleFilterReset();
                key = store.resetsFilter() ? "message.gt6ce.storage.filter_reset" : "message.gt6ce.storage.filter_keep";
            }
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(key), true);
            gregtech.engine.tool.GTToolHelper.damageForToolClickReturn(held, 10000, player);
        }
        return true;
    }

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return (world, pos, block, entity) -> {
            if (entity instanceof MassStorageBlockEntity storage) storage.tickAutomaticOutput();
        };
    }
}
