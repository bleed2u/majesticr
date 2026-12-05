package com.example.hoodedstranger.client;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.ProgressScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Draws the mod's loading look over the vanilla loading / saving / connecting screens. */
public final class LoadingScreens {
    private LoadingScreens() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (isLoadingScreen(screen)) {
                ScreenEvents.afterRender(screen).register((s, context, mouseX, mouseY, delta) ->
                        LoadingScreenArt.drawWorld(context, label(s), hint(s)));
            }
        });
    }

    private static boolean isNamedScreen(Screen screen, String name) {
        return screen.getClass().getSimpleName().equals(name);
    }

    private static boolean isLoadingScreen(Screen screen) {
        return screen instanceof DownloadingTerrainScreen
                || screen instanceof MessageScreen
                || screen instanceof ProgressScreen
                // These screen classes are not exposed by the current Yarn mappings.
                || isNamedScreen(screen, "LevelLoadingScreen")
                || isNamedScreen(screen, "ConnectScreen");
    }

    private static Text label(Screen screen) {
        if (isNamedScreen(screen, "ConnectScreen")) {
            return Text.translatable("menu.hoodedstranger.connecting");
        }
        if (screen instanceof MessageScreen && !screen.getTitle().getString().isBlank()) {
            return screen.getTitle();
        }
        if (screen instanceof ProgressScreen) {
            return Text.translatable("menu.hoodedstranger.please_wait");
        }
        return Text.translatable("menu.hoodedstranger.loading_world");
    }

    private static Text hint(Screen screen) {
        return isNamedScreen(screen, "ConnectScreen")
                ? Text.translatable("menu.hoodedstranger.esc_cancel") : null;
    }
}
