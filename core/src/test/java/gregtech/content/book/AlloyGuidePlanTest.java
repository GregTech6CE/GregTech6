package gregtech.content.book;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.FluidCatalog;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.material.generated.CompoundMaterials;
import gregtech.content.material.generated.ElementMaterials;
import gregtech.engine.machine.crucible.CrucibleReactions;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialItemDefinitions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class AlloyGuidePlanTest {

    @BeforeAll
    static void initCatalogs() {
        MaterialTestFixture.ensureInitialized();
        FluidCatalog.bootstrap();
        FluidCatalog.registerGeneratedGasLiquidFluids(GTMaterialRegistry.allMaterials());
    }

    @Test
    void groupsLiveAlloysByCanonicalOutputWithoutDroppingRoutes() {
        List<CrucibleReactions.Reaction> flat = GuideBookCatalog.alloyReactions();
        List<GuideBookCatalog.AlloyGroup> groups = GuideBookCatalog.groupedAlloyReactions();

        assertFalse(groups.isEmpty());
        assertTrue(groups.size() < flat.size(), "Multi-route alloys should collapse into grouped entries");

        int totalRoutes = 0;
        Set<GTMaterial> seenAlloys = new HashSet<>();
        Map<String, Integer> routesByName = new HashMap<>();
        for (int i = 0; i < groups.size(); i++) {
            GuideBookCatalog.AlloyGroup group = groups.get(i);
            assertTrue(
                    seenAlloys.add(group.alloy()),
                    "Duplicate alloy group: " + group.alloy().getName());
            assertFalse(group.routes().isEmpty());
            for (CrucibleReactions.Reaction route : group.routes()) {
                assertSame(group.alloy(), route.output().resolve());
            }
            if (i > 0) {
                assertTrue(groups.get(i - 1).alloy().getId() < group.alloy().getId());
            }
            totalRoutes += group.routes().size();
            routesByName.put(group.alloy().getName(), group.routes().size());
        }

        assertEquals(flat.size(), totalRoutes);
        assertTrue(routesByName.getOrDefault("BlackBronze", 0) >= 6);
        assertTrue(routesByName.getOrDefault("Signalum", 0) >= 4);
        assertTrue(routesByName.getOrDefault("YttriumBariumCuprate", 0) >= 2);
        assertTrue(routesByName.getOrDefault("Alumite", 0) >= 2);
    }

    @Test
    void mergeRoutesCollapsesEquivalentSubstitutesWhilePreservingExactLiveSemantics() {
        List<GuideBookCatalog.AlloyGroup> groups = GuideBookCatalog.groupedAlloyReactions();
        Map<String, List<AlloyGuidePlan.DisplayRoute>> mergedByName = new HashMap<>();
        int rawTotal = 0;
        int mergedTotal = 0;

        for (GuideBookCatalog.AlloyGroup group : groups) {
            List<AlloyGuidePlan.DisplayRoute> merged = AlloyGuidePlan.mergeRoutes(group.routes());
            assertFalse(
                    merged.isEmpty(), "Merged routes empty for " + group.alloy().getName());
            assertTrue(merged.size() <= group.routes().size());
            rawTotal += group.routes().size();
            mergedTotal += merged.size();
            mergedByName.put(group.alloy().getName(), merged);

            // Cartesian product expansion must reproduce the exact deduplicated raw reaction set
            // (zero lost routes, zero lost required temperatures, zero invented combinations).
            Set<CanonicalReaction> expected = new HashSet<>();
            for (CrucibleReactions.Reaction raw : group.routes()) {
                expected.add(CanonicalReaction.of(raw));
            }
            Set<CanonicalReaction> expanded = new HashSet<>();
            for (AlloyGuidePlan.DisplayRoute display : merged) {
                expandRoute(display, expanded);
            }
            assertEquals(
                    expected,
                    expanded,
                    "Merged routes diverged for " + group.alloy().getName());
        }

        assertTrue(mergedTotal < rawTotal, "Expected substitute and duplicate routes to collapse");

        // Same-temperature Copper / AnnealedCopper and Tungsten / Sintered Tungsten substitutes merge cleanly,
        // with canonical base element ordered first.
        for (String alloy : List.of(
                "SterlingSilver", "RoseGold", "Bronze", "ArsenicCopper", "Brass", "RedAlloy", "AluminiumBrass")) {
            List<AlloyGuidePlan.DisplayRoute> routes = mergedByName.get(alloy);
            assertEquals(1, routes.size(), alloy + " should collapse to 1 merged route");
            assertTrue(
                    routes.get(0).parts().stream()
                            .anyMatch(p -> p.materials()
                                    .equals(List.of(ElementMaterials.Copper, CompoundMaterials.AnnealedCopper))),
                    alloy + " should list Copper / AnnealedCopper in canonical ID order");
        }

        List<AlloyGuidePlan.DisplayRoute> tungstensteel = mergedByName.get("Tungstensteel");
        assertEquals(1, tungstensteel.size());
        assertTrue(tungstensteel.get(0).parts().stream()
                .anyMatch(p ->
                        p.materials().equals(List.of(ElementMaterials.Tungsten, CompoundMaterials.TungstenSintered))));

        // BlackBronze collapses 6 -> 3 routes ordered by ascending required temperature (1328, 1337, 1341 K).
        List<AlloyGuidePlan.DisplayRoute> blackBronze = mergedByName.get("BlackBronze");
        assertEquals(3, blackBronze.size());
        assertEquals(
                List.of(1328, 1337, 1341),
                blackBronze.stream()
                        .map(AlloyGuidePlan.DisplayRoute::requiredTemperature)
                        .toList());

        // Exact duplicates collapse cleanly.
        assertEquals(1, mergedByName.get("AnnealedCopper").size());
        assertEquals(1, mergedByName.get("WroughtIron").size());

        // Routes with different requiredTemperature() or distinct stoichiometry must NEVER merge,
        // and lower-temperature routes appear first.
        List<AlloyGuidePlan.DisplayRoute> constantan = mergedByName.get("Constantan");
        assertEquals(2, constantan.size());
        assertEquals(
                List.of(1542, 1728),
                constantan.stream()
                        .map(AlloyGuidePlan.DisplayRoute::requiredTemperature)
                        .toList());
        assertEquals(2, mergedByName.get("YttriumBariumCuprate").size());
        assertEquals(4, mergedByName.get("Signalum").size());
        assertEquals(2, mergedByName.get("Alumite").size());
        assertEquals(2, mergedByName.get("ArsenicBronze").size());
        assertEquals(2, mergedByName.get("StainlessSteel").size());
        assertEquals(2, mergedByName.get("Ultimet").size());
    }

    @Test
    void mergeRoutesHandlesMultiWayCartesianAndRefusesIncompleteCrossProduct() {
        GTMaterial out = syntheticMaterial(9960, "SyntheticOut", 1500);
        GTMaterial a = syntheticMaterial(9961, "MatA", 1200);
        GTMaterial b = syntheticMaterial(9962, "MatB", 1200);
        GTMaterial c = syntheticMaterial(9963, "MatC", 1200);
        GTMaterial d = syntheticMaterial(9964, "MatD", 1200);

        // Complete 2x2 product merges iteratively into 1 route.
        List<CrucibleReactions.Reaction> fullGrid = List.of(
                new CrucibleReactions.Reaction(
                        out, 2, List.of(new CrucibleReactions.Part(a, 1), new CrucibleReactions.Part(c, 2))),
                new CrucibleReactions.Reaction(
                        out, 2, List.of(new CrucibleReactions.Part(c, 2), new CrucibleReactions.Part(b, 1))),
                new CrucibleReactions.Reaction(
                        out, 2, List.of(new CrucibleReactions.Part(a, 1), new CrucibleReactions.Part(d, 2))),
                new CrucibleReactions.Reaction(
                        out, 2, List.of(new CrucibleReactions.Part(b, 1), new CrucibleReactions.Part(d, 2))));
        List<AlloyGuidePlan.DisplayRoute> fullMerged = AlloyGuidePlan.mergeRoutes(fullGrid);
        assertEquals(1, fullMerged.size());
        assertEquals(List.of(a, b), fullMerged.get(0).parts().get(0).materials());
        assertEquals(List.of(c, d), fullMerged.get(0).parts().get(1).materials());

        // Incomplete 3-of-4 grid must NOT invent the missing (b + d) combination.
        List<AlloyGuidePlan.DisplayRoute> partialMerged = AlloyGuidePlan.mergeRoutes(fullGrid.subList(0, 3));
        assertEquals(2, partialMerged.size());
        Set<CanonicalReaction> expanded = new HashSet<>();
        for (AlloyGuidePlan.DisplayRoute route : partialMerged) {
            expandRoute(route, expanded);
        }
        assertEquals(3, expanded.size());

        // Different yields never merge.
        List<AlloyGuidePlan.DisplayRoute> diffYield = AlloyGuidePlan.mergeRoutes(List.of(
                new CrucibleReactions.Reaction(
                        out, 2, List.of(new CrucibleReactions.Part(a, 1), new CrucibleReactions.Part(c, 2))),
                new CrucibleReactions.Reaction(
                        out, 4, List.of(new CrucibleReactions.Part(b, 1), new CrucibleReactions.Part(c, 2)))));
        assertEquals(2, diffYield.size());
    }

    @Test
    void routeTemperatureVisibilityTriggersOnlyWhenAboveMeltingPointOrVaryingAcrossRoutes() {
        Map<String, GuideBookCatalog.AlloyGroup> byName = new HashMap<>();
        for (GuideBookCatalog.AlloyGroup group : GuideBookCatalog.groupedAlloyReactions()) {
            byName.put(group.alloy().getName(), group);
        }

        // Bronze: 1 merged route at melting point -> no redundant route temp label.
        GuideBookCatalog.AlloyGroup bronze = byName.get("Bronze");
        List<AlloyGuidePlan.DisplayRoute> bronzeRoutes = AlloyGuidePlan.mergeRoutes(bronze.routes());
        assertFalse(AlloyGuidePlan.shouldShowRouteTemperature(bronze.alloy(), bronzeRoutes, bronzeRoutes.get(0)));

        // TungstenCarbide: 1 route at 3695 K > 3070 K melting point -> must show route temp.
        GuideBookCatalog.AlloyGroup tungstenCarbide = byName.get("TungstenCarbide");
        List<AlloyGuidePlan.DisplayRoute> wcRoutes = AlloyGuidePlan.mergeRoutes(tungstenCarbide.routes());
        assertTrue(AlloyGuidePlan.shouldShowRouteTemperature(tungstenCarbide.alloy(), wcRoutes, wcRoutes.get(0)));

        // Alumite (1565 K / 2011 K) and Constantan (1542 K / 1728 K): sibling routes differ -> show on every route.
        for (String varying : List.of("Alumite", "Constantan", "YttriumBariumCuprate", "BlackBronze", "Signalum")) {
            GuideBookCatalog.AlloyGroup group = byName.get(varying);
            List<AlloyGuidePlan.DisplayRoute> routes = AlloyGuidePlan.mergeRoutes(group.routes());
            assertTrue(AlloyGuidePlan.hasVaryingRequiredTemperatures(routes), varying);
            for (AlloyGuidePlan.DisplayRoute route : routes) {
                assertTrue(AlloyGuidePlan.shouldShowRouteTemperature(group.alloy(), routes, route), varying);
            }
        }
    }

    @Test
    void resolveIconFollowsExplicitSolidFluidUnitFallbackPriority() {
        GTMaterial bronze = CompoundMaterials.Bronze;
        assertEquals(
                new AlloyGuidePlan.ItemIcon(MaterialPrefix.ingot),
                AlloyGuidePlan.resolveIcon(
                        bronze,
                        prefix -> prefix == MaterialPrefix.ingot || prefix == MaterialPrefix.dust,
                        field -> true));
        assertEquals(
                new AlloyGuidePlan.ItemIcon(MaterialPrefix.dust),
                AlloyGuidePlan.resolveIcon(
                        bronze,
                        prefix -> prefix == MaterialPrefix.dust || prefix == MaterialPrefix.gem,
                        field -> true));
        assertEquals(
                new AlloyGuidePlan.ItemIcon(MaterialPrefix.gem),
                AlloyGuidePlan.resolveIcon(
                        bronze,
                        prefix -> prefix == MaterialPrefix.gem || prefix == MaterialPrefix.plate,
                        field -> true));
        assertEquals(
                new AlloyGuidePlan.ItemIcon(MaterialPrefix.plate),
                AlloyGuidePlan.resolveIcon(
                        bronze,
                        prefix -> prefix == MaterialPrefix.plate || prefix == MaterialPrefix.stick,
                        field -> true));
        assertEquals(
                new AlloyGuidePlan.ItemIcon(MaterialPrefix.unit),
                AlloyGuidePlan.resolveIcon(bronze, prefix -> prefix == MaterialPrefix.unit, field -> false));
        assertEquals(
                new AlloyGuidePlan.ColorFallback(bronze.resolve().getColor()),
                AlloyGuidePlan.resolveIcon(bronze, prefix -> false, field -> false));
    }

    @Test
    void resolveIconHandlesAirLavaWaterAndEveryLiveAlloyParticipant() {
        assertEquals(
                new AlloyGuidePlan.FluidIcon(AlloyGuidePlan.FluidKind.REGISTERED_FLUID, "Air", true),
                AlloyGuidePlan.resolveIcon(CompoundMaterials.Air, prefix -> false, "Air"::equals));
        assertTrue(AlloyGuidePlan.isAirBlastMaterial(CompoundMaterials.Air));

        assertEquals(
                new AlloyGuidePlan.FluidIcon(AlloyGuidePlan.FluidKind.VANILLA_LAVA, "Lava", false),
                AlloyGuidePlan.resolveIcon(CompoundMaterials.Lava, prefix -> false, field -> false));
        assertFalse(AlloyGuidePlan.isAirBlastMaterial(CompoundMaterials.Lava));

        GTMaterial water = GTMaterialRegistry.get("Water");
        assertEquals(
                new AlloyGuidePlan.FluidIcon(AlloyGuidePlan.FluidKind.VANILLA_WATER, "Water", false),
                AlloyGuidePlan.resolveIcon(water, prefix -> false, field -> false));

        Map<GTMaterial, Set<MaterialPrefix>> definedItems = new HashMap<>();
        for (MaterialItemDefinitions.Definition def : MaterialItemDefinitions.all()) {
            definedItems
                    .computeIfAbsent(def.material().resolve(), ignored -> new HashSet<>())
                    .add(def.prefix());
        }

        for (CrucibleReactions.Reaction reaction : GuideBookCatalog.alloyReactions()) {
            AlloyGuidePlan.IconChoice outputChoice = AlloyGuidePlan.resolveIcon(
                    reaction.output(),
                    prefix -> definedItems
                            .getOrDefault(reaction.output().resolve(), Set.of())
                            .contains(prefix),
                    field -> FluidCatalog.get(field) != null);
            assertInstanceOf(
                    AlloyGuidePlan.ItemIcon.class,
                    outputChoice,
                    "Alloy output should resolve to solid icon: "
                            + reaction.output().getName());
            assertNotEquals(MaterialPrefix.unit, ((AlloyGuidePlan.ItemIcon) outputChoice).prefix());

            for (CrucibleReactions.Part part : reaction.parts()) {
                GTMaterial material = part.material().resolve();
                AlloyGuidePlan.IconChoice partChoice = AlloyGuidePlan.resolveIcon(
                        material,
                        prefix -> definedItems.getOrDefault(material, Set.of()).contains(prefix),
                        field -> FluidCatalog.get(field) != null);
                assertFalse(
                        partChoice instanceof AlloyGuidePlan.ColorFallback,
                        "Live alloy participant fell back to color swatch: " + material.getName());
                if (partChoice instanceof AlloyGuidePlan.ItemIcon itemIcon) {
                    assertNotEquals(
                            MaterialPrefix.unit,
                            itemIcon.prefix(),
                            "Built-in participant unexpectedly fell back to unit: " + material.getName());
                }
            }
        }
    }

    @Test
    void placeFlowWrapsCleanlyAcrossWideNarrowAndOversizedWidths() {
        List<AlloyGuidePlan.ItemSize> items = List.of(
                new AlloyGuidePlan.ItemSize(80, 18),
                new AlloyGuidePlan.ItemSize(70, 18),
                new AlloyGuidePlan.ItemSize(90, 18),
                new AlloyGuidePlan.ItemSize(100, 22));

        AlloyGuidePlan.FlowLayout wide = AlloyGuidePlan.placeFlow(items, 420, 6, 4);
        assertEquals(1, wide.lineCount());
        assertEquals(22, wide.height());
        assertTrue(wide.width() <= 420);
        // Shorter 18px items are centered vertically inside the 22px tall line.
        assertEquals(2, wide.items().get(0).y());
        assertEquals(0, wide.items().get(3).y());

        AlloyGuidePlan.FlowLayout narrow = AlloyGuidePlan.placeFlow(items, 170, 6, 4);
        assertEquals(3, narrow.lineCount());
        assertTrue(narrow.width() <= 170);
        assertNoOverlap(narrow.items());
        // Wrapped rows start below the previous row plus verticalGap (no cross-row collapse).
        assertEquals(0, narrow.items().get(0).line());
        assertEquals(0, narrow.items().get(1).line());
        assertEquals(1, narrow.items().get(2).line());
        assertEquals(2, narrow.items().get(3).line());
        assertEquals(22, narrow.items().get(2).y());
        assertEquals(44, narrow.items().get(3).y());

        AlloyGuidePlan.FlowLayout oversized =
                AlloyGuidePlan.placeFlow(List.of(new AlloyGuidePlan.ItemSize(240, 18)), 120, 6, 4);
        assertEquals(1, oversized.lineCount());
        assertEquals(0, oversized.items().get(0).x());
        assertEquals(240, oversized.width());

        AlloyGuidePlan.FlowLayout empty = AlloyGuidePlan.placeFlow(List.of(), 200, 6, 4);
        assertEquals(0, empty.lineCount());
        assertEquals(0, empty.width());
        assertEquals(0, empty.height());
    }

    private static void assertNoOverlap(List<AlloyGuidePlan.PlacedItem> placed) {
        for (int i = 0; i < placed.size(); i++) {
            AlloyGuidePlan.PlacedItem a = placed.get(i);
            for (int j = i + 1; j < placed.size(); j++) {
                AlloyGuidePlan.PlacedItem b = placed.get(j);
                boolean separated = a.x() + a.width() <= b.x()
                        || b.x() + b.width() <= a.x()
                        || a.y() + a.height() <= b.y()
                        || b.y() + b.height() <= a.y();
                assertTrue(separated, "Items " + i + " and " + j + " overlap: " + a + " vs " + b);
            }
        }
    }

    private record CanonicalReaction(
            GTMaterial output, long yield, int requiredTemperature, Map<GTMaterial, Long> parts) {
        static CanonicalReaction of(CrucibleReactions.Reaction raw) {
            Map<GTMaterial, Long> map = new HashMap<>();
            for (CrucibleReactions.Part part : raw.parts()) {
                map.merge(part.material().resolve(), part.ratio(), Long::sum);
            }
            return new CanonicalReaction(
                    raw.output().resolve(), raw.yield(), raw.requiredTemperature(), Map.copyOf(map));
        }
    }

    private static void expandRoute(AlloyGuidePlan.DisplayRoute route, Set<CanonicalReaction> sink) {
        expandPartIndex(route, 0, new ArrayList<>(), sink);
    }

    private static void expandPartIndex(
            AlloyGuidePlan.DisplayRoute route,
            int index,
            List<CrucibleReactions.Part> chosen,
            Set<CanonicalReaction> sink) {
        if (index == route.parts().size()) {
            Map<GTMaterial, Long> map = new HashMap<>();
            for (CrucibleReactions.Part part : chosen) {
                map.merge(part.material().resolve(), part.ratio(), Long::sum);
            }
            sink.add(
                    new CanonicalReaction(route.output(), route.yield(), route.requiredTemperature(), Map.copyOf(map)));
            return;
        }
        AlloyGuidePlan.MergedPart slot = route.parts().get(index);
        for (GTMaterial candidate : slot.materials()) {
            chosen.add(new CrucibleReactions.Part(candidate, slot.ratio()));
            expandPartIndex(route, index + 1, chosen, sink);
            chosen.remove(chosen.size() - 1);
        }
    }

    private static GTMaterial syntheticMaterial(int id, String name, int meltingPoint) {
        return new GTMaterial(id, name, name, 0xFFFFFF).setStats(meltingPoint, meltingPoint + 500, 1.0F);
    }
}
