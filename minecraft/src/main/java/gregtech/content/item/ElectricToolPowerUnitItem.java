package gregtech.content.item;

import gregtech.api.energy.GTVoltageTiers;
import gregtech.api.material.GTMaterial;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.GTToolHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Shared LV/MV/HV modular electric tool power unit carrying an optional EU battery before a
 * mining drill, chainsaw, or wrench head is installed.
 */
public final class ElectricToolPowerUnitItem extends ElectricToolItem {

    public ElectricToolPowerUnitItem(int tier, Properties properties) {
        super("Power Unit", Tiers.IRON, GTVoltageTiers.tierVoltage(tier) * 1000L, tier, 0L, properties);
    }

    @Override
    public boolean isPowerUnitItem() {
        return true;
    }

    @Override
    public boolean hasHead(ItemStack stack) {
        return false;
    }

    @Override
    public ItemStack installHead(ItemStack stack, GTMaterial material) {
        throw new UnsupportedOperationException(
                "Power units cannot hold a head directly; assemble into a concrete electric tool.");
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        return GTToolHelper.isInstantHarvestTarget(state) ? GTToolHelper.INSTANT_HARVEST_SPEED : 0.0F;
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return GTToolHelper.isInstantHarvestTarget(state);
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity user) {
        return true;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return InteractionResult.PASS;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        return true;
    }

    @Override
    public int tint(ItemStack stack, int layer) {
        if (layer == 0) {
            return GTMaterialRegistry.get(handleMaterialName()).getColor();
        }
        return 0xFFFFFF;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.gt6ce.electric_tool.empty", super.getName(stack));
    }
}
