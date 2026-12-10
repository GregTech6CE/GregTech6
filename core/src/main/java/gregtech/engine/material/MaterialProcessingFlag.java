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
    /** Allows its registered molten fluid as a thermal recycling output using standard molten units. */
    THERMAL_MOLTEN,
    /** Allows its registered ambient liquid as a thermal recycling output using bucket units. */
    THERMAL_LIQUID,
    /** GT6 {@code TD.Properties.COATED}: surface-coated material excluded from machining/cutting/anvil rework. */
    COATED,
    /** GT6 {@code TD.Properties.LAYERED}: layered material excluded from certain lathe conversions. */
    LAYERED,
    /** GT6 {@code TD.Properties.SOFT}: soft workable material using fast machining durations. */
    SOFT,
    /** GT6 low-heat/simple extruder mold permission ({@code EXTRUDER_SIMPLE}). */
    EXTRUDABLE_SIMPLE,
    /** GT6 {@code TD.Processing.MORTAR}: mortar-grindable material (fast Shredder maceration). */
    MORTAR,
    /** GT6 Mercury chemical bath ore washing eligibility. */
    WASH_MERCURY,
    /** GT6 Sodium Persulfate chemical bath ore washing eligibility. */
    WASH_PERSULFATE,
    /** GT6 Firestone ore washing eligibility. */
    WASH_FIRESTONE,
    /** Non-ore material that carries legacy ore-processing items but has no GT6 {@code ORES} input chain. */
    NO_ORE_INPUT,
    /** Material whose GT6 definition excludes all six {@code crushed*} ore-processing forms. */
    NO_CRUSHED_FORMS,
    /** Material excluded from graded gem sifting outputs ({@code Lapis}). */
    NO_GRADED_GEM,
    /** Material excluded from Compressor {@code dust -> plateGem} conversion ({@code Ice}). */
    NO_COMPRESSOR_GEM_PLATE,
    /** GT6 {@code TD.Properties.BRITTLE}: brittle material (fast shredding and mortar gem/ingot/plate grinding). */
    BRITTLE,
    /** GT6 {@code TD.Properties.FOOD}: edible/food material (smoker routing and mortar grinding). */
    FOOD,
    /** GT6 {@code TD.Processing.CRYSTALLISABLE}: material grows crystals in the Autoclave. */
    CRYSTALLISABLE,
    /** GT6 {@code TD.Properties.BOUNCY}: elastic polymer/rubber material (fast shredding). */
    BOUNCY,
    /** GT6 {@code TD.Properties.STRETCHY}: stretchy rubber material (fast shredding). */
    STRETCHY,
    /** GT6 meat material (fast shredding). */
    MEAT,
    /** GT6 rotten meat/fish material (fast shredding). */
    ROTTEN,
    /** GT6 quartz-family mineral (medium shredding work multiplier). */
    QUARTZ,
    /** GT6 replicator/data primary form override ({@code MaterialPrefix.gem}). */
    DATA_PRIORITY_GEM,
    /** GT6 replicator/data primary form override ({@code MaterialPrefix.dust}). */
    DATA_PRIORITY_DUST,
    /** GT6 replicator/data primary form override ({@code MaterialPrefix.plateGem}). */
    DATA_PRIORITY_PLATE_GEM
}
