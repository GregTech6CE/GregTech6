package gregtech.content.cover;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.stack.StackCompat;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/** Native cover clicks shared by GT machine, container, pipe and fallback hosts. */
public final class UtilityCoverInteraction {
    private UtilityCoverInteraction() {}
    /** Samples without draining the held item; material-container fallback is currently ID-based. */
    public static FluidAmount sample(ItemStack held) {
        // A display item samples read-only at a fixed amount; its creative payload is unbounded.
        if (held.getItem() instanceof gregtech.content.item.FluidDisplayItemLike) {
            var display = gregtech.engine.fluid.FluidDisplayBinding.resolveCurrent(held);
            if (display.isEmpty()) return FluidAmount.EMPTY;
            return FluidCompat.fromNative(display).withAmount(1000);
        }
        var container = StackCompat.gtFluidHandler(held);
        if (container != null) {
            var fluid = container.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.SIMULATE);
            if (!fluid.isEmpty()) return fluid;
        }
        if (held.getItem() instanceof gregtech.content.item.BottleItem bottle && bottle.fluid() != null)
            return FluidAmount.of(bottle.fluid(), 250);
        if (held.getItem() instanceof net.minecraft.world.item.BucketItem bucket)
            return FluidAmount.of(FluidCompat.bucketFluid(bucket), 1000);
        // These registered GT containers encode their fluid identity in the item catalog, not NBT.
        var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem());
        if (key.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)) {
            for (String prefix : new String[] {"bottle_", "capsule_", "cell_", "bucket_"})
                if (key.getPath().startsWith(prefix)) {
                    var name = key.getPath().substring(prefix.length());
                    var fluid = net.minecraft.core.registries.BuiltInRegistries.FLUID.get(
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("gt6ce", name));
                    if (fluid != net.minecraft.world.level.material.Fluids.EMPTY) return FluidAmount.of(fluid, 1000);
                }
        }
        return FluidAmount.EMPTY;
    }

    public static InteractionResult use(PanelCoverHost host, Player player, InteractionHand hand, BlockHitResult hit) {
        var owner = host.coverOwner();
        var level = owner.getLevel();
        if (level == null) return InteractionResult.PASS;
        var held = player.getItemInHand(hand);
        var side = hit.getDirection();
        var installed = host.getCover(side);
        var id = CoverItems.behavior(installed);
        if (!player.mayBuild() || !level.mayInteract(player, owner.getBlockPos())) return InteractionResult.FAIL;
        // Crowbar removal belongs to the panel/cover path that runs after this one.
        if (GTToolHelper.matchesTool(held, GTToolType.CROWBAR)) return InteractionResult.PASS;
        if (CoverPlacement.placing(player)
                && installed.isEmpty()
                && CoverItems.isCover(held)
                && gregtech.content.logistics.LogisticsCoverType.of(held) == null) {
            if (!CoverAdmission.allowCover(owner, side, held)) return InteractionResult.PASS;
            if (!level.isClientSide && host.attachCover(side, held) && !player.getAbilities().instabuild)
                held.shrink(1);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (id == null) return InteractionResult.PASS;
        if (GTToolHelper.matchesTool(held, GTToolType.CHISEL)
                && (CoverUtilityBehaviors.designCount(id) > 0
                        || installed.getItem() instanceof gregtech.engine.material.MaterialFormItem)) {
            if (!level.isClientSide) {
                CoverUtilityBehaviors.cycleDesign(
                        installed,
                        installed.getItem() instanceof gregtech.engine.material.MaterialFormItem material
                                ? MaterialCoverRules.designCount(
                                        material.getPrefix().getName(),
                                        material.getMaterial().getName())
                                : CoverUtilityBehaviors.designCount(id));
                host.panels().changed();
                GTToolHelper.damageForUse(held, 1, player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        boolean item = CoverUtilityBehaviors.FILTER_ITEM.equals(id) || CoverUtilityBehaviors.RETRIEVER_ITEM.equals(id),
                fluid = CoverUtilityBehaviors.FILTER_FLUID.equals(id);
        if (item || fluid) {
            CoverUtilityBehaviors.FilterAction action = null;
            if (GTToolHelper.matchesTool(held, GTToolType.SOFT_HAMMER)) {
                action = CoverUtilityBehaviors.FilterAction.CLEAR;
            } else if (GTToolHelper.isScrewdriver(held)) {
                action = CoverUtilityBehaviors.FilterAction.TOGGLE_MODE;
            }
            if (action != null) {
                if (!level.isClientSide) {
                    action.apply(installed);
                    host.panels().changed();
                    GTToolHelper.damageForUse(held, 1, player);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            // 两节点统一调 3 参：1.20 经 CoverUtilityBehaviors 的 provider 适配器忽略 lookup。
            // The magnifying glass belongs to the panel path, which still has to describe the cover.
            if (GTToolHelper.isMagnifyingGlass(held)) return InteractionResult.PASS;
            if (!host.consumesTool(held)) {
                if (item && held.getItem() instanceof gregtech.content.item.FluidDisplayItemLike)
                    return InteractionResult.PASS;
                if (!level.isClientSide) {
                    boolean changed = item
                            ? CoverUtilityBehaviors.setItemFilter(installed, held, level.registryAccess())
                            : CoverUtilityBehaviors.setFluidFilter(installed, sample(held), level.registryAccess());
                    if (changed) host.panels().changed();
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        if (CoverUtilityBehaviors.CRAFTING_TABLE.equals(id) && !host.consumesTool(held)) {
            if (!level.isClientSide)
                CoverUtilityBehaviors.clickCraftingCover(
                        player, (net.minecraft.server.level.ServerLevel) level, owner.getBlockPos());
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }
}
