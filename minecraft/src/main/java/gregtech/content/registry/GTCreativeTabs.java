package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.bootstrap.registration.OriginCreativeContents;
import gregtech.bridge.registry.DeferredRegistry;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class GTCreativeTabs {
    public static final DeferredRegistry<CreativeModeTab> TABS =
            DeferredRegistry.create(Registries.CREATIVE_MODE_TAB, REGISTRY_NAMESPACE);

    private static final Map<MaterialPrefix, ResourceKey<CreativeModeTab>> BY_PREFIX = new HashMap<>();
    private static final Map<BlockMaterialPrefix, ResourceKey<CreativeModeTab>> BY_BLOCK_PREFIX = new HashMap<>();
    private static boolean registered = false;

    private static final Map<String, ResourceKey<CreativeModeTab>> SOURCE_PAGES = new LinkedHashMap<>();

    private static ResourceKey<CreativeModeTab> registerFamily(String family) {
        if (!gregtech.content.creative.CreativeTabCatalog.FAMILIES.contains(family)) return null;
        if (SOURCE_PAGES.isEmpty())
            for (String id : gregtech.content.creative.CreativeTabCatalog.FAMILIES)
                SOURCE_PAGES.put(
                        id,
                        TABS.register(
                                        id,
                                        () -> CreativeModeTab.builder()
                                                .title(Component.translatable(
                                                        gregtech.content.creative.CreativeTabCatalog.title(id)))
                                                .withSearchBar()
                                                .icon(() -> OriginCreativeContents.icon(id))
                                                .displayItems((params, output) -> {})
                                                .build())
                                .key());
        return SOURCE_PAGES.get(family);
    }

    private GTCreativeTabs() {}

    /** Call once before {@code TABS.register(IEventBus)}. */
    public static void registerTabs() {
        if (registered) return;
        registered = true;
        for (MaterialPrefix prefix : PrefixRegistry.all()) {
            // A hidden prefix gets no tab; an empty tab leaves a visible gap in Forge 1.20.1's tab bar.
            if (prefix.isHiddenFromCreative() || !GTItems.hasBoundItems(prefix)) continue;
            MaterialPrefix bound = prefix;
            ResourceKey<CreativeModeTab> tab = TABS.register(
                            prefix.getRegistryName(),
                            () -> CreativeModeTab.builder()
                                    .title(tabTitle(bound))
                                    .withSearchBar()
                                    .icon(() -> iconFor(bound))
                                    .displayItems((params, output) -> {})
                                    .build())
                    .key();
            BY_PREFIX.put(prefix, tab);
        }

        // Register the family pages before the block-prefix tabs so the tab order matches the source catalog.
        registerFamily("tools");

        for (BlockMaterialPrefix prefix : BlockPrefixRegistry.all()) {
            if (!GTBlocks.hasBoundBlocks(prefix)) continue;
            BlockMaterialPrefix bound = prefix;
            ResourceKey<CreativeModeTab> tab = TABS.register(
                            "block_" + bound.getRegistryName(),
                            () -> CreativeModeTab.builder()
                                    .title(blockTabTitle(bound))
                                    .withSearchBar()
                                    .icon(() -> blockIconFor(bound))
                                    .displayItems((params, output) -> {})
                                    .build())
                    .key();
            BY_BLOCK_PREFIX.put(prefix, tab);
        }

        for (String family : gregtech.content.creative.CreativeTabCatalog.FAMILIES) registerFamily(family);
    }

    public static ResourceKey<CreativeModeTab> keyFor(MaterialPrefix prefix) {
        return BY_PREFIX.get(prefix);
    }

    public static ResourceKey<CreativeModeTab> keyFor(BlockMaterialPrefix prefix) {
        return BY_BLOCK_PREFIX.get(prefix);
    }

    private static ItemStack blockIconFor(BlockMaterialPrefix prefix) {
        if (prefix == BlockMaterialPrefix.ore || prefix == BlockMaterialPrefix.oreSmall) {
            return GTBlocks.getStack(prefix, gregtech.content.material.Materials.Zinc);
        }
        ItemStack icon = GTCreativeTabIcons.stackFor(prefix);
        return icon.isEmpty() ? new ItemStack(Items.IRON_BLOCK) : icon;
    }

    private static Component blockTabTitle(BlockMaterialPrefix prefix) {
        String key = "itemGroup.gt6ce." + prefix.getRegistryName();
        return prefix.isAddon()
                ? Component.translatableWithFallback(key, prefix.getDisplayName())
                : Component.translatable(key);
    }

    private static Component tabTitle(MaterialPrefix prefix) {
        String key = "itemGroup.gt6ce." + prefix.getRegistryName();
        return prefix.isAddon()
                ? Component.translatableWithFallback(key, prefix.getDisplayName())
                : Component.translatable(key);
    }

    private static ItemStack iconFor(MaterialPrefix prefix) {
        ItemStack icon = GTCreativeTabIcons.stackFor(prefix);
        return icon.isEmpty() ? new ItemStack(Items.IRON_INGOT) : icon;
    }
}
