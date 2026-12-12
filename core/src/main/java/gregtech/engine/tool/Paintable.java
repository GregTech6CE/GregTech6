package gregtech.engine.tool;

/** Brokestar IPaintableTE primitive contract, with platform persistence and sync outside core. */
public interface Paintable {
    boolean paint(int rgb);

    boolean mixPaint(int rgb);

    boolean unpaint();

    boolean isPainted();

    int getPaint();

    /** Applies client-only placement preview paint without marking the chunk dirty or broadcasting. */
    default boolean previewClientPaint(int rgb) {
        return false;
    }
}
