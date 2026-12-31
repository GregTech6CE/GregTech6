package gregtech.content.item;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.item.GTItem;
import gregtech.bridge.item.TooltipItem;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.tool.ShearableCompat;
import gregtech.bridge.tool.ToolAttributeCompat;
import gregtech.bridge.tool.ToolDamage;
import gregtech.client.GTToolTooltips;
import gregtech.content.block.misc.AutoHammerBlock;
import gregtech.content.block.tool.AdvancedButtonBlock;
import gregtech.content.block.tool.DustFunnelBlock;
import gregtech.content.blockentity.machine.RecipePanels;
import gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity;
import gregtech.content.item.behavior.AxeColumnHarvest;
import gregtech.content.item.behavior.ManualToolUse;
import gregtech.content.item.behavior.ToolAreaHarvest;
import gregtech.content.item.behavior.ToolPlantHarvest;
import gregtech.content.registry.GTToolItems;
import gregtech.engine.material.MaterialPresentation;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** One registered item per {@link GTToolType} (GT6 {@code gt.metatool.01} split by tool kind). */
public class GTToolItem extends GTItem implements TooltipItem {

    public static final ResourceLocation ATTACK_DAMAGE_MODIFIER_ID = Mc.gregtechId("tool_attack_damage");
    private static final ResourceLocation ATTACK_SPEED_MODIFIER_ID = Mc.gregtechId("tool_attack_speed");

    private final GTToolType toolType;

    public GTToolItem(Properties properties, GTToolType toolType) {
        super(properties);
        this.toolType = toolType;
    }

    public GTToolType toolType() {
        return toolType;
    }

    /** GT6 MultiItemTool.hasEffect: material enchantments never add a glint to tools. */
    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    @Override
    public int getEnchantmentValue() {
        return 0;
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return false;
    }

    @Override
    protected boolean allowsEnchanting(ItemStack stack) {
        return false;
    }

    @Override
    protected boolean canTill(ItemStack stack) {
        return toolType == GTToolType.HOE && GTToolHelper.isUsable(stack);
    }

    @Override
    public InteractionResult interactLivingEntity(
            ItemStack stack, Player player, LivingEntity entity, InteractionHand hand) {
        if (GTToolHelper.getType(stack) != GTToolType.SCISSORS || !GTToolHelper.isUsable(stack) || player.isSpectator())
            return InteractionResult.PASS;
        var result = ShearableCompat.shearEntity(stack, player, entity, hand);
        if (result.consumesAction() && !player.level().isClientSide)
            GTToolHelper.damageForUse(stack, 20, player, ToolDamage.slot(hand));
        return result;
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity target) {
        return toolType == GTToolType.SCISSORS
                && target instanceof LivingEntity living
                && interactLivingEntity(stack, player, living, InteractionHand.MAIN_HAND)
                        .consumesAction();
    }

    /** GT6 tool actions that run before the block's own use handler. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        // Original Behavior_Tool takes priority over the ordinary builder plane copy.
        var multiblock = gregtech.engine.multiblock.MultiblockTools.use(context);
        if (multiblock.consumesAction()) return multiblock;
        if (canTill(stack)) return ManualToolUse.till(context);
        if (GTToolHelper.getType(stack) == GTToolType.SCISSORS && GTToolHelper.isUsable(stack))
            return ManualToolUse.cutTripwire(context);
        // Recipe machines recover purged fluid and charge by volume, including externally drainable outputs.
        if (toolType == GTToolType.PLUNGER
                && context.getPlayer() != null
                && context.getLevel().getBlockEntity(context.getClickedPos()) instanceof RecipePanels machine) {
            var hit = new BlockHitResult(
                    context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), context.isInside());
            return machine.useMachineTool(context.getPlayer(), context.getHand(), hit);
        }
        // GT6's TOOL_plunger and TOOL_igniter clicks are onItemUseFirst behaviours as well, so
        // they run before Block#use (Behavior_Plunger_Fluid, Behavior_FlintAndTinder).
        if (!context.getLevel().isClientSide()) {
            if (toolType == GTToolType.HARD_HAMMER) {
                var prospect = gregtech.content.tool.HammerProspecting.use(context);
                if (prospect.consumesAction()) return prospect;
            }
            BlockPos clicked = context.getClickedPos();
            float hx = (float) (context.getClickLocation().x - clicked.getX());
            float hy = (float) (context.getClickLocation().y - clicked.getY());
            float hz = (float) (context.getClickLocation().z - clicked.getZ());
            // Original Behavior_Tool runs the turbine's dedicated purge before generic fluid draining.
            if (toolType == GTToolType.PLUNGER
                    && GTToolHelper.matchesTool(stack, GTToolType.PLUNGER)
                    && context.getLevel().hasChunkAt(clicked)
                    && context.getLevel().getBlockEntity(clicked)
                            instanceof gregtech.content.blockentity.machine.LargeTurbineControllerBlockEntity turbine
                    && !turbine.isRemoved()) {
                int purged = turbine.purgeFluid();
                if (purged > 0) {
                    GTToolHelper.damageForToolClickReturn(
                            stack,
                            purged,
                            context.getPlayer(),
                            context.getHand() == InteractionHand.MAIN_HAND
                                    ? EquipmentSlot.MAINHAND
                                    : EquipmentSlot.OFFHAND);
                    return InteractionResult.SUCCESS;
                }
            }
            if (toolType == GTToolType.PLUNGER
                    && gregtech.content.item.behavior.BehaviorPlungerFluid.plungeFluid(
                            context.getLevel(),
                            clicked,
                            context.getPlayer(),
                            stack,
                            gregtech.content.item.behavior.BehaviorPlungerFluid.COSTS)) {
                return InteractionResult.SUCCESS;
            }
            if (toolType == GTToolType.FLINT_AND_TINDER
                    && gregtech.content.item.behavior.BehaviorFlintAndTinder.useOn(
                                    context.getLevel(),
                                    clicked,
                                    context.getClickedFace(),
                                    context.getPlayer(),
                                    stack,
                                    gregtech.content.item.behavior.BehaviorFlintAndTinder.DEFAULT_FLINT_CHANCE,
                                    context.getLevel().getRandom(),
                                    hx,
                                    hy,
                                    hz)
                            .acted()) {
                return InteractionResult.SUCCESS;
            }
            // the builder's wand is a tool, not a multi-item, so its click lands here as well
            // (GT6 hangs Behavior_Builderwand on TOOL_builderwand, GT_Tool_Builderwand).
            if (toolType == GTToolType.BUILDER_WAND
                    && gregtech.content.item.behavior.BehaviorBuilderWand.useOn(
                                    context.getLevel(),
                                    clicked,
                                    context.getClickedFace(),
                                    context.getPlayer(),
                                    stack,
                                    hx,
                                    hy,
                                    hz)
                            .acted()) {
                return InteractionResult.SUCCESS;
            }
        }
        if (!isCrucibleShovelType()) {
            return InteractionResult.PASS;
        }
        if (context.getClickedFace() != Direction.UP) {
            return InteractionResult.PASS;
        }
        BlockPos pos = context.getClickedPos();

        if (!(context.getLevel().getBlockEntity(pos) instanceof SmeltingCrucibleBlockEntity crucible)) {

            return InteractionResult.PASS;
        }
        if (context.getLevel().isClientSide()) {
            return crucible.canHandleUse(context.getPlayer(), context.getHand())
                    ? InteractionResult.SUCCESS
                    : InteractionResult.PASS;
        }
        BlockHitResult hit =
                new BlockHitResult(context.getClickLocation(), context.getClickedFace(), pos, context.isInside());
        InteractionResult result = crucible.tryUse(context.getPlayer(), context.getHand(), hit);
        return result != InteractionResult.PASS ? result : InteractionResult.PASS;
    }

    /** Sneaking skips block use. Delegate only the supported tool gestures, never an ordinary activation. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (toolType == GTToolType.AXE || toolType == GTToolType.DOUBLE_AXE || toolType == GTToolType.SAW) {
            return GTToolHelper.isUsable(context.getItemInHand())
                    ? gregtech.content.item.behavior.BehaviorPlaceWoodworkingSupplies.use(context)
                    : InteractionResult.PASS;
        }
        Player player = context.getPlayer();
        if (player == null || toolType != GTToolType.SCREWDRIVER && !player.isShiftKeyDown())
            return InteractionResult.PASS;
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        var block = state.getBlock();
        var hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), pos, context.isInside());
        if (toolType == GTToolType.SCREWDRIVER && block instanceof gregtech.engine.tool.ScrewdriverUseTarget target)
            return target.useScrewdriver(state, level, pos, player, context.getHand(), hit);
        if (!player.isShiftKeyDown() || !GTToolHelper.matchesTool(context.getItemInHand(), toolType))
            return InteractionResult.PASS;
        boolean supported = switch (toolType) {
            case MONKEY_WRENCH ->
                block instanceof AdvancedButtonBlock
                        || block instanceof DustFunnelBlock
                        || block instanceof AutoHammerBlock;
            case SCREWDRIVER, WIRE_CUTTER, SOFT_HAMMER -> block instanceof AdvancedButtonBlock;
            default -> false;
        };
        if (!supported) return InteractionResult.PASS;
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return InteractionResult.FAIL;
        return Mc.useBlock(state, context.getItemInHand(), level, pos, player, context.getHand(), hit);
    }

    private boolean isCrucibleShovelType() {
        return toolType == GTToolType.SHOVEL || toolType == GTToolType.SPADE || toolType == GTToolType.UNIVERSAL_SPADE;
    }

    public static ItemStack create(GTToolType type, GTMaterial head, GTMaterial handle) {
        ItemStack stack = GTToolItems.empty(type);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return GTToolHelper.write(stack, head, handle);
    }

    @Override
    public void inventoryTick(
            ItemStack stack, Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        if (!level.isClientSide) gregtech.engine.tool.GTToolEnchantments.apply(stack, level.registryAccess());
        super.inventoryTick(stack, level, entity, slot, selected);
    }

    @Override
    protected Boolean onCanBeDepleted() {
        return Boolean.TRUE;
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return GTToolHelper.getMaxDurability(stack);
    }

    @Override
    public boolean isDamageable(ItemStack stack) {
        return GTToolHelper.isTool(stack);
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        if (GTToolHelper.isMachineHarvestTool(stack, state)) {
            return GTToolHelper.getMachineHarvestSpeed(stack);
        }
        return GTToolHelper.getMiningSpeed(stack, state);
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return GTToolHelper.isCorrectToolForDrops(stack, state);
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity entity) {
        if (GTToolHelper.isUsable(stack))
            ToolPlantHarvest.harvest(GTToolHelper.getType(stack), stack, level, state, pos);
        if (!level.isClientSide && !AxeColumnHarvest.harvesting()) {
            if (state.getDestroySpeed(level, pos) != 0.0F) GTToolHelper.damageForBlockBreak(stack, state, entity);
            if (entity instanceof ServerPlayer player) {
                if (toolType == GTToolType.SENSE || toolType == GTToolType.PLOW)
                    ToolAreaHarvest.harvest(player, stack, toolType, state, pos);
                else AxeColumnHarvest.harvest(player, stack, state, pos);
            }
        }
        return true;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        // GT6's onLeftClickEntity creeper branch (Behavior_FlintAndTinder) - a flint and
        // tinder lights a creeper instead of just hitting it.
        if (toolType == GTToolType.FLINT_AND_TINDER
                && attacker instanceof Player player
                && gregtech.content.item.behavior.BehaviorFlintAndTinder.igniteCreeper(target, stack, player)) {
            return true;
        }
        if (attacker instanceof Player player && GTToolHelper.isUsable(stack) && GTToolHelper.isMachineWrench(stack)) {
            // Player.attack already charges 0.1 exhaustion for a successful hit.
            player.causeFoodExhaustion(toolType.attackExhaustion() - 0.1F);
        }
        GTToolHelper.damageForEntityAttack(stack, attacker);
        return true;
    }

    @Override
    protected ToolAttributeCompat.MainhandStats mainhandCombatStats(ItemStack stack) {
        if (!GTToolHelper.isUsable(stack)) {
            return ToolAttributeCompat.MainhandStats.EMPTY;
        }
        return new ToolAttributeCompat.MainhandStats(
                ATTACK_DAMAGE_MODIFIER_ID,
                GTToolHelper.getCombatDamage(stack),
                ATTACK_SPEED_MODIFIER_ID,
                toolType.attackSpeed() - 4.0F,
                false);
    }

    @Override
    public String getDescriptionId() {

        return "item." + GregTechIdentity.REGISTRY_NAMESPACE + ".tool." + toolType.id();
    }

    @Override
    public Component getName(ItemStack stack) {
        if (!GTToolHelper.isTool(stack)) {
            return super.getName(stack);
        }
        GTMaterial head = GTToolHelper.getHead(stack);

        return Component.translatable(
                "item." + GregTechIdentity.REGISTRY_NAMESPACE + ".tool." + toolType.id() + ".named",
                MaterialPresentation.name(head),
                Component.translatable(toolType.translationKey()));
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {

        if (GTToolHelper.isTool(stack)) {
            GTToolTooltips.append(stack, tooltip, flag);
        }
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
        return false;
    }

    /** Both loaders rebuild repair results without GT.ToolStats, so GT6 tools have no vanilla repair path. */
    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }
}
