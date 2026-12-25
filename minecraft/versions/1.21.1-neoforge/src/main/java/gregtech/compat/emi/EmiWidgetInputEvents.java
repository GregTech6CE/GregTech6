package gregtech.compat.emi;

import gregtech.engine.mod.GregTechIdentity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@EventBusSubscriber(modid = GregTechIdentity.MOD_ID, value = Dist.CLIENT)
public final class EmiWidgetInputEvents {
    private static boolean loaded() {
        return ModList.get().isLoaded("emi");
    }

    @SubscribeEvent
    public static void closed(ScreenEvent.Closing e) {
        if (loaded()) EmiWidgetInput.closed(e.getScreen());
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload e) {
        if (e.getLevel().isClientSide() && loaded()) EmiWidgetInput.clear();
    }

    @SubscribeEvent
    public static void render(ScreenEvent.Render.Pre e) {
        if (loaded()) EmiWidgetInput.beginFrame(e.getScreen());
    }

    @SubscribeEvent
    public static void pressed(ScreenEvent.MouseButtonPressed.Pre e) {
        if (loaded() && EmiWidgetInput.pressed(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getButton())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void released(ScreenEvent.MouseButtonReleased.Pre e) {
        if (loaded() && EmiWidgetInput.released(e.getScreen(), e.getButton())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void dragged(ScreenEvent.MouseDragged.Pre e) {
        if (loaded() && EmiWidgetInput.dragged(e.getScreen(), e.getMouseButton(), e.getDragX(), e.getDragY())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void scrolled(ScreenEvent.MouseScrolled.Pre e) {
        if (loaded() && EmiWidgetInput.scrolled(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getScrollDeltaY())) {
            e.setCanceled(true);
        }
    }
}
