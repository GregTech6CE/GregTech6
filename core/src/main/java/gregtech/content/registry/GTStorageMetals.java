package gregtech.content.registry;

import gregtech.api.material.GTMaterial;
import java.util.List;

/**
 * GT6 metalset materials (Loader_MultiTileEntities.metalset) shared by the
 * per-material storage blocks: mass storage, metal chests.
 *
 * <p>GENERATED from the hopper table — keep in GT6 aID order.</p>
 */
public final class GTStorageMetals {
    private GTStorageMetals() {}

    public record Spec(String suffix, int sourceId, GTMaterial material, float hardness, float resistance) {
        /** Block id of this metal's scaffold; the steel one keeps the unsuffixed id. */
        public String scaffoldId() {
            return suffix.equals("steel") ? "scaffold" : "scaffold_" + suffix;
        }

        /** Block id of this metal's bookshelf; osmium retains its elemental suffix. */
        public String bookshelfId() {
            return suffix.equals("osmium") ? "bookshelf_metal_osmium_elemental" : "bookshelf_metal_" + suffix;
        }
    }

    public static final List<Spec> ALL = List.of(
            new Spec("lead", 0, gregtech.content.material.generated.ElementMaterials.Lead, 4.0F, 4.0F),
            new Spec("bismuth", 16, gregtech.content.material.generated.ElementMaterials.Bismuth, 4.0F, 4.0F),
            new Spec("antimony", 47, gregtech.content.material.generated.ElementMaterials.Antimony, 4.0F, 4.0F),
            new Spec("nickel", 22, gregtech.content.material.generated.ElementMaterials.Nickel, 4.0F, 4.0F),
            new Spec("constantan", 37, gregtech.content.material.generated.CompoundMaterials.Constantan, 4.0F, 4.0F),
            new Spec("bronze", 9, gregtech.content.material.generated.CompoundMaterials.Bronze, 7.0F, 7.0F),
            new Spec(
                    "arsenic_copper",
                    57,
                    gregtech.content.material.generated.CompoundMaterials.ArsenicCopper,
                    7.5F,
                    7.5F),
            new Spec("aluminium", 1, gregtech.content.material.generated.ElementMaterials.Aluminium, 2.0F, 2.0F),
            new Spec("brass", 8, gregtech.content.material.generated.CompoundMaterials.Brass, 2.5F, 2.5F),
            new Spec("tin_alloy", 5, gregtech.content.material.generated.CompoundMaterials.TinAlloy, 3.0F, 3.0F),
            new Spec("cobalt", 21, gregtech.content.material.generated.ElementMaterials.Cobalt, 4.0F, 4.0F),
            new Spec(
                    "arsenic_bronze",
                    58,
                    gregtech.content.material.generated.CompoundMaterials.ArsenicBronze,
                    8.0F,
                    8.0F),
            new Spec(
                    "bismuth_bronze",
                    56,
                    gregtech.content.material.generated.CompoundMaterials.BismuthBronze,
                    8.0F,
                    8.0F),
            new Spec("germanium", 23, gregtech.content.material.generated.ElementMaterials.Germanium, 4.0F, 4.0F),
            new Spec("invar", 6, gregtech.content.material.generated.CompoundMaterials.Invar, 4.0F, 4.0F),
            new Spec("efrine", 53, gregtech.content.material.generated.CompoundMaterials.Efrine, 8.0F, 8.0F),
            new Spec("steel", 10, gregtech.content.material.generated.CompoundMaterials.Steel, 6.0F, 6.0F),
            new Spec("gold", 2, gregtech.content.material.generated.ElementMaterials.Gold, 3.0F, 3.0F),
            new Spec("silver", 3, gregtech.content.material.generated.ElementMaterials.Silver, 3.0F, 3.0F),
            new Spec("manganese", 46, gregtech.content.material.generated.ElementMaterials.Manganese, 6.0F, 6.0F),
            new Spec("lumium", 54, gregtech.content.material.generated.CompoundMaterials.Lumium, 2.0F, 2.0F),
            new Spec("knightmetal", 25, gregtech.content.material.generated.CompoundMaterials.Knightmetal, 7.0F, 7.0F),
            new Spec(
                    "steel_galvanized",
                    19,
                    gregtech.content.material.generated.CompoundMaterials.SteelGalvanized,
                    6.0F,
                    6.0F),
            new Spec("molybdenum", 49, gregtech.content.material.generated.ElementMaterials.Molybdenum, 6.0F, 6.0F),
            new Spec("electrum", 7, gregtech.content.material.generated.CompoundMaterials.Electrum, 3.0F, 3.0F),
            new Spec(
                    "stainless_steel",
                    11,
                    gregtech.content.material.generated.CompoundMaterials.StainlessSteel,
                    5.0F,
                    5.0F),
            new Spec("thaumium", 27, gregtech.content.material.generated.CompoundMaterials.Thaumium, 9.0F, 9.0F),
            new Spec("manasteel", 40, gregtech.content.material.generated.CompoundMaterials.Manasteel, 9.0F, 9.0F),
            new Spec("titanium", 12, gregtech.content.material.generated.ElementMaterials.Titanium, 9.0F, 9.0F),
            new Spec("netherite", 51, gregtech.content.material.generated.CompoundMaterials.Netherite, 10.0F, 10.0F),
            new Spec("chromium", 13, gregtech.content.material.generated.ElementMaterials.Chromium, 4.0F, 4.0F),
            new Spec("platinum", 4, gregtech.content.material.generated.ElementMaterials.Platinum, 2.0F, 2.0F),
            new Spec("terrasteel", 42, gregtech.content.material.generated.CompoundMaterials.Terrasteel, 15.0F, 15.0F),
            new Spec(
                    "tungstensteel",
                    14,
                    gregtech.content.material.generated.CompoundMaterials.Tungstensteel,
                    12.5F,
                    12.5F),
            new Spec(
                    "tungsten_carbide",
                    17,
                    gregtech.content.material.generated.CompoundMaterials.TungstenCarbide,
                    12.5F,
                    12.5F),
            new Spec("duranium", 31, gregtech.content.material.generated.CompoundMaterials.Duranium, 20.0F, 20.0F),
            new Spec("ultimet", 48, gregtech.content.material.generated.CompoundMaterials.Ultimet, 12.5F, 12.5F),
            new Spec("tungsten", 26, gregtech.content.material.generated.ElementMaterials.Tungsten, 10.0F, 10.0F),
            new Spec("palladium", 59, gregtech.content.material.generated.ElementMaterials.Palladium, 15.0F, 15.0F),
            new Spec("iridium", 15, gregtech.content.material.generated.ElementMaterials.Iridium, 15.0F, 15.0F),
            new Spec("osmium", 29, gregtech.content.material.generated.ElementMaterials.OsmiumElemental, 9.0F, 9.0F),
            new Spec(
                    "elven_elementium",
                    41,
                    gregtech.content.material.generated.CompoundMaterials.ElvenElementium,
                    30.0F,
                    30.0F),
            new Spec("tritanium", 32, gregtech.content.material.generated.CompoundMaterials.Tritanium, 30.0F, 30.0F),
            new Spec(
                    "adamantium", 33, gregtech.content.material.generated.ElementMaterials.Adamantium, 100.0F, 100.0F));
}
