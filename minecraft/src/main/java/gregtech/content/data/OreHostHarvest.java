package gregtech.content.data;

import gregtech.bridge.stack.StackCompat;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;

/** Only known native tool contracts. Unknown addon tiers/tool components retain their previous path. */
public final class OreHostHarvest {
    private OreHostHarvest() {}

    private record ToolRule(String tool, int harvest, boolean requiresToolForDrops) {}

    private static Optional<ToolRule> rule(BlockState state) {
        var source = OreHostPhysics.params(state);
        if (source.isPresent()) {
            var p = source.get();
            return Optional.of(new ToolRule(p.tool(), p.harvest(), p.requiresToolForDrops()));
        }
        // A loose host determines the tool, even when special material physics are outside
        // the source table. Keep that state's existing drop requirement and harvest tier.
        if (state.getBlock() instanceof gregtech.content.block.OreBlock
                && gregtech.content.block.OreBlock.stoneOf(state).isSediment()) {
            boolean required = state.requiresCorrectToolForDrops();
            return Optional.of(
                    new ToolRule("SHOVEL", required ? GTToolHelper.requiredHarvestLevel(state) : 0, required));
        }
        return Optional.empty();
    }

    private static boolean category(String tool, Item item) {
        return tool.equals("PICKAXE")
                ? item instanceof PickaxeItem
                : tool.equals("SHOVEL") && item instanceof ShovelItem;
    }

    private static boolean vanilla(ItemStack stack) {
        if (!(stack.getItem() instanceof TieredItem tool)
                || !(tool.getTier() instanceof Tiers)
                || !BuiltInRegistries.ITEM
                        .getKey(stack.getItem())
                        .getNamespace()
                        .equals("minecraft")) return false;
        if (StackCompat.hasCustomToolData(stack)) return false;
        return true;
    }

    public static Optional<Boolean> decision(ItemStack stack, BlockState state) {
        var params = rule(state);
        if (params.isEmpty()) return Optional.empty();
        if (gregtech.content.tool.ElectricJackHammerHarvest.rejectsBreak(stack, state)) {
            return Optional.of(false);
        }
        // Source Forge canHarvestBlock checks the block material before any held-item class/tier/power.
        // This is drop permission, NOT effective mining speed; custom tool speed remains untouched.
        if (!params.get().requiresToolForDrops()) return Optional.of(true);
        return effectiveDecision(stack, state);
    }

    public static Optional<Boolean> effectiveDecision(ItemStack stack, BlockState state) {
        var params = rule(state);
        if (params.isEmpty()) return Optional.empty();
        var p = params.get();
        if (stack.isEmpty()) return Optional.of(false);
        if (stack.getItem() instanceof ElectricToolItem electric) {
            if (electric.isPowerUnitItem()) return Optional.of(false);
            if (!electric.hasNativeHarvestRules()) return Optional.empty();
            boolean tool = electric.isMiningDrill()
                            && (p.tool().equals("PICKAXE") || p.tool().equals("SHOVEL"))
                    || electric.isJackHammer()
                            && !electric.isJackHammerNoOresMode(stack)
                            && p.tool().equals("PICKAXE");
            return Optional.of(
                    tool && electric.isPoweredUsable(stack) && electric.harvestQuality(stack) >= p.harvest());
        }
        if (stack.getItem() instanceof GTToolItem) {
            if (stack.getItem().getClass() != GTToolItem.class
                    && stack.getItem().getClass() != gregtech.content.item.PocketToolItem.class)
                return Optional.empty();
            if (!BuiltInRegistries.ITEM
                    .getKey(stack.getItem())
                    .getNamespace()
                    .equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)) return Optional.empty();
            var type = GTToolHelper.getType(stack);
            var tag = type.harvestTag();
            boolean tool = p.tool().equals("PICKAXE")
                    ? BlockTags.MINEABLE_WITH_PICKAXE.equals(tag)
                    : type == GTToolType.SPADE ? type.canHarvest(state) : BlockTags.MINEABLE_WITH_SHOVEL.equals(tag);
            return Optional.of(
                    tool && GTToolHelper.isUsable(stack) && GTToolHelper.getHarvestLevel(stack) >= p.harvest());
        }
        if (vanilla(stack))
            return Optional.of(category(p.tool(), stack.getItem())
                    && GTToolHelper.vanillaHarvestLevel(((TieredItem) stack.getItem()).getTier()) >= p.harvest());
        return Optional.empty();
    }

    public static Optional<Float> vanillaSpeed(ItemStack stack, BlockState state) {
        var p = rule(state);
        if (p.isEmpty() || !vanilla(stack)) return Optional.empty();
        return Optional.of(
                category(p.get().tool(), stack.getItem())
                        ? ((TieredItem) stack.getItem()).getTier().getSpeed()
                        : 1F);
    }
}
