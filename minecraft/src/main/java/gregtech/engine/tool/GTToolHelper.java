package gregtech.engine.tool;

import gregtech.content.material.Materials;

import gregtech.api.material.GTMaterial;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.api.material.MaterialProperty;
import gregtech.engine.stack.StackData;
import gregtech.content.block.MaterialBlockLike;
import gregtech.content.block.machine.CrucibleFaucetBlock;
import gregtech.content.block.machine.MoldBlock;
import gregtech.content.block.misc.BarsBlock;
import gregtech.content.block.tool.DustFunnelBlock;
import gregtech.content.data.BlockHarvestPolicy;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.behavior.ToolPlantHarvest;
import gregtech.content.tool.ManualToolHarvest;
import gregtech.content.transport.pipe.MaterialPipeBlock;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.platform.Mc;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/** Reads/writes GT6-style {@code GT.ToolStats} NBT on tool stacks (type is fixed per item). */
public final class GTToolHelper {
    public static final String ROOT = "GT.ToolStats";
    public static final float INSTANT_HARVEST_SPEED = 10.0F;
    private static final String KEY_HEAD = "head";
    private static final String KEY_HANDLE = "handle";

    private GTToolHelper() {}

    public static ItemStack write(ItemStack stack, GTMaterial head, GTMaterial handle) {
        CompoundTag stats = new CompoundTag();
        stats.putString(KEY_HEAD, head.getName());
        stats.putString(KEY_HANDLE, handle.getName());
        StackData.update(stack, tag -> tag.put(ROOT, stats));
        applyFreshStats(stack, head);
        GTToolEnchantments.applyCurrent(stack);
        return stack;
    }

//? if >=1.21.1 {
    /*private static void applyFreshStats(ItemStack stack, GTMaterial head) {
        if (stack.getItem() instanceof GTToolItem tool) {
            stack.set(
                    net.minecraft.core.component.DataComponents.MAX_DAMAGE,
                    computeMaxDurability(tool.toolType(), head));
            stack.set(net.minecraft.core.component.DataComponents.DAMAGE, 0);
        } else {
            stack.remove(net.minecraft.core.component.DataComponents.MAX_DAMAGE);
            stack.remove(net.minecraft.core.component.DataComponents.DAMAGE);
        }
        syncToolAttributes(stack);
    }

    public static void syncToolAttributes(ItemStack stack) {
        if (stack.getItem() instanceof GTToolItem tool) {
            stack.set(
                    net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS,
                    tool.getDefaultAttributeModifiers(stack).withTooltip(false));
        } else {
            stack.set(
                    net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS,
                    net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY.withTooltip(false));
        }
    }

    // Restores default durability and attribute-modifier components after stripping an electric tool head.
    public static void clearToolAttributes(ItemStack stack) {
        var prototype = stack.getItem().components();
        var maxDamage = prototype.get(net.minecraft.core.component.DataComponents.MAX_DAMAGE);
        if (maxDamage != null) stack.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, maxDamage);
        else stack.remove(net.minecraft.core.component.DataComponents.MAX_DAMAGE);
        var damage = prototype.get(net.minecraft.core.component.DataComponents.DAMAGE);
        if (damage != null) stack.set(net.minecraft.core.component.DataComponents.DAMAGE, damage);
        else stack.remove(net.minecraft.core.component.DataComponents.DAMAGE);
        var modifiers = prototype.get(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS);
        if (modifiers != null) stack.set(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, modifiers);
        else stack.remove(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS);
    }
*///?} else {
    private static void applyFreshStats(ItemStack stack, GTMaterial head) {
        if (stack.getItem() instanceof GTToolItem) stack.setDamageValue(0);
        syncToolAttributes(stack);
    }

    public static void syncToolAttributes(ItemStack stack) {
        stack.hideTooltipPart(ItemStack.TooltipPart.MODIFIERS);
    }

    // Clears the modifier HideFlags bit written while an electric tool had an installed head.
    public static void clearToolAttributes(ItemStack stack) {
        var tag = stack.getTag();
        if (tag == null || !tag.contains("HideFlags")) return;
        int flags = tag.getInt("HideFlags") & ~ItemStack.TooltipPart.MODIFIERS.getMask();
        if (flags == 0) stack.removeTagKey("HideFlags");
        else tag.putInt("HideFlags", flags);
    }
//?}

    public static boolean isTool(ItemStack stack) {
        return stack.getItem() instanceof GTToolItem && hasStats(stack);
    }

    /** Identity for GUI/cover dispatch, including bare power-unit and empty electric tools. */
    public static boolean isInteractionTool(ItemStack stack) {
        return isTool(stack) || stack.getItem() instanceof PoweredToolItem;
    }

    /**
     * Suppresses non-tool block GUI fallback when either the active hand or the main hand (during
     * Vanilla's empty off-hand fallback pass) holds an interaction tool.
     */
    public static boolean blocksGuiFallback(Player player, net.minecraft.world.InteractionHand hand) {
        return isInteractionTool(player.getItemInHand(hand))
                || (hand == net.minecraft.world.InteractionHand.OFF_HAND
                        && isInteractionTool(player.getMainHandItem()));
    }

    public static boolean isUsable(ItemStack stack) {
        return isTool(stack) && stack.getDamageValue() < getMaxDurability(stack);
    }

    public static GTToolType getType(ItemStack stack) {

        if (stack.getItem() instanceof PoweredToolItem electric
                && electric.interactionType(stack) != null) return electric.interactionType(stack);
        if (stack.getItem() instanceof GTToolItem toolItem) {
            return toolItem instanceof gregtech.content.item.PocketToolItem pocket?pocket.activeType():toolItem.toolType();
        }
        return GTToolType.PICKAXE;
    }

    /** GT6 {@code ToolsGT.contains} subset: GT meta-tools plus vanilla shovel. */
    public static boolean matchesTool(ItemStack stack, GTToolType type) {
        if (stack.isEmpty()) {
            return false;
        }

        if (stack.getItem() instanceof PoweredToolItem electric) {
            return electric.interactionType(stack) == type && electric.canInteract(stack);
        }
        if (stack.getItem() instanceof GTToolItem toolItem) {
            if (getType(stack) != type
                    && !(getType(stack) == GTToolType.UNIVERSAL_SPADE && type == GTToolType.CROWBAR)) {
                return false;
            }
            if (!type.requiresHeadAssembly()) {
                return !stack.isDamageableItem() || stack.getDamageValue() < stack.getMaxDamage();
            }
            return isUsable(stack);
        }
        return type == GTToolType.SHOVEL && stack.getItem() instanceof ShovelItem;
    }

    /** GT6 crucible / smeltery shovel scrape (solid content → scrap). */
    public static boolean isCrucibleScrapeShovel(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (matchesTool(stack, GTToolType.SHOVEL)
                || matchesTool(stack, GTToolType.SPADE)
                || matchesTool(stack, GTToolType.UNIVERSAL_SPADE)) {
            return true;
        }
        return stack.getItem() instanceof ShovelItem && !(stack.getItem() instanceof GTToolItem)
                && (!stack.isDamageableItem() || stack.getDamageValue() < stack.getMaxDamage());
    }

    /** Vanilla {@link ShovelItem} only — always 1 durability per crucible scrape click. */
    public static boolean isVanillaShovel(ItemStack stack) {
        return stack.getItem() instanceof ShovelItem && !(stack.getItem() instanceof GTToolItem);
    }

    /** GT6 {@code MultiTileEntitySmeltery#onToolClick2} — {@code 1000 * stackSize} tool cost for GT tools. */
    public static void damageCrucibleScrape(ItemStack stack, int scrapStackSize, @Nullable LivingEntity user) {
        damageCrucibleScrape(stack, scrapStackSize, user, net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    public static void damageCrucibleScrape(ItemStack stack, int scrapStackSize, @Nullable LivingEntity user,
                                            net.minecraft.world.InteractionHand hand) {
        if (scrapStackSize <= 0 || stack.isEmpty()) {
            return;
        }
        if (user != null && isCreative(user)) {
            return;
        }
        EquipmentSlot slot = hand == net.minecraft.world.InteractionHand.OFF_HAND
                ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
        long gt6Return = 1000L * scrapStackSize;
        if (stack.getItem() instanceof GTToolItem toolItem) {
            if (isTool(stack)) {
                damageForToolClickReturn(stack, gt6Return, user, slot);
            } else if (toolItem.toolType() == GTToolType.SHOVEL
                    || toolItem.toolType() == GTToolType.SPADE
                    || toolItem.toolType() == GTToolType.UNIVERSAL_SPADE) {
                int amount = (int) Math.max(1L, Math.ceil(gt6Return * 100.0D / 10000.0D));
                hurt(stack, amount, user, slot);
            }
        } else if (isVanillaShovel(stack)) {
            hurt(stack, 1, user, slot);
        } else if (stack.isDamageableItem()) {
            int amount = (int) Math.max(1L, (gt6Return * 100L + 9999L) / 10000L);
            hurt(stack, amount, user, slot);
        }
    }

    /** GT6 machine tool-click durability cost ({@code onToolClick2} return value). */
    public static void damageForUse(ItemStack stack, int amount, @Nullable LivingEntity user) {
        damageForUse(stack, amount, user, EquipmentSlot.MAINHAND);
    }

    public static void damageForUse(ItemStack stack, int amount, @Nullable LivingEntity user, EquipmentSlot slot) {
        if (stack.getItem() instanceof PoweredToolItem electric) {
            electric.consumeInteractionEnergy(stack, Math.max(0L, amount) * 100L, user);
        } else {
            hurt(stack, amount, user, slot);
        }
    }

    /** Crafting wear comes from the item's registered tool definition, including pocket variants. */
    public static int craftDamage(ItemStack stack) {
        return isTool(stack) ? ((GTToolItem) stack.getItem()).toolType().damagePerCraft() : 0;
    }

    /** Gem tip / tool head: sole material used for combat and mining stats. */
    public static GTMaterial getHead(ItemStack stack) {
        return getHead(StackData.read(stack));
    }

    /** Reads the tool head material from an already-copied {@link StackData} root tag. */
    public static GTMaterial getHead(@Nullable CompoundTag root) {
        if (root == null || !root.contains(ROOT, net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            return GTMaterialRegistry.get("NULL");
        }
        String name = root.getCompound(ROOT).getString(KEY_HEAD);
        return name.isEmpty() ? GTMaterialRegistry.get("NULL") : GTMaterialRegistry.get(name);
    }

    /** Stick / handle material from assembly (wood rod for gem pick). */
    public static GTMaterial getHandle(ItemStack stack) {
        CompoundTag stats = stats(stack);
        if (stats == null) {
            return GTMaterialRegistry.get("NULL");
        }
        return GTMaterialRegistry.get(stats.getString(KEY_HANDLE));
    }

    public static GTMaterial getStatMaterial(ItemStack stack) {
        return getHead(stack);
    }

    /** Fixed iron pickaxe body for gem picks (cosmetic only). */
    public static GTMaterial gemPickBodyMaterial() {
        return gregtech.content.material.generated.ElementMaterials.Iron;
    }

    public static boolean isGemPick(ItemStack stack) {
        return getType(stack) == GTToolType.GEM_PICK;
    }

    public static int getMaxDurability(ItemStack stack) {
        if (!isTool(stack)) {
            return 1;
        }
        GTToolType type = ((GTToolItem) stack.getItem()).toolType();
        return computeMaxDurability(type, getStatMaterial(stack));
    }

    /**
     * GT6 formula: {@code material.mToolDurability * 100 * tool.getMaxDurabilityMultiplier()}.
     * Gem pick uses {@code 0.25} multiplier (= quarter durability of the same gem as a normal pick).
     */
    public static int computeMaxDurability(GTToolType type, GTMaterial statMaterial) {
        return gregtech.engine.machine.ManualToolRules.maximumDurability(statMaterial, type.durabilityMultiplier());
    }

    public static int getHarvestLevel(ItemStack stack) {
        GTToolType type = getType(stack);
        GTMaterial stat = getStatMaterial(stack);
        return type.baseQuality() + stat.getToolQuality();
    }

    public static float getCombatDamage(ItemStack stack) {
        GTToolType type = stack.getItem() instanceof gregtech.content.item.PocketToolItem pocket?pocket.toolType():getType(stack);
        GTMaterial stat = getStatMaterial(stack);
        return type.baseDamage() + stat.getToolQuality();
    }

    /** GT6 {@code ToolStats.getDeathMessage}: a tool-specific kill message, or {@code null} for vanilla. */
    @Nullable
    public static Component toolDeathMessage(ItemStack stack, LivingEntity victim, LivingEntity killer) {
        if (!isTool(stack)) {
            return null;
        }
        String key = getType(stack).deathMessageKey();
        return key == null ? null : Component.translatable(key, victim.getDisplayName(), killer.getDisplayName());
    }

    public static float getMiningSpeed(ItemStack stack, BlockState state) {
        if (stack.getItem() instanceof GTToolItem && isInstantHarvestTarget(state)) {
            return INSTANT_HARVEST_SPEED;
        }
        if (!canEffectiveHarvest(stack, state)) {
            return 0.0F;
        }
        GTToolType type = getType(stack);
        GTMaterial stat = getStatMaterial(stack);
        return Math.max(Float.MIN_NORMAL, type.speedMultiplier() * stat.getToolSpeed());
    }

    public static boolean canEffectiveHarvest(ItemStack stack, BlockState state) {
        var oreDecision=gregtech.content.data.OreHostHarvest.effectiveDecision(stack,state);
        if (oreDecision.isPresent())return oreDecision.get();
        if (stack.getItem() instanceof GTToolItem && isInstantHarvestTarget(state)) return true;
        if (!isUsable(stack)) {
            return false;
        }
        if (isMachineWrench(stack) && isMachineHarvestTarget(state)) return isMachineHarvestTool(stack, state);
        if (isSpecialHarvestTool(stack, state)) return true;
        return canHarvestManually(stack, state);
    }

    public static boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        var oreDecision=gregtech.content.data.OreHostHarvest.decision(stack,state);
        if (oreDecision.isPresent())return oreDecision.get();
        if (stack.getItem() instanceof GTToolItem && isInstantHarvestTarget(state)) return true;
        if (isMachineWrench(stack) && isMachineHarvestTarget(state)) return isMachineHarvestTool(stack, state);
        if (isSpecialHarvestTool(stack, state)) return true;
        return isUsable(stack) && canHarvestManually(stack, state);
    }

    private static boolean canHarvestManually(ItemStack stack, BlockState state) {
        GTToolType type = getType(stack);
        if (!type.canHarvest(state)
                && !ToolPlantHarvest.canHarvest(type, state)
                && !ManualToolHarvest.isAdditionalTarget(type, state)) {
            return false;
        }
        if (!state.requiresCorrectToolForDrops() && !isMachineHarvestTarget(state)
                && !(state.getBlock() instanceof MaterialPipeBlock) && !isMachineWrench(stack)) {
            return true;
        }
        return getHarvestLevel(stack) >= requiredHarvestLevel(state);
    }

    /** Modern equivalents of the vanilla entries in GT6's ST.instaharvest rule. */
    public static boolean isInstantHarvestTarget(BlockState state) {
        return state.getBlock() instanceof TorchBlock
                || state.getBlock() instanceof RedstoneTorchBlock
                || state.getBlock() instanceof InfestedBlock
                || state.getBlock() instanceof AbstractSkullBlock
                || state.is(Blocks.REDSTONE_WIRE)
                || state.is(Blocks.REPEATER)
                || state.is(Blocks.COMPARATOR);
    }

    public static boolean isMachineWrench(ItemStack stack) {
        return matchesTool(stack, GTToolType.WRENCH) || matchesTool(stack, GTToolType.MONKEY_WRENCH);
    }

    public static boolean isScrewdriver(ItemStack stack) {
        return matchesTool(stack, GTToolType.SCREWDRIVER);
    }

    public static boolean isMonkeyWrench(ItemStack stack) {
        return matchesTool(stack, GTToolType.MONKEY_WRENCH);
    }

    public static boolean isSoftHammer(ItemStack stack) {
        return matchesTool(stack, GTToolType.SOFT_HAMMER);
    }

    public static boolean isMagnifyingGlass(ItemStack stack) {
        return matchesTool(stack, GTToolType.MAGNIFYING_GLASS);
    }

    public static boolean isWireCutter(ItemStack stack) {
        return matchesTool(stack, GTToolType.WIRE_CUTTER);
    }

    public static boolean isMachineHarvestTarget(BlockState state) {
        return state.getBlock() instanceof gregtech.engine.machine.GTMachineBlock;
    }

    /** Dismantling-sensitive GT blocks share the same check at progress, harvest and break completion. */
    public static boolean requiresDismantlingTool(BlockState state, ItemStack stack) {
        var block = state.getBlock();
        var id = Mc.blockId(block);
        if (id == null || !id.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE)) return false;
        boolean handHarvestable = BlockHarvestPolicy.handHarvestable(block);
        if (isMachineHarvestTarget(state) || block instanceof MaterialPipeBlock) {
            return !handHarvestable || stack.getItem() instanceof GTToolItem
                    || stack.getItem() instanceof TieredItem || stack.getItem() instanceof PoweredToolItem
                    || stack.getItem() instanceof ShearsItem;
        }
        var tool = BlockHarvestPolicy.tool(state);
        return !handHarvestable
                && (tool == BlockHarvestPolicy.Tool.WRENCH || tool == BlockHarvestPolicy.Tool.CUTTER
                || isWrenchAlsoEffective(state));
    }

    public static boolean canDismantleWith(ItemStack stack, BlockState state) {
        if (isMachineWrench(stack) && isMachineHarvestTarget(state)) return isMachineHarvestTool(stack, state);
        if (stack.getItem() instanceof ShearsItem && state.getBlock() instanceof MaterialPipeBlock
                && BlockHarvestPolicy.tool(state) == BlockHarvestPolicy.Tool.SHEARS) {
            return requiredHarvestLevel(state) <= vanillaHarvestLevel(Tiers.IRON);
        }
        if (!stack.isCorrectToolForDrops(state)) return false;
        if (stack.getItem() instanceof TieredItem tiered && !(tiered instanceof PoweredToolItem)) {
            int level = vanillaHarvestLevel(tiered.getTier());
            return level < 0 || level >= requiredHarvestLevel(state);
        }
        return true;
    }

    /** GT6's redstone tool blocks and metal casings also accept wrenches. */
    public static boolean isWrenchAlsoEffective(BlockState state) {
        var block = state.getBlock();
        if (block instanceof BarsBlock || block instanceof DustFunnelBlock
                || block instanceof MoldBlock || block instanceof CrucibleFaucetBlock) return true;
        if (!(block instanceof MaterialBlockLike materialBlock)) return false;
        var prefix = materialBlock.prefix();
        return prefix == BlockMaterialPrefix.casingMachine || prefix == BlockMaterialPrefix.casingMachineDouble
                || prefix == BlockMaterialPrefix.casingMachineQuadruple || prefix == BlockMaterialPrefix.casingMachineDense;
    }

    public static boolean isMachineHarvestTool(ItemStack stack, BlockState state) {
        if (!isMachineHarvestTarget(state)) return false;
        if (stack.getItem() instanceof PoweredToolItem electric) return electric.canHarvest(stack, state);
        return wrenchReachesQuality(stack, requiredHarvestLevel(state));
    }

    /** GT6 {@code MultiItemTool#canCollectDropsDirectly}: this tool type collects block drops. */
    public static boolean canCollectDrops(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        GTToolType type = getType(stack);
        return type.canCollect() && matchesTool(stack, type);
    }

    /**
     * GT6 {@code MultiItemTool.getDigSpeed(...)}: a wrench digs at all only when usable and of at
     * least the required quality. Electric wrenches compare quality in {@code ElectricWrenchHarvest}
     * and stay on their own path.
     */
    public static boolean wrenchReachesQuality(ItemStack stack, int requiredQuality) {
        if (!isMachineWrench(stack)) return false;
        if (!isTool(stack)) return true;
        return isUsable(stack) && getHarvestLevel(stack) >= requiredQuality;
    }

    /** GT6 {@code MultiItemTool#getDigSpeed} for wrench nodes: {@code speedMultiplier * mToolSpeed}. */
    public static float getMachineHarvestSpeed(ItemStack stack) {

        if (stack.getItem() instanceof PoweredToolItem electric)
            return electric.harvestSpeed(stack);

        GTMaterial stat = getStatMaterial(stack);
        return Math.max(Float.MIN_NORMAL, getType(stack).speedMultiplier() * stat.getToolSpeed());
    }

    /**
     * GT6 {@code Behavior_Tool}: {@code units(return, 10000, 100, true)} for wrench/MTE tool clicks.
     */
    public static void damageForToolClickReturn(ItemStack stack, long gt6Return, @Nullable LivingEntity user) {
        damageForToolClickReturn(stack, gt6Return, user, EquipmentSlot.MAINHAND);
    }

    public static void damageForToolClickReturn(ItemStack stack, long gt6Return, @Nullable LivingEntity user,
                                                EquipmentSlot slot) {

        if (stack.getItem() instanceof PoweredToolItem electric) {
            if (gt6Return > 0) electric.consumeInteractionEnergy(stack,
                    gt6Return / 100 + (gt6Return % 100 == 0 ? 0 : 1), user);
            return;
        }
        if (gt6Return <= 0 || !isTool(stack) || user != null && isCreative(user)) {
            return;
        }
        int amount = gregtech.engine.machine.ManualToolRules.clickDamage(gt6Return);
        hurt(stack, amount, user, slot);
    }

    public static boolean isSpecialHarvestTool(ItemStack stack, BlockState state) {
        // GT6 GT_Tool_Wrench.isMinableBlock lists these vanilla blocks, BlockBaseBars and the
        // redstoneLight material group (the aUtil* tool blocks) for the wrench directly, in
        // addition to the block's own pickaxe/axe harvest tool.
        if (stack.getItem() instanceof PoweredToolItem electric)
            return electric.canHarvest(stack, state);

        if (isMachineWrench(stack) && (wrenchMinableVanilla(state) || isWrenchAlsoEffective(state))) {
            return wrenchReachesQuality(stack, requiredHarvestLevel(state));
        }

        if (!isUsable(stack)) return false;
        // GT6 soft hammers can harvest redstoneLight blocks despite their mining-tool classification.
        if (getType(stack) == GTToolType.SOFT_HAMMER
                && (state.is(Blocks.REDSTONE_LAMP) || state.getBlock() instanceof DustFunnelBlock)) {
            return true;
        }
        var tool = BlockHarvestPolicy.tool(state);

        var id=Mc.blockId(state.getBlock());

        if (id==null || !id.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)) return false;
        return switch (tool) {
            case SWORD -> matchesTool(stack, GTToolType.SWORD);
            case WRENCH -> wrenchReachesQuality(stack, requiredHarvestLevel(state));
            case CROWBAR -> matchesTool(stack, GTToolType.CROWBAR);
            case CUTTER -> isWireCutter(stack) && getHarvestLevel(stack) >= requiredHarvestLevel(state);
            case AXE -> state.getBlock() instanceof MaterialPipeBlock && matchesTool(stack, GTToolType.SAW)
                    && getHarvestLevel(stack) >= requiredHarvestLevel(state);
            case SHEARS -> (matchesTool(stack, GTToolType.SCISSORS) || matchesTool(stack, GTToolType.BRANCH_CUTTER))
                    && getHarvestLevel(stack) >= requiredHarvestLevel(state);
            default -> false;
        };
    }

    /** GT6 wrench-mineable vanilla blocks from {@code GT_Tool_Wrench.isMinableBlock}. */
    private static boolean wrenchMinableVanilla(BlockState state) {
        var block = state.getBlock();
        return block == net.minecraft.world.level.block.Blocks.PISTON
                || block == net.minecraft.world.level.block.Blocks.STICKY_PISTON
                || block == net.minecraft.world.level.block.Blocks.PISTON_HEAD
                || block == net.minecraft.world.level.block.Blocks.REDSTONE_LAMP
                || block == net.minecraft.world.level.block.Blocks.HOPPER
                || block == net.minecraft.world.level.block.Blocks.DISPENSER
                || block == net.minecraft.world.level.block.Blocks.DROPPER;
    }

    public static int requiredHarvestLevel(BlockState state) {
        var ore=gregtech.content.data.OreHostPhysics.params(state);
        if (ore.isPresent())return ore.get().harvest();
        if (state.getBlock() instanceof gregtech.content.block.misc.SpikeBlock)
            return gregtech.content.data.SpikeHarvestPolicy.level(state);
        int materialLevel = BlockHarvestPolicy.level(state.getBlock());
        int vanillaLevel = state.is(BlockTags.NEEDS_DIAMOND_TOOL) ? 3
                : state.is(BlockTags.NEEDS_IRON_TOOL) ? 2 : state.is(BlockTags.NEEDS_STONE_TOOL) ? 1 : 0;
        return Math.max(materialLevel, vanillaLevel);
    }

    public static int vanillaHarvestLevel(Tier tier) {
        if (!(tier instanceof Tiers vanilla)) return -1;
        return switch (vanilla) {
            case WOOD, GOLD -> 0;
            case STONE -> 1;
            case IRON -> 2;
            case DIAMOND -> 3;
            case NETHERITE -> 4;
        };
    }

    private static boolean isCreative(LivingEntity user) {
        return user instanceof Player player && player.getAbilities().instabuild;
    }

    public static void damageForBlockBreak(ItemStack stack, BlockState state, @Nullable LivingEntity user) {
        if (!isTool(stack) || user != null && isCreative(user) || isInstantHarvestTarget(state)) {
            return;
        }
        float hardness = state.getDestroySpeed(null, null);
        if (hardness <= 0.0F) {
            return;
        }
        GTToolType type = getType(stack);
        int perBreak = (stack.getItem() instanceof gregtech.content.item.PocketToolItem pocket?pocket.toolType():type).damagePerBlockBreak();
        if (state.getBlock() instanceof gregtech.engine.machine.GTMachineBlock && isMachineWrench(stack)) {
            perBreak = GTToolType.WRENCH.damagePerBlockBreak();
        }
        int amount = (int) Math.ceil(perBreak * hardness);
        hurt(stack, amount, user);
    }

    public static void damageForEntityAttack(ItemStack stack, @Nullable LivingEntity user) {
        if (!isTool(stack) || user != null && isCreative(user)) {
            return;
        }
        hurt(stack, (stack.getItem() instanceof gregtech.content.item.PocketToolItem pocket?pocket.toolType():getType(stack)).damagePerEntityAttack(), user);
    }

    private static void hurt(ItemStack stack, int amount, @Nullable LivingEntity user) {
        hurt(stack, amount, user, EquipmentSlot.MAINHAND);
    }

    private static void hurt(ItemStack stack, int amount, @Nullable LivingEntity user, EquipmentSlot slot) {
        if (amount <= 0 || stack.isEmpty()) {
            return;
        }
        int maxDamage = stack.getMaxDamage();
        if (maxDamage <= 0) {
            return;
        }
        if (user != null && isCreative(user)) {
            return;
        }
        if (stack.getItem() instanceof GTToolItem) {
            applyToolDamage(stack, amount, user, slot, maxDamage);
            return;
        }
        if (user instanceof Player player) {
            if (stack.isDamageableItem()) {
                ToolDamage.hurtAndBreak(stack, amount, player, slot);
            }
            player.getInventory().setChanged();
        } else if (user != null) {
            if (stack.isDamageableItem()) {
                ToolDamage.hurtAndBreak(stack, amount, user, slot);
            }
        } else {
            stack.setDamageValue(Math.min(maxDamage, stack.getDamageValue() + amount));
        }
    }

    /** GT tools may not pass {@link ItemStack#isDamageableItem()} — apply damage directly. */
    private static void applyToolDamage(ItemStack stack, int amount, @Nullable LivingEntity user,
                                        EquipmentSlot slot, int maxDamage) {
        int newDamage = stack.getDamageValue() + amount;
        if (newDamage >= maxDamage) {
            if (user instanceof Player player) ToolBreakFatigue.apply(player, stack);
            var brokenItem = stack.getItem();
            stack.shrink(1);
            if (user != null) {
                ToolDamage.broadcastBreak(user, brokenItem, slot);
            }
        } else {
            stack.setDamageValue(newDamage);
        }
        if (user instanceof Player player) {
            player.getInventory().setChanged();
        }
    }

    @Nullable
    public static GTMaterial defaultHandle(GTMaterial head) {
        if (head.has(MaterialProperty.WOOD)) return head;
        return gregtech.content.tool.OriginalToolMaterials.defaultHandle(head);
    }

    public static boolean isValidStick(GTMaterial material) {
        return MaterialPrefix.stick.isValidFor(material);
    }

    /** The first material whose {@code prefix} form exists and that may head the given tool. */
    @Nullable
    public static GTMaterial firstToolMaterial(@Nullable MaterialPrefix prefix, GTToolType type) {
        if (prefix == null) return null;
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!material.isValid() || !type.canUseHead(material) || !prefix.isValidFor(material)) continue;
            if (!gregtech.content.registry.GTItems.getStack(prefix, material, 1).isEmpty()) return material;
        }
        return null;
    }

    /** The first material that yields a valid handle stick, for recipe display. */
    @Nullable
    public static GTMaterial firstHandleMaterial() {
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (material.isValid() && isValidStick(material)) return material;
        }
        return null;
    }

    /**
     * A usable tool stack for recipe display and for tests: assembled from a real material, because a
     * bare {@code ItemStack} of the tool item has no {@code GT.ToolStats} and is therefore not usable.
     */
    public static ItemStack displayTool(GTToolType type) {
        GTMaterial preferred = gregtech.content.tool.OriginalToolMaterials.displayHead(type.definition());
        GTMaterial material = null;
        if (preferred != null && preferred.isValid() && type.canUseHead(preferred)) {
            MaterialPrefix prefix = type.headPrefix();
            if (prefix == null
                    || (prefix.isValidFor(preferred)
                            && gregtech.content.tool.OriginalToolMaterials.acceptsAssemblyHead(type.definition(), preferred)
                            && !gregtech.content.registry.GTItems.getStack(prefix, preferred, 1).isEmpty())) {
                material = preferred;
            }
        }
        if (material == null) {
            material = type.headPrefix() != null
                    ? firstToolMaterial(type.headPrefix(), type) : Materials.Steel;
        }
        if (material == null) material = Materials.Steel;
        GTMaterial handle = isValidStick(material) ? material : firstHandleMaterial();
        return gregtech.content.item.GTToolItem.create(type, material, handle == null ? material : handle);
    }

    private static boolean hasStats(ItemStack stack) {
        CompoundTag tag = stats(stack);
        return tag != null && tag.contains(KEY_HEAD) && tag.contains(KEY_HANDLE);
    }

    @Nullable
    private static CompoundTag stats(ItemStack stack) {
        CompoundTag root = StackData.read(stack);
        return root != null && root.contains(ROOT, net.minecraft.nbt.Tag.TAG_COMPOUND)
                ? root.getCompound(ROOT) : null;
    }
}
