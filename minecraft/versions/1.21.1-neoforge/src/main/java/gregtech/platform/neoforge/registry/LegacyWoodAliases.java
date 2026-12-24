package gregtech.platform.neoforge.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.content.block.wood.LegacyWoodIds;
import gregtech.content.block.wood.WoodSpecies;
import gregtech.engine.mod.GregTechIdentity;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Preserve saved pre-rename wood block and item IDs on 1.21.1 worlds via registry aliases. */
@EventBusSubscriber(modid = GregTechIdentity.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class LegacyWoodAliases {
    private LegacyWoodAliases() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void register(RegisterEvent event) {
        if (!event.getRegistryKey().equals(Registries.BLOCK)
                && !event.getRegistryKey().equals(Registries.ITEM)) {
            return;
        }
        LegacyWoodIds.BLUE_MAHOE.forEach((from, to) -> alias(event, from, to));
        for (WoodSpecies sp : WoodSpecies.values()) {
            alias(event, "beam_" + sp.id(), "stripped_log_" + sp.id());
        }
        alias(event, "beam_oak", "minecraft:stripped_oak_log");
        alias(event, "beam_spruce", "minecraft:stripped_spruce_log");
        alias(event, "beam_birch", "minecraft:stripped_birch_log");
        alias(event, "beam_jungle", "minecraft:stripped_jungle_log");
        alias(event, "beam_acacia", "minecraft:stripped_acacia_log");
        alias(event, "beam_darkoak", "minecraft:stripped_dark_oak_log");
    }

    private static void alias(RegisterEvent event, String from, String to) {
        ResourceLocation fromId = ResourceLocation.fromNamespaceAndPath(REGISTRY_NAMESPACE, from);
        ResourceLocation toId = ResourceLocation.parse(to.indexOf(':') >= 0 ? to : REGISTRY_NAMESPACE + ":" + to);
        event.getRegistry().addAlias(fromId, toId);
    }
}
