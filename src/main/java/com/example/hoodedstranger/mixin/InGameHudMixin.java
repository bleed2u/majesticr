package com.example.hoodedstranger.mixin;

import com.example.hoodedstranger.HoodedStrangerMod;
import com.example.hoodedstranger.client.CrosshairConfig;
import com.example.hoodedstranger.client.HudRenderer;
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
    /** With a weapon in the hand the normal crosshair is replaced by the mod's dot (drawn in HudRenderer). */
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void hoodedstranger$noCrosshairWithGun(DrawContext context, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && (client.player.getMainHandStack().getItem() instanceof GunItem
                || client.player.getMainHandStack().isOf(HoodedStrangerMod.KNIFE)
                || (CrosshairConfig.always && client.options.getPerspective().isFirstPerson()))) {
            ci.cancel();
        }
    }

    /** Hearts, armor, hunger and air are shown by the minimap HUD instead. */
    @Inject(method = "renderStatusBars", at = @At("HEAD"), cancellable = true, require = 0)
    private void hoodedstranger$hideVanillaStatus(DrawContext context, CallbackInfo ci) {
        if (HudRenderer.replacesStatus()) {
            ci.cancel();
        }
    }
}
