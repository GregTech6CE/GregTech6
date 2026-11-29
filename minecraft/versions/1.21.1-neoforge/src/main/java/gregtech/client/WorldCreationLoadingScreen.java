package gregtech.client;

import gregtech.engine.mod.GregTechIdentity;
import java.util.Queue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = GregTechIdentity.MOD_ID, value = Dist.CLIENT)
public final class WorldCreationLoadingScreen extends GenericMessageScreen {
    private static final Queue<Runnable> FRAME_TASKS = new ConcurrentLinkedQueue<>();
    private static final Executor APPLY_EXECUTOR = FRAME_TASKS::add;
    private static CompletableFuture<Void> previousLoad = CompletableFuture.completedFuture(null);

    private @Nullable Button cancel;
    private boolean cancelled;

    public WorldCreationLoadingScreen(Component title) {
        super(title);
    }

    @Override
    protected void init() {
        super.init();
        cancel = addRenderableWidget(
                Button.builder(CommonComponents.GUI_CANCEL, button -> onClose()).build());
        cancel.active = !cancelled;
        repositionElements();
    }

    @Override
    protected void repositionElements() {
        super.repositionElements();
        if (cancel != null) cancel.setPosition((width - cancel.getWidth()) / 2, height / 2 + 18);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    @Override
    public void onClose() {
        // The current reload can still publish global tags. Leave navigation disabled until it finishes.
        cancelled = true;
        if (cancel != null) cancel.active = false;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public static <T> CompletableFuture<T> load(Minecraft minecraft, Function<Executor, CompletableFuture<T>> start) {
        var screen = minecraft.screen;
        var result = previousLoad.thenComposeAsync(
                ignored -> {
                    if (!(screen instanceof WorldCreationLoadingScreen loading)
                            || loading.cancelled
                            || minecraft.screen != screen
                            || !minecraft.isRunning())
                        return CompletableFuture.failedFuture(new CancellationException());
                    return start.apply(APPLY_EXECUTOR);
                },
                APPLY_EXECUTOR);
        // A cancelled screen may still have an active reload. Let it finish before starting a retry.
        previousLoad = result.handle((context, error) -> null);
        return result;
    }

    @SubscribeEvent
    public static void applyNextTask(RenderFrameEvent.Pre event) {
        // Keep vanilla application order while letting rendering and window events run between stages.
        var task = FRAME_TASKS.poll();
        if (task != null) task.run();
    }
}
