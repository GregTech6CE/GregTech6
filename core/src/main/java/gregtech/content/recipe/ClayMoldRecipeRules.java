package gregtech.content.recipe;

import gregtech.content.recipe.ClayMoldCatalog.Form;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Clay mold recipes: the forming recipe, the {@code reclaim_*} recovery rows and the {@code imprint_*}
 * rows that copy a shape into a mold.
 *
 * <p>Imprints come in two shapes. A source that is not cast per material imprints from one item or tag
 * and needs a row of its own ({@link #SINGLE_IMPRINTS}); a source that is cast per material family
 * shares one template over the sixteen families in {@link #FAMILIES}, so the numeric id stays the same
 * and only the family suffix changes. The recovery rows follow {@link ClayMoldCatalog#RAW}, which keeps
 * the pack in step with the molds the mod actually registers.</p>
 *
 * <p>Ids keep their original numeric spelling because {@code OvenRecipeBridge} recognises the
 * {@code clay_molds/imprint_} prefix.</p>
 */
public final class ClayMoldRecipeRules {
    private ClayMoldRecipeRules() {}

    /** Recipe folder shared by every row. */
    public static final String DIRECTORY = "clay_molds";

    /** The empty mold every imprint starts from. */
    public static final String MOLD = "gt6ce:clay_mold";

    private static final String MOLD_SPEC = "item:" + MOLD;
    private static final String CLAY_BALL = "minecraft:clay_ball";
    private static final String TOOL_SHAPELESS = "gt6ce:tool_shapeless";
    private static final String VANILLA_SHAPELESS = "minecraft:crafting_shapeless";

    /** One ingredient of a shaped recipe: {@code item:<id>} or {@code tag:<id>}. */
    public record Key(char symbol, String spec) {}

    /**
     * One published recipe; {@code path} is relative to {@link #DIRECTORY}. Shapeless rows
     * list fixed ingredients first, then one slot for each material form. {@code count} is
     * {@code null} where the original JSON leaves the result count implicit.
     */
    public record Recipe(
            String path,
            String type,
            Boolean allowMirror,
            List<String> pattern,
            List<Key> key,
            List<String> ingredients,
            List<Form> forms,
            String result,
            Integer count) {
        public boolean shaped() {
            return pattern != null;
        }
    }

    /**
     * The sixteen material families a numeric imprint id expands over, in registration order. Spellings
     * match {@link ClayMoldCatalog.Form}; ids use the lower case form.
     */
    private static final List<String> FAMILIES = List.of(
            "AnyCu",
            "AnyIron",
            "AnyStone",
            "AnyWax",
            "AnyWoodPlastic",
            "ArsenicBronze",
            "ArsenicCopper",
            "Au",
            "Bi",
            "BismuthBronze",
            "Brass",
            "Bronze",
            "Glass",
            "Pb",
            "Sn",
            "Zn");

    private record Family(int id, String result, String extra, List<String> forms) {}

    private static Recipe single(int id, String result, String... ingredients) {
        var sources = new ArrayList<String>();
        sources.add(MOLD_SPEC);
        sources.addAll(List.of(ingredients));
        return imprint(id, "all", result, sources, List.of());
    }

    private static Recipe anyMaterial(int id, String result, String... prefixes) {
        var forms = java.util.Arrays.stream(prefixes)
                .map(prefix -> new Form(prefix, "all"))
                .toList();
        return imprint(id, "all", result, List.of(MOLD_SPEC), forms);
    }

    private static Recipe imprint(int id, String suffix, String result, List<String> inputs, List<Form> forms) {
        return new Recipe(
                DIRECTORY + "/imprint_" + id + "_" + suffix,
                TOOL_SHAPELESS,
                null,
                null,
                null,
                List.copyOf(inputs),
                forms,
                result,
                1);
    }

    private static Family family(int id, String result, String extra, String... forms) {
        return new Family(id, result, extra, List.of(forms));
    }

    /** The empty mold: clay balls around a rolling pin and a knife. */
    private static final Recipe FORMING = new Recipe(
            DIRECTORY + "/form_clay_mold",
            "gt6ce:tool_shaped",
            false,
            List.of("C C", "CCC", "k R"),
            List.of(
                    new Key('C', "tag:gt6ce:clay_balls"),
                    new Key('k', "tag:forge:tools/knife"),
                    new Key('R', "tag:forge:tools/rolling_pin")),
            null,
            List.of(),
            MOLD,
            null);

    /** Imprints that need no separate row per material family. */
    private static final List<Recipe> SINGLE_IMPRINTS = List.of(
            imprint(137, "all", "gt6ce:clay_ingot_mold", List.of(MOLD_SPEC), List.of(new Form("ingot", "Brick"))),
            single(138, "gt6ce:clay_plate_mold", "tag:forge:glass_panes"),
            single(139, "gt6ce:clay_plate_mold", "tag:minecraft:planks"),
            single(140, "gt6ce:clay_arrow_mold", "item:minecraft:flint"),
            single(141, "gt6ce:clay_arrow_mold", "item:minecraft:arrow"),
            single(142, "gt6ce:clay_sword_mold", "item:minecraft:wooden_sword"),
            single(143, "gt6ce:clay_pickaxe_mold", "item:minecraft:wooden_pickaxe"),
            single(144, "gt6ce:clay_shovel_mold", "item:minecraft:wooden_shovel"),
            single(145, "gt6ce:clay_axe_mold", "item:minecraft:wooden_axe"),
            single(146, "gt6ce:clay_hoe_mold", "item:minecraft:wooden_hoe"),
            single(147, "gt6ce:clay_sword_mold", "item:minecraft:stone_sword"),
            single(148, "gt6ce:clay_pickaxe_mold", "item:minecraft:stone_pickaxe"),
            single(149, "gt6ce:clay_shovel_mold", "item:minecraft:stone_shovel"),
            single(150, "gt6ce:clay_axe_mold", "item:minecraft:stone_axe"),
            single(151, "gt6ce:clay_hoe_mold", "item:minecraft:stone_hoe"),
            single(152, "gt6ce:clay_file_mold", "tag:forge:glass_panes", "tag:forge:glass_panes"),
            single(153, "gt6ce:clay_file_mold", "tag:minecraft:planks", "tag:minecraft:planks"),
            single(154, "gt6ce:clay_file_mold", "item:gt6ce:tool_file"),
            single(155, "gt6ce:clay_sword_mold", "item:gt6ce:tool_sword"),
            single(156, "gt6ce:clay_pickaxe_mold", "item:gt6ce:tool_pickaxe"),
            single(157, "gt6ce:clay_pickaxe_mold", "item:gt6ce:tool_gem_tipped_pickaxe"),
            single(158, "gt6ce:clay_pickaxe_mold", "item:gt6ce:tool_construction_pick"),
            single(159, "gt6ce:clay_spade_mold", "item:gt6ce:tool_spade"),
            single(160, "gt6ce:clay_shovel_mold", "item:gt6ce:tool_shovel"),
            single(161, "gt6ce:clay_universal_spade_mold", "item:gt6ce:tool_universal_spade"),
            single(162, "gt6ce:clay_axe_mold", "item:gt6ce:tool_axe"),
            single(163, "gt6ce:clay_double_axe_mold", "item:gt6ce:tool_double_axe"),
            single(164, "gt6ce:clay_saw_mold", "item:gt6ce:tool_saw"),
            single(165, "gt6ce:clay_hammer_mold", "item:gt6ce:tool_soft_hammer"),
            single(166, "gt6ce:clay_hammer_mold", "item:gt6ce:tool_hammer"),
            single(167, "gt6ce:clay_screwdriver_mold", "item:gt6ce:tool_screwdriver"),
            single(168, "gt6ce:clay_chisel_mold", "item:gt6ce:tool_chisel"),
            single(169, "gt6ce:clay_hoe_mold", "item:gt6ce:tool_hoe"),
            single(170, "gt6ce:clay_sense_mold", "item:gt6ce:tool_sense"),
            single(171, "gt6ce:clay_plow_mold", "item:gt6ce:tool_plow"),
            single(172, "gt6ce:clay_builders_wand_mold", "item:gt6ce:tool_builder_wand"),
            anyMaterial(175, "gt6ce:clay_sword_mold", "toolHeadSword"),
            anyMaterial(176, "gt6ce:clay_sword_mold", "toolHeadRawSword"),
            anyMaterial(177, "gt6ce:clay_pickaxe_mold", "toolHeadPickaxe"),
            anyMaterial(178, "gt6ce:clay_pickaxe_mold", "toolHeadRawPickaxe"),
            anyMaterial(179, "gt6ce:clay_spade_mold", "toolHeadSpade"),
            anyMaterial(180, "gt6ce:clay_spade_mold", "toolHeadRawSpade"),
            anyMaterial(181, "gt6ce:clay_shovel_mold", "toolHeadShovel"),
            anyMaterial(182, "gt6ce:clay_shovel_mold", "toolHeadRawShovel"),
            anyMaterial(183, "gt6ce:clay_universal_spade_mold", "toolHeadUniversalSpade"),
            anyMaterial(184, "gt6ce:clay_universal_spade_mold", "toolHeadRawUniversalSpade"),
            anyMaterial(185, "gt6ce:clay_axe_mold", "toolHeadAxe"),
            anyMaterial(186, "gt6ce:clay_axe_mold", "toolHeadRawAxe"),
            anyMaterial(187, "gt6ce:clay_double_axe_mold", "toolHeadAxe", "toolHeadAxe"),
            anyMaterial(188, "gt6ce:clay_double_axe_mold", "toolHeadRawAxe", "toolHeadRawAxe"),
            anyMaterial(189, "gt6ce:clay_double_axe_mold", "toolHeadAxeDouble"),
            anyMaterial(190, "gt6ce:clay_double_axe_mold", "toolHeadRawAxeDouble"),
            anyMaterial(191, "gt6ce:clay_saw_mold", "toolHeadSaw"),
            anyMaterial(192, "gt6ce:clay_saw_mold", "toolHeadRawSaw"),
            anyMaterial(193, "gt6ce:clay_hammer_mold", "toolHeadHammer"),
            anyMaterial(194, "gt6ce:clay_file_mold", "toolHeadFile"),
            anyMaterial(195, "gt6ce:clay_screwdriver_mold", "toolHeadScrewdriver"),
            anyMaterial(196, "gt6ce:clay_chisel_mold", "toolHeadChisel"),
            anyMaterial(197, "gt6ce:clay_chisel_mold", "toolHeadRawChisel"),
            anyMaterial(198, "gt6ce:clay_arrow_mold", "toolHeadArrow"),
            anyMaterial(199, "gt6ce:clay_arrow_mold", "toolHeadRawArrow"),
            anyMaterial(200, "gt6ce:clay_arrow_mold", "arrowGtWood"),
            anyMaterial(201, "gt6ce:clay_arrow_mold", "arrowGtPlastic"),
            anyMaterial(202, "gt6ce:clay_hoe_mold", "toolHeadHoe"),
            anyMaterial(203, "gt6ce:clay_hoe_mold", "toolHeadRawHoe"),
            anyMaterial(204, "gt6ce:clay_sense_mold", "toolHeadSense"),
            anyMaterial(205, "gt6ce:clay_sense_mold", "toolHeadRawSense"),
            anyMaterial(206, "gt6ce:clay_plow_mold", "toolHeadPlow"),
            anyMaterial(207, "gt6ce:clay_plow_mold", "toolHeadRawPlow"),
            anyMaterial(208, "gt6ce:clay_builders_wand_mold", "toolHeadBuilderwand"));

    /** One row per material family, keeping repeated forms in separate slots. */
    private static final List<Family> FAMILY_IMPRINTS = List.of(
            family(212, "gt6ce:clay_ingot_mold", null, "ingot"),
            family(213, "gt6ce:clay_billet_mold", null, "billet"),
            family(214, "gt6ce:clay_chunk_mold", null, "chunkGt"),
            family(215, "gt6ce:clay_nugget_mold", null, "nugget"),
            family(216, "gt6ce:clay_plate_mold", null, "plate"),
            family(217, "gt6ce:clay_plate_mold", null, "plateGem"),
            family(218, "gt6ce:clay_tiny_plate_mold", null, "plateTiny"),
            family(219, "gt6ce:clay_tiny_plate_mold", null, "plateGemTiny"),
            family(220, "gt6ce:clay_bolt_mold", null, "bolt"),
            family(221, "gt6ce:clay_rod_mold", null, "stick"),
            family(222, "gt6ce:clay_long_rod_mold", null, "stick", "stick"),
            family(223, "gt6ce:clay_long_rod_mold", null, "stickLong"),
            family(224, "gt6ce:clay_item_casing_mold", null, "casingSmall"),
            family(225, "gt6ce:clay_ring_mold", null, "ring"),
            family(226, "gt6ce:clay_gear_mold", null, "gearGt"),
            family(227, "gt6ce:clay_small_gear_mold", null, "gearGtSmall"),
            family(228, "gt6ce:clay_file_mold", null, "plate", "plate"),
            family(229, "gt6ce:clay_chisel_mold", "forge:glass_panes", "stick"),
            family(230, "gt6ce:clay_chisel_mold", "minecraft:planks", "stick"),
            family(231, "gt6ce:clay_chisel_mold", null, "plate", "stick"));

    /** All 422 rows: the forming recipe, both imprint halves and one recovery row per mold. */
    public static List<Recipe> recipes() {
        var recipes = new ArrayList<Recipe>(422);
        recipes.add(FORMING);
        recipes.addAll(SINGLE_IMPRINTS);
        for (var imprint : FAMILY_IMPRINTS) {
            var inputs = imprint.extra() == null ? List.of(MOLD_SPEC) : List.of(MOLD_SPEC, "tag:" + imprint.extra());
            for (var family : FAMILIES) {
                var forms = imprint.forms().stream()
                        .map(prefix -> new Form(prefix, family))
                        .toList();
                recipes.add(imprint(imprint.id(), family.toLowerCase(Locale.ROOT), imprint.result(), inputs, forms));
            }
        }
        for (var raw : ClayMoldCatalog.RAW) {
            recipes.add(new Recipe(
                    DIRECTORY + "/reclaim_" + raw.id(),
                    VANILLA_SHAPELESS,
                    null,
                    null,
                    null,
                    List.of("item:gt6ce:" + raw.id()),
                    List.of(),
                    CLAY_BALL,
                    5));
        }
        return List.copyOf(recipes);
    }
}
