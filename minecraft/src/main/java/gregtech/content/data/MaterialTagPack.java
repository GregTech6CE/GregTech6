package gregtech.content.data;

import gregtech.api.addon.material.MaterialFormKind;
import gregtech.api.addon.material.SpecialProcessValue;
import gregtech.content.block.MaterialBlockLike;
import gregtech.content.recipe.SpecialProcessForms;
import gregtech.content.recipe.TechnologyIngredients;
import gregtech.content.registry.GTFluids;
import gregtech.content.tool.CraftingToolDefinitions;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialViews;
import gregtech.engine.material.VanillaUnificationDefinitions;
import gregtech.content.item.FluidDisplayItemLike;
import gregtech.platform.Mc;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.*;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
*///?} else {
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
//?}
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Registry-driven built-in datapack: avoids thousands of tiny processResources files. */
@EventBusSubscriber(modid = gregtech.engine.mod.GregTechIdentity.MOD_ID,bus=EventBusSubscriber.Bus.MOD)
public final class MaterialTagPack extends AbstractPackResources {
    private Map<ResourceLocation,byte[]> resources;
    private ResourcePrefixIndex index;
//? if >=1.21.1 {
    /*public MaterialTagPack(PackLocationInfo info) { super(info); }
*///?} else {
    public MaterialTagPack(String id) { super(id,true); }
//?}
    @SubscribeEvent public static void packs(AddPackFindersEvent event) {
        if (event.getPackType()!=PackType.SERVER_DATA) return;
        event.addRepositorySource(output->{
//? if >=1.21.1 {
            /*var location=new PackLocationInfo("gt6ce:material_tags",Component.literal("GregTech material tags"),PackSource.BUILT_IN,Optional.empty());
            var pack=Pack.readMetaAndCreate(location,new Pack.ResourcesSupplier(){
                public PackResources openPrimary(PackLocationInfo info){return new MaterialTagPack(info);}
                public PackResources openFull(PackLocationInfo info,Pack.Metadata metadata){return new MaterialTagPack(info);}
            },PackType.SERVER_DATA,new PackSelectionConfig(true,Pack.Position.BOTTOM,true));
*///?} else {
            var pack=Pack.readMetaAndCreate("gt6ce:material_tags",Component.literal("GregTech material tags"),true,
                    MaterialTagPack::new,PackType.SERVER_DATA,Pack.Position.BOTTOM,PackSource.BUILT_IN);
//?}
            if (pack!=null) output.accept(pack);
        });
    }
    private synchronized Map<ResourceLocation,byte[]> data() {
        if (resources!=null) return resources;
        var tags=new TreeMap<String,Set<String>>();
        var preferredItems = new HashMap<String, String>();
        gregtech.content.recipe.DyeProcessingRecipes.foamTags(
                (path,stack)->add(tags,"gt6ce","items",path,BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()),
                (path,stack)->add(tags,"gt6ce","fluids",path,BuiltInRegistries.FLUID.getKey(stack.getFluid()).toString()));
        gregtech.content.recipe.RecipeInputGroups.tags(
                (path,id)->addInputGroup(tags,"items",path,id),
                (path,id)->addInputGroup(tags,"fluids",path,id));
        gregtech.content.recipe.MaterialUnitInputTags.tags((path,id)->addInputGroup(tags,"items",path,id));
        var copperMaterials=MaterialGroups.members(MaterialGroups.Cu).stream().map(m->m.resolve()).collect(java.util.stream.Collectors.toSet());
        var ironMaterials=MaterialGroups.members(MaterialGroups.Iron).stream().map(m->m.resolve()).collect(java.util.stream.Collectors.toSet());
        var clayMaterials=MaterialGroups.members(MaterialGroups.Clay);
        // Per-material tag: every form of one material (gear, rod, ingot, dust, block, fluid, unit...)
        // shares "gt6ce:material/<material>", which is what recipe filtering and pack scripts want.
        // Per-form tags drop the "items" directory from their name: the tag is

// Per-form tags drop the "item" directory from their name: the tag is
        // "gt6ce:<prefix registry name>/<material>" (e.g. gt6ce:ingot/iron).
        // There is deliberately NO umbrella "gt6ce:material" tag that lists all of them: resolving it
        // enumerates every material item in the mod, which costs JEI several seconds on each open.
        add(tags,"gt6ce","items","ammunition/sticks_wood","minecraft:stick");
        add(tags,"gt6ce","items","technology/piston_ingots","minecraft:iron_ingot");
        add(tags,"gt6ce","items","technology/redstone","minecraft:redstone");
        // Vanilla sticks are the source Wood stick even before material-link bootstrap finishes.
        add(tags,"gt6ce","items","molds/forms/stick/anywoodplastic","minecraft:stick");
        add(tags,"forge","items","clay_balls","minecraft:clay_ball");
        add(tags,"gt6ce","items","molds/forms/ingot/brick","minecraft:brick");
        add(tags,"gt6ce","items","ingot/brick","minecraft:brick");
        add(tags,"forge","items","chests/wooden","minecraft:chest");
        add(tags,"forge","items","chests/wooden","minecraft:trapped_chest");
        add(tags,"forge","items","slimeballs","minecraft:slime_ball");
        for (String sandstone : java.util.List.of("sandstone","cut_sandstone","smooth_sandstone","red_sandstone","cut_red_sandstone","smooth_red_sandstone"))
            add(tags,"forge","items","sandstone","minecraft:"+sandstone);
        // GT6 ore-dictionary identities that modern loaders publish under different tag names.
        // The referenced tag exists in each loader's own data pack.
//? if >=1.21.1 {
        /*add(tags,"gt6ce","item","glass_colorless","#c:glass_blocks/colorless");
        add(tags,"gt6ce","item","leathers","#c:leathers");
        add(tags,"gt6ce","item","wooden_chests","#c:chests/wooden");
*///?} else {
        add(tags,"gt6ce","items","glass_colorless","#forge:glass/colorless");
        add(tags,"gt6ce","items","leathers","#forge:leather");
        add(tags,"gt6ce","items","wooden_chests","#forge:chests/wooden");
//?}
        add(tags,"gt6ce","items","glass_colorless","minecraft:glass");
        add(tags,"gt6ce","items","leathers","minecraft:leather");
        add(tags,"gt6ce","items","wooden_chests","minecraft:chest");
        add(tags,"gt6ce","items","wooden_chests","minecraft:trapped_chest");
        // GT6 craftingHardenedClay: the plain and sixteen coloured terracotta blocks.
        add(tags,"gt6ce","items","crafting_hardened_clay","minecraft:terracotta");
        for (var dyeColor : net.minecraft.world.item.DyeColor.values())
            add(tags,"gt6ce","items","crafting_hardened_clay","minecraft:"+dyeColor.getName()+"_terracotta");
        var moldForms=gregtech.content.recipe.ClayMoldCatalog.FORMS.stream()
                .collect(java.util.stream.Collectors.groupingBy(f -> f.prefix().equals("casingSmall") ? "itemCasing" : f.prefix()));
        var technologyFamilies = TechnologyIngredients.FAMILIES.stream()
                .collect(java.util.stream.Collectors.groupingBy(TechnologyIngredients.Family::prefix));
        var craftingToolKinds = new HashMap<String, List<String>>();
        for (var tool : CraftingToolDefinitions.ALL) {
            craftingToolKinds.computeIfAbsent(tool.tip(), ignored -> new ArrayList<>()).addAll(tool.kinds());
            craftingToolKinds.computeIfAbsent(tool.token(), ignored -> new ArrayList<>()).addAll(tool.kinds());
        }
        var byMaterial=new TreeMap<String,Set<String>>();
        var blocksByMaterial=new TreeMap<String,Set<String>>();
        // Block-form items keyed by "material|blockPrefix", for the other mods' own material tags.
        var materialBlockItems=new java.util.HashMap<String,String>();
        for (var item:Mc.items()) {
            var id=Mc.itemId(item); if (id==null||item==Items.AIR)continue;
            var preferred = gregtech.engine.material.MaterialUnification.canonical(new ItemStack(item));
            if (preferred.getItem() != item)
                preferredItems.put(id.toString(), BuiltInRegistries.ITEM.getKey(preferred.getItem()).toString());
            if (item instanceof BlockItem stoneItem
                    && stoneItem.getBlock() instanceof gregtech.content.block.stone.GTStoneBlock stone
                    && stone.variant() == gregtech.content.block.stone.StoneVariant.COBBLE)
                add(tags,"minecraft","items","stone_crafting_materials",id.toString());
            if (item instanceof BlockItem pane && (pane.getBlock() instanceof net.minecraft.world.level.block.StainedGlassPaneBlock
                    || id.toString().equals("minecraft:glass_pane")))
                add(tags,"forge","items","glass_panes",id.toString());
            if (item instanceof DyeItem dye) add(tags,"forge","items","dyes/"+dye.getDyeColor().getName(),id.toString());
            if (id.getNamespace().equals("minecraft") && id.getPath().startsWith("music_disc_"))
                add(tags,"minecraft","items","music_discs",id.toString());
            var form=registeredForm(item);
            if (form!=null) {
                // Clay-family dusts share crafting inputs without changing their material identity.
                if (form.prefix()==MaterialPrefix.dust && clayMaterials.contains(form.material().resolve())) {
                    add(tags,"forge","items","dusts/clay",id.toString());
                    add(tags,"gt6ce","items","dust/clay",id.toString());
                }
                if (gregtech.content.recipe.TechnologyIngredients.pistonIngot(form.prefix(), form.material()))
                    add(tags,"gt6ce","items","technology/piston_ingots",id.toString());
                if (gregtech.content.recipe.TechnologyIngredients.craftingRedstone(form.prefix(), form.material()))
                    add(tags,"gt6ce","items","technology/redstone",id.toString());
                for (var moldForm:moldForms.getOrDefault(form.prefix().getName(),java.util.List.of()))
                    if (moldForm.accepts(form.prefix(),form.material()))
                        add(tags,"gt6ce","items",moldForm.tag(),id.toString());
                for (var family : technologyFamilies.getOrDefault(form.prefix(), List.of()))
                    if (family.accepts(form.prefix(),form.material()))
                        add(tags,"gt6ce","items","technology/"+family.tag(),id.toString());
                // ANY.Iron pickaxe heads for the gem-tipped pickaxe shapeless rows (GT6
                // Loader_OreProcessing). OriginalToolMaterials keeps the source family,
                // including Enori, which the generated MaterialGroups.Iron list omits.
                if (anyIronHead(form.prefix(), form.material()))
                    add(tags,"gt6ce","items",form.prefix()==MaterialPrefix.toolHeadRawPickaxe
                            ? "technology/any_iron_raw_pickaxe_head"
                            : "technology/any_iron_pickaxe_head", id.toString());
                if (form.prefix()==MaterialPrefix.stick || form.prefix()==MaterialPrefix.plateTiny) {
                    var material=form.material().resolve();
                    boolean wood=gregtech.content.tool.OriginalToolMaterials.inFamily(material,"Wood")
                            || java.util.stream.Stream.of(MaterialGroups.Wood, MaterialGroups.WoodNormal,
                                    MaterialGroups.WoodMagical, MaterialGroups.WoodTreated)
                            .flatMap(group -> MaterialGroups.members(group).stream()).anyMatch(member -> member.resolve() == material);
                    boolean plastic=gregtech.content.tool.OriginalToolMaterials.inFamily(material,"Plastic");
                    if (form.prefix()==MaterialPrefix.stick && wood)
                        add(tags,"gt6ce","items","ammunition/sticks_wood",id.toString());
                    // Forge's wooden-rod convention (GT6 stickWood); sealed sticks keep their own identity.
                    if (form.prefix()==MaterialPrefix.stick && wood && !material.getName().equals("WoodTreated"))
                        add(tags,"forge","items","rods/wooden",id.toString());
                    // One-way convenience conversion; vanilla sticks must not match their own recipe.
                    if (form.prefix()==MaterialPrefix.stick && wood && item != Items.STICK)
                        add(tags,"gt6ce","items","convertible_wooden_rods",id.toString());
                    if (plastic)
                        add(tags,"gt6ce","items",form.prefix()==MaterialPrefix.stick
                                ? "ammunition/sticks_plastic" : "ammunition/tiny_plastic_plates",id.toString());
                }

                if (gregtech.content.recipe.MaterialArrowRules.isArrow(form.prefix(),form.material()))
                    add(tags,"minecraft","items","arrows",id.toString());
                // GT6's dye materials are the same sixteen colours as the vanilla dyes
                // (LoaderOreDictReRegistrations: dust<Color> -> dyeMixable<Color> -> dye<Color>).
                String dyeColor=dyeTagColor(form);
                if (dyeColor!=null) add(tags,"forge","items","dyes/"+dyeColor,id.toString());
                String common=MaterialEquivalence.tagPath(form);
                if (common!=null) add(tags,"forge","items",common,id.toString());
                addMaterial(byMaterial,form.material(),id.toString());
                // The canonical WoodTreated plate is a placeable BlockItem. Material
                // forms backed by blocks still need the same GT prefix tag as an item.
                add(tags,"gt6ce","items",form.prefix().getRegistryName()+"/"
                        +MaterialEquivalence.materialName(form.material()),id.toString());
                String sourcePrefix = gregtech.engine.prefix.PrefixRegistry.sourceName(form.prefix().getName());
                if (!sourcePrefix.equals(form.prefix().getName()))
                    add(tags,"gt6ce","items",MaterialPrefix.camelToSnake(sourcePrefix)+"/"
                            +MaterialEquivalence.materialName(form.material()),id.toString());
                if (id.getNamespace().equals("minecraft"))
                    for (var extraForm : VanillaUnificationDefinitions.extraPrefixes(id.getPath()))
                        add(tags,"gt6ce","items",extraForm.getRegistryName()+"/"
                                +MaterialEquivalence.materialName(form.material()),id.toString());
            } else {
                // Vanilla-unified items (minecraft:iron_block, ...) carry a material without a prefix.
                var data=gregtech.engine.material.ItemMaterialRegistry.declared(item).orElse(null);
                var blockTarget=item instanceof BlockItem && id.getNamespace().equals("minecraft")
                        ? VanillaUnificationDefinitions.blockTarget(id.getPath()) : null;
                // A block target keeps its form material even when the item also carries a
                // secondary component (red sand is Sand + Fe2O3).
                if (data!=null&&(data.components().size()==1||blockTarget!=null)) {
                    var material=blockTarget!=null
                            ? gregtech.engine.material.GTMaterialRegistry.get(blockTarget.materialName()).resolve()
                            : data.components().get(0).material().resolve();
                    if (material.isValid()) {
                        addMaterial(byMaterial,material,id.toString());
                        String name=MaterialEquivalence.materialName(material);
                        // Vanilla block shapes are explicit; a 2U axle/log is not an ore.
                        if (blockTarget!=null) {
                            add(tags,"gt6ce","items",MaterialPrefix.camelToSnake(blockTarget.blockPrefix())+"/"+name,id.toString());
                            if (!blockTarget.blockPrefix().equals("blockSolid"))
                                add(tags,"forge","items","storage_blocks/"+name,id.toString());
                        } else if (item instanceof BlockItem && data.components().size()==1
                                && (id.getPath().endsWith("_ore") || id.getPath().equals("ancient_debris"))) {
                            add(tags,"forge","items","ores/"+name,id.toString());
                            // ItemMaterialForms exposes native ores through this GT form too.
                            add(tags,"gt6ce","items",MaterialPrefix.camelToSnake(
                                    VanillaUnificationDefinitions.vanillaOreForm(id.getPath()))+"/"+name,id.toString());
                        }
                    }
                }
            }
            if (id.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)) {
                for (String tag : TechnologyIngredients.usbTags(id.getPath()))
                    add(tags, "gt6ce", "items", tag, id.toString());
                for (String toolKind : craftingToolKinds.getOrDefault(id.getPath(), List.of()))
                    add(tags, "forge", "items", "tools/" + toolKind, id.toString());
            }
            // GT tools: standard Forge convention, e.g. forge:tools/wrench, plus the extra GT6
            // identities of the same tool (a Knife is also a blade, a Monkey Wrench also a wrench).
// Registry tags describe tool identities, before any stack receives material/durability data.
            if (item instanceof gregtech.content.item.GTToolItem tool)
                for (String toolKind:gregtech.content.tool.ToolTagIdentities.all(tool.toolType().id()))
                    add(tags,"forge","items","tools/"+toolKind,id.toString());
            // GT6 fluid containers: one item per fluid, so a material's fluid forms belong to that
            // material's tag (RegisteredFluids knows which material a fluid was created from).
            if (item instanceof FluidDisplayItemLike fluidItem) {
                // GT6's fluids know their material: either as the declaration's materialKey (the molten
                // and generated entries) or through the side binding created when a generated gas/liquid
                // reuses a dedicated fluid (RegisteredFluids.BOUND_MATERIALS).
                String bound=fluidItem.fluidEntry().materialKey();
                if (bound==null) bound=RegisteredFluids.boundMaterial(fluidItem.fluidEntry().registryName());
                if (bound!=null) {
                    var material=gregtech.engine.material.GTMaterialRegistry.get(bound);
                    if (material!=null&&material.isValid()) {
                        String name=MaterialEquivalence.materialName(material);
                        add(tags,"gt6ce","items","fluid/"+name,id.toString());
                        addMaterial(byMaterial,material,id.toString());
                    }
                }
                continue;
            }
            if (item instanceof BlockItem b && b.getBlock() instanceof MaterialBlockLike m) {
                String name=MaterialEquivalence.materialName(m.material());
                String group=switch (m.prefix().getName()) {
                    case "blockIngot","blockGem","blockDust" -> "storage_blocks";
                    case "blockRaw" -> "storage_blocks/raw";
                    case "ore" -> "ores";
                    default -> null;
                };
                for (String kind:List.of("items","blocks")) {
                    add(tags,"gt6ce",kind,m.prefix().getRegistryName()+"/"+name,id.toString());
                    if (group!=null) add(tags,"forge",kind,group.equals("storage_blocks/raw")?"storage_blocks/raw_"+name:group+"/"+name,id.toString());
                    if (!m.prefix().oreDictionary().isEmpty())
                        add(tags,"forge",kind,m.prefix().oreDictionary()+"/"+name,id.toString());
                }
                if (ironMaterials.contains(m.material().resolve()))
                    add(tags,"gt6ce","items",m.prefix().getRegistryName()+"/any_iron_or_steel",id.toString());
                addMaterial(blocksByMaterial,m.material(),id.toString());
                materialBlockItems.putIfAbsent(m.material().resolve().getName()+"|"+m.prefix().getName(),id.toString());
            }

            if (item instanceof BlockItem b && b.getBlock() instanceof gregtech.content.block.BlackSandBlock sand) {
                String name=MaterialEquivalence.materialName(sand.material());
                for (String kind:List.of("items","blocks")) {
                    add(tags,"gt6ce",kind,"block_dust/"+name,id.toString());
                    add(tags,"forge",kind,"storage_blocks/"+name,id.toString());
                }
                add(tags,"minecraft","blocks","mineable/shovel",id.toString());
                addMaterial(blocksByMaterial,sand.material(),id.toString());
            }
            if (item instanceof BlockItem b) {
                var block=b.getBlock();
                if (block instanceof gregtech.content.transport.pipe.fluid.FluidPipeBlock pipe
                        && ironMaterials.contains(pipe.spec().material().resolve()))
                    add(tags,"gt6ce","items","pipe_"+pipe.spec().size().name().toLowerCase(java.util.Locale.ROOT)+"/any_iron_or_steel",id.toString());
                if (block instanceof gregtech.content.transport.pipe.item.ItemPipeBlock pipe
                        && ironMaterials.contains(pipe.spec().material().resolve()) && !pipe.spec().size().restrictive())
                    add(tags,"gt6ce","items","pipe_"+pipe.spec().size().name().toLowerCase(java.util.Locale.ROOT)+"/any_iron_or_steel",id.toString());
                if (block instanceof gregtech.engine.energy.WireMaterialLike wire) {
                    String wireForm=(wire.spec().insulated()?"cable_":"wire_")+String.format(java.util.Locale.ROOT,"%02d",wire.spec().size());
                    String wireMaterial=MaterialEquivalence.materialName(wire.spec().material());
                    add(tags,"gt6ce","items",wireForm+"/"+wireMaterial,id.toString());
                    String sourceForm=(wire.spec().insulated()?"cable_gt":"wire_gt")+String.format(java.util.Locale.ROOT,"%02d",wire.spec().size());
                    add(tags,"gt6ce","items",sourceForm+"/"+wireMaterial,id.toString());
                    if (!wire.spec().insulated() && wire.spec().size() == 1)
                        add(tags,"forge","items","wires/"+wireMaterial,id.toString());
                    if (copperMaterials.contains(wire.spec().material().resolve()))
                        add(tags,"gt6ce","items",wireForm+"/any_copper",id.toString());
                    if (ironMaterials.contains(wire.spec().material().resolve()))
                        add(tags,"gt6ce","items",wireForm+"/any_iron_or_steel",id.toString());
                }
                if (block instanceof gregtech.content.block.DenseOreBlock denseOre
                        && denseOre.material().isValid()) {
                    String name=MaterialEquivalence.materialName(denseOre.material());
                    // The existing block item is the GT6 oreDense form, not a new material item.
                    for (String kind:List.of("items","blocks")) {
                        add(tags,"gt6ce",kind,"ore_dense/"+name,id.toString());
                        add(tags,"forge",kind,"ores/"+name,id.toString());
                    }
                    addMaterial(blocksByMaterial,denseOre.material(),id.toString());
                }
            }
        }
        // Another mod's own material tags are the 1.20.1 replacement for GT6's OreDictionary
        // unification (LoaderUnificationTargets BOTA rows): GT's equivalent items join them so both
        // mods' recipes accept either mod's item.
        for (var binding : ModMaterialUnification.BINDINGS) {
            if (!ModMaterialUnification.isModLoaded(binding.namespace())) continue;
            var material = gregtech.engine.material.GTMaterialRegistry.get(binding.material());
            if (!material.isValid()) continue;
            String item = null;
            if (binding.itemPrefix() != null) {
                var prefix = gregtech.engine.prefix.PrefixRegistry.byName(binding.itemPrefix());
                var stack = prefix == null ? ItemStack.EMPTY
                        : gregtech.content.registry.GTItems.getStack(prefix, material.resolve(), 1);
                if (!stack.isEmpty() && stack.getItem() != Items.AIR)
                    item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            }
            if (binding.blockPrefix() != null)
                item = materialBlockItems.get(material.resolve().getName() + "|" + binding.blockPrefix());
            if (item != null) {
                add(tags, binding.namespace(), "items", binding.path(), item);
                if (binding.blockPrefix() != null)
                    add(tags, binding.namespace(), "blocks", binding.path(), item);
            }
        }
        // GT6 ANY.Iron includes ten iron/steel materials, not just vanilla iron.
        var ironScrews = tags.computeIfAbsent(tagPath("gt6ce:tags/items/screws/any_iron_or_steel.json"), k -> new TreeSet<>());
        for (var material : MaterialGroups.members(MaterialGroups.Iron)) {
            String path = "screws/" + MaterialEquivalence.materialName(material.resolve());
            if (tags.containsKey(tagPath("forge:tags/items/" + path + ".json"))) ironScrews.add("#forge:" + path);
        }
        var ironDoublePlates=tags.computeIfAbsent(tagPath("gt6ce:tags/items/plate_double/any_iron_or_steel.json"),k->new TreeSet<>());
        for (var material:MaterialGroups.members(MaterialGroups.Iron)) {
            String path="plate_double/"+MaterialEquivalence.materialName(material.resolve());
            if (tags.containsKey(tagPath("gt6ce:tags/items/"+path+".json")))ironDoublePlates.add("#gt6ce:"+path);
        }
        byMaterial.forEach((name,values)->{
            var tag=tags.computeIfAbsent(tagPath("gt6ce:tags/items/material/"+name+".json"),k->new TreeSet<>());
            tag.addAll(values);
            tag.addAll(blocksByMaterial.getOrDefault(name,Set.of()));
        });
        for (var fluid : GTFluids.entries().entrySet()) {
            String bound = fluid.getValue().materialKey();
            if (bound == null) bound = RegisteredFluids.boundMaterial(fluid.getValue().registryName());
            if (bound == null) continue;
            var material = gregtech.engine.material.GTMaterialRegistry.get(bound);
            if (material == null || !material.isValid()) continue;
            add(tags, "gt6ce", "fluids", "fluid/" + MaterialEquivalence.materialName(material.resolve()),
                    fluid.getKey().toString());
        }
        addSpecialProcessTags(tags);
        // Wood form tags for the wooden-pipe recipes (GT6's OD.plankAnyWood / OD.beamWood): vanilla
        // planks and slabs join through nested tag references, the port's own species are listed.
        // The beam identity is the modern stripped log, so vanilla stripped logs join it as well.
        tags.computeIfAbsent(tagPath("gt6ce:tags/items/wooden_planks.json"), k -> new TreeSet<>())
                .add("#minecraft:planks");
        tags.computeIfAbsent(tagPath("gt6ce:tags/items/wooden_slabs.json"), k -> new TreeSet<>())
                .add("#minecraft:wooden_slabs");
        for (var item : Mc.items()) {
            var id = Mc.itemId(item);
            if (id == null || !id.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)) continue;
            if (item instanceof BlockItem blockItem
                    && blockItem.getBlock() instanceof gregtech.content.block.wood.WoodPlanksBlock) {
                tags.computeIfAbsent(tagPath("gt6ce:tags/items/wooden_planks.json"), k -> new TreeSet<>())
                        .add(id.toString());
                tags.computeIfAbsent(tagPath("minecraft:tags/items/planks.json"), k -> new TreeSet<>()).add(id.toString());
                tags.computeIfAbsent(tagPath("minecraft:tags/blocks/planks.json"), k -> new TreeSet<>()).add(id.toString());
            }
            if (item instanceof BlockItem strippedItem
                    && strippedItem.getBlock() instanceof gregtech.content.block.wood.WoodStrippedLogBlock) {
                tags.computeIfAbsent(tagPath("gt6ce:tags/items/stripped_logs.json"), k -> new TreeSet<>())
                        .add(id.toString());
            }
        }
        // GT6 mapped modern stripped logs to beamWood (LoaderItemList); include the vanilla
        // log/wood pairs the port's wood list covers.
        var strippedLogs = tags.computeIfAbsent(tagPath("gt6ce:tags/items/stripped_logs.json"), k -> new TreeSet<>());
        for (String wood : new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry"}) {
            strippedLogs.add("minecraft:stripped_" + wood + "_log");
            strippedLogs.add("minecraft:stripped_" + wood + "_wood");
        }
        for (String wood : new String[]{"crimson", "warped"}) {
            strippedLogs.add("minecraft:stripped_" + wood + "_stem");
            strippedLogs.add("minecraft:stripped_" + wood + "_hyphae");
        }
        // GT logs and stripped logs are logs for axe chaining, worldgen tag checks and cross-mod use.
        var logBlocks = tags.computeIfAbsent(tagPath("minecraft:tags/blocks/logs.json"), k -> new TreeSet<>());
        var logItems = tags.computeIfAbsent(tagPath("minecraft:tags/items/logs.json"), k -> new TreeSet<>());
        for (gregtech.content.block.wood.WoodSpecies sp : gregtech.content.block.wood.WoodSpecies.values()) {
            logBlocks.add("gt6ce:log_" + sp.id());
            logBlocks.add("gt6ce:stripped_log_" + sp.id());
            logItems.add("gt6ce:log_" + sp.id());
            logItems.add("gt6ce:stripped_log_" + sp.id());
        }
        // GT6 LIST_SLABS / slabAnyWood: native slabs participate in normal slab crafting.
        for (String wood:gregtech.content.plant.WoodSlabCatalog.WOODS){
            String id="gt6ce:slab_"+wood;
            for (String tag:new String[]{tagPath("minecraft:tags/items/wooden_slabs.json"),tagPath("minecraft:tags/items/slabs.json"),
                    tagPath("minecraft:tags/blocks/wooden_slabs.json"),tagPath("minecraft:tags/blocks/slabs.json")})
                tags.computeIfAbsent(tag,k->new TreeSet<>()).add(id);
        }
        // Common spelling aliases used by Forge 1.20 packs. References keep datapack additions shared.
        var aliases = gregtech.engine.material.MaterialTagAliases.ALTERNATE_SPELLINGS;
        String forgeItemPrefix = tagPath("forge:tags/items/");
        // Snapshot real pre-alias Forge tags so independently registered addon materials whose own
        // name collides with a spelling alias (e.g. Aluminum alongside built-in Aluminium) keep
        // separate tag identities instead of cross-matching.
        var registeredForgeTags = new TreeSet<String>();
        var registeredForgeItemTags = new TreeSet<String>();
        for (String path : tags.keySet()) {
            if (!path.startsWith("forge:") || !path.endsWith(".json")) continue;
            registeredForgeTags.add(path);
            if (path.startsWith(forgeItemPrefix)) registeredForgeItemTags.add(path);
        }
        for (String path : new ArrayList<>(tags.keySet())) {
            if (!path.startsWith("forge:")) continue;
            int slash = path.lastIndexOf('/');
            String alternate = aliases.get(path.substring(slash + 1, path.length() - ".json".length()));
            if (alternate == null) continue;
            String aliasPath = path.substring(0, slash + 1) + alternate + ".json";
            // Do not copy canonical items into an alias tag already owned by a distinct registered material.
            if (registeredForgeTags.contains(aliasPath)) continue;
            // Union aliases without recursive tag references.
            tags.computeIfAbsent(aliasPath, ignored -> new TreeSet<>()).addAll(tags.get(path));
        }
        // NeoForge reads the c: namespace for common tags; the forge: spelling stays for older
        // consumers. The mirror runs after the alias pass so alias tags get one as well.
        for (var path:new ArrayList<>(tags.keySet())) {
            if (path.startsWith("forge:")) tags.computeIfAbsent("c:"+path.substring(6),k->new TreeSet<>()).addAll(tags.get(path));
        }
        // Ingredient alternatives should expose the preferred item too, not cycle hidden GT copies.
        // Block tags stay intact so already placed legacy blocks keep their harvesting properties.
        tags.replaceAll((path, values) -> {
            if (!path.contains(":tags/items/") && !path.contains(":tags/item/")) return values;
            if (values.stream().noneMatch(preferredItems::containsKey)) return values;
            var canonical = new TreeSet<String>();
            for (String value : values) canonical.add(preferredItems.getOrDefault(value, value));
            return canonical;
        });
        var gson=new com.google.gson.Gson(); var result=new HashMap<ResourceLocation,byte[]>();
        tags.forEach((path,values)->result.put(ResourceLocation.parse(path),gson.toJson(Map.of("replace",false,"values",gregtech.content.recipe.RecipeInputGroups.tagValues(path,preferredIron(path,compatibleValues(path,values,aliases,registeredForgeTags))))).getBytes(StandardCharsets.UTF_8)));
        consumerInputTags(registeredForgeItemTags, aliases).forEach((consumerId, values) -> result.put(
                consumerId, gson.toJson(Map.of("replace", false, "values", values)).getBytes(StandardCharsets.UTF_8)));
        result.put(ResourceLocation.parse(tagPath("gt6ce:tags/items/ammunition/feathers.json")),gson.toJson(Map.of(
                "replace",false,"values",List.of("minecraft:feather",
                        Map.of("id","#forge:feathers","required",false),
                        Map.of("id","#c:feathers","required",false)))).getBytes(StandardCharsets.UTF_8));
        var index = new ResourcePrefixIndex();
        for (var id : result.keySet()) index.add(id);
        this.index = index;
        resources=Collections.unmodifiableMap(result); return resources;
    }

    /**
     * Preserves baseline public {@code forge:} -> {@code #c:} bridging without leaking {@code #gt6ce:}
     * leaves or adding new cross-{@code #forge:} alias edges. When both spellings of an alias pair
     * exist as distinct registered materials, skips cross-spelling {@code #c:} bridging between them
     * so each material preserves its own identity.
     */
    static List<Object> compatibleValues(
            String path, Set<String> values, Map<String, String> aliases, Set<String> registeredForgeTags) {
        var result = new ArrayList<Object>(values);
        String itemPrefix = tagPath("forge:tags/items/"), blockPrefix = tagPath("forge:tags/blocks/");
        String prefix = path.startsWith(itemPrefix) ? itemPrefix : path.startsWith(blockPrefix) ? blockPrefix : null;
        if (prefix == null) return result;
        String common = path.substring(prefix.length(), path.length() - ".json".length());
        result.add(Map.of("id", "#c:" + common, "required", false));
        for (var alias : aliases.entrySet()) {
            String from = "/" + alias.getKey(), to = "/" + alias.getValue();
            if (common.endsWith(from)) {
                String base = common.substring(0, common.length() - from.length());
                if (bothRegistered(registeredForgeTags, prefix, base, from, to)) continue;
                result.add(Map.of("id", "#c:" + base + to, "required", false));
            } else if (common.endsWith(to)) {
                String base = common.substring(0, common.length() - to.length());
                if (bothRegistered(registeredForgeTags, prefix, base, from, to)) continue;
                result.add(Map.of("id", "#c:" + base + from, "required", false));
            }
        }
        return result;
    }

    private static boolean bothRegistered(
            Set<String> registeredForgeTags, String prefix, String base, String from, String to) {
        return registeredForgeTags.contains(prefix + base + from + ".json")
                && registeredForgeTags.contains(prefix + base + to + ".json");
    }

    /**
     * Collects in-degree-0 consumer tags for all real pre-alias Forge material item tags so addon
     * materials whose own name collides with a spelling alias still receive their own consumer tags.
     */
    static Map<ResourceLocation, List<Object>> consumerInputTags(
            Set<String> registeredForgeItemTags, Map<String, String> aliases) {
        String forgeItemPrefix = tagPath("forge:tags/items/");
        var consumers = new LinkedHashMap<ResourceLocation, List<Object>>();
        for (String path : registeredForgeItemTags) {
            if (!path.startsWith(forgeItemPrefix) || !path.endsWith(".json")) continue;
            String common = path.substring(forgeItemPrefix.length(), path.length() - ".json".length());
            int slash = common.indexOf('/');
            if (slash <= 0 || slash == common.length() - 1) continue;
            String group = common.substring(0, slash);
            String material = common.substring(slash + 1);
            if (MaterialEquivalence.equivalentPrefixForCommonGroup(group) == null) continue;
            ResourceLocation consumerId = ResourceLocation.parse(
                    tagPath("gt6ce:tags/items/crafting_inputs/" + group + "/" + material + ".json"));
            consumers.put(consumerId, craftingInputValues(group, material, aliases, registeredForgeItemTags));
        }
        return consumers;
    }

    /**
     * Builds the in-degree-0 consumer tag {@code gt6ce:crafting_inputs/<group>/<material>} that
     * unites {@code #gt6ce:}, {@code #forge:}, {@code #c:}, and non-colliding spelling aliases
     * without ever participating in a cycle with external {@code #forge:} or {@code #c:} packs.
     */
    static List<Object> craftingInputValues(
            String group, String material, Map<String, String> aliases, Set<String> registeredForgeItemTags) {
        var result = new ArrayList<Object>();
        appendGtLeafTags(result, group, material);
        result.add(Map.of("id", "#forge:" + group + "/" + material, "required", false));
        result.add(Map.of("id", "#c:" + group + "/" + material, "required", false));
        String alt = aliases.get(material);
        if (alt != null && !registeredForgeItemTags.contains(tagPath("forge:tags/items/" + group + "/" + alt + ".json"))) {
            result.add(Map.of("id", "#forge:" + group + "/" + alt, "required", false));
            result.add(Map.of("id", "#c:" + group + "/" + alt, "required", false));
        }
        return result;
    }

    private static void appendGtLeafTags(List<Object> target, String group, String material) {
        String eqPrefix = MaterialEquivalence.equivalentPrefixForCommonGroup(group);
        if (eqPrefix == null) return;
        String snake = MaterialPrefix.camelToSnake(eqPrefix);
        target.add(Map.of("id", "#gt6ce:" + snake + "/" + material, "required", false));
        if ("wireGt01".equals(eqPrefix)) {
            target.add(Map.of("id", "#gt6ce:wire_01/" + material, "required", false));
        }
    }

    private static Collection<?> preferredIron(String path, Collection<?> values) {
        if (!path.contains("/technology/any_iron_") && !path.contains("/technology/any_fe_")
                && !path.contains("/any_iron_or_steel.json")) return values;
        return values.stream().sorted(Comparator.comparingInt(value -> {
            String id = value.toString();
            return id.endsWith("_iron") || id.equals("minecraft:iron_ingot") || id.endsWith("/iron") ? 0 : 1;
        })).toList();
    }

    /** GT6 {@code ANY.Iron} members for the gem-tipped pickaxe rows, Enori included. */
    private static boolean anyIronHead(MaterialPrefix prefix, gregtech.api.material.GTMaterial material) {
        if (prefix != MaterialPrefix.toolHeadRawPickaxe && prefix != MaterialPrefix.toolHeadPickaxe) return false;
        var resolved = material.resolve();
        if ("Enori".equals(resolved.getName())) return true;
        return MaterialGroups.contains(MaterialGroups.Iron, resolved);
    }

    /** Owned items and explicitly registered compositions only. Tag-derived data must not re-enter this pack. */
    private static MaterialEquivalence.Form registeredForm(Item item) {
        if (item instanceof gregtech.engine.material.MaterialFormItem materialItem)
            return new MaterialEquivalence.Form(materialItem.getPrefix(), materialItem.getMaterial().resolve());
        var data = gregtech.engine.material.ItemMaterialRegistry.declared(item).orElse(null);
        if (data == null || data.prefix() == null || data.components().size() != 1
                || data.amount() != data.prefix().getMaterialWeight()) return null;
        return new MaterialEquivalence.Form(data.prefix(), data.material().resolve());
    }

    /** Vanilla dye colour of a GT6 dye dust, or null for every other form. */
    private static String dyeTagColor(MaterialEquivalence.Form form) {
        if (form.prefix() != MaterialPrefix.dust) return null;
        return gregtech.content.tool.PaintingRules.dyeColor(form.material().getName());
    }

    /** Aggregate tag value list for one material (forms + its blocks). */
    private static void addMaterial(Map<String,Set<String>> target,gregtech.api.material.GTMaterial material,String value) {
        if (material==null||!material.isValid())return;
        target.computeIfAbsent(MaterialEquivalence.materialName(material),k->new TreeSet<>()).add(value);
    }

    private static void addSpecialProcessTags(Map<String, Set<String>> tags) {
        var catalog = MaterialViews.catalog();
        var published = catalog.formBindings();
        for (var method : catalog.specialProcesses().methods()) {
            for (var material : catalog.materials()) {
                var rules = catalog.processes().find(material.key(), method.process());
                if (rules.isEmpty()) continue;
                // This pack can be rebuilt before the new tags load. Never use item forms from the old tag generation.
                var bindings = new HashSet<>(published.find(material.key()));
                bindings.removeIf(binding -> {
                    if (binding.kind() != MaterialFormKind.ITEM) return false;
                    var form = registeredForm(SpecialProcessForms.item(binding));
                    return form == null || !form.material().getName().equals(material.key().name())
                            || !form.prefix().getName().equals(binding.form().name());
                });
                for (var rule : rules) {
                    boolean reagent = rule.value() instanceof SpecialProcessValue.Reagent;
                    var tag = reagent ? method.reagentTag() : method.targetTag();
                    var forms = reagent ? SpecialProcessForms.reagentForms(bindings, rule.forms()) : rule.forms();
                    for (var binding : bindings) {
                        if (!forms.contains(binding.form())) continue;
                        var item = SpecialProcessForms.item(binding);
                        if (item != Items.AIR)
                            add(tags, tag.namespace(), "items", tag.path(), BuiltInRegistries.ITEM.getKey(item).toString());
                        if (reagent) {
                            var fluid = SpecialProcessForms.fluid(binding);
                            if (fluid != Fluids.EMPTY)
                                add(tags, tag.namespace(), "fluids", tag.path(), BuiltInRegistries.FLUID.getKey(fluid).toString());
                        }
                    }
                }
            }
        }
    }
    private static void add(Map<String,Set<String>> tags,String ns,String kind,String path,String value) {
        kind = tagKind(kind);
        addOne(tags,ns,kind,path,value);
        // NeoForge reads the c: namespace for common tags; the forge: spelling stays for older consumers.
        if (ns.equals("forge")) addOne(tags,"c",kind,path,value);
    }
    /** Input domains have no all-material parent: it would be huge and unusable as an ingredient. */
    private static void addInputGroup(Map<String,Set<String>> tags,String kind,String path,String value) {
        tags.computeIfAbsent("gt6ce:tags/"+tagKind(kind)+"/"+path+".json",k->new TreeSet<>()).add(value);
    }
    private static void addOne(Map<String,Set<String>> tags,String ns,String kind,String path,String value) {
        tags.computeIfAbsent(ns+":tags/"+kind+"/"+path+".json",k->new TreeSet<>()).add(value);
        int slash=path.indexOf('/');
        if (slash>0) tags.computeIfAbsent(ns+":tags/"+kind+"/"+path.substring(0,slash)+".json",k->new TreeSet<>()).add("#"+ns+":"+path);
    }
    /**
     * 1.21 registries use singular resource directories. Historical callers still supply plural
     * Forge names; normalize before both leaf and parent creation.
     */
    private static String tagKind(String kind) {
//? if >=1.21.1 {
        /*return switch (kind) { case "items" -> "item"; case "blocks" -> "block"; case "fluids" -> "fluid"; default -> kind; };
*///?} else {
        return kind;
//?}
    }
    /** 1.21.1 stores tags under singular directories; callers keep the 1.20.1 plural spelling. */
    private static String tagPath(String path) {
//? if >=1.21.1 {
        /*return path.replace(":tags/items/", ":tags/item/")
                .replace(":tags/blocks/", ":tags/block/")
                .replace(":tags/fluids/", ":tags/fluid/");
*///?} else {
        return path;
//?}
    }
    public IoSupplier<InputStream> getRootResource(String... path) {
        if (path.length!=1||!path[0].equals("pack.mcmeta"))return null;
        return ()->new ByteArrayInputStream(("{\"pack\":{\"pack_format\":"
                + SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA)
                + ",\"description\":\"GregTech material tags\"}}").getBytes(StandardCharsets.UTF_8));
    }
    public IoSupplier<InputStream> getResource(PackType type,ResourceLocation id) {
        if (type!=PackType.SERVER_DATA)return null; var bytes=data().get(id);
        return bytes==null?null:()->new ByteArrayInputStream(bytes);
    }
    public void listResources(PackType type,String ns,String path,ResourceOutput out) {
        // This pack contains only tags; data-map and recipe scans cannot return any entries.
        if (type != PackType.SERVER_DATA || !(path.equals("tags") || path.startsWith("tags/"))) return;
        var data = data();
        for (var id : index.under(ns, path)) {
            byte[] bytes = data.get(id);
            if (bytes != null) out.accept(id, () -> new ByteArrayInputStream(bytes));
        }
    }
    @Override
    public Set<String> getNamespaces(PackType type) {
        if (type != PackType.SERVER_DATA) return Set.of();
        var namespaces = new HashSet<>(Set.of("forge", "gt6ce", "minecraft", "c"));
        for (var method : MaterialViews.catalog().specialProcesses().methods())
            namespaces.add(method.process().id().namespace());
        return Set.copyOf(namespaces);
    }

    public void close() { resources=null; index=null; }
}
