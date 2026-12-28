package gregtech.content.material;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialComponent;
import gregtech.content.block.BlackSandBlock;
import gregtech.content.block.BlockMaterialWeights;
import gregtech.content.block.DenseOreBlock;
import gregtech.content.block.MaterialBlockLike;
import gregtech.content.block.OreBlock;
import gregtech.content.block.stone.GTStoneBlock;
import gregtech.content.block.stone.GTStoneSlabBlock;
import gregtech.content.block.stone.StoneMaterialWeights;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.plant.BedrockFlowers;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.SpecialOreBlocks;
import gregtech.content.worldgen.SurfaceFloraRules;
import gregtech.engine.fluid.PortableFluidContainerSpec;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemCompositionSource;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.ItemMaterialRuntimeFacts;
import gregtech.engine.material.MaterialChemistry;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.mod.GregTechIdentity;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/** Pure item and block composition submissions shared by both loader entry points. */
public final class MaterialItemCompositions {
    private MaterialItemCompositions() {}

    public static void registerCommon() {
        ItemMaterialRuntimeFacts.install(ItemMaterialContentFacts.INSTANCE);
        registerMaterialItemForms();
        registerOwnedOreCompositions();
        registerBlockWeights();
        registerLootChestCompositions();
        registerSingleItemMaterials();
        registerBedrockFlowerCompositions();
        registerCapsuleCells();
        registerDiggableMaterials();
        WoodMaterialCompositions.register();
        gregtech.content.registry.GTBars.registerCompositions();
        gregtech.content.registry.GTWires.registerCompositions();
        gregtech.content.registry.GTSignalWires.registerCompositions();
        PanelMaterialCompositions.register();
        TransportMaterialCompositions.register();
        registerGlowtusCompositions();
        ItemMaterialForms.freeze();
    }

    public static void registerVanillaBindings() {
        VanillaUnificationLoader.register();
        VanillaCompositionLoader.register();
        VanillaMaterialCorrections.register();
    }

    private static void registerBedrockFlowerCompositions() {
        for (var flower : BedrockFlowers.ALL) {
            if (flower.material() == null) continue;
            ItemMaterialRegistry.register(
                    item(GregTechIdentity.REGISTRY_NAMESPACE + ":" + flower.id()), flower.material(), GTValues.U);
        }
    }

    private static void registerGlowtusCompositions() {
        for (String colour : SurfaceFloraRules.GLOWTUS_COLOURS) {
            var glowtus = item(GregTechIdentity.REGISTRY_NAMESPACE + ":glowtus_" + colour);
            ItemMaterialRegistry.register(glowtus, Materials.Glowstone, GTValues.U4);
        }
    }

    /** Form declarations supply a default physical candidate once, never during a lookup. */
    static void registerForm(Item item, MaterialPrefix prefix, GTMaterial material) {
        ItemMaterialForms.register(item, prefix, material);
        registerWeights(item, prefix, material);
    }

    private static void registerWeights(Item item, MaterialPrefix prefix, GTMaterial material) {
        var parts = MaterialChemistry.prefixMaterialWeights(material, prefix);
        if (parts.isEmpty()) return;
        var source = new ItemCompositionSource(
                ItemCompositionSource.Kind.EXPLICIT,
                "gt6ce:item-form/" + BuiltInRegistries.ITEM.getKey(item) + "/" + prefix.getName(),
                "GT6 item form",
                prefix.getName(),
                "");
        ItemMaterialRegistry.registerDeclared(item, new ItemComposition(parts, material, List.of(source)));
    }

    private static void registerMaterialItemForms() {
        for (var holder : GTItems.allEntries()) {
            if (holder.isPresent() && holder.get() instanceof gregtech.engine.material.MaterialFormItem item)
                registerForm(holder.get(), item.getPrefix(), item.getMaterial());
        }
        // GT6 treats the placeable treated plank as one plate of WoodTreated.
        var treated = GTItems.getStack(
                        MaterialPrefix.plate, gregtech.content.material.generated.WoodMaterials.WoodTreated)
                .getItem();
        registerForm(treated, MaterialPrefix.plate, gregtech.content.material.generated.WoodMaterials.WoodTreated);
    }

    private static void registerBlockWeights() {
        for (var holder : GTBlocks.allEntries()) {
            if (!holder.isPresent()) continue;
            Block block = holder.get();
            if (block instanceof OreBlock || block instanceof DenseOreBlock) continue;
            if (block instanceof BlackSandBlock sand) {
                ItemMaterialRegistry.register(sand.asItem(), sand.material(), GTValues.U * 9);
                continue;
            }
            List<MaterialComponent> weights;
            if (block instanceof MaterialBlockLike material) {
                weights = BlockMaterialWeights.contained(material.material(), material.prefix());
            } else if (block instanceof GTStoneBlock stone) {
                weights = StoneMaterialWeights.contained(stone.stoneMaterial(), stone.variant(), false);
            } else if (block instanceof GTStoneSlabBlock slab) {
                weights = StoneMaterialWeights.contained(slab.stoneMaterial(), slab.variant(), true);
            } else {
                continue;
            }
            var components = weights.stream()
                    .filter(weight -> weight.material().isValid() && weight.amount() > 0)
                    .toList();
            if (!components.isEmpty()) {
                String itemId = BuiltInRegistries.ITEM.getKey(block.asItem()).toString();
                ItemMaterialRegistry.registerDeclared(
                        block.asItem(),
                        new ItemComposition(
                                components,
                                components.get(0).material(),
                                List.of(new ItemCompositionSource(
                                        ItemCompositionSource.Kind.BLOCK_WEIGHT,
                                        "gt6ce:block-weight/" + itemId,
                                        "GT6 block material weights",
                                        itemId,
                                        "",
                                        List.of(),
                                        ItemCompositionSource.MaterialProcessingAuthority.ALLOW))));
            }
        }
    }

    private static void registerOwnedOreCompositions() {
        for (var holder : GTBlocks.allEntries()) {
            if (holder.isPresent()) registerOreBlockComposition(holder.get());
        }
        // Crystal and rock ores use the platform's icon catalog, outside the material-form index.
        for (var holder : SpecialOreBlocks.all()) {
            if (holder.isPresent()) registerOreBlockComposition(holder.get());
        }
    }

    /** Submit the default physical weight for both regular and separately registered ore blocks. */
    public static boolean registerOreBlockComposition(Block block) {
        MaterialPrefix prefix;
        gregtech.api.material.GTMaterial material;
        if (block instanceof DenseOreBlock ore) {
            prefix = MaterialPrefix.oreDense;
            material = ore.material();
        } else if (block instanceof OreBlock ore && !ore.isSmall()) {
            prefix = MaterialPrefix.oreVanillastone;
            material = ore.material();
        } else {
            return false;
        }
        if (material == null || !material.isValid()) return false;
        registerWeights(block.asItem(), prefix, material);
        return true;
    }

    private static void registerLootChestCompositions() {
        // Worldgen dungeon loot chests share GT6's Mossy Stone Chest shell (Loader_MultiTileEntities).
        var stone = gregtech.content.data.generated.GT6Materials.Stones.Stone;
        for (var row : gregtech.content.loot.LootChestCatalog.ENTRIES) {
            ItemMaterialRegistry.register(
                    item(GregTechIdentity.REGISTRY_NAMESPACE + ":loot_chest_" + row.substring(0, row.indexOf('|'))),
                    stone,
                    GTValues.U * 8);
        }
    }

    private static void registerDiggableMaterials() {
        for (var row : gregtech.content.recipe.DiggableRecipes.packable()) {
            if (row.material() == null) continue;
            ItemMaterialRegistry.register(item("gt6ce:" + row.block()), row.material(), GTValues.U * 4);
            ItemMaterialRegistry.register(item("gt6ce:" + row.ball()), row.material(), GTValues.U);
        }
        ItemMaterialRegistry.register(item("gt6ce:turf"), gregtech.content.material.Materials.Peat, GTValues.U * 4);
    }

    private static void registerSingleItemMaterials() {
        ItemMaterialRegistry.register(
                item("gt6ce:dry_bark"), gregtech.engine.material.GTMaterialRegistry.get("Bark"), GTValues.U / 2);
        for (var row : gregtech.content.recipe.OriginalSingleItemCatalog.COMPOUNDS) {
            ItemMaterialRegistry.register(
                    item("gt6ce:" + row.item()),
                    gregtech.engine.material.GTMaterialRegistry.get(row.material()),
                    GTValues.U / 9);
        }
        ItemMaterialRegistry.register(
                item("gt6ce:scrap_meat"), gregtech.engine.material.GTMaterialRegistry.get("MeatRaw"), 2 * GTValues.U);
        MaterialUnification.FOOD_BARS.forEach((material, path) -> registerForm(
                item("gt6ce:" + path),
                MaterialPrefix.ingot,
                gregtech.engine.material.GTMaterialRegistry.get(material)));
    }

    private static void registerCapsuleCells() {
        for (var spec : PortableFluidContainerSpec.values()) {
            if (!spec.shapeId().equals("cell")) continue;
            var item = item("gt6ce:fluid_" + spec.id());
            if (ItemMaterialRegistry.base(item).isPresent()) continue;
            ItemMaterialRegistry.registerDeclared(
                    item,
                    new ItemComposition(
                            List.of(MaterialComponent.of(spec.material(), GTValues.U9)),
                            spec.material(),
                            List.of(new ItemCompositionSource(
                                    ItemCompositionSource.Kind.EXPLICIT,
                                    "gt6ce:capsule-cell/" + spec.id(),
                                    "capsule-cell material",
                                    spec.id(),
                                    ""))));
        }
    }

    private static Item item(String id) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        if (item == Items.AIR) throw new IllegalStateException("Missing material item " + id);
        return item;
    }
}
