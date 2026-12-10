package gregtech.api.material;

/**
 * Material behavior flags, analogous to GregTech {@code TD.Properties} and {@code TD.Processing}.
 */
public enum MaterialProperty {
    ELEMENT,
    PARTICLE,
    METAL,
    METALLOID,
    NONMETAL,
    GAS,
    LIQUID,
    MOLTEN,
    ALLOY,
    WOOD,
    STONE,
    FLAMMABLE,
    /** GT6 TD.Properties.EXPLOSIVE: storage forms react to ignition and other explosions. */
    EXPLOSIVE,
    /** GT6 {@code TD.Processing.MELTING} — exempts low-temp flammable burnoff in crucibles. */
    MELTING,
    /** GT6 TD.Processing.UUM: molecular data describes a replicatable material. */
    UUM,
    /** GT6 {@code TD.Properties.UNBURNABLE}. */
    UNBURNABLE,
    /** GT6 {@code TD.Properties.ACID} — corrodes non-acid-proof molds, faucets and crucibles. */
    ACID,
    MAGNETIC,
    MAGICAL,
    ANTIMATTER,
    HIDDEN,
    /** Can be worked on an anvil (cart wheels, hot ingots, etc.). */
    SMITHABLE,
    /**
     * GT6 {@code TD.Processing.NEVER_FURNACE} — the material may not be produced by furnace
     * smelting. GT6 flags Iron, Wrought Iron, Steel, Titanium and Tungsten with it; those metals
     * have to be melted in a crucible instead, and the host replaces any furnace recipe whose
     * result carries this flag with {@code scrapGt}.
     */
    NEVER_FURNACE,
    /** GT6 TD.Compounds.DECOMPOSABLE: composition may be processed only by explicitly permitted maps. */
    DECOMPOSABLE,
    /** GT6 TD.Processing.CENTRIFUGE, independent of the composition's component types. */
    CENTRIFUGE,
    /** GT6 TD.Processing.ELECTROLYSER, independent of the composition's component types. */
    ELECTROLYSER
}
