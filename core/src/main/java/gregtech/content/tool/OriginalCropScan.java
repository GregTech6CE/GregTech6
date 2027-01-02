/*
 * Adapted from Gregorius Techneticies' Behavior_Cropnalyzer (2019), LGPL-3.0-or-later.
 */
package gregtech.content.tool;

import gregtech.api.crop.CropScanSource;
import gregtech.api.crop.CropScanSource.CropScanData;
import gregtech.engine.tool.ScannerEnergyRules;

/** Shared crop-analysis contract for the scanner. */
public final class OriginalCropScan {
    private OriginalCropScan() {}

    public record Result(long cost, CropScanData data) {
        public static final Result NONE = new Result(0, null);

        public boolean present() {
            return data != null;
        }
    }

    public static boolean supports(Object tile) {
        return tile instanceof CropScanSource;
    }

    /** Source scan-level promotion precedes payment, including when the scanner lacks charge. */
    public static Result scan(Object tile) {
        if (!(tile instanceof CropScanSource source)) return Result.NONE;
        CropScanData data = source.cropScanData();
        if (data == null) return Result.NONE;
        if (data.scanLevel() < 4) source.setCropScanLevel(4);
        long cost = data.scanLevel() < 4 ? ScannerEnergyRules.CROP_DISCOVERY_COST : ScannerEnergyRules.CROP_RESCAN_COST;
        return new Result(cost, data);
    }
}
