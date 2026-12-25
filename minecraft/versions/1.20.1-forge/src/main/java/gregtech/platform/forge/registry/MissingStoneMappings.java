package gregtech.platform.forge.registry;

import gregtech.content.block.stone.RetiredStoneIds;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.MissingMappingsEvent;

/** Preserve old worlds and inventories without keeping the removed stone registrations. */
@Mod.EventBusSubscriber(modid = gregtech.engine.mod.GregTechIdentity.MOD_ID)
public final class MissingStoneMappings {
    private static final Map<String, String> BLOCK_TARGETS = RetiredStoneIds.blockTargets();

    private MissingStoneMappings() {}

    @SubscribeEvent
    public static void remap(MissingMappingsEvent event) {
        for (var mapping : event.getMappings(Registries.BLOCK, "gt6ce")) {
            String path = mapping.getKey().getPath();
            String vanillaTarget = BLOCK_TARGETS.get(path);
            if (vanillaTarget != null) {
                var targetId = new ResourceLocation("minecraft", vanillaTarget);
                mapping.remap(
                        BuiltInRegistries.BLOCK.containsKey(targetId)
                                ? BuiltInRegistries.BLOCK.get(targetId)
                                : Blocks.STONE);
            } else if (!RetiredStoneIds.materialPath(path).equals(path)) {
                var id = new ResourceLocation("gt6ce", RetiredStoneIds.materialPath(path));
                mapping.remap(BuiltInRegistries.BLOCK.containsKey(id) ? BuiltInRegistries.BLOCK.get(id) : Blocks.STONE);
            }
        }
        for (var mapping : event.getMappings(Registries.ITEM, "gt6ce")) {
            String path = mapping.getKey().getPath();
            String vanillaTarget = BLOCK_TARGETS.get(path);
            if (vanillaTarget != null) {
                var targetId = new ResourceLocation("minecraft", vanillaTarget);
                mapping.remap(
                        BuiltInRegistries.ITEM.containsKey(targetId)
                                ? BuiltInRegistries.ITEM.get(targetId)
                                : Items.STONE);
            } else if (!RetiredStoneIds.materialPath(path).equals(path)) {
                var id = new ResourceLocation("gt6ce", RetiredStoneIds.materialPath(path));
                mapping.remap(BuiltInRegistries.ITEM.get(
                        BuiltInRegistries.ITEM.containsKey(id) ? id : new ResourceLocation("gt6ce", "rock_gt_stone")));
            }
        }
    }
}
