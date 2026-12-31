package gregtech.engine.material;

import gregtech.api.material.*;
import gregtech.engine.material.composition.CompositionIndex;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Runtime binding for the one effective item-composition snapshot.
 *
 * <p>Explicit producers submit candidates; tag and crafting producers replace their candidates per generation.
 * Effective traversal and single-item lookup read the same immutable snapshot.</p>
 */
public final class ItemMaterialRegistry {
    private static final Object LOCK = new Object();
    private static final Map<Item, List<ItemCompositionCandidate>> EXPLICIT_SUBMISSIONS = new IdentityHashMap<>();
    private static final Map<Item, ItemCompositionResolution> EXPLICIT = new IdentityHashMap<>();
    private static volatile boolean explicitClosed;
    private static long bootstrapRevision;
    private static CompositionIndex bootstrap;

    public enum CompositionLookupState {
        PRESENT,
        ABSENT,
        TAG_INPUT_NOT_READY
    }

    public record CompositionState(long revision, long tagGeneration, boolean tagInputReady, boolean explicitClosed) {}

    private ItemMaterialRegistry() {}

    /** Single-material weights without a form declaration. */
    public static void register(Item item, GTMaterial material, long amount) {
        if (item == null || material == null || !material.isValid() || amount <= 0) return;
        register(
                item,
                new ItemComposition(material, amount),
                ItemCompositionSource.Kind.EXPLICIT,
                "gt6ce:item-form/" + implementationId(item) + "/unprefixed",
                "GT6 item weight");
    }

    /** Registers a composition whose single structured source already identifies its producer. */
    public static void registerDeclared(Item item, ItemComposition data) {
        registerDeclared(item, data, null);
    }

    public static void registerDeclared(Item item, ItemComposition data, @Nullable String replacesSourceId) {
        submit(item, data, replacesSourceId);
    }

    public static void register(
            Item item, ItemComposition data, ItemCompositionSource.Kind kind, String declarationId, String producer) {
        register(item, data, kind, declarationId, producer, null);
    }

    public static void register(
            Item item,
            ItemComposition data,
            ItemCompositionSource.Kind kind,
            String declarationId,
            String producer,
            @Nullable String replacesSourceId) {
        register(
                item,
                data,
                kind,
                declarationId,
                producer,
                replacesSourceId,
                ItemCompositionSource.MaterialProcessingAuthority.DEFAULT);
    }

    public static void register(
            Item item,
            ItemComposition data,
            ItemCompositionSource.Kind kind,
            String declarationId,
            String producer,
            @Nullable String replacesSourceId,
            ItemCompositionSource.MaterialProcessingAuthority materialProcessingAuthority) {
        ItemCompositionSource source = new ItemCompositionSource(
                kind, declarationId, producer, sourceReference(data), "", List.of(), materialProcessingAuthority);
        submit(item, data.withSources(List.of(source)), replacesSourceId);
    }

    /**
     * Replaces the complete external tag generation. Invalid or conflicting tag candidates fail
     * before the effective snapshot changes.
     */
    public static void publishTagCandidates(Map<Item, ? extends Collection<ItemComposition>> candidates) {
        var staged = new IdentityHashMap<Item, List<ItemCompositionCandidate>>();
        for (var entry : candidates.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) continue;
            for (ItemComposition composition : entry.getValue()) {
                var source = new ItemCompositionSource(
                        ItemCompositionSource.Kind.FORM_TAG,
                        implementationId(entry.getKey()) + "/" + sourceSuffix(composition),
                        "loaded resource tags",
                        "",
                        composition.source());
                var tagged = composition.withSources(List.of(source));
                staged.computeIfAbsent(entry.getKey(), ignored -> new ArrayList<>())
                        .add(new ItemCompositionCandidate(tagged, null));
            }
        }
        MaterialGeneration.stageTags(overlay(bootstrap, staged));
    }

    private static CompositionIndex overlay(
            CompositionIndex source, Map<Item, List<ItemCompositionCandidate>> additions) {
        var resolved = new IdentityHashMap<>(source.diagnostics());
        additions.forEach((item, candidates) -> {
            var combined = new ArrayList<>(EXPLICIT_SUBMISSIONS.getOrDefault(item, List.of()));
            combined.addAll(candidates);
            resolved.put(
                    item,
                    ItemCompositionResolver.resolveDetailed(Map.of(item, combined))
                            .get(item));
        });
        return new CompositionIndex(resolved);
    }

    /** Replaces the recipe-derived fallback within the current tag and recipe generation. */
    public static void publishRecipeCandidates(Map<Item, ItemComposition> compositions) {
        var staged = new IdentityHashMap<Item, List<ItemCompositionCandidate>>();
        compositions.forEach((item, data) -> {
            var candidate = new ItemCompositionCandidate(data, null);
            if (data.sources().get(0).kind() != ItemCompositionSource.Kind.RECIPE_REVERSE)
                throw new IllegalArgumentException(
                        "Expected a recipe-derived composition for " + implementationId(item));
            // Recipe derivation is a fallback. A tag or explicit amount always takes precedence.
            if (!MaterialGeneration.beforeRecipes(bootstrap).entries().containsKey(item))
                staged.put(item, List.of(candidate));
        });
        MaterialGeneration.stageRecipes(overlay(MaterialGeneration.beforeRecipes(bootstrap), staged));
    }

    public static long compositionRevision() {
        return explicitClosed ? bootstrapRevision + MaterialGeneration.revision() : bootstrapRevision;
    }

    public static CompositionState compositionState() {
        var revision = compositionRevision();
        return new CompositionState(revision, MaterialGeneration.revision(), tagInputReady(), explicitClosed);
    }

    /** Validate deferred replacements before sealing process-static data. */
    public static void validateExplicitSnapshot() {
        synchronized (LOCK) {
            EXPLICIT.putAll(ItemCompositionResolver.resolveDetailed(EXPLICIT_SUBMISSIONS));
            bootstrap = new CompositionIndex(EXPLICIT);
            explicitClosed = true;
        }
    }

    static CompositionIndex baseline() {
        return Objects.requireNonNull(bootstrap);
    }

    public static Optional<ItemComposition> explicit(Item item) {
        return Optional.ofNullable(EXPLICIT.get(item)).map(ItemCompositionResolution::selected);
    }

    public static Optional<ItemComposition> base(Item item) {
        if (!explicitClosed) return explicit(item);
        return Optional.ofNullable(
                MaterialGeneration.compositions(bootstrap).entries().get(item));
    }

    public static Optional<ItemComposition> baseBeforeRecipeGeneration(Item item) {
        if (!explicitClosed) return explicit(item);
        return Optional.ofNullable(
                MaterialGeneration.beforeRecipes(bootstrap).entries().get(item));
    }

    public static Optional<ItemComposition> declared(Item item) {
        return base(item)
                .filter(composition -> composition.sources().stream()
                        .noneMatch(source -> source.kind() == ItemCompositionSource.Kind.FORM_TAG));
    }

    public static Optional<ItemCompositionResolution> compositionDiagnosis(Item item) {
        return Optional.ofNullable(
                (explicitClosed ? MaterialGeneration.compositions(bootstrap).diagnostics() : EXPLICIT).get(item));
    }

    public static CompositionLookupState compositionStatus(Item item) {
        if (base(item).isPresent()) return CompositionLookupState.PRESENT;
        return tagInputReady() ? CompositionLookupState.ABSENT : CompositionLookupState.TAG_INPUT_NOT_READY;
    }

    public static boolean tagInputReady() {
        return MaterialGeneration.ready();
    }

    private static CompositionIndex index() {
        if (explicitClosed) return MaterialGeneration.compositions(bootstrap);
        synchronized (LOCK) {
            if (bootstrap == null) bootstrap = new CompositionIndex(EXPLICIT);
            return bootstrap;
        }
    }

    public static Map<Item, ItemComposition> entries() {
        return index().entries();
    }

    public static List<Item> materialItems(GTMaterial material) {
        return index().items(material);
    }

    public static Optional<ItemComposition> get(ItemStack stack) {
        if (stack.isEmpty()) return Optional.empty();
        var data = base(stack.getItem()).orElse(null);
        if (data == null) return Optional.empty();
        var durability = ItemMaterialRuntimeFacts.compositionDurability(stack);
        if (durability == null || durability.remaining() == durability.maximum()) return Optional.of(data);
        return Optional.of(ItemCompositionScaling.scale(data, durability.remaining(), durability.maximum()));
    }

    /** GT6 {@code OM.anydata_} admission for the melting crucible. */
    public static boolean canMelt(ItemStack stack) {
        return canRecover(stack);
    }

    /**
     * Why a stack may or may not enter a bulk recovery recipe.
     *
     * <p>Composition availability, stored contents and container state are recovery facts. GT6 has
     * no item-level recovery permission, so actual damaged compositions remain eligible.</p>
     */
    public enum RecoveryRejection {
        ELIGIBLE,
        NO_COMPOSITION,
        NO_COMPONENTS,
        INVALID_PAYLOAD,
        STORED_CONTENTS,
        UNSUPPORTED_CONTAINER
    }

    public static RecoveryRejection recoveryRejection(ItemStack stack) {
        return recoveryRejection(stack, get(stack).orElse(null));
    }

    /** Return the same effective composition that passed the stack-level recovery gates. */
    public static Optional<ItemComposition> recoverableComposition(ItemStack stack) {
        return get(stack).filter(data -> recoveryRejection(stack, data) == RecoveryRejection.ELIGIBLE);
    }

    private static RecoveryRejection recoveryRejection(ItemStack stack, @Nullable ItemComposition data) {
        if (data == null) return RecoveryRejection.NO_COMPOSITION;
        if (data.components().isEmpty()) return RecoveryRejection.NO_COMPONENTS;
        if (ItemMaterialRuntimeFacts.hasInvalidPayload(stack)) return RecoveryRejection.INVALID_PAYLOAD;
        if (hasStoredContents(stack)) return RecoveryRejection.STORED_CONTENTS;
        if (stack.getItem() instanceof net.minecraft.world.item.BucketItem
                && !stack.is(net.minecraft.world.item.Items.BUCKET)) return RecoveryRejection.UNSUPPORTED_CONTAINER;
        return RecoveryRejection.ELIGIBLE;
    }

    /** Item-side recovery admission; the concrete recipe still owns its form and process checks. */
    public static boolean canRecover(ItemStack stack) {
        return recoveryRejection(stack) == RecoveryRejection.ELIGIBLE;
    }

    /** Whether item data should replace a material cooking rule; descriptive compositions do not. */
    public static boolean hasMaterialProcessingRule(ItemStack stack) {
        var composition = base(stack.getItem()).orElse(null);
        return composition != null
                && composition.sources().stream().anyMatch(ItemCompositionSource::allowsMaterialProcessingRule);
    }

    public static boolean hasStoredContents(ItemStack stack) {
        return ItemMaterialRuntimeFacts.hasStoredContents(stack);
    }

    private static void submit(Item item, ItemComposition data, @Nullable String replacesSourceId) {
        if (item == null || data == null) return;
        if (data.sources().size() != 1)
            throw new IllegalArgumentException(
                    "Submitted item composition must have exactly one source: " + data.source());
        var candidate = new ItemCompositionCandidate(data, replacesSourceId);
        synchronized (LOCK) {
            if (explicitClosed) throw new IllegalStateException("Explicit item composition registration is closed");
            var candidates = EXPLICIT_SUBMISSIONS.computeIfAbsent(item, ignored -> new ArrayList<>());
            var previous = candidates.stream()
                    .filter(existing -> existing.sourceId().equals(candidate.sourceId()))
                    .findFirst()
                    .orElse(null);
            if (previous != null) {
                if (sameCandidate(previous, candidate)) return;
                throw new IllegalStateException("Duplicate item composition declaration " + candidate.sourceId()
                        + " for " + implementationId(item));
            }
            var trial = new ArrayList<>(candidates);
            trial.add(candidate);
            var resolved = ItemCompositionResolver.resolveDetailedLenient(Map.of(item, trial))
                    .get(item);
            candidates.add(candidate);
            EXPLICIT.put(item, resolved);
            bootstrap = null;
            bootstrapRevision++;
        }
    }

    private static boolean sameCandidate(ItemCompositionCandidate left, ItemCompositionCandidate right) {
        return left.composition().equals(right.composition())
                && Objects.equals(left.replacesSourceId(), right.replacesSourceId());
    }

    private static String implementationId(Item item) {
        var id = BuiltInRegistries.ITEM.getKey(item);
        return id == null ? item.getClass().getName() + "@" + System.identityHashCode(item) : id.toString();
    }

    private static String sourceSuffix(ItemComposition composition) {
        return Integer.toHexString(
                Objects.hash(composition.primaryMaterial(), composition.components(), composition.sources()));
    }

    private static String sourceReference(ItemComposition composition) {
        if (composition.sources().isEmpty()) return "";
        var source = composition.sources().get(0);
        return source.reference().isBlank() ? source.description() : source.reference();
    }
}
