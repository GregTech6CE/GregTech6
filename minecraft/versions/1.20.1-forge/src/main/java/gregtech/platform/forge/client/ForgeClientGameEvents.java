package gregtech.platform.forge.client;

import gregtech.client.ClientEvents;
import gregtech.engine.mod.GregTechIdentity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RecipesUpdatedEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Thin Forge 1.20.1 game-bus client bridge delegating all events to {@link ClientEvents}. */
@Mod.EventBusSubscriber(modid = GregTechIdentity.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ForgeClientGameEvents {
    private ForgeClientGameEvents() {}

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ClientEvents.onItemTooltip(event.getItemStack(), event.getFlags(), event.getToolTip());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemTooltipLowest(ItemTooltipEvent event) {
        ClientEvents.onItemTooltipLowest(event.getItemStack(), event.getToolTip());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRecipesUpdatedHighest(RecipesUpdatedEvent event) {
        ClientEvents.onRecipesUpdatedHighest(event.getRecipeManager());
    }

    @SubscribeEvent
    public static void onRecipesUpdated(RecipesUpdatedEvent event) {
        ClientEvents.onRecipesUpdated(event.getRecipeManager());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTagsUpdatedHighest(TagsUpdatedEvent event) {
        ClientEvents.onTagsUpdatedHighest(
                event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED);
    }

    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        if (event.getSound() != null
                && ClientEvents.shouldMuteSound(event.getSound().getLocation())) {
            event.setSound(null);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            ClientEvents.onClientTickPost();
        }
    }

    @SubscribeEvent
    public static void onClientDisconnected(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientEvents.onClientDisconnected();
    }

    @SubscribeEvent
    public static void onBlockHighlight(RenderHighlightEvent.Block event) {
        if (ClientEvents.shouldCancelBlockHighlight(event.getTarget().getBlockPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            ClientEvents.onRenderLevelAfterBlockEntities(
                    event.getPoseStack(), event.getCamera().getPosition(), event.getFrustum());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderLevelLowest(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            ClientEvents.onRenderLevelAfterTranslucentLowest(
                    event.getPoseStack(), event.getCamera().getPosition());
        }
    }
}
