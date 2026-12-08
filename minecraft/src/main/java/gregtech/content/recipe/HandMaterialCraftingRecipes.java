package gregtech.content.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.block.stone.StoneType;
import gregtech.content.block.stone.StoneVariant;
import gregtech.content.block.energy.ElectricWireBlock;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTWires;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.PrefixRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** GT6's hand-crafting rows that need material-specific tools (BlockStones:262,
 * Loader_Recipes_Vanilla:155-157, Loader_OreProcessing:150-194). */
public final class HandMaterialCraftingRecipes {
    private HandMaterialCraftingRecipes() {}

    private static final JsonElement SAW = tag("forge:tools/saw");
    private static final JsonElement FILE = tag("forge:tools/file");
    private static final JsonElement WRENCH = tag("forge:tools/wrench");
    private static final JsonElement WIRE_CUTTER = tag("forge:tools/wire_cutter");
    private static final JsonElement HAMMER = tag("forge:tools/hammer");

    public static Map<ResourceLocation, JsonObject> recipes() {
        var rows = new LinkedHashMap<ResourceLocation, JsonObject>();
        clayForms(rows);
        rocks(rows, GTMaterialRegistry.get("Stone"), new ItemStack(Items.COBBLESTONE));
        rocks(rows, GTMaterialRegistry.get("Granite"), new ItemStack(Items.GRANITE));
        rocks(rows, GTMaterialRegistry.get("Diorite"), new ItemStack(Items.DIORITE));
        rocks(rows, GTMaterialRegistry.get("Andesite"), new ItemStack(Items.ANDESITE));
        rocks(rows, GTMaterialRegistry.get("Basalt"), new ItemStack(Items.BASALT));
        rocks(rows, GTMaterialRegistry.get("Netherrack"), new ItemStack(Items.NETHERRACK));
        rocks(rows, GTMaterialRegistry.get("Endstone"), new ItemStack(Items.END_STONE));
        for (var type : StoneType.values()) {
            var block = GTBlocks.getStone(type, StoneVariant.COBBLE);
            if (block != null) rocks(rows, type.material(), new ItemStack(block));
        }
        var empty = GTMaterialRegistry.get("Empty");
        for (var material : GTMaterialRegistry.allMaterials()) {
            if (!material.isValid() || material.has(MaterialProperty.ANTIMATTER)) continue;
            // Loader_OreProcessing:181-192 shapeless rows. Their conditions are per row, not the
            // CraftFrom family's COATED.NOT, so they run before the coated filter.
            shapeless(rows, material, empty);
            machineCasings(rows, material);
            if (coated(material)) continue;
            handForms(rows, material);
            smallGear(rows, material);
            var bolt = mat("bolt", material);
            var screw = mat("screw", material);
            if (bolt.isEmpty() || screw.isEmpty()) continue;
            // Loader_OreProcessing:165 bolt -> screw.
            put(rows, "craft/screw/" + slug(material), List.of("fX", "X "),
                    Map.of("f", FILE, "X", form("bolt", material, bolt)), copy(screw, 1));
        }
        cables(rows);
        signalWires(rows);
        return Map.copyOf(rows);
    }

    private static void clayForms(Map<ResourceLocation, JsonObject> rows) {
        var rollingPin = item("gt6ce:tool_rolling_pin");
        DiggableRecipes.clayBalls().forEach((material, ball) -> {
            var plate = mat("plate", material);
            var curved = mat("plateCurved", material);
            if (plate.isEmpty() || ball.isEmpty()) return;
            // MultiItemFood's rolling-pin recipe, including all five colored clay balls.
            put(rows, "clay/plate/" + slug(material), List.of("R", "C"),
                    Map.of("R", rollingPin, "C", item(ball)), plate);
            if (!curved.isEmpty()) {
                putShapeless(rows, "clay/bend/" + slug(material), List.of(item(plate)), curved);
                put(rows, "clay/flatten/" + slug(material), List.of("R", "C"),
                        Map.of("R", rollingPin, "C", item(curved)), plate);
            }
        });
    }

    /**
     * Loader_OreProcessing:150-181 {@code OreProcessing_CraftFrom} hand rows. The transpiler keeps
     * only the machine maps, and this port had ported just the screw row, so every other prefix
     * conversion was missing from the workbench.
     */
    private static void handForms(Map<ResourceLocation, JsonObject> rows, GTMaterial material) {
        String m = slug(material);
        var plate = mat("plate", material);
        if (material.has(MaterialProperty.WOOD)) {
            var head = mat("toolHeadHammer", material);
            if (!head.isEmpty() && !plate.isEmpty()) {
                var cutting = new JsonArray();
                cutting.add(SAW);
                cutting.add(tag("forge:tools/axe"));
                put(rows, "craft/wooden_hammer_head/" + m, List.of("PP ", "PPg", "PPv"),
                        Map.of("P", form("plate", material, plate), "g", tag("forge:tools/hand_drill"), "v", cutting), head);
            }
        }
        var rotor = mat("rotor", material);
        var curved = mat("plateCurved", material);
        var rotorRing = mat("ring", material);
        var rotorScrew = mat("screw", material);
        if (material.has(MaterialProperty.SMITHABLE) && !rotor.isEmpty() && !curved.isEmpty() && !rotorRing.isEmpty() && !rotorScrew.isEmpty())
            put(rows, "craft/rotor/" + m, List.of("YhY", "TXf", "YdY"),
                    Map.of("Y", form("plateCurved", material, curved), "X", form("ring", material, rotorRing),
                            "h", HAMMER, "f", FILE, "d", tag("forge:tools/screwdriver"),
                            "T", form("screw", material, rotorScrew)), copy(rotor, 1));
        var stick = mat("stick", material);
        var stickLong = mat("stickLong", material);
        var gem = mat("gem", material);

        // four plates and four sticks held by a wrench; smithable materials only.
        var gear = mat("gearGt", material);
        if (material.has(MaterialProperty.SMITHABLE) && !gear.isEmpty() && !plate.isEmpty() && !stick.isEmpty())
            put(rows, "craft/gear/" + m, List.of("XYX", "YwY", "XYX"),
                    Map.of("X", form("stick", material, stick),
                            "Y", form("plate", material, plate),
                            "w", WRENCH), copy(gear, 1));

        // GT6's CraftFrom rows give stone materials a gear from four rocks or four sticks around
        // four stone blocks. Stone and Bedrock themselves keep no row. The port models the stone
        // prefix as the material's smooth block, not an item prefix.
        if (material.has(MaterialProperty.STONE) && !gear.isEmpty()
                && !material.getName().equals("Stone") && !material.getName().equals("Bedrock")) {
            var stone = StoneAndToolSurvivalRecipes.smoothStoneBlocks().get(material);
            if (stone != null && !stone.isEmpty()) {
                var rock = mat("rockGt", material);
                if (!rock.isEmpty())
                    put(rows, "craft/gear_stone_rock/" + m, List.of("XYX", "YfY", "XYX"),
                            Map.of("X", form("rockGt", material, rock),
                                    "Y", item(stone),
                                    "f", FILE), copy(gear, 1));
                if (!stick.isEmpty())
                    put(rows, "craft/gear_stone_stick/" + m, List.of("XYX", "YfY", "XYX"),
                            Map.of("X", form("stick", material, stick),
                                    "Y", item(stone),
                                    "f", FILE), copy(gear, 1));
            }
        }
        // GT6's plank -> small gear row is covered for treated wood by the treated-wood gear
        // pattern; the port has no per-material plank item for other woods.

        // one stick saws into two bolts; wood and coated materials keep their own rows.
        var bolt = mat("bolt", material);
        if (!material.has(MaterialProperty.WOOD) && !bolt.isEmpty() && !stick.isEmpty())
            put(rows, "craft/bolt/" + m, List.of("s ", " S"),
                    Map.of("s", SAW, "S", form("stick", material, stick)), copy(bolt, 2));

        // gem -> ring, chunk -> round, foil -> fine wire, plate -> thin wire.
        var ring = mat("ring", material);
        if (!ring.isEmpty() && !gem.isEmpty())
            put(rows, "craft/ring/" + m, List.of("f ", " X"),
                    Map.of("f", FILE, "X", form("gem", material, gem)), copy(ring, 1));
        var chunk = mat("chunkGt", material);
        var round = mat("round", material);
        if (!round.isEmpty() && !chunk.isEmpty())
            put(rows, "craft/round/" + m, List.of("f ", " X"),
                    Map.of("f", FILE, "X", form("chunkGt", material, chunk)), copy(round, 1));
        var foil = mat("foil", material);
        var wireFine = mat("wireFine", material);
        if (!wireFine.isEmpty() && !foil.isEmpty())
            put(rows, "craft/wire_fine/" + m, List.of("Xx"),
                    Map.of("X", form("foil", material, foil), "x", WIRE_CUTTER), copy(wireFine, 1));
        var wire = mat("wireGt01", material);
        if (!wire.isEmpty() && !plate.isEmpty())
            put(rows, "craft/wire/" + m, List.of("Px"),
                    Map.of("P", form("plate", material, plate), "x", WIRE_CUTTER), copy(wire, 1));

        // eight tiny plates from one plate; paper and wood use their own forms.
        var plateTiny = mat("plateTiny", material);
        if (!plateTiny.isEmpty() && !plate.isEmpty()
                && !material.getName().equals("Paper") && !material.has(MaterialProperty.WOOD))
            put(rows, "craft/plate_tiny/" + m, List.of("s ", " P"),
                    Map.of("s", SAW, "P", form("plate", material, plate)), copy(plateTiny, 8));

        // 175-178 gem plates and tiny gem plates.
        var plateGem = mat("plateGem", material);
        var plateGemTiny = mat("plateGemTiny", material);
        if (!plateGem.isEmpty()) {
            if (!plateGemTiny.isEmpty())
                put(rows, "craft/plate_gem_tiny/" + m, List.of("s ", " C"),
                        Map.of("s", SAW, "C", form("plateGem", material, plateGem)), copy(plateGemTiny, 8));
            gemPlate(rows, material, "gemChipped", 2, plateGemTiny);
            gemPlate(rows, material, "gemFlawed", 4, plateGemTiny);
            gemPlate(rows, material, "gem", 8, plateGemTiny);
            gemPlate(rows, material, "gemFlawless", 1, plateGem);
            gemPlate(rows, material, "gemExquisite", 3, plateGem);
            gemPlate(rows, material, "gemLegendary", 7, plateGem);
            gemPlate(rows, material, "bouleGt", 3, plateGem);
        }

        // long sticks from flawless gems; a long stick saws into two sticks.
        gemStick(rows, material, "stick_long", "gemFlawless", 1, stickLong, new String[] {"sf", " X"});
        gemStick(rows, material, "stick_long", "gemExquisite", 2, stickLong, new String[] {"sf", " X"});
        gemStick(rows, material, "stick_long", "gemLegendary", 4, stickLong, new String[] {"sf", " X"});
        if (!stick.isEmpty() && !stickLong.isEmpty())
            put(rows, "craft/stick_long_from_long/" + m, List.of("s ", " X"),
                    Map.of("s", SAW, "X", form("stickLong", material, stickLong)), copy(stick, 2));

        // gems cut and filed into sticks.
        gemStick(rows, material, "stick", "gem", 1, stick, new String[] {"s ", "fX"});
        gemStick(rows, material, "stick", "gemFlawless", 2, stick, new String[] {"s ", "fX"});
        gemStick(rows, material, "stick", "gemExquisite", 4, stick, new String[] {"s ", "fX"});
        gemStick(rows, material, "stick", "gemLegendary", 8, stick, new String[] {"s ", "fX"});

        // GT6's CraftFrom rows also file gems and ingots into a lens, sticks and arrow heads.
        var lens = mat("lens", material);
        if (!lens.isEmpty() && !plateGem.isEmpty())
            put(rows, "craft/lens/" + m, List.of("X ", " f"),
                    Map.of("X", form("plateGem", material, plateGem), "f", FILE), copy(lens, 1));
        var ingot = mat("ingot", material);
        if (!stick.isEmpty() && !ingot.isEmpty())
            put(rows, "craft/stick_ingot/" + m, List.of("X ", " f"),
                    Map.of("X", form("ingot", material, ingot), "f", FILE), copy(stick, 1));
        var billet = mat("billet", material);
        if (!stick.isEmpty() && !billet.isEmpty())
            put(rows, "craft/stick_billet/" + m, List.of("X ", " f"),
                    Map.of("X", form("billet", material, billet), "f", FILE), copy(stick, 1));
        var arrowHead = mat("toolHeadArrow", material);
        if (!arrowHead.isEmpty()) {
            var chips = mat("gemChipped", material);
            if (!chips.isEmpty())
                put(rows, "craft/arrow_head_chipped/" + m, List.of("X ", " f"),
                        Map.of("X", form("gemChipped", material, chips), "f", FILE), copy(arrowHead, 2));
            var arrowRock = mat("rockGt", material);
            if (material.has(MaterialProperty.STONE) && !arrowRock.isEmpty())
                put(rows, "craft/arrow_head_rock/" + m, List.of("X ", " f"),
                        Map.of("X", form("rockGt", material, arrowRock), "f", FILE), copy(arrowHead, 8));
        }

        // cart wheels: two rings around a stick, hammered and wrenched.
        var wheels = mat("minecartWheels", material);
        if (!wheels.isEmpty() && !ring.isEmpty() && !stick.isEmpty())
            put(rows, "craft/minecart_wheels/" + m, List.of(" h ", "XSX", " w "),
                    Map.of("X", form("ring", material, ring),
                            "S", form("stick", material, stick),
                            "h", HAMMER,
                            "w", WRENCH), copy(wheels, 1));
    }

    /**
     * GT6's {@code OreProcessing_CraftFrom} rows also give the four machine-casing grades a
     * workbench row (six plates, two long rods and a wrench), separate from the Welder family.
     * GT6 only excludes ANTIMATTER here, so coated materials keep these rows.
     */
    private static void machineCasings(Map<ResourceLocation, JsonObject> rows, GTMaterial material) {
        String m = slug(material);
        var rods = mat("stickLong", material);
        if (rods.isEmpty()) return;
        for (var grade : List.of(
                Map.entry("plate", BlockMaterialPrefix.casingMachine),
                Map.entry("plateDouble", BlockMaterialPrefix.casingMachineDouble),
                Map.entry("plateQuadruple", BlockMaterialPrefix.casingMachineQuadruple),
                Map.entry("plateDense", BlockMaterialPrefix.casingMachineDense))) {
            var plates = mat(grade.getKey(), material);
            var output = GTBlocks.getStack(grade.getValue(), material);
            if (plates.isEmpty() || output.isEmpty()) continue;
            put(rows, "craft/casing_machine/" + MaterialPrefix.camelToSnake(grade.getKey()) + "/" + m,
                    List.of("YXX", "XwX", "XXY"),
                    Map.of("X", form(grade.getKey(), material, plates),
                            "Y", form("stickLong", material, rods),
                            "w", WRENCH),
                    copy(output, 1));
        }
    }

    /**
     * Loader_OreProcessing:181-192 {@code OreProcessing_Shapeless} rows: arrows, the
     * universal-spade/construction-pickaxe head conversions and the gem-tipped pickaxe head.
     */
    private static void shapeless(Map<ResourceLocation, JsonObject> rows, GTMaterial material, GTMaterial empty) {
        if (empty == null) return;
        String m = slug(material);
        var arrowHead = mat("toolHeadArrow", material);

        // arrow head plus the headless shaft.
        var woodShaft = mat("arrowGtWood", empty);
        var woodArrow = mat("arrowGtWood", material);
        if (!arrowHead.isEmpty() && !woodShaft.isEmpty() && !woodArrow.isEmpty())
            putShapeless(rows, "shapeless/arrow_wood/" + m,
                    List.of(form("toolHeadArrow", material, arrowHead), item(woodShaft)), copy(woodArrow, 1));
        var plasticShaft = mat("arrowGtPlastic", empty);
        var plasticArrow = mat("arrowGtPlastic", material);
        if (!arrowHead.isEmpty() && !plasticShaft.isEmpty() && !plasticArrow.isEmpty())
            putShapeless(rows, "shapeless/arrow_plastic/" + m,
                    List.of(form("toolHeadArrow", material, arrowHead), item(plasticShaft)), copy(plasticArrow, 1));

        // shovel or spade head, filed and sawn, becomes the raw universal spade head.
        var rawUniversalSpade = mat("toolHeadRawUniversalSpade", material);
        if (!coated(material) && !rawUniversalSpade.isEmpty()) {
            for (String source : List.of("toolHeadShovel", "toolHeadSpade")) {
                var head = mat(source, material);
                if (head.isEmpty()) continue;
                putShapeless(rows, "shapeless/raw_universal_spade/"
                                + MaterialPrefix.camelToSnake(source) + "/" + m,
                        List.of(form(source, material, head), FILE, SAW), copy(rawUniversalSpade, 1));
            }
        }

        // a raw pickaxe head, filed and hammered, becomes the construction pickaxe head.
        var constructionPickaxe = mat("toolHeadConstructionPickaxe", material);
        var rawPickaxe = mat("toolHeadRawPickaxe", material);
        if (!coated(material) && !constructionPickaxe.isEmpty() && !rawPickaxe.isEmpty())
            putShapeless(rows, "shapeless/construction_pickaxe/" + m,
                    List.of(form("toolHeadRawPickaxe", material, rawPickaxe), FILE, HAMMER),
                    copy(constructionPickaxe, 1));

        // an any-iron pickaxe head plus two flawed gems of this material.
        var gemHead = mat("toolHeadPickaxeGem", material);
        var flawedGem = mat("gemFlawed", material);
        if (!gemHead.isEmpty() && !flawedGem.isEmpty()) {
            var gems = List.of(form("gemFlawed", material, flawedGem), form("gemFlawed", material, flawedGem));
            var emptyGemHead = mat("toolHeadPickaxeGem", empty);
            List<JsonElement> raw = new java.util.ArrayList<>(gems);
            raw.addAll(List.of(tag("gt6ce:technology/any_iron_raw_pickaxe_head"), FILE, HAMMER, SAW));
            putShapeless(rows, "shapeless/gem_pickaxe/raw/" + m, raw, copy(gemHead, 1));
            List<JsonElement> finished = new java.util.ArrayList<>(gems);
            finished.addAll(List.of(tag("gt6ce:technology/any_iron_pickaxe_head"), FILE, HAMMER, SAW));
            putShapeless(rows, "shapeless/gem_pickaxe/finished/" + m, finished, copy(gemHead, 1));
            if (!emptyGemHead.isEmpty()) {
                List<JsonElement> fromEmpty = new java.util.ArrayList<>(gems);
                fromEmpty.add(0, item(emptyGemHead));
                fromEmpty.addAll(List.of(FILE, HAMMER, SAW));
                putShapeless(rows, "shapeless/gem_pickaxe/empty/" + m, fromEmpty, copy(gemHead, 1));
            }
        }
    }

    /** Loader_OreProcessing:183-184: a wire and a rubber plate make the insulated cable by hand. */
    private static void cables(Map<ResourceLocation, JsonObject> rows) {
        var wires = new HashMap<String, Map<Integer, ElectricWireBlock>>();
        for (var entry : GTWires.allWires()) {
            var wire = entry.get();
            wires.computeIfAbsent(wire.spec().id(), ignored -> new HashMap<>())
                    .put(wire.spec().size(), wire);
        }
        for (var entry : GTWires.allCables()) {
            var cable = entry.get();
            int size = cable.spec().size();
            if (size != 1 && size != 2) continue;
            if (cable.spec().material().has(MaterialProperty.ANTIMATTER)) continue;
            var family = wires.get(cable.spec().id());
            var wire = family == null ? null : family.get(size);
            if (wire == null) continue;
            putShapeless(rows, "shapeless/cable/" + size + "/" + slug(cable.spec().material()),
                    List.of(item(new ItemStack(wire)), tag("gt6ce:technology/any_rubber_plate")),
                    new ItemStack(cable));
        }
    }

    private static void signalWires(Map<ResourceLocation, JsonObject> rows) {
        for (var entry : gregtech.content.registry.GTSignalWires.all()) {
            var wire = entry.get();
            if (wire.insulated()) continue;
            var plate = mat("plate", wire.material());
            if (plate.isEmpty()) continue;
            put(rows, "craft/signal_wire/" + slug(wire.material()), List.of("Px"),
                    Map.of("P", form("plate", wire.material(), plate), "x", WIRE_CUTTER), new ItemStack(wire));
            var cable = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce",
                    BuiltInRegistries.BLOCK.getKey(wire).getPath().replace("wire_01_", "cable_01_")));
            if (cable != Items.AIR)
                putShapeless(rows, "shapeless/signal_cable/" + slug(wire.material()),
                        List.of(item(new ItemStack(wire)), tag("gt6ce:technology/any_rubber_plate")), new ItemStack(cable));
        }
    }

    private static boolean coated(GTMaterial material) {
        return MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.COATED);
    }

    /** Loader_Recipes_Other:417: one plate and a file (stone) or hard hammer forms a small gear. */
    private static void smallGear(Map<ResourceLocation, JsonObject> rows, GTMaterial material) {
        if (material.has(MaterialProperty.WOOD)) return;
        var plate = mat("plate", material);
        var gear = mat("gearGtSmall", material);
        if (plate.isEmpty() || gear.isEmpty()) return;
        boolean stone = material.has(MaterialProperty.STONE);
        // Tool tags also accept the single-use forms and every tool with that GT6 identity.
        put(rows, "craft/gear_small/" + slug(material), List.of("P ", stone ? " f" : " h"),
                Map.of("P", form("plate", material, plate),
                        stone ? "f" : "h", stone ? FILE : HAMMER), copy(gear, 1));
    }

    private static void gemPlate(Map<ResourceLocation, JsonObject> rows, GTMaterial material,
                                 String gemPrefix, int count, ItemStack output) {
        var input = mat(gemPrefix, material);
        if (output.isEmpty() || input.isEmpty()) return;
        put(rows, "craft/plate_gem/" + gemPrefix.toLowerCase(Locale.ROOT) + "/" + slug(material),
                List.of("s ", " X"),
                Map.of("s", SAW, "X", form(gemPrefix, material, input)), copy(output, count));
    }

    private static void gemStick(Map<ResourceLocation, JsonObject> rows, GTMaterial material, String idPrefix,
                                 String gemPrefix, int count, ItemStack output, String[] pattern) {
        var input = mat(gemPrefix, material);
        if (output.isEmpty() || input.isEmpty()) return;
        put(rows, "craft/" + idPrefix + "/" + gemPrefix.toLowerCase(Locale.ROOT) + "/" + slug(material),
                List.of(pattern),
                Map.of("s", SAW, "f", FILE, "X", form(gemPrefix, material, input)), copy(output, count));
    }

    private static void rocks(Map<ResourceLocation, JsonObject> rows, GTMaterial material, ItemStack output) {
        if (material == null || !material.isValid() || output.isEmpty()) return;
        var rock = mat("rockGt", material);
        if (rock.isEmpty()) return;
        put(rows, "rocks/" + slug(material), List.of("XX", "XX"),
                Map.of("X", form("rock_gt", material, rock)), output);
    }

    private static ItemStack mat(String prefix, GTMaterial material) {
        var registered = PrefixRegistry.byName(prefix);
        return registered == null ? ItemStack.EMPTY : GTItems.getStack(registered, material, 1);
    }

    private static ItemStack copy(ItemStack stack, int count) {
        var result = stack.copy();
        result.setCount(count);
        return result;
    }

    private static String slug(GTMaterial material) {
        return material.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
    }

    private static JsonElement form(String prefix, GTMaterial material, ItemStack stack) {
        var choices = new JsonArray();
        choices.add(item(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
        var tag = new JsonObject();
        tag.addProperty("tag", "gt6ce:" + MaterialPrefix.camelToSnake(prefix) + "/"
                + MaterialEquivalence.materialName(material));
        choices.add(tag);
        return choices;
    }

    private static JsonObject item(String id) {
        var json = new JsonObject(); json.addProperty("item", id); return json;
    }
    private static JsonObject item(ItemStack stack) {
        return item(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }
    private static JsonObject tag(String id) {
        var json = new JsonObject(); json.addProperty("tag", id); return json;
    }
    private static void put(Map<ResourceLocation, JsonObject> rows, String id, List<String> pattern,
                            Map<String, JsonElement> keys, ItemStack output) {
        var json = new JsonObject();
        json.addProperty("type", "gt6ce:tool_shaped");
        json.addProperty("allow_mirror", false);
        var shape = new JsonArray(); pattern.forEach(shape::add); json.add("pattern", shape);
        var key = new JsonObject(); keys.forEach(key::add); json.add("key", key);
        var result = new JsonObject();
//? if >=1.21.1 {
        /*result.addProperty("id", BuiltInRegistries.ITEM.getKey(output.getItem()).toString());
*///?} else {
        result.addProperty("item", BuiltInRegistries.ITEM.getKey(output.getItem()).toString());
//?}
        result.addProperty("count", output.getCount()); json.add("result", result);
        rows.put(ResourceLocation.fromNamespaceAndPath("gt6ce", "hand_material/" + id), json);
    }

    private static void putShapeless(Map<ResourceLocation, JsonObject> rows, String id,
                                     List<JsonElement> ingredients, ItemStack output) {
        var json = new JsonObject();
        json.addProperty("type", "gt6ce:tool_shapeless");
        json.addProperty("group", "gt.hand");
        var list = new JsonArray();
        ingredients.forEach(list::add);
        json.add("ingredients", list);
        var result = new JsonObject();
//? if >=1.21.1 {
        /*result.addProperty("id", BuiltInRegistries.ITEM.getKey(output.getItem()).toString());
*///?} else {
        result.addProperty("item", BuiltInRegistries.ITEM.getKey(output.getItem()).toString());
//?}
        result.addProperty("count", output.getCount());
        json.add("result", result);
        rows.put(ResourceLocation.fromNamespaceAndPath("gt6ce", "hand_material/" + id), json);
    }
}
