package gregtech.content.item;

import gregtech.GregTechConfig.Rule;
import gregtech.api.material.MaterialProperty;
import gregtech.content.block.MaterialBlockLike;
import gregtech.engine.material.MaterialFormItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Presentation only: never removes a registered item, recipe, or obtainable stack. */
public final class CatalogVisibility {
    private CatalogVisibility() {}

    public static boolean visible(ItemStack stack) {
        if (stack.isEmpty()) return true;
        var item = stack.getItem();
        var id = BuiltInRegistries.ITEM.getKey(item);
        if (gregtech.engine.material.MaterialUnification.hiddenDuplicate(stack)) return false;
        if (id.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)
                && (id.getPath().startsWith("sapling_small_") || id.getPath().startsWith("sapling_large_")))
            return false;
        // Original MicroBlocks controls third-party microblocks/facades, not GT slabs.
        if (!Rule.MICROBLOCKS.enabled()
                && java.util.Set.of(
                                "forgemultipart:microblock",
                                "extrautils:microblocks",
                                "extrautils2:microblocks",
                                "appliedenergistics2:facade",
                                "ae2:facade")
                        .contains(id.toString())) return false;
        if (item instanceof gregtech.content.block.misc.LegacyConstructionBlockItem) return false;
        if (item instanceof MaterialFormItem form) {
            if (!Rule.HIDDEN_MATERIALS.enabled() && form.getMaterial().has(MaterialProperty.HIDDEN)) return false;
            if (!Rule.HIDDEN_PREFIXES.enabled() && form.getPrefix().isHiddenFromCreative()) return false;
        }
        if (item instanceof BlockItem block && block.getBlock() instanceof MaterialBlockLike form) {
            if (!Rule.HIDDEN_MATERIALS.enabled() && form.material().has(MaterialProperty.HIDDEN)) return false;
            // Keep normal stone ores, as original PrefixBlockItem does.
            if (!Rule.ORE_BLOCKS.enabled()
                    && form.prefix().getName().startsWith("ore")
                    && !form.prefix().getName().equals("ore")) return false;
        }
        // Host variants follow the original OreBlocks rule, except the four loose-sediment hosts:
        // they are a distinct obtainable item with their own DUST_ORE sifting row, so they stay
        // listed even when the other rock backgrounds are hidden.
        if (!Rule.ORE_BLOCKS.enabled()
                && item instanceof BlockItem block
                && block.getBlock() instanceof gregtech.content.block.OreBlock) {
            var host = gregtech.content.block.OreBlock.stoneOfStack(stack);
            if (gregtech.content.block.OreBlock.isBrokenStack(stack)
                    || host != gregtech.content.block.OreHostStone.STONE && !host.isSediment()) return false;
        }
        if (!id.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)) return true;
        // A used roll without its gt.remaining counter is the empty roll the original consumes on its
        // first use; listing it would offer a roll that cannot stack or be repacked.
        if (gregtech.content.item.behavior.BehaviorDuctTape.isUsedItemPath(id.getPath())
                && !gregtech.content.item.behavior.BehaviorDuctTape.hasUses(stack)) return false;
        // GT6 marks every used spray can TD.Creative.HIDDEN; a bare used can cannot stack with a
        // real one, and the full can is the catalog entry that matters.
        if (isUsedSprayCan(id.getPath())) return false;
        // The generic carrier is a bare shell: only a payload-carrying stack (e.g. creative water) is listed.
        if (id.getPath().equals("fluid_display") && !gregtech.engine.fluid.FluidDisplayBinding.hasPayload(stack))
            return false;
        if (!Rule.BUMBLEBEES.enabled() && gregtech.content.bumble.BumbleBeeType.speciesOf(stack) != null) return false;
        if (item instanceof FluidDisplayItemLike fluid)
            return !Rule.FLUID_DISPLAY.enabled()
                    && (Rule.HIDDEN_ITEMS.enabled() || !fluid.fluidEntry().isHidden());
        if (!Rule.HIDDEN_ITEMS.enabled()) {
            if (item instanceof CannedFoodItem can && can.spec().hidden()) return false;
            if (item instanceof ColoredBookItem book && book.variant().hidden()) return false;
        }
        return true;
    }

    /** The used halves of the four GT6 spray families and the sixteen paint sprays. */
    private static boolean isUsedSprayCan(String path) {
        return switch (path) {
            case "hardening_spray_2", "paint_removal_spray_2", "c_foam_removal_spray_2", "fire_extinguisher_co2_2" ->
                true;
            default -> path.startsWith("spray_paint_") && path.endsWith("_2");
        };
    }
}
