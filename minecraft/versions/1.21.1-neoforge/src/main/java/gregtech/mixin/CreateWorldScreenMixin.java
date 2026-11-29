package gregtech.mixin;

import com.mojang.logging.LogUtils;
import gregtech.client.WorldCreationLoadingScreen;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(CreateWorldScreen.class)
abstract class CreateWorldScreenMixin {
    @Redirect(
            method = "openFresh",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/worldselection/CreateWorldScreen;queueLoadScreen(Lnet/minecraft/client/Minecraft;Lnet/minecraft/network/chat/Component;)V"))
    private static void gt6ce$showProgress(Minecraft minecraft, Component title) {
        minecraft.forceSetScreen(new WorldCreationLoadingScreen(title));
    }

    @Redirect(
            method = "openFresh",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/server/WorldLoader;load(Lnet/minecraft/server/WorldLoader$InitConfig;Lnet/minecraft/server/WorldLoader$WorldDataSupplier;Lnet/minecraft/server/WorldLoader$ResultFactory;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private static <D, R> CompletableFuture<R> gt6ce$deferLoad(
            WorldLoader.InitConfig config,
            WorldLoader.WorldDataSupplier<D> worldData,
            WorldLoader.ResultFactory<D, R> resultFactory,
            Executor backgroundExecutor,
            Executor applyExecutor,
            Minecraft minecraft,
            @Nullable Screen parent) {
        // Another mod can replace or suppress the loading screen through ScreenEvent.Opening.
        if (!(minecraft.screen instanceof WorldCreationLoadingScreen)) {
            return WorldLoader.load(config, worldData, resultFactory, backgroundExecutor, applyExecutor);
        }
        return WorldCreationLoadingScreen.load(
                minecraft,
                renderExecutor ->
                        WorldLoader.load(config, worldData, resultFactory, backgroundExecutor, renderExecutor));
    }

    @Inject(
            method = "openFresh",
            cancellable = true,
            locals = LocalCapture.CAPTURE_FAILHARD,
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/Minecraft;managedBlock(Ljava/util/function/BooleanSupplier;)V"))
    private static void gt6ce$finishAsynchronously(
            Minecraft minecraft,
            @Nullable Screen parent,
            CallbackInfo callback,
            PackRepository packs,
            WorldLoader.InitConfig config,
            CompletableFuture<WorldCreationContext> load) {
        if (!(minecraft.screen instanceof WorldCreationLoadingScreen screen)) return;
        callback.cancel();
        load.whenCompleteAsync(
                (context, error) -> {
                    if (!minecraft.isRunning() || minecraft.screen != screen) return;
                    if (screen.isCancelled()) {
                        minecraft.setScreen(parent);
                        return;
                    }
                    if (error == null) {
                        try {
                            minecraft.setScreen(CreateWorldScreenAccessor.gt6ce$create(
                                    minecraft,
                                    parent,
                                    context,
                                    Optional.of(WorldPresets.NORMAL),
                                    OptionalLong.empty()));
                            return;
                        } catch (RuntimeException failure) {
                            error = failure;
                        }
                    }
                    LogUtils.getLogger().error("Failed to load the data packs for a new world", error);
                    minecraft.setScreen(new AlertScreen(
                            () -> minecraft.setScreen(parent),
                            Component.translatable("dataPack.title"),
                            Component.translatable("dataPack.validation.failed"),
                            CommonComponents.GUI_BACK,
                            false));
                },
                minecraft::tell);
    }
}
