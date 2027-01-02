package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import gregtech.api.addon.recipe.MachineRecipeDocuments;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialComponent;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTCustomIngredient;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.material.CraftingItemCompositions;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialPublication;
import gregtech.engine.material.PackFormOverrides;
import gregtech.engine.material.ReversibleCraftingData;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MachineRecipeOverlayRollbackTest {
    private static final ResourceLocation CHASSIS_ID =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "test/tool_chassis");
    private static final ResourceLocation MOLD_ID = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/mold_recipe");
    private static final ResourceLocation GLASS_ID = ResourceLocation.withDefaultNamespace("glass");
    private static final PackFormOverrides EMPTY_OVERRIDES = new PackFormOverrides(Map.of());

    private static RegistryAccess access;
    private static GTMaterial iron;
    private static GTMaterial copper;
    private static GTMaterial rubber;
    private static GTMaterial galvanizedSteel;

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        MaterialPrefixes.bootstrap();
        access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        iron = new GTMaterial(1, "Iron", "Iron", 0xD8D8D8);
        copper = new GTMaterial(2, "Copper", "Copper", 0xFF8844);
        rubber = new GTMaterial(3, "Rubber", "Rubber", 0x222222);
        galvanizedSteel = new GTMaterial(4, "SteelGalvanized", "Galvanized Steel", 0xB8C0C8);
    }

    @Test
    void brokenMarkerDegradesToBaselinePublishesFreshTagsDoesNotRetryOnSyncAndRecoversOnNextTags() {
        var publicationKey = new Object();
        try (var fixture = new OverlayFixture("rollback")) {
            var manager = fixture.healthyManager();
            assertTrue(RecipePublication.publishTable(
                    publicationKey,
                    manager,
                    access,
                    true,
                    () -> EMPTY_OVERRIDES,
                    fixture::contributeChassisFromActiveForms,
                    fixture.overlay));
            assertFalse(fixture.overlay.latestResult().failed());
            var committed = fixture.committedStamp();
            assertEquals(fixture.overlay.currentGeneration(), committed.recipeRevision());
            assertEquals(fixture.publishedCompositionRevision(), committed.compositionRevision());
            assertEquals(fixture.bath.baselineSize() + 1, fixture.bath.recipeRows.size());
            assertTrue(fixture.publishedComposition(Items.CLAY_BALL).isPresent());
            assertAmount(fixture.publishedComposition(Items.CHAIN).orElseThrow(), copper, 2 * GTValues.U);
            assertAmount(fixture.publishedComposition(Items.CHAIN).orElseThrow(), rubber, 2 * GTValues.U);

            // Sync reuses the committed generation without re-applying the overlay.
            assertFalse(RecipePublication.publishTable(
                    publicationKey,
                    manager,
                    access,
                    false,
                    () -> EMPTY_OVERRIDES,
                    fixture::contributeChassisFromActiveForms,
                    fixture.overlay));
            assertEquals(committed.recipeRevision(), fixture.overlay.currentGeneration());

            // Seed a deliberately different earlier generation. Reload must not restore this stale alias.
            fixture.seedPublishedForm(
                    Items.FEATHER,
                    ItemMaterialForms.Origin.TAG,
                    FormIdentity.item(MaterialPrefix.screw, galvanizedSteel));
            assertNotNull(fixture.publishedFormOf(Items.FEATHER));
            long beforeFailureRevision = fixture.publishedFormRevision();

            var original = List.copyOf(manager.getRecipes());
            var brokenId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/broken_marker");
            RecipeLookupCompat.replaceUnique(
                    manager,
                    List.of(RecipeLookupCompat.entry(brokenId, MachineDatapackRecipe.addition(brokenId, null))));

            assertTrue(RecipePublication.publishTable(
                    publicationKey,
                    manager,
                    access,
                    true,
                    () -> EMPTY_OVERRIDES,
                    fixture::contributeChassisFromActiveForms,
                    fixture.overlay));
            assertTrue(
                    fixture.overlay.latestResult().failed(), "broken marker must fail through the real recovery path");
            long failedGeneration = fixture.overlay.currentGeneration();
            assertEquals(committed.recipeRevision() + 1, failedGeneration);

            // Sync must not retry a failed generation on the same processed table.
            assertFalse(RecipePublication.publishTable(
                    publicationKey,
                    manager,
                    access,
                    false,
                    () -> EMPTY_OVERRIDES,
                    fixture::contributeChassisFromActiveForms,
                    fixture.overlay));
            assertEquals(failedGeneration, fixture.overlay.currentGeneration());

            assertTrue(fixture.publishedFormRevision() > beforeFailureRevision);
            assertNull(
                    fixture.publishedFormOf(Items.FEATHER),
                    "failed overlay must publish today's generation without the stale screw alias");
            assertTrue(fixture.publishedTagInputReady());
            assertCurrentIronTag(fixture);

            var chassis = RecipeLookupCompat.byKey(manager, CHASSIS_ID);
            assertNotNull(chassis, "fallback crafting must still publish the chassis recipe");
            assertTrue(
                    chassis.getIngredients().stream().noneMatch(slot -> slot.test(new ItemStack(Items.FEATHER))),
                    "fallback crafting must use today's aliases");
            assertTrue(
                    chassis.getIngredients().stream().anyMatch(slot -> slot.test(new ItemStack(Items.IRON_INGOT))),
                    "fallback crafting must retain today's valid iron alias");

            assertTrue(
                    fixture.publishedComposition(Items.CLAY_BALL).isEmpty(),
                    "degraded overlay must discard recipe-derived mold composition");
            assertTrue(
                    fixture.publishedComposition(Items.CHAIN).isEmpty(),
                    "degraded overlay must discard recipe-derived cable composition");
            assertSame(committed, fixture.committedStamp(), "failed overlay must preserve the prior committed stamp");
            assertEquals(
                    fixture.bath.baselineSize(),
                    fixture.bath.recipeRows.size(),
                    "failure must restore the baseline instead of a partial overlay");
            assertTrue(OvenRecipeBridge.addedToVanillaFurnace().isEmpty());

            // Next server tag generation commits cleanly after the failed generation.
            manager.replaceRecipes(original);
            assertTrue(RecipePublication.publishTable(
                    publicationKey,
                    manager,
                    access,
                    true,
                    () -> EMPTY_OVERRIDES,
                    fixture::contributeChassisFromActiveForms,
                    fixture.overlay));
            assertFalse(fixture.overlay.latestResult().failed());
            assertEquals(
                    committed.recipeRevision() + 2,
                    fixture.committedStamp().recipeRevision(),
                    "next tag generation must advance and commit after the failed generation");
            assertEquals(fixture.bath.baselineSize() + 1, fixture.bath.recipeRows.size());
            assertTrue(fixture.publishedComposition(Items.CLAY_BALL).isPresent());
            assertAmount(fixture.publishedComposition(Items.CHAIN).orElseThrow(), rubber, 2 * GTValues.U);
        } finally {
            RecipePublication.clearKey(publicationKey);
        }
    }

    @Test
    void failedRecipeSwapAfterFurnacePublicationPublishesFreshBaselineAndKeepsCommittedStamp() {
        try (var fixture = new OverlayFixture("swap_failure")) {
            var manager = fixture.healthyManager();
            assertFalse(fixture.overlay
                    .publishPreparedOverlay(manager, access, EMPTY_OVERRIDES, () -> {}, () -> {})
                    .failed());
            var committed = fixture.committedStamp();
            long committedFormRevision = fixture.publishedFormRevision();
            assertEquals(1, redSandOutputs(fixture.furnace, Items.GLASS));
            assertTrue(fixture.publishedComposition(Items.CLAY_BALL).isPresent());

            var scratch = fixture.healthyManager();
            var abort = new IllegalStateException("failed recipe swap");
            var thrown = assertThrows(
                    IllegalStateException.class,
                    () -> fixture.overlay.publishPreparedOverlay(
                            scratch, access, fixture.publishedOverrides(), () -> {}, () -> {
                                throw abort;
                            }));
            assertSame(abort, thrown);
            assertSame(committed, fixture.committedStamp());
            assertTrue(fixture.publishedFormRevision() > committedFormRevision);
            assertTrue(fixture.publishedCompositionRevision() > committed.compositionRevision());
            assertTrue(fixture.publishedTagInputReady());
            assertTrue(fixture.publishedComposition(Items.CLAY_BALL).isEmpty());
            assertTrue(fixture.publishedComposition(Items.CHAIN).isEmpty());
            assertEquals(fixture.bath.baselineSize(), fixture.bath.recipeRows.size());
            assertEquals(0, redSandOutputs(fixture.furnace, Items.GLASS));
            assertTrue(OvenRecipeBridge.addedToVanillaFurnace().isEmpty());
            assertCurrentIronTag(fixture);

            assertFalse(fixture.overlay
                    .publishPreparedOverlay(fixture.healthyManager(), access, EMPTY_OVERRIDES, () -> {}, () -> {})
                    .failed());
            assertTrue(fixture.committedStamp().revision() > committed.revision());
            assertEquals(1, redSandOutputs(fixture.furnace, Items.GLASS));
            assertTrue(fixture.publishedComposition(Items.CLAY_BALL).isPresent());
        }
    }

    @Test
    void failedDegradedSwapRetainsSuppressedOverlayErrorWithoutRepeatingRecovery() {
        try (var fixture = new OverlayFixture("degraded_swap")) {
            assertFalse(fixture.overlay
                    .publishPreparedOverlay(fixture.healthyManager(), access, EMPTY_OVERRIDES, () -> {}, () -> {})
                    .failed());
            var committed = fixture.committedStamp();

            var scratch = CraftingRecipeCompat.newScratchRecipeManager(access);
            var brokenId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/broken_marker");
            RecipeLookupCompat.replaceUnique(
                    scratch,
                    List.of(RecipeLookupCompat.entry(brokenId, MachineDatapackRecipe.addition(brokenId, null))));

            var degradedRevision = new AtomicLong();
            var abort = new IllegalStateException("failed degraded swap");
            int degradeBefore = fixture.degradeCalls();
            var thrown = assertThrows(
                    IllegalStateException.class,
                    () -> fixture.overlay.publishPreparedOverlay(
                            scratch, access, fixture.publishedOverrides(), () -> {}, () -> {
                                assertEquals(degradeBefore + 1, fixture.degradeCalls());
                                degradedRevision.set(fixture.activeCompositionRevision());
                                throw abort;
                            }));
            assertSame(abort, thrown);
            assertEquals(
                    1,
                    thrown.getSuppressed().length,
                    "failed degraded swap must retain the original overlay failure as a suppressed exception");
            assertTrue(thrown.getSuppressed()[0] instanceof NullPointerException);
            assertEquals(
                    degradeBefore + 1,
                    fixture.degradeCalls(),
                    "failed degraded swap must not repeat baseline recovery");
            assertEquals(degradedRevision.get(), fixture.publishedCompositionRevision());
            assertSame(committed, fixture.committedStamp());
            assertEquals(fixture.bath.baselineSize(), fixture.bath.recipeRows.size());
            assertCurrentIronTag(fixture);

            assertFalse(fixture.overlay
                    .publishPreparedOverlay(fixture.healthyManager(), access, EMPTY_OVERRIDES, () -> {}, () -> {})
                    .failed());
            assertTrue(fixture.committedStamp().revision() > committed.revision());
        }
    }

    @Test
    void abortedCraftingPreparationPublishesMatchingOverridesWithoutApplyingOverlayOrSwappingManager() {
        try (var fixture = new OverlayFixture("abort_crafting")) {
            assertFalse(fixture.overlay
                    .publishPreparedOverlay(fixture.healthyManager(), access, EMPTY_OVERRIDES, () -> {}, () -> {})
                    .failed());
            var committed = fixture.committedStamp();
            long revisionBefore = fixture.publishedFormRevision();
            int applicationsBefore = fixture.overlay.applicationCount();
            var previousOverrides = fixture.publishedOverrides();
            var overrides = new PackFormOverrides(
                    Map.of(Items.PAPER, Optional.of(FormIdentity.item(MaterialPrefix.dust, iron))));
            var abort = new IllegalStateException("failed crafting preparation");

            var thrown = assertThrows(
                    IllegalStateException.class,
                    () -> fixture.overlay.publishPreparedOverlay(
                            fixture.healthyManager(),
                            access,
                            overrides,
                            () -> {
                                assertSame(
                                        previousOverrides,
                                        fixture.publishedOverrides(),
                                        "builder must see new bindings before the published sync source changes");
                                assertEquals(
                                        ItemMaterialForms.Origin.PACK,
                                        fixture.activeOrigin(Items.PAPER),
                                        "draft view must expose the incoming pack override");
                                throw abort;
                            },
                            () -> fail("aborted publication must not replace the manager")));
            assertSame(abort, thrown);
            assertEquals(applicationsBefore, fixture.overlay.applicationCount());
            assertSame(committed, fixture.committedStamp());
            assertTrue(fixture.publishedFormRevision() > revisionBefore);
            assertTrue(fixture.publishedTagInputReady());
            assertTrue(OvenRecipeBridge.addedToVanillaFurnace().isEmpty());
            assertEquals(fixture.bath.baselineSize(), fixture.bath.recipeRows.size());
            assertSame(overrides, fixture.publishedOverrides());
            assertEquals(ItemMaterialForms.Origin.PACK, fixture.publishedOrigin(Items.PAPER));
            assertCurrentIronTag(fixture);

            assertFalse(fixture.overlay
                    .publishPreparedOverlay(fixture.healthyManager(), access, previousOverrides, () -> {}, () -> {})
                    .failed());
            assertEquals(previousOverrides, fixture.publishedOverrides());
            assertNull(fixture.publishedOrigin(Items.PAPER));
            assertTrue(fixture.committedStamp().revision() > committed.revision());
        }
    }

    @Test
    void abortedFurnaceBlastingPublicationRollsBackOverlayAndPublishesMatchingOverrides() {
        try (var fixture = new OverlayFixture("abort_blasting")) {
            assertFalse(fixture.overlay
                    .publishPreparedOverlay(fixture.healthyManager(), access, EMPTY_OVERRIDES, () -> {}, () -> {})
                    .failed());
            var committed = fixture.committedStamp();
            long revisionBefore = fixture.publishedFormRevision();
            int applicationsBefore = fixture.overlay.applicationCount();
            var previousOverrides = fixture.publishedOverrides();
            var overrides = new PackFormOverrides(
                    Map.of(Items.PAPER, Optional.of(FormIdentity.item(MaterialPrefix.dust, iron))));
            var abort = new IllegalStateException("broken blasting input");
            var scratch = CraftingRecipeCompat.newScratchRecipeManager(access);

            var thrown = assertThrows(
                    IllegalStateException.class,
                    () -> fixture.overlay.publishPreparedOverlay(
                            scratch,
                            access,
                            overrides,
                            () -> {
                                assertSame(previousOverrides, fixture.publishedOverrides());
                                assertEquals(ItemMaterialForms.Origin.PACK, fixture.activeOrigin(Items.PAPER));
                                var blastingId = ResourceLocation.parse("gt6ce:test/broken_blasting");
                                var batch = RecipeLookupCompat.MutableBatch.fromManager(fixture.healthyManager());
                                batch.add(
                                        blastingId,
                                        RecipeLookupCompat.blasting(
                                                blastingId,
                                                "",
                                                CookingBookCategory.MISC,
                                                failingBlastingIngredient(abort),
                                                new ItemStack(Items.STONE),
                                                0,
                                                100));
                                batch.replaceUnique(scratch);
                            },
                            () -> fail("aborted publication must not replace the manager")));
            assertSame(abort, thrown);
            assertEquals(
                    applicationsBefore + 1,
                    fixture.overlay.applicationCount(),
                    "blasting failure occurs in the furnace bridge after the overlay pass completes");
            assertSame(committed, fixture.committedStamp());
            assertTrue(fixture.publishedFormRevision() > revisionBefore);
            assertTrue(fixture.publishedTagInputReady());
            assertTrue(OvenRecipeBridge.addedToVanillaFurnace().isEmpty());
            assertEquals(0, redSandOutputs(fixture.furnace, Items.GLASS));
            assertEquals(fixture.bath.baselineSize(), fixture.bath.recipeRows.size());
            assertSame(overrides, fixture.publishedOverrides());
            assertEquals(ItemMaterialForms.Origin.PACK, fixture.publishedOrigin(Items.PAPER));
            assertCurrentIronTag(fixture);

            assertFalse(fixture.overlay
                    .publishPreparedOverlay(fixture.healthyManager(), access, previousOverrides, () -> {}, () -> {})
                    .failed());
            assertEquals(previousOverrides, fixture.publishedOverrides());
            assertNull(fixture.publishedOrigin(Items.PAPER));
            assertTrue(fixture.committedStamp().revision() > committed.revision());
        }
    }

    @Test
    void laminatorRouteReplacementUpdatesDerivedCompositionAndRevertsOnRestore() {
        assertTrue(
                CraftingItemCompositions.machineMaps().contains(MachineRecipeMaps.Laminator),
                "Laminator must stay in the production maps finalized before derived compositions");
        try (var fixture = new OverlayFixture("laminator")) {
            var baselineManager = fixture.healthyManager();
            assertFalse(fixture.overlay.applyOverlay(baselineManager, access).failed());
            assertAmount(fixture.publishedComposition(Items.CHAIN).orElseThrow(), copper, 2 * GTValues.U);
            assertAmount(fixture.publishedComposition(Items.CHAIN).orElseThrow(), rubber, 2 * GTValues.U);

            var removal = MachineRecipeDocuments.removal(Map.of(
                    "map", fixture.laminator.internalName, "item_outputs", List.of(Map.of("item", "minecraft:chain"))));
            var addition = MachineRecipeDocuments.addition(Map.of(
                    "map",
                    fixture.laminator.internalName,
                    "item_inputs",
                    List.of(
                            Map.of("item", "minecraft:copper_ingot"),
                            Map.of("item", "minecraft:slime_ball", "count", 3)),
                    "item_outputs",
                    List.of(Map.of("item", "minecraft:chain")),
                    "eu_per_tick",
                    16,
                    "duration",
                    32));
            var bathMarker = MachineRecipeDocuments.addition(Map.of(
                    "map",
                    fixture.bath.internalName,
                    "item_inputs",
                    List.of(Map.of("item", "minecraft:clay_ball")),
                    "item_outputs",
                    List.of(Map.of("item", "minecraft:brick")),
                    "eu_per_tick",
                    16,
                    "duration",
                    32));

            var batch = RecipeLookupCompat.MutableBatch.fromManager(baselineManager);
            var removeId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/cable_remove");
            var addId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/cable_add");
            var bathAddId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/bath_after_derivation");
            batch.add(removeId, MachineDatapackRecipe.removal(removeId, removal));
            batch.add(addId, MachineDatapackRecipe.addition(addId, addition));
            batch.add(bathAddId, MachineDatapackRecipe.addition(bathAddId, bathMarker));
            var working = CraftingRecipeCompat.newScratchRecipeManager(access);
            batch.replaceUnique(working);

            var observedProductionBeforeDerivation = new AtomicBoolean();
            var observedNonProductionStillAbsent = new AtomicBoolean();
            fixture.beforeDeriving(() -> {
                observedProductionBeforeDerivation.set(fixture.laminator.recipeRows.stream()
                        .anyMatch(row -> row.itemInputs.length == 2
                                && row.itemInputs[1].is(Items.SLIME_BALL)
                                && row.itemInputs[1].getCount() == 3));
                observedNonProductionStillAbsent.set(fixture.bath.recipeRows.stream()
                        .noneMatch(row -> row.itemInputs.length == 1 && row.itemInputs[0].is(Items.CLAY_BALL)));
            });

            var replaced = fixture.overlay.applyOverlay(working, access);
            assertFalse(replaced.failed());
            assertEquals(1, replaced.removed());
            assertEquals(2, replaced.added());
            assertTrue(
                    observedProductionBeforeDerivation.get(),
                    "Laminator replacement must apply before derived compositions rebuild");
            assertTrue(
                    observedNonProductionStillAbsent.get(),
                    "non-production markers must wait until after derived compositions rebuild");
            assertTrue(fixture.bath.recipeRows.stream()
                    .anyMatch(row -> row.itemInputs.length == 1 && row.itemInputs[0].is(Items.CLAY_BALL)));
            assertAmount(fixture.publishedComposition(Items.CHAIN).orElseThrow(), copper, 2 * GTValues.U);
            assertAmount(fixture.publishedComposition(Items.CHAIN).orElseThrow(), rubber, 3 * GTValues.U);

            fixture.beforeDeriving(() -> {});
            var restored = fixture.overlay.applyOverlay(baselineManager, access);
            assertFalse(restored.failed());
            assertEquals(0, restored.removed());
            assertEquals(0, restored.added());
            assertAmount(fixture.publishedComposition(Items.CHAIN).orElseThrow(), copper, 2 * GTValues.U);
            assertAmount(fixture.publishedComposition(Items.CHAIN).orElseThrow(), rubber, 2 * GTValues.U);
        }
    }

    private static void assertCurrentIronTag(OverlayFixture fixture) {
        assertEquals(ItemMaterialForms.Origin.TAG, fixture.publishedOrigin(Items.IRON_INGOT));
        assertEquals(FormIdentity.item(MaterialPrefix.ingot, iron), fixture.publishedFormOf(Items.IRON_INGOT));
        var data = fixture.publishedComposition(Items.IRON_INGOT).orElseThrow();
        assertEquals(1, data.components().size());
        assertSame(iron, data.material());
        assertEquals(GTValues.U, data.amount());
    }

    private static void assertAmount(ItemComposition data, GTMaterial material, long expected) {
        long actual = data.components().stream()
                .filter(component -> component.material() == material)
                .mapToLong(MaterialComponent::amount)
                .sum();
        assertEquals(expected, actual, "unexpected derived amount for " + material.getName());
    }

    private static long redSandOutputs(RecipeMap furnace, Item output) {
        return furnace.recipeRows.stream()
                .filter(row -> row.enabled
                        && !row.fakeRecipe
                        && row.itemInputs.length == 1
                        && row.itemInputs[0].is(Items.RED_SAND)
                        && row.itemOutputs.length == 1
                        && row.itemOutputs[0].is(output))
                .count();
    }

    private static Ingredient failingBlastingIngredient(RuntimeException abort) {
        return new GTCustomIngredient() {
            @Override
            protected Type<? extends GTCustomIngredient> ingredientType() {
                throw new AssertionError("not serialized");
            }

            @Override
            public boolean test(ItemStack stack) {
                return false;
            }

            @Override
            protected Stream<ItemStack> displayItems() {
                throw abort;
            }
        }.asIngredient();
    }

    private static final class OverlayFixture implements AutoCloseable {
        private record FormBinding(ItemMaterialForms.Origin origin, FormIdentity identity) {}

        private record View(
                long formRevision,
                long compositionRevision,
                PackFormOverrides overrides,
                Map<Item, FormBinding> forms,
                Map<Item, ItemComposition> beforeRecipes,
                Map<Item, ItemComposition> compositions,
                boolean tagInputReady) {}

        final RecipeMap bath;
        final RecipeMap laminator;
        final RecipeMap furnace;
        final MachineRecipeOverlay overlay;

        private final Set<Recipe> dynamicBathRows = Collections.newSetFromMap(new IdentityHashMap<>());
        private long nextRevision = 1;
        private long nextStampRevision = 1;
        private int degradeCount;
        private Runnable derivationProbe = () -> {};
        private View published;
        private View draft;
        private View tagged;
        private MaterialPublication.Stamp committedStamp = new MaterialPublication.Stamp(1, 1, 0, 0);

        OverlayFixture(String suffix) {
            bath = new RecipeMap(RecipeMapSpec.builder("test.overlay.bath." + suffix, "Test Bath", "textures/gui/test")
                    .items(1, 1, 1)
                    .fluids(0, 0, 0)
                    .build());
            laminator = new RecipeMap(
                    RecipeMapSpec.builder("test.overlay.laminator." + suffix, "Test Laminator", "textures/gui/test")
                            .items(2, 1, 2)
                            .fluids(0, 0, 0)
                            .minimumInputs(2)
                            .build());
            furnace = new RecipeMap(
                    RecipeMapSpec.builder("test.overlay.furnace." + suffix, "Test Furnace", "textures/gui/test")
                            .items(1, 1, 1)
                            .fluids(1, 1, 0)
                            .build());

            bath.register(RecipeBuilder.of(16, 16)
                    .itemInputs(new ItemStack(Items.GRAVEL))
                    .itemOutputs(new ItemStack(Items.FLINT)));
            laminator.register(RecipeBuilder.of(16, 32)
                    .itemInputs(new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.SLIME_BALL, 2))
                    .itemOutputs(new ItemStack(Items.CHAIN)));
            furnace.register(RecipeBuilder.of(16, 16)
                    .itemInputs(new ItemStack(Items.FLINT))
                    .itemOutputs(new ItemStack(Items.BRICK)));

            published = new View(nextRevision++, nextRevision++, EMPTY_OVERRIDES, Map.of(), Map.of(), Map.of(), false);

            overlay = MachineRecipeOverlay.isolated(new MachineRecipeOverlay.Hooks(
                    () -> List.of(bath, laminator, furnace),
                    () -> furnace,
                    () -> List.of(laminator),
                    this::beginMaterials,
                    this::publishedOverrides,
                    this::clearMaterials,
                    this::bindTagForms,
                    () -> Set.copyOf(dynamicBathRows),
                    this::rebuildDynamicBathRow,
                    this::rebuildDerivedCompositions,
                    () -> {},
                    this::clearDynamicBathRows,
                    this::clearDynamicBathRows,
                    () -> committedStamp,
                    recipeRevision -> new MaterialPublication.Stamp(
                            ++nextStampRevision, 1, activeView().compositionRevision(), recipeRevision),
                    stamp -> {
                        if (stamp.revision() > committedStamp.revision()) committedStamp = stamp;
                    },
                    (manager, registries) -> OvenRecipeBridge.mirror(manager, registries, furnace, false),
                    () -> {}));
        }

        void beforeDeriving(Runnable probe) {
            this.derivationProbe = probe;
        }

        RecipeManager healthyManager() {
            var manager = CraftingRecipeCompat.newScratchRecipeManager(access);
            var glass = RecipeLookupCompat.smelting(
                    GLASS_ID,
                    "",
                    CookingBookCategory.BLOCKS,
                    Ingredient.of(Items.SAND, Items.RED_SAND),
                    new ItemStack(Items.GLASS),
                    0.1F,
                    200);
            var mold = RecipeLookupCompat.shapeless(
                    MOLD_ID,
                    "",
                    CraftingBookCategory.MISC,
                    new ItemStack(Items.CLAY_BALL),
                    NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.IRON_INGOT)));
            RecipeLookupCompat.replaceUnique(
                    manager,
                    List.of(RecipeLookupCompat.entry(GLASS_ID, glass), RecipeLookupCompat.entry(MOLD_ID, mold)));
            return manager;
        }

        void contributeChassisFromActiveForms(RecipeManager working) {
            var batch = RecipeLookupCompat.MutableBatch.fromManager(working);
            var screwItems = new ArrayList<ItemStack>();
            var ingotItems = new ArrayList<ItemStack>();
            for (var entry : activeView().forms().entrySet()) {
                var key = entry.getValue().identity().key();
                if (key.prefix().equals(MaterialPrefix.screw.getName())) screwItems.add(new ItemStack(entry.getKey()));
                if (key.prefix().equals(MaterialPrefix.ingot.getName())) ingotItems.add(new ItemStack(entry.getKey()));
            }
            var ingredients = NonNullList.<Ingredient>create();
            if (!ingotItems.isEmpty()) ingredients.add(Ingredient.of(ingotItems.toArray(ItemStack[]::new)));
            if (!screwItems.isEmpty()) ingredients.add(Ingredient.of(screwItems.toArray(ItemStack[]::new)));
            batch.add(
                    CHASSIS_ID,
                    RecipeLookupCompat.shapeless(
                            CHASSIS_ID, "", CraftingBookCategory.MISC, new ItemStack(Items.COMPASS), ingredients));
            batch.replaceUnique(working);
        }

        void seedPublishedForm(Item item, ItemMaterialForms.Origin origin, FormIdentity identity) {
            var forms = new IdentityHashMap<>(published.forms());
            forms.put(item, new FormBinding(origin, identity));
            published = new View(
                    nextRevision++,
                    published.compositionRevision(),
                    published.overrides(),
                    Collections.unmodifiableMap(forms),
                    published.beforeRecipes(),
                    published.compositions(),
                    published.tagInputReady());
        }

        MaterialPublication.Stamp committedStamp() {
            return committedStamp;
        }

        PackFormOverrides publishedOverrides() {
            return published.overrides();
        }

        long publishedFormRevision() {
            return published.formRevision();
        }

        long publishedCompositionRevision() {
            return published.compositionRevision();
        }

        long activeCompositionRevision() {
            return activeView().compositionRevision();
        }

        boolean publishedTagInputReady() {
            return published.tagInputReady();
        }

        int degradeCalls() {
            return degradeCount;
        }

        FormIdentity publishedFormOf(Item item) {
            var binding = published.forms().get(item);
            return binding == null ? null : binding.identity();
        }

        ItemMaterialForms.Origin publishedOrigin(Item item) {
            var binding = published.forms().get(item);
            return binding == null ? null : binding.origin();
        }

        ItemMaterialForms.Origin activeOrigin(Item item) {
            var binding = activeView().forms().get(item);
            return binding == null ? null : binding.origin();
        }

        Optional<ItemComposition> publishedComposition(Item item) {
            return Optional.ofNullable(published.compositions().get(item));
        }

        private View activeView() {
            return draft != null ? draft : published;
        }

        private MachineRecipeOverlay.MaterialScope beginMaterials(PackFormOverrides overrides) {
            if (draft != null) throw new IllegalStateException("Nested material generation");
            draft = new View(nextRevision++, nextRevision++, overrides, Map.of(), Map.of(), Map.of(), false);
            tagged = draft;
            return new MachineRecipeOverlay.MaterialScope() {
                @Override
                public void degrade() {
                    degradeCount++;
                    draft = new View(
                            nextRevision++,
                            nextRevision++,
                            tagged.overrides(),
                            tagged.forms(),
                            tagged.beforeRecipes(),
                            tagged.beforeRecipes(),
                            tagged.tagInputReady());
                }

                @Override
                public void publish() {
                    published = draft;
                }

                @Override
                public void close() {
                    draft = null;
                    tagged = null;
                }
            };
        }

        private void clearMaterials() {
            published = new View(nextRevision++, nextRevision++, EMPTY_OVERRIDES, Map.of(), Map.of(), Map.of(), false);
        }

        private void bindTagForms(RecipeManager manager, RegistryAccess registries) {
            var forms = new IdentityHashMap<Item, FormBinding>();
            forms.put(
                    Items.IRON_INGOT,
                    new FormBinding(ItemMaterialForms.Origin.TAG, FormIdentity.item(MaterialPrefix.ingot, iron)));
            draft.overrides().decisions().forEach((item, decision) -> {
                if (decision.isEmpty()) forms.remove(item);
                else forms.put(item, new FormBinding(ItemMaterialForms.Origin.PACK, decision.get()));
            });
            var beforeRecipes = new IdentityHashMap<Item, ItemComposition>();
            beforeRecipes.put(Items.IRON_INGOT, new ItemComposition(iron, GTValues.U));
            beforeRecipes.put(Items.COPPER_INGOT, new ItemComposition(copper, 2 * GTValues.U));
            beforeRecipes.put(Items.SLIME_BALL, new ItemComposition(rubber, GTValues.U));
            var staged = new View(
                    nextRevision++,
                    nextRevision++,
                    draft.overrides(),
                    Collections.unmodifiableMap(forms),
                    Collections.unmodifiableMap(beforeRecipes),
                    Collections.unmodifiableMap(beforeRecipes),
                    true);
            draft = staged;
            tagged = staged;
        }

        private void rebuildDynamicBathRow() {
            clearDynamicBathRows();
            var row = bath.register(RecipeBuilder.of(16, 16)
                    .itemInputs(new ItemStack(Items.COBBLESTONE))
                    .itemOutputs(new ItemStack(Items.STONE)));
            if (row != null) dynamicBathRows.add(row);
        }

        private void clearDynamicBathRows() {
            if (!dynamicBathRows.isEmpty()) {
                bath.removeAll(dynamicBathRows);
                dynamicBathRows.clear();
            }
        }

        private void rebuildDerivedCompositions(RecipeManager manager, RegistryAccess registries) {
            derivationProbe.run();
            var derived = new IdentityHashMap<>(tagged.beforeRecipes());
            var cable = deriveMinimumComposition(laminator, Items.CHAIN, tagged.beforeRecipes());
            if (cable != null) derived.put(Items.CHAIN, cable);
            if (RecipeLookupCompat.byKey(manager, MOLD_ID) != null) {
                derived.put(
                        Items.CLAY_BALL,
                        ReversibleCraftingData.perItem(
                                List.of(MaterialComponent.of(iron, GTValues.U)), 1, MOLD_ID.toString()));
            }
            draft = new View(
                    tagged.formRevision(),
                    nextRevision++,
                    tagged.overrides(),
                    tagged.forms(),
                    tagged.beforeRecipes(),
                    Collections.unmodifiableMap(derived),
                    tagged.tagInputReady());
        }

        private static ItemComposition deriveMinimumComposition(
                RecipeMap map, Item output, Map<Item, ItemComposition> known) {
            Map<GTMaterial, Long> minimum = null;
            for (var row : map.recipeRows) {
                if (!row.enabled || row.fakeRecipe || row.itemOutputs.length != 1 || !row.itemOutputs[0].is(output))
                    continue;
                var inputs = new ArrayList<MaterialComponent>();
                for (var stack : row.itemInputs) {
                    if (stack == null || stack.isEmpty()) continue;
                    var data = known.get(stack.getItem());
                    if (data == null) continue;
                    for (var component : data.components()) {
                        inputs.add(MaterialComponent.of(
                                component.material(), Math.multiplyExact(component.amount(), stack.getCount())));
                    }
                }
                var perItem = ReversibleCraftingData.perItem(inputs, row.itemOutputs[0].getCount(), map.internalName);
                var amounts = new HashMap<GTMaterial, Long>();
                for (var component : perItem.components()) amounts.put(component.material(), component.amount());
                if (minimum == null) minimum = amounts;
                else {
                    minimum.keySet().retainAll(amounts.keySet());
                    minimum.replaceAll((material, amount) -> Math.min(amount, amounts.get(material)));
                }
            }
            if (minimum == null || minimum.isEmpty()) return null;
            var components = minimum.entrySet().stream()
                    .map(entry -> MaterialComponent.of(entry.getKey(), entry.getValue()))
                    .toList();
            return ReversibleCraftingData.perItem(components, 1, map.internalName);
        }

        @Override
        public void close() {
            overlay.clearOverlay();
            RecipeMap.unregister(bath);
            RecipeMap.unregister(laminator);
            RecipeMap.unregister(furnace);
        }
    }
}
