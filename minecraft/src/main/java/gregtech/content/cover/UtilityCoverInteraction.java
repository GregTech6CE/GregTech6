package gregtech.content.cover;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.tool.ToolDamage;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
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
        if (held.isEmpty()) return FluidAmount.EMPTY;
        // A pre-filled creative fluid tank samples read-only at a fixed 1000 mB amount.
        if (gregtech.engine.fluid.CreativeFluidTankData.hasFluid(held)) {
            var creative = gregtech.engine.fluid.CreativeFluidTankData.readCurrent(held);
            if (creative.isEmpty()) return FluidAmount.EMPTY;
            return creative.withAmount(1000);
        }
        var container = StackCompat.fluidHandler(held);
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

    /** A sample can be accepted even when it matches the stored template. Never drain the carrier. */
    public record FilterSample(ItemStack item, FluidAmount fluid) {
        public static FilterSample from(ItemStack cover, ItemStack held, boolean fluid) {
            if (held.isEmpty()) return null;
            if (fluid) {
                var amount = sample(held);
                return amount.isEmpty() ? null : new FilterSample(ItemStack.EMPTY, amount);
            }
            return CoverUtilityBehaviors.acceptsItemSample(cover, held) ? new FilterSample(held, FluidAmount.EMPTY) : null;
        }
    }

    static FilterSample filterSample(ItemStack installed, ItemStack held) {
        if (!CoverUtilityBehaviors.isFilterCover(installed)) return null;
        return FilterSample.from(installed, held, CoverUtilityBehaviors.FILTER_FLUID.equals(CoverItems.behavior(installed)));
    }

    static CoverUtilityBehaviors.FilterAction filterAction(ItemStack installed, ItemStack held) {
        if (!CoverUtilityBehaviors.isFilterCover(installed)) return null;
        if (GTToolHelper.isSoftHammer(held)) return CoverUtilityBehaviors.FilterAction.CLEAR;
        return GTToolHelper.isScrewdriver(held) ? CoverUtilityBehaviors.FilterAction.TOGGLE_MODE : null;
    }

    public static InteractionResult use(PanelCoverHost host, Player player, InteractionHand hand, BlockHitResult hit) {
        var owner = host.coverOwner();
        var level = owner.getLevel();
        if (level == null) return InteractionResult.PASS;
        var held = player.getItemInHand(hand);
        var side = hit.getDirection();
        var installed = CoverAdmission.activeCover(host, side);
        var id = CoverItems.behavior(installed);
        if (!player.mayBuild() || !level.mayInteract(player, owner.getBlockPos())) return InteractionResult.FAIL;
        // Crowbar removal belongs to the panel/cover path that runs after this one.
        if (GTToolHelper.matchesTool(held, GTToolType.CROWBAR)) return InteractionResult.PASS;
        if (CoverPlacement.placing(player)
                && installed.isEmpty()
                && CoverItems.isCover(held)
                && gregtech.content.logistics.LogisticsCoverType.of(held) == null) {
            if (!CoverAdmission.allowCover(owner, side, held)) return InteractionResult.PASS;
            if (!CoverPlacement.canPlace(host, side, held)) return InteractionResult.FAIL;
            if (!level.isClientSide && host.attachCover(side, held) && !player.getAbilities().instabuild)
                held.shrink(1);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (id == null) return InteractionResult.PASS;
        var material = CoverItems.materialPlate(installed);
        if (GTToolHelper.matchesTool(held, GTToolType.CHISEL)
                && (CoverUtilityBehaviors.designCount(id) > 0 || material != null)) {
            if (!level.isClientSide) {
                CoverUtilityBehaviors.cycleDesign(
                        installed,
                        material != null
                                ? MaterialCoverRules.designCount(
                                        material.name(), material.material().getName())
                                : CoverUtilityBehaviors.designCount(id));
                host.panels().changed();
                GTToolHelper.damageForUse(held, 1, player, ToolDamage.slot(hand));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (CoverUtilityBehaviors.isFilterCover(installed)) {
            var action = filterAction(installed, held);
            if (action != null) {
                if (!level.isClientSide) {
                    action.apply(installed);
                    host.panels().changed();
                    if (host instanceof PipeCoverHost pipe) pipe.wakeAfterFilterChange();
                    GTToolHelper.damageForUse(held, 1, player, ToolDamage.slot(hand));
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            // The magnifying glass belongs to the panel path, which still has to describe the cover.
            if (GTToolHelper.isMagnifyingGlass(held)) return InteractionResult.PASS;
            if (host.consumesTool(held)) return InteractionResult.PASS;
            var sample = filterSample(installed, held);
            if (sample == null) return InteractionResult.PASS;
            if (!level.isClientSide) {
                boolean changed = sample.item().isEmpty()
                        ? CoverUtilityBehaviors.setFluidFilter(installed, sample.fluid(), level.registryAccess())
                        : CoverUtilityBehaviors.setItemFilter(installed, sample.item(), level.registryAccess());
                if (changed) {
                    host.panels().changed();
                    if (host instanceof PipeCoverHost pipe) pipe.wakeAfterFilterChange();
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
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
