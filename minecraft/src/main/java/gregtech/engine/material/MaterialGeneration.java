package gregtech.engine.material;

import gregtech.api.material.form.MaterialFormBindings;
import gregtech.engine.material.composition.CompositionIndex;
import gregtech.engine.material.form.FormIndex;
import java.util.concurrent.atomic.AtomicLong;

/**
 * One readable view, distinct from the last fully successful material publication.
 * The synchronous recipe builders run in a scoped build on the publication thread.
 * Other readers (including integrated clients) see only the last published immutable view.
 */
public final class MaterialGeneration implements AutoCloseable {
    private record View(
            long revision,
            PackFormOverrides overrides,
            FormIndex forms,
            CompositionIndex beforeRecipes,
            CompositionIndex compositions,
            MaterialFormBindings catalog,
            boolean ready) {}

    private static final AtomicLong NEXT = new AtomicLong();
    private static final ThreadLocal<MaterialGeneration> BUILD = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> STATIC_READ = new ThreadLocal<>();
    private static volatile View published;
    private static volatile View baseline;
    private final View previous;
    private View draft;
    private View tagged;

    static synchronized void initialize(FormIndex forms, CompositionIndex compositions, MaterialFormBindings catalog) {
        if (baseline != null) throw new IllegalStateException("Material baseline already sealed");
        baseline = new View(
                NEXT.incrementAndGet(), PackFormOverrides.EMPTY, forms, compositions, compositions, catalog, false);
        published = baseline;
        MaterialViews.bindContent(() -> read().catalog());
    }

    private MaterialGeneration(PackFormOverrides overrides) {
        if (BUILD.get() != null) throw new IllegalStateException("Nested material generation");
        previous = published;
        draft = withRevision(baseline, overrides);
        tagged = baseline;
        BUILD.set(this);
    }

    private static View withRevision(View view, PackFormOverrides overrides) {
        return new View(
                NEXT.incrementAndGet(),
                overrides,
                view.forms(),
                view.beforeRecipes(),
                view.compositions(),
                view.catalog(),
                view.ready());
    }

    public static MaterialGeneration begin() {
        return begin(publishedOverrides());
    }

    public static MaterialGeneration begin(PackFormOverrides overrides) {
        return new MaterialGeneration(overrides);
    }

    /** Synchronization must never see a draft, even on the thread rebuilding recipes. */
    public static PackFormOverrides publishedOverrides() {
        var view = published;
        return view == null ? PackFormOverrides.EMPTY : view.overrides();
    }

    static PackFormOverrides overrides() {
        var view = read();
        return view == null ? PackFormOverrides.EMPTY : view.overrides();
    }

    /** Resource generation precedes tag binding and must not export the previous world's inputs. */
    public static <T> T fromStatic(java.util.function.Supplier<T> operation) {
        if (baseline == null || STATIC_READ.get() != null) return operation.get();
        STATIC_READ.set(Boolean.TRUE);
        try {
            return operation.get();
        } finally {
            STATIC_READ.remove();
        }
    }

    /** Whether the current thread holds a scoped build or static-read view that worker threads do not inherit. */
    public static boolean isScoped() {
        return BUILD.get() != null || STATIC_READ.get() != null;
    }

    private static View read() {
        if (STATIC_READ.get() != null) return baseline;
        var build = BUILD.get();
        return build == null ? published : build.draft;
    }

    private static MaterialGeneration building() {
        var build = BUILD.get();
        if (build == null) throw new IllegalStateException("No material generation in progress");
        return build;
    }

    static long revision() {
        var view = read();
        return view == null ? 0 : view.revision();
    }

    static ItemMaterialRegistry.CompositionState compositionState(long bootstrapRevision, boolean explicitClosed) {
        var view = read();
        long generation = view == null ? 0 : view.revision();
        return new ItemMaterialRegistry.CompositionState(
                explicitClosed ? bootstrapRevision + generation : bootstrapRevision,
                generation,
                view != null && view.ready(),
                explicitClosed);
    }

    static boolean ready() {
        var view = read();
        return view != null && view.ready();
    }

    static FormIndex forms(FormIndex startup) {
        var view = read();
        return view == null ? startup : view.forms();
    }

    static CompositionIndex compositions(CompositionIndex startup) {
        var view = read();
        return view == null ? startup : view.compositions();
    }

    static CompositionIndex beforeRecipes(CompositionIndex startup) {
        var view = read();
        return view == null ? startup : view.beforeRecipes();
    }

    static void stageForms(FormIndex forms) {
        var build = building();
        build.draft = new View(
                NEXT.incrementAndGet(),
                build.draft.overrides(),
                forms,
                baseline.compositions(),
                baseline.compositions(),
                baseline.catalog(),
                false);
    }

    static void stageTags(CompositionIndex compositions) {
        var build = building();
        var catalog = MaterialFormContent.build();
        build.draft = new View(
                NEXT.incrementAndGet(),
                build.draft.overrides(),
                build.draft.forms(),
                compositions,
                compositions,
                catalog,
                true);
        build.tagged = build.draft;
    }

    static void stageRecipes(CompositionIndex compositions) {
        var build = building();
        var tags = build.tagged;
        build.draft = new View(
                NEXT.incrementAndGet(),
                tags.overrides(),
                tags.forms(),
                tags.beforeRecipes(),
                compositions,
                tags.catalog(),
                tags.ready());
    }

    public void degrade() {
        if (building() != this) throw new IllegalStateException("Not the active build");
        draft = withRevision(tagged, tagged.overrides());
    }

    /** Must run after the final manager replacement, never from a queued index worker. */
    public void publish() {
        synchronized (MaterialGeneration.class) {
            if (building() != this || published != previous)
                throw new IllegalStateException("Stale material generation");
            published = draft;
        }
    }

    public static synchronized void clear() {
        if (baseline != null) published = withRevision(baseline, baseline.overrides());
    }

    @Override
    public void close() {
        if (building() != this) throw new IllegalStateException("Not the active build");
        BUILD.remove();
    }
}
