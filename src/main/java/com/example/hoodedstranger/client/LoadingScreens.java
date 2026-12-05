package com.example.hoodedstranger.client;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.ProgressScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Draws the mod's loading look over the vanilla loading terrain / saving world screens. */
public final class LoadingScreens {
    private LoadingScreens() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (isLoadingScreen(screen)) {
                ScreenEvents.afterRender(screen).register((s, context, mouseX, mouseY, delta) ->
                        LoadingScreenArt.drawWorld(context, label(s), null));
            }
        });
    }

    private static boolean isLoadingScreen(Screen screen) {
        return screen instanceof DownloadingTerrainScreen
                || screen instanceof MessageScreen
                || screen instanceof ProgressScreen;
    }

    private static Text label(Screen screen) {
        if (screen instanceof MessageScreen && !screen.getTitle().getString().isBlank()) {
            return screen.getTitle(); // e.g. "Saving world"
        }
        if (screen instanceof ProgressScreen) {
            return Text.translatable("menu.hoodedstranger.please_wait");
        }
        return Text.translatable("menu.hoodedstranger.loading_world");
    }
}
