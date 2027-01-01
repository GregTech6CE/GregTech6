package gregtech.content.data;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.MaterialSentinels;
import gregtech.content.data.generated.MaterialForms;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.WoodMaterials;
import gregtech.content.tool.ElectricToolCatalog;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Item form prefix, analogous to GregTech {@code OreDictPrefix}.
 * <p>
 * Prefixes registered in GT6 {@code Loader_Items} are declared here in dependency order
 * (parent prefixes before children).
 */
public final class MaterialPrefix {
    // Declaring constants must not publish them to readers before DATA.
    static final Map<String, MaterialPrefix> BUILT_INS = new LinkedHashMap<>();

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

    private static Predicate<GTMaterial> form(String name) {
        return m -> MaterialForms.has(m, name);
    }

    private static final Predicate<GTMaterial> HAS_DUST = form("DUSTS").or(form("DIRTY_DUSTS"));
    private static final Predicate<GTMaterial> HAS_ORE_PROCESSING = form("ORES").or(form("ORE_PROCESSING"));
    /** GT6 {@code OP.crushed*} excludes materials carrying {@code NO_CRUSHED_FORMS}. */
    private static final Predicate<GTMaterial> HAS_CRUSHED = HAS_ORE_PROCESSING.and(
            m -> !MaterialInfoRegistry.hasProcessingFlag(m, MaterialProcessingFlag.NO_CRUSHED_FORMS));

    private static final Predicate<GTMaterial> HAS_GEM = form("GEMS");
    /** GT6 {@code OP} graded-gem predicate: {@code new And(gem, TRANSPARENT, CRYSTAL, PEARL.NOT)}. */
    private static final Predicate<GTMaterial> HAS_GRADED_GEM =
            HAS_GEM.and(m -> MaterialInfoRegistry.hasProcessingFlag(m, MaterialProcessingFlag.GRADED_GEM));

    private static final Predicate<GTMaterial> HAS_PARTS = form("PARTS");
    /** GT6 {@code OP.java:212}: {@code new And(PARTS, new Or(STRETCHY, BOUNCY, BRITTLE.NOT))}. */
    private static final Predicate<GTMaterial> HAS_SPRING =
            HAS_PARTS.and(m -> MaterialInfoRegistry.hasProcessingFlag(m, MaterialProcessingFlag.STRETCHY)
                    || MaterialInfoRegistry.hasProcessingFlag(m, MaterialProcessingFlag.BOUNCY)
                    || !MaterialInfoRegistry.hasProcessingFlag(m, MaterialProcessingFlag.BRITTLE));

    private static final Predicate<GTMaterial> TOOL_HEAD_1 = form("TOOL_HEADS");
    private static final Predicate<GTMaterial> TOOL_HEAD_2 = form("MACHINE_TOOL_HEADS");
    private static final Predicate<GTMaterial> ELECTRIC_TOOL_HEAD = TOOL_HEAD_2.and(ElectricToolCatalog::validMaterial);
    private static final Predicate<GTMaterial> HAS_PROJECTILES = form("PROJECTILES");

    static {
        dust = def("dust", "Dust", HAS_DUST).scannable().simplifiable();
        dustSmall = child("dustSmall", "Small Dust", dust).simplifiable();
        dustTiny = child("dustTiny", "Tiny Dust", dust).simplifiable();
        dustDiv72 = child("dustDiv72", "1/72 Dust", dust).simplifiable();
        // Unit marker items exist for every material (recipe display / JEI bookkeeping) and never in creative.
        unit = def("unit", "Unit", m -> true, true);
        crushed = def("crushed", "Crushed Ore", HAS_CRUSHED);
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
        rockGt = def("rockGt", "Rock", HAS_ORE_PROCESSING.or(form("rockGt")));

        // GT6 OP graded gems require TRANSPARENT && CRYSTAL && !PEARL (GRADED_GEM),
        // plus explicit forced gemChipped/gemFlawed forms (Ice, Salt, Sylvite, IodineSalt, Firestone, Sugar).
        gemChipped = def("gemChipped", "Chipped Gem", HAS_GRADED_GEM.or(form("gemChipped")))
                .simplifiable();
        gemFlawed = def("gemFlawed", "Flawed Gem", HAS_GRADED_GEM.or(form("gemFlawed")))
                .simplifiable();
        gem = def("gem", "Gem", HAS_GEM.or(form("gem"))).scannable().simplifiable();
        gemFlawless =
                def("gemFlawless", "Flawless Gem", HAS_GRADED_GEM).scannable().simplifiable();
        gemExquisite =
                def("gemExquisite", "Exquisite Gem", HAS_GRADED_GEM).scannable().simplifiable();
        gemLegendary =
                def("gemLegendary", "Legendary Gem", HAS_GRADED_GEM).scannable().simplifiable();
        bouleGt = def("bouleGt", "Boule", form("bouleGt"), true).scannable().simplifiable();

        ingot = def("ingot", "Ingot", form("INGOTS")).scannable().simplifiable();
        nugget = child("nugget", "Nugget", ingot).simplifiable();
        chunkGt = child("chunkGt", "Chunk", ingot).simplifiable();
        billet = child("billet", "Billet", ingot).simplifiable();
        ingotDouble = def("ingotDouble", "Double Ingot", form("MULTIINGOTS"))
                .scannable()
                .simplifiable();
        ingotTriple = def("ingotTriple", "Triple Ingot", form("MULTIINGOTS"))
                .scannable()
                .simplifiable();
        ingotQuadruple = def("ingotQuadruple", "Quadruple Ingot", form("MULTIINGOTS"))
                .scannable()
                .simplifiable();
        ingotQuintuple = def("ingotQuintuple", "Quintuple Ingot", form("MULTIINGOTS"))
                .scannable()
                .simplifiable();

        plateGem = def("plateGem", "Gem Plate", form("plateGem")).scannable().simplifiable();
        plateGemTiny = child("plateGemTiny", "Tiny Gem Plate", plateGem).simplifiable();
        plate = def("plate", "Plate", form("PLATES")).scannable().simplifiable();
        plateTiny = tex(
                        "plateTiny",
                        "Tiny Plate",
                        "plateTiny",
                        m -> plate.isValidFor(m) || MaterialForms.has(m, "plateTiny"))
                .simplifiable();
        plateDouble = def("plateDouble", "Double Plate", form("MULTIPLATES"))
                .scannable()
                .simplifiable();
        plateTriple = def("plateTriple", "Triple Plate", form("MULTIPLATES"))
                .scannable()
                .simplifiable();
        plateQuadruple = def("plateQuadruple", "Quadruple Plate", form("MULTIPLATES"))
                .scannable()
                .simplifiable();
        plateQuintuple = def("plateQuintuple", "Quintuple Plate", form("MULTIPLATES"))
                .scannable()
                .simplifiable();
        plateDense = def("plateDense", "Dense Plate", form("DENSEPLATES"))
                .scannable()
                .simplifiable();
        plateCurved = child("plateCurved", "Curved Plate", plate).scannable().simplifiable();
        foil = def("foil", "Foil", form("FOILS")).simplifiable();

        scrapGt = def("scrapGt", "Scrap", HAS_DUST.or(form("INGOTS")).or(HAS_GEM), true)
                .simplifiable();
        oreDense = def("oreDense", "Dense Ore", m -> false, true);
        oreVanillastone = def("oreVanillastone", "Stone Ore", m -> false, true);
        oreRaw = tex("oreRaw", "Raw Ore", "oreraw", HAS_ORE_PROCESSING);

        stick = def("stick", "Rod", form("STICKS")).simplifiable();
        stickLong = child("stickLong", "Long Rod", stick).scannable().simplifiable();
        bolt = child("bolt", "Bolt", stick).simplifiable();
        screw = child("screw", "Screw", bolt).simplifiable();
        gearGt = def("gearGt", "Gear", HAS_PARTS).scannable().simplifiable();
        gearGtSmall = child("gearGtSmall", "Small Gear", gearGt).scannable().simplifiable();
        ring = def("ring", "Ring", HAS_PARTS).simplifiable();
        chain = child("chain", "Chain", ring).scannable().simplifiable();
        spring = def("spring", "Spring", HAS_SPRING).scannable().simplifiable();
        springSmall = child("springSmall", "Small Spring", spring).simplifiable();

        rotor = def("rotor", "Rotor", HAS_PARTS).scannable().simplifiable();
        lens = def("lens", "Lens", form("LENSES").or(form("lens"))).simplifiable();
        round = def("round", "Round", form("round")).simplifiable();
        itemCasing = tex("itemCasing", "Item Casing", "casingsmall", HAS_PARTS).simplifiable();
        wireFine = def("wireFine", "Fine Wire", form("WIRES")).simplifiable();
        minecartWheels = def("minecartWheels", "Minecart Wheels", HAS_PARTS.and(m -> m.has(MaterialProperty.SMITHABLE)))
                .scannable()
                .simplifiable();
        railGt = def("railGt", "Rail", form("RAILS")).simplifiable();

        toolHeadSword = def("toolHeadSword", "Sword Blade", TOOL_HEAD_1).scannable();
        toolHeadRawSword =
                child("toolHeadRawSword", "Raw Sword Blade", toolHeadSword).scannable();
        toolHeadPickaxe = def("toolHeadPickaxe", "Pickaxe Head", TOOL_HEAD_1).scannable();
        toolHeadRawPickaxe =
                child("toolHeadRawPickaxe", "Raw Pickaxe Head", toolHeadPickaxe).scannable();
        // GT6 OP.toolHeadPickaxeGem: new And(gemFlawed, typemin(1)); Empty is handled by hasEmptyForm().
        toolHeadPickaxeGem = def(
                        "toolHeadPickaxeGem", "Gem Pickaxe Head", m -> gemFlawed.isValidFor(m) && TOOL_HEAD_1.test(m))
                // ANY.Iron targets MT.Fe, not the WroughtIron group member.
                .composite(GTValues.U, new FixedComponent("base", () -> Materials.Iron, GTValues.U9 * 26))
                .emptyForm(EmptyForm.PLACEHOLDER)
                .scannable();
        // GT6 OP.toolHeadConstructionPickaxe: new And(toolHeadPickaxe, typemin(2)).
        toolHeadConstructionPickaxe = def(
                        "toolHeadConstructionPickaxe",
                        "Construction Pickaxe Head",
                        m -> toolHeadPickaxe.isValidFor(m) && TOOL_HEAD_2.test(m))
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
        // GT6 OP.toolHeadAxeDouble: new And(toolHeadAxe, typemin(2)).
        toolHeadAxeDouble = def(
                        "toolHeadAxeDouble", "Double Axe Head", m -> toolHeadAxe.isValidFor(m) && TOOL_HEAD_2.test(m))
                .scannable();
        toolHeadRawAxeDouble = child("toolHeadRawAxeDouble", "Raw Double Axe Head", toolHeadAxeDouble)
                .scannable();
        toolHeadHoe = def("toolHeadHoe", "Hoe Head", TOOL_HEAD_1).scannable();
        toolHeadRawHoe = child("toolHeadRawHoe", "Raw Hoe Head", toolHeadHoe).scannable();
        toolHeadHammer =
                def("toolHeadHammer", "Hammer Head", form("toolHeadHammer")).scannable();
        toolHeadFile = def("toolHeadFile", "File Head", TOOL_HEAD_2).scannable();
        toolHeadChisel = def("toolHeadChisel", "Chisel Head", TOOL_HEAD_2).scannable();
        toolHeadRawChisel =
                child("toolHeadRawChisel", "Raw Chisel Head", toolHeadChisel).scannable();
        toolHeadSaw = def("toolHeadSaw", "Saw Blade", TOOL_HEAD_2).scannable();
        toolHeadRawSaw = child("toolHeadRawSaw", "Raw Saw Blade", toolHeadSaw).scannable();
        toolHeadDrill = def("toolHeadDrill", "Drill Head", ELECTRIC_TOOL_HEAD)
                .composite(GTValues.U * 4, new FixedComponent("base", () -> Materials.Steel, GTValues.U * 4))
                .scannable();
        toolHeadChainsaw = def("toolHeadChainsaw", "Chainsaw Head", ELECTRIC_TOOL_HEAD)
                .composite(GTValues.U * 2, new FixedComponent("base", () -> Materials.Steel, GTValues.U * 9 / 2))
                .scannable();
        toolHeadWrench = def("toolHeadWrench", "Wrench Head", ELECTRIC_TOOL_HEAD)
                .composite(
                        GTValues.U * 4,
                        new FixedComponent("base", () -> Materials.Steel, GTValues.U4 + GTValues.U9 * 2))
                .scannable();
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
        toolHeadBuzzSaw =
                def("toolHeadBuzzSaw", "Buzz Saw Blade", ELECTRIC_TOOL_HEAD).scannable();
        toolHeadArrow =
                def("toolHeadArrow", "Arrow Head", form("toolHeadArrow")).scannable();
        toolHeadRawArrow = child("toolHeadRawArrow", "Raw Arrow Head", toolHeadArrow);

        // GT6 OP.arrowGtWood / OP.arrowGtPlastic: new Or(toolHeadArrow, EMPTY); Empty is handled by hasEmptyForm().
        arrowGtWood = child("arrowGtWood", "Wood Arrow", toolHeadArrow)
                .composite(GTValues.U9, new FixedComponent("shaft", () -> WoodMaterials.Wood, GTValues.U2))
                .emptyForm(EmptyForm.AMMUNITION)
                .simplifiable();
        arrowGtPlastic = child("arrowGtPlastic", "Plastic Arrow", toolHeadArrow)
                .composite(GTValues.U9, new FixedComponent("shaft", () -> Materials.Plastic, GTValues.U2))
                .emptyForm(EmptyForm.AMMUNITION)
                .simplifiable();
        bulletGtSmall = def("bulletGtSmall", "Small Bullet", HAS_PROJECTILES).bullet(GTValues.U9);
        bulletGtMedium = def("bulletGtMedium", "Medium Bullet", HAS_PROJECTILES).bullet(GTValues.U9 * 2);
        bulletGtLarge = def("bulletGtLarge", "Large Bullet", HAS_PROJECTILES).bullet(GTValues.U3);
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
    }

    /** Verifies the built-in item declarations before publication. */
    public static void bootstrap() {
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
    /** Primary amount for composite and addon prefixes; other prefixes use the weight switch. */
    private Long explicitWeight;

    private List<FixedComponent> fixedComponents = List.of();
    private EmptyForm emptyForm = EmptyForm.NONE;

    private enum EmptyForm {
        NONE,
        PLACEHOLDER,
        AMMUNITION
    }

    /** Resolve lazily: prefix definitions can load before the material catalog is installed. */
    public record FixedComponent(String role, Supplier<GTMaterial> source, long amount) {
        public GTMaterial material() {
            return source.get().resolve();
        }
    }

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
        BUILT_INS.put(name, this);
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
        var prefix = new MaterialPrefix(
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
        PrefixRegistry.register(prefix);
        return prefix;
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

    /** Primary amount (in {@link GTValues#U} units) before merging any same-material fixed components. */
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
            // OP250: the construction head has the same primary amount as a finished pickaxe.
            case "tool_head_pickaxe", "tool_head_sense", "tool_head_construction_pickaxe" -> GTValues.U9 * 26;
            // OP gives the builder's wand cap a whole unit, unlike the other pickaxe-shaped heads.
            case "tool_head_builderwand" -> GTValues.U;
            case "tool_head_plow" -> GTValues.U9 * 35;
            case "tool_head_arrow" -> GTValues.U9;
            case "tool_head_buzz_saw" -> GTValues.U * 4;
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

    private MaterialPrefix composite(long primaryAmount, FixedComponent... components) {
        explicitWeight = primaryAmount;
        fixedComponents = List.of(components);
        return this;
    }

    private MaterialPrefix emptyForm(EmptyForm form) {
        emptyForm = form;
        return this;
    }

    private MaterialPrefix bullet(long amount) {
        return composite(
                        amount,
                        new FixedComponent("casing", () -> Materials.Brass, amount),
                        new FixedComponent("propellant", () -> Materials.Gunpowder, amount))
                .emptyForm(EmptyForm.AMMUNITION)
                .simplifiable();
    }

    public List<FixedComponent> fixedComponents() {
        return fixedComponents;
    }

    /** Empty ammunition retains its shaft or filled casing; a placeholder has no physical parts. */
    public List<FixedComponent> fixedComponents(GTMaterial primary) {
        if (primary == MaterialSentinels.EMPTY && hasEmptyAmmunitionForm()) return fixedComponents;
        return primary != null && primary.isValid() ? fixedComponents : List.of();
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
        return emptyForm == EmptyForm.AMMUNITION;
    }

    /** Empty-material ammunition and the forced empty gem pickaxe head ({@code OP}). */
    public boolean hasEmptyForm() {
        return emptyForm != EmptyForm.NONE;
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
