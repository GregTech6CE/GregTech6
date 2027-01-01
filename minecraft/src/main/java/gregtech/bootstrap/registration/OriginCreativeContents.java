package gregtech.bootstrap.registration;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.content.creative.*;
import gregtech.content.item.*;
import gregtech.engine.material.ItemMaterialForms;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;

/** Loader boundary: source categories/order with native stacks, colors and charged variants. */
public final class OriginCreativeContents {
    private OriginCreativeContents() {}

    private static Map<String, List<ItemStack>> pages;
    private static Object pagesEnchantmentRegistry;

    public static String family(Item item) {
        String id = BuiltInRegistries.ITEM.getKey(item).getPath();
        if (item instanceof RadiationSuitItem) return "equipment";
        if (item instanceof CanvasItem) return "equipment";
        if (item instanceof GuideBookItem || id.equals("dusty_guide_book") || id.equals("loot_chest_books"))
            return "books";
        if (item instanceof GTToolItem) return "tools";
        if (item instanceof ElectricToolItem) return "tools";
        if (item instanceof gregtech.content.item.PanelItemView) return "panels";
        if (item instanceof ChemicalBatteryItem) return "batteries";
        // Shapes are accessories, even when their translated name matches "Extruder".
        if (id.startsWith("extruder_shape_") || id.startsWith("low_heat_extruder_shape_")) return "molds";

        // Empty creative infinite fluid tank lives alongside regular fluid containers.
        if (id.equals("creative_fluid_tank")) return "fluid_containers";

        if (item instanceof BlockItem b) {
            var block = b.getBlock();
            if (block instanceof gregtech.content.block.energy.CreativeEnergyBlock creative) {
                return creative.spec().creativeTabFamily();
            }
            String type = block.getClass().getSimpleName();
            if (type.equals("GTStoneBlock") || type.equals("GTStoneSlabBlock")) return "stones";
            // Original tabDecorations content: flowers, lilies, saplings, leaves and bales.
            if (id.startsWith("flower_")
                    || id.startsWith("glowtus_")
                    || id.startsWith("sapling_")
                    || id.startsWith("leaves_")
                    || id.startsWith("bale_")) return "iconsets";
            // Original tabBlock content that the generic icon-set registration also covers.
            if (id.startsWith("planks_") || id.startsWith("log_")) return "woods";
            if (id.startsWith("crystal_ore_")) return "stones";
            if (type.equals("GTGrassBlock")) return "construction";
            if (type.startsWith("IconSet")) return "iconsets";
            if (type.equals("ConcreteBlock")
                    || type.equals("ColoredConstructionBlock")
                    || type.equals("ColoredGlassBlock")
                    || id.startsWith("glass_")
                    || id.startsWith("cfoam_")
                    || id.equals("asphalt")) return "construction";
            if (id.startsWith("safe_") || id.startsWith("key_safe_") || type.equals("SafeBlock")) return "safes";
            if (id.startsWith("advanced_crafting_table")) return "crafting_tables";
            if (id.contains("chest")) return "chests";
            if (id.startsWith("drawer_") || id.startsWith("mass_storage_") || id.startsWith("locker_"))
                return "storage";
            if (id.startsWith("logistics") || id.contains("storage_logistics")) return "logistics";
            if (id.startsWith("scaffold")) return "scaffolds";
            if (id.startsWith("sensor_")) return "sensors";
            if (id.startsWith("panel_")) return "panels";
            if (id.startsWith("rope")) return "ropes";
            if (id.startsWith("reactor_") || id.startsWith("fuel_rod_") || id.startsWith("reactor_rod_"))
                return "reactors";
            if (id.startsWith("long_dist_")) return "long_distance_transport";
            if (id.startsWith("battery_box") || id.startsWith("energy_storage_")) return "battery_boxes";
            if (id.startsWith("solar_panel")) return "solar_panels";
            if (id.startsWith("electric_motor") || id.startsWith("flux_motor")) return "motors";
            if (id.startsWith("electric_generator")
                    || id.startsWith("electric_dynamo")
                    || id.startsWith("flux_dynamo")
                    || id.startsWith("dynamo")) return "dynamos";
            if (id.startsWith("electric_heater") || id.startsWith("flux_heater")) return "heaters";
            if (id.startsWith("electric_cooler") || id.startsWith("flux_cooler")) return "coolers";
            if (id.contains("turbine") && !id.startsWith("large_") && !id.endsWith("_turbine_main_housing"))
                return "turbines";
            if (id.startsWith("boiler_tank")) return "steam_boilers";
            if (id.startsWith("engine_rotation_")) return "axles";
            if (id.startsWith("engine_") || id.startsWith("steam_engine_") || id.startsWith("gas_engine_"))
                return "engines";
            if (id.startsWith("pump_") || id.startsWith("rotational_pump")) return "pumps";
            if (id.startsWith("magnet_")) return "magnets";
            if (id.startsWith("transformer_")) return "transformers";
            if (id.startsWith("axle_") || id.startsWith("gearbox_")) return "axles";
            if (id.startsWith("pipe_") || id.startsWith("fluid_pipe_")) return "pipes";
            if (id.startsWith("item_pipe")) return "item_pipes";
            if (id.startsWith("hopper_") || id.startsWith("queue_hopper_")) return "hoppers";
            if (block instanceof gregtech.content.block.machine.BasicMachineBlock machine)
                return gregtech.content.machine.BasicMachineCatalog.isMultiblock(
                                machine.basicSpec().machineName())
                        ? "multiblocks"
                        : "basic_machines";
            if (id.startsWith("basic_machine") || type.equals("FuelGeneratorBlock")) return "basic_machines";
            if (id.startsWith("usb_") || id.startsWith("hdd_")) return "computing";
            // Per-material variants whose base id is already in the source catalog.
            if (id.startsWith("bottle_crate") || id.startsWith("bookshelf") || id.startsWith("locker"))
                return "storage";
            if (id.startsWith("advanced_crafting_table") || id.startsWith("charging_crafting_table"))
                return "crafting_tables";
            if (id.startsWith("anvil") || id.equals("plant_pot") || id.equals("sap_bag")) return "tool_blocks";
            if (id.startsWith("block_ore_")) return "stones";
            if (id.startsWith("fluid_cell")
                    || id.startsWith("fluid_measuring_pot")
                    || id.startsWith("fluid_barometer")
                    || id.equals("fluid_cup")
                    || id.equals("fluid_jug")
                    || id.equals("fluid_thermos")) return "fluid_containers";
            if (id.startsWith("concrete")
                    || id.startsWith("asphalt")
                    || id.startsWith("track")
                    || id.equals("railroad")
                    || id.equals("mud")
                    || id.equals("turf")) return "construction";
            if (id.startsWith("rotation_transformer")) return "axles";
            if (id.startsWith("laser_absorber")) return "laser_absorbers";
            if (id.startsWith("co2_laser")) return "lasers";
            if (id.startsWith("auto_hammer") || id.startsWith("auto_igniter")) return "automatic_tools";
            if (id.startsWith("zpm_discharger")) return "zpm";
            if (id.startsWith("sand_")) return "stones";
            if (id.startsWith("clay_")) return "iconsets";
            if (id.startsWith("bars_") || id.startsWith("spike")) return "tool_blocks";
            if (id.startsWith("filter_")) return "sorting";
        }
        var source = SourceCreativeCatalog.entry(id);
        if (source != null && CreativeTabCatalog.FAMILIES.contains(source.family())) return source.family();
        if (item instanceof BlockItem b) {
            String idClass = b.getBlock().getClass().getSimpleName();
            if (id.startsWith("burning_box") || idClass.contains("BurningBox")) return "burning_boxes";
            if (id.contains("crucible") && !id.contains("large")) return "smelting_crucibles";
            if (id.startsWith("mold") || id.contains("casting_basin")) return "molds";
            if (id.contains("faucet") || id.contains("crossing")) return "crucibles_faucets";
            if (id.startsWith("large_")
                    || idClass.contains("Controller")
                    || idClass.equals("MultiblockPortBlock")
                    || idClass.equals("AddonEnergyPartBlock")) return "multiblocks";
            if (idClass.contains("Leaves") || idClass.contains("Sapling")) return "iconsets";
            if (idClass.contains("Wood") || idClass.contains("Log") || id.contains("planks")) return "woods";
            if (idClass.contains("Wire")) return id.contains("redstone") ? "redstone_wires" : "wires";
            if (idClass.contains("Tank") || idClass.contains("Drum") || idClass.contains("PortableFluid"))
                return "fluid_containers";
            if (idClass.contains("Tool")
                    || idClass.contains("Crank")
                    || idClass.contains("Processing")
                    || idClass.contains("FluidAttachment")) return "tool_blocks";
            return "untyped";
        }
        return "technology";
    }

    public static synchronized Map<String, List<ItemStack>> pages() {
        var enchantmentRegistry = gregtech.bridge.stack.EnchantmentCompat.activeRegistryIdentity();
        if (pages != null && pagesEnchantmentRegistry == enchantmentRegistry) return pages;
        var result = new LinkedHashMap<String, List<ItemStack>>();
        for (String family : CreativeTabCatalog.FAMILIES) result.put(family, new ArrayList<>());
        var items = new ArrayList<Item>();
        for (var item : BuiltInRegistries.ITEM) {
            var itemId = BuiltInRegistries.ITEM.getKey(item);
            boolean addonMachine = item instanceof BlockItem blockItem
                    && blockItem.getBlock() instanceof gregtech.content.block.machine.BasicMachineBlock machine
                    && !REGISTRY_NAMESPACE.equals(machine.basicSpec().namespace());
            boolean addonPipe = item instanceof BlockItem pipeItem
                    && (pipeItem.getBlock() instanceof gregtech.content.transport.pipe.fluid.FluidPipeBlock
                            || pipeItem.getBlock() instanceof gregtech.content.transport.pipe.item.ItemPipeBlock);
            boolean addonPart = item instanceof BlockItem partItem
                    && (partItem.getBlock() instanceof gregtech.content.block.machine.MultiblockPortBlock
                            || partItem.getBlock() instanceof gregtech.content.block.machine.AddonEnergyPartBlock);
            if ((!itemId.getNamespace().equals(REGISTRY_NAMESPACE) && !addonMachine && !addonPipe && !addonPart)
                    || ItemMaterialForms.nativeItemForm(item) != null && !(item instanceof EnergyCrystalItem)
                    || item instanceof CreativeTabIconItem) continue;
            if (ItemMaterialForms.nativeBlockForm(item) != null) continue;
            if (java.util.Set.of("fluid_spring", "tap", "fluid_funnel", "cap_nozzle", "nozzle")
                    .contains(BuiltInRegistries.ITEM.getKey(item).getPath())) continue;
            // GT6 marks the used and broken lighter variants TD.Creative.HIDDEN.
            if (gregtech.content.registry.GTMultiItems.creativeHidden(itemId)) continue;

            if (!gregtech.content.item.CatalogVisibility.visible(new ItemStack(item))) continue;
            items.add(item);
        }
        // Source registration order within a category; tiered basic machines group by family and
        // ascending voltage tier (LV -> MV -> HV -> EV -> IV), other newly ported entries by stable ID.
        items.sort(Comparator.comparingInt((Item item) -> {
                    // Original canvas loop immediately precedes Magic Research Paper (MultiItemRandomTools).
                    if (item instanceof CanvasItem)
                        return SourceCreativeCatalog.entry("magic_research_paper_introduction")
                                .order();
                    if (item instanceof GuideBookItem) return 0;
                    String path = BuiltInRegistries.ITEM.getKey(item).getPath();
                    if (path.equals("dusty_guide_book")) return 1;
                    if (path.equals("loot_chest_books")) return 2;
                    if (item instanceof gregtech.content.item.PanelItemView panel)
                        return panel.panelSpec().order();
                    if (item instanceof GTToolItem tool) return tool.toolType().gt6Id();
                    var source = SourceCreativeCatalog.entry(path);
                    return source == null ? Integer.MAX_VALUE : source.order();
                })
                .thenComparingInt(item ->
                        item instanceof CanvasItem canvas ? canvas.variant().originalId() : Integer.MAX_VALUE)
                .thenComparing(item -> item instanceof BlockItem block
                                && block.getBlock() instanceof gregtech.content.block.machine.BasicMachineBlock machine
                        ? machine.basicSpec().machineName()
                        : BuiltInRegistries.ITEM.getKey(item).getPath())
                .thenComparingInt(item -> item instanceof BlockItem block
                                && block.getBlock() instanceof gregtech.content.block.machine.BasicMachineBlock machine
                        ? machine.basicSpec().tier()
                        : Integer.MAX_VALUE)
                .thenComparing(item -> BuiltInRegistries.ITEM.getKey(item).getPath()));
        for (var item : items) {
            if (item instanceof BlockItem construction
                    && gregtech.content.registry.GTConstructionVariants.legacy(construction.getBlock())) continue;
            if (item instanceof gregtech.content.item.PanelItemView panel
                    && !panel.panelSpec().canonical()) continue;
            var page = result.get(family(item));
            if (item instanceof GTToolItem tool) {
                var type = tool.toolType();
                var head = gregtech.content.tool.OriginalToolMaterials.displayHead(type.definition());
                var handle = type.requiresHeadAssembly()
                        ? gregtech.content.tool.OriginalToolMaterials.defaultHandle(head)
                        : head;
                page.add(GTToolItem.create(
                        type, head, handle == null ? gregtech.content.material.generated.WoodMaterials.Wood : handle));
            } else if (item instanceof ElectricToolItem electric) {
                if (electric.isPowerUnitItem()) {
                    page.add(electric.emptyChassis());
                } else {
                    var assembly = gregtech.content.tool.ElectricToolAssembly.byItem(electric);
                    if (assembly == null || !assembly.isPowerUnit()) {
                        page.add(electric.emptyChassis());
                    }
                    // Creative convenience: fully charged with a top-quality head and default battery.
                    page.add(
                            assembly != null
                                    ? electric.assembledCharged(
                                            gregtech.content.material.Materials.Adamantium, assembly.defaultBattery())
                                    : electric.assembledCharged(
                                            gregtech.content.material.Materials.Adamantium,
                                            electric.defaultCapacity()));
                }
            } else if (item instanceof ChemicalBatteryItem battery) {
                page.add(new ItemStack(item));
                var charged = new ItemStack(item);
                battery.setCharge(charged, battery.spec().capacity());
                page.add(charged);
            } else if (item instanceof gregtech.content.item.ScannerItem scanner) {
                page.add(scanner.charged());
            } else if (item instanceof BlockItem b
                    && b.getBlock() instanceof gregtech.content.block.misc.FixedConstructionColor) {
                page.add(new ItemStack(item));
            } else if (item instanceof BlockItem b
                    && (b.getBlock() instanceof gregtech.content.block.misc.ConcreteBlock
                            || b.getBlock() instanceof gregtech.content.block.misc.ColoredConstructionBlock)) {
                for (int meta = 0; meta < 16; meta++)
                    page.add(gregtech.content.block.misc.ConcreteBlock.coloredItem(
                            b.getBlock(), DyeColor.byId(15 - meta)));
            } else if (item instanceof BlockItem b
                    && b.getBlock() instanceof gregtech.content.block.misc.ColoredGlassBlock) {
                for (int meta = 0; meta < 16; meta++)
                    page.add(gregtech.content.block.misc.ColoredGlassBlock.coloredItem(
                            b.getBlock(), DyeColor.byId(15 - meta)));
            } else if (BuiltInRegistries.ITEM.getKey(item).getPath().equals("zpm"))
                page.add(gregtech.content.energy.ZpmEnergy.charged());
            else if (item instanceof ScannerItem scanner) page.add(scanner.chargedStack());
            else if (item instanceof gregtech.content.block.machine.CreativeFluidTankBlockItem) {
                page.add(new ItemStack(item));
                page.addAll(gregtech.engine.fluid.CreativeFluidTankData.defaultCatalogVariants(
                        gregtech.bridge.stack.RegistryContext.current()));
            } else if (item instanceof GuideBookItem) {
                page.add(gregtech.content.book.GTBooks.guideStack());
                for (var entry : gregtech.content.book.GuideBookCatalog.all()) {
                    page.add(gregtech.content.book.GTBooks.manualStack(entry));
                }
            } else page.add(new ItemStack(item));
        }
        result.replaceAll((family, stacks) -> List.copyOf(stacks));
        pages = Collections.unmodifiableMap(result);
        pagesEnchantmentRegistry = enchantmentRegistry;
        return pages;
    }

    public static Collection<ItemStack> contents(String family) {
        return pages().getOrDefault(family, List.of());
    }

    public static ItemStack icon(String family) {
        var stacks = contents(family);
        return stacks.isEmpty()
                ? new ItemStack(Items.IRON_BLOCK)
                : stacks.iterator().next().copy();
    }
}
