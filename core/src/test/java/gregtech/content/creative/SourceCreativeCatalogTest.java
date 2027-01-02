package gregtech.content.creative;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.content.creative.SourceCreativeCatalog.Entry;
import gregtech.content.data.SourceBlockProperties;
import gregtech.content.energy.AxleCatalog;
import gregtech.content.energy.BatteryBoxDefinitions;
import gregtech.content.energy.BoilerCatalog;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.energy.EnergyCrystalSpec;
import gregtech.content.energy.EngineCatalog;
import gregtech.content.energy.FluxRotaryCatalog;
import gregtech.content.energy.GearboxCatalog;
import gregtech.content.energy.HeatExchangerCatalog;
import gregtech.content.energy.PowerCellSpec;
import gregtech.content.energy.PumpCatalog;
import gregtech.content.energy.WireCatalog;
import gregtech.content.logistics.LongDistanceCatalog;
import gregtech.content.machine.BasicMachineCatalog;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.recipe.TechnologicalItemDefinitions;
import gregtech.content.registry.GTStorageMetals;
import gregtech.content.tool.AutomaticToolRules;
import gregtech.content.tool.ElectricToolCatalog;
import gregtech.content.transport.ItemPipeCatalog;
import gregtech.content.transport.fluid.FluidTransportDefinitions;
import gregtech.engine.fluid.PortableFluidContainerSpec;
import gregtech.engine.machine.BurningBoxDefinitions;
import gregtech.engine.machine.ItemPipeSpec;
import gregtech.engine.machine.PipeSpec;
import gregtech.engine.sensor.SensorCatalog;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Rule-based invariant checks over {@link SourceCreativeCatalog}: verifies full catalog coverage,
 * zero shared-order collisions within a creative family, strict monotonicity across parsed voltage,
 * numeric, size, and quality keys, and GT6 cross-family ordering rules.
 */
class SourceCreativeCatalogTest {
    private static final List<String> VOLTAGE_TIERS =
            List.of("ulv", "lv", "mv", "hv", "ev", "iv", "luv", "zpm", "uv", "puv1", "xv");
    private static final List<String> TRANSFORMER_STEPS =
            List.of("ulv_lv", "lv_mv", "mv_hv", "hv_ev", "ev_iv", "iv_luv", "luv_zpm", "zpm_uv", "uv_xv");
    private static final Pattern VOLTAGE_SUFFIX = Pattern.compile("^(.+)_(ulv|lv|mv|hv|ev|iv|luv|zpm|uv|puv1|xv)$");
    private static final Pattern TRANSFORMER_SUFFIX =
            Pattern.compile("^(transformer)_(ulv_lv|lv_mv|mv_hv|hv_ev|ev_iv|iv_luv|luv_zpm|zpm_uv|uv_xv)$");
    private static final Pattern TRAILING_NUMBER = Pattern.compile("^(.+)_([0-9]+)$");
    private static final Pattern MINUTE_SUFFIX = Pattern.compile("^(.+)_([0-9]+)m$");
    private static final Pattern USB_PATTERN = Pattern.compile("^usb([0-9]+)_(.+)$");
    private static final Pattern WIRE_CABLE_PATTERN = Pattern.compile("^(wire|cable)_([0-9]{2})_(.+)$");

    @BeforeAll
    static void initializeMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void everyBuiltInCatalogItemHasUniqueCreativeOrderInItsFamily() {
        Set<String> allIds = collectCatalogIds();
        Map<String, Map<Integer, String>> seenByFamily = new HashMap<>();
        for (String id : allIds) {
            Entry entry = SourceCreativeCatalog.entry(id);
            assertNotNull(entry, "missing SourceCreativeCatalog entry for cataloged id: " + id);
            assertTrue(
                    CreativeTabCatalog.FAMILIES.contains(entry.family()),
                    "unknown creative family '" + entry.family() + "' for " + id);
            var orders = seenByFamily.computeIfAbsent(entry.family(), k -> new HashMap<>());
            String previous = orders.putIfAbsent(entry.order(), id);
            assertNull(
                    previous,
                    "duplicate creative order " + entry.order() + " in family '" + entry.family() + "': " + previous
                            + " vs " + id);
        }
    }

    @Test
    void allVoltageAndTransformerSeriesOrderStrictlyAscending() {
        Set<String> allIds = collectCatalogIds();
        Map<String, List<RankedId>> voltageGroups = new LinkedHashMap<>();
        for (String id : allIds) {
            Entry entry = SourceCreativeCatalog.entry(id);
            assertNotNull(entry, id);
            // Long-distance transformers retain legacy tier tokens whose voltages are validated separately.
            if (id.startsWith("long_dist_transformer_")) continue;

            var tx = TRANSFORMER_SUFFIX.matcher(id);
            if (tx.matches()) {
                int rank = TRANSFORMER_STEPS.indexOf(tx.group(2));
                voltageGroups
                        .computeIfAbsent(entry.family() + ":" + tx.group(1), k -> new ArrayList<>())
                        .add(new RankedId(id, rank, entry.order()));
                continue;
            }
            var volt = VOLTAGE_SUFFIX.matcher(id);
            if (volt.matches()) {
                int rank = VOLTAGE_TIERS.indexOf(volt.group(2));
                voltageGroups
                        .computeIfAbsent(entry.family() + ":" + volt.group(1), k -> new ArrayList<>())
                        .add(new RankedId(id, rank, entry.order()));
            }
        }
        assertFalse(voltageGroups.isEmpty(), "expected voltage-tiered groups");
        for (var group : voltageGroups.entrySet()) {
            assertMonotonic(group.getKey(), group.getValue());
        }

        // Long-distance transformers sort strictly by actual voltage rating.
        var ldTransformers = LongDistanceCatalog.ALL.stream()
                .filter(spec -> spec.kind().equals("TRANSFORMER"))
                .map(spec -> new RankedId(
                        spec.id(),
                        Math.toIntExact(spec.voltage()),
                        SourceCreativeCatalog.entry(spec.id()).order()))
                .toList();
        assertMonotonic("long_distance_transport:transformers", ldTransformers);

        // Multi-tier electric tools (LV/MV/HV) sort strictly by tier.
        Map<String, List<RankedId>> electricToolGroups = new LinkedHashMap<>();
        for (var tool : ElectricToolCatalog.ALL) {
            Entry entry = SourceCreativeCatalog.entry(tool.id());
            assertNotNull(entry, tool.id());
            electricToolGroups
                    .computeIfAbsent("tools:" + tool.name(), k -> new ArrayList<>())
                    .add(new RankedId(tool.id(), tool.tier(), entry.order()));
        }
        for (var group : electricToolGroups.entrySet()) {
            assertMonotonic(group.getKey(), group.getValue());
        }
    }

    @Test
    void allNumericSizeAndCrystalQualitySeriesOrderStrictlyAscending() {
        Set<String> allIds = collectCatalogIds();
        Map<String, List<RankedId>> numericGroups = new LinkedHashMap<>();
        Map<String, List<RankedId>> wireGroups = new LinkedHashMap<>();
        Map<String, List<RankedId>> cableGroups = new LinkedHashMap<>();

        for (String id : allIds) {
            Entry entry = SourceCreativeCatalog.entry(id);
            assertNotNull(entry, id);

            var num = TRAILING_NUMBER.matcher(id);
            if (num.matches()) {
                numericGroups
                        .computeIfAbsent(entry.family() + ":" + num.group(1), k -> new ArrayList<>())
                        .add(new RankedId(id, Integer.parseInt(num.group(2)), entry.order()));
            }
            var min = MINUTE_SUFFIX.matcher(id);
            if (min.matches()) {
                numericGroups
                        .computeIfAbsent(entry.family() + ":" + min.group(1), k -> new ArrayList<>())
                        .add(new RankedId(id, Integer.parseInt(min.group(2)), entry.order()));
            }
            var usb = USB_PATTERN.matcher(id);
            if (usb.matches()) {
                numericGroups
                        .computeIfAbsent(entry.family() + ":usb_" + usb.group(2), k -> new ArrayList<>())
                        .add(new RankedId(id, Integer.parseInt(usb.group(1)), entry.order()));
            }
            var wire = WIRE_CABLE_PATTERN.matcher(id);
            if (wire.matches() && entry.family().equals("wires")) {
                var target = wire.group(1).equals("wire") ? wireGroups : cableGroups;
                target.computeIfAbsent(wire.group(3), k -> new ArrayList<>())
                        .add(new RankedId(id, Integer.parseInt(wire.group(2)), entry.order()));
            }
        }
        for (var group : numericGroups.entrySet()) {
            assertMonotonic(group.getKey(), group.getValue());
        }
        for (var entry : wireGroups.entrySet()) {
            assertMonotonic("wires:wire:" + entry.getKey(), entry.getValue());
            var cables = cableGroups.get(entry.getKey());
            if (cables != null) {
                assertMonotonic("wires:cable:" + entry.getKey(), cables);
                int maxWire = entry.getValue().stream()
                        .mapToInt(RankedId::order)
                        .max()
                        .orElseThrow();
                int minCable = cables.stream().mapToInt(RankedId::order).min().orElseThrow();
                assertTrue(maxWire < minCable, "cables must follow wires for material " + entry.getKey());
            }
        }

        // Fluid pipes and item pipes sort by enum size ordinal within each material.
        for (String suffix : FluidTransportDefinitions.builtinFluidSuffixes()) {
            List<RankedId> ranked = new ArrayList<>();
            for (var size : PipeSpec.PipeSize.values()) {
                String id = "pipe_" + size.name().toLowerCase(Locale.ROOT) + "_" + suffix;
                ranked.add(new RankedId(
                        id, size.ordinal(), SourceCreativeCatalog.entry(id).order()));
            }
            assertMonotonic("pipes:" + suffix, ranked);
        }
        for (var mat : ItemPipeCatalog.ITEM_PIPE_MATS) {
            List<RankedId> ranked = new ArrayList<>();
            for (var size : ItemPipeSpec.ItemPipeSize.values()) {
                String id = size.id(mat.idSuffix());
                ranked.add(new RankedId(
                        id, size.ordinal(), SourceCreativeCatalog.entry(id).order()));
            }
            assertMonotonic("item_pipes:" + mat.idSuffix(), ranked);
        }

        // Energy crystals sort chipped -> legendary within each color, Red before Cyan.
        List<RankedId> redCrystals = new ArrayList<>();
        List<RankedId> cyanCrystals = new ArrayList<>();
        for (int i = 0; i < EnergyCrystalSpec.FORMS.size(); i++) {
            String prefix = EnergyCrystalSpec.FORMS.get(i).getRegistryName();
            redCrystals.add(new RankedId(
                    prefix + "_energiumred",
                    i,
                    SourceCreativeCatalog.entry(prefix + "_energiumred").order()));
            cyanCrystals.add(new RankedId(
                    prefix + "_energiumcyan",
                    i,
                    SourceCreativeCatalog.entry(prefix + "_energiumcyan").order()));
        }
        assertMonotonic("batteries:energiumred", redCrystals);
        assertMonotonic("batteries:energiumcyan", cyanCrystals);
        assertTrue(
                redCrystals.get(redCrystals.size() - 1).order()
                        < cyanCrystals.get(0).order(),
                "Red Energium crystals must precede Cyan Energium crystals");
    }

    @Test
    void gt6CrossFamilyPairingAndPrecedenceRulesHold() {
        // Battery boxes and crystal chargers interleave regular and large per ascending voltage tier.
        int prevBox = Integer.MIN_VALUE;
        int prevCharger = Integer.MIN_VALUE;
        for (String tier : BatteryBoxDefinitions.TIERS) {
            int box = SourceCreativeCatalog.entry("battery_box_" + tier).order();
            int largeBox = SourceCreativeCatalog.entry("energy_storage_" + tier).order();
            assertTrue(prevBox < box && box < largeBox, "battery_boxes must interleave at tier " + tier);
            prevBox = largeBox;

            int charger = SourceCreativeCatalog.entry("crystal_charger_" + tier).order();
            int largeCharger =
                    SourceCreativeCatalog.entry("large_crystal_charger_" + tier).order();
            assertTrue(prevCharger < charger && charger < largeCharger, "crystal_chargers must interleave at " + tier);
            prevCharger = largeCharger;
        }

        // Electric converters precede Flux converters; ZPM dischargers precede ZPM.
        assertTrue(SourceCreativeCatalog.entry("electric_motor_iv").order()
                < SourceCreativeCatalog.entry("flux_motor_lv").order());
        assertTrue(SourceCreativeCatalog.entry("electric_dynamo_iv").order()
                < SourceCreativeCatalog.entry("flux_dynamo_lv").order());
        assertTrue(SourceCreativeCatalog.entry("co2_laser_iv").order()
                < SourceCreativeCatalog.entry("flux_laser_lv").order());
        assertTrue(SourceCreativeCatalog.entry("zpm_discharger_basic").order()
                < SourceCreativeCatalog.entry("zpm_discharger_advanced").order());
        assertTrue(SourceCreativeCatalog.entry("zpm_discharger_advanced").order()
                < SourceCreativeCatalog.entry("zpm").order());

        // Portable power cells follow GT6 registration order (Hydrogen before Aneutronic Fusion).
        int prevCell = Integer.MIN_VALUE;
        for (var cell : PowerCellSpec.ALL) {
            int order = SourceCreativeCatalog.entry(cell.id()).order();
            assertTrue(order > prevCell, "portable_power_cells out of registration order at " + cell.id());
            prevCell = order;
        }

        // Basic machines match GT6 sourceId directly; multiblock entries live in multiblocks.
        for (var entry : BasicMachineCatalog.creativeEntries()) {
            Entry creative = SourceCreativeCatalog.entry(entry.id());
            assertNotNull(creative, entry.id());
            if (entry.multiblock()) {
                assertEquals("multiblocks", creative.family(), entry.id());
            } else {
                assertEquals("basic_machines", creative.family(), entry.id());
                assertEquals(entry.sourceId(), creative.order(), entry.id());
            }
        }

        // Brick solid burning box sits first; burning boxes match GT6's 97 audited identities;
        // rotation engines live in axles; fixed tech items live in technology.
        assertEquals(97, BurningBoxDefinitions.all().size(), "burning box catalog must match GT6's 97 original blocks");
        int brickOrder = SourceCreativeCatalog.entry("burning_box_solid_brick").order();
        for (var bb : BurningBoxDefinitions.all()) {
            String id = bb.spec().id();
            assertTrue(
                    SourceBlockProperties.block(id).isPresent(),
                    "burning box missing from SourceBlockProperties: " + id);
            if (!id.equals("burning_box_solid_brick")) {
                assertTrue(
                        brickOrder < SourceCreativeCatalog.entry(id).order(),
                        "burning_box_solid_brick must precede " + id);
            }
        }
        for (var engine : EngineCatalog.all()) {
            String expectedFamily = engine.id().startsWith("engine_rotation_") ? "axles" : "engines";
            assertEquals(
                    expectedFamily, SourceCreativeCatalog.entry(engine.id()).family(), engine.id());
        }
        assertEquals(
                "multiblocks",
                SourceCreativeCatalog.entry("heat_exchanger_main").family());
        assertEquals("technology", SourceCreativeCatalog.entry("pressure_value").family());
        assertEquals(
                "technology", SourceCreativeCatalog.entry("progress_sensor").family());
        for (int i = 1; i <= 4; i++) {
            assertEquals(
                    "technology",
                    SourceCreativeCatalog.entry("usb" + i + "_cable").family());
        }
    }

    private record RankedId(String id, int rank, int order) {}

    private static void assertMonotonic(String groupName, List<RankedId> items) {
        if (items.size() < 2) return;
        var sorted =
                items.stream().sorted(Comparator.comparingInt(RankedId::rank)).toList();
        for (int i = 1; i < sorted.size(); i++) {
            var prev = sorted.get(i - 1);
            var curr = sorted.get(i);
            assertTrue(
                    curr.order() > prev.order(),
                    groupName + ": expected " + curr.id() + " (rank " + curr.rank() + ", order " + curr.order() + ") > "
                            + prev.id() + " (rank " + prev.rank() + ", order " + prev.order() + ")");
        }
    }

    private static Set<String> collectCatalogIds() {
        var ids = new LinkedHashSet<String>();
        for (String tier : BatteryBoxDefinitions.TIERS) {
            ids.add("battery_box_" + tier);
            ids.add("energy_storage_" + tier);
            ids.add("crystal_charger_" + tier);
            ids.add("large_crystal_charger_" + tier);
        }
        for (var spec : ChemicalBatterySpec.all()) ids.add(spec.id());
        for (var prefix : EnergyCrystalSpec.FORMS) {
            ids.add(prefix.getRegistryName() + "_energiumred");
            ids.add(prefix.getRegistryName() + "_energiumcyan");
        }
        for (var cell : PowerCellSpec.ALL) ids.add(cell.id());
        ids.add("zpm_discharger_basic");
        ids.add("zpm_discharger_advanced");
        ids.add("zpm");
        ids.add("magic_field_absorber");
        for (String tier : List.of("lv", "mv", "hv", "ev", "iv")) {
            ids.add("electric_motor_" + tier);
            ids.add("electric_dynamo_" + tier);
            ids.add("co2_laser_" + tier);
            ids.add("flux_laser_" + tier);
            ids.add("laser_absorber_" + tier);
        }
        for (var tier : FluxRotaryCatalog.TIERS) {
            ids.add("flux_motor_" + tier.tier());
            ids.add("flux_dynamo_" + tier.tier());
        }
        for (String step : TRANSFORMER_STEPS) ids.add("transformer_" + step);
        for (String tier : List.of("ev", "iv", "luv", "zpm", "uv")) ids.add("quantum_energizer_" + tier);
        for (var spec : HeatExchangerCatalog.ALL) ids.add(spec.id());
        for (var spec : LongDistanceCatalog.ALL) ids.add(spec.id());
        for (var spec : WireCatalog.specifications()) ids.add(WireCatalog.registryId(spec));
        for (String mat : List.of("redalloy", "signalum", "lumium")) {
            ids.add("wire_01_" + mat);
            ids.add("cable_01_" + mat);
        }
        for (String suffix : FluidTransportDefinitions.builtinFluidSuffixes()) {
            for (var size : PipeSpec.PipeSize.values()) {
                ids.add("pipe_" + size.name().toLowerCase(Locale.ROOT) + "_" + suffix);
            }
        }
        for (var mat : ItemPipeCatalog.ITEM_PIPE_MATS) {
            for (var size : ItemPipeSpec.ItemPipeSize.values()) ids.add(size.id(mat.idSuffix()));
        }
        for (var bb : BurningBoxDefinitions.all()) ids.add(bb.spec().id());
        for (var boiler : BoilerCatalog.all()) ids.add(boiler.id());
        for (var engine : EngineCatalog.all()) ids.add(engine.id());
        for (var axle : AxleCatalog.specifications()) ids.add(axle.id());
        for (var tier : GearboxCatalog.tiers()) {
            ids.add("gearbox_" + tier.suffix());
            ids.add("rotation_transformer_" + tier.suffix());
        }
        for (var pump : PumpCatalog.all()) ids.add(pump.id());
        for (var profile : AutomaticToolRules.ALL) ids.add(profile.id());
        for (var entry : BasicMachineCatalog.creativeEntries()) ids.add(entry.id());
        ids.add("heat_exchanger_main");
        ids.add("electric_tool_power_unit_lv");
        ids.add("electric_tool_power_unit_mv");
        ids.add("electric_tool_power_unit_hv");
        for (var tool : ElectricToolCatalog.ALL) ids.add(tool.id());
        for (String id : TechnologicalItemDefinitions.IDS) ids.add(id);
        for (int i = 0; i < 25; i++) ids.add("integrated_circuit_" + i);
        ids.add("creative_fluid_tank");
        for (var spec : PortableFluidContainerSpec.values()) ids.add("fluid_" + spec.id());
        for (var tank : FluidTransportDefinitions.tanks()) ids.add(tank.id());
        for (var sensor : SensorCatalog.ALL) ids.add(sensor.id());
        for (var metal : GTStorageMetals.ALL) {
            String s = metal.suffix();
            ids.add("chest_" + s);
            ids.add("reinforced_wood_chest_" + s);
            ids.add(s.equals("steel") ? "safe" : "safe_" + s);
            ids.add("key_safe_" + s);
            ids.add(s.equals("steel") ? "advanced_crafting_table" : "advanced_crafting_table_" + s);
            ids.add(s.equals("steel") ? "charging_crafting_table" : "charging_crafting_table_" + s);
            ids.add(s.equals("stainless_steel") ? "drawer_quad" : "drawer_quad_" + s);
            ids.add("mass_storage_" + s);
            ids.add(metal.bookshelfId());
            ids.add(s.equals("stainless_steel") ? "locker" : "locker_" + s);
            ids.add("bottle_crate_" + s);
            ids.add("logistics_mass_storage_" + s);
            ids.add("hopper_" + s);
            ids.add("queue_hopper_" + s);
            ids.add(metal.scaffoldId());
        }
        for (String id : SourceBlockProperties.blocks().keySet()) {
            if (id.startsWith("smelting_crucible_")
                    || id.startsWith("crucible_faucet_")
                    || id.startsWith("mold_")
                    || id.startsWith("crucible_crossing_")) {
                ids.add(id);
            }
        }
        return ids;
    }
}
