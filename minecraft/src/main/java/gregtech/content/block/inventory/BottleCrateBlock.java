package gregtech.content.block.inventory;

import gregtech.api.material.*;
import gregtech.bridge.block.GTHorizontalDirectionalBlock;
import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.block.BlockDrops;
import gregtech.content.blockentity.inventory.BottleCrateBlockEntity;
import gregtech.engine.GTWaterloggable;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** GT6 bottle crate: nine X/Z cells, whole-stack interaction and inventory-preserving drops. */
public class BottleCrateBlock extends GTHorizontalDirectionalBlock
        implements EntityBlock,
                gregtech.engine.tool.ToolInteractionTarget,
                SimpleWaterloggedBlock,
                TooltipBlock,
                InteractableBlock {
    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !(level.getBlockEntity(pos) instanceof BottleCrateBlockEntity crate))
            return InteractionResult.PASS;
        if (gregtech.engine.tool.ToolInteractions.use(state, level, pos, player, hand, hit))
            return InteractionResult.sidedSuccess(level.isClientSide);
        if (level.isClientSide) return InteractionResult.SUCCESS;
        int slot = slotAt(pos, hit);
        ItemStack stored = crate.items().getStackInSlot(slot);
        if (!stored.isEmpty()) {
            int destination = destination(player, stored);
            if (destination >= 0) {
                crate.items().setStackInSlot(slot, ItemStack.EMPTY);
                ItemStack existing = player.getInventory().getItem(destination);
                if (existing.isEmpty()) player.getInventory().setItem(destination, stored);
                else existing.grow(stored.getCount());
                player.getInventory().setChanged();
            }
        } else {
            ItemStack held = player.getItemInHand(hand);
            if (isBottle(held)) {
                // The original consumes the held stack even in creative mode.
                crate.items().setStackInSlot(slot, held.copy());
                player.setItemInHand(hand, ItemStack.EMPTY);
            }
        }
        return InteractionResult.CONSUME;
    }

    private final gregtech.api.material.GTMaterial material;
    private final String woodTexture;

    public BottleCrateBlock(Properties properties) {
        this(null, "gt6ce:block/iconsets/planks_treated", properties);
    }

    public BottleCrateBlock(gregtech.api.material.GTMaterial material, String woodTexture, Properties properties) {
        super(properties);
        this.material = material;
        this.woodTexture = woodTexture;
        registerDefaultState(
                defaultBlockState().setValue(FACING, Direction.NORTH).setValue(GTWaterloggable.WATERLOGGED, false));
    }

    public boolean metal() {
        return material != null;
    }

    public int tintRgb() {
        return metal() ? material.getColor() : 0xFFFFFF;
    }

    public String frameTexture() {
        return frameTexture(gregtech.engine.material.MaterialIconDefinitions::classpathResourceExists);
    }

    public String frameTexture(java.util.function.Predicate<String> resourceExists) {
        return frameTexture(material, woodTexture, resourceExists);
    }

    static String frameTexture(
            @Nullable gregtech.api.material.GTMaterial material,
            String woodTexture,
            java.util.function.Predicate<String> resourceExists) {
        if (material == null) return woodTexture;
        var set = gregtech.engine.material.MaterialIconDefinitions.resolveTextureSet(material);
        String file = gregtech.engine.prefix.BlockMaterialPrefix.casingMachine.getTextureFileName();
        var owner =
                gregtech.engine.material.MaterialIconDefinitions.resolveBlockTextureOwner(set, file, resourceExists);
        return "gt6ce:"
                + gregtech.engine.material.MaterialIconDefinitions.blockIconPath(owner == null ? set : owner, file);
    }

    @Override
    public gregtech.engine.tool.ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        return gregtech.engine.tool.GTToolHelper.isMachineWrench(tool)
                ? gregtech.engine.tool.ToolInteractionSpec.facing(
                        FACING, gregtech.engine.tool.MachineRotationType.HORIZONTAL)
                : null;
    }

    @Override
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return metal() ? 0 : 150;
    }

    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return metal() ? 0 : 150;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(GTWaterloggable.WATERLOGGED);
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return GTWaterloggable.getStateForPlacement(
                defaultBlockState()
                        .setValue(FACING, context.getHorizontalDirection().getOpposite()),
                context);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BottleCrateBlockEntity(pos, state);
    }

    /** GT6's world-coordinate grid, independent of the frame's facing. */
    public static int slotAt(BlockPos pos, BlockHitResult hit) {
        return gregtech.content.storage.ContainerStorageRules.bottleSlot(
                hit.getLocation().x - pos.getX(), hit.getLocation().z - pos.getZ());
    }

    /** ST.add(player, stack, true): nonheld merges, selected slot, then other empty slots. */
    private static int destination(Player player, ItemStack stack) {
        var inv = player.getInventory();
        for (int i = 0; i < 36; i++) if (i != inv.selected && fits(inv.getItem(i), stack)) return i;
        if (inv.getSelected().isEmpty() || fits(inv.getSelected(), stack)) return inv.selected;
        for (int i = 0; i < 36; i++) if (inv.getItem(i).isEmpty()) return i;
        return -1;
    }

    private static boolean fits(ItemStack existing, ItemStack stack) {
        return !existing.isEmpty()
                && StackCompat.sameItem(existing, stack)
                && existing.getCount() + stack.getCount() <= existing.getMaxStackSize();
    }

    public static boolean isBottle(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.is(Items.GLASS_BOTTLE)
                || stack.is(Items.EXPERIENCE_BOTTLE)
                || stack.getItem() instanceof net.minecraft.world.item.PotionItem
                || stack.getItem() instanceof gregtech.content.item.BottleItem
                || stack.is(gregtech.content.item.BottleItem.emptyBottle().getItem())) return true;
        ItemStack remainder = stack.getCraftingRemainingItem();
        return remainder.is(Items.GLASS_BOTTLE)
                || remainder.is(gregtech.content.item.BottleItem.emptyBottle().getItem());
    }

    @Override
    public net.minecraft.world.phys.shapes.VoxelShape getShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            net.minecraft.world.phys.shapes.CollisionContext context) {
        if (gregtech.content.cover.CoverPlacement.toolFullSelection(state, context))
            return net.minecraft.world.phys.shapes.Shapes.block();
        return box(0, 0, 0, 16, 6, 16);
    }

    @Override
    public net.minecraft.world.phys.shapes.VoxelShape getCollisionShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            net.minecraft.world.phys.shapes.CollisionContext context) {
        return box(0, 0, 0, 16, 10, 16);
    }

    @Override
    public net.minecraft.world.phys.shapes.VoxelShape getOcclusionShape(
            BlockState state, BlockGetter level, BlockPos pos) {
        return net.minecraft.world.phys.shapes.Shapes.empty();
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) return;
        if (level.getBlockEntity(pos) instanceof BottleCrateBlockEntity crate) {
            crate.previewClientContents(stack, level.registryAccess());
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof BottleCrateBlockEntity crate)
            crate.detachInventory();
        super.onRemove(state, level, pos, next, moving);
    }

    @Override
    public List<ItemStack> getDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        var drops = super.getDrops(state, builder);
        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof BottleCrateBlockEntity crate)
            BlockDrops.updateSelf(this, drops, crate::packInto);
        return drops;
    }

    @Override
    protected void onPlayerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide
                && player.isCreative()
                && level.getBlockEntity(pos) instanceof BottleCrateBlockEntity crate
                && !crate.contents().isEmpty()) popResource(level, pos, crate.packedStack());
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        gregtech.client.StorageBlockTooltips.bottleCrate(tooltip);
    }

    @Override
    public BlockState updateShape(
            BlockState state,
            Direction side,
            BlockState neighbor,
            LevelAccessor level,
            BlockPos pos,
            BlockPos neighborPos) {
        GTWaterloggable.updateShape(state, level, pos);
        return super.updateShape(state, side, neighbor, level, pos, neighborPos);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return GTWaterloggable.getFluidState(state);
    }
}
