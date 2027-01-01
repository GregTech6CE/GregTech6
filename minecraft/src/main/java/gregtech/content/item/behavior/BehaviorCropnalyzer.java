/*
 * Adapted from Gregorius Techneticies' Behavior_Cropnalyzer (2019), LGPL-3.0-or-later.
 */
package gregtech.content.item.behavior;

import gregtech.content.tool.OriginalCropScan;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

/** Native world boundary for the optional crop-analysis contract. */
public final class BehaviorCropnalyzer {
    private BehaviorCropnalyzer() {}

    public static boolean supports(Level level, BlockPos pos) {
        return OriginalCropScan.supports(level.getBlockEntity(pos));
    }

    public static long scan(Level level, BlockPos pos, List<Component> lines) {
        var result = OriginalCropScan.scan(level.getBlockEntity(pos));
        if (!result.present()) return 0L;
        var data = result.data();
        lines.add(Component.translatable("message.gt6ce.crop_scan.coords", pos.getX(), pos.getY(), pos.getZ()));
        lines.add(Component.translatable(
                "message.gt6ce.crop_scan.type",
                Component.translatable(data.name()),
                data.growth(),
                data.gain(),
                data.resistance()));
        lines.add(Component.translatable(
                "message.gt6ce.crop_scan.plant", data.fertilizer(), data.water(), data.weedEx()));
        lines.add(Component.translatable(
                "message.gt6ce.crop_scan.environment", data.nutrients(), data.humidity(), data.airQuality()));
        lines.add(
                data.attributes().isEmpty()
                        ? Component.translatable("message.gt6ce.crop_scan.attributes_none")
                        : Component.translatable(
                                "message.gt6ce.crop_scan.attributes", String.join(", ", data.attributes())));
        lines.add(Component.translatable("message.gt6ce.crop_scan.discovered_by", data.discoveredBy()));
        return result.cost();
    }
}
