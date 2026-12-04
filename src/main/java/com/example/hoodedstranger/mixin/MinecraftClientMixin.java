package com.example.hoodedstranger.mixin;

import com.example.hoodedstranger.client.HoodedTitleScreen;
import com.example.hoodedstranger.client.PauseMenuScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Esc opens the mod's pause menu, and the vanilla main menu is replaced by the mod's one. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Shadow
    public ClientWorld world;

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true, require = 0)
    private Screen hoodedstranger$replaceScreen(Screen screen) {
        if (PauseMenuScreen.enabled && screen instanceof GameMenuScreen) {
            return new PauseMenuScreen();
        }
        if (HoodedTitleScreen.enabled) {
            if (screen != null && screen.getClass() == TitleScreen.class) {
                return new HoodedTitleScreen();
            }
            if (screen == null && this.world == null) {          // vanilla would open its own title screen here
                return new HoodedTitleScreen();
            }
        }
        return screen;
    }
}
