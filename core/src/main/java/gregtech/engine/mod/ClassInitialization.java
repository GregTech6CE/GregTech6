package gregtech.engine.mod;

import java.lang.invoke.MethodHandles;

/** Forces a holder class to run its static initializers without a dedicated bootstrap() trigger. */
public final class ClassInitialization {
    private ClassInitialization() {}

    public static void ensure(Class<?> type) {
        try {
            MethodHandles.lookup().ensureInitialized(type);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot initialize " + type.getName(), failure);
        }
    }
}
