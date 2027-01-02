package gregtech.engine.recipe;

import com.mojang.logging.LogUtils;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import gregtech.engine.fluid.FluidAmount;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.slf4j.Logger;

/**
 * Ordered recipe candidates for the two static lookup stages.
 *
 * <p>The exact stage requires every required item of a row to be present, so indexing one required
 * input per row loses nothing; pure-fluid rows use a required fluid instead because
 * {@code possibleInputs} requires every non-empty required fluid to be present. The alias stage
 * uses the complete match-key set of one required item input; rows that cannot be keyed stay in an
 * ordered fallback. The merge deduplicates by snapshot identity. Only {@link RecipeMap} orders
 * the resulting stages for selection.
 *
 * <p>One immutable {@link IndexState} is published through a volatile field and dropped by
 * {@link #invalidate()}; readers never mix a snapshot with another generation's buckets. The key
 * functions live in {@link RecipeInputs} next to the matcher they mirror.
 */
final class RecipeLookupTable extends AbstractCollection<Recipe> {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Collection<Recipe> rows;
    private final String name;
    private volatile IndexState state;
    private final AtomicLong revision = new AtomicLong();
    private volatile long observedComposition = -1;
    private volatile long observedPublication = -1;
    private final Set<Recipe> grouped = Collections.newSetFromMap(new IdentityHashMap<>());

    Collection<Recipe> grouped() {
        return grouped;
    }

    static final class Candidates {
        final List<ItemStack> items;
        final List<FluidAmount> fluids;
        private List<Recipe> exact;
        private List<Recipe> alternatives;
        private List<MaterialUnitRecipeIndex.Candidate> materials;
        private List<List<MaterialUnitRecipe>> materialBuckets;
        private Supplier<List<Recipe>> alternativeBuilder;

        Candidates(
                List<ItemStack> items,
                List<FluidAmount> fluids,
                List<Recipe> exact,
                Supplier<List<Recipe>> alternativeBuilder) {
            this.items = items;
            this.fluids = fluids;
            this.exact = exact;
            this.alternativeBuilder = alternativeBuilder;
        }

        // Integrated servers share these candidates with the client. Publish a replacement
        // list when priorities change, never sort a list another reader may be matching.
        synchronized List<Recipe> exact() {
            return exact = RecipeMap.selectionOrder(exact);
        }

        synchronized List<Recipe> alternatives() {
            if (alternatives == null) {
                alternatives = alternativeBuilder.get();
                alternativeBuilder = null;
            }
            return alternatives = RecipeMap.selectionOrder(alternatives);
        }

        // Material aliases can depend on the live stack. Reuse the slot merge only while
        // each slot still points at the same bucket, never infer eligibility from the cache key.
        synchronized List<MaterialUnitRecipeIndex.Candidate> materials(
                MaterialUnitRecipeIndex index, List<ItemStack> inputs) {
            if (materialBuckets == null) materialBuckets = new ArrayList<>(Collections.nCopies(inputs.size(), null));
            for (int slot = 0; slot < inputs.size(); slot++) {
                var bucket = index.candidates(inputs.get(slot));
                if (materialBuckets.set(slot, bucket) != bucket) materials = null;
            }
            if (materials == null) {
                materials = new ArrayList<>();
                for (int slot = 0; slot < materialBuckets.size(); slot++)
                    for (var rule : materialBuckets.get(slot))
                        materials.add(new MaterialUnitRecipeIndex.Candidate(rule, slot));
            }
            return materials = RecipeMap.selectionOrder(materials, candidate -> candidate.rule().template);
        }
    }

    /** One published generation: the row snapshot and every bucket built against that snapshot. */
    private static final class IndexState {
        final Deque<Candidates> recent = new ArrayDeque<>();
        final Recipe[] snapshot;
        final long composition;
        /** Any row whose lookup answer depends on a live item guard or predicate. */
        final boolean livePredicates;
        /** Any row that is skipped while the output slots are occupied. */
        final boolean emptyOutputRows;

        final Map<Item, int[]> exactItems;
        final Map<Fluid, int[]> exactFluids;
        final int[] exactFallback;
        final Map<Object, int[]> alias;
        final int[] aliasFallback;
        final Map<Object, int[]> admission;
        /** Every row that declares this fluid as an input, including presence gates. */
        final Map<Fluid, int[]> fluidInputs;
        /** Largest concrete fluid input amount declared per fluid across enabled non-fake rows. */
        final Map<Fluid, Long> directFluidTankSizes;
        /** Largest fluid input amount declared against each fluid tag across enabled non-fake rows. */
        final Map<net.minecraft.tags.TagKey<Fluid>, Long> taggedFluidTankSizes;

        IndexState(
                Recipe[] snapshot,
                long composition,
                boolean livePredicates,
                boolean emptyOutputRows,
                Map<Item, int[]> exactItems,
                Map<Fluid, int[]> exactFluids,
                int[] exactFallback,
                Map<Object, int[]> alias,
                int[] aliasFallback,
                Map<Object, int[]> admission,
                Map<Fluid, int[]> fluidInputs,
                Map<Fluid, Long> directFluidTankSizes,
                Map<net.minecraft.tags.TagKey<Fluid>, Long> taggedFluidTankSizes) {
            this.snapshot = snapshot;
            this.composition = composition;
            this.livePredicates = livePredicates;
            this.emptyOutputRows = emptyOutputRows;
            this.exactItems = exactItems;
            this.exactFluids = exactFluids;
            this.exactFallback = exactFallback;
            this.alias = alias;
            this.aliasFallback = aliasFallback;
            this.admission = admission;
            this.fluidInputs = fluidInputs;
            this.directFluidTankSizes = directFluidTankSizes;
            this.taggedFluidTankSizes = taggedFluidTankSizes;
        }

        long entries() {
            long total = exactFallback.length + aliasFallback.length;
            for (int[] bucket : exactItems.values()) total += bucket.length;
            for (int[] bucket : exactFluids.values()) total += bucket.length;
            for (int[] bucket : alias.values()) total += bucket.length;
            for (int[] bucket : admission.values()) total += bucket.length;
            for (int[] bucket : fluidInputs.values()) total += bucket.length;
            return total;
        }

        long keys() {
            return exactItems.size() + exactFluids.size() + alias.size() + admission.size() + fluidInputs.size();
        }
    }

    RecipeLookupTable(Collection<Recipe> rows, String name) {
        this.rows = rows;
        this.name = name;
        refreshGroups();
    }

    private void refreshGroups() {
        grouped.clear();
        for (Recipe row : rows) if (row.hasGroupedInputs()) grouped.add(row);
    }

    /** Only in-place edits bypass the incremental membership updates in add and remove. */
    void inputsChanged() {
        refreshGroups();
        invalidate();
    }

    void invalidate() {
        revision.incrementAndGet();
        state = null;
    }

    /** Builds the index now, ignoring any cached generation; call only at a stable registration point. */
    synchronized void rebuildNow() {
        invalidate();
        state = build();
    }

    /**
     * Monotonic revision of everything the lookup depends on. Material compositions are folded in
     * when they are observed, because caches outside this class compare only this number.
     */
    long revision() {
        long composition = gregtech.engine.material.ItemMaterialRegistry.compositionRevision();
        long publication =
                gregtech.engine.material.MaterialPublication.current().revision();
        if (composition != observedComposition) {
            observedComposition = composition;
            revision.incrementAndGet();
        }
        if (publication != observedPublication) {
            observedPublication = publication;
            revision.incrementAndGet();
        }
        return revision.get();
    }

    @Override
    public int size() {
        return rows.size();
    }

    @Override
    public boolean contains(Object row) {
        return rows.contains(row);
    }

    @Override
    public boolean add(Recipe row) {
        invalidate();
        boolean added = rows.add(row);
        if (added && row.hasGroupedInputs()) grouped.add(row);
        return added;
    }

    @Override
    public void clear() {
        invalidate();
        grouped.clear();
        rows.clear();
    }

    @Override
    public boolean remove(Object row) {
        invalidate();
        grouped.remove(row);
        return rows.remove(row);
    }

    @Override
    public boolean removeAll(Collection<?> removed) {
        invalidate();
        grouped.removeAll(removed);
        return rows.removeAll(removed);
    }

    @Override
    public boolean retainAll(Collection<?> kept) {
        invalidate();
        grouped.retainAll(kept);
        return rows.retainAll(kept);
    }

    @Override
    public Iterator<Recipe> iterator() {
        var source = rows.iterator();
        return new Iterator<>() {
            private Recipe current;

            public boolean hasNext() {
                return source.hasNext();
            }

            public Recipe next() {
                return current = source.next();
            }

            public void remove() {
                invalidate();
                source.remove();
                grouped.remove(current);
            }
        };
    }

    private IndexState state() {
        IndexState current = state;
        long composition = gregtech.engine.material.ItemMaterialRegistry.compositionRevision();
        if (current != null && current.composition == composition && current.snapshot.length == rows.size())
            return current;
        return rebuild(composition);
    }

    private synchronized IndexState rebuild(long composition) {
        IndexState current = state;
        if (current != null && current.composition == composition && current.snapshot.length == rows.size())
            return current;
        IndexState built = build();
        state = built;
        return built;
    }

    /**
     * Whether any published row answers through a live item guard or predicate. Unknown or stale
     * generations report {@code true}, so a caller never reuses a result it cannot prove static.
     */
    boolean hasLiveItemPredicates() {
        IndexState current = state;
        if (current == null) return true;
        if (current.composition != gregtech.engine.material.ItemMaterialRegistry.compositionRevision()) return true;
        if (current.snapshot.length != rows.size()) return true;
        return current.livePredicates;
    }

    /**
     * Whether any row is skipped while output slots are occupied. Unknown or stale generations
     * report {@code true}, so an output-dependent answer is never treated as a static negative.
     */
    boolean hasEmptyOutputRows() {
        IndexState current = state;
        if (current == null) return true;
        if (current.composition != gregtech.engine.material.ItemMaterialRegistry.compositionRevision()) return true;
        if (current.snapshot.length != rows.size()) return true;
        return current.emptyOutputRows;
    }

    private IndexState build() {
        long started = LOGGER.isDebugEnabled() ? System.nanoTime() : 0L;
        long composition = gregtech.engine.material.ItemMaterialRegistry.compositionRevision();
        IndexState built = buildIndexes(rows.toArray(Recipe[]::new), composition);
        if (LOGGER.isDebugEnabled()) {
            long millis = (System.nanoTime() - started) / 1_000_000L;
            LOGGER.debug(
                    "[{}] Recipe lookup index built in {} ms: {} rows, {} keys, {} entries",
                    name,
                    millis,
                    built.snapshot.length,
                    built.keys(),
                    built.entries());
        }
        return built;
    }

    /** Whether any row evaluates a live item guard or predicate; such maps never reuse a negative. */
    private static boolean livePredicates(Recipe[] snapshot) {
        for (Recipe row : snapshot)
            if (row.hasRuntimeResolver() || row.hasItemInputGuards() || row.hasSameItemInputPredicates()) return true;
        return false;
    }

    /** Whether any row is skipped while output slots are occupied; such rows answer from output state. */
    private static boolean emptyOutputRows(Recipe[] snapshot) {
        for (Recipe row : snapshot) if (row.needsEmptyOutput) return true;
        return false;
    }

    private IndexState buildIndexes(Recipe[] snapshot, long composition) {
        int n = snapshot.length;
        // Occurrences over required inputs: only used to pick the least shared entry per row.
        Map<Item, Integer> itemFrequency = new IdentityHashMap<>();
        Map<Fluid, Integer> fluidFrequency = new IdentityHashMap<>();
        for (Recipe row : snapshot) {
            for (ItemStack required : row.itemInputs) {
                if (empty(required)) continue;
                itemFrequency.merge(required.getItem(), 1, Integer::sum);
            }
            for (FluidAmount required : row.fluidInputs) {
                if (required == null || required.isEmpty()) continue;
                fluidFrequency.merge(required.fluid(), 1, Integer::sum);
            }
        }

        Map<Item, IntList> itemBuckets = new IdentityHashMap<>();
        Map<Fluid, IntList> fluidBuckets = new IdentityHashMap<>();
        IntList exactFallback = new IntList();
        for (int i = 0; i < n; i++) {
            Recipe row = snapshot[i];
            Object anchor = null;
            int best = Integer.MAX_VALUE;
            for (int slot = 0; slot < row.itemInputs.length; slot++) {
                ItemStack required = row.itemInputs[slot];
                if (row.itemChoices(slot) != null) continue;
                if (empty(required)) continue;
                int count = itemFrequency.get(required.getItem());
                if (count < best) {
                    best = count;
                    anchor = required.getItem();
                }
            }
            if (anchor == null) {
                for (int slot = 0; slot < row.fluidInputs.length; slot++) {
                    FluidAmount required = row.fluidInputs[slot];
                    if (row.fluidChoices(slot) != null) continue;
                    if (required == null || required.isEmpty()) continue;
                    int count = fluidFrequency.get(required.fluid());
                    if (count < best) {
                        best = count;
                        anchor = required.fluid();
                    }
                }
            }
            if (anchor instanceof Item item)
                itemBuckets.computeIfAbsent(item, k -> new IntList()).add(i);
            else if (anchor instanceof Fluid fluid)
                fluidBuckets.computeIfAbsent(fluid, k -> new IntList()).add(i);
            else if (!indexGroupedAnchor(row, i, itemBuckets, fluidBuckets)) exactFallback.add(i);
        }

        var keys = new KeyProvider();
        // Key frequency over every required item input of every row: an anchor is only as cheap as
        // the rows its expanded keys can pull in, not as rare as its raw item identity.
        Map<Object, Integer> keyFrequency = new HashMap<>();
        var rowKeys = new HashSet<Object>();
        for (Recipe row : snapshot) {
            rowKeys.clear();
            for (int slot = 0; slot < row.itemInputs.length; slot++) {
                ItemStack required = row.itemInputs[slot];
                if (empty(required)) continue;
                for (Object key : keys.require(row, slot)) rowKeys.add(key);
            }
            for (Object key : rowKeys) keyFrequency.merge(key, 1, Integer::sum);
        }

        Map<Object, IntList> aliasBuckets = new HashMap<>();
        IntList aliasFallback = new IntList();
        for (int i = 0; i < n; i++) {
            Recipe row = snapshot[i];
            Object[] anchorKeys = null;
            long bestCost = Long.MAX_VALUE;
            for (int slot = 0; slot < row.itemInputs.length; slot++) {
                ItemStack required = row.itemInputs[slot];
                if (empty(required)) continue;
                Object[] candidate = keys.require(row, slot);
                long cost = 0;
                for (Object key : candidate) cost += keyFrequency.getOrDefault(key, 0);
                if (cost < bestCost) {
                    bestCost = cost;
                    anchorKeys = candidate;
                }
            }
            if (anchorKeys == null) {
                // A row without item slots can only fail the alias stage's !exactItems test through
                // empty declared inputs; pure-fluid rows never reach it and are left out.
                if (row.itemInputs.length > 0) aliasFallback.add(i);
                continue;
            }
            for (Object key : anchorKeys)
                aliasBuckets.computeIfAbsent(key, k -> new IntList()).add(i);
        }

        Map<Object, IntList> admissionBuckets = new HashMap<>();
        for (int i = 0; i < n; i++) {
            Recipe row = snapshot[i];
            for (int slot = 0; slot < row.itemInputs.length; slot++) {
                ItemStack required = row.itemInputs[slot];
                if (empty(required)) continue;
                for (Object key : keys.require(row, slot))
                    admissionBuckets.computeIfAbsent(key, k -> new IntList()).add(i);
            }
        }

        // Index every accepted fluid and keep tag-based tank demands live.
        Map<Fluid, IntList> fluidInputBuckets = new IdentityHashMap<>();
        Map<Fluid, Long> directFluidTankSizes = new IdentityHashMap<>();
        Map<net.minecraft.tags.TagKey<Fluid>, Long> taggedFluidTankSizes = new HashMap<>();
        var rowFluids = java.util.Collections.newSetFromMap(new IdentityHashMap<Fluid, Boolean>());
        for (int i = 0; i < n; i++) {
            rowFluids.clear();
            Recipe row = snapshot[i];
            for (int slot = 0; slot < row.fluidInputs.length; slot++) {
                var group = row.fluidChoices(slot);
                FluidAmount required = row.fluidInputs[slot];
                boolean hasFluid =
                        required != null && required.fluid() != net.minecraft.world.level.material.Fluids.EMPTY;
                boolean liveFluid = row.enabled && !row.fakeRecipe && hasFluid;
                if (group != null) {
                    rowFluids.addAll(group.members(BuiltInRegistries.FLUID));
                    if (liveFluid) {
                        long amount = Math.max(1L, required.amount());
                        for (var fluid : group.values()) directFluidTankSizes.merge(fluid, amount, Math::max);
                        for (var tag : group.tags()) taggedFluidTankSizes.merge(tag, amount, Math::max);
                    }
                } else if (hasFluid) {
                    rowFluids.add(required.fluid());
                    if (liveFluid) {
                        directFluidTankSizes.merge(required.fluid(), Math.max(1L, required.amount()), Math::max);
                    }
                }
            }
            for (Fluid fluid : rowFluids)
                fluidInputBuckets.computeIfAbsent(fluid, k -> new IntList()).add(i);
        }

        return new IndexState(
                snapshot,
                composition,
                livePredicates(snapshot),
                emptyOutputRows(snapshot),
                freeze(itemBuckets),
                freeze(fluidBuckets),
                exactFallback.toArray(),
                freeze(aliasBuckets),
                aliasFallback.toArray(),
                freeze(admissionBuckets),
                freeze(fluidInputBuckets),
                Collections.unmodifiableMap(directFluidTankSizes),
                Map.copyOf(taggedFluidTankSizes));
    }

    /** Rows without concrete inputs need one whole accepted domain as their exact-stage anchor. */
    private static boolean indexGroupedAnchor(
            Recipe row, int index, Map<Item, IntList> items, Map<Fluid, IntList> fluids) {
        for (int slot = 0; slot < row.itemInputs.length; slot++) {
            if (row.itemChoices(slot) == null || empty(row.itemInputs[slot])) continue;
            for (var member : row.itemChoices(slot).members(BuiltInRegistries.ITEM))
                items.computeIfAbsent(member, key -> new IntList()).add(index);
            return true;
        }
        for (int slot = 0; slot < row.fluidInputs.length; slot++) {
            if (row.fluidChoices(slot) == null || row.fluidInputs[slot].isEmpty()) continue;
            for (var member : row.fluidChoices(slot).members(BuiltInRegistries.FLUID))
                fluids.computeIfAbsent(member, key -> new IntList()).add(index);
            return true;
        }
        return false;
    }

    /** Exact and alias keys of one required stack; cached per plain item during one build. */
    private static final class KeyProvider {
        private final IdentityHashMap<Item, Object[]> plain = new IdentityHashMap<>();

        Object[] require(Recipe recipe, int slot) {
            var group = recipe.itemChoices(slot);
            if (group == null) return require(recipe.itemInputs[slot]);
            var keys = new Object[group.values().size() + group.tags().size()];
            int i = 0;
            for (var item : group.values()) keys[i++] = item;
            for (var tag : group.tags()) keys[i++] = tag;
            return keys;
        }

        Object[] require(ItemStack stack) {
            if (!plain(stack)) return compute(stack);
            Object[] cached = plain.get(stack.getItem());
            if (cached == null) plain.put(stack.getItem(), cached = compute(stack));
            return cached;
        }

        private static Object[] compute(ItemStack stack) {
            var out = new LinkedHashSet<Object>();
            RecipeInputs.requireKeys(stack, out);
            return out.toArray();
        }
    }

    private static boolean plain(ItemStack stack) {
        return !StackData.hasAnyData(stack) && !stack.isDamaged();
    }

    private static boolean empty(ItemStack stack) {
        return stack == null || stack.isEmpty();
    }

    private static <K> Map<K, int[]> freeze(Map<K, IntList> buckets) {
        var frozen = new HashMap<K, int[]>(buckets.size() * 2);
        for (var entry : buckets.entrySet())
            frozen.put(entry.getKey(), entry.getValue().toArray());
        return Map.copyOf(frozen);
    }

    private static final class IntList {
        private int[] values = new int[4];
        private int size;

        void add(int value) {
            if (size == values.length) values = Arrays.copyOf(values, size * 2);
            values[size++] = value;
        }

        int[] toArray() {
            return Arrays.copyOf(values, size);
        }
    }

    /** Ascending merge over row-index arrays; equal heads from several buckets are consumed once. */
    static final class Cursor {
        private final int[][] arrays;
        private final int[] positions;

        Cursor(int[][] arrays) {
            this.arrays = arrays;
            this.positions = new int[arrays.length];
        }

        int next() {
            int best = Integer.MAX_VALUE;
            for (int a = 0; a < arrays.length; a++) {
                int p = positions[a];
                if (p < arrays[a].length && arrays[a][p] < best) best = arrays[a][p];
            }
            if (best == Integer.MAX_VALUE) return -1;
            for (int a = 0; a < arrays.length; a++) {
                int[] array = arrays[a];
                while (positions[a] < array.length && array[positions[a]] == best) positions[a]++;
            }
            return best;
        }
    }

    /** Cache candidate identities, never the match result: counts, enabled flags and outputs stay live. */
    Candidates candidates(List<ItemStack> items, List<FluidAmount> fluids) {
        IndexState current = state();
        var recent = current.recent;
        synchronized (recent) {
            for (var cached : recent) if (sameInputs(cached, items, fluids)) return cached;
        }

        List<Recipe> exact = exactList(current, items, fluids);
        var itemKey = items.stream()
                .map(s -> s.isEmpty() ? ItemStack.EMPTY : s.copyWithCount(1))
                .toList();
        var fluidKey = fluids.stream()
                .map(s -> s.isEmpty() ? FluidAmount.EMPTY : s.withAmount(1))
                .toList();
        // RecipeMap exhausts the live exact-match checks before asking for alternatives. Most
        // native inputs therefore never need the expensive full alias pass. Retain original
        // counts and components, not the count-normalized cache keys, for the deferred predicate.
        var ordered = current;
        var originalItems = items.stream().map(ItemStack::copy).toList();
        var originalFluids = List.copyOf(fluids);
        Supplier<List<Recipe>> alternativeBuilder = () -> alternativeList(ordered, originalItems, originalFluids);
        var result = new Candidates(itemKey, fluidKey, exact, alternativeBuilder);
        synchronized (recent) {
            if (recent.size() == 16) recent.removeLast();
            recent.addFirst(result);
        }
        return result;
    }

    private static int[][] exactArrays(IndexState current, List<ItemStack> items, List<FluidAmount> fluids) {
        var arrays = new ArrayList<int[]>();
        arrays.add(current.exactFallback);
        Item[] seenItems = new Item[items.size()];
        int seenItemCount = 0;
        for (var input : items) {
            if (empty(input)) continue;
            Item item = input.getItem();
            boolean known = false;
            for (int i = 0; i < seenItemCount; i++)
                if (seenItems[i] == item) {
                    known = true;
                    break;
                }
            if (known) continue;
            seenItems[seenItemCount++] = item;
            int[] bucket = current.exactItems.get(item);
            if (bucket != null) arrays.add(bucket);
        }
        Fluid[] seenFluids = new Fluid[fluids.size()];
        int seenFluidCount = 0;
        for (var input : fluids) {
            if (input == null || input.isEmpty()) continue;
            Fluid fluid = input.fluid();
            boolean known = false;
            for (int i = 0; i < seenFluidCount; i++)
                if (seenFluids[i] == fluid) {
                    known = true;
                    break;
                }
            if (known) continue;
            seenFluids[seenFluidCount++] = fluid;
            int[] bucket = current.exactFluids.get(fluid);
            if (bucket != null) arrays.add(bucket);
        }
        return arrays.toArray(new int[0][]);
    }

    private static int[][] aliasArrays(IndexState current, List<ItemStack> items) {
        var arrays = new ArrayList<int[]>();
        arrays.add(current.aliasFallback);
        var keys = new LinkedHashSet<Object>();
        for (var input : items)
            if (!empty(input)) {
                RecipeInputs.offerKeys(input, keys);
                input.getTags().forEach(keys::add);
            }
        for (Object key : keys) {
            int[] bucket = current.alias.get(key);
            if (bucket != null) arrays.add(bucket);
        }
        return arrays.toArray(new int[0][]);
    }

    private static List<Recipe> exactList(IndexState current, List<ItemStack> items, List<FluidAmount> fluids) {
        var cursor = new Cursor(exactArrays(current, items, fluids));
        var result = new ArrayList<Recipe>();
        for (int index; (index = cursor.next()) >= 0; ) {
            Recipe row = current.snapshot[index];
            if (RecipeMap.exactItems(row, items) && possibleInputs(row, items, fluids)) result.add(row);
        }
        return result;
    }

    private static List<Recipe> alternativeList(IndexState current, List<ItemStack> items, List<FluidAmount> fluids) {
        var cursor = new Cursor(aliasArrays(current, items));
        var result = new ArrayList<Recipe>();
        for (int index; (index = cursor.next()) >= 0; ) {
            Recipe row = current.snapshot[index];
            if (!RecipeMap.exactItems(row, items) && possibleInputs(row, items, fluids)) result.add(row);
        }
        return result;
    }

    private static boolean possibleInputs(Recipe row, List<ItemStack> items, List<FluidAmount> fluids) {
        for (int input = 0; input < row.itemInputs.length; input++) {
            var required = row.itemInputs[input];
            if (required == null || required.isEmpty()) continue;
            boolean found = false;
            // Same-item container capabilities may depend on stack count. Keep these candidates;
            // the live matcher checks contents/components rather than caching that admission result.
            for (var available : items) {
                if (!available.isEmpty()
                        && (row.acceptsItemIdentity(input, available)
                                || row.itemChoices(input) == null && RecipeInputs.matches(required, available))) {
                    found = true;
                    break;
                }
            }
            if (!found) return false;
        }
        for (int input = 0; input < row.fluidInputs.length; input++) {
            var required = row.fluidInputs[input];
            if (required == null || required.isEmpty()) continue;
            boolean found = false;
            for (var available : fluids) {
                if (!available.isEmpty() && row.matchesFluidInput(input, available)) {
                    found = true;
                    break;
                }
            }
            if (!found) return false;
        }
        return true;
    }

    /**
     * Ordered rows whose item inputs may accept {@code stack}. Admission callers must still run
     * their original per-row test; the index only narrows the candidate set.
     */
    List<Recipe> admissionCandidates(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return List.of();
        IndexState current = state();
        var keys = new LinkedHashSet<Object>();
        RecipeInputs.offerKeys(stack, keys);
        stack.getTags().forEach(keys::add);
        var arrays = new ArrayList<int[]>(keys.size());
        for (Object key : keys) {
            int[] bucket = current.admission.get(key);
            if (bucket != null) arrays.add(bucket);
        }
        var cursor = new Cursor(arrays.toArray(new int[0][]));
        var result = new ArrayList<Recipe>();
        for (int index; (index = cursor.next()) >= 0; ) result.add(current.snapshot[index]);
        return result;
    }

    /**
     * Ordered rows declaring {@code fluid} as an input, presence gates included. The filter is by
     * fluid identity only: tag/components, amounts, presence flags and output conditions stay with
     * each caller's original test.
     */
    List<Recipe> fluidInputCandidates(FluidAmount fluid) {
        if (fluid == null || fluid.fluid() == net.minecraft.world.level.material.Fluids.EMPTY) return List.of();
        IndexState current = state();
        int[] bucket = current.fluidInputs.get(fluid.fluid());
        if (bucket == null || bucket.length == 0) return List.of();
        return rowsView(current, bucket);
    }

    /** Largest fluid input amount required by any enabled non-fake row accepting {@code fluid}. */
    long minTankSize(Fluid fluid) {
        if (fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY || rows.isEmpty()) return 0L;
        IndexState current = state();
        long max = current.directFluidTankSizes.getOrDefault(fluid, 0L);
        if (!current.taggedFluidTankSizes.isEmpty()) {
            var holder = fluid.builtInRegistryHolder();
            for (var entry : current.taggedFluidTankSizes.entrySet()) {
                if (holder.is(entry.getKey())) max = Math.max(max, entry.getValue());
            }
        }
        return max;
    }

    /** Read-only view over one finished bucket; snapshot row identities are stable while published. */
    private static List<Recipe> rowsView(IndexState state, int[] bucket) {
        return new AbstractList<>() {
            @Override
            public Recipe get(int index) {
                return state.snapshot[bucket[index]];
            }

            @Override
            public int size() {
                return bucket.length;
            }
        };
    }

    private static boolean sameInputs(Candidates cached, List<ItemStack> items, List<FluidAmount> fluids) {
        if (cached.items.size() != items.size() || cached.fluids.size() != fluids.size()) return false;
        for (int i = 0; i < items.size(); i++) {
            var a = cached.items.get(i);
            var b = items.get(i);
            if (a.isEmpty() != b.isEmpty()) return false;
            if (!StackCompat.sameItem(a, b)) return false;
        }
        for (int i = 0; i < fluids.size(); i++) {
            var a = cached.fluids.get(i);
            var b = fluids.get(i);
            if (a.isEmpty() != b.isEmpty()) return false;
            if (!a.isEmpty() && !RecipeInputs.sameFluid(a, b)) return false;
        }
        return true;
    }
}
