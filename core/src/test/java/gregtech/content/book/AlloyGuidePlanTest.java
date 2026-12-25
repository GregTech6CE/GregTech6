package gregtech.content.book;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.FluidCatalog;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.material.generated.CompoundMaterials;
import gregtech.engine.machine.crucible.CrucibleReactions;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialItemDefinitions;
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
}
