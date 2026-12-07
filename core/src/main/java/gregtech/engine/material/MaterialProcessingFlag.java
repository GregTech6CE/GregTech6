package gregtech.engine.material;

/**
 * Host-internal GT6 material processing traits ({@code TD.Properties} / {@code TD.Processing})
 * kept outside the public {@code api/} contract and excluded from {@code MaterialProcessesView}.
 */
public enum MaterialProcessingFlag {
    /** GT6 {@code TD.Processing.FURNACE}: input-side furnace smelting and Melter output eligibility. */
    FURNACE,
    /** GT6 {@code TD.Processing.BLACKLISTED_SMELTER}: excluded from Melter/Smelter thermal recycling. */
    BLACKLISTED_SMELTER,
    /** GT6 {@code TD.Properties.COATED}: surface-coated material excluded from machining/cutting/anvil rework. */
    COATED,
    /** GT6 {@code TD.Properties.LAYERED}: layered material excluded from certain lathe conversions. */
    LAYERED,
    /** GT6 {@code TD.Properties.SOFT}: soft workable material using fast machining durations. */
    SOFT,
    /** GT6 low-heat/simple extruder mold permission ({@code EXTRUDER_SIMPLE}). */
    EXTRUDABLE_SIMPLE
}
