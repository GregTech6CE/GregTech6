/* Copyright (c) 2026 GregTech-6 Team; LGPL-3.0-or-later. */
package gregtech.content.creative;

import gregtech.content.creative.SourceCreativeCatalog.Entry;
import gregtech.content.data.SourceBlockProperties;
import gregtech.content.energy.AxleCatalog;
import gregtech.content.energy.BatteryBoxDefinitions;
import gregtech.content.energy.BoilerCatalog;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.energy.EnergyCrystalSpec;
import gregtech.content.energy.FluxRotaryCatalog;
import gregtech.content.energy.GearboxCatalog;
import gregtech.content.energy.HeatExchangerCatalog;
import gregtech.content.energy.PowerCellSpec;
import gregtech.content.energy.PumpCatalog;
import gregtech.content.energy.WireCatalog;
import gregtech.content.logistics.LongDistanceCatalog;
import gregtech.content.machine.BasicMachineCatalog;
import gregtech.content.recipe.TechnologicalItemDefinitions;
import gregtech.content.registry.GTStorageMetals;
import gregtech.content.storage.ItemBarrelCatalog;
import gregtech.content.tool.AutomaticToolRules;
import gregtech.content.tool.WoodenBucketCatalog;
import gregtech.content.transport.ItemPipeCatalog;
import gregtech.content.transport.fluid.CheapWoodBarrelCatalog;
import gregtech.content.transport.fluid.FluidTransportDefinitions;
import gregtech.engine.fluid.PortableFluidContainerSpec;
import gregtech.engine.machine.ItemPipeSpec;
import gregtech.engine.machine.PipeSpec;
import gregtech.engine.sensor.SensorCatalog;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Authoritative creative tab family/order table derived from built-in catalogs in GT6 registration
 * order ({@code Loader_MultiTileEntities} and {@code MultiItemTechnological}). Overrides missing,
 * colliding, or misrouted entries from the legacy {@link SourceCreativeCatalog} export.
 */
final class CreativeOrderOverrides {
    private CreativeOrderOverrides() {}

    private static final class Holder {
        static final Map<String, Entry> ENTRIES = build();
    }

    static Entry entry(String id) {
        return Holder.ENTRIES.get(id);
    }

    private static Map<String, Entry> build() {
        var map = new HashMap<String, Entry>(2048);
        populateEnergyStorage(map);
        populateEnergyConverters(map);
        populateTransportAndWires(map);
        populateThermalAndKinetic(map);
        populateBasicAndMultiblocks(map);
        populateToolsAndTechnology(map);
        populateFluidContainersAndMisc(map);
        populateStorageMetalsets(map);
        populateSmeltery(map);
        return Map.copyOf(map);
    }

    /**
     * Battery boxes, crystal chargers, chemical batteries, energy crystals, portable power cells,
     * and ZPM devices. Battery boxes and crystal chargers interleave regular and large variants per
     * voltage tier, matching the GT6 registration loops in {@code Loader_MultiTileEntities}.
     */
    private static void populateEnergyStorage(Map<String, Entry> map) {
        List<String> tiers = BatteryBoxDefinitions.TIERS;
        for (int tier = 0; tier < tiers.size(); tier++) {
            String suffix = tiers.get(tier);
            put(map, "battery_box_" + suffix, "battery_boxes", 10080 + tier * 2);
            put(map, "energy_storage_" + suffix, "battery_boxes", 10080 + tier * 2 + 1);
            put(map, "crystal_charger_" + suffix, "crystal_chargers", 10130 + tier * 2);
            put(map, "large_crystal_charger_" + suffix, "crystal_chargers", 10130 + tier * 2 + 1);
        }

        for (var spec : ChemicalBatterySpec.all()) {
            put(map, spec.id(), "batteries", 14000 + spec.chemistry().ordinal() * 10 + spec.tier());
        }
        var crystalForms = EnergyCrystalSpec.FORMS;
        for (int tier = 0; tier < crystalForms.size(); tier++) {
            String prefix = crystalForms.get(tier).getRegistryName();
            put(map, prefix + "_energiumred", "batteries", 14500 + tier);
            put(map, prefix + "_energiumcyan", "batteries", 14510 + tier);
        }

        // GT6 registers Hydrogen cells (14700..14701) before Aneutronic Fusion cells (14600..14601).
        for (int i = 0; i < PowerCellSpec.ALL.size(); i++) {
            put(map, PowerCellSpec.ALL.get(i).id(), "portable_power_cells", 14600 + i);
        }

        put(map, "zpm_discharger_basic", "zpm", 11170);
        put(map, "zpm_discharger_advanced", "zpm", 11171);
        put(map, "zpm", "zpm", 14999);
        put(map, "magic_field_absorber", "magical_energy_production", 10180);
    }

    /** Motors, dynamos, transformers, lasers, laser absorbers, quantum energizers, and exchangers. */
    private static void populateEnergyConverters(Map<String, Entry> map) {
        String[] electricTiers = {"lv", "mv", "hv", "ev", "iv"};
        for (int i = 0; i < electricTiers.length; i++) {
            String tier = electricTiers[i];
            put(map, "electric_motor_" + tier, "motors", 10021 + i);
            put(map, "electric_dynamo_" + tier, "dynamos", 10111 + i);
            put(map, "co2_laser_" + tier, "lasers", 10101 + i);
            put(map, "flux_laser_" + tier, "lasers", 11101 + i);
            put(map, "laser_absorber_" + tier, "laser_absorbers", 10151 + i);
        }
        for (int i = 0; i < FluxRotaryCatalog.TIERS.size(); i++) {
            String tier = FluxRotaryCatalog.TIERS.get(i).tier();
            put(map, "flux_motor_" + tier, "motors", 11021 + i);
            put(map, "flux_dynamo_" + tier, "dynamos", 11111 + i);
        }

        String[] transformerSteps = {
            "ulv_lv", "lv_mv", "mv_hv", "hv_ev", "ev_iv", "iv_luv", "luv_zpm", "zpm_uv", "uv_xv"
        };
        for (int i = 0; i < transformerSteps.length; i++) {
            put(map, "transformer_" + transformerSteps[i], "transformers", 10040 + i);
        }

        String[] quantumTiers = {"ev", "iv", "luv", "zpm", "uv"};
        for (int i = 0; i < quantumTiers.length; i++) {
            put(map, "quantum_energizer_" + quantumTiers[i], "quantum_energizers", 10121 + i);
        }

        for (var spec : HeatExchangerCatalog.ALL) {
            put(map, spec.id(), "heat_exchangers", spec.sourceId());
        }
    }

    /** Long-distance transport, electric wires/cables, signal wires, and fluid/item pipes. */
    private static void populateTransportAndWires(Map<String, Entry> map) {
        int ldOrder = 10060;
        for (var spec : LongDistanceCatalog.ALL) {
            if (!spec.sourceLine()) {
                put(map, spec.id(), "long_distance_transport", ldOrder++);
            }
        }
        for (var spec : LongDistanceCatalog.LINES) {
            if (!spec.kind().equals("WIRE")) {
                put(map, spec.id(), "long_distance_transport", ldOrder++);
            }
        }
        for (var spec : LongDistanceCatalog.LINES) {
            if (spec.kind().equals("WIRE")) {
                put(map, spec.id(), "long_distance_transport", ldOrder++);
            }
        }

        int wireOrder = 28000;
        for (var spec : WireCatalog.specifications()) {
            put(map, WireCatalog.registryId(spec), "wires", wireOrder++);
        }

        put(map, "wire_01_redalloy", "redstone_wires", 27000);
        put(map, "cable_01_redalloy", "redstone_wires", 27006);
        put(map, "wire_01_signalum", "redstone_wires", 27050);
        put(map, "cable_01_signalum", "redstone_wires", 27056);
        put(map, "wire_01_lumium", "redstone_wires", 27500);
        put(map, "cable_01_lumium", "redstone_wires", 27506);

        int fluidPipeOrder = 26000;
        for (String suffix : FluidTransportDefinitions.builtinFluidSuffixes()) {
            for (var size : PipeSpec.PipeSize.values()) {
                put(map, "pipe_" + size.name().toLowerCase(Locale.ROOT) + "_" + suffix, "pipes", fluidPipeOrder++);
            }
        }

        int itemPipeOrder = 25000;
        for (var mat : ItemPipeCatalog.ITEM_PIPE_MATS) {
            for (var size : ItemPipeSpec.ItemPipeSize.values()) {
                put(map, size.id(mat.idSuffix()), "item_pipes", itemPipeOrder++);
            }
        }
    }

    /** Burning boxes, steam boilers, engines, axles/gearboxes, pumps, auto tools, and reactors. */
    private static void populateThermalAndKinetic(Map<String, Entry> map) {
        // Brick solid burning box sits first in GT6's Burning Boxes tab.
        put(map, "burning_box_solid_brick", "burning_boxes", 0);
        String[] burningGroups = {
            "burning_box_solid_",
            "burning_box_solid_dense_",
            "burning_box_liquid_",
            "burning_box_liquid_dense_",
            "burning_box_gas_",
            "burning_box_gas_dense_",
            "burning_box_fluidbed_",
            "burning_box_fluidbed_dense_"
        };
        String[] burningMaterials = {
            "lead",
            "bismuth",
            "bronze",
            "arsenic_copper",
            "arsenic_bronze",
            "invar",
            "steel",
            "chromium",
            "titanium",
            "netherite",
            "tungsten",
            "tungsten_steel",
            "ta4hfc5"
        };
        for (int g = 0; g < burningGroups.length; g++) {
            boolean skipsLeadAndBismuth = g >= 2 && g <= 5;
            for (int m = 0; m < burningMaterials.length; m++) {
                if (skipsLeadAndBismuth && m < 2) continue;
                put(map, burningGroups[g] + burningMaterials[m], "burning_boxes", 1 + g * 20 + m);
            }
        }

        var boilers = BoilerCatalog.all();
        int regularBoiler = 1200;
        int strongBoiler = 1250;
        for (var boiler : boilers) {
            put(map, boiler.id(), "steam_boilers", boiler.strong() ? strongBoiler++ : regularBoiler++);
        }

        String[] steamEngines = {
            "lead",
            "tin_alloy",
            "bronze",
            "arsenic_copper",
            "arsenic_bronze",
            "brass",
            "invar",
            "ironwood",
            "steel",
            "fiery_steel",
            "chromium",
            "titanium",
            "tungsten",
            "tungsten_steel"
        };
        for (int i = 0; i < steamEngines.length; i++) {
            put(map, "engine_steam_" + steamEngines[i], "engines", 1300 + i);
            put(map, "engine_steam_strong_" + steamEngines[i], "engines", 1350 + i);
        }
        String[] dieselEngines = {
            "bronze", "arsenic_copper", "arsenic_bronze", "steel", "invar", "titanium", "tungsten_steel", "iridium"
        };
        for (int i = 0; i < dieselEngines.length; i++) {
            put(map, "engine_diesel_" + dieselEngines[i], "engines", 9140 + i);
        }
        String[] electricEngines = {"galvanized_steel", "aluminium", "stainless_steel", "chromium", "titanium"};
        for (int i = 0; i < electricEngines.length; i++) {
            put(map, "engine_electric_" + electricEngines[i], "engines", 10011 + i);
        }
        String[] fluxEngines = {"lead", "invar", "electrum", "enderium_base", "enderium"};
        for (int i = 0; i < fluxEngines.length; i++) {
            put(map, "engine_flux_" + fluxEngines[i], "engines", 11011 + i);
        }

        // GT6 kinetic() registers 7 blocks per material: 4 axles, rotation engine, transformer, gearbox.
        var kineticTiers = GearboxCatalog.tiers();
        for (int m = 0; m < kineticTiers.length; m++) {
            String suffix = kineticTiers[m].suffix();
            String rotationSuffix = suffix.equals("tungstensteel") ? "tungsten_steel" : suffix;
            int base = 24000 + m * 10;
            for (int size = 1; size <= 4; size++) {
                put(map, "axle_" + suffix + "_" + size, "axles", base + size - 1);
            }
            put(map, "engine_rotation_" + rotationSuffix, "axles", base + 4);
            put(map, "rotation_transformer_" + suffix, "axles", base + 5);
            put(map, "gearbox_" + suffix, "axles", base + 6);
        }
        // Keep AxleCatalog referenced so any added axle family stays audited by tests.
        int extraAxle = 24200;
        for (var axle : AxleCatalog.specifications()) {
            map.putIfAbsent(axle.id(), new Entry("axles", extraAxle++));
        }

        var pumps = PumpCatalog.all();
        for (int i = 0; i < pumps.size(); i++) {
            put(map, pumps.get(i).id(), "pumps", 16001 + i);
        }

        int hammerOrder = 15001;
        int igniterOrder = 15010;
        for (var profile : AutomaticToolRules.ALL) {
            put(map, profile.id(), "automatic_tools", profile.igniter() ? igniterOrder++ : hammerOrder++);
        }

        put(map, "reactor_core", "reactors", 330);
        put(map, "reactor_core_2x2", "reactors", 331);
        put(map, "reactor_casing", "reactors", 332);
        put(map, "fuel_rod_mox", "reactors", 348);
        put(map, "fuel_rod_am_243", "reactors", 351);
    }

    /** Single-block basic machines (GT6 20001..22010) and multiblock controllers/parts. */
    private static void populateBasicAndMultiblocks(Map<String, Entry> map) {
        for (var entry : BasicMachineCatalog.creativeEntries()) {
            if (!entry.multiblock()) {
                put(map, entry.id(), "basic_machines", entry.sourceId());
            }
        }

        // Preserve original multiblock sequence scaled by 10 to resolve pair collisions and gaps.
        for (var entry : SourceCreativeCatalog.baseEntries().entrySet()) {
            if (entry.getValue().family().equals("multiblocks")) {
                put(map, entry.getKey(), "multiblocks", entry.getValue().order() * 10);
            }
        }
        put(map, "tank_wall", "multiblocks", 5691);
        put(map, "tank_wall_dense", "multiblocks", 5801);
        put(map, "implosion_compressor_wall", "multiblocks", 5831);
        put(map, "ventilation_unit", "multiblocks", 6020);
        put(map, "fusion_ventilation_unit", "multiblocks", 6021);
        put(map, "versatile_processor_unit", "multiblocks", 6030);
        put(map, "versatile_quadcore_processor_unit", "multiblocks", 6031);
        put(map, "logic_processor_unit", "multiblocks", 6040);
        put(map, "logic_quadcore_processor_unit", "multiblocks", 6041);
        put(map, "control_processor_unit", "multiblocks", 6050);
        put(map, "control_quadcore_processor_unit", "multiblocks", 6051);
        put(map, "storage_quadcore_processor_unit", "multiblocks", 6060);
        put(map, "conversion_processor_unit", "multiblocks", 6070);
        put(map, "conversion_quadcore_processor_unit", "multiblocks", 6071);
        put(map, "coke_oven_main", "multiblocks", 6080);

        String[] multiblockControllers = {
            "distillation_tower_main",
            "cryo_distillation_main",
            "implosion_compressor_main",
            "largecentrifuge_tungsten_steel",
            "largeelectrolyzer_stainless_steel",
            "largecoagulator_stainless_steel",
            "largeautoclave_stainless_steel",
            "largebath_stainless_steel",
            "largemixer_stainless_steel",
            "largefermenter_stainless_steel",
            "largeoven_invar",
            "largesluice_titanium",
            "largecrusher_tungsten_steel",
            "largeshredder_tungsten_steel",
            "largesqueezer_steel",
            "largemassfab_lead",
            "fusion_reactor_main",
            "heat_exchanger_main"
        };
        for (int i = 0; i < multiblockControllers.length; i++) {
            put(map, multiblockControllers[i], "multiblocks", 6340 + i * 10);
        }
    }

    /** Electric tools, technological components, covers, circuits, USB items, and selector tags. */
    private static void populateToolsAndTechnology(Map<String, Entry> map) {
        // Electric tools follow GT6 manual tools (gt6Id 0..99) grouped by tool family and LV..HV tier.
        String[] electricTools = {
            "electric_tool_power_unit_lv",
            "electric_tool_power_unit_mv",
            "electric_tool_power_unit_hv",
            "electric_mining_drill",
            "electric_mining_drill_mv",
            "electric_mining_drill_hv",
            "electric_chainsaw",
            "electric_chainsaw_mv",
            "electric_chainsaw_hv",
            "electric_wrench",
            "electric_wrench_mv",
            "electric_wrench_hv",
            "electric_jackhammer_hv",
            "electric_buzzsaw",
            "electric_screwdriver",
            "electric_drill",
            "electric_mixer",
            "electric_trimmer"
        };
        for (int i = 0; i < electricTools.length; i++) {
            put(map, electricTools[i], "tools", 100 + i);
        }

        // GT6 MultiItemTechnological ascending metadata bands.
        String[] covers = {
            "blank_cover",
            "crafting_table_cover",
            "machine_status_display_cover",
            "automatic_machine_switch",
            "energy_display_cover",
            "redstone_machine_switch",
            "auto_redstone_machine_switch",
            "redstone_selector",
            "manual_selector",
            "auto_reboot_switch_1m",
            "auto_reboot_switch_5m",
            "auto_reboot_switch_10m",
            "auto_reboot_switch_20m",
            "auto_reboot_switch_30m",
            "energy_sensor",
            "activity_detector_possible",
            "activity_detector_running",
            "activity_detector_processing",
            "progress_sensor",
            "activity_detector_success",
            "drain",
            "redstone_emitter",
            "air_vent",
            "item_filter",
            "fluid_filter",
            "cover_controller",
            "shutter_cover",
            "button_panel_selector",
            "warning_cover",
            "redstone_conductor_cover_accept",
            "redstone_conductor_cover_emit",
            "item_retriever_cover"
        };
        for (int i = 0; i < covers.length; i++) {
            put(map, covers[i], "technology", 1000 + i);
        }

        String[] logistics = {
            "logistics_display_cpu_logic",
            "logistics_display_cpu_control",
            "logistics_display_cpu_storage",
            "logistics_display_cpu_conversion",
            "filtered_logistics_export_bus_fluid",
            "filtered_logistics_import_bus_fluid",
            "filtered_logistics_storage_bus_fluid",
            "filtered_logistics_export_bus_item",
            "filtered_logistics_import_bus_item",
            "filtered_logistics_storage_bus_item",
            "generic_logistics_export_bus",
            "generic_logistics_import_bus",
            "generic_logistics_storage_bus",
            "logistics_dump_bus_item"
        };
        for (int i = 0; i < logistics.length; i++) {
            put(map, logistics[i], "technology", 1086 + i);
        }

        put(map, "pressure_value", "technology", 2000);

        int extruderOrder = 10000;
        int lowHeatOrder = 10100;
        int foodOrder = 10800;
        int pressOrder = 10896;
        int slicerOrder = 10900;
        int laserOrder = 11000;
        for (String id : TechnologicalItemDefinitions.IDS) {
            if (id.startsWith("extruder_shape_")) {
                put(map, id, "molds", extruderOrder++);
            } else if (id.startsWith("low_heat_extruder_shape_")) {
                put(map, id, "molds", lowHeatOrder++);
            } else if (id.startsWith("foodmold_shape_")) {
                put(map, id, "technology", foodOrder++);
            } else if (id.startsWith("press_bullet_casing_shape_")) {
                put(map, id, "technology", pressOrder++);
            } else if (id.startsWith("slicer_shape_")) {
                put(map, id, "technology", slicerOrder++);
            } else if (id.startsWith("laser_emitter_")) {
                put(map, id, "technology", laserOrder++);
            }
        }

        String[] componentGroups = {
            "compact_electric_motor_",
            "compact_electric_pump_",
            "compact_electric_conveyor_",
            "compact_electric_piston_",
            "compact_robot_arm_",
            "compact_force_field_emitter_",
            "compact_signal_emitter_",
            "compact_sensor_"
        };
        String[] componentTiers = {"ulv", "lv", "mv", "hv", "ev", "iv", "luv", "zpm", "uv", "puv1", "xv"};
        for (int g = 0; g < componentGroups.length; g++) {
            for (int t = 0; t < componentTiers.length; t++) {
                put(map, componentGroups[g] + componentTiers[t], "technology", 12000 + g * 20 + t);
            }
        }

        String[] batteryCells = {
            "lead_acid_cell_empty",
            "lead_acid_cell_filled",
            "alkaline_button_cell_empty",
            "alkaline_button_cell_filled",
            "nickel_cadmium_cell_empty",
            "nickel_cadmium_cell_filled",
            "lithium_cobalt_cell_empty",
            "lithium_cobalt_cell_filled",
            "lithium_manganese_cell_empty",
            "lithium_manganese_cell_filled"
        };
        for (int i = 0; i < batteryCells.length; i++) {
            put(map, batteryCells[i], "technology", 20000 + i);
        }

        String[] circuitPlates = {
            "circuit_plate",
            "circuit_wiring_copper",
            "circuit_plate_copper",
            "circuit_wire_gold",
            "circuit_plate_gold",
            "circuit_wire_platinum",
            "circuit_plate_platinum",
            "circuit_wire_magic",
            "circuit_plate_magic",
            "circuit_wire_enderium",
            "circuit_plate_enderium",
            "circuit_wire_signalum",
            "circuit_plate_signalum"
        };
        for (int i = 0; i < circuitPlates.length; i++) {
            put(map, circuitPlates[i], "technology", 30000 + i);
        }

        String[] circuitParts = {
            "circuit_part_basic",
            "circuit_part_good",
            "circuit_part_advanced",
            "circuit_part_elite",
            "circuit_part_master",
            "circuit_part_ultimate",
            "circuit_part_magic",
            "circuit_part_enderium",
            "circuit_part_signalum",
            "circuit_part_enderpearl",
            "circuit_part_endereye"
        };
        for (int i = 0; i < circuitParts.length; i++) {
            put(map, circuitParts[i], "technology", 30100 + i);
        }

        String[] circuitBoards = {
            "circuit_board_basic",
            "circuit_board_good",
            "circuit_board_advanced",
            "circuit_board_elite",
            "circuit_board_master",
            "circuit_board_ultimate",
            "circuit_board_magic",
            "circuit_board_enderium",
            "circuit_board_signalum",
            "circuit_board_power_module"
        };
        for (int i = 0; i < circuitBoards.length; i++) {
            put(map, circuitBoards[i], "technology", 30200 + i);
        }

        String[] circuits = {
            "circuit_basic",
            "circuit_good",
            "circuit_advanced",
            "circuit_elite",
            "circuit_master",
            "circuit_ultimate",
            "circuit_magic",
            "circuit_enderium",
            "circuit_signalum"
        };
        for (int i = 0; i < circuits.length; i++) {
            put(map, circuits[i], "technology", 30300 + i);
        }

        String[] crystalCircuits = {
            "crystal_circuit_diamond", "crystal_circuit_ruby", "crystal_circuit_emerald", "crystal_circuit_sapphire"
        };
        for (int i = 0; i < crystalCircuits.length; i++) {
            put(map, crystalCircuits[i], "technology", 30401 + i);
        }

        String[] crystalProcessors = {
            "crystal_processor_socket",
            "crystal_processor_diamond",
            "crystal_processor_ruby",
            "crystal_processor_emerald",
            "crystal_processor_sapphire"
        };
        for (int i = 0; i < crystalProcessors.length; i++) {
            put(map, crystalProcessors[i], "technology", 30500 + i);
        }

        for (int i = 1; i <= 4; i++) {
            put(map, "usb" + i + "_stick", "technology", 32000 + i);
            put(map, "usb" + i + "_cable", "technology", 32010 + i);
            put(map, "usb" + i + "_hdd", "technology", 32020 + i);
        }

        for (int i = 0; i < 25; i++) {
            put(map, "integrated_circuit_" + i, "technology", 33000 + i);
        }
    }

    /** Fluid containers, sensors, wooden buckets, and minor single-item overrides. */
    private static void populateFluidContainersAndMisc(Map<String, Entry> map) {
        put(map, "creative_fluid_tank", "fluid_containers", 1000);
        int cellOrder = 1100;
        int vesselOrder = 1150;
        for (var spec : PortableFluidContainerSpec.values()) {
            if (spec.id().startsWith("cell_")) {
                put(map, "fluid_" + spec.id(), "fluid_containers", cellOrder++);
            } else {
                put(map, "fluid_" + spec.id(), "fluid_containers", vesselOrder++);
            }
        }
        for (int i = 0; i < CheapWoodBarrelCatalog.ENTRIES.size(); i++) {
            put(map, CheapWoodBarrelCatalog.ENTRIES.get(i).id(), "fluid_containers", 1185 + i);
        }
        put(map, "wood_barrel_treated", "fluid_containers", 1190);
        put(map, "wood_barrel_ironwood", "fluid_containers", 1191);
        put(map, "plastic_canister", "fluid_containers", 1199);

        String[] drums = {
            "drum_bronze",
            "drum_invar",
            "drum_steel",
            "drum_stainless_steel",
            "drum_efrine",
            "drum_thaumium",
            "drum_titanium",
            "drum_netherite",
            "drum_tungsten_steel",
            "drum_tungsten",
            "drum_tantalum_hafnium_carbide",
            "drum_adamantium"
        };
        for (int i = 0; i < drums.length; i++) {
            put(map, drums[i], "fluid_containers", 1200 + i);
        }

        for (var sensor : SensorCatalog.ALL) {
            put(map, sensor.id(), "sensors", sensor.originalId());
        }

        for (var band : WoodenBucketCatalog.BANDS) {
            for (var content : WoodenBucketCatalog.CONTENTS) {
                put(
                        map,
                        WoodenBucketCatalog.itemId(band, content),
                        "equipment",
                        band.originalBase() + content.offset());
            }
        }

        put(map, "flower_vindicator_flower", "iconsets", 9);
    }

    /** Per-material storage metalsets in GT6 metalset order, eliminating shared-order collisions. */
    private static void populateStorageMetalsets(Map<String, Entry> map) {
        for (int i = 0; i < GTStorageMetals.ALL.size(); i++) {
            var spec = GTStorageMetals.ALL.get(i);
            String suffix = spec.suffix();
            put(map, "chest_" + suffix, "chests", 100 + i);
            put(map, "reinforced_wood_chest_" + suffix, "chests", 200 + i);
            put(map, suffix.equals("steel") ? "safe" : "safe_" + suffix, "safes", 100 + i);
            put(map, "key_safe_" + suffix, "safes", 200 + i);
            // GT6 pairs each metal's Advanced Crafting Table with its Charging Crafting Table.
            put(
                    map,
                    suffix.equals("steel") ? "advanced_crafting_table" : "advanced_crafting_table_" + suffix,
                    "crafting_tables",
                    100 + i * 2);
            put(
                    map,
                    suffix.equals("steel") ? "charging_crafting_table" : "charging_crafting_table_" + suffix,
                    "crafting_tables",
                    100 + i * 2 + 1);
            put(map, suffix.equals("stainless_steel") ? "drawer_quad" : "drawer_quad_" + suffix, "storage", 100 + i);
            put(map, "mass_storage_" + suffix, "storage", 200 + i);
            put(map, spec.bookshelfId(), "storage", 300 + i);
            put(map, suffix.equals("stainless_steel") ? "locker" : "locker_" + suffix, "storage", 400 + i);
            put(map, "bottle_crate_" + suffix, "storage", 500 + i);
            put(map, "logistics_mass_storage_" + suffix, "logistics", 100 + i);
            put(map, "hopper_" + suffix, "hoppers", 100 + i);
            put(map, "queue_hopper_" + suffix, "hoppers", 200 + i);
            put(map, spec.scaffoldId(), "scaffolds", 100 + i);
        }
        for (var barrel : ItemBarrelCatalog.ALL) {
            put(map, barrel.id(), "storage", barrel.originalId());
        }
    }

    /** Crucibles, faucets, molds, basins, and crossings ordered by audited GT6 source ID. */
    private static void populateSmeltery(Map<String, Entry> map) {
        for (var entry : SourceBlockProperties.blocks().entrySet()) {
            String id = entry.getKey();
            int sourceId = entry.getValue().sourceId();
            if (id.startsWith("smelting_crucible_")) {
                put(map, id, "smelting_crucibles", sourceId);
            } else if (id.startsWith("crucible_faucet_")) {
                put(map, id, "crucibles_faucets", sourceId);
            } else if (id.startsWith("mold_") || id.startsWith("crucible_crossing_")) {
                put(map, id, "molds", sourceId);
            }
        }
    }

    private static void put(Map<String, Entry> map, String id, String family, int order) {
        map.put(id, new Entry(family, order));
    }
}
