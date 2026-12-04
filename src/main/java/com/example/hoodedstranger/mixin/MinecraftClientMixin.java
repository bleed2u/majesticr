package com.example.hoodedstranger.mixin;

import com.example.hoodedstranger.client.PauseMenuScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Esc opens the mod's pause menu instead of the vanilla one. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true, require = 0)
    private Screen hoodedstranger$pauseMenu(Screen screen) {
        if (PauseMenuScreen.enabled && screen instanceof GameMenuScreen) {
            return new PauseMenuScreen();
        }
        return screen;
    }
}
