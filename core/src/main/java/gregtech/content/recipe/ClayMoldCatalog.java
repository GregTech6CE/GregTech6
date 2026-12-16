package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialGroups;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.generated.GT6Materials;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.List;

/** Generated from original GT6 MultiItemRandomTools and MTE firing rows; LGPL, original authors retained. */
public final class ClayMoldCatalog {
    private ClayMoldCatalog() {}

    public static final String SHAPE_KEY = "gt.mold.shape";

    public record Raw(String id, int shape) {}

    public record Form(String prefix, String family) {
        public MaterialPrefix materialPrefix() {
            return PrefixRegistry.byName(prefix);
        }

        public boolean accepts(MaterialPrefix actual, GTMaterial material) {
            if (actual != materialPrefix()) return false;
            if (family.equals("all")) return true;
            GTMaterial group = switch (family) {
                case "AnyWoodPlastic" -> MaterialGroups.WoodPlastic;
                case "AnyStone" -> MaterialGroups.Stone;
                case "AnyWax" -> MaterialGroups.Wax;
                case "AnyIron" -> MaterialGroups.Iron;
                case "AnyCu" -> MaterialGroups.Cu;
                default -> null;
            };
            if (group != null) {
                if (MaterialGroups.contains(group, material)) return true;
                return switch (family) {
                    case "AnyStone" -> FactoryFamilies.STONE.contains(material.resolve());
                    case "AnyWax" -> FactoryFamilies.WAX.contains(material.resolve());
                    // Upstream ANY.WoodPlastic re-registers ANY.Plastic members, so plastic also matches here.
                    case "AnyWoodPlastic" -> MaterialGroups.contains(MaterialGroups.Plastic, material);
                    default -> false;
                };
            }
            String concrete = switch (family) {
                case "Cu" -> "Copper";
                case "Sn" -> "Tin";
                case "Zn" -> "Zinc";
                case "Pb" -> "Lead";
                case "Bi" -> "Bismuth";
                case "Au" -> "Gold";
                default -> family;
            };
            return GTMaterialRegistry.get(concrete).resolve() == material.resolve();
        }
    }

    private static final class FactoryFamilies {
        private static java.util.Set<GTMaterial> members(GTMaterial... values) {
            return java.util.Arrays.stream(values)
                    .filter(GTMaterial::isValid)
                    .map(GTMaterial::resolve)
                    .collect(java.util.stream.Collectors.toUnmodifiableSet());
        }

        static final java.util.Set<GTMaterial> STONE = members(
                GT6Materials.Stones.Stone,
                GT6Materials.Stones.Concrete,
                GT6Materials.Stones.Netherrack,
                GT6Materials.Stones.NetherBrick,
                GT6Materials.Stones.Endstone,
                GT6Materials.Stones.PrismarineLight,
                GT6Materials.Stones.PrismarineDark,
                GT6Materials.Stones.Bluestone,
                GT6Materials.Stones.MarsSand,
                GT6Materials.Stones.SkyStone,
                GT6Materials.Stones.Livingrock,
                GT6Materials.Stones.Shale,
                GT6Materials.Stones.Komatiite,
                GT6Materials.Stones.Pumice,
                GT6Materials.Stones.Basalt,
                GT6Materials.Stones.Marble,
                GT6Materials.Stones.Limestone,
                GT6Materials.Stones.Greenschist,
                GT6Materials.Stones.Blueschist,
                GT6Materials.Stones.Kimberlite,
                GT6Materials.Stones.Quartzite,
                GT6Materials.Compounds.GraniteRed,
                GT6Materials.Compounds.GraniteBlack,
                GT6Materials.Compounds.Granite,
                GT6Materials.Stones.Andesite,
                GT6Materials.Stones.Diorite,
                GT6Materials.Stones.Chert,
                GT6Materials.Stones.Dacite,
                GT6Materials.Stones.Slate,
                GT6Materials.Stones.Deepslate,
                GT6Materials.Stones.TitanRock);
        static final java.util.Set<GTMaterial> WAX = members(
                GT6Materials.Compounds.Wax,
                GT6Materials.Compounds.WaxBee,
                GT6Materials.Compounds.WaxParaffin,
                GT6Materials.Compounds.WaxPlant);
    }

    public static final List<Raw> RAW = List.of(
            new Raw("clay_mold", 0),
            new Raw("clay_ingot_mold", 15153614),
            new Raw("clay_billet_mold", 13597056),
            new Raw("clay_chunk_mold", 25952256),
            new Raw("clay_plate_mold", 33554431),
            new Raw("clay_tiny_plate_mold", 473536),
            new Raw("clay_bolt_mold", 4224),
            new Raw("clay_rod_mold", 31744),
            new Raw("clay_long_rod_mold", 17043521),
            new Raw("clay_item_casing_mold", 31388732),
            new Raw("clay_ring_mold", 469440),
            new Raw("clay_gear_mold", 22506965),
            new Raw("clay_small_gear_mold", 11512810),
            new Raw("clay_sword_mold", 4667854),
            new Raw("clay_pickaxe_mold", 476160),
            new Raw("clay_spade_mold", 15153472),
            new Raw("clay_shovel_mold", 4667840),
            new Raw("clay_universal_spade_mold", 4665792),
            new Raw("clay_axe_mold", 473344),
            new Raw("clay_double_axe_mold", 1048096),
            new Raw("clay_saw_mold", 1047552),
            new Raw("clay_hammer_mold", 15149518),
            new Raw("clay_file_mold", 15153284),
            new Raw("clay_screwdriver_mold", 135300),
            new Raw("clay_chisel_mold", 14815364),
            new Raw("clay_arrow_mold", 135616),
            new Raw("clay_hoe_mold", 210944),
            new Raw("clay_sense_mold", 523264),
            new Raw("clay_plow_mold", 33554404),
            new Raw("clay_builders_wand_mold", 163274),
            new Raw("clay_nugget_mold", 4096));
}
