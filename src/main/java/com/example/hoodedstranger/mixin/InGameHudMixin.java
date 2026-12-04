package com.example.hoodedstranger.mixin;

import com.example.hoodedstranger.item.GunItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    /** With a gun in the hand the normal crosshair is replaced by a small dot (drawn in HoodedStrangerClient). */
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void hoodedstranger$noCrosshairWithGun(DrawContext context, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && client.player.getMainHandStack().getItem() instanceof GunItem) {
            ci.cancel();
        }
    }
}
