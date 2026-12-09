package gregtech.content.data;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.generated.MaterialForms;
import gregtech.content.material.generated.WoodMaterials;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.function.Predicate;

/**
 * Item form prefix, analogous to GregTech {@code OreDictPrefix}.
 * <p>
 * Prefixes registered in GT6 {@code Loader_Items} are declared here in dependency order
 * (parent prefixes before children).
 */
public final class MaterialPrefix {
    private static boolean loaded;

    /** Source associations for registered pipe blocks; never generate standalone form items. */
    public static final MaterialPrefix pipeTiny,
            pipeSmall,
            pipeMedium,
            pipeLarge,
            pipeHuge,
            pipeQuadruple,
            pipeNonuple,
            pipeRestrictiveMedium,
            pipeRestrictiveLarge,
            pipeRestrictiveHuge;
    // --- dust / ore processing ---
    public static final MaterialPrefix dust;
    public static final MaterialPrefix dustSmall;
    public static final MaterialPrefix dustTiny;
    public static final MaterialPrefix dustDiv72;

    public static final MaterialPrefix unit;
    public static final MaterialPrefix crushed;
    public static final MaterialPrefix crushedTiny;
    /** Source ore-dictionary forms supplied by other mods; absent from GT's item definition stream. */
    public static final MaterialPrefix rawOreChunk, chunk, rubble, pebbles;

    public static final MaterialPrefix clump, reduced, crystalline, cleanGravel, cluster;
    public static final MaterialPrefix dirtyGravel, crystal;
    public static final MaterialPrefix crushedPurified;
    public static final MaterialPrefix crushedPurifiedTiny;
    public static final MaterialPrefix crushedCentrifuged;
    public static final MaterialPrefix crushedCentrifugedTiny;
    public static final MaterialPrefix rockGt;

    // --- gems ---
    public static final MaterialPrefix gemChipped;
    public static final MaterialPrefix gemFlawed;
    public static final MaterialPrefix gem;
    public static final MaterialPrefix gemFlawless;
    public static final MaterialPrefix gemExquisite;
    public static final MaterialPrefix gemLegendary;
    public static final MaterialPrefix bouleGt;

    // --- ingots ---
    public static final MaterialPrefix nugget;
    public static final MaterialPrefix chunkGt;
    public static final MaterialPrefix billet;
    public static final MaterialPrefix ingot;
    public static final MaterialPrefix ingotDouble;
    public static final MaterialPrefix ingotTriple;
    public static final MaterialPrefix ingotQuadruple;
    public static final MaterialPrefix ingotQuintuple;

    // --- plates / foil ---
    public static final MaterialPrefix plateGemTiny;
    public static final MaterialPrefix plateGem;
    public static final MaterialPrefix plateTiny;
    public static final MaterialPrefix plate;
    public static final MaterialPrefix plateDouble;
    public static final MaterialPrefix plateTriple;
    public static final MaterialPrefix plateQuadruple;
    public static final MaterialPrefix plateQuintuple;
    public static final MaterialPrefix plateDense;
    public static final MaterialPrefix plateCurved;
    public static final MaterialPrefix foil;

    // --- misc forms ---
    public static final MaterialPrefix scrapGt;
    /** GT6 {@code OP.oreDense}: material identity for the existing crystal/rock ore blocks.
     * No standalone item is generated; the actual block items carry this prefix. */
    public static final MaterialPrefix oreDense;
    /** GT6 {@code OP.oreVanillastone}: the 16 vanilla-style ore block items, each 2U. */
    public static final MaterialPrefix oreVanillastone;

    public static final MaterialPrefix oreRaw;

    // --- rods / bolts / gears ---
    public static final MaterialPrefix stick;
    public static final MaterialPrefix stickLong;
    public static final MaterialPrefix bolt;
    public static final MaterialPrefix screw;
    public static final MaterialPrefix gearGt;
    public static final MaterialPrefix gearGtSmall;
    public static final MaterialPrefix ring;
    public static final MaterialPrefix chain;
    public static final MaterialPrefix spring;
    public static final MaterialPrefix springSmall;

    // --- machine parts ---
    public static final MaterialPrefix rotor;
    public static final MaterialPrefix lens;
    public static final MaterialPrefix round;
    public static final MaterialPrefix itemCasing;
    public static final MaterialPrefix wireFine;
    public static final MaterialPrefix minecartWheels;
    public static final MaterialPrefix railGt;

    // --- tool heads ---
    public static final MaterialPrefix toolHeadSword;
    public static final MaterialPrefix toolHeadRawSword;
    public static final MaterialPrefix toolHeadPickaxe;
    public static final MaterialPrefix toolHeadRawPickaxe;
    public static final MaterialPrefix toolHeadPickaxeGem;
    public static final MaterialPrefix toolHeadConstructionPickaxe;
    public static final MaterialPrefix toolHeadBuilderwand;
    public static final MaterialPrefix toolHeadShovel;
    public static final MaterialPrefix toolHeadRawShovel;
    public static final MaterialPrefix toolHeadSpade;
    public static final MaterialPrefix toolHeadRawSpade;
    public static final MaterialPrefix toolHeadAxe;
    public static final MaterialPrefix toolHeadRawAxe;
    public static final MaterialPrefix toolHeadAxeDouble;
    public static final MaterialPrefix toolHeadRawAxeDouble;
    public static final MaterialPrefix toolHeadHoe;
    public static final MaterialPrefix toolHeadRawHoe;
    public static final MaterialPrefix toolHeadHammer;
    public static final MaterialPrefix toolHeadFile;
    public static final MaterialPrefix toolHeadChisel;
    public static final MaterialPrefix toolHeadRawChisel;
    public static final MaterialPrefix toolHeadSaw;
    public static final MaterialPrefix toolHeadRawSaw;
    public static final MaterialPrefix toolHeadDrill;
    public static final MaterialPrefix toolHeadChainsaw;
    public static final MaterialPrefix toolHeadWrench;
    public static final MaterialPrefix toolHeadScrewdriver;
    public static final MaterialPrefix toolHeadUniversalSpade;
    public static final MaterialPrefix toolHeadRawUniversalSpade;
    public static final MaterialPrefix toolHeadSense;
    public static final MaterialPrefix toolHeadRawSense;
    public static final MaterialPrefix toolHeadPlow;
    public static final MaterialPrefix toolHeadRawPlow;
    public static final MaterialPrefix toolHeadBuzzSaw;
    public static final MaterialPrefix toolHeadArrow;
    public static final MaterialPrefix toolHeadRawArrow;

    // --- projectiles ---
    public static final MaterialPrefix arrowGtWood;
    public static final MaterialPrefix arrowGtPlastic;
    public static final MaterialPrefix bulletGtSmall;
    public static final MaterialPrefix bulletGtMedium;
    public static final MaterialPrefix bulletGtLarge;

    /**
     * Source form flags and the port's property predicate are combined until the generated
     * {@code MaterialForms} table carries every factory preset (see card 72). Source negatives
     * are not yet trusted to remove a form the port already registers.
     */
    private static Predicate<GTMaterial> nativeOr(Predicate<GTMaterial> legacy, Predicate<GTMaterial> source) {
        return m -> legacy.test(m) || source.test(m);
    }

    private static final Predicate<GTMaterial> HAS_DUST = nativeOr(
            m -> m.hasAny(MaterialProperty.DUST, MaterialProperty.GENERATE_DUST),
            m -> MaterialForms.has(m, "DUSTS")
                    || MaterialForms.has(m, "DIRTY_DUSTS")); // GT6 OP.dust = Or(DUSTS, DIRTY_DUSTS)
    private static final Predicate<GTMaterial> HAS_ORE_PROCESSING =
            m -> m.hasAny(MaterialProperty.ORE, MaterialProperty.GENERATE_ORE, MaterialProperty.GENERATE_ORE_PROCESSING)
                    || MaterialForms.has(m, "ORES"); // GT6 OP.ore = ORES
    private static final Predicate<GTMaterial> HAS_INGOT = nativeOr(
            m -> m.hasAny(
                    MaterialProperty.INGOT,
                    MaterialProperty.METAL,
                    MaterialProperty.GENERATE_INGOT,
                    MaterialProperty.ALLOY),
            m -> MaterialForms.has(m, "INGOTS")); // GT6 OP.ingot = INGOTS
    private static final Predicate<GTMaterial> HAS_GEM = nativeOr(
            m -> m.has(MaterialProperty.GEM),
            // Forced gems (OP) are added as explicit properties after the source table.
            m -> MaterialForms.has(m, "GEMS") || m.has(MaterialProperty.GEM)); // GT6 OP.gem = GEMS
    private static final Predicate<GTMaterial> HAS_BOULE = m -> m.has(MaterialProperty.BOULE);
    private static final Predicate<GTMaterial> HAS_PLATE = nativeOr(
            m -> (HAS_INGOT.test(m) && !HAS_GEM.test(m)) || m.hasAny(MaterialProperty.WOOD, MaterialProperty.STONE),
            // GT6 OP.plate = And(Or(ingot, gem.NOT), PLATES), PLATES including the qual grant
            m -> MaterialPrefix.GT6_PLATES.test(m)
                    && (MaterialForms.has(m, "INGOTS") || !MaterialForms.has(m, "GEMS")));
    private static final Predicate<GTMaterial> HAS_STICKS = nativeOr(
            m -> m.has(MaterialProperty.GENERATE_STICKS)
                    || HAS_INGOT.test(m)
                    || m.hasAny(MaterialProperty.WOOD, MaterialProperty.STONE),
            m -> MaterialForms.has(m, "STICKS")); // GT6 OP.stick = STICKS
    private static final Predicate<GTMaterial> HAS_PARTS = nativeOr(
            m -> m.has(MaterialProperty.GENERATE_PARTS) && (HAS_INGOT.test(m) || HAS_GEM.test(m)),
            // GT6 registers knocked stone parts even though G_STONE carries no PARTS flag.
            m -> MaterialForms.has(m, "PARTS")
                    || m.has(MaterialProperty.STONE)); // OP.gearGt/ring/spring/rotor/casingSmall
    /** GT6 {@code OP.PROJECTILES}: the flag behind the arrows and bullets. */
    private static final Predicate<GTMaterial> GT6_PROJECTILES = m -> MaterialForms.has(m, "PROJECTILES");

    private static final Predicate<GTMaterial> HAS_TOOL_HEAD =
            m -> m.has(MaterialProperty.TOOL_HEAD) && (HAS_INGOT.test(m) || HAS_GEM.test(m));
    private static final Predicate<GTMaterial> GT6_TOOL_HEAD = m -> m.getToolQuality() >= 1;
    /** GT6 OP also accepts wood and Rubber (MT: type 1, BOUNCY/STRETCHY, quality 0). */
    private static final Predicate<GTMaterial> GT6_HAMMER =
            GT6_TOOL_HEAD.or(m -> m.has(MaterialProperty.WOOD) || m.getName().equals("Rubber"));
    /** GT6 typemin(1); unknown/addon materials keep the legacy property fallback. */
    private static final Predicate<GTMaterial> TOOL_HEAD_1 = m ->
            MaterialForms.of(m).isEmpty() ? HAS_TOOL_HEAD.test(m) || m.getToolQuality() >= 1 : m.getToolTypes() >= 1;
    /** GT6 typemin(2) for files, saws, chisels, drills and machine heads. */
    private static final Predicate<GTMaterial> TOOL_HEAD_2 = m ->
            MaterialForms.of(m).isEmpty() ? HAS_TOOL_HEAD.test(m) || m.getToolQuality() >= 2 : m.getToolTypes() >= 2;
    /** GT6 OP: typemin(1) and (BOUNCY, STRETCHY, WOOD or qualmin(1)); flags not imported yet. */
    private static final Predicate<GTMaterial> TOOL_HEAD_HAMMER =
            m -> MaterialForms.of(m).isEmpty()
                    ? HAS_TOOL_HEAD.test(m) || GT6_HAMMER.test(m)
                    : m.getToolTypes() >= 1
                            && (m.getToolQuality() >= 1
                                    || m.has(MaterialProperty.WOOD)
                                    || m.getName().equals("Rubber"));

    private static final Predicate<GTMaterial> HAS_PROJECTILE = m -> m.has(MaterialProperty.GENERATE_PROJECTILE);

    // ---- GT6's own form conditions (OP.java) ------------------------------------------------
    //
    // GT6 decides which forms a material has from the item-generator flags it hands the material
    // (`TD.ItemGenerator`, imported from GT6 into MaterialForms); each
    // prefix carries that condition (`OP.java`, e.g. `plate = And(Or(ingot, gem.NOT), PLATES)`).
    // The port's properties approximate those flags, which is why forms the original registers were
    // missing (the quartz family's gems/plates/sticks, Asbestos' plates, Paper's multi-plates, …).
    // These predicates add the original's answer; they never remove a form the port already has.

    /**
     * GT6 {@code OP.PLATES} materials. {@code OreDictMaterial.qual} also grants PLATES to every
     * material with a positive tool type ({@code OreDictMaterial}), alongside PARTS and STICKS.
     */
    private static final Predicate<GTMaterial> GT6_PLATES = m -> MaterialForms.has(m, "PLATES") || m.getToolTypes() > 0;
    /** GT6 {@code OP.GEMS}. */
    private static final Predicate<GTMaterial> GT6_GEMS = m -> MaterialForms.has(m, "GEMS");
    /** One pinned GT6 material; the id and name must both match so addons cannot borrow the row. */
    private static Predicate<GTMaterial> sourceMaterial(int id, String name) {
        return m -> m.getId() == id && m.getName().equals(name);
    }
    /**
     * The reference pack grants Tantalum a plain gem form at runtime that the pinned
     * {@code MT.java} declarations do not carry. Only {@code gem}/{@code plateGem} appear; the
     * transparent quality variants stay closed, matching the pack's rows.
     */
    private static final Predicate<GTMaterial> REFERENCE_TANTALUM_GEM = sourceMaterial(730, "Tantalum");
    /**
     * {@code OP}: the gem forms force-generated for the salt crystals and the two
     * crystalline materials the item-generator form table lists without GEMS.
     */
    private static final Predicate<GTMaterial> FORCED_GEM_FLAWED = sourceMaterial(9802, "Ice")
            .or(sourceMaterial(8204, "Salt"))
            .or(sourceMaterial(8203, "Sylvite"))
            .or(sourceMaterial(8242, "IodineSalt"))
            .or(sourceMaterial(8342, "Firestone"));

    private static final Predicate<GTMaterial> FORCED_GEM_CHIPPED = FORCED_GEM_FLAWED.or(sourceMaterial(9703, "Sugar"));
    private static final Predicate<GTMaterial> FORCED_GEM = FORCED_GEM_FLAWED.or(REFERENCE_TANTALUM_GEM);
    /** GT6 {@code OP.INGOTS}. */
    private static final Predicate<GTMaterial> GT6_INGOTS = m -> MaterialForms.has(m, "INGOTS");
    /** GT6 {@code OP.STICKS}. Like {@link #GT6_PARTS}, {@code OreDictMaterial.qual} grants it. */
    private static final Predicate<GTMaterial> GT6_STICKS = m -> MaterialForms.has(m, "STICKS") || m.getToolTypes() > 0;
    /**
     * GT6 {@code OP.PARTS}: gears, rings, springs, rotors, casings. <br>
     * {@code OreDictMaterial.qual} also grants PARTS to every material with a positive tool type
     * ({@code OreDictMaterial}), which is how wood species carry wooden gears, rings, chains,
     * springs, rotors and casings that the item-generator form table does not list.
     */
    static final Predicate<GTMaterial> GT6_PARTS = m -> MaterialForms.has(m, "PARTS") || m.getToolTypes() > 0;
    /** GT6 {@code OP.RAILS}. */
    private static final Predicate<GTMaterial> GT6_RAILS = m -> MaterialForms.has(m, "RAILS");
    /** GT6 {@code OP.ORES}: raw ore, crushed ore, rock. */
    private static final Predicate<GTMaterial> GT6_ORES = m -> MaterialForms.has(m, "ORES");

    static {
        dust = def("dust", "Dust", HAS_DUST).scannable().simplifiable();
        dustSmall = child("dustSmall", "Small Dust", dust).simplifiable();
        dustTiny = child("dustTiny", "Tiny Dust", dust).simplifiable();
        dustDiv72 = child("dustDiv72", "1/72 Dust", dust).simplifiable();
        // Unit marker items exist for every material (recipe display / JEI bookkeeping) and never in creative.
        unit = def("unit", "Unit", m -> true, true);
        crushed = def("crushed", "Crushed Ore", HAS_ORE_PROCESSING);
        crushedTiny = child("crushedTiny", "Tiny Crushed Ore", crushed);
        rawOreChunk = def("rawOreChunk", "Raw Ore Chunks", HAS_ORE_PROCESSING);
        chunk = def("chunk", "Chunks", HAS_ORE_PROCESSING);
        rubble = def("rubble", "Rubble", HAS_ORE_PROCESSING);
        pebbles = def("pebbles", "Pebbles", HAS_ORE_PROCESSING);
        clump = def("clump", "Clumps", HAS_ORE_PROCESSING);
        reduced = def("reduced", "Reduced Gravels", HAS_ORE_PROCESSING);
        crystalline = def("crystalline", "Crystallised Metals", HAS_ORE_PROCESSING);
        cleanGravel = def("cleanGravel", "Clean Gravels", HAS_ORE_PROCESSING);
        cluster = def("cluster", "Native Clusters", HAS_ORE_PROCESSING);
        dirtyGravel = def("dirtyGravel", "Dirty Gravels", HAS_ORE_PROCESSING);
        crystal = def("crystal", "Crystals", HAS_GEM);
        crushedPurified = child("crushedPurified", "Purified Crushed Ore", crushed);
        crushedPurifiedTiny = child("crushedPurifiedTiny", "Tiny Purified Crushed Ore", crushedPurified);
        crushedCentrifuged = child("crushedCentrifuged", "Refined Crushed Ore", crushedPurified);
        crushedCentrifugedTiny = child("crushedCentrifugedTiny", "Tiny Refined Crushed Ore", crushedCentrifuged);
        rockGt = def("rockGt", "Rock", m -> HAS_ORE_PROCESSING.test(m) || m.has(MaterialProperty.STONE));

        // OP.gemChipped.forceItemGeneration(MT.Sugar): this one form does not make sugar a gem material.
        gemChipped = def("gemChipped", "Chipped Gem", HAS_GEM.or(GT6_GEMS).or(FORCED_GEM_CHIPPED))
                .simplifiable();
        gemFlawed = def("gemFlawed", "Flawed Gem", HAS_GEM.or(GT6_GEMS).or(FORCED_GEM_FLAWED))
                .simplifiable();
        gem = def("gem", "Gem", HAS_GEM.or(GT6_GEMS).or(FORCED_GEM)).scannable().simplifiable();
        gemFlawless = def("gemFlawless", "Flawless Gem", HAS_GEM.or(GT6_GEMS))
                .scannable()
                .simplifiable();
        gemExquisite = def("gemExquisite", "Exquisite Gem", HAS_GEM.or(GT6_GEMS))
                .scannable()
                .simplifiable();
        gemLegendary = def("gemLegendary", "Legendary Gem", HAS_GEM.or(GT6_GEMS))
                .scannable()
                .simplifiable();
        bouleGt = def("bouleGt", "Boule", HAS_BOULE, true).scannable().simplifiable();

        ingot = def("ingot", "Ingot", HAS_INGOT.or(GT6_INGOTS)).scannable().simplifiable();
        nugget = child("nugget", "Nugget", ingot).simplifiable();
        chunkGt = child("chunkGt", "Chunk", ingot).simplifiable();
        billet = child("billet", "Billet", ingot).simplifiable();
        ingotDouble = def(
                        "ingotDouble",
                        "Double Ingot",
                        nativeOr(
                                m -> HAS_INGOT.test(m) && m.has(MaterialProperty.GENERATE_MULTIINGOT),
                                m -> MaterialForms.has(m, "MULTIINGOTS")))
                .scannable()
                .simplifiable();
        ingotTriple = def(
                        "ingotTriple",
                        "Triple Ingot",
                        nativeOr(
                                m -> HAS_INGOT.test(m) && m.has(MaterialProperty.GENERATE_MULTIINGOT),
                                m -> MaterialForms.has(m, "MULTIINGOTS")))
                .scannable()
                .simplifiable();
        ingotQuadruple = def(
                        "ingotQuadruple",
                        "Quadruple Ingot",
                        nativeOr(
                                m -> HAS_INGOT.test(m) && m.has(MaterialProperty.GENERATE_MULTIINGOT),
                                m -> MaterialForms.has(m, "MULTIINGOTS")))
                .scannable()
                .simplifiable();
        ingotQuintuple = def(
                        "ingotQuintuple",
                        "Quintuple Ingot",
                        nativeOr(
                                m -> HAS_INGOT.test(m) && m.has(MaterialProperty.GENERATE_MULTIINGOT),
                                m -> MaterialForms.has(m, "MULTIINGOTS")))
                .scannable()
                .simplifiable();

        // GT6 OP.plateGem = And(Or(gem, bouleGt), PLATES)
        plateGem = def(
                        "plateGem",
                        "Gem Plate",
                        nativeOr(
                                        m -> (HAS_GEM.test(m) || HAS_BOULE.test(m))
                                                && m.has(MaterialProperty.GENERATE_PLATE),
                                        // OP force-generates boules for the semiconductor materials.
                                        m -> MaterialForms.has(m, "PLATES")
                                                && (MaterialForms.has(m, "GEMS") || m.has(MaterialProperty.BOULE)))
                                .or(REFERENCE_TANTALUM_GEM))
                .scannable()
                .simplifiable();
        plateGemTiny = child("plateGemTiny", "Tiny Gem Plate", plateGem).simplifiable();
        plate = def("plate", "Plate", HAS_PLATE).scannable().simplifiable();
        // GT6 `OP`: `plateTiny = plate`, and `OP` forces the Paper case
        // (`plateTiny.forceItemGeneration(MT.Paper)`) because Paper carries no PLATES flag
        // (`paper|DUSTS,MULTIPLATES,PLANTS`) — the port's `plate` misses it for the same reason.
        plateTiny = tex(
                        "plateTiny",
                        "Tiny Plate",
                        "plateTiny",
                        m -> plate.isValidFor(m) || m.getName().equals("Paper"))
                .simplifiable();
        plateDouble = def(
                        "plateDouble",
                        "Double Plate",
                        nativeOr(
                                m -> HAS_PLATE.test(m) && m.has(MaterialProperty.GENERATE_MULTIPLATE),
                                m -> MaterialForms.has(m, "MULTIPLATES")))
                .scannable()
                .simplifiable();
        plateTriple = def(
                        "plateTriple",
                        "Triple Plate",
                        nativeOr(
                                m -> HAS_PLATE.test(m) && m.has(MaterialProperty.GENERATE_MULTIPLATE),
                                m -> MaterialForms.has(m, "MULTIPLATES")))
                .scannable()
                .simplifiable();
        plateQuadruple = def(
                        "plateQuadruple",
                        "Quadruple Plate",
                        nativeOr(
                                m -> HAS_PLATE.test(m) && m.has(MaterialProperty.GENERATE_MULTIPLATE),
                                m -> MaterialForms.has(m, "MULTIPLATES")))
                .scannable()
                .simplifiable();
        plateQuintuple = def(
                        "plateQuintuple",
                        "Quintuple Plate",
                        nativeOr(
                                m -> HAS_PLATE.test(m) && m.has(MaterialProperty.GENERATE_MULTIPLATE),
                                m -> MaterialForms.has(m, "MULTIPLATES")))
                .scannable()
                .simplifiable();
        plateDense = def(
                        "plateDense",
                        "Dense Plate",
                        nativeOr(
                                m -> HAS_PLATE.test(m) && m.has(MaterialProperty.GENERATE_DENSEPLATE),
                                m -> MaterialForms.has(m, "DENSEPLATES")))
                .scannable()
                .simplifiable();
        plateCurved = child("plateCurved", "Curved Plate", plate).scannable().simplifiable();
        foil = def(
                        "foil",
                        "Foil",
                        nativeOr(
                                m -> m.has(MaterialProperty.GENERATE_FOIL)
                                        && (HAS_INGOT.test(m) || HAS_GEM.test(m) || m.has(MaterialProperty.WOOD)),
                                m -> MaterialForms.has(m, "FOILS")))
                .simplifiable();

        scrapGt = def("scrapGt", "Scrap", m -> HAS_DUST.test(m) || HAS_INGOT.test(m) || HAS_GEM.test(m), true)
                .simplifiable();
        oreDense = def("oreDense", "Dense Ore", m -> false, true);
        oreVanillastone = def("oreVanillastone", "Stone Ore", m -> false, true);
        oreRaw = tex("oreRaw", "Raw Ore", "oreraw", HAS_ORE_PROCESSING.or(GT6_ORES));

        stick = def("stick", "Rod", HAS_STICKS.or(GT6_STICKS)).simplifiable();
        stickLong = child("stickLong", "Long Rod", stick).scannable().simplifiable();
        bolt = child("bolt", "Bolt", stick).simplifiable();
        screw = child("screw", "Screw", bolt).simplifiable();
        // GT6's wooden rotation engine uses both WoodTreated gears, although the material's
        // broad G_WOOD form flags omit PARTS. Open only gears, not rings/springs/rotors.
        gearGt = def("gearGt", "Gear", HAS_PARTS.or(GT6_PARTS).or(m -> m == WoodMaterials.WoodTreated))
                .scannable()
                .simplifiable();
        gearGtSmall = child("gearGtSmall", "Small Gear", gearGt).scannable().simplifiable();
        ring = def("ring", "Ring", HAS_PARTS.or(GT6_PARTS)).simplifiable();
        chain = child("chain", "Chain", ring).scannable().simplifiable();
        spring = def("spring", "Spring", HAS_PARTS.or(GT6_PARTS)).scannable().simplifiable();
        springSmall = child("springSmall", "Small Spring", spring).simplifiable();

        rotor = def("rotor", "Rotor", HAS_PARTS.or(GT6_PARTS)).scannable().simplifiable();
        lens = def(
                        "lens",
                        "Lens",
                        nativeOr(
                                m -> m.has(MaterialProperty.GENERATE_LENS) && HAS_GEM.test(m),
                                m -> MaterialForms.has(m, "LENSES")))
                .simplifiable();
        // GT6 OP: `round = Or(PARTS, And(PROJECTILES, nugget))` — rounds come from the parts
        // form, or from a nugget-bearing projectile material (the port's HAS_INGOT stands in for the
        // nugget form, which it generates for ingot materials). PARTS also covers qual's tool-stat
        // grant, which is how the untreated wood species have rounds.
        round = def(
                        "round",
                        "Round",
                        nativeOr(
                                m -> GT6_PARTS.test(m) || (GT6_PROJECTILES.test(m) && HAS_INGOT.test(m)),
                                m -> GT6_PARTS.test(m)
                                        || (MaterialForms.has(m, "PROJECTILES") && MaterialForms.has(m, "INGOTS"))))
                .simplifiable();
        itemCasing = tex("itemCasing", "Item Casing", "casingsmall", HAS_PARTS.or(GT6_PARTS))
                .simplifiable();
        wireFine = def(
                        "wireFine",
                        "Fine Wire",
                        nativeOr(
                                m -> m.has(MaterialProperty.GENERATE_WIRE) || (HAS_PARTS.test(m) && HAS_INGOT.test(m)),
                                // GT6 OP.wireFine = Or(WIRES, And(PARTS, SMITHABLE)); PARTS includes qual.
                                m -> MaterialForms.has(m, "WIRES")
                                        || (GT6_PARTS.test(m) && m.has(MaterialProperty.SMITHABLE))))
                .simplifiable();
        minecartWheels = def(
                        "minecartWheels",
                        "Minecart Wheels",
                        nativeOr(
                                m -> HAS_PARTS.test(m) && m.has(MaterialProperty.SMITHABLE),
                                // GT6 OP.minecartWheels = And(PARTS, SMITHABLE); PARTS includes qual.
                                m -> GT6_PARTS.test(m) && m.has(MaterialProperty.SMITHABLE)))
                .scannable()
                .simplifiable();
        railGt = def(
                        "railGt",
                        "Rail",
                        // GT6 OP.railGt = RAILS. Keep the port's legacy flag only for materials without
                        // a source form set (addons); native materials follow the extracted flag.
                        m -> GT6_RAILS.test(m)
                                || (MaterialForms.of(m).isEmpty()
                                        && m.has(MaterialProperty.GENERATE_RAIL)
                                        && HAS_INGOT.test(m)))
                .simplifiable();

        // The tool-head family follows GT6's typemin conditions: type >= 1 for blades and basic
        // heads, type >= 2 for files, saws, chisels and machine heads. Starved port materials
        // without source form data keep the legacy property fallback.
        toolHeadSword = def("toolHeadSword", "Sword Blade", TOOL_HEAD_1).scannable();
        toolHeadRawSword =
                child("toolHeadRawSword", "Raw Sword Blade", toolHeadSword).scannable();
        toolHeadPickaxe = def("toolHeadPickaxe", "Pickaxe Head", TOOL_HEAD_1).scannable();
        toolHeadRawPickaxe =
                child("toolHeadRawPickaxe", "Raw Pickaxe Head", toolHeadPickaxe).scannable();
        toolHeadPickaxeGem = def("toolHeadPickaxeGem", "Gem Pickaxe Head", m -> gemFlawed.isValidFor(m))
                .scannable();
        toolHeadConstructionPickaxe = child("toolHeadConstructionPickaxe", "Construction Pickaxe Head", toolHeadPickaxe)
                .scannable();
        toolHeadBuilderwand =
                def("toolHeadBuilderwand", "Builder Wand Head", TOOL_HEAD_2).scannable();
        toolHeadShovel = def("toolHeadShovel", "Shovel Head", TOOL_HEAD_1).scannable();
        toolHeadRawShovel =
                child("toolHeadRawShovel", "Raw Shovel Head", toolHeadShovel).scannable();
        toolHeadSpade = def("toolHeadSpade", "Spade Head", TOOL_HEAD_1).scannable();
        toolHeadRawSpade =
                child("toolHeadRawSpade", "Raw Spade Head", toolHeadSpade).scannable();
        toolHeadAxe = def("toolHeadAxe", "Axe Head", TOOL_HEAD_1).scannable();
        toolHeadRawAxe = child("toolHeadRawAxe", "Raw Axe Head", toolHeadAxe).scannable();
        toolHeadAxeDouble =
                def("toolHeadAxeDouble", "Double Axe Head", TOOL_HEAD_1).scannable();
        toolHeadRawAxeDouble = child("toolHeadRawAxeDouble", "Raw Double Axe Head", toolHeadAxeDouble)
                .scannable();
        toolHeadHoe = def("toolHeadHoe", "Hoe Head", TOOL_HEAD_1).scannable();
        toolHeadRawHoe = child("toolHeadRawHoe", "Raw Hoe Head", toolHeadHoe).scannable();
        toolHeadHammer = def("toolHeadHammer", "Hammer Head", TOOL_HEAD_HAMMER).scannable();
        toolHeadFile = def("toolHeadFile", "File Head", TOOL_HEAD_2).scannable();
        toolHeadChisel = def("toolHeadChisel", "Chisel Head", TOOL_HEAD_2).scannable();
        toolHeadRawChisel =
                child("toolHeadRawChisel", "Raw Chisel Head", toolHeadChisel).scannable();
        toolHeadSaw = def("toolHeadSaw", "Saw Blade", TOOL_HEAD_2).scannable();
        toolHeadRawSaw = child("toolHeadRawSaw", "Raw Saw Blade", toolHeadSaw).scannable();
        toolHeadDrill = def("toolHeadDrill", "Drill Head", TOOL_HEAD_2).scannable();
        toolHeadChainsaw = def("toolHeadChainsaw", "Chainsaw Head", TOOL_HEAD_2).scannable();
        toolHeadWrench = def("toolHeadWrench", "Wrench Head", TOOL_HEAD_2).scannable();
        toolHeadScrewdriver =
                def("toolHeadScrewdriver", "Screwdriver Head", TOOL_HEAD_2).scannable();
        toolHeadUniversalSpade = def("toolHeadUniversalSpade", "Universal Spade Head", TOOL_HEAD_2)
                .scannable();
        toolHeadRawUniversalSpade = child(
                        "toolHeadRawUniversalSpade", "Raw Universal Spade Head", toolHeadUniversalSpade)
                .scannable();
        toolHeadSense = def("toolHeadSense", "Sense Tool Head", TOOL_HEAD_1).scannable();
        toolHeadRawSense =
                child("toolHeadRawSense", "Raw Sense Tool Head", toolHeadSense).scannable();
        toolHeadPlow = def("toolHeadPlow", "Plow Head", TOOL_HEAD_1).scannable();
        toolHeadRawPlow =
                child("toolHeadRawPlow", "Raw Plow Head", toolHeadPlow).scannable();
        toolHeadBuzzSaw = def("toolHeadBuzzSaw", "Buzz Saw Blade", TOOL_HEAD_2).scannable();
        // GT6 `OP`: `toolHeadArrow` = And(PROJECTILES, typemin(1)) — arrow heads follow the
        // projectile flag, not tool quality (every GT6 metal and wood has them). The port keeps its
        // stricter HAS_TOOL_HEAD as an *additional* source so materials it gives tool heads to keep
        // their arrow heads, but GT6's own flag now decides too (Trinium/Naquadah, the renamed woods).
        toolHeadArrow = def("toolHeadArrow", "Arrow Head", TOOL_HEAD_1.and(GT6_PROJECTILES))
                .scannable();
        toolHeadRawArrow = child("toolHeadRawArrow", "Raw Arrow Head", toolHeadArrow);

        arrowGtWood = def("arrowGtWood", "Wood Arrow", m -> HAS_PROJECTILE.test(m) || GT6_PROJECTILES.test(m))
                .simplifiable(); // GT6: Or(toolHeadArrow, EMPTY)
        arrowGtPlastic = def("arrowGtPlastic", "Plastic Arrow", m -> HAS_PROJECTILE.test(m) || GT6_PROJECTILES.test(m))
                .simplifiable();
        bulletGtSmall = def("bulletGtSmall", "Small Bullet", m -> HAS_PROJECTILE.test(m) || GT6_PROJECTILES.test(m))
                .simplifiable(); // GT6: Or(PROJECTILES, EMPTY)
        bulletGtMedium = def("bulletGtMedium", "Medium Bullet", m -> HAS_PROJECTILE.test(m) || GT6_PROJECTILES.test(m))
                .simplifiable();
        bulletGtLarge = def("bulletGtLarge", "Large Bullet", m -> HAS_PROJECTILE.test(m) || GT6_PROJECTILES.test(m))
                .simplifiable();
    }

    static {
        pipeTiny = def("pipeTiny", "Tiny Pipe", m -> false, true).simplifiable();
        pipeSmall = def("pipeSmall", "Small Pipe", m -> false, true).scannable().simplifiable();
        pipeMedium = def("pipeMedium", "Pipe", m -> false, true).scannable().simplifiable();
        pipeLarge = def("pipeLarge", "Large Pipe", m -> false, true).scannable().simplifiable();
        pipeHuge = def("pipeHuge", "Huge Pipe", m -> false, true).scannable().simplifiable();
        pipeQuadruple = def("pipeQuadruple", "Quadruple Pipe", m -> false, true)
                .scannable()
                .simplifiable();
        pipeNonuple =
                def("pipeNonuple", "Nonuple Pipe", m -> false, true).scannable().simplifiable();
        pipeRestrictiveMedium = def("pipeRestrictiveMedium", "Restrictive Pipe", m -> false, true)
                .simplifiable();
        pipeRestrictiveLarge = def("pipeRestrictiveLarge", "Restrictive Large Pipe", m -> false, true)
                .simplifiable();
        pipeRestrictiveHuge = def("pipeRestrictiveHuge", "Restrictive Huge Pipe", m -> false, true)
                .simplifiable();
        loaded = true;
    }

    /** True once every static prefix has registered into {@link PrefixRegistry}. */
    public static boolean isLoaded() {
        return loaded;
    }

    public static void verify() {
        if (dust == null || ingot == null || plate == null || gearGt == null || bulletGtLarge == null) {
            throw new IllegalStateException("MaterialPrefix constants failed to initialize");
        }
    }

    private final String name;
    private final String displayName;
    private final Predicate<GTMaterial> validator;
    private final MaterialPrefix parent;
    private final String textureFileName;
    private final boolean hiddenFromCreative;
    private final String registryName;
    /** Null for a built-in prefix, which keeps the weight switch. Already multiplied by {@link GTValues#U}. */
    private final Long explicitWeight;

    private final String displayPrefixText;
    private final String displaySuffixText;
    private final String textureNamespace;
    private final String texturePath;
    /** GT6 {@code OreDictPrefix.mHeatDamage}: damage dealt per item while carried (hot ingot = 3.0). */
    private float heatDamage;

    private boolean scannable;
    private boolean simplifiable;

    private MaterialPrefix(
            String name,
            String displayName,
            Predicate<GTMaterial> validator,
            MaterialPrefix parent,
            String textureFileName,
            boolean hiddenFromCreative) {
        this(name, displayName, validator, parent, textureFileName, hiddenFromCreative, null, null, null, null, null);
    }

    private MaterialPrefix(
            String name,
            String displayName,
            Predicate<GTMaterial> validator,
            MaterialPrefix parent,
            String textureFileName,
            boolean hiddenFromCreative,
            Long explicitWeight,
            String displayPrefixText,
            String displaySuffixText,
            String textureNamespace,
            String texturePath) {
        this.name = name;
        this.displayName = displayName;
        this.validator = validator;
        this.parent = parent;
        this.textureFileName = textureFileName;
        this.hiddenFromCreative = hiddenFromCreative;
        this.explicitWeight = explicitWeight;
        this.displayPrefixText = displayPrefixText;
        this.displaySuffixText = displaySuffixText;
        this.textureNamespace = textureNamespace;
        this.texturePath = texturePath;
        this.registryName = camelToSnake(name);
        PrefixRegistry.register(this);
    }

    /** Registers one addon prefix. {@code explicitWeight} is the per-item amount, already in {@link GTValues#U} units. */
    public static MaterialPrefix defineAddon(
            String name,
            String tabLabel,
            String displayPrefix,
            String displaySuffix,
            long explicitWeight,
            String textureNamespace,
            String texturePath,
            Predicate<GTMaterial> validator) {
        return new MaterialPrefix(
                name,
                tabLabel,
                validator,
                null,
                null,
                false,
                explicitWeight,
                displayPrefix,
                displaySuffix,
                textureNamespace,
                texturePath);
    }

    private static MaterialPrefix def(String name, String displayName, Predicate<GTMaterial> validator) {
        return new MaterialPrefix(name, displayName, validator, null, null, false);
    }

    private static MaterialPrefix def(
            String name, String displayName, Predicate<GTMaterial> validator, boolean hiddenFromCreative) {
        return new MaterialPrefix(name, displayName, validator, null, null, hiddenFromCreative);
    }

    private static MaterialPrefix tex(
            String name, String displayName, String textureFileName, Predicate<GTMaterial> validator) {
        return new MaterialPrefix(name, displayName, validator, null, textureFileName, false);
    }

    private static MaterialPrefix child(String name, String displayName, MaterialPrefix parent) {
        return new MaterialPrefix(name, displayName, m -> true, parent, null, parent.hiddenFromCreative);
    }

    /** Forge registry path segment: {@code gemChipped}  -> {@code gem_chipped}, {@code dust}  -> {@code dust}. */
    public static String camelToSnake(String id) {
        StringBuilder sb = new StringBuilder(id.length() + 4);
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0) {
                    sb.append('_');
                }
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Amount of material (in {@link GTValues#U} units) represented by one item of this prefix. */
    public long getMaterialWeight() {
        if (explicitWeight != null) return explicitWeight;
        return switch (registryName) {
            // GT6 OP.pipe* associations, independent of flow capacity and restrictive steel rings.
            case "pipe_tiny" -> GTValues.U / 2;
            case "pipe_medium", "pipe_restrictive_medium" -> GTValues.U * 3;
            case "pipe_large", "pipe_restrictive_large" -> GTValues.U * 6;
            case "pipe_huge", "pipe_quadruple", "pipe_restrictive_huge" -> GTValues.U * 12;
            case "pipe_nonuple" -> GTValues.U * 9;
            // dusts
            case "dust_small" -> GTValues.U4;
            case "dust_tiny", "nugget" -> GTValues.U9;
            case "dust_div72" -> GTValues.U72;
            case "unit" -> GTValues.U;
            // ore processing
            case "crushed" -> GTValues.U * 9 / 8;
            case "crushed_tiny" -> GTValues.U / 8;
            case "raw_ore_chunk" -> GTValues.U72 * 27;
            case "chunk", "rubble" -> GTValues.U * 2;
            case "pebbles" -> GTValues.U * 3;
            case "clump", "reduced", "crystalline", "clean_gravel", "dirty_gravel", "crystal" -> GTValues.U;
            case "cluster" -> GTValues.U * 3;
            case "crushed_purified" -> GTValues.U * 5 / 4;
            case "crushed_purified_tiny" -> GTValues.U72 * 10;
            case "crushed_centrifuged" -> GTValues.U * 11 / 8;
            case "crushed_centrifuged_tiny" -> GTValues.U72 * 11;
            case "rock_gt" -> GTValues.U * 9 / 4;
            case "ore_dense" -> GTValues.U * 4;
            case "ore_vanillastone" -> GTValues.U * 2;
            case "ore_raw" -> GTValues.U * 2;
            // ingots/chunks
            case "chunk_gt" -> GTValues.U4;
            case "billet" -> GTValues.U3 * 2;
            case "ingot_double" -> GTValues.U * 2;
            case "ingot_triple" -> GTValues.U * 3;
            case "ingot_quadruple" -> GTValues.U * 4;
            case "ingot_quintuple" -> GTValues.U * 5;
            // rods / bolts / screws
            case "stick" -> GTValues.U2;
            case "stick_long" -> GTValues.U;
            case "bolt" -> GTValues.U / 8;
            case "screw" -> GTValues.U9;
            case "round" -> GTValues.U9;
            case "ring" -> GTValues.U4;
            case "spring_small" -> GTValues.U4;
            // wire / rail
            case "wire_fine" -> GTValues.U / 8;
            case "rail_gt" -> GTValues.U4;
            // plates / foil / lens
            case "foil" -> GTValues.U4;
            case "lens" -> GTValues.U * 3 / 4;
            case "plate_double" -> GTValues.U * 2;
            case "plate_triple" -> GTValues.U * 3;
            case "plate_quadruple" -> GTValues.U * 4;
            case "plate_quintuple" -> GTValues.U * 5;
            case "plate_dense" -> GTValues.U * 9;
            case "plate_gem_tiny" -> GTValues.U9;
            case "plate_tiny" -> GTValues.U9;
            // gems
            case "gem_chipped" -> GTValues.U4;
            case "gem_flawed" -> GTValues.U2;
            case "gem_flawless" -> GTValues.U * 2;
            case "gem_exquisite" -> GTValues.U * 4;
            case "gem_legendary" -> GTValues.U * 8;
            // OP183: one boule contains four material units, not the generic one-unit fallback.
            case "boule_gt" -> GTValues.U * 4;
            // misc
            case "scrap_gt" -> GTValues.U9;
            // gears / rotor
            case "gear_gt" -> GTValues.U * 4;
            case "gear_gt_small" -> GTValues.U;
            case "rotor" -> GTValues.U * 4 + GTValues.U4;
            // tool heads — finished (machined, material loss from filing)
            case "tool_head_sword", "tool_head_hoe", "tool_head_saw" -> GTValues.U * 2 - GTValues.U9;
            case "tool_head_shovel", "tool_head_spade" -> GTValues.U - GTValues.U9;
            case "tool_head_universal_spade" -> GTValues.U - GTValues.U9 * 2;
            case "tool_head_axe" -> GTValues.U * 3 - GTValues.U9;
            case "tool_head_axe_double" -> GTValues.U * 5 - GTValues.U9 * 2;
            case "tool_head_hammer" -> GTValues.U * 6;
            case "tool_head_file", "tool_head_raw_chisel" -> GTValues.U2 * 3;
            case "tool_head_chisel" -> GTValues.U2 * 3 - GTValues.U9;
            case "tool_head_wrench" -> GTValues.U * 4;
            // OP250: the construction head has the same primary amount as a finished pickaxe.
            case "tool_head_pickaxe", "tool_head_sense", "tool_head_construction_pickaxe" -> GTValues.U9 * 26;
            // OP gives the builder's wand cap a whole unit, unlike the other pickaxe-shaped heads.
            case "tool_head_builderwand" -> GTValues.U;
            case "tool_head_plow" -> GTValues.U9 * 35;
            case "tool_head_arrow" -> GTValues.U9;
            case "tool_head_buzz_saw", "tool_head_drill" -> GTValues.U * 4;
            case "tool_head_chainsaw" -> GTValues.U * 2;
            case "tool_head_pickaxe_gem" -> GTValues.U;
            // tool heads — raw (unmachined, still have sprue material)
            case "tool_head_raw_sword", "tool_head_raw_hoe", "tool_head_raw_saw" -> GTValues.U * 2;
            case "tool_head_raw_shovel", "tool_head_raw_spade" -> GTValues.U;
            case "tool_head_raw_universal_spade" -> GTValues.U - GTValues.U9;
            case "tool_head_raw_axe" -> GTValues.U * 3;
            case "tool_head_raw_axe_double" -> GTValues.U * 5;
            case "tool_head_raw_pickaxe", "tool_head_raw_sense" -> GTValues.U * 3;
            case "tool_head_raw_plow" -> GTValues.U * 4;
            case "tool_head_raw_arrow" -> GTValues.U / 8;
            // casing
            case "item_casing" -> GTValues.U2;
            // projectiles
            case "arrow_gt_wood", "arrow_gt_plastic", "bullet_gt_small" -> GTValues.U9;
            case "bullet_gt_medium" -> GTValues.U9 * 2;
            case "bullet_gt_large" -> GTValues.U3;
            default -> GTValues.U;
        };
    }

    public String getRegistryName() {
        return registryName;
    }

    public boolean isHiddenFromCreative() {
        return hiddenFromCreative;
    }

    private MaterialPrefix scannable() {
        this.scannable = true;
        return this;
    }

    private MaterialPrefix simplifiable() {
        this.simplifiable = true;
        return this;
    }

    /** Whether the Molecular Scanner accepts this item form. */
    public boolean isScannable() {
        return scannable;
    }

    /** Whether the Generifier simplifies this item form to its target material. */
    public boolean isSimplifiable() {
        return simplifiable;
    }

    /** GT6 {@code OreDictPrefix.mHeatDamage}: contact damage for a carried material form. */
    public float heatDamage() {
        return heatDamage;
    }

    public String getName() {
        return name;
    }

    public String getDisplayName() {
        return displayName;
    }

    /** English text before the material name. Empty for a built-in prefix. */
    public String displayPrefix() {
        return displayPrefixText == null ? "" : displayPrefixText;
    }

    /** English text after the material name. Empty for a built-in prefix. */
    public String displaySuffix() {
        return displaySuffixText == null ? "" : displaySuffixText;
    }

    public boolean isAddon() {
        return textureNamespace != null;
    }

    /** Registry namespace of the generated items. Built-in forms stay {@code gt6ce}. */
    public String itemNamespace() {
        return textureNamespace == null ? GregTechIdentity.MOD_ID : textureNamespace;
    }

    public String textureNamespace() {
        return textureNamespace;
    }

    public String addonTexturePath() {
        return texturePath;
    }

    public boolean isValidFor(GTMaterial material) {
        if (material == null) return false;
        // OP uses EMPTY for arrow shafts, powder-filled bullet casings, the empty glass tube
        // (`OP` forces the gem pickaxe head item for MT.Empty as well), not for press molds.
        if (material.getName().equals("Empty")) return hasEmptyForm();
        if (material.has(MaterialProperty.HIDDEN)) return false;
        if (!validator.test(material)) return false;
        return parent == null || parent.isValidFor(material);
    }

    public boolean hasEmptyAmmunitionForm() {
        return this == arrowGtWood
                || this == arrowGtPlastic
                || this == bulletGtSmall
                || this == bulletGtMedium
                || this == bulletGtLarge;
    }

    /** Empty-material ammunition and the forced empty gem pickaxe head ({@code OP}). */
    public boolean hasEmptyForm() {
        return hasEmptyAmmunitionForm() || this == toolHeadPickaxeGem;
    }

    public String getItemId(GTMaterial material) {
        return registryName + "_" + material.getName().toLowerCase();
    }

    public String getTagPath(GTMaterial material) {
        return registryName + "s/" + material.getName().toLowerCase();
    }

    /** PNG file name inside a material icon set folder (without {@code _overlay}), always lowercase for 1.20.1. */
    public String getTextureFileName() {
        if (textureFileName != null) {
            return textureFileName.toLowerCase(java.util.Locale.ROOT);
        }
        return name.toLowerCase(java.util.Locale.ROOT);
    }
}
