package gregtech.compat.guideme;

import gregtech.engine.mod.GregTechIdentity;
import guideme.Guide;
import guideme.GuideItemSettings;
import guideme.GuidesCommon;
import guideme.PageAnchor;
import guideme.compiler.TagCompiler;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.ResourceLocationException;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/** Loaded only when GuideME is present. Registers {@code gt6ce:guide} and its custom MDX block tags. */
final class GuideMeClientInit {
    static final ResourceLocation GUIDE_ID =
            ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, "guide");
    static final ResourceLocation START_PAGE =
            ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, "index.md");

    private static boolean registered;

    private GuideMeClientInit() {}

    static void register() {
        if (registered) return;
        registered = true;
        Guide.builder(GUIDE_ID)
                .defaultNamespace(GregTechIdentity.REGISTRY_NAMESPACE)
                .startPage(START_PAGE)
                .itemSettings(new GuideItemSettings(
                        Optional.of(Component.translatable("item.gt6ce.guide_book")), List.of(), Optional.empty()))
                .extension(TagCompiler.EXTENSION_POINT, new MultiblockSceneCompiler())
                .extension(TagCompiler.EXTENSION_POINT, new AlloyListCompiler())
                .extension(TagCompiler.EXTENSION_POINT, new ItemLabelCompiler())
                .build();
    }

    static void openGuide(Player player, @Nullable String pagePath) {
        if (pagePath == null || pagePath.isBlank()) {
            GuidesCommon.openGuide(player, GUIDE_ID);
            return;
        }
        ResourceLocation page = resolvePageId(pagePath);
        GuidesCommon.openGuide(player, GUIDE_ID, PageAnchor.page(page != null ? page : START_PAGE));
    }

    private static @Nullable ResourceLocation resolvePageId(String raw) {
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return null;
        if (trimmed.indexOf(':') < 0) {
            try {
                return ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, trimmed);
            } catch (ResourceLocationException ignored) {
                return null;
            }
        }
        return ResourceLocation.tryParse(trimmed);
    }
}
