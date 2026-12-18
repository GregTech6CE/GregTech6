package gregtech.bootstrap.registration;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.CatalogVisibility;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTCreativeTabs;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

public final class CreativeTabBootstrap {
    private CreativeTabBootstrap() {}

    public static void populateTabs(
            ResourceKey<CreativeModeTab> tabKey,
            @Nullable HolderLookup.Provider lookup,
            Consumer<ItemStack> accept) {
        if (!tabKey.location().getNamespace().equals(REGISTRY_NAMESPACE)) return;
        for (var prefix : PrefixRegistry.all()) {
            var key = GTCreativeTabs.keyFor(prefix);
            if (key != null && key.equals(tabKey)) {
                populatePrefix(accept, prefix);
                return;
            }
        }
        for (var prefix : BlockPrefixRegistry.all()) {
            var key = GTCreativeTabs.keyFor(prefix);
            if (key != null && key.equals(tabKey)) {
                populateBlockPrefix(accept, prefix);
                return;
            }
        }
        var page = OriginCreativeContents.contents(tabKey.location().getPath());
        // The cached page can predate a usable registry lookup, so the fluids tab resolves its water
        // entry against the event's own lookup instead of losing it.
        if ("fluids".equals(tabKey.location().getPath())
                && (page.isEmpty()
                        || !gregtech.engine.fluid.FluidDisplayBinding.hasPayload(page.iterator().next()))) {
            var water = waterDisplay(lookup);
            if (!water.isEmpty()) accept.accept(water.copyWithCount(1));
        }
        for (var stack : page) accept.accept(stack.copyWithCount(1));
    }

    /** Water carrier resolved against the tab event's own registry lookup. */
    private static ItemStack waterDisplay(@Nullable HolderLookup.Provider lookup) {
        return gregtech.engine.fluid.FluidDisplayBinding.display(new FluidStack(Fluids.WATER, 1000), lookup);
    }

    private static void populatePrefix(Consumer<ItemStack> accept, MaterialPrefix prefix) {
        if (prefix.isHiddenFromCreative() && !gregtech.GregTechConfig.Rule.HIDDEN_PREFIXES.enabled()) return;
        for (var binding : GTItems.creativeEntries(prefix)) {
            GTMaterial material = binding.material();
            if ((material.has(MaterialProperty.HIDDEN)
                            && !gregtech.GregTechConfig.Rule.HIDDEN_MATERIALS.enabled())
                    || material.resolve() != material
                    || (!prefix.isValidFor(material)
                            && !gregtech.engine.addon.AddonMaterials.explicitPlateOrFoil(prefix, material))) continue;
            if (binding.item().isBound()) {
                var stack = new ItemStack(binding.item().get(), 1);
                if (CatalogVisibility.visible(stack)) accept.accept(stack);
            }
        }
    }

    private static void populateBlockPrefix(Consumer<ItemStack> accept, BlockMaterialPrefix prefix) {
        for (GTMaterial material : GTMaterialRegistry.sortedMaterials()) {
            if ((material.has(MaterialProperty.HIDDEN)
                    && !gregtech.GregTechConfig.Rule.HIDDEN_MATERIALS.enabled())) continue;
            if (material.resolve() != material) continue;
            if (!prefix.isValidFor(material)) continue;
            ItemStack stack = GTBlocks.getCreativeStack(prefix, material);
            if (stack.isEmpty() || !CatalogVisibility.visible(stack)) continue;
            accept.accept(stack);
            if (prefix == BlockMaterialPrefix.ore) acceptSedimentVariants(accept, stack);
        }
    }

    /** The four DUST_ORE hosts share the one ore block, so their obtainable stacks are listed explicitly. */
    private static void acceptSedimentVariants(Consumer<ItemStack> accept, ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem block) || !(block.getBlock() instanceof OreBlock ore)) return;
        for (OreHostStone host : OreHostStone.values()) {
            if (!host.isSediment()) continue;
            ItemStack variant = OreBlock.withStone(stack.copy(), ore.stateFor(host));
            if (CatalogVisibility.visible(variant)) accept.accept(variant);
        }
    }
}
