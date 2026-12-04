package com.example.hoodedstranger.mixin;

import com.example.hoodedstranger.client.AimZoom;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Right mouse button with a weapon: a smooth, slight zoom. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true, require = 0)
    private void hoodedstranger$aimZoom(Camera camera, float tickDelta, boolean changingFov,
                                        CallbackInfoReturnable<Double> cir) {
        if (changingFov) {
            cir.setReturnValue(cir.getReturnValue() * AimZoom.fovMultiplier(tickDelta));
        }
    }
}
