package gregtech.content.recipe;

import gregtech.bridge.platform.Mc;
import gregtech.content.block.stone.StoneType;
import java.util.ArrayList;
import java.util.List;

/**
 * Registers GT6 {@code BlockStones} masonry crafting templates via {@link StoneCraftingRules}.
 *
 * <p>All 11 {@link StoneType} families and their 16 block/slab variant pairs are served by 20
 * per-template dynamic recipes ({@code gt6ce:stone_crafting/*}) instead of ~605 static per-rock
 * crafting rows.</p>
 */
public final class StoneCraftingRecipeInjector {

    private static final List<String> REGISTERED = new ArrayList<>();

    private StoneCraftingRecipeInjector() {}

    /** Recipe IDs the last server start added, for tests and reports. */
    public static List<String> registeredIds() {
        return List.copyOf(REGISTERED);
    }

    public static void add(GeneratedCraftingSink sink) {
        REGISTERED.clear();
        int added = StoneCraftingRules.registerTemplates(sink, id -> REGISTERED.add(id.toString()));
        if (added > 0) sink.commit();
        Mc.logger()
                .info(
                        "Registered {} GT6 dynamic masonry crafting templates for {} rock types",
                        added,
                        StoneType.values().length);
    }
}
