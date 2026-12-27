package gregtech.content.tool;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.MaterialTextureSet;
import gregtech.content.data.MaterialGroups;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.tool.ToolDefinition;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** GT6 MT/ANY handle families and Loader_Tools material conditions. */
public final class OriginalToolMaterials {
    private OriginalToolMaterials() {}

    private static final Map<String, String> HANDLES = Map.ofEntries(
            Map.entry("GaiaSpirit", "ElvenElementium"),
            Map.entry("Vibranium", "VibraniumSteel"),
            Map.entry("VibraniumSteel", "VibraniumSteel"),
            Map.entry("VibraniumSilver", "VibraniumSteel"),
            Map.entry("Vibramantium", "Vibramantium"));
    private static final Set<String> MAGIC_WOOD_HEADS =
            Set.of("ElvenElementium", "Manasteel", "Terrasteel", "ManaDiamond", "Thaumium");
    private static final Set<String> BLAZE_HEADS = Set.of("FierySteel", "Fireleaf", "FlamascusSteel", "Firestone");
    private static final Set<String> IRON_HEADS = Set.of();
    private static final Set<String> MAGIC_IRON_HEADS = Set.of();
    private static final Set<String> MAGIC_WOODS =
            Set.of("Greatwood", "Silverwood", "Livingwood", "Dreamwood", "Rainbowood");
    private static final Set<String> MAGIC_IRONS = Set.of("Manasteel", "Thaumium", "FierySteel");
    private static final Set<String> ROLLING_PIN_METALS =
            Set.of("Syrmorite", "Gold", "Aluminium", "Chromium", "StainlessSteel", "Netherite", "NetherizedDiamond");
    private static final List<MaterialPrefix> FLINT_AND_TINDER_NUGGET_OR_ROCK =
            List.of(MaterialPrefix.nugget, MaterialPrefix.rockGt);
    private static final List<MaterialPrefix> FLINT_AND_TINDER_CHIPPED_OR_ROCK =
            List.of(MaterialPrefix.gemChipped, MaterialPrefix.rockGt);
    private static final List<MaterialPrefix> FLINT_AND_TINDER_GEM_OR_ROCK =
            List.of(MaterialPrefix.gem, MaterialPrefix.rockGt);
    private static final List<MaterialPrefix> FLINT_AND_TINDER_ROCK_ONLY = List.of(MaterialPrefix.rockGt);
    private static final Set<String> FLINT_AND_TINDER_METALS = Set.of(
            "Gold",
            "Arsenic",
            "Cobalt",
            "Cobalt60",
            "Nickel",
            "Thaumium",
            "Manasteel",
            "DamascusSteel",
            "Netherite",
            "NetherizedDiamond");
    private static final Set<String> FLINT_AND_TINDER_PHOSPHATES =
            Set.of("Phosphorite", "Phosphate", "Phosphor", "Apatite");
    private static final Set<String> FLINT_AND_TINDER_ORE_ROCKS = Set.of(
            "Pyrite",
            "Hematite",
            "Cobaltite",
            "Garnierite",
            "Pentlandite",
            "Chromite",
            "Ilmenite",
            "BrownLimonite",
            "YellowLimonite",
            "Magnetite",
            "BasalticMineralSand",
            "GraniticMineralSand",
            "Arsenopyrite",
            "Chalcopyrite");

    /**
     * Allowed striking prefixes for GT6 {@code Loader_Tools} flint-and-tinder crafting, in registration order.
     *
     * <p>Steel remains in the {@code ANY.Iron} group because vanilla {@code minecraft:flint_and_steel}
     * is not overridden here. {@code Chert} matches {@code rockGt} only because GT6's external-mod
     * {@code OP.stone} prefix is not present.</p>
     */
    public static List<MaterialPrefix> flintAndTinderPrefixes(GTMaterial material) {
        if (material == null || !material.isValid()) return List.of();
        GTMaterial resolved = material.resolve();
        String name = name(resolved);
        if (MaterialGroups.contains(MaterialGroups.Iron, resolved) || FLINT_AND_TINDER_METALS.contains(name)) {
            return FLINT_AND_TINDER_NUGGET_OR_ROCK;
        }
        if (MaterialGroups.contains(MaterialGroups.Jasper, resolved)
                || MaterialGroups.contains(MaterialGroups.TigerEye, resolved)
                || MaterialGroups.contains(MaterialGroups.Aventurine, resolved)) {
            return FLINT_AND_TINDER_CHIPPED_OR_ROCK;
        }
        if (MaterialGroups.contains(MaterialGroups.Quartz, resolved)
                || MaterialGroups.contains(MaterialGroups.Phosphorus, resolved)
                || FLINT_AND_TINDER_PHOSPHATES.contains(name)) {
            return FLINT_AND_TINDER_GEM_OR_ROCK;
        }
        if ("Chert".equals(name) || FLINT_AND_TINDER_ORE_ROCKS.contains(name)) {
            return FLINT_AND_TINDER_ROCK_ONLY;
        }
        return List.of();
    }
    /** Only GT6's {@code ANY.Stone} members get the early stone tool rows; a placed-block STONE role alone is broader. */
    public static boolean earlyStone(GTMaterial material) {
        return material != null
                && material.has(MaterialProperty.STONE)
                && MaterialGroups.contains(MaterialGroups.Stone, material);
    }

    private static String name(GTMaterial material) {
        return material.getName().replace(" ", "");
    }

    public static boolean inFamily(GTMaterial material, String family) {
        if (material == null) return false;
        String name = name(material);
        if (name.equals(family)) return true;
        if (material.getId() < 0
                && gregtech.content.data.MaterialGroups.members(material).stream()
                        .anyMatch(m -> name(m).equals(family))) return true;
        // A group stores its members; a concrete material stores its parent groups.
        if (material.getAliasesToThis().stream().anyMatch(m -> name(m).equals(family))) return true;
        return switch (family) {
            case "WoodPlastic" ->
                material.has(MaterialProperty.WOOD) || name.equals("PetrifiedWood") || inFamily(material, "Plastic");
            case "Plastic" -> Set.of("Plastic", "PVC", "Teflon").contains(name);
            case "WoodMagical" ->
                MAGIC_WOODS.contains(name)
                        || (material.has(MaterialProperty.WOOD) && material.has(MaterialProperty.MAGICAL));
            case "MagicIron" -> MAGIC_IRONS.contains(name);
            case "Rubber" -> material.getTextureSet() == MaterialTextureSet.RUBBER;
            case "Iron" ->
                Set.of("Iron", "WroughtIron", "IronMagnetic", "IronCast", "Enori", "Steel", "Knightmetal")
                        .contains(name);
            case "Steel" -> Set.of("Steel", "SteelMagnetic", "Knightmetal").contains(name);
            default -> false;
        };
    }

    private static String handleFamily(GTMaterial head) {
        String name = name(head);
        if (HANDLES.containsKey(name)) return HANDLES.get(name);
        if (MAGIC_IRON_HEADS.contains(name)) return "MagicIron";
        if (MAGIC_WOOD_HEADS.contains(name)
                || name.startsWith("Infused") && head.getTextureSet().name().contains("SHARD")) return "WoodMagical";
        if (BLAZE_HEADS.contains(name) || name.equals("Blaze")) return "Blaze";
        if (IRON_HEADS.contains(name)) return "Iron";
        return "WoodPlastic";
    }

    public static boolean acceptsHandle(GTMaterial head, GTMaterial handle) {
        return head != null
                && handle != null
                && MaterialPrefix.stick.isValidFor(handle)
                && inFamily(handle, handleFamily(head));
    }

    /** Display the accepted family, rather than implying only its first representative is usable. */
    public static GTMaterial requiredHandleMaterial(GTMaterial head) {
        return switch (handleFamily(head)) {
            case "WoodPlastic" -> gregtech.content.data.MaterialGroups.WoodPlastic;
            case "WoodMagical" -> gregtech.content.data.MaterialGroups.WoodMagical;
            case "MagicIron" -> gregtech.content.data.MaterialGroups.MagicIron;
            case "Iron" -> gregtech.content.data.MaterialGroups.Iron;
            default -> GTMaterialRegistry.get(handleFamily(head));
        };
    }

    public static GTMaterial defaultHandle(GTMaterial head) {
        GTMaterial wood = GTMaterialRegistry.get("Wood");
        if (acceptsHandle(head, wood)) return wood;
        for (GTMaterial material : GTMaterialRegistry.allMaterials())
            if (acceptsHandle(head, material)) return material;
        return null;
    }

    public static boolean earlyHandle(GTMaterial handle) {
        return handle != null
                && (inFamily(handle, "WoodPlastic") || Set.of("Bone", "Bamboo").contains(name(handle)));
    }

    public static boolean soft(GTMaterial material) {
        return material.has(MaterialProperty.WOOD) || inFamily(material, "Rubber") || inFamily(material, "Plastic");
    }
    /** GT6 {@code Loader_Tools} representative head material for creative tabs and recipe display. */
    public static GTMaterial displayHead(ToolDefinition type) {
        String name = switch (type) {
            case MAGNIFYING_GLASS -> "Glass";
            case SOFT_HAMMER -> "Rubber";
            case ROLLING_PIN -> "StainlessSteel";
            case BUILDER_WAND -> "YellowSapphire";
            case GEM_PICK -> "Amber";
            case PICKAXE, SHOVEL, AXE -> "Bronze";
            case HOE -> "Birch";
            case PLOW -> "Spruce";
            case FILE, CHISEL -> "Lead";
            default -> "Steel";
        };
        GTMaterial preferred = GTMaterialRegistry.get(name);
        return preferred.isValid() ? preferred : GTMaterialRegistry.get("Steel");
    }

    /** AdvancedCraftingTool permits already formed heads; Loader_Tools gates forming them separately. */
    public static boolean acceptsAssemblyHead(ToolDefinition type, GTMaterial material) {
        if (material == null || !material.isValid()) return false;
        return switch (type) {
            case SOFT_HAMMER -> soft(material);
            case HARD_HAMMER -> !soft(material);
            case MAGNIFYING_GLASS -> material.getToolTypes() >= 1;
            default -> type.canUseHead(material);
        };
    }

    public static boolean acceptsHead(ToolDefinition type, GTMaterial material) {
        if (material == null || material.has(MaterialProperty.ANTIMATTER)) return false;
        // Loader_Recipes_Woods uses each plank material, including generic Wood.
        if (type == ToolDefinition.ROLLING_PIN && material.has(MaterialProperty.WOOD)) return true;
        if (material.getToolTypes() < type.minToolTypes()) return false;
        if (type == ToolDefinition.ROLLING_PIN)
            return ROLLING_PIN_METALS.contains(name(material))
                    || MaterialGroups.contains(MaterialGroups.Plastic, material);
        if (type.isGun() || type.isPocket())
            return !material.has(MaterialProperty.WOOD)
                    && !inFamily(material, "Rubber")
                    && !inFamily(material, "Plastic")
                    && (!type.isPocket() || ElectricToolCatalog.validMaterial(material));
        // Loader_Tools excludes the generic Wood material; named woods still make soft hammers.
        if (type != ToolDefinition.BUILDER_WAND && name(material).equals("Wood")) return false;
        if (switch (type) {
                    case SWORD,
                            PICKAXE,
                            CONSTRUCTION_PICK,
                            SHOVEL,
                            SPADE,
                            HOE,
                            AXE,
                            DOUBLE_AXE,
                            SENSE,
                            PLOW,
                            FILE,
                            CHISEL,
                            SCREWDRIVER,
                            SAW,
                            HARD_HAMMER,
                            SOFT_HAMMER -> true;
                    default -> false;
                }
                && MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.COATED)) return false;
        // All MT rubber/plastic families carry EXTRUDER; shaped soft heads require EXTRUDER.NOT.
        if (type == ToolDefinition.SOFT_HAMMER) return material.has(MaterialProperty.WOOD);
        if (type == ToolDefinition.HARD_HAMMER) return !soft(material);
        if (type == ToolDefinition.MAGNIFYING_GLASS) return material.getToolTypes() >= 1;
        if (type == ToolDefinition.WRENCH || type == ToolDefinition.MONKEY_WRENCH)
            return material.getToolQuality() >= 1;
        if (type == ToolDefinition.HAND_DRILL) return !soft(material) && material.getToolQuality() >= 2;
        if (type == ToolDefinition.FILE) return material.getToolQuality() <= 2;
        if (type == ToolDefinition.BUTCHERY_KNIFE
                || type == ToolDefinition.WIRE_CUTTER
                || type == ToolDefinition.BRANCH_CUTTER
                || type == ToolDefinition.SCISSORS)
            return !inFamily(material, "Rubber") && !inFamily(material, "Plastic");
        return true;
    }
}
