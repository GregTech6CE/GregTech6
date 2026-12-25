package gregtech.client;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import gregtech.bridge.client.ClientPackFacade;
import gregtech.bridge.platform.Mc;
import gregtech.engine.machine.OrthogonalMachineModels;
import gregtech.engine.mod.GregTechIdentity;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.Material;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Reads the {@code {"loader":"gt6ce:orthogonal_machine","spec":"<row>"}} JSON the shared pack emits
 * for every row of {@code machine_models.tsv} and bakes it through
 * {@link OrthogonalMachineBakedModel}.
 *
 * <p>The JSON only names the row; the geometry, the faces and the sprites all come from the table,
 * so one file per state and facing is no longer needed.
 */
public final class OrthogonalMachineModelLoader {
    private static final String SPEC = "spec";
    private static final FileToIdConverter TEXTURES = new FileToIdConverter("textures", ".png");
    private static final String MACHINE_TEXTURE_DIRECTORY = "textures/block/machines";
    private final Map<ResourceLocation, Integer> packPriorities;

    private OrthogonalMachineModelLoader(Map<ResourceLocation, Integer> packPriorities) {
        this.packPriorities = packPriorities;
    }

    public static void loaders(ClientPackFacade.GeometryRegistrar registrar) {
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        registrar.register(
                Mc.gregtechId("orthogonal_machine"),
                new OrthogonalMachineModelLoader(texturePackPriorities(resources))::read);
    }

    /** Snapshot the filtered texture stack once per reload, before model JSON is read in parallel. */
    private static Map<ResourceLocation, Integer> texturePackPriorities(ResourceManager resources) {
        Map<PackResources, Integer> packs = new IdentityHashMap<>();
        resources.listPacks().forEachOrdered(pack -> packs.put(pack, packs.size()));
        Map<ResourceLocation, Integer> textures = new HashMap<>();
        resources
                .listResources(
                        MACHINE_TEXTURE_DIRECTORY,
                        id -> GregTechIdentity.REGISTRY_NAMESPACE.equals(id.getNamespace())
                                && id.getPath().endsWith(".png"))
                .forEach((id, resource) ->
                        textures.put(TEXTURES.fileToId(id), packs.getOrDefault(resource.source(), -1)));
        return Map.copyOf(textures);
    }

    private ClientPackFacade.GeometryFactory read(JsonObject json, JsonDeserializationContext context)
            throws JsonParseException {
        JsonElement element = json.get(SPEC);
        if (element == null || !element.isJsonPrimitive())
            throw new JsonParseException("Orthogonal machine model needs a \"" + SPEC + "\" table row");
        String modelPath = element.getAsString();
        OrthogonalMachineModels.Entry spec = OrthogonalMachineModels.get(modelPath);
        if (spec == null) throw new JsonParseException("No machine_models.tsv row for \"" + modelPath + "\"");
        OrthogonalMachineModels.Entry resolved = OrthogonalMachineModels.resolveLegacyTextures(
                spec,
                path -> packPriorities.getOrDefault(
                        ResourceLocation.parse(OrthogonalMachineModels.fullTexturePath(path)), -1));
        return (bakingContext, baker, sprites, state, overrides, modelLocation) -> OrthogonalMachineBakedModel.bake(
                resolved,
                id -> sprites.apply(new Material(TextureAtlas.LOCATION_BLOCKS, id)),
                state,
                modelLocation,
                bakingContext.transforms(),
                overrides,
                bakingContext.useAmbientOcclusion(),
                bakingContext.useBlockLight());
    }
}
