package gregtech.content.data;

import com.google.gson.Gson;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialViews;
import gregtech.engine.mod.GregTechIdentity;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeSet;

/** EMI reads exact tag IDs during client resource reload, before world tags are available. */
public final class EmiTagExclusions {
    private EmiTagExclusions() {}

    public static InputStream open() {
        var items = new TreeSet<String>();
        var fluids = new TreeSet<String>();
        MaterialEquivalence.forEachPossibleMaterialTag(path -> items.add("gt6ce:" + path));
        // This common rod group has no corresponding material named "wooden".
        items.add("gt6ce:" + MaterialEquivalence.craftingInputPath(MaterialTagPack.WOODEN_RODS));
        items.add("gt6ce:crates/screws");
        for (var method : MaterialViews.catalog().specialProcesses()) {
            var id = method.process().id();
            if (!GregTechIdentity.MOD_ID.equals(id.namespace()) || !id.path().startsWith("special_process/")) continue;
            items.add(method.targetTag().toString());
            items.add(method.reagentTag().toString());
            fluids.add(method.reagentTag().toString());
        }
        String json = new Gson().toJson(Map.of("item", items, "fluid", fluids));
        return new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));
    }
}
