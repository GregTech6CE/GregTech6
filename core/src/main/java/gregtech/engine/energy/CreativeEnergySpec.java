package gregtech.engine.energy;

import gregtech.api.energy.EnergyType;
import gregtech.content.data.GregTechTags;
import java.util.Locale;

/**
 * Shared pure-Java definitions for the 9 Creative Infinite Energy Producers.
 *
 * <p>Keeps block IDs, practical slider preset ladders, hard clamp bounds, visual tints, and
 * creative-tab assignments independent of Minecraft platform classes so core unit tests can
 * validate all rules directly.</p>
 */
public enum CreativeEnergySpec {
    EU(
            "creative_eu_dynamo",
            GregTechTags.Energy.EU,
            "EU/p",
            "p",
            "EU/t",
            true,
            512L,
            1,
            2_097_152L,
            new long[] {8, 32, 128, 512, 2048, 8192, 32768, 131072},
            0x2E86DE,
            false,
            ModelStyle.SCHEME_D,
            "dynamos"),
    RU(
            "creative_ru_motor",
            GregTechTags.Energy.RU,
            "RU/p",
            "p",
            "RU/t",
            true,
            128L,
            1,
            2_097_152L,
            new long[] {8, 32, 128, 512, 2048, 8192, 32768, 131072},
            0xC48F32,
            false,
            ModelStyle.CUTOUT_BEVEL,
            "motors"),
    KU(
            "creative_ku_engine",
            GregTechTags.Energy.KU,
            "KU",
            "",
            "KU/t",
            false,
            128L,
            1,
            2_097_152L,
            new long[] {8, 32, 128, 512, 2048, 8192, 32768, 131072},
            0x7C629C,
            false,
            ModelStyle.ENGINE_R1,
            "engines"),
    RF(
            "creative_rf_engine",
            GregTechTags.Energy.RF,
            "RF",
            "",
            "RF/t",
            false,
            512L,
            1,
            8_388_608L,
            new long[] {32, 128, 512, 2048, 8192, 32768, 131072, 524288},
            0xCE4238,
            false,
            ModelStyle.ENGINE_R1,
            "engines"),
    QU(
            "creative_qu_energizer",
            GregTechTags.Energy.QU,
            "QU",
            "",
            "QU/t",
            false,
            128L,
            1,
            2_097_152L,
            new long[] {8, 32, 128, 512, 2048, 8192, 32768, 131072},
            0x8E44AD,
            false,
            ModelStyle.SCHEME_D,
            "quantum_energizers"),
    HU(
            "creative_hu_heater",
            GregTechTags.Energy.HU,
            "HU",
            "",
            "HU/t",
            false,
            256L,
            1,
            2_097_152L,
            new long[] {4, 16, 64, 256, 1024, 4096, 16384, 65536},
            0xE26416,
            true,
            ModelStyle.CUTOUT_BEVEL,
            "heaters"),
    CU(
            "creative_cu_cooler",
            GregTechTags.Energy.CU,
            "CU",
            "",
            "CU/t",
            false,
            256L,
            1,
            2_097_152L,
            new long[] {4, 16, 64, 256, 1024, 4096, 16384, 65536},
            0x3896A8,
            false,
            ModelStyle.CUTOUT_BEVEL,
            "coolers"),
    MU(
            "creative_mu_magnet",
            GregTechTags.Energy.MU,
            "MU",
            "",
            "MU/t",
            false,
            256L,
            1,
            2_097_152L,
            new long[] {4, 16, 64, 256, 1024, 4096, 16384, 65536},
            0x445CB2,
            false,
            ModelStyle.CUTOUT_BEVEL,
            "magnets"),
    LU(
            "creative_lu_laser",
            GregTechTags.Energy.LU,
            "LU",
            "",
            "LU/t",
            false,
            256L,
            1,
            2_097_152L,
            new long[] {4, 16, 64, 256, 1024, 4096, 16384, 65536},
            0xCE2C6E,
            false,
            ModelStyle.CUTOUT_BEVEL,
            "lasers");

    /** Shared bright white-silver casing tint for all 9 creative energy machines. */
    public static final int HULL_TINT = 0xF0F5FF;

    /** Silvery inner piston core tint for the 3D KU/RF creative engines. */
    public static final int ENGINE_CORE_TINT = 0xDCDCE6;

    /** Hard ceiling for EU amperage and RU torque multiplier packets per tick. */
    public static final int MAX_PACKETS = 16;

    public enum ModelStyle {
        SCHEME_D,
        ENGINE_R1,
        CUTOUT_BEVEL
    }

    private final String id;
    private final EnergyType energyType;
    private final String rateUnit;
    private final String packetUnit;
    private final String totalUnit;
    private final boolean dualParam;
    private final long defaultRate;
    private final int defaultPackets;
    private final long maxRate;
    private final long[] presets;
    private final int accentColor;
    private final boolean defaultFacingUp;
    private final ModelStyle modelStyle;
    private final String creativeTabFamily;

    CreativeEnergySpec(
            String id,
            EnergyType energyType,
            String rateUnit,
            String packetUnit,
            String totalUnit,
            boolean dualParam,
            long defaultRate,
            int defaultPackets,
            long maxRate,
            long[] presets,
            int accentColor,
            boolean defaultFacingUp,
            ModelStyle modelStyle,
            String creativeTabFamily) {
        this.id = id;
        this.energyType = energyType;
        this.rateUnit = rateUnit;
        this.packetUnit = packetUnit;
        this.totalUnit = totalUnit;
        this.dualParam = dualParam;
        this.defaultRate = defaultRate;
        this.defaultPackets = defaultPackets;
        this.maxRate = maxRate;
        this.presets = presets.clone();
        this.accentColor = accentColor;
        this.defaultFacingUp = defaultFacingUp;
        this.modelStyle = modelStyle;
        this.creativeTabFamily = creativeTabFamily;
    }

    public String id() {
        return id;
    }

    public EnergyType energyType() {
        return energyType;
    }

    public String rateUnit() {
        return rateUnit;
    }

    public String packetUnit() {
        return packetUnit;
    }

    public String totalUnit() {
        return totalUnit;
    }

    public boolean dualParam() {
        return dualParam;
    }

    public long defaultRate() {
        return defaultRate;
    }

    public int defaultPackets() {
        return defaultPackets;
    }

    public long minRate() {
        return 1L;
    }

    public long maxRate() {
        return maxRate;
    }

    public int maxPackets() {
        return dualParam ? MAX_PACKETS : 1;
    }

    public long[] presets() {
        return presets.clone();
    }

    public int presetCount() {
        return presets.length;
    }

    public long presetAt(int index) {
        return presets[Math.max(0, Math.min(presets.length - 1, index))];
    }

    public int accentColor() {
        return accentColor;
    }

    public boolean defaultFacingUp() {
        return defaultFacingUp;
    }

    public ModelStyle modelStyle() {
        return modelStyle;
    }

    public String creativeTabFamily() {
        return creativeTabFamily;
    }

    public boolean isSizeIrrelevant() {
        return GregTechTags.Energy.isSizeIrrelevant(energyType);
    }

    public boolean isBipolar() {
        return this == MU;
    }

    public boolean isAlternatingStroke() {
        return this == KU;
    }

    public boolean is3dEngine() {
        return modelStyle == ModelStyle.ENGINE_R1;
    }

    public String rateLabelKey() {
        return switch (this) {
            case EU -> "gui.gt6ce.creative_energy.rate.eu";
            case RU -> "gui.gt6ce.creative_energy.rate.ru";
            default -> "gui.gt6ce.creative_energy.rate.output";
        };
    }

    public String packetLabelKey() {
        return "gui.gt6ce.creative_energy.packets." + name().toLowerCase(Locale.ROOT);
    }

    public static CreativeEnergySpec byId(String id) {
        for (CreativeEnergySpec spec : values()) {
            if (spec.id.equals(id)) return spec;
        }
        return null;
    }
}
