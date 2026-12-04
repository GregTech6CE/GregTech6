package gregtech.mixin;

import java.util.List;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.common.CreativeModeTabRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Drops hidden or empty creative tabs before Forge 1.20.1 slices pages of 10, matching NeoForge
 * 1.21.1's pre-pagination filtering so empty tabs do not leave visible gaps in the tab bar.
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin {
    @Redirect(
            method = "init",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraftforge/common/CreativeModeTabRegistry;getSortedCreativeModeTabs()Ljava/util/List;",
                            remap = false),
            require = 1)
    private List<CreativeModeTab> gt6ce$filterDisplayableTabs() {
        return CreativeModeTabRegistry.getSortedCreativeModeTabs().stream()
                .filter(CreativeModeTab::shouldDisplay)
                .toList();
    }
}
